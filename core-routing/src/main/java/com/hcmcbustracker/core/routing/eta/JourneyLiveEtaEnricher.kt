package com.hcmcbustracker.core.routing.eta

import com.hcmcbustracker.core.database.repository.BusRepository
import com.hcmcbustracker.core.model.ActiveFleetRegistry
import com.hcmcbustracker.core.model.ActiveVehicleSummary
import com.hcmcbustracker.core.model.GpsFreshnessState
import com.hcmcbustracker.core.model.LicensePlateNormalizer
import com.hcmcbustracker.core.model.NetworkResult
import com.hcmcbustracker.core.model.PositionCompensationEngine
import com.hcmcbustracker.core.model.Prediction
import com.hcmcbustracker.core.model.RouteVehicleTelemetry
import com.hcmcbustracker.core.model.Timetable
import com.hcmcbustracker.core.model.Trip
import com.hcmcbustracker.core.model.VehiclePredictionValidity
import com.hcmcbustracker.core.routing.model.EtaConfidence
import com.hcmcbustracker.core.routing.model.JourneyItinerary
import com.hcmcbustracker.core.routing.model.JourneyLeg
import com.hcmcbustracker.core.routing.model.RouteVariantKey
import com.hcmcbustracker.core.routing.model.TransferRisk
import com.hcmcbustracker.core.routing.model.TransitGraph
import com.hcmcbustracker.core.routing.model.UpcomingBusDeparture
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Enriches static RAPTOR itineraries with live EBMS vehicle arrival predictions,
 * timetable departures, transfer feasibility risks, and explicit data-provenance confidence labels.
 */
