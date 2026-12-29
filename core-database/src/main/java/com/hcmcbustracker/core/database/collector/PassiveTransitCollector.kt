package com.hcmcbustracker.core.database.collector

import com.hcmcbustracker.core.database.BusTrackerDatabase
import com.hcmcbustracker.core.database.entity.CorridorSpeedStatEntity
import com.hcmcbustracker.core.database.entity.StopHeadwayStatEntity
import com.hcmcbustracker.core.database.entity.VehicleLastSeenEntity
import com.hcmcbustracker.core.model.LicensePlateNormalizer
import com.hcmcbustracker.core.model.PositionCompensationEngine
import com.hcmcbustracker.core.model.Prediction
import com.hcmcbustracker.core.model.RouteVehicleTelemetry
import com.hcmcbustracker.core.model.TimeBucket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Passive, zero-extra-network-call collector attached to EBMS responses already fetched by the app.
 *
 * Strictly stores aggregated public transit operational statistics (zero personal data, zero user GPS):
 * 1. `corridor_speed_stats`: EMA (alpha = 0.25) empirical speeds by time bucket & weekend flag.
 * 2. `stop_headway_stats`: Observed headway intervals between consecutive distinct vehicles at a stop.
 * 3. `vehicle_last_seen`: Latest public sighting of a license plate (24h TTL) backing honest LAST KNOWN UI.
 *
 * Flushes to Room in bounded batches every [FLUSH_INTERVAL_MS] or [FLUSH_BATCH_SIZE] items to minimize flash I/O.
 */
