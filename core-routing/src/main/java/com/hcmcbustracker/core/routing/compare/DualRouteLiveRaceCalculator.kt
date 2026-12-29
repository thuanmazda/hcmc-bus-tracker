package com.hcmcbustracker.core.routing.compare

import com.hcmcbustracker.core.model.RouteVehicleTelemetry
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

enum class RaceLeadingSide { SIDE_A, SIDE_B, TIE, NONE }

data class DualRouteLiveVehicleRef(
    val routeId: Int,
    val routeNo: String,
    val varId: Int,
    val plateNumber: String,
    val distanceMeters: Double,
    val etaSeconds: Int,
    val speedKmH: Double,
    val gpsAgeSeconds: Long,
    val checkpointStopId: Int
)

/**
 * Live ETA race result at a single shared stop served by both compared routes.
 * Stale vehicles (`gpsAgeSeconds > 180s`) are strictly excluded so we never invent a fake winner.
 */
data class SharedStopLiveRace(
    val stopId: Int,
    val stopName: String,
    val lat: Double,
    val lng: Double,
    val nextVehicleA: DualRouteLiveVehicleRef?,
    val nextVehicleB: DualRouteLiveVehicleRef?,
    val leadingSide: RaceLeadingSide,
    val deltaEtaSeconds: Int?
)

data class DualRouteLiveSummary(
    val activeFreshCountA: Int,
    val activeFreshCountB: Int,
    val totalObservedCountA: Int,
    val totalObservedCountB: Int,
    val sharedStopRaces: List<SharedStopLiveRace>
)

@Singleton
class DualRouteLiveRaceCalculator @Inject constructor() {

    fun calculate(
        comparison: RouteComparisonResult,
        vehiclesA: List<RouteVehicleTelemetry>,
        vehiclesB: List<RouteVehicleTelemetry>,
        nowMillis: Long = System.currentTimeMillis()
    ): DualRouteLiveSummary {
        val freshA = vehiclesA.filter { isFreshTelemetry(it, nowMillis) }
        val freshB = vehiclesB.filter { isFreshTelemetry(it, nowMillis) }

        val races = comparison.sharedStops.map { stop ->
            val bestA = findBestApproaching(freshA, stop.stopId, comparison.sideA.routeNo, nowMillis)
            val bestB = findBestApproaching(freshB, stop.stopId, comparison.sideB.routeNo, nowMillis)
            val (leading, delta) = when {
                bestA != null && bestB != null -> {
                    val diff = bestB.etaSeconds - bestA.etaSeconds
                    when {
                        abs(diff) <= 15 -> RaceLeadingSide.TIE to abs(diff)
                        diff > 0 -> RaceLeadingSide.SIDE_A to diff
                        else -> RaceLeadingSide.SIDE_B to -diff
                    }
                }
                bestA != null -> RaceLeadingSide.SIDE_A to null
                bestB != null -> RaceLeadingSide.SIDE_B to null
                else -> RaceLeadingSide.NONE to null
            }
            SharedStopLiveRace(
                stopId = stop.stopId,
                stopName = stop.name,
                lat = stop.lat,
                lng = stop.lng,
                nextVehicleA = bestA,
                nextVehicleB = bestB,
                leadingSide = leading,
                deltaEtaSeconds = delta
            )
        }

        return DualRouteLiveSummary(
            activeFreshCountA = freshA.size,
            activeFreshCountB = freshB.size,
            totalObservedCountA = vehiclesA.size,
            totalObservedCountB = vehiclesB.size,
            sharedStopRaces = races
        )
    }

    private fun isFreshTelemetry(v: RouteVehicleTelemetry, nowMillis: Long): Boolean {
        val age = v.computeGpsAgeSeconds(nowMillis)
        return age in 0L..MAX_FRESH_AGE_SECONDS && v.etaSeconds >= 0 && v.rawDistanceMeters >= 0.0
    }

    private fun findBestApproaching(
        vehicles: List<RouteVehicleTelemetry>,
        stopId: Int,
        routeNo: String,
        nowMillis: Long
    ): DualRouteLiveVehicleRef? {
        val exactMatch = vehicles
            .filter { it.checkpointStopId == stopId && it.etaSeconds >= 0 }
            .minByOrNull { it.etaSeconds }
        val chosen = exactMatch ?: return null
        return DualRouteLiveVehicleRef(
            routeId = chosen.routeId,
            routeNo = routeNo,
            varId = chosen.varId,
            plateNumber = chosen.plateNumber,
            distanceMeters = chosen.rawDistanceMeters,
            etaSeconds = chosen.etaSeconds,
            speedKmH = chosen.speedKmH,
            gpsAgeSeconds = chosen.computeGpsAgeSeconds(nowMillis).coerceAtLeast(0L),
            checkpointStopId = chosen.checkpointStopId
        )
    }

    companion object {
        const val MAX_FRESH_AGE_SECONDS = 180L
    }
}