@Singleton
class JourneyLiveEtaEnricher @Inject constructor(
    private val busRepository: BusRepository,
    private val stopArrivalEstimator: StopArrivalEstimator,
    private val waitingTimeResolver: WaitingTimeResolver
) {

    suspend fun enrichItinerary(
        graph: TransitGraph,
        itinerary: JourneyItinerary,
        nowMillis: Long = System.currentTimeMillis(),
        fetchTimetableFallback: Boolean = true
    ): JourneyItinerary {
        val busLegs = itinerary.busLegs
        if (busLegs.isEmpty()) return itinerary

        // 1. Fetch live predictions once per unique boarding stop (coalesced by SharedStopCoalescer)
        val uniqueBoardingStopIds = busLegs.map { it.boardingStopId }.distinct()
        val predictionsByStopId: Map<Int, List<Prediction>> = coroutineScope {
            uniqueBoardingStopIds.map { stopId ->
                async {
                    val res = busRepository.fetchRealtimePrediction(stopId)
                    stopId to (res as? NetworkResult.Success)?.data.orEmpty()
                }
            }.awaitAll().toMap()
        }

        // 2. Build merged telemetry pool per (routeId, varId) from stop predictions + ActiveFleetRegistry
        val fleetSnapshot = ActiveFleetRegistry.getAllActiveVehicles()
        val telemetryByVariant = HashMap<RouteVariantKey, List<RouteVehicleTelemetry>>()
        val directPredictionByLegKey = HashMap<Pair<Int, RouteVariantKey>, Prediction>()

        for (leg in busLegs) {
            val varKey = RouteVariantKey(leg.routeId, leg.varId)
            val stopPredictions = predictionsByStopId[leg.boardingStopId].orEmpty()
            val matchingPred = stopPredictions.firstOrNull {
                it.routeId == leg.routeId && it.varId == leg.varId
            }
            if (matchingPred != null) {
                directPredictionByLegKey[leg.boardingStopId to varKey] = matchingPred
                ActiveFleetRegistry.recordFleet(
                    telemetries = matchingPred.vehicles.map { v ->
                        toTelemetry(leg.routeId, leg.varId, leg.boardingStopId, leg.boardingStopName, v, nowMillis)
                    },
                    routeNo = leg.routeNo,
                    routeName = leg.routeName,
                    directionName = leg.variantShortName
                )
            }

            if (varKey !in telemetryByVariant) {
                val mergedByPlate = LinkedHashMap<String, RouteVehicleTelemetry>()
                // Add matching stop prediction vehicles first
                if (matchingPred != null) {
                    for (v in matchingPred.vehicles) {
                        val norm = LicensePlateNormalizer.normalize(v.plateNumber)
                        if (norm.isNotBlank()) {
                            mergedByPlate[norm] = toTelemetry(
                                routeId = leg.routeId,
                                varId = leg.varId,
                                stopId = leg.boardingStopId,
                                stopName = leg.boardingStopName,
                                vehicle = v,
                                nowMillis = nowMillis
                            )
                        }
                    }
                }
                // Supplement with upstream vehicles observed in ActiveFleetRegistry for same (routeId, varId)
                for (summary in fleetSnapshot) {
                    if (summary.routeId == leg.routeId && summary.varId == leg.varId) {
                        val norm = summary.normalizedPlate
                        val existing = mergedByPlate[norm]
                        val incomingTs = summary.gpsTimestampMillis ?: 0L
                        val existingTs = existing?.gpsTimestampMillis ?: -1L
                        if (existing == null || incomingTs > existingTs) {
                            mergedByPlate[norm] = summaryToTelemetry(summary, nowMillis)
                        }
                    }
                }
                telemetryByVariant[varKey] = mergedByPlate.values.toList()
            }
        }

        // 3. Sequential chronological forward pass across Walk -> Wait -> Bus legs
        val updatedLegs = ArrayList<JourneyLeg>(itinerary.legs.size)
        val legConfidences = ArrayList<EtaConfidence>(busLegs.size * 2)
        val timetableCache = HashMap<RouteVariantKey, List<Trip>>()

        var cursorMillis = nowMillis
        var accessWalkSec = 0
        var initialWaitSec = 0
        var totalBusRideSec = 0
        var totalTransferWalkSec = 0
        var totalTransferWaitSec = 0
        var egressWalkSec = 0
        var allWaitsResolved = true

        val originalLegs = itinerary.legs
        for (i in originalLegs.indices) {
            when (val leg = originalLegs[i]) {
                is JourneyLeg.WalkLeg -> {
                    val endMs = cursorMillis + leg.durationSeconds * 1000L
                    updatedLegs.add(
                        leg.copy(
                            startTimeMillis = cursorMillis,
                            endTimeMillis = endMs
                        )
                    )
                    if (leg.isTransferWalk) {
                        totalTransferWalkSec += leg.durationSeconds
                    } else if (i == 0) {
                        accessWalkSec += leg.durationSeconds
                    } else {
                        egressWalkSec += leg.durationSeconds
                    }
                    cursorMillis = endMs
                }

                is JourneyLeg.WaitLeg -> {
                    val nextBusLeg = originalLegs.drop(i + 1).filterIsInstance<JourneyLeg.BusLeg>().firstOrNull()
                    val varKey = RouteVariantKey(leg.nextRouteId, leg.nextVarId)
                    val variant = graph.variantsByKey[varKey]
                    val routeMeta = graph.routesById[leg.nextRouteId]

                    if (variant == null || nextBusLeg == null) {
                        updatedLegs.add(leg)
                        val w = leg.waitSeconds ?: 0
                        if (leg.isInitialWait) initialWaitSec += w else totalTransferWaitSec += w
                        if (leg.endTimeMillis != null) cursorMillis = leg.endTimeMillis else allWaitsResolved = false
                        legConfidences.add(leg.confidence)
                        continue
                    }

                    val boardVStop = variant.stops.firstOrNull {
                        it.stopId == nextBusLeg.boardingStopId &&
                            it.sequenceIndex == nextBusLeg.boardingSequenceIndex
                    } ?: variant.stops.firstOrNull { it.stopId == nextBusLeg.boardingStopId }

                    val minCatchableMillis = cursorMillis + leg.transferBufferSeconds * 1000L
                    val liveMatch = if (boardVStop != null) {
                        stopArrivalEstimator.estimateApproachingVehicles(
                            variant = variant,
                            targetStopId = nextBusLeg.boardingStopId,
                            targetSequenceIndex = boardVStop.sequenceIndex,
                            vehicles = telemetryByVariant[varKey].orEmpty(),
                            nowMillis = nowMillis,
                            minCatchableTimeMillis = minCatchableMillis
                        )
                    } else {
                        null
                    }

                    val directPred = directPredictionByLegKey[nextBusLeg.boardingStopId to varKey]

                    // Lazy timetable fallback ONLY when neither Tier 1 nor Tier 2 provided a valid catchable vehicle
                    val hasLiveOrDirect = liveMatch?.bestCatchableVehicle != null ||
                        hasValidCatchableDirect(directPred, nowMillis, minCatchableMillis)

                    val trips: List<Trip> = if (!hasLiveOrDirect && fetchTimetableFallback) {
                        timetableCache.getOrPut(varKey) {
                            loadTripsForVariant(leg.nextRouteId, leg.nextVarId)
                        }
                    } else {
                        emptyList()
                    }

                    val resolved = if (boardVStop != null) {
                        waitingTimeResolver.resolve(
                            routeMeta = routeMeta,
                            variant = variant,
                            boardVStop = boardVStop,
                            readyToBoardMillis = cursorMillis,
                            nowMillis = nowMillis,
                            transferBufferSeconds = leg.transferBufferSeconds,
                            liveStopMatch = liveMatch,
                            directPrediction = directPred,
                            timetableTrips = trips,
                            defaultApproximateWaitSeconds = leg.waitSeconds ?: 300
                        )
                    } else {
                        ResolvedWait(
                            waitSeconds = leg.waitSeconds,
                            endTimeMillis = leg.waitSeconds?.let { cursorMillis + it * 1000L },
                            confidence = EtaConfidence.APPROXIMATE,
                            confidenceReason = leg.confidenceReason
                        )
                    }

                    val hasCatchableConfirmedVehicle =
                        liveMatch?.bestCatchableVehicle != null ||
                            hasValidCatchableDirect(directPred, nowMillis, minCatchableMillis)

                    val transferRisk = when {
                        leg.isInitialWait -> TransferRisk.UNKNOWN
                        resolved.waitSeconds == null -> TransferRisk.UNKNOWN
                        !hasCatchableConfirmedVehicle && resolved.hadUnreachableEarlierBus ->
                            TransferRisk.MISSED_CONNECTION
                        resolved.waitSeconds < leg.transferBufferSeconds -> TransferRisk.MISSED_CONNECTION
                        resolved.waitSeconds < leg.transferBufferSeconds + TIGHT_SLACK_SECONDS -> TransferRisk.TIGHT
                        else -> TransferRisk.COMFORTABLE
                    }

                    val upcomingDepartures = collectUpcomingDepartures(
                        liveMatch = liveMatch,
                        directPred = directPred,
                        nowMillis = nowMillis,
                        readyToBoardMillis = cursorMillis,
                        minCatchableMillis = minCatchableMillis,
                        resolved = resolved
                    )

                    updatedLegs.add(
                        leg.copy(
                            waitSeconds = resolved.waitSeconds,
                            startTimeMillis = cursorMillis,
                            endTimeMillis = resolved.endTimeMillis,
                            confidence = resolved.confidence,
                            confidenceReason = resolved.confidenceReason,
                            transferRisk = transferRisk,
                            matchedVehiclePlate = resolved.matchedVehiclePlate,
                            gpsAgeSeconds = resolved.gpsAgeSeconds,
                            upcomingDepartures = upcomingDepartures
                        )
                    )
                    legConfidences.add(resolved.confidence)

                    if (resolved.waitSeconds != null && resolved.endTimeMillis != null) {
                        if (leg.isInitialWait) {
                            initialWaitSec += resolved.waitSeconds
                        } else {
                            totalTransferWaitSec += resolved.waitSeconds
                        }
                        cursorMillis = resolved.endTimeMillis
                    } else {
                        allWaitsResolved = false
                    }
                }

                is JourneyLeg.BusLeg -> {
                    val depMs = cursorMillis
                    val arrMs = depMs + leg.rideDurationSeconds * 1000L
                    val precedingWait = updatedLegs.lastOrNull() as? JourneyLeg.WaitLeg
                    val updatedIntermediates = leg.intermediateStops.map { stop ->
                        stop.copy(estimatedArrivalMillis = depMs + stop.offsetFromBoardSeconds * 1000L)
                    }
                    val legConf = when (precedingWait?.confidence) {
                        EtaConfidence.LIVE_VEHICLE -> EtaConfidence.LIVE_VEHICLE
                        EtaConfidence.SCHEDULE_BASED -> EtaConfidence.SCHEDULE_BASED
                        EtaConfidence.INSUFFICIENT_DATA -> EtaConfidence.INSUFFICIENT_DATA
                        else -> EtaConfidence.APPROXIMATE
                    }
                    updatedLegs.add(
                        leg.copy(
                            intermediateStops = updatedIntermediates,
                            departureTimeMillis = depMs,
                            arrivalTimeMillis = arrMs,
                            confidence = legConf,
                            matchedVehiclePlate = precedingWait?.matchedVehiclePlate,
                            gpsAgeSeconds = precedingWait?.gpsAgeSeconds,
                            upcomingDepartures = precedingWait?.upcomingDepartures.orEmpty()
                        )
                    )
                    totalBusRideSec += leg.rideDurationSeconds
                    cursorMillis = arrMs
                }
            }
        }

        val overallConfidence = if (!allWaitsResolved) {
            EtaConfidence.INSUFFICIENT_DATA
        } else {
            legConfidences.minByOrNull { confidenceRank(it) } ?: EtaConfidence.APPROXIMATE
        }

        val totalDurationSec = accessWalkSec +
            initialWaitSec +
            totalBusRideSec +
            totalTransferWalkSec +
            totalTransferWaitSec +
            egressWalkSec

        return itinerary.copy(
            legs = updatedLegs,
            accessWalkSeconds = accessWalkSec,
            initialWaitSeconds = initialWaitSec,
            totalBusRideSeconds = totalBusRideSec,
            totalTransferWalkSeconds = totalTransferWalkSec,
            totalTransferWaitSeconds = totalTransferWaitSec,
            egressWalkSeconds = egressWalkSec,
            totalDurationSeconds = totalDurationSec,
            departureTimeMillis = nowMillis,
            arrivalTimeMillis = nowMillis + totalDurationSec * 1000L,
            overallConfidence = overallConfidence
        )
    }

    private suspend fun loadTripsForVariant(routeId: Int, varId: Int): List<Trip> {
        val tablesRes = busRepository.getCachedOrFetchTimetables(routeId)
        val tables: List<Timetable> = (tablesRes as? NetworkResult.Success)?.data.orEmpty()
        if (tables.isEmpty()) return emptyList()

        val chosen = tables.firstOrNull { it.varId == varId && it.isCurrent }
            ?: tables.firstOrNull { it.varId == varId }
            ?: tables.firstOrNull { it.isCurrent }
            ?: tables.first()

        val tripsRes = busRepository.getCachedOrFetchTrips(routeId, chosen.id)
        return (tripsRes as? NetworkResult.Success)?.data.orEmpty()
    }

    private fun collectUpcomingDepartures(
        liveMatch: StopArrivalMatchResult?,
        directPred: Prediction?,
        nowMillis: Long,
        readyToBoardMillis: Long,
        minCatchableMillis: Long,
        resolved: ResolvedWait
    ): List<UpcomingBusDeparture> {
        val candidates = ArrayList<UpcomingBusDeparture>()
        val seenPlates = HashSet<String>()

        liveMatch?.allApproachingVehicles
            ?.filter { it.estimatedArrivalTimeMillis >= minCatchableMillis }
            ?.sortedBy { it.estimatedArrivalTimeMillis }
            ?.forEach { est ->
                val norm = LicensePlateNormalizer.normalize(est.plateNumber)
                if (norm.isBlank() || seenPlates.add(norm)) {
                    val waitSec = ((est.estimatedArrivalTimeMillis - readyToBoardMillis) / 1000L)
                        .coerceAtLeast(0L).toInt()
                    candidates.add(
                        UpcomingBusDeparture(
                            departureTimeMillis = est.estimatedArrivalTimeMillis,
                            waitSeconds = waitSec,
                            plateNumber = est.formattedPlate.ifBlank { est.plateNumber }.takeIf { it.isNotBlank() },
                            distanceMeters = est.distanceRemainingMeters.takeIf { it.isFinite() && it >= 0.0 },
                            confidence = est.confidence,
                            gpsAgeSeconds = est.gpsAgeSeconds
                        )
                    )
                }
            }

        directPred?.vehicles
            ?.sortedBy { it.etaSeconds }
            ?.forEach { v ->
                val age = v.getGpsAgeSeconds(nowMillis)
                if (v.status < 0 || !v.distanceMeters.isFinite() || v.distanceMeters < 0.0) return@forEach
                if (age !in 0L..PositionCompensationEngine.STALE_THRESHOLD_SECONDS) return@forEach
                val adjustedSec = maxOf(0, v.etaSeconds - age.toInt())
                val arrMs = nowMillis + adjustedSec * 1000L
                if (arrMs < minCatchableMillis) return@forEach
                val norm = LicensePlateNormalizer.normalize(v.plateNumber)
                if (norm.isBlank() || seenPlates.add(norm)) {
                    val waitSec = ((arrMs - readyToBoardMillis) / 1000L).coerceAtLeast(0L).toInt()
                    candidates.add(
                        UpcomingBusDeparture(
                            departureTimeMillis = arrMs,
                            waitSeconds = waitSec,
                            plateNumber = LicensePlateNormalizer.formatDisplay(v.plateNumber)
                                .ifBlank { v.plateNumber }
                                .takeIf { it.isNotBlank() },
                            distanceMeters = v.distanceMeters,
                            confidence = EtaConfidence.LIVE_VEHICLE,
                            gpsAgeSeconds = age
                        )
                    )
                }
            }

        if (candidates.isEmpty() && resolved.waitSeconds != null && resolved.endTimeMillis != null) {
            candidates.add(
                UpcomingBusDeparture(
                    departureTimeMillis = resolved.endTimeMillis,
                    waitSeconds = resolved.waitSeconds,
                    plateNumber = resolved.matchedVehiclePlate,
                    distanceMeters = null,
                    confidence = resolved.confidence,
                    gpsAgeSeconds = resolved.gpsAgeSeconds
                )
            )
        }

        return candidates.sortedBy { it.departureTimeMillis }.take(3)
    }

    private fun hasValidCatchableDirect(
        pred: Prediction?,
        nowMillis: Long,
        minCatchableMillis: Long
    ): Boolean {
        if (pred == null) return false
        return pred.vehicles.any { v ->
            val age = v.getGpsAgeSeconds(nowMillis)
            v.status >= 0 &&
                v.distanceMeters.isFinite() &&
                v.distanceMeters >= 0.0 &&
                age in 0L..PositionCompensationEngine.STALE_THRESHOLD_SECONDS &&
                (nowMillis + maxOf(0, v.etaSeconds - age.toInt()) * 1000L) >= minCatchableMillis
        }
    }

    private fun toTelemetry(
        routeId: Int,
        varId: Int,
        stopId: Int,
        stopName: String,
        vehicle: com.hcmcbustracker.core.model.ArrivalVehicle,
        nowMillis: Long
    ): RouteVehicleTelemetry {
        val gpsMillis = vehicle.gpsTimestampMillis
        val age = vehicle.getGpsAgeSeconds(nowMillis)
        val freshness = when {
            age < 0L -> GpsFreshnessState.UNKNOWN
            age <= PositionCompensationEngine.MAX_PROJECTION_AGE_SECONDS -> GpsFreshnessState.FRESH
            age <= PositionCompensationEngine.STALE_THRESHOLD_SECONDS -> GpsFreshnessState.AGING
            else -> GpsFreshnessState.STALE
        }
        val validity = when {
            vehicle.status < 0 || !vehicle.distanceMeters.isFinite() || vehicle.distanceMeters < 0.0 || gpsMillis == null ->
                VehiclePredictionValidity.INSUFFICIENT_DATA
            age > PositionCompensationEngine.STALE_THRESHOLD_SECONDS ->
                VehiclePredictionValidity.STALE_FORECAST
            else ->
                VehiclePredictionValidity.VALID_FORECAST
        }
        return RouteVehicleTelemetry(
            routeId = routeId,
            varId = varId,
            plateNumber = vehicle.plateNumber,
            formattedPlate = LicensePlateNormalizer.formatDisplay(vehicle.plateNumber)
                .ifBlank { vehicle.plateNumber },
            checkpointStopId = stopId,
            checkpointStopName = stopName,
            rawDistanceMeters = vehicle.distanceMeters,
            speedKmH = vehicle.speedKmH,
            etaSeconds = vehicle.etaSeconds,
            gpsTimestampIso = vehicle.timestampIso,
            gpsTimestampMillis = gpsMillis,
            requestStartedAtMillis = vehicle.requestStartedAtMillis,
            responseReceivedAtMillis = vehicle.responseReceivedTimeMillis,
            predictionReceivedAtMillis = vehicle.predictionReceivedAtMillis,
            statusCode = vehicle.status,
            validity = validity,
            freshnessState = freshness,
            predictionTargetStopId = stopId,
            latencyCategory = PositionCompensationEngine.classifyGpsLatency(age)
        )
    }

    private fun summaryToTelemetry(
        summary: ActiveVehicleSummary,
        nowMillis: Long
    ): RouteVehicleTelemetry {
        val age = summary.gpsTimestampMillis?.let { maxOf(0L, (nowMillis - it) / 1000L) } ?: -1L
        val freshness = when {
            age < 0L -> GpsFreshnessState.UNKNOWN
            age <= PositionCompensationEngine.MAX_PROJECTION_AGE_SECONDS -> GpsFreshnessState.FRESH
            age <= PositionCompensationEngine.STALE_THRESHOLD_SECONDS -> GpsFreshnessState.AGING
            else -> GpsFreshnessState.STALE
        }
        return RouteVehicleTelemetry(
            routeId = summary.routeId,
            varId = summary.varId,
            plateNumber = summary.plateNumber,
            formattedPlate = summary.formattedPlate,
            checkpointStopId = summary.checkpointStopId,
            checkpointStopName = summary.checkpointStopName,
            rawDistanceMeters = summary.distanceMeters,
            speedKmH = summary.speedKmH,
            etaSeconds = summary.etaSeconds,
            gpsTimestampIso = summary.gpsTimestampIso.orEmpty(),
            gpsTimestampMillis = summary.gpsTimestampMillis,
            requestStartedAtMillis = summary.lastSeenMillis,
            responseReceivedAtMillis = summary.lastSeenMillis,
            predictionReceivedAtMillis = summary.lastSeenMillis,
            statusCode = 0,
            freshnessState = freshness,
            predictionTargetStopId = summary.checkpointStopId,
            latencyCategory = PositionCompensationEngine.classifyGpsLatency(age)
        )
    }

    private fun confidenceRank(confidence: EtaConfidence): Int = when (confidence) {
        EtaConfidence.INSUFFICIENT_DATA -> 0
        EtaConfidence.APPROXIMATE -> 1
        EtaConfidence.SCHEDULE_BASED -> 2
        EtaConfidence.LIVE_VEHICLE -> 3
    }

    companion object {
        private const val TIGHT_SLACK_SECONDS = 120
    }
}
