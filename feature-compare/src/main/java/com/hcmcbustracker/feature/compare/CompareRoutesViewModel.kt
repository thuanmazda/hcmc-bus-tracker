package com.hcmcbustracker.feature.compare

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hcmcbustracker.core.database.repository.BusRepository
import com.hcmcbustracker.core.model.FavoriteRoutePair
import com.hcmcbustracker.core.model.NetworkResult
import com.hcmcbustracker.core.model.Route
import com.hcmcbustracker.core.model.RouteVariant
import com.hcmcbustracker.core.model.RouteVariantPollingTarget
import com.hcmcbustracker.core.routing.compare.ComparisonSide
import com.hcmcbustracker.core.routing.compare.DualRouteLiveRaceCalculator
import com.hcmcbustracker.core.routing.compare.DualRouteLiveSummary
import com.hcmcbustracker.core.routing.compare.RouteComparisonEngine
import com.hcmcbustracker.core.routing.compare.RouteComparisonRequest
import com.hcmcbustracker.core.routing.compare.RouteComparisonResult
import com.hcmcbustracker.feature.map.util.CompareMapGeoJsonBundle
import com.hcmcbustracker.feature.map.util.CompareMapGeoJsonConverter
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Which half of the comparison a selector gesture applies to.
 *
 * Modelled as an enum rather than two nullable "picker open" flags so the picker sheet can
 * be a single reusable surface driven by [CompareRoutesUiState.activeSelector].
 */
enum class CompareSide { A, B }

/**
 * Selection state for one side of the comparison.
 *
 * [varId] stays `-1` until a direction is chosen explicitly, which lets the engine resolve
 * the canonical outbound variant on its own (see `RouteComparisonEngine.resolveVariant`).
 */
data class RouteSelection(
    val routeId: Int,
    val routeNo: String,
    val routeName: String,
    val varId: Int = -1,
    val variantName: String? = null,
    val isOutbound: Boolean? = null
) {
    val hasVariant: Boolean get() = varId >= 0
}

/**
 * Everything the Compare screen renders.
 *
 * [bundle] is derived, never independently mutated: it is always
 * [CompareMapGeoJsonConverter.toGeoJsonBundle] of [result], so the map overlay can never
 * disagree with the comparison panel beneath it.
 */
data class CompareRoutesUiState(
    val allRoutes: List<Route> = emptyList(),
    val routeQuery: String = "",
    val activeSelector: CompareSide? = null,
    /** When true the sheet shows the route search list; when false it shows directions. */
    val pickerShowsRouteList: Boolean = true,
    val activeSelectorVariants: List<RouteVariant> = emptyList(),
    val sideA: RouteSelection? = null,
    val sideB: RouteSelection? = null,
    val result: RouteComparisonResult? = null,
    val bundle: CompareMapGeoJsonBundle = CompareMapGeoJsonConverter.emptyBundle(),
    val isLoading: Boolean = false,
    val isRouteListLoading: Boolean = true,
    val errorMessage: String? = null,
    val warnings: List<String> = emptyList(),
    // v1.2.1 Dual-Route Live mode
    val activeTab: Int = 0, // 0 = Live, 1 = Static analysis
    val isLiveLoading: Boolean = false,
    val liveSummary: DualRouteLiveSummary? = null,
    val liveErrorMessage: String? = null,
    val isPairSaved: Boolean = false
) {
    val bothSidesChosen: Boolean get() = sideA != null && sideB != null

    /** Routed to the picker sheet as the row highlight and the direction list owner. */
    val activeSelection: RouteSelection?
        get() = when (activeSelector) {
            CompareSide.A -> sideA
            CompareSide.B -> sideB
            null -> null
        }

    /** Routes filtered by the picker query, ordered numerically by route number. */
    val filteredRoutes: List<Route>
        get() {
            val query = routeQuery.trim()
            val base = if (query.isEmpty()) {
                allRoutes
            } else {
                allRoutes.filter { route ->
                    route.routeNo.contains(query, ignoreCase = true) ||
                        route.name.contains(query, ignoreCase = true)
                }
            }
            return base.sortedWith(
                compareBy({ it.routeNo.toIntOrNull() ?: Int.MAX_VALUE }, { it.routeNo })
            )
        }
}

