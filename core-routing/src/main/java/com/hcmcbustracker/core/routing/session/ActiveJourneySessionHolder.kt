package com.hcmcbustracker.core.routing.session

import com.hcmcbustracker.core.routing.eta.DynamicRecalculationAlert
import com.hcmcbustracker.core.routing.model.JourneyItinerary
import com.hcmcbustracker.core.routing.model.JourneyLocation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

enum class JourneyLocationSlot {
    ORIGIN,
    DESTINATION
}

data class PendingMapPointPick(
    val slot: JourneyLocationSlot,
    val location: JourneyLocation.MapPoint,
    val pickedAtMillis: Long = System.currentTimeMillis()
)

data class ActiveJourneySession(
    val origin: JourneyLocation,
    val destination: JourneyLocation,
    val selectedItinerary: JourneyItinerary,
    val alternatives: List<JourneyItinerary> = emptyList(),
    val highlightedLegIndex: Int = 0,
    val dynamicAlert: DynamicRecalculationAlert? = null,
    val lastEnrichedAtMillis: Long = System.currentTimeMillis()
)

/**
 * Shared in-memory session coordinating the active journey and map point picker handoff
 * across Journey Planner, Journey Detail timeline, and Live Map visualization.
 */
@Singleton
class ActiveJourneySessionHolder @Inject constructor() {

    private val _session = MutableStateFlow<ActiveJourneySession?>(null)
    val session: StateFlow<ActiveJourneySession?> = _session.asStateFlow()

    private val _pendingMapPick = MutableStateFlow<PendingMapPointPick?>(null)
    val pendingMapPick: StateFlow<PendingMapPointPick?> = _pendingMapPick.asStateFlow()

    fun setSession(
        origin: JourneyLocation,
        destination: JourneyLocation,
        selectedItinerary: JourneyItinerary,
        alternatives: List<JourneyItinerary> = emptyList(),
        highlightedLegIndex: Int = 0
    ) {
        _session.value = ActiveJourneySession(
            origin = origin,
            destination = destination,
            selectedItinerary = selectedItinerary,
            alternatives = alternatives,
            highlightedLegIndex = highlightedLegIndex.coerceIn(0, (selectedItinerary.legs.size - 1).coerceAtLeast(0)),
            dynamicAlert = null,
            lastEnrichedAtMillis = System.currentTimeMillis()
        )
    }

    fun updateSelectedItinerary(
        itinerary: JourneyItinerary,
        enrichedAtMillis: Long = System.currentTimeMillis()
    ) {
        _session.update { current ->
            current?.copy(
                selectedItinerary = itinerary,
                highlightedLegIndex = current.highlightedLegIndex.coerceIn(0, (itinerary.legs.size - 1).coerceAtLeast(0)),
                lastEnrichedAtMillis = enrichedAtMillis
            )
        }
    }

    fun selectLeg(index: Int) {
        _session.update { current ->
            current?.copy(
                highlightedLegIndex = index.coerceIn(0, (current.selectedItinerary.legs.size - 1).coerceAtLeast(0))
            )
        }
    }

    fun setDynamicAlert(alert: DynamicRecalculationAlert?) {
        _session.update { current ->
            current?.copy(dynamicAlert = alert)
        }
    }

    fun deliverPickedMapPoint(
        slot: JourneyLocationSlot,
        point: JourneyLocation.MapPoint,
        pickedAtMillis: Long = System.currentTimeMillis()
    ) {
        _pendingMapPick.value = PendingMapPointPick(
            slot = slot,
            location = point,
            pickedAtMillis = pickedAtMillis
        )
    }

    fun consumePickedMapPoint(): PendingMapPointPick? {
        var picked: PendingMapPointPick? = null
        _pendingMapPick.update { current ->
            picked = current
            null
        }
        return picked
    }

    fun clear() {
        _session.value = null
    }
}
