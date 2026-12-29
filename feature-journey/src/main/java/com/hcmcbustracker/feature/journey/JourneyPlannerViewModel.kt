package com.hcmcbustracker.feature.journey

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hcmcbustracker.core.database.repository.BusRepository
import com.hcmcbustracker.core.model.BusStop
import com.hcmcbustracker.core.routing.engine.JourneyPlannerEngine
import com.hcmcbustracker.core.routing.eta.JourneyLiveEtaEnricher
import com.hcmcbustracker.core.routing.graph.TransitGraphRepository
import com.hcmcbustracker.core.routing.model.JourneyItinerary
import com.hcmcbustracker.core.routing.model.JourneyLocation
import com.hcmcbustracker.core.routing.model.JourneySearchConstraints
import com.hcmcbustracker.core.routing.model.JourneySearchResult
import com.hcmcbustracker.core.routing.model.JourneySortOption
import com.hcmcbustracker.core.routing.model.TransitGraph
import com.hcmcbustracker.core.routing.session.ActiveJourneySessionHolder
import com.hcmcbustracker.core.routing.session.JourneyLocationSlot
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

data class JourneyPlannerUiState(
    val origin: JourneyLocation? = null,
    val destination: JourneyLocation? = null,
    val sortBy: JourneySortOption = JourneySortOption.FASTEST,
    val maxTransfers: Int = 2,
    val requireAccessibleStops: Boolean = false,
    val maxResults: Int = DEFAULT_MAX_RESULTS,
    val isGraphLoading: Boolean = false,
    val isSearching: Boolean = false,
    val isEnrichingLive: Boolean = false,
    val searchResult: JourneySearchResult? = null,
    val errorMessage: String? = null,
    val activePickerSlot: JourneyLocationSlot? = null,
    val pickerQuery: String = "",
    val stopSuggestions: List<BusStop> = emptyList(),
    val addressSuggestions: List<JourneyLocation.AddressPoint> = emptyList(),
    val placePredictions: List<PlacePredictionItem> = emptyList(),
    val showPoweredByGoogle: Boolean = false,
    val addressFallbackNotice: String? = null,
    val isSearchingSuggestions: Boolean = false,
    val quickLandmarkStops: List<BusStop> = emptyList(),
    val noticeBanner: String? = null
) {
    companion object {
        const val DEFAULT_MAX_RESULTS = 8
        const val EXPANDED_MAX_RESULTS = 15
    }
}

