package com.hcmcbustracker.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hcmcbustracker.core.database.repository.BusRepository
import com.hcmcbustracker.core.model.BusStop
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Which stop set the stops directory is showing.
 *
 * Three shapes are supported:
 *  - `all` (default) – the central-HCMC directory, or real search results for the current query.
 *  - `saved` – only stops the rider has favourited (no free-text search needed).
 *  - `route:<id>` – only the stops served by that route, resolved through its outbound variant.
 */
data class StopsUiState(
    val query: String = "",
    val filter: String = "all",
    val stops: List<BusStop> = emptyList(),
    val favoriteStopIds: Set<Int> = emptySet(),
    val isLoading: Boolean = false,
    val isSyncing: Boolean = false,
    val errorMessage: String? = null,
    /** True when a `route:<id>` filter named a route with no resolvable variant. */
    val isRouteFilterUnresolved: Boolean = false
)

@HiltViewModel
class StopsViewModel @Inject constructor(
    private val repository: BusRepository
) : ViewModel() {

    private val _query = MutableStateFlow("")
    private val _filter = MutableStateFlow("all")
    private val _isSyncing = MutableStateFlow(false)
    private val _errorMessage = MutableStateFlow<String?>(null)
    private val _isRouteFilterUnresolved = MutableStateFlow(false)

    private val favoriteIdsFlow = repository.getFavoriteStops().map { list ->
        list.map { it.id }.toSet()
    }

    private data class StopSourceKey(val query: String, val filter: String)

    @OptIn(FlowPreview::class)
    private val stopSourceKeyFlow = combine(
        _query.debounce(300),
        _filter
    ) { query, filter -> StopSourceKey(query.trim(), filter) }
        .distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val stopsFlow = stopSourceKeyFlow.flatMapLatest { key ->
        when {
            // A route-scoped directory ignores free text: the route *is* the query.
            key.filter.startsWith(ROUTE_PREFIX) -> {
                _isRouteFilterUnresolved.value = false
                loadStopsForRoute(key.filter.removePrefix(ROUTE_PREFIX).toIntOrNull())
            }

            key.filter == SAVED_FILTER && key.query.isBlank() -> repository.getFavoriteStops()

            key.query.isBlank() -> repository.getStopsInBounds(
                minLat = 10.74,
                maxLat = 10.79,
                minLng = 106.65,
                maxLng = 106.72
            )

            else -> repository.searchStops(key.query)
        }
    }

    /**
     * Resolves a route to the stops its outbound variant serves.
     *
     * EBMS publishes stops per *route variant*, never per route, so a route-level directory has to
     * choose a variant. The outbound variant is the published default; when a route has no
     * variants at all we surface that explicitly rather than inventing a stop list.
     */
    private fun loadStopsForRoute(routeId: Int?): Flow<List<BusStop>> = flow {
        if (routeId == null || routeId <= 0) {
            _isRouteFilterUnresolved.value = true
            emit(emptyList())
            return@flow
        }
        val variants = repository.getVariantsForRoute(routeId).first()
        val variant = variants.firstOrNull { it.isOutbound } ?: variants.firstOrNull()
        if (variant == null) {
            _isRouteFilterUnresolved.value = true
            emit(emptyList())
        } else {
            emit(repository.getStopsForRouteVar(routeId, variant.id).first())
        }
    }

    val uiState: StateFlow<StopsUiState> = combine(
        combine(_query, _filter) { query, filter -> query to filter },
        stopsFlow,
        favoriteIdsFlow,
        _isSyncing,
        _errorMessage,
        _isRouteFilterUnresolved
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val queryFilter = values[0] as Pair<String, String>
        val stops = values[1] as List<BusStop>
        val favoriteIds = values[2] as Set<Int>
        val isSyncing = values[3] as Boolean
        val errorMessage = values[4] as String?
        val unresolved = values[5] as Boolean
        StopsUiState(
            query = queryFilter.first,
            filter = queryFilter.second,
            stops = stops,
            favoriteStopIds = favoriteIds,
            isLoading = stops.isEmpty() && isSyncing,
            isSyncing = isSyncing,
            errorMessage = errorMessage,
            isRouteFilterUnresolved = unresolved
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = StopsUiState(isLoading = true)
    )

    init {
        initialSyncIfNeeded()
    }

    private fun initialSyncIfNeeded() {
        viewModelScope.launch {
            repository.ensureInitialStaticDatasetLoaded()
            val count = repository.getStopCount()
            if (count == 0) {
                syncStops()
            }
        }
    }

    fun onQueryChanged(newQuery: String) {
        _query.value = newQuery
    }

    /** Applies the `filter` navigation argument (`all`, `saved`, or `route:<id>`). */
    fun setFilter(filter: String) {
        if (filter.isBlank() || filter == _filter.value) return
        _filter.value = filter
    }

    fun toggleFavorite(stopId: Int) {
        viewModelScope.launch {
            repository.toggleFavoriteStop(stopId)
        }
    }

    fun syncStops() {
        viewModelScope.launch {
            _isSyncing.value = true
            _errorMessage.value = null
            val result = repository.syncStops()
            if (result.isError) {
                _errorMessage.value =
                    "Không thể cập nhật danh sách trạm dừng. Dữ liệu hiện có vẫn được bảo toàn."
            }
            _isSyncing.value = false
        }
    }

    private companion object {
        const val SAVED_FILTER = "saved"
        const val ROUTE_PREFIX = "route:"
    }
}
