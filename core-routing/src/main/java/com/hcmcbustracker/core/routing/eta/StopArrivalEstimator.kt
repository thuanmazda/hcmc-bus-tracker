package com.hcmcbustracker.core.routing.eta

import com.hcmcbustracker.core.model.GpsLatencyCategory
import com.hcmcbustracker.core.model.PositionCompensationConfig
import com.hcmcbustracker.core.model.PositionCompensationEngine
import com.hcmcbustracker.core.model.RouteVehicleTelemetry
import com.hcmcbustracker.core.model.VehicleGpsSample
import com.hcmcbustracker.core.routing.model.EtaConfidence
import com.hcmcbustracker.core.routing.model.VariantPattern
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.roundToInt

enum class VehicleRejectionReason {
    WRONG_ROUTE_OR_DIRECTION,
    INVALID_TELEMETRY,
    STALE_GPS,
    ALREADY_PASSED_STOP,
    CHECKPOINT_NOT_ON_VARIANT
}

data class VehicleStopArrivalEstimate(
    val plateNumber: String,
    val formattedPlate: String,
    val routeId: Int,
    val varId: Int,
    val targetStopId: Int,
    val distanceRemainingMeters: Double,
    val estimatedArrivalSeconds: Int,
    val estimatedArrivalTimeMillis: Long,
    val gpsAgeSeconds: Long,
    val latencyCategory: GpsLatencyCategory,
    val confidence: EtaConfidence,
    val speedEstimate: SpeedEstimate,
    val usedDirectServerEta: Boolean,
    val reason: String
)

data class StopArrivalMatchResult(
    val bestCatchableVehicle: VehicleStopArrivalEstimate?,
    val allApproachingVehicles: List<VehicleStopArrivalEstimate>,
    val rejectedVehicles: Map<String, VehicleRejectionReason>
)

/**
 * Matches route telemetry to a specific boarding stop along a variant sequence,
 * projects GPS coordinates using [PositionCompensationEngine], excludes passed/stale/wrong-direction buses,
 * and computes robust arrival time estimates.
 */