@HiltViewModel
class JourneyPlannerViewModel internal constructor(
    private val transitGraphRepository: TransitGraphRepository,
    private val journeyPlannerEngine: JourneyPlannerEngine,
    private val journeyLiveEtaEnricher: JourneyLiveEtaEnricher,
    private val activeJourneySessionHolder: ActiveJourneySessionHolder,
    private val busRepository: BusRepository,
    private val addressGeocoder: JourneyAddressGeocoder,
    private val computeDispatcher: CoroutineDispatcher,
    private val hybridAddressSearchRepository: HybridAddressSearchRepository? = null
) : ViewModel() {

    @Inject
    constructor(
        transitGraphRepository: TransitGraphRepository,
        journeyPlannerEngine: JourneyPlannerEngine,
        journeyLiveEtaEnricher: JourneyLiveEtaEnricher,
        activeJourneySessionHolder: ActiveJourneySessionHolder,
        busRepository: BusRepository,
        addressGeocoder: JourneyAddressGeocoder,
        hybridAddressSearchRepository: HybridAddressSearchRepository
    ) : this(
        transitGraphRepository = transitGraphRepository,
        journeyPlannerEngine = journeyPlannerEngine,
        journeyLiveEtaEnricher = journeyLiveEtaEnricher,
        activeJourneySessionHolder = activeJourneySessionHolder,
        busRepository = busRepository,
        addressGeocoder = addressGeocoder,
        computeDispatcher = Dispatchers.Default,
        hybridAddressSearchRepository = hybridAddressSearchRepository
    )

    private val _uiState = MutableStateFlow(JourneyPlannerUiState())
    val uiState: StateFlow<JourneyPlannerUiState> = _uiState.asStateFlow()

    private var cachedGraph: TransitGraph? = null
    private var searchJob: Job? = null
    private var suggestionJob: Job? = null
    private var searchGeneration: Long = 0L

    init {
        preloadGraphAndHubs()
        observePickedMapPoints()
    }

    private fun preloadGraphAndHubs() {
        viewModelScope.launch {
            _uiState.update { it.copy(isGraphLoading = true) }
            try {
                cachedGraph = transitGraphRepository.getGraph()
            } catch (_: Exception) {
                // Handled again if user initiates search
            } finally {
                _uiState.update { it.copy(isGraphLoading = false) }
            }

            // Load real hub bus stops strictly from Room static database (never hardcoded)
            val landmarkQueries = listOf("Bến Thành", "Chợ Lớn", "Tân Sơn Nhất", "Bến xe Miền Tây", "Bến xe Miền Đông")
            val discovered = LinkedHashMap<Int, BusStop>()
            for (query in landmarkQueries) {
                try {
                    val match = busRepository.searchStops(query).firstOrNull().orEmpty().firstOrNull()
                    if (match != null && match.lat in 8.0..13.0 && match.lng in 104.0..109.0) {
                        discovered[match.id] = match
                    }
                } catch (_: Exception) {
                    // Skip gracefully
                }
            }
            _uiState.update { it.copy(quickLandmarkStops = discovered.values.toList()) }
        }
    }

    private fun observePickedMapPoints() {
        viewModelScope.launch {
            activeJourneySessionHolder.pendingMapPick
                .filterNotNull()
                .collect {
                    val consumed = activeJourneySessionHolder.consumePickedMapPoint() ?: return@collect
                    when (consumed.slot) {
                        JourneyLocationSlot.ORIGIN -> setOrigin(consumed.location)
                        JourneyLocationSlot.DESTINATION -> setDestination(consumed.location)
                    }
                }
        }
    }

    fun setOrigin(location: JourneyLocation) {
        _uiState.update {
            it.copy(
                origin = location,
                activePickerSlot = null,
                pickerQuery = "",
                stopSuggestions = emptyList(),
                addressSuggestions = emptyList(),
                placePredictions = emptyList(),
                showPoweredByGoogle = false,
                addressFallbackNotice = null,
                errorMessage = null,
                noticeBanner = null
            )
        }
        if (_uiState.value.destination != null) {
            searchJourneys()
        }
    }

    fun setDestination(location: JourneyLocation) {
        _uiState.update {
            it.copy(
                destination = location,
                activePickerSlot = null,
                pickerQuery = "",
                stopSuggestions = emptyList(),
                addressSuggestions = emptyList(),
                placePredictions = emptyList(),
                showPoweredByGoogle = false,
                addressFallbackNotice = null,
                errorMessage = null,
                noticeBanner = null
            )
        }
        if (_uiState.value.origin != null) {
            searchJourneys()
        }
    }

    /**
     * Stores device GPS coordinates strictly in ephemeral ViewModel RAM (never written to Room/disk).
     */
    fun setCurrentGpsLocation(slot: JourneyLocationSlot, lat: Double, lng: Double) {
        val gpsPoint = JourneyLocation.CurrentGps(lat = lat, lng = lng)
        when (slot) {
            JourneyLocationSlot.ORIGIN -> setOrigin(gpsPoint)
            JourneyLocationSlot.DESTINATION -> setDestination(gpsPoint)
        }
    }

    fun setGpsUnavailableNotice() {
        _uiState.update {
            it.copy(noticeBanner = "Không lấy được vị trí GPS hiện tại. Bạn có thể chọn trạm hoặc chọn trực tiếp trên bản đồ.")
        }
    }

    fun swapLocations() {
        val current = _uiState.value
        val newOrigin = current.destination
        val newDestination = current.origin
        _uiState.update {
            it.copy(
                origin = newOrigin,
                destination = newDestination,
                errorMessage = null
            )
        }
        if (newOrigin != null && newDestination != null) {
            searchJourneys()
        }
    }

    fun clearSlot(slot: JourneyLocationSlot) {
        searchJob?.cancel()
        _uiState.update {
            when (slot) {
                JourneyLocationSlot.ORIGIN -> it.copy(origin = null, searchResult = null, isSearching = false, isEnrichingLive = false)
                JourneyLocationSlot.DESTINATION -> it.copy(destination = null, searchResult = null, isSearching = false, isEnrichingLive = false)
            }
        }
    }

    fun dismissNoticeBanner() {
        _uiState.update { it.copy(noticeBanner = null) }
    }

    fun openLocationPicker(slot: JourneyLocationSlot) {
        _uiState.update {
            it.copy(
                activePickerSlot = slot,
                pickerQuery = "",
                stopSuggestions = it.quickLandmarkStops,
                addressSuggestions = emptyList(),
                placePredictions = emptyList(),
                showPoweredByGoogle = false,
                addressFallbackNotice = null,
                isSearchingSuggestions = false
            )
        }
    }

    fun closeLocationPicker() {
        suggestionJob?.cancel()
        _uiState.update {
            it.copy(
                activePickerSlot = null,
                pickerQuery = "",
                stopSuggestions = emptyList(),
                addressSuggestions = emptyList(),
                placePredictions = emptyList(),
                showPoweredByGoogle = false,
                addressFallbackNotice = null,
                isSearchingSuggestions = false
            )
        }
    }

    fun onPickerQueryChanged(query: String) {
        _uiState.update { it.copy(pickerQuery = query) }
        suggestionJob?.cancel()

        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            _uiState.update {
                it.copy(
                    stopSuggestions = it.quickLandmarkStops,
                    addressSuggestions = emptyList(),
                    placePredictions = emptyList(),
                    showPoweredByGoogle = false,
                    addressFallbackNotice = null,
                    isSearchingSuggestions = false
                )
            }
            return
        }

        suggestionJob = viewModelScope.launch {
            _uiState.update { it.copy(isSearchingSuggestions = true) }
            delay(SUGGESTION_DEBOUNCE_MS)

            val stops = try {
                busRepository.searchStops(trimmed).firstOrNull().orEmpty().take(15)
            } catch (_: Exception) {
                emptyList()
            }

            val hybrid = hybridAddressSearchRepository
            var placeItems: List<PlacePredictionItem> = emptyList()
            var poweredByGoogle = false
            var fallbackNotice: String? = null
            val addresses = if (trimmed.length >= 3) {
                if (hybrid != null) {
                    val bundle = hybrid.searchAddressSuggestions(trimmed)
                    placeItems = bundle.items
                    poweredByGoogle = bundle.showPoweredByGoogle
                    fallbackNotice = bundle.fallbackNotice
                    emptyList()
                } else {
                    try {
                        addressGeocoder.searchInHcmc(trimmed)
                    } catch (_: Exception) {
                        emptyList()
                    }
                }
            } else {
                emptyList()
            }

            _uiState.update {
                it.copy(
                    stopSuggestions = stops,
                    addressSuggestions = addresses,
                    placePredictions = placeItems,
                    showPoweredByGoogle = poweredByGoogle,
                    addressFallbackNotice = fallbackNotice,
                    isSearchingSuggestions = false
                )
            }
        }
    }

    /**
     * Resolves a selected address prediction (Google Places, OSM Nominatim/Photon, or Android Geocoder)
     * into concrete HCMC coordinates and assigns it to the active A/B slot.
     */
    fun onPlacePredictionSelected(item: PlacePredictionItem) {
        val slot = _uiState.value.activePickerSlot ?: return
        viewModelScope.launch {
            val resolved = hybridAddressSearchRepository?.resolvePrediction(item)
                ?: if (item.lat != null && item.lng != null) {
                    JourneyLocation.AddressPoint(
                        name = item.primaryText,
                        address = item.secondaryText.ifBlank { item.primaryText },
                        lat = item.lat,
                        lng = item.lng
                    )
                } else {
                    null
                }
            if (resolved != null) {
                if (item.source == PlaceSuggestionSource.GOOGLE_PLACES) {
                    busRepository.saveRecentPlace(
                        com.hcmcbustracker.core.model.RecentPlace(
                            placeKey = "gp_${item.placeId}",
                            placeId = item.placeId,
                            primaryLabel = resolved.name,
                            secondaryLabel = resolved.address,
                            placeType = com.hcmcbustracker.core.model.RecentPlaceType.GOOGLE_PLACE
                        )
                    )
                }
                when (slot) {
                    JourneyLocationSlot.ORIGIN -> setOrigin(resolved)
                    JourneyLocationSlot.DESTINATION -> setDestination(resolved)
                }
            } else {
                _uiState.update {
                    it.copy(noticeBanner = "Không lấy được tọa độ địa điểm. Vui lòng chọn trạm hoặc ghim trên bản đồ.")
                }
            }
        }
    }

    fun selectSortOption(option: JourneySortOption) {
        val current = _uiState.value
        if (current.sortBy == option) return
        val resorted = current.searchResult?.let { result ->
            result.copy(
                itineraries = sortItineraries(result.itineraries, option),
                constraints = result.constraints.copy(sortBy = option)
            )
        }
        _uiState.update {
            it.copy(
                sortBy = option,
                searchResult = resorted
            )
        }
        if (current.origin != null && current.destination != null) {
            searchJourneys()
        }
    }

    fun selectMaxTransfers(maxTransfers: Int) {
        val clamped = maxTransfers.coerceIn(0, 2)
        if (_uiState.value.maxTransfers == clamped) return
        _uiState.update {
            it.copy(
                maxTransfers = clamped,
                maxResults = JourneyPlannerUiState.DEFAULT_MAX_RESULTS
            )
        }
        if (_uiState.value.origin != null && _uiState.value.destination != null) {
            searchJourneys()
        }
    }

    fun toggleAccessibleStopsOnly() {
        _uiState.update {
            it.copy(
                requireAccessibleStops = !it.requireAccessibleStops,
                maxResults = JourneyPlannerUiState.DEFAULT_MAX_RESULTS
            )
        }
        if (_uiState.value.origin != null && _uiState.value.destination != null) {
            searchJourneys()
        }
    }

    fun resetFiltersAndSearch() {
        _uiState.update {
            it.copy(
                maxTransfers = 2,
                requireAccessibleStops = false,
                maxResults = JourneyPlannerUiState.DEFAULT_MAX_RESULTS
            )
        }
        if (_uiState.value.origin != null && _uiState.value.destination != null) {
            searchJourneys()
        }
    }

    fun loadMoreResults() {
        _uiState.update {
            it.copy(maxResults = JourneyPlannerUiState.EXPANDED_MAX_RESULTS)
        }
        searchJourneys()
    }

    fun searchJourneys(nowMillis: Long = System.currentTimeMillis()) {
        val state = _uiState.value
        val origin = state.origin ?: return
        val destination = state.destination ?: return

        searchJob?.cancel()
        val generation = ++searchGeneration

        searchJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSearching = true,
                    isEnrichingLive = false,
                    errorMessage = null
                )
            }

            try {
                val graph = cachedGraph ?: transitGraphRepository.getGraph().also { cachedGraph = it }
                val constraints = JourneySearchConstraints(
                    departureTimeMillis = nowMillis,
                    maxTransfers = state.maxTransfers,
                    maxResults = state.maxResults,
                    sortBy = state.sortBy,
                    requireAccessibleStops = state.requireAccessibleStops
                )

                var staticResult = withContext(computeDispatcher) {
                    journeyPlannerEngine.findItineraries(
                        graph = graph,
                        origin = origin,
                        destination = destination,
                        constraints = constraints
                    )
                }

                // For exact street addresses / GPS / map pins in outer districts (>800m from nearest stop),
                // automatically expand walking radius once up to 1.5 km with an explicit notice.
                val hasCustomAddressOrPoint = origin !is JourneyLocation.BusStopLocation ||
                    destination !is JourneyLocation.BusStopLocation
                if (staticResult.itineraries.isEmpty() && hasCustomAddressOrPoint) {
                    val expandedConstraints = constraints.copy(
                        maxAccessWalkMeters = EXTENDED_ADDRESS_WALK_METERS,
                        maxEgressWalkMeters = EXTENDED_ADDRESS_WALK_METERS
                    )
                    val expandedResult = withContext(computeDispatcher) {
                        journeyPlannerEngine.findItineraries(
                            graph = graph,
                            origin = origin,
                            destination = destination,
                            constraints = expandedConstraints
                        )
                    }
                    if (expandedResult.itineraries.isNotEmpty()) {
                        staticResult = expandedResult.copy(
                            notices = expandedResult.notices +
                                "Điểm đi/đến cách trạm xa hơn 800 m — đã mở rộng bán kính đi bộ lên 1.5 km."
                        )
                    }
                }

                if (generation != searchGeneration) return@launch

                _uiState.update {
                    it.copy(
                        isSearching = false,
                        isEnrichingLive = staticResult.itineraries.isNotEmpty(),
                        searchResult = staticResult,
                        errorMessage = null
                    )
                }

                if (staticResult.itineraries.isEmpty()) return@launch

                val topCount = minOf(LIVE_ENRICH_TOP_COUNT, staticResult.itineraries.size)
                val enrichedTop = ArrayList<JourneyItinerary>(topCount)
                for (i in 0 until topCount) {
                    if (generation != searchGeneration) return@launch
                    val enriched = try {
                        journeyLiveEtaEnricher.enrichItinerary(
                            graph = graph,
                            itinerary = staticResult.itineraries[i],
                            nowMillis = nowMillis,
                            fetchTimetableFallback = true
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        staticResult.itineraries[i]
                    }
                    enrichedTop.add(enriched)
                }

                if (generation != searchGeneration) return@launch

                val combined = enrichedTop + staticResult.itineraries.drop(topCount)
                val activeSort = _uiState.value.sortBy
                val resorted = sortItineraries(combined, activeSort)

                _uiState.update { latest ->
                    if (generation != searchGeneration) latest
                    else latest.copy(
                        isEnrichingLive = false,
                        searchResult = staticResult.copy(itineraries = resorted)
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (generation != searchGeneration) return@launch
                _uiState.update {
                    it.copy(
                        isSearching = false,
                        isEnrichingLive = false,
                        errorMessage = e.message ?: "Không thể tìm lộ trình lúc này. Vui lòng thử lại."
                    )
                }
            }
        }
    }

    fun selectItinerary(itinerary: JourneyItinerary) {
        val state = _uiState.value
        val origin = state.origin ?: return
        val destination = state.destination ?: return
        val alternatives = state.searchResult?.itineraries.orEmpty()
        activeJourneySessionHolder.setSession(
            origin = origin,
            destination = destination,
            selectedItinerary = itinerary,
            alternatives = alternatives
        )
    }

    companion object {
        private const val SUGGESTION_DEBOUNCE_MS = 320L
        private const val LIVE_ENRICH_TOP_COUNT = 3
        private const val EXTENDED_ADDRESS_WALK_METERS = 1500.0

        internal fun sortItineraries(
            itineraries: List<JourneyItinerary>,
            sortBy: JourneySortOption
        ): List<JourneyItinerary> {
            return when (sortBy) {
                JourneySortOption.FASTEST -> itineraries.sortedWith(
                    compareBy<JourneyItinerary> { it.totalDurationSeconds }
                        .thenBy { it.transferCount }
                        .thenBy { it.totalWalkDistanceMeters }
                )
                JourneySortOption.FEWEST_TRANSFERS -> itineraries.sortedWith(
                    compareBy<JourneyItinerary> { it.transferCount }
                        .thenBy { it.totalDurationSeconds }
                        .thenBy { it.totalWalkDistanceMeters }
                )
                JourneySortOption.LEAST_WALKING -> itineraries.sortedWith(
                    compareBy<JourneyItinerary> { it.totalWalkDistanceMeters }
                        .thenBy { it.transferCount }
                        .thenBy { it.totalDurationSeconds }
                )
                JourneySortOption.EARLIEST_ARRIVAL -> itineraries.sortedWith(
                    compareBy<JourneyItinerary> { it.arrivalTimeMillis }
                        .thenBy { it.totalDurationSeconds }
                        .thenBy { it.transferCount }
                )
            }
        }
    }
}
