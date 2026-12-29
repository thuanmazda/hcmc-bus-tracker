package com.hcmcbustracker.feature.journey

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hcmcbustracker.core.routing.eta.DynamicJourneyMonitor
import com.hcmcbustracker.core.routing.eta.JourneyLiveEtaEnricher
import com.hcmcbustracker.core.routing.graph.TransitGraphRepository
import com.hcmcbustracker.core.routing.model.JourneyItinerary
import com.hcmcbustracker.core.routing.model.JourneySearchConstraints
import com.hcmcbustracker.core.routing.session.ActiveJourneySession
import com.hcmcbustracker.core.routing.session.ActiveJourneySessionHolder
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

data class JourneyDetailUiState(
    val session: ActiveJourneySession? = null,
    val isRefreshingLive: Boolean = false,
    val expandedBusLegIndices: Set<Int> = emptySet(),
    val errorMessage: String? = null
)

@HiltViewModel
class JourneyDetailViewModel @Inject constructor(
    private val activeJourneySessionHolder: ActiveJourneySessionHolder,
    private val transitGraphRepository: TransitGraphRepository,
    private val journeyLiveEtaEnricher: JourneyLiveEtaEnricher,
    private val dynamicJourneyMonitor: DynamicJourneyMonitor
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        JourneyDetailUiState(session = activeJourneySessionHolder.session.value)
    )
    val uiState: StateFlow<JourneyDetailUiState> = _uiState.asStateFlow()

    private var baselineItinerary: JourneyItinerary? = activeJourneySessionHolder.session.value?.selectedItinerary
    private var baselineItineraryId: String? = baselineItinerary?.id
    private var lastRecalcAtMillis: Long = 0L

    init {
        viewModelScope.launch {
            activeJourneySessionHolder.session.collect { latestSession ->
                val selected = latestSession?.selectedItinerary
                if (selected != null && selected.id != baselineItineraryId) {
                    baselineItinerary = selected
                    baselineItineraryId = selected.id
                    lastRecalcAtMillis = 0L
                }
                _uiState.update { it.copy(session = latestSession) }
            }
        }
    }

    fun refreshLiveEta(nowMillis: Long = System.currentTimeMillis()) {
        val currentSession = activeJourneySessionHolder.session.value ?: return
        val currentItinerary = currentSession.selectedItinerary
        val baseline = baselineItinerary ?: currentItinerary

        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingLive = true, errorMessage = null) }
            try {
                val graph = transitGraphRepository.getGraph()
                val enriched = journeyLiveEtaEnricher.enrichItinerary(
                    graph = graph,
                    itinerary = currentItinerary,
                    nowMillis = nowMillis,
                    fetchTimetableFallback = true
                )
                activeJourneySessionHolder.updateSelectedItinerary(enriched, enrichedAtMillis = nowMillis)

                val alert = dynamicJourneyMonitor.evaluateUpdate(
                    graph = graph,
                    baseline = baseline,
                    updated = enriched,
                    origin = currentSession.origin,
                    destination = currentSession.destination,
                    constraints = JourneySearchConstraints(departureTimeMillis = nowMillis),
                    lastRecalcAtMillis = lastRecalcAtMillis,
                    nowMillis = nowMillis
                )
                if (alert != null) {
                    lastRecalcAtMillis = nowMillis
                    activeJourneySessionHolder.setDynamicAlert(alert)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(errorMessage = e.message ?: "Không thể cập nhật ETA trực tiếp")
                }
            } finally {
                _uiState.update { it.copy(isRefreshingLive = false) }
            }
        }
    }

    fun selectLeg(index: Int) {
        activeJourneySessionHolder.selectLeg(index)
    }

    fun toggleIntermediateStops(legIndex: Int) {
        _uiState.update { state ->
            val updated = if (legIndex in state.expandedBusLegIndices) {
                state.expandedBusLegIndices - legIndex
            } else {
                state.expandedBusLegIndices + legIndex
            }
            state.copy(expandedBusLegIndices = updated)
        }
    }

    fun acceptSuggestedAlternative() {
        val session = activeJourneySessionHolder.session.value ?: return
        val alternative = session.dynamicAlert?.suggestedAlternative ?: return
        switchToAlternative(alternative)
    }

    fun dismissDynamicAlert() {
        activeJourneySessionHolder.setDynamicAlert(null)
    }

    fun switchToAlternative(itinerary: JourneyItinerary) {
        val session = activeJourneySessionHolder.session.value ?: return
        val updatedAlternatives = if (session.alternatives.any { it.id == itinerary.id }) {
            session.alternatives
        } else {
            listOf(itinerary) + session.alternatives
        }
        baselineItinerary = itinerary
        baselineItineraryId = itinerary.id
        lastRecalcAtMillis = 0L
        activeJourneySessionHolder.setSession(
            origin = session.origin,
            destination = session.destination,
            selectedItinerary = itinerary,
            alternatives = updatedAlternatives,
            highlightedLegIndex = 0
        )
        _uiState.update { it.copy(expandedBusLegIndices = emptySet()) }
    }
}