/**
 * ViewModel for the dual-route comparison feature.
 *
 * Responsibilities are deliberately narrow:
 *  - hold the two selections and the picker state,
 *  - hand the pair to [RouteComparisonEngine] (all geometry and metric maths lives there),
 *  - convert the result into a map bundle via the `feature-map` converter.
 *
 * It performs **no** overlap maths and constructs **no** GeoJSON of its own. Fares and
 * per-stop timetables are absent by construction: the engine never emits them, so there is
 * nothing here that could fabricate them.
 *
 * Selections survive process death through [SavedStateHandle] because Phase 17 Navigation
 * Spec §5 requires `compare.routeA`/`compare.routeB` to be restored.
 */
@HiltViewModel
class CompareRoutesViewModel @Inject constructor(
    private val repository: BusRepository,
    private val engine: RouteComparisonEngine,
    private val liveRaceCalculator: DualRouteLiveRaceCalculator,
    private val savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val _uiState = MutableStateFlow(CompareRoutesUiState())
    val uiState: StateFlow<CompareRoutesUiState> = _uiState.asStateFlow()

    private var compareJob: Job? = null

    init {
        loadRoutes()
    }

    private fun loadRoutes() {
        viewModelScope.launch {
            val routes = repository.getAllRoutes().first()
            _uiState.value = _uiState.value.copy(
                allRoutes = routes,
                isRouteListLoading = false
            )
            restoreFromSavedState()
        }
    }

    /**
     * Re-applies selections held in [SavedStateHandle].
     *
     * Navigation may push `routeA`/`routeB` as query arguments (e.g. from a Saved comparison
     * pair), so those are authoritative when present. Route metadata is resolved from the
     * already-loaded list; if the list has not arrived yet this is a no-op and [loadRoutes]
     * calls it again once routes are in.
     */
    private fun restoreFromSavedState() {
        val routeA = savedStateHandle.get<Int>(ARG_ROUTE_A) ?: UNSET
        val routeB = savedStateHandle.get<Int>(ARG_ROUTE_B) ?: UNSET
        if (routeA == UNSET && routeB == UNSET) return

        val routes = _uiState.value.allRoutes
        if (routes.isEmpty()) return

        val selectionA = selectionFor(routeA, routes, savedStateHandle.get<Int>(ARG_VAR_A) ?: UNSET)
        val selectionB = selectionFor(routeB, routes, savedStateHandle.get<Int>(ARG_VAR_B) ?: UNSET)

        val current = _uiState.value
        if (current.sideA?.routeId == selectionA?.routeId &&
            current.sideB?.routeId == selectionB?.routeId
        ) {
            return
        }

        _uiState.value = current.copy(sideA = selectionA, sideB = selectionB)
        maybeCompare()
    }

    private fun selectionFor(routeId: Int, routes: List<Route>, varId: Int): RouteSelection? {
        if (routeId == UNSET) return null
        val route = routes.firstOrNull { it.id == routeId } ?: return null
        return RouteSelection(
            routeId = route.id,
            routeNo = route.routeNo,
            routeName = route.name,
            varId = if (varId == UNSET) -1 else varId
        )
    }

    // ------------------------------------------------------------------ picker

    /**
     * Opens the picker for [side].
     *
     * The sheet starts on the route list when the side has no route yet, and on the direction
     * list when it does — so "change route" is one tap away without a dead-end screen.
     */
    fun openPicker(side: CompareSide) {
        val selection = when (side) {
            CompareSide.A -> _uiState.value.sideA
            CompareSide.B -> _uiState.value.sideB
        }
        _uiState.value = _uiState.value.copy(
            activeSelector = side,
            routeQuery = "",
            pickerShowsRouteList = selection == null,
            activeSelectorVariants = emptyList()
        )
        if (selection != null) loadVariantsFor(selection.routeId)
    }

    fun closePicker() {
        _uiState.value = _uiState.value.copy(
            activeSelector = null,
            routeQuery = "",
            pickerShowsRouteList = true,
            activeSelectorVariants = emptyList()
        )
    }

    fun onQueryChange(query: String) {
        _uiState.value = _uiState.value.copy(routeQuery = query)
    }

    /** Returns the sheet from the direction stage back to the route list. */
    fun showRouteList() {
        val side = _uiState.value.activeSelector ?: return
        _uiState.value = _uiState.value.copy(
            pickerShowsRouteList = true,
            routeQuery = "",
            activeSelectorVariants = emptyList()
        )
        // Re-resolve variants for whichever route the side still holds, so returning to the
        // direction stage is instantaneous if the user changes their mind again.
        val selection = when (side) {
            CompareSide.A -> _uiState.value.sideA
            CompareSide.B -> _uiState.value.sideB
        }
        if (selection != null) loadVariantsFor(selection.routeId)
    }

    private fun loadVariantsFor(routeId: Int) {
        viewModelScope.launch {
            val variants = repository.getVariantsForRoute(routeId).first()
            // Ignore a result that arrives after the picker moved to a different side.
            if (_uiState.value.activeSelectorVariants.isEmpty()) {
                _uiState.value = _uiState.value.copy(activeSelectorVariants = variants)
            }
        }
    }

    /**
     * Applies a route choice to [side] and advances the sheet to its direction stage.
     *
     * The sheet deliberately stays open: a route without a chosen direction would silently
     * fall back to the engine default, and the overlay draws outbound and inbound differently,
     * so the rider should see which one they are about to compare.
     */
    fun selectRoute(side: CompareSide, route: Route) {
        val selection = RouteSelection(
            routeId = route.id,
            routeNo = route.routeNo,
            routeName = route.name,
            varId = -1
        )
        val current = _uiState.value
        _uiState.value = when (side) {
            CompareSide.A -> current.copy(
                sideA = selection,
                activeSelector = side,
                pickerShowsRouteList = false,
                activeSelectorVariants = emptyList()
            )
            CompareSide.B -> current.copy(
                sideB = selection,
                activeSelector = side,
                pickerShowsRouteList = false,
                activeSelectorVariants = emptyList()
            )
        }
        loadVariantsFor(route.id)
        persistSelection()
        maybeCompare()
    }

    /** Applies an explicit direction to a side and closes the sheet. */
    fun selectVariant(side: CompareSide, variant: RouteVariant) {
        val current = _uiState.value
        val existing = when (side) {
            CompareSide.A -> current.sideA
            CompareSide.B -> current.sideB
        } ?: return

        val updated = existing.copy(
            varId = variant.id,
            variantName = variant.shortName.ifBlank { variant.name },
            isOutbound = variant.isOutbound
        )
        _uiState.value = when (side) {
            CompareSide.A -> current.copy(sideA = updated, activeSelector = null)
            CompareSide.B -> current.copy(sideB = updated, activeSelector = null)
        }.copy(activeSelector = null, pickerShowsRouteList = true, activeSelectorVariants = emptyList())
        persistSelection()
        maybeCompare()
    }

    fun clearSide(side: CompareSide) {
        compareJob?.cancel()
        val current = _uiState.value
        val cleared = current.copy(
            result = null,
            bundle = CompareMapGeoJsonConverter.emptyBundle(),
            warnings = emptyList(),
            errorMessage = null,
            isLoading = false
        )
        _uiState.value = when (side) {
            CompareSide.A -> cleared.copy(sideA = null)
            CompareSide.B -> cleared.copy(sideB = null)
        }
        persistSelection()
        maybeCompare()
    }

    /**
     * Exchanges sides A and B.
     *
     * Re-running the engine rather than swapping the result keeps [RouteComparisonResult]'s
     * `request` echo consistent with the selectors actually on screen.
     */
    fun swapSides() {
        val current = _uiState.value
        _uiState.value = current.copy(sideA = current.sideB, sideB = current.sideA)
        persistSelection()
        maybeCompare()
    }

    private fun persistSelection() {
        val state = _uiState.value
        savedStateHandle[ARG_ROUTE_A] = state.sideA?.routeId ?: UNSET
        savedStateHandle[ARG_ROUTE_B] = state.sideB?.routeId ?: UNSET
        savedStateHandle[ARG_VAR_A] = state.sideA?.varId ?: UNSET
        savedStateHandle[ARG_VAR_B] = state.sideB?.varId ?: UNSET
    }

    // -------------------------------------------------------------- comparison

    fun retry() {
        maybeCompare()
    }

    fun selectTab(tabIndex: Int) {
        _uiState.value = _uiState.value.copy(activeTab = tabIndex.coerceIn(0, 1))
        if (tabIndex == 0 && _uiState.value.result != null) {
            refreshDualRouteLive()
        }
    }

    fun refreshDualRouteLive() {
        val result = _uiState.value.result ?: return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLiveLoading = true, liveErrorMessage = null)
            try {
                val stopsA = repository.getStopsForRouteVar(result.sideA.routeId, result.sideA.varId).first()
                val stopsB = repository.getStopsForRouteVar(result.sideB.routeId, result.sideB.varId).first()
                val targets = listOf(
                    RouteVariantPollingTarget(result.sideA.routeId, result.sideA.varId, stopsA),
                    RouteVariantPollingTarget(result.sideB.routeId, result.sideB.varId, stopsB)
                )
                // Unified polling via SharedStopCoalescer: shared stops are requested once per cycle
                val mapResults = repository.fetchMultiRouteVehicles(
                    targets = targets,
                    priorityRouteId = result.sideA.routeId
                )
                val resA = mapResults[result.sideA.routeId to result.sideA.varId]
                val resB = mapResults[result.sideB.routeId to result.sideB.varId]
                val vehiclesA = if (resA is NetworkResult.Success) resA.data.vehicles else emptyList()
                val vehiclesB = if (resB is NetworkResult.Success) resB.data.vehicles else emptyList()
                val summary = liveRaceCalculator.calculate(result, vehiclesA, vehiclesB)
                _uiState.value = _uiState.value.copy(
                    isLiveLoading = false,
                    liveSummary = summary,
                    liveErrorMessage = if (resA is NetworkResult.Error && resB is NetworkResult.Error) {
                        "Không tải được telemetry trực tiếp cho hai tuyến này."
                    } else null
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLiveLoading = false,
                    liveErrorMessage = e.localizedMessage ?: "Lỗi tải dữ liệu trực tiếp."
                )
            }
        }
    }

    fun toggleSaveCurrentPair() {
        val result = _uiState.value.result ?: return
        val pair = FavoriteRoutePair(
            routeAId = result.sideA.routeId,
            routeANo = result.sideA.routeNo,
            routeBId = result.sideB.routeId,
            routeBNo = result.sideB.routeNo,
            varAId = result.sideA.varId,
            varBId = result.sideB.varId,
            label = "So sánh ${result.sideA.routeNo} & ${result.sideB.routeNo}"
        )
        viewModelScope.launch {
            repository.toggleFavoriteRoutePair(pair)
            val savedNow = repository.getUserPreferences().first().favoriteRoutePairs.any { it.pairKey == pair.pairKey }
            _uiState.value = _uiState.value.copy(isPairSaved = savedNow)
        }
    }

    private fun maybeCompare() {
        val state = _uiState.value
        val a = state.sideA
        val b = state.sideB
        if (a == null || b == null) return

        compareJob?.cancel()
        _uiState.value = state.copy(isLoading = true, errorMessage = null)

        compareJob = viewModelScope.launch {
            try {
                val result = engine.compare(
                    RouteComparisonRequest(
                        routeA = a.routeId,
                        varA = a.varId,
                        routeB = b.routeId,
                        varB = b.varId
                    )
                )
                val savedNow = repository.getUserPreferences().first().favoriteRoutePairs.any {
                    it.pairKey == FavoriteRoutePair(result.sideA.routeId, result.sideA.routeNo, result.sideB.routeId, result.sideB.routeNo).pairKey
                }
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    result = result,
                    bundle = CompareMapGeoJsonConverter.toGeoJsonBundle(result),
                    warnings = result.warnings,
                    errorMessage = null,
                    isPairSaved = savedNow,
                    // Trust the engine's resolved variant over whatever the picker guessed.
                    sideA = _uiState.value.sideA?.withResolved(result.sideA),
                    sideB = _uiState.value.sideB?.withResolved(result.sideB)
                )
                refreshDualRouteLive()
            } catch (error: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    result = null,
                    bundle = CompareMapGeoJsonConverter.emptyBundle(),
                    warnings = emptyList(),
                    errorMessage = error.message ?: DEFAULT_ERROR
                )
            }
        }
    }

    private fun RouteSelection.withResolved(side: ComparisonSide?): RouteSelection {
        if (side == null) return this
        return copy(
            varId = side.varId,
            variantName = side.variantName,
            isOutbound = side.isOutbound
        )
    }

    companion object {
        const val ARG_ROUTE_A = "routeA"
        const val ARG_ROUTE_B = "routeB"
        const val ARG_VAR_A = "varA"
        const val ARG_VAR_B = "varB"
        const val UNSET = -1
        private const val DEFAULT_ERROR = "Không thể so sánh hai tuyến này."
    }
}
