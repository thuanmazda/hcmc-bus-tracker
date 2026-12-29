package com.hcmcbustracker.core.routing.eta

import com.hcmcbustracker.core.routing.engine.JourneyPlannerEngine
import com.hcmcbustracker.core.routing.model.JourneyItinerary
import com.hcmcbustracker.core.routing.model.JourneyLocation
import com.hcmcbustracker.core.routing.model.JourneySearchConstraints
import com.hcmcbustracker.core.routing.model.TransferRisk
import com.hcmcbustracker.core.routing.model.TransitGraph
import javax.inject.Inject
import javax.inject.Singleton

data class DynamicRecalculationAlert(
    val reasonVi: String,
    val delayDeltaSeconds: Int,
    val hasMissedOrTightTransfer: Boolean,
    val updatedItinerary: JourneyItinerary,
    val suggestedAlternative: JourneyItinerary?,
    val createdAtMillis: Long
)

/**
 * Evaluates live itinerary drift and detects meaningful delays or infeasible transfers
 * without oscillating between nearly identical routes or silently replacing the user's choice.
 */
@Singleton
class DynamicJourneyMonitor @Inject constructor(
    private val journeyPlannerEngine: JourneyPlannerEngine
) {
    constructor() : this(JourneyPlannerEngine())

    suspend fun evaluateUpdate(
        graph: TransitGraph,
        baseline: JourneyItinerary,
        updated: JourneyItinerary,
        origin: JourneyLocation,
        destination: JourneyLocation,
        constraints: JourneySearchConstraints,
        lastRecalcAtMillis: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): DynamicRecalculationAlert? {
        val hasMissedConnection = updated.waitLegs.any {
            !it.isInitialWait && it.transferRisk == TransferRisk.MISSED_CONNECTION
        }
        val hasTightTransfer = updated.waitLegs.any {
            !it.isInitialWait && it.transferRisk == TransferRisk.TIGHT
        }

        // Throttle excessive recalculations unless an active transfer just became missed
        if (!hasMissedConnection &&
            lastRecalcAtMillis > 0L &&
            (nowMillis - lastRecalcAtMillis) < MIN_RECALC_INTERVAL_MS
        ) {
            return null
        }

        val delayDeltaSeconds = updated.totalDurationSeconds - baseline.totalDurationSeconds
        val hasMeaningfulDelay = delayDeltaSeconds >= MEANINGFUL_DELAY_THRESHOLD_SECONDS

        if (!hasMeaningfulDelay && !hasMissedConnection && !hasTightTransfer) {
            return null
        }

        val freshSearch = journeyPlannerEngine.findItineraries(
            graph = graph,
            origin = origin,
            destination = destination,
            constraints = constraints.copy(departureTimeMillis = nowMillis)
        )

        val candidateAlt = freshSearch.itineraries.firstOrNull { alt ->
            val differentRoutePattern = alt.routePatternSignature != updated.routePatternSignature
            val significantSavings = (updated.totalDurationSeconds - alt.totalDurationSeconds) >= HYSTERESIS_IMPROVEMENT_SECONDS
            differentRoutePattern && (hasMissedConnection || significantSavings)
        }

        val reasonVi = when {
            hasMissedConnection ->
                "Nguy cơ trễ chuyến chuyển tiếp — đề xuất kiểm tra lộ trình thay thế"
            hasMeaningfulDelay ->
                "Hành trình dự kiến chậm hơn ${delayDeltaSeconds / 60} phút so với ban đầu"
            else ->
                "Thời gian chuyển tuyến đang khá gấp, hãy chuẩn bị di chuyển khi xuống trạm"
        }

        return DynamicRecalculationAlert(
            reasonVi = reasonVi,
            delayDeltaSeconds = delayDeltaSeconds,
            hasMissedOrTightTransfer = hasMissedConnection || hasTightTransfer,
            updatedItinerary = updated,
            suggestedAlternative = candidateAlt,
            createdAtMillis = nowMillis
        )
    }

    companion object {
        const val MIN_RECALC_INTERVAL_MS = 30_000L
        const val MEANINGFUL_DELAY_THRESHOLD_SECONDS = 180
        const val HYSTERESIS_IMPROVEMENT_SECONDS = 120
    }
}