@Singleton
class PassiveTransitCollector(
    private val database: BusTrackerDatabase,
    private val scope: CoroutineScope,
    private val nowMillis: () -> Long = { System.currentTimeMillis() },
    private val isEnabledProvider: () -> Boolean = { true }
) {
    @Inject
    constructor(database: BusTrackerDatabase) : this(
        database = database,
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
        nowMillis = { System.currentTimeMillis() },
        isEnabledProvider = { true }
    )

    private val lock = Any()
    private val pendingLastSeen = LinkedHashMap<String, VehicleLastSeenEntity>()
    private val pendingSpeedStats = LinkedHashMap<String, CorridorSpeedStatEntity>()
    private val pendingHeadways = LinkedHashMap<String, StopHeadwayStatEntity>()
    private val lastFlushAt = java.util.concurrent.atomic.AtomicLong(0L)

    // In-memory previous observation trackers for EMA & headway derivation
    private data class VehicleObs(val stopId: Int, val distanceMeters: Double, val speedKmH: Double, val gpsMillis: Long)
    private val lastVehicleObs = ConcurrentHashMap<String, VehicleObs>()
    private val lastStopArrival = ConcurrentHashMap<String, Pair<String, Long>>()

    @Volatile
    var enabled: Boolean = true

    fun onRouteVehiclesObserved(
        routeId: Int,
        varId: Int,
        vehicles: List<RouteVehicleTelemetry>,
        routeNo: String = ""
    ) {
        if (!enabled || !isEnabledProvider() || vehicles.isEmpty()) return
        val now = nowMillis()
        val (bucket, isWeekend) = TimeBucket.fromEpochMillis(now)

        val newLastSeen = ArrayList<VehicleLastSeenEntity>(vehicles.size)
        for (v in vehicles) {
            val normPlate = LicensePlateNormalizer.normalize(v.plateNumber)
            if (normPlate.isBlank()) continue
            val gpsMs = PositionCompensationEngine.parseGpsTimestampMillis(v.gpsTimestampIso)
            val ageSec = if (gpsMs != null) (now - gpsMs) / 1000L else Long.MAX_VALUE

            newLastSeen.add(
                VehicleLastSeenEntity(
                    normalizedPlate = normPlate,
                    displayPlate = v.plateNumber,
                    routeId = routeId,
                    routeNo = routeNo,
                    varId = varId,
                    lastStopId = v.checkpointStopId,
                    lastStopName = v.checkpointStopName,
                    lastSeenAtMillis = now,
                    gpsTimestampMillis = gpsMs
                )
            )

            // Only feed speed EMA from fresh telemetry (<= 90s)
            if (ageSec in 0L..MAX_FRESH_AGE_SECONDS && v.speedKmH in 2.0..85.0 && gpsMs != null) {
                val obsKey = "${normPlate}_${routeId}_${varId}"
                val prev = lastVehicleObs[obsKey]
                val speedMps = v.speedKmH * (1000.0 / 3600.0)
                if (prev != null && prev.stopId == v.checkpointStopId) {
                    val dt = (gpsMs - prev.gpsMillis) / 1000.0
                    val dd = prev.distanceMeters - v.rawDistanceMeters
                    if (dt in 15.0..300.0 && dd in 50.0..3000.0) {
                        val segmentSpeedMps = (dd / dt).coerceIn(1.0, 23.0)
                        val blendedSample = 0.6 * segmentSpeedMps + 0.4 * speedMps
                        recordSpeedSample(routeId, varId, segmentIndex = 0, bucket, isWeekend, blendedSample, now)
                    }
                }
                lastVehicleObs[obsKey] = VehicleObs(v.checkpointStopId, v.rawDistanceMeters, v.speedKmH, gpsMs)
            }
        }

        synchronized(lock) {
            for (entity in newLastSeen) {
                pendingLastSeen[entity.normalizedPlate] = entity
            }
        }
        maybeScheduleFlush(now)
    }

    fun onStopPredictionsObserved(
        stopId: Int,
        stopName: String,
        predictions: List<Prediction>
    ) {
        if (!enabled || !isEnabledProvider() || predictions.isEmpty()) return
        val now = nowMillis()
        val (bucket, isWeekend) = TimeBucket.fromEpochMillis(now)

        for (pred in predictions) {
            for (veh in pred.vehicles) {
                val normPlate = LicensePlateNormalizer.normalize(veh.plateNumber)
                if (normPlate.isBlank()) continue
                val gpsMs = veh.gpsTimestampMillis ?: PositionCompensationEngine.parseGpsTimestampMillis(veh.timestampIso)
                val ageSec = if (gpsMs != null) (now - gpsMs) / 1000L else Long.MAX_VALUE
                if (ageSec !in 0L..MAX_FRESH_AGE_SECONDS) continue

                synchronized(lock) {
                    pendingLastSeen[normPlate] = VehicleLastSeenEntity(
                        normalizedPlate = normPlate,
                        displayPlate = veh.plateNumber,
                        routeId = pred.routeId,
                        routeNo = pred.routeNo,
                        varId = pred.varId,
                        lastStopId = stopId,
                        lastStopName = stopName.ifBlank { pred.routeName },
                        lastSeenAtMillis = now,
                        gpsTimestampMillis = gpsMs
                    )
                }

                // Speed observation for corridor stats when vehicle is moving steadily
                if (veh.speedKmH in 4.0..80.0) {
                    val mps = veh.speedKmH * (1000.0 / 3600.0)
                    recordSpeedSample(pred.routeId, pred.varId, segmentIndex = 0, bucket, isWeekend, mps, now)
                }

                // Stop headway observation when vehicle is close to the stop (<= 150m)
                if (veh.distanceMeters in 0.0..150.0) {
                    val stopKey = "${pred.routeId}_${pred.varId}_${stopId}_${bucket.name}"
                    val prev = lastStopArrival[stopKey]
                    if (prev != null && prev.first != normPlate) {
                        val deltaSec = (now - prev.second) / 1000.0
                        if (deltaSec in 60.0..5400.0) {
                            recordHeadwaySample(pred.routeId, pred.varId, stopId, bucket, normPlate, deltaSec, now)
                            lastStopArrival[stopKey] = normPlate to now
                        }
                    } else if (prev == null) {
                        lastStopArrival[stopKey] = normPlate to now
                    }
                }
            }
        }
        maybeScheduleFlush(now)
    }

    private fun recordSpeedSample(
        routeId: Int,
        varId: Int,
        segmentIndex: Int,
        bucket: TimeBucket,
        isWeekend: Boolean,
        sampleSpeedMps: Double,
        now: Long
    ) {
        val key = "${routeId}_${varId}_${segmentIndex}_${bucket.name}_${isWeekend}"
        synchronized(lock) {
            val prev = pendingSpeedStats[key]
            val next = if (prev != null) {
                val ema = (1.0 - EMA_ALPHA) * prev.avgSpeedMps + EMA_ALPHA * sampleSpeedMps
                prev.copy(
                    avgSpeedMps = ema.coerceIn(0.8, 25.0),
                    sampleCount = prev.sampleCount + 1,
                    updatedAtMillis = now
                )
            } else {
                CorridorSpeedStatEntity(
                    compositeKey = key,
                    routeId = routeId,
                    varId = varId,
                    segmentIndex = segmentIndex,
                    timeBucket = bucket.name,
                    isWeekend = isWeekend,
                    avgSpeedMps = sampleSpeedMps.coerceIn(0.8, 25.0),
                    sampleCount = 1,
                    updatedAtMillis = now
                )
            }
            pendingSpeedStats[key] = next
        }
    }

    private fun recordHeadwaySample(
        routeId: Int,
        varId: Int,
        stopId: Int,
        bucket: TimeBucket,
        plate: String,
        deltaSeconds: Double,
        now: Long
    ) {
        val key = "${routeId}_${varId}_${stopId}_${bucket.name}"
        synchronized(lock) {
            val prev = pendingHeadways[key]
            val next = if (prev != null) {
                val ema = (1.0 - EMA_ALPHA) * prev.avgHeadwaySeconds + EMA_ALPHA * deltaSeconds
                prev.copy(
                    avgHeadwaySeconds = ema,
                    sampleCount = prev.sampleCount + 1,
                    lastPlateNumber = plate,
                    lastPassedAtMillis = now,
                    updatedAtMillis = now
                )
            } else {
                StopHeadwayStatEntity(
                    compositeKey = key,
                    routeId = routeId,
                    varId = varId,
                    stopId = stopId,
                    timeBucket = bucket.name,
                    avgHeadwaySeconds = deltaSeconds,
                    sampleCount = 1,
                    lastPlateNumber = plate,
                    lastPassedAtMillis = now,
                    updatedAtMillis = now
                )
            }
            pendingHeadways[key] = next
        }
    }

    private fun maybeScheduleFlush(now: Long) {
        val shouldFlush = synchronized(lock) {
            val pendingTotal = pendingLastSeen.size + pendingSpeedStats.size + pendingHeadways.size
            pendingTotal >= FLUSH_BATCH_SIZE || (pendingTotal > 0 && (now - lastFlushAt.get()) >= FLUSH_INTERVAL_MS)
        }
        if (shouldFlush) {
            scope.launch { flushNow() }
        }
    }

    suspend fun flushNow() {
        val lastSeenBatch: List<VehicleLastSeenEntity>
        val speedBatch: List<CorridorSpeedStatEntity>
        val headwayBatch: List<StopHeadwayStatEntity>
        synchronized(lock) {
            if (pendingLastSeen.isEmpty() && pendingSpeedStats.isEmpty() && pendingHeadways.isEmpty()) {
                return
            }
            lastSeenBatch = pendingLastSeen.values.toList()
            speedBatch = pendingSpeedStats.values.toList()
            headwayBatch = pendingHeadways.values.toList()
            pendingLastSeen.clear()
            pendingSpeedStats.clear()
            pendingHeadways.clear()
            lastFlushAt.set(nowMillis())
        }

        try {
            if (lastSeenBatch.isNotEmpty()) {
                database.vehicleLastSeenDao().upsertAll(lastSeenBatch)
            }
            if (speedBatch.isNotEmpty()) {
                val merged = speedBatch.map { incoming ->
                    val existing = database.corridorSpeedStatDao().getByKey(incoming.compositeKey)
                    if (existing != null) {
                        val combinedCount = existing.sampleCount + incoming.sampleCount
                        val ema = (1.0 - EMA_ALPHA) * existing.avgSpeedMps + EMA_ALPHA * incoming.avgSpeedMps
                        existing.copy(
                            avgSpeedMps = ema.coerceIn(0.8, 25.0),
                            sampleCount = combinedCount,
                            updatedAtMillis = incoming.updatedAtMillis
                        )
                    } else incoming
                }
                database.corridorSpeedStatDao().upsertAll(merged)
            }
            if (headwayBatch.isNotEmpty()) {
                val merged = headwayBatch.map { incoming ->
                    val existing = database.stopHeadwayStatDao().getByKey(incoming.compositeKey)
                    if (existing != null) {
                        val combinedCount = existing.sampleCount + incoming.sampleCount
                        val ema = (1.0 - EMA_ALPHA) * existing.avgHeadwaySeconds + EMA_ALPHA * incoming.avgHeadwaySeconds
                        existing.copy(
                            avgHeadwaySeconds = ema,
                            sampleCount = combinedCount,
                            lastPlateNumber = incoming.lastPlateNumber,
                            lastPassedAtMillis = incoming.lastPassedAtMillis,
                            updatedAtMillis = incoming.updatedAtMillis
                        )
                    } else incoming
                }
                database.stopHeadwayStatDao().upsertAll(merged)
            }
        } catch (_: Exception) {
            // Passive optimization must never crash foreground user flows
        }
    }

    companion object {
        const val EMA_ALPHA = 0.25
        const val MAX_FRESH_AGE_SECONDS = 90L
        const val FLUSH_INTERVAL_MS = 30_000L
        const val FLUSH_BATCH_SIZE = 20
    }
}