@Singleton
class StopArrivalEstimator @Inject constructor(
    private val speedEstimator: LiveVehicleSpeedEstimator
) {
    constructor() : this(LiveVehicleSpeedEstimator())

    fun estimateApproachingVehicles(
        variant: VariantPattern,
        targetStopId: Int,
        targetSequenceIndex: Int = -1,
        vehicles: List<RouteVehicleTelemetry>,
        nowMillis: Long = System.currentTimeMillis(),
        minCatchableTimeMillis: Long = nowMillis,
        historyByPlate: Map<String, List<VehicleGpsSample>> = emptyMap()
    ): StopArrivalMatchResult {
        val targetVStop = if (targetSequenceIndex >= 0) {
            variant.stops.firstOrNull { it.stopId == targetStopId && it.sequenceIndex == targetSequenceIndex }
                ?: variant.stops.firstOrNull { it.stopId == targetStopId }
        } else {
            variant.stops.firstOrNull { it.stopId == targetStopId }
        } ?: return StopArrivalMatchResult(null, emptyList(), emptyMap())

        val routeTypicalSpeedKmH = if (variant.runningTimeMinutes > 0 && variant.distanceMeters > 100.0) {
            ((variant.distanceMeters / 1000.0) / (variant.runningTimeMinutes / 60.0))
                .coerceIn(10.0, 40.0)
        } else {
            null
        }

        val approaching = ArrayList<VehicleStopArrivalEstimate>()
        val rejected = LinkedHashMap<String, VehicleRejectionReason>()

        for (telemetry in vehicles) {
            val plateKey = telemetry.formattedPlate
                .ifBlank { telemetry.plateNumber }
                .ifBlank { "UNKNOWN_${System.identityHashCode(telemetry)}" }

            // 1. Verify exact route and direction variant
            if (telemetry.routeId != variant.key.routeId || telemetry.varId != variant.key.varId) {
                rejected[plateKey] = VehicleRejectionReason.WRONG_ROUTE_OR_DIRECTION
                continue
            }

            // 2. Validate raw telemetry invariants
            if (telemetry.statusCode < 0 ||
                !telemetry.rawDistanceMeters.isFinite() ||
                telemetry.rawDistanceMeters < 0.0
            ) {
                rejected[plateKey] = VehicleRejectionReason.INVALID_TELEMETRY
                continue
            }

            // 3. Enforce GPS freshness threshold (180s stale cutoff preserved)
            val gpsAge = telemetry.computeGpsAgeSeconds(nowMillis)
            if (gpsAge < 0L || gpsAge > PositionCompensationEngine.STALE_THRESHOLD_SECONDS) {
                rejected[plateKey] = VehicleRejectionReason.STALE_GPS
                continue
            }

            // 4. Resolve checkpoint stop along the variant corridor
            val cpStopId = telemetry.predictionTargetStopId.takeIf { it > 0 } ?: telemetry.checkpointStopId
            val checkpointVStop = variant.stops.firstOrNull { it.stopId == cpStopId }
            if (checkpointVStop == null) {
                rejected[plateKey] = VehicleRejectionReason.CHECKPOINT_NOT_ON_VARIANT
                continue
            }

            // 5. Run established dead-reckoning compensation (no extended projection beyond 120s)
            val plateHistory = historyByPlate[telemetry.plateNumber].orEmpty()
            val comp = PositionCompensationEngine.calculateCompensation(
                rawDistanceMeters = telemetry.rawDistanceMeters,
                speedKmH = telemetry.speedKmH,
                timestampIso = telemetry.gpsTimestampIso,
                responseReceivedAtMillis = telemetry.responseReceivedAtMillis,
                currentTimeMillis = nowMillis,
                isDirectionValid = true,
                allowAdaptiveExtendedProjection = false,
                isGpsTimestampFrozen = telemetry.consecutiveUnchangedPolls >= 2,
                historySamples = plateHistory
            )

            // 6. Compute signed remaining along-route distance to boarding stop
            val vehicleProjectedRouteDist =
                (checkpointVStop.cumulativeDistanceMeters - telemetry.rawDistanceMeters + comp.unclampedProjectedDistanceMeters)
                    .coerceAtLeast(0.0)
            val distanceRemaining = targetVStop.cumulativeDistanceMeters - vehicleProjectedRouteDist

            if (distanceRemaining < PositionCompensationConfig.DEFAULT.arrivalThresholds.passedStopThresholdMeters) {
                rejected[plateKey] = VehicleRejectionReason.ALREADY_PASSED_STOP
                continue
            }

            val clampedRemaining = distanceRemaining.coerceAtLeast(0.0)
            val speedEst = speedEstimator.estimateTravelSpeed(
                instantSpeedKmH = telemetry.speedKmH,
                recentSamples = plateHistory,
                routeTypicalSpeedKmH = routeTypicalSpeedKmH,
                stationaryDurationSeconds = if (telemetry.isGpsTimestampUnchanged) gpsAge else 0L
            )

            val canUseDirectServerEta =
                cpStopId == targetStopId &&
                    gpsAge <= PositionCompensationEngine.MAX_PROJECTION_AGE_SECONDS &&
                    telemetry.etaSeconds > 0 &&
                    !speedEst.isStationary

            val etaSec: Int
            val usedDirectEta: Boolean
            if (canUseDirectServerEta) {
                etaSec = max(0, telemetry.etaSeconds - gpsAge.toInt())
                usedDirectEta = true
            } else {
                val intermediateCount = variant.stops.count {
                    it.cumulativeDistanceMeters > vehicleProjectedRouteDist + 20.0 &&
                        it.cumulativeDistanceMeters < targetVStop.cumulativeDistanceMeters - 20.0
                }
                val dwellSec = intermediateCount * STOP_DWELL_SECONDS
                val travelSec = (clampedRemaining / speedEst.effectiveSpeedMps).roundToInt()
                etaSec = (travelSec + dwellSec + speedEst.stationaryPenaltySeconds).coerceIn(0, MAX_ETA_SECONDS)
                usedDirectEta = false
            }

            val latencyCat = PositionCompensationEngine.classifyGpsLatency(gpsAge)
            val confidence = if (
                gpsAge <= PositionCompensationEngine.MAX_PROJECTION_AGE_SECONDS &&
                !speedEst.usedFallbackPrior
            ) {
                EtaConfidence.LIVE_VEHICLE
            } else {
                EtaConfidence.APPROXIMATE
            }

            val reason = when {
                confidence == EtaConfidence.LIVE_VEHICLE && usedDirectEta ->
                    "Dự báo trực tiếp EBMS tại trạm (GPS ${gpsAge}s)"
                confidence == EtaConfidence.LIVE_VEHICLE ->
                    "Ước lượng theo vị trí xe trực tiếp (GPS ${gpsAge}s)"
                gpsAge > PositionCompensationEngine.MAX_PROJECTION_AGE_SECONDS ->
                    "Tín hiệu GPS trễ (${gpsAge}s) — ước lượng thận trọng"
                else ->
                    speedEst.reason
            }

            approaching.add(
                VehicleStopArrivalEstimate(
                    plateNumber = telemetry.plateNumber,
                    formattedPlate = telemetry.formattedPlate.ifBlank { telemetry.plateNumber },
                    routeId = telemetry.routeId,
                    varId = telemetry.varId,
                    targetStopId = targetStopId,
                    distanceRemainingMeters = clampedRemaining,
                    estimatedArrivalSeconds = etaSec,
                    estimatedArrivalTimeMillis = nowMillis + etaSec * 1000L,
                    gpsAgeSeconds = gpsAge,
                    latencyCategory = latencyCat,
                    confidence = confidence,
                    speedEstimate = speedEst,
                    usedDirectServerEta = usedDirectEta,
                    reason = reason
                )
            )
        }

        approaching.sortBy { it.estimatedArrivalTimeMillis }
        val bestCatchable = approaching.firstOrNull { it.estimatedArrivalTimeMillis >= minCatchableTimeMillis }

        return StopArrivalMatchResult(
            bestCatchableVehicle = bestCatchable,
            allApproachingVehicles = approaching,
            rejectedVehicles = rejected
        )
    }

    companion object {
        private const val STOP_DWELL_SECONDS = 15
        private const val MAX_ETA_SECONDS = 7200
    }
}
