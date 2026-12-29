package com.hcmcbustracker.feature.map

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hcmcbustracker.core.database.repository.BusRepository
import com.hcmcbustracker.core.model.ActiveFleetRegistry
import com.hcmcbustracker.core.model.ActiveVehicleSummary
import com.hcmcbustracker.core.model.BusStop
import com.hcmcbustracker.core.model.CompensationStatus
import com.hcmcbustracker.core.model.GpsFreshnessState
import com.hcmcbustracker.core.model.GpsLatencyCategory
import com.hcmcbustracker.core.model.LatLngPoint
import com.hcmcbustracker.core.model.LicensePlateNormalizer
import com.hcmcbustracker.core.model.NetworkResult
import com.hcmcbustracker.core.model.PollingDiagnosticsSnapshot
import com.hcmcbustracker.core.model.PositionCompensationEngine
import com.hcmcbustracker.core.model.PositionSource
import com.hcmcbustracker.core.model.PredictionFeedStatus
import com.hcmcbustracker.core.model.Route
import com.hcmcbustracker.core.model.RoutePath
import com.hcmcbustracker.core.model.RouteVariant
import com.hcmcbustracker.core.model.RouteVariantPollingTarget
import com.hcmcbustracker.core.model.RouteVehicleTelemetry
import com.hcmcbustracker.core.model.VehicleArrivalStatus
import com.hcmcbustracker.core.model.sortedByRouteNumber
import com.hcmcbustracker.core.routing.session.ActiveJourneySession
import com.hcmcbustracker.core.routing.session.ActiveJourneySessionHolder
import com.hcmcbustracker.feature.map.engine.InterpolatedVehiclePosition
import com.hcmcbustracker.feature.map.engine.VehicleInterpolationEngine
import com.hcmcbustracker.feature.map.tile.TileProvider
import com.hcmcbustracker.feature.map.tile.TileProviderManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

data class NearbyBusStop(
    val stop: BusStop,
    val distanceMeters: Double
)

data class RouteActiveVehicleUiModel(
    val telemetry: RouteVehicleTelemetry,
    val position: InterpolatedVehiclePosition
)

data class TrackedVehicleState(
    val routeId: Int,
    val varId: Int,
    val stopId: Int,
    val stopName: String = "",
    val plateNumber: String,
    val speedKmH: Double,
    val rawDistanceMeters: Double,
    val effectiveDistanceMeters: Double,
    val projectedDistanceMeters: Double,
    val etaSeconds: Int? = null,
    val timestampIso: String? = null,
    val gpsAgeSeconds: Long = 0L,
    val isGpsTimestampUnchanged: Boolean = false,
    val compensationStatus: CompensationStatus = CompensationStatus.LIVE_PROJECTED,
    val lat: Double,
    val lng: Double,
    val bearing: Float,
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val routeNo: String = "",
    val variantShortName: String = "",
    val selectedStopId: Int? = null,
    val selectedStopName: String? = null,
    val distanceToSelectedStopMeters: Double? = null,
    val nextStopId: Int? = null,
    val nextStopName: String? = null,
    val distanceToNextStopMeters: Double? = null,
    val etaToNextStopSeconds: Int? = null,
    val checkpointStopId: Int = stopId,
    val predictionTargetStopId: Int = stopId,
    val gpsTimestampMillis: Long? = null,
    val requestStartedAtMillis: Long = updatedAtMillis,
    val responseReceivedAtMillis: Long = updatedAtMillis,
    val predictionUpdatedAtMillis: Long = updatedAtMillis,
    val renderedAtMillis: Long = updatedAtMillis,
    val latencyCategory: GpsLatencyCategory = GpsLatencyCategory.UNKNOWN,
    val arrivalStatus: VehicleArrivalStatus = VehicleArrivalStatus.UNKNOWN,
    val positionSource: PositionSource = PositionSource.INTERPOLATED_ON_ROUTE,
    val hasValidHeading: Boolean = true,
    val isAgedAdaptiveProjection: Boolean = false
) {
    val distanceMeters: Double get() = effectiveDistanceMeters

    val networkLatencyMillis: Long
        get() = maxOf(0L, responseReceivedAtMillis - requestStartedAtMillis)

    val dataProcessingDelayMillis: Long
        get() = maxOf(0L, renderedAtMillis - responseReceivedAtMillis)

    val formattedGpsTime: String
        get() {
            val iso = timestampIso ?: return "--"
            return if (iso.contains("T")) iso.substringAfter("T").take(8) else iso.takeLast(8)
        }
}

enum class VehicleCameraMode {
    IDLE,
    FOCUS_VEHICLE,
    FOLLOW_VEHICLE,
    USER_CONTROLLED
}

enum class DualSlotStatus {
    LIVE,
    STALE,
    SIGNAL_LOST,
    LOADING
}

enum class DualCameraFocusMode {
    NONE,
    FOCUS_SLOT_1,
    FOCUS_SLOT_2,
    SHOW_BOTH,
    USER_CONTROLLED
}

data class DualTrackedBus(
    val slotIndex: Int,
    val vehicle: TrackedVehicleState,
    val status: DualSlotStatus = DualSlotStatus.LIVE,
    val consecutiveMisses: Int = 0
)

data class DualVehicleTrackingState(
    val slot1: DualTrackedBus? = null,
    val slot2: DualTrackedBus? = null,
    val cameraFocusMode: DualCameraFocusMode = DualCameraFocusMode.NONE,
    val cameraRequestId: Long = 0L,
    val isComparisonExpanded: Boolean = true
) {
    val isDualActive: Boolean get() = slot1 != null && slot2 != null
    val hasAnySlot: Boolean get() = slot1 != null || slot2 != null
    val trackedCount: Int get() = (if (slot1 != null) 1 else 0) + (if (slot2 != null) 1 else 0)
}

data class PickerRouteDiscoveryState(
    val routeId: Int = 0,
    val routeNo: String = "",
    val isLoading: Boolean = false,
    val discoveredVehicles: List<ActiveVehicleSummary> = emptyList(),
    val message: String? = null
)

data class MapUiState(
    val tileProvider: TileProvider = TileProvider.FPT_STIS,
    val stopsInViewport: List<BusStop> = emptyList(),
    val isZoomTooFar: Boolean = false,
    val selectedStop: BusStop? = null,
    val activeRoute: Route? = null,
    val activeVariant: RouteVariant? = null,
    val routeVariants: List<RouteVariant> = emptyList(),
    val activeRoutePath: RoutePath? = null,
    val activeRouteStops: List<BusStop> = emptyList(),
    val routeVehicles: List<RouteActiveVehicleUiModel> = emptyList(),
    val selectedVehiclePlate: String? = null,
    val routeVehicleFeedStatus: PredictionFeedStatus = PredictionFeedStatus.EMPTY,
    val routeLastUpdatedTime: String? = null,
    val userLocation: LatLng? = null,
    val userBearing: Float? = null,
    val userAccuracyMeters: Float? = null,
    val isLocationPermissionGranted: Boolean = false,
    val isUserLocationUnavailable: Boolean = false,
    val showStopsLayer: Boolean = true,
    val nearbyStops: List<NearbyBusStop> = emptyList(),
    val trackedVehicle: TrackedVehicleState? = null,
    val cameraMode: VehicleCameraMode = VehicleCameraMode.IDLE,
    val cameraFocusRequestId: Long = 0L,
    val cameraFollowRequestId: Long = 0L,
    val cameraWarningMessage: String? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val dualTracking: DualVehicleTrackingState = DualVehicleTrackingState()
)

@HiltViewModel
class MapViewModel @Inject constructor(
    private val repository: BusRepository,
    private val tileProviderManager: TileProviderManager,
    private val activeJourneySessionHolder: ActiveJourneySessionHolder
) : ViewModel() {

    constructor(
        repository: BusRepository,
        tileProviderManager: TileProviderManager
    ) : this(
        repository = repository,
        tileProviderManager = tileProviderManager,
        activeJourneySessionHolder = ActiveJourneySessionHolder()
    )

    val activeJourneySession: StateFlow<ActiveJourneySession?> = activeJourneySessionHolder.session

    fun selectJourneyLeg(index: Int) {
        activeJourneySessionHolder.selectLeg(index)
    }

    fun clearActiveJourney() {
        activeJourneySessionHolder.clear()
    }

    companion object {
        private const val MIN_POLL_INTERVAL_MS = 10_000L
        private const val DEFAULT_POLL_INTERVAL_MS = 15_000L
        private const val MAX_BACKOFF_INTERVAL_MS = 120_000L
        internal const val FOLLOW_SIGNIFICANT_MOVE_METERS = 12.0
    }

    private val _stopsInViewport = MutableStateFlow<List<BusStop>>(emptyList())
    private val _isZoomTooFar = MutableStateFlow(false)
    private val _selectedStop = MutableStateFlow<BusStop?>(null)
    private val _activeRoute = MutableStateFlow<Route?>(null)
    private val _activeVariant = MutableStateFlow<RouteVariant?>(null)
    private val _routeVariants = MutableStateFlow<List<RouteVariant>>(emptyList())
    private val _activeRoutePath = MutableStateFlow<RoutePath?>(null)
    private val _activeRouteStops = MutableStateFlow<List<BusStop>>(emptyList())
    private val _routeVehicles = MutableStateFlow<List<RouteActiveVehicleUiModel>>(emptyList())
    private val _selectedVehiclePlate = MutableStateFlow<String?>(null)
    private val _routeVehicleFeedStatus = MutableStateFlow(PredictionFeedStatus.EMPTY)
    private val _routeLastUpdatedTime = MutableStateFlow<String?>(null)
    private val _userLocation = MutableStateFlow<LatLng?>(null)
    private val _userBearing = MutableStateFlow<Float?>(null)
    private val _userAccuracyMeters = MutableStateFlow<Float?>(null)
    private val _isLocationPermissionGranted = MutableStateFlow(false)
    private val _isUserLocationUnavailable = MutableStateFlow(false)
    private val _showStopsLayer = MutableStateFlow(true)
    private val _nearbyStops = MutableStateFlow<List<NearbyBusStop>>(emptyList())
    private val _trackedVehicle = MutableStateFlow<TrackedVehicleState?>(null)
    private val _cameraMode = MutableStateFlow(VehicleCameraMode.IDLE)
    private val _cameraFocusRequestId = MutableStateFlow(0L)
    private val _cameraFollowRequestId = MutableStateFlow(0L)
    private val _cameraWarningMessage = MutableStateFlow<String?>(null)
    private val _isLoading = MutableStateFlow(false)
    private val _errorMessage = MutableStateFlow<String?>(null)
    private val _dualTracking = MutableStateFlow(DualVehicleTrackingState())
    private val _pickerDiscovery = MutableStateFlow<PickerRouteDiscoveryState?>(null)

    val observedFleet: StateFlow<List<ActiveVehicleSummary>> = ActiveFleetRegistry.fleetVersion
        .map { ActiveFleetRegistry.getAllActiveVehicles() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = ActiveFleetRegistry.getAllActiveVehicles()
        )

    val allRoutesForPicker: StateFlow<List<Route>> = repository.getAllRoutes()
        .map { it.sortedByRouteNumber() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val pickerDiscovery: StateFlow<PickerRouteDiscoveryState?> = _pickerDiscovery.asStateFlow()

    var savedCameraPosition: CameraPosition? = null
    private var lastFollowTargetLatLng: LatLng? = null
    private var stopsJob: Job? = null
    private var cameraDebounceJob: Job? = null
    private var currentCachedBounds: LatLngBounds? = null
    private var routeJob: Job? = null
    private var dualAssignSlot1Job: Job? = null
    private var dualAssignSlot2Job: Job? = null
    private var pickerDiscoveryJob: Job? = null
    private var routePollingJob: Job? = null
    private var activePollingRouteVar: Pair<Int, Int>? = null
    private var activePolledTargetKeys: Set<Pair<Int, Int>> = emptySet()
    private var isMapInForeground = false

    val isPollingActive: Boolean
        get() = routePollingJob?.isActive == true

    val isForegroundActive: Boolean
        get() = isMapInForeground
    private var basePollIntervalMs: Long = DEFAULT_POLL_INTERVAL_MS
    internal var computeDispatcher: CoroutineDispatcher = Dispatchers.Default
    internal var backoffJitterProvider: () -> Double = { kotlin.random.Random.Default.nextDouble() }

    val pollingDiagnostics: StateFlow<PollingDiagnosticsSnapshot> = repository.observePollingDiagnostics()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = PollingDiagnosticsSnapshot()
        )

    // Preserved user-selected stop when arriving from StopPredictionScreen so route polling never overwrites it
    private var focusedSelectedStopId: Int? = null
    private var focusedSelectedStopName: String? = null

    // Per-variant caches shared cleanly across single-route and dual-vehicle polling
    private val variantGeometryCache = HashMap<Pair<Int, Int>, Pair<RoutePath, List<BusStop>>>()
    private val variantMetaCache = HashMap<Pair<Int, Int>, Pair<String, String>>()
    private val previousTelemetryByRouteVar = HashMap<Pair<Int, Int>, LinkedHashMap<String, RouteVehicleTelemetry>>()
    private val previousInterpolatedByRouteVar = HashMap<Pair<Int, Int>, LinkedHashMap<String, InterpolatedVehiclePosition>>()

    init {
        viewModelScope.launch {
            repository.getUserPreferences().collect { prefs ->
                basePollIntervalMs = (prefs.pollingIntervalSeconds * 1000L).coerceIn(MIN_POLL_INTERVAL_MS, MAX_BACKOFF_INTERVAL_MS)
            }
        }
    }

    private data class DisplayStateParams(
        val tileProvider: TileProvider,
        val stopsInViewport: List<BusStop>,
        val isZoomTooFar: Boolean,
        val selectedStop: BusStop?
    )

    private val displayStateFlow = combine(
        tileProviderManager.currentProvider,
        _stopsInViewport,
        _isZoomTooFar,
        _selectedStop
    ) { provider, stops, zoomTooFar, selectedStop ->
        DisplayStateParams(provider, stops, zoomTooFar, selectedStop)
    }

    private data class RouteStateParams(
        val activeRoute: Route?,
        val activeVariant: RouteVariant?,
        val routeVariants: List<RouteVariant>,
        val activeRoutePath: RoutePath?,
        val activeRouteStops: List<BusStop>
    )

    private val routeStateFlow = combine(
        _activeRoute,
        _activeVariant,
        _routeVariants,
        _activeRoutePath,
        _activeRouteStops
    ) { route, variant, variants, path, stops ->
        RouteStateParams(route, variant, variants, path, stops)
    }

    private data class RouteFleetParams(
        val routeVehicles: List<RouteActiveVehicleUiModel>,
        val selectedVehiclePlate: String?,
        val feedStatus: PredictionFeedStatus,
        val lastUpdatedTime: String?
    )

    private val routeFleetFlow = combine(
        _routeVehicles,
        _selectedVehiclePlate,
        _routeVehicleFeedStatus,
        _routeLastUpdatedTime
    ) { vehicles, selectedPlate, status, time ->
        RouteFleetParams(vehicles, selectedPlate, status, time)
    }

    private data class StatusParams(
        val userLocation: LatLng?,
        val userBearing: Float?,
        val userAccuracyMeters: Float?,
        val isPermissionGranted: Boolean,
        val isUserLocationUnavailable: Boolean,
        val showStopsLayer: Boolean,
        val nearbyStops: List<NearbyBusStop>,
        val trackedVehicle: TrackedVehicleState?,
        val cameraMode: VehicleCameraMode,
        val cameraFocusRequestId: Long,
        val cameraFollowRequestId: Long,
        val cameraWarningMessage: String?,
        val isLoading: Boolean,
        val errorMessage: String?
    )

    private data class CameraControlParams(
        val mode: VehicleCameraMode,
        val focusRequestId: Long,
        val followRequestId: Long,
        val warningMessage: String?
    )

    private val cameraControlFlow = combine(
        _cameraMode,
        _cameraFocusRequestId,
        _cameraFollowRequestId,
        _cameraWarningMessage
    ) { mode, focusReqId, followReqId, warning ->
        CameraControlParams(mode, focusReqId, followReqId, warning)
    }

    private val statusFlow = combine(
        combine(
            _userLocation,
            _userBearing,
            _userAccuracyMeters,
            _isLocationPermissionGranted,
            _isUserLocationUnavailable
        ) { loc, bearing, acc, perm, unavail ->
            Tuple5(loc, bearing, acc, perm, unavail)
        },
        _showStopsLayer,
        _nearbyStops,
        combine(_trackedVehicle, _isLoading, _errorMessage) { vehicle, loading, error ->
            Triple(vehicle, loading, error)
        },
        cameraControlFlow
    ) { locTuple, showStops, nearby, (vehicle, loading, error), cam ->
        StatusParams(
            userLocation = locTuple.first,
            userBearing = locTuple.second,
            userAccuracyMeters = locTuple.third,
            isPermissionGranted = locTuple.fourth,
            isUserLocationUnavailable = locTuple.fifth,
            showStopsLayer = showStops,
            nearbyStops = nearby,
            trackedVehicle = vehicle,
            cameraMode = cam.mode,
            cameraFocusRequestId = cam.focusRequestId,
            cameraFollowRequestId = cam.followRequestId,
            cameraWarningMessage = cam.warningMessage,
            isLoading = loading,
            errorMessage = error
        )
    }

    private data class Tuple5<A, B, C, D, E>(val first: A, val second: B, val third: C, val fourth: D, val fifth: E)

    val uiState: StateFlow<MapUiState> = combine(
        displayStateFlow,
        routeStateFlow,
        routeFleetFlow,
        statusFlow,
        _dualTracking
    ) { display, routeParams, fleet, status, dual ->
        MapUiState(
            tileProvider = display.tileProvider,
            stopsInViewport = display.stopsInViewport,
            isZoomTooFar = display.isZoomTooFar,
            selectedStop = display.selectedStop,
            activeRoute = routeParams.activeRoute,
            activeVariant = routeParams.activeVariant,
            routeVariants = routeParams.routeVariants,
            activeRoutePath = routeParams.activeRoutePath,
            activeRouteStops = routeParams.activeRouteStops,
            routeVehicles = fleet.routeVehicles,
            selectedVehiclePlate = fleet.selectedVehiclePlate,
            routeVehicleFeedStatus = fleet.feedStatus,
            routeLastUpdatedTime = fleet.lastUpdatedTime,
            userLocation = status.userLocation,
            userBearing = status.userBearing,
            userAccuracyMeters = status.userAccuracyMeters,
            isLocationPermissionGranted = status.isPermissionGranted,
            isUserLocationUnavailable = status.isUserLocationUnavailable,
            showStopsLayer = status.showStopsLayer,
            nearbyStops = status.nearbyStops,
            trackedVehicle = status.trackedVehicle,
            cameraMode = status.cameraMode,
            cameraFocusRequestId = status.cameraFocusRequestId,
            cameraFollowRequestId = status.cameraFollowRequestId,
            cameraWarningMessage = status.cameraWarningMessage,
            isLoading = status.isLoading,
            errorMessage = status.errorMessage,
            dualTracking = dual
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MapUiState()
    )

    fun setTileProvider(provider: TileProvider) {
        tileProviderManager.setTileProvider(provider)
    }

    fun onMapResumed() {
        isMapInForeground = true
        val route = _activeRoute.value
        val variant = _activeVariant.value
        if ((route != null && variant != null) || _dualTracking.value.hasAnySlot) {
            ensureUnifiedPollingRunning()
        }
    }

    fun onMapPaused() {
        isMapInForeground = false
        routePollingJob?.cancel()
        routePollingJob = null
        activePollingRouteVar = null
    }

    fun onCameraIdle(bounds: LatLngBounds, zoom: Double) {
        cameraDebounceJob?.cancel()
        stopsJob?.cancel()

        if (zoom < 13.5) {
            _isZoomTooFar.value = true
            _stopsInViewport.value = emptyList()
            currentCachedBounds = null
            return
        }
        _isZoomTooFar.value = false

        if (_activeRouteStops.value.isNotEmpty()) {
            return
        }

        val cached = currentCachedBounds
        if (cached != null &&
            bounds.latitudeNorth <= cached.latitudeNorth &&
            bounds.latitudeSouth >= cached.latitudeSouth &&
            bounds.longitudeEast <= cached.longitudeEast &&
            bounds.longitudeWest >= cached.longitudeWest
        ) {
            return
        }

        cameraDebounceJob = viewModelScope.launch {
            delay(250L)
            val latSpan = bounds.latitudeNorth - bounds.latitudeSouth
            val lngSpan = bounds.longitudeEast - bounds.longitudeWest
            val margin = 0.25
            val expandedBounds = LatLngBounds.from(
                bounds.latitudeNorth + margin * latSpan,
                bounds.longitudeEast + margin * lngSpan,
                bounds.latitudeSouth - margin * latSpan,
                bounds.longitudeWest - margin * lngSpan
            )
            currentCachedBounds = expandedBounds

            stopsJob = viewModelScope.launch {
                repository.getStopsInBounds(
                    minLat = expandedBounds.latitudeSouth,
                    maxLat = expandedBounds.latitudeNorth,
                    minLng = expandedBounds.longitudeWest,
                    maxLng = expandedBounds.longitudeEast
                ).collect { stops ->
                    _stopsInViewport.value = stops
                }
            }
        }
    }

    fun selectStop(stop: BusStop) {
        _selectedStop.value = stop
    }

    fun selectStopById(stopId: Int) {
        viewModelScope.launch {
            val stop = repository.getStopById(stopId).firstOrNull()
            _selectedStop.value = stop
        }
    }

    fun clearSelectedStop() {
        _selectedStop.value = null
    }

    fun loadRoute(routeId: Int, preferredVarId: Int? = null) {
        routeJob?.cancel()
        stopRouteWidePollingAndClearFleet()
        focusedSelectedStopId = null
        focusedSelectedStopName = null
        _trackedVehicle.value = null
        _selectedVehiclePlate.value = null
        lastFollowTargetLatLng = null
        _cameraMode.value = VehicleCameraMode.IDLE
        _cameraWarningMessage.value = null

        routeJob = viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null
            repository.ensureInitialStaticDatasetLoaded()

            var route = repository.getRouteById(routeId).firstOrNull()
            var variants = repository.getVariantsForRoute(routeId).firstOrNull() ?: emptyList()

            if (variants.isEmpty()) {
                repository.syncRouteDetailAndVariants(routeId)
                route = repository.getRouteById(routeId).firstOrNull()
                variants = repository.getVariantsForRoute(routeId).firstOrNull() ?: emptyList()
            }

            _activeRoute.value = route
            _routeVariants.value = variants

            val targetVariant = if (preferredVarId != null) {
                variants.firstOrNull { it.id == preferredVarId }
            } else null
                ?: variants.firstOrNull { it.isOutbound }
                ?: variants.firstOrNull()

            _activeVariant.value = targetVariant

            if (targetVariant != null) {
                loadVariantDetails(routeId, targetVariant.id)
                _isLoading.value = false
                if (isMapInForeground) {
                    startRouteWideVehiclePolling(routeId, targetVariant.id)
                }
            } else {
                _isLoading.value = false
            }
        }
    }

    fun switchVariant(variantId: Int) {
        val variant = _routeVariants.value.firstOrNull { it.id == variantId } ?: return
        val routeId = _activeRoute.value?.id ?: return
        _activeVariant.value = variant

        // Reset old variant's vehicles strictly so directions are never mixed
        stopRouteWidePollingAndClearFleet()
        focusedSelectedStopId = null
        focusedSelectedStopName = null
        _trackedVehicle.value = null
        _selectedVehiclePlate.value = null
        lastFollowTargetLatLng = null
        _cameraMode.value = VehicleCameraMode.IDLE
        _cameraWarningMessage.value = null

        routeJob?.cancel()
        routeJob = viewModelScope.launch {
            loadVariantDetails(routeId, variant.id)
            if (isMapInForeground) {
                startRouteWideVehiclePolling(routeId, variant.id)
            }
        }
    }

    fun toggleRouteDirection() {
        val currentVar = _activeVariant.value ?: return
        val otherVar = _routeVariants.value.firstOrNull { it.id != currentVar.id } ?: return
        switchVariant(otherVar.id)
    }

    fun clearRoute() {
        routeJob?.cancel()
        stopRouteWidePollingAndClearFleet()
        focusedSelectedStopId = null
        focusedSelectedStopName = null
        _activeRoute.value = null
        _activeVariant.value = null
        _routeVariants.value = emptyList()
        _activeRoutePath.value = null
        _activeRouteStops.value = emptyList()
        _trackedVehicle.value = null
        _selectedVehiclePlate.value = null
        lastFollowTargetLatLng = null
        _cameraMode.value = VehicleCameraMode.IDLE
        _cameraWarningMessage.value = null
        if (isMapInForeground && _dualTracking.value.hasAnySlot) {
            ensureUnifiedPollingRunning()
        }
    }

    private fun stopRouteWidePollingAndClearFleet() {
        val oldActiveKey = activePollingRouteVar
        routePollingJob?.cancel()
        routePollingJob = null
        activePollingRouteVar = null
        _routeVehicles.value = emptyList()
        if (oldActiveKey != null) {
            val s1Key = _dualTracking.value.slot1?.vehicle?.let { it.routeId to it.varId }
            val s2Key = _dualTracking.value.slot2?.vehicle?.let { it.routeId to it.varId }
            if (oldActiveKey != s1Key && oldActiveKey != s2Key) {
                previousTelemetryByRouteVar.remove(oldActiveKey)
                previousInterpolatedByRouteVar.remove(oldActiveKey)
            }
        }
        _routeVehicleFeedStatus.value = PredictionFeedStatus.EMPTY
    }

    private suspend fun loadVariantDetails(routeId: Int, varId: Int) {
        _isLoading.value = true
        val localStops = repository.getStopsForRouteVar(routeId, varId).firstOrNull() ?: emptyList()
        val stops = if (localStops.isNotEmpty()) {
            localStops
        } else {
            repository.syncStopsForRouteVar(routeId, varId)
            repository.getStopsForRouteVar(routeId, varId).firstOrNull() ?: emptyList()
        }

        val localPath = repository.getRoutePath(routeId, varId).firstOrNull()
        val path = if (localPath != null && localPath.points.size >= 2) {
            localPath
        } else {
            repository.ensureRoutePath(routeId, varId)
            repository.getRoutePath(routeId, varId).firstOrNull()
        }

        if (path != null && stops.isNotEmpty()) {
            variantGeometryCache[routeId to varId] = path to stops
        }
        val r = _activeRoute.value
        val v = _activeVariant.value
        if (r != null && v != null && r.id == routeId && v.id == varId) {
            variantMetaCache[routeId to varId] = r.routeNo to v.shortName
        }

        _activeRoutePath.value = path
        _activeRouteStops.value = stops
        _isLoading.value = false
    }

    /**
     * Periodically discovers and positions all active buses along the active route variant
     * AND any pinned Dual Tracking slots using ONE shared polling loop (zero duplicate calls).
     */
    fun startRouteWideVehiclePolling(routeId: Int, varId: Int) {
        val requestedKey = routeId to varId
        if (activePollingRouteVar == requestedKey && routePollingJob?.isActive == true) {
            return
        }
        val curPath = _activeRoutePath.value
        val curStops = _activeRouteStops.value
        if (curPath != null && curStops.isNotEmpty()) {
            variantGeometryCache[requestedKey] = curPath to curStops
        }
        val curRoute = _activeRoute.value
        val curVar = _activeVariant.value
        if (curRoute != null && curVar != null && curRoute.id == routeId && curVar.id == varId) {
            variantMetaCache[requestedKey] = curRoute.routeNo to curVar.shortName
        }

        routePollingJob?.cancel()
        activePollingRouteVar = requestedKey
        launchUnifiedPollingJob()
    }

    private fun ensureUnifiedPollingRunning(newTargetKey: Pair<Int, Int>? = null) {
        val route = _activeRoute.value
        val variant = _activeVariant.value
        if (route != null && variant != null) {
            val activeKey = route.id to variant.id
            if (newTargetKey != null && newTargetKey != activeKey && newTargetKey !in activePolledTargetKeys) {
                routePollingJob?.cancel()
                routePollingJob = null
            }
            startRouteWideVehiclePolling(route.id, variant.id)
            return
        }
        if (!_dualTracking.value.hasAnySlot) return
        if (routePollingJob?.isActive == true) {
            if (newTargetKey != null && newTargetKey !in activePolledTargetKeys) {
                routePollingJob?.cancel()
                routePollingJob = null
            } else {
                return
            }
        }
        activePollingRouteVar = null
        launchUnifiedPollingJob()
    }

    private fun launchUnifiedPollingJob() {
        routePollingJob = viewModelScope.launch {
            var consecutiveFailures = 0
            while (isActive) {
                val activeRouteObj = _activeRoute.value
                val activeVarObj = _activeVariant.value
                val activeKey = if (activeRouteObj != null && activeVarObj != null) {
                    activeRouteObj.id to activeVarObj.id
                } else {
                    activePollingRouteVar
                }
                val dual = _dualTracking.value

                val uniqueKeys = LinkedHashSet<Pair<Int, Int>>(3).apply {
                    if (activeKey != null) add(activeKey)
                    dual.slot1?.vehicle?.let { add(it.routeId to it.varId) }
                    dual.slot2?.vehicle?.let { add(it.routeId to it.varId) }
                }.toList()

                if (uniqueKeys.isEmpty()) {
                    activePolledTargetKeys = emptySet()
                    break
                }
                activePolledTargetKeys = uniqueKeys.toSet()

                if (activeKey != null && _routeVehicles.value.isEmpty()) {
                    _routeVehicleFeedStatus.value = PredictionFeedStatus.LOADING
                }

                // Resolve (RoutePath, List<BusStop>) for every unique variant key
                val validTargets = ArrayList<Pair<Pair<Int, Int>, Pair<RoutePath, List<BusStop>>>>(uniqueKeys.size)
                for (key in uniqueKeys) {
                    val geom = if (key == activeKey && _activeRoutePath.value != null && _activeRouteStops.value.isNotEmpty()) {
                        (_activeRoutePath.value!! to _activeRouteStops.value).also {
                            variantGeometryCache[key] = it
                        }
                    } else {
                        variantGeometryCache[key] ?: loadVariantGeometryForPolling(key.first, key.second)
                    }
                    if (geom != null && geom.first.points.size >= 2 && geom.second.isNotEmpty()) {
                        validTargets.add(key to geom)
                    }
                }

                var nextDelayMs = basePollIntervalMs

                if (validTargets.isNotEmpty()) {
                    val responsesByKey: Map<Pair<Int, Int>, NetworkResult<com.hcmcbustracker.core.model.RouteVehicleAggregator.DeduplicationResult>> =
                        if (validTargets.size == 1) {
                            val (singleKey, singleGeom) = validTargets[0]
                            val prevMap = previousTelemetryByRouteVar.getOrPut(singleKey) { LinkedHashMap() }
                            val res = repository.fetchRouteVariantVehicles(
                                routeId = singleKey.first,
                                varId = singleKey.second,
                                routeStops = singleGeom.second,
                                previousVehicles = prevMap
                            )
                            mapOf(singleKey to res)
                        } else {
                            val targets = validTargets.map { (k, g) ->
                                RouteVariantPollingTarget(
                                    routeId = k.first,
                                    varId = k.second,
                                    routeStops = g.second
                                )
                            }
                            val priority = activeKey?.first ?: dual.slot1?.vehicle?.routeId
                            repository.fetchMultiRouteVehicles(
                                targets = targets,
                                priorityRouteId = priority,
                                previousByRouteVar = previousTelemetryByRouteVar
                            )
                        }

                    var anyErrorResult: NetworkResult.Error? = null
                    val sdf = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
                    val updatedModelsByKey = HashMap<Pair<Int, Int>, List<RouteActiveVehicleUiModel>>(validTargets.size)
                    val erroredKeys = HashSet<Pair<Int, Int>>()

                    for ((key, geom) in validTargets) {
                        val res = responsesByKey[key] ?: continue
                        when (res) {
                            is NetworkResult.Success -> {
                                consecutiveFailures = 0
                                val vehiclesTelemetry = res.data.vehicles
                                val updatedModels = withContext(computeDispatcher) {
                                    interpolateFleetForVariant(
                                        variantKey = key,
                                        vehiclesTelemetry = vehiclesTelemetry,
                                        path = geom.first,
                                        stops = geom.second
                                    )
                                }
                                updatedModelsByKey[key] = updatedModels

                                val meta = variantMetaCache[key]
                                    ?: if (key == activeKey && activeRouteObj != null && activeVarObj != null) {
                                        activeRouteObj.routeNo to activeVarObj.shortName
                                    } else null
                                if (meta != null) {
                                    ActiveFleetRegistry.recordFleet(
                                        telemetries = vehiclesTelemetry,
                                        routeNo = meta.first,
                                        routeName = if (key == activeKey) activeRouteObj?.name.orEmpty() else "",
                                        directionName = meta.second
                                    )
                                }

                                if (key == activeKey) {
                                    _routeVehicles.value = updatedModels
                                    _routeLastUpdatedTime.value = sdf.format(Date())
                                    _routeVehicleFeedStatus.value = when {
                                        updatedModels.isEmpty() -> PredictionFeedStatus.EMPTY
                                        updatedModels.all { it.telemetry.freshnessState == GpsFreshnessState.STALE } -> PredictionFeedStatus.STALE
                                        else -> PredictionFeedStatus.LIVE
                                    }

                                    val selectedPlate = _selectedVehiclePlate.value
                                    if (selectedPlate != null) {
                                        updatedModels.firstOrNull {
                                            it.telemetry.plateNumber.equals(selectedPlate, ignoreCase = true) ||
                                                it.telemetry.formattedPlate.equals(selectedPlate, ignoreCase = true)
                                        }?.let { activeModel ->
                                            val updatedTracked = activeModel.toTrackedVehicleState()
                                            _trackedVehicle.value = updatedTracked
                                            if (_cameraMode.value == VehicleCameraMode.FOLLOW_VEHICLE) {
                                                if (isValidCoordinate(updatedTracked.lat, updatedTracked.lng)) {
                                                    val prevTarget = lastFollowTargetLatLng
                                                    val movedMeters = if (prevTarget != null) {
                                                        VehicleInterpolationEngine.computeDistanceMeters(
                                                            LatLngPoint(prevTarget.latitude, prevTarget.longitude),
                                                            LatLngPoint(updatedTracked.lat, updatedTracked.lng)
                                                        )
                                                    } else {
                                                        Double.MAX_VALUE
                                                    }
                                                    if (movedMeters >= FOLLOW_SIGNIFICANT_MOVE_METERS) {
                                                        lastFollowTargetLatLng = LatLng(updatedTracked.lat, updatedTracked.lng)
                                                        _cameraFollowRequestId.value += 1L
                                                    }
                                                } else {
                                                    _cameraWarningMessage.value =
                                                        "Tọa độ xe ${updatedTracked.plateNumber} không hợp lệ"
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            is NetworkResult.Error -> {
                                anyErrorResult = res
                                erroredKeys.add(key)
                                if (key == activeKey) {
                                    _routeVehicleFeedStatus.value = if (_routeVehicles.value.isNotEmpty()) {
                                        PredictionFeedStatus.STALE
                                    } else {
                                        PredictionFeedStatus.API_ERROR
                                    }
                                }
                            }
                            is NetworkResult.Loading -> {}
                        }
                    }

                    // Independently synchronize Slot 1 & Slot 2 from this poll cycle
                    syncDualSlotsAfterPoll(
                        polledKeys = validTargets.map { it.first }.toSet(),
                        updatedModelsByKey = updatedModelsByKey,
                        erroredKeys = erroredKeys
                    )

                    if (anyErrorResult != null) {
                        consecutiveFailures++
                        val rand = backoffJitterProvider().coerceIn(0.0, 1.0)
                        nextDelayMs = if (anyErrorResult.retryAfterSeconds != null) {
                            val retryMs = (anyErrorResult.retryAfterSeconds!! * 1000L)
                                .coerceIn(MIN_POLL_INTERVAL_MS, MAX_BACKOFF_INTERVAL_MS)
                            (retryMs + (rand * 950.0).toLong()).coerceAtMost(MAX_BACKOFF_INTERVAL_MS)
                        } else {
                            val factor = 1L shl (consecutiveFailures - 1).coerceAtMost(3)
                            val rawBackoff = (basePollIntervalMs * factor).coerceAtMost(MAX_BACKOFF_INTERVAL_MS)
                            val jitter = ((rand * 2.0 - 1.0) * 0.15 * rawBackoff).toLong()
                            (rawBackoff + jitter).coerceIn(MIN_POLL_INTERVAL_MS, MAX_BACKOFF_INTERVAL_MS)
                        }
                    }
                }

                delay(nextDelayMs)
            }
        }
    }

    private suspend fun loadVariantGeometryForPolling(routeId: Int, varId: Int): Pair<RoutePath, List<BusStop>>? {
        val localStops = repository.getStopsForRouteVar(routeId, varId).firstOrNull() ?: emptyList()
        val stops = if (localStops.isNotEmpty()) {
            localStops
        } else {
            repository.syncStopsForRouteVar(routeId, varId)
            repository.getStopsForRouteVar(routeId, varId).firstOrNull() ?: emptyList()
        }
        val localPath = repository.getRoutePath(routeId, varId).firstOrNull()
        val path = if (localPath != null && localPath.points.size >= 2) {
            localPath
        } else {
            repository.ensureRoutePath(routeId, varId)
            repository.getRoutePath(routeId, varId).firstOrNull()
        }
        if (path == null || path.points.size < 2 || stops.isEmpty()) return null
        val pair = path to stops
        variantGeometryCache[routeId to varId] = pair
        if (!variantMetaCache.containsKey(routeId to varId)) {
            val r = repository.getRouteById(routeId).firstOrNull()
            val v = repository.getVariantsForRoute(routeId).firstOrNull()?.firstOrNull { it.id == varId }
            if (r != null) {
                variantMetaCache[routeId to varId] = r.routeNo to (v?.shortName.orEmpty())
            }
        }
        return pair
    }

    private fun interpolateFleetForVariant(
        variantKey: Pair<Int, Int>,
        vehiclesTelemetry: List<RouteVehicleTelemetry>,
        path: RoutePath,
        stops: List<BusStop>
    ): List<RouteActiveVehicleUiModel> {
        val prevTelemetryMap = previousTelemetryByRouteVar.getOrPut(variantKey) { LinkedHashMap() }
        val prevInterpolatedMap = previousInterpolatedByRouteVar.getOrPut(variantKey) { LinkedHashMap() }
        val stopById = stops.associateBy { it.id }
        val resultList = ArrayList<RouteActiveVehicleUiModel>(vehiclesTelemetry.size)
        val nowMillis = System.currentTimeMillis()
        val selectedForVariant = if (variantKey == (_activeRoute.value?.id?.let { rid ->
                _activeVariant.value?.id?.let { vid -> rid to vid }
            })
        ) focusedSelectedStopId else null

        for (rawTelemetry in vehiclesTelemetry) {
            val telemetry = rawTelemetry.copy(
                selectedStopId = selectedForVariant,
                renderedAtMillis = nowMillis
            )
            val plateKey = telemetry.plateNumber.trim().uppercase()
            prevTelemetryMap[plateKey] = telemetry

            val stop = stopById[telemetry.predictionTargetStopId] ?: continue
            val prevPos = prevInterpolatedMap[plateKey]
            val isFrozen = telemetry.consecutiveUnchangedPolls >= 2

            // Hold coordinates steady when EBMS dts tick did not change, while transparently
            // updating gpsAgeSeconds, latencyCategory, arrivalStatus, and render timestamp.
            val interpolated = if (telemetry.isGpsTimestampUnchanged &&
                prevPos != null &&
                prevPos.gpsTimestampMillis == telemetry.gpsTimestampMillis &&
                prevPos.targetStopId == telemetry.predictionTargetStopId &&
                prevPos.selectedStopId == selectedForVariant
            ) {
                val updatedAge = telemetry.computeGpsAgeSeconds(nowMillis)
                val updatedCategory = PositionCompensationEngine.classifyGpsLatency(updatedAge)
                val targetDistForStatus = prevPos.distanceToSelectedStopMeters
                    ?: prevPos.distanceToNextStopMeters
                    ?: prevPos.effectiveDistanceMeters
                val updatedArrivalStatus = PositionCompensationEngine.evaluateArrivalStatus(
                    distanceToTargetStopMeters = targetDistForStatus,
                    speedKmH = telemetry.speedKmH,
                    etaSeconds = prevPos.etaToNextStopSeconds,
                    gpsAgeSeconds = updatedAge,
                    isDirectionValid = true,
                    hasValidGeometry = true
                )
                prevPos.copy(
                    gpsAgeSeconds = updatedAge,
                    latencyCategory = updatedCategory,
                    arrivalStatus = updatedArrivalStatus,
                    updatedAtMillis = nowMillis
                )
            } else {
                VehicleInterpolationEngine.interpolatePosition(
                    polylinePoints = path.points,
                    targetStopLocation = LatLngPoint(stop.lat, stop.lng),
                    targetStopId = telemetry.predictionTargetStopId,
                    distanceToStopMeters = telemetry.rawDistanceMeters,
                    plateNumber = telemetry.plateNumber,
                    speedKmH = telemetry.speedKmH,
                    timestampIso = telemetry.gpsTimestampIso,
                    responseReceivedAtMillis = telemetry.responseReceivedAtMillis,
                    currentTimeMillis = nowMillis,
                    routeStops = stops,
                    previousPosition = if (telemetry.isGpsTimestampUnchanged) null else prevPos,
                    selectedStopId = selectedForVariant,
                    rawEtaSeconds = telemetry.etaSeconds,
                    isDirectionValid = true,
                    allowAdaptiveExtendedProjection = true,
                    isGpsTimestampFrozen = isFrozen
                )
            }

            if (interpolated != null) {
                val renderedTelemetry = telemetry.copy(
                    renderedAtMillis = System.currentTimeMillis(),
                    latencyCategory = interpolated.latencyCategory
                )
                prevTelemetryMap[plateKey] = renderedTelemetry
                prevInterpolatedMap[plateKey] = interpolated
                resultList.add(RouteActiveVehicleUiModel(telemetry = renderedTelemetry, position = interpolated))
            }
        }
        return resultList
    }

    fun selectRouteVehicle(plate: String) {
        val match = _routeVehicles.value.firstOrNull {
            it.telemetry.plateNumber.equals(plate, ignoreCase = true) ||
                it.telemetry.formattedPlate.equals(plate, ignoreCase = true)
        } ?: return

        focusedSelectedStopId = null
        focusedSelectedStopName = null
        _selectedVehiclePlate.value = match.telemetry.plateNumber
        _selectedStop.value = null
        val tracked = match.toTrackedVehicleState()
        _trackedVehicle.value = tracked

        if (isValidCoordinate(tracked.lat, tracked.lng)) {
            _cameraWarningMessage.value = null
            lastFollowTargetLatLng = LatLng(tracked.lat, tracked.lng)
            _cameraMode.value = VehicleCameraMode.FOCUS_VEHICLE
            _cameraFocusRequestId.value += 1L
        } else {
            lastFollowTargetLatLng = null
            _cameraMode.value = VehicleCameraMode.IDLE
            _cameraWarningMessage.value = "Chưa có tọa độ hợp lệ cho xe ${tracked.plateNumber}"
        }
    }

    fun enableVehicleAutoFollow() {
        val tracked = _trackedVehicle.value ?: return
        if (isValidCoordinate(tracked.lat, tracked.lng)) {
            _cameraWarningMessage.value = null
            lastFollowTargetLatLng = LatLng(tracked.lat, tracked.lng)
            _cameraMode.value = VehicleCameraMode.FOLLOW_VEHICLE
            _cameraFocusRequestId.value += 1L
        } else {
            _cameraWarningMessage.value = "Chưa có tọa độ hợp lệ để theo dõi xe ${tracked.plateNumber}"
        }
    }

    fun toggleVehicleAutoFollow() {
        when (_cameraMode.value) {
            VehicleCameraMode.FOLLOW_VEHICLE -> _cameraMode.value = VehicleCameraMode.USER_CONTROLLED
            else -> enableVehicleAutoFollow()
        }
    }

    fun onUserMapGesture() {
        if (_cameraMode.value == VehicleCameraMode.FOLLOW_VEHICLE ||
            _cameraMode.value == VehicleCameraMode.FOCUS_VEHICLE
        ) {
            _cameraMode.value = VehicleCameraMode.USER_CONTROLLED
        }
        val dualMode = _dualTracking.value.cameraFocusMode
        if (dualMode == DualCameraFocusMode.FOCUS_SLOT_1 ||
            dualMode == DualCameraFocusMode.FOCUS_SLOT_2 ||
            dualMode == DualCameraFocusMode.SHOW_BOTH
        ) {
            _dualTracking.update { it.copy(cameraFocusMode = DualCameraFocusMode.USER_CONTROLLED) }
        }
    }

    fun clearCameraWarning() {
        _cameraWarningMessage.value = null
    }

    private fun isValidWgs84Coordinate(lat: Double, lng: Double): Boolean {
        return lat.isFinite() && lng.isFinite() &&
            lat in -90.0..90.0 && lng in -180.0..180.0 &&
            !(lat == 0.0 && lng == 0.0)
    }

    private fun isValidCoordinate(lat: Double, lng: Double): Boolean {
        return isValidWgs84Coordinate(lat, lng) &&
            lat in 8.0..13.0 && lng in 104.0..109.0
    }

    private fun RouteActiveVehicleUiModel.toTrackedVehicleState(
        routeNoOverride: String? = null,
        variantShortNameOverride: String? = null
    ): TrackedVehicleState {
        val activeSelectedId = focusedSelectedStopId ?: position.selectedStopId
        val activeSelectedName = focusedSelectedStopName ?: position.selectedStopName
        val displayStopId = activeSelectedId ?: position.nextStopId ?: telemetry.checkpointStopId
        val displayStopName = when {
            activeSelectedId != null -> activeSelectedName ?: position.nextStopName ?: telemetry.checkpointStopName
            else -> position.nextStopName ?: telemetry.checkpointStopName
        }
        val displayDistance = when {
            activeSelectedId != null && activeSelectedId == telemetry.predictionTargetStopId -> position.effectiveDistanceMeters
            activeSelectedId != null && position.distanceToSelectedStopMeters != null -> kotlin.math.abs(position.distanceToSelectedStopMeters)
            position.distanceToNextStopMeters != null -> position.distanceToNextStopMeters
            else -> position.effectiveDistanceMeters
        }
        val displayEta = if (activeSelectedId != null && activeSelectedId == telemetry.predictionTargetStopId) {
            position.etaToNextStopSeconds ?: telemetry.etaSeconds
        } else {
            position.etaToNextStopSeconds
        }
        val varMeta = variantMetaCache[telemetry.routeId to telemetry.varId]
        val resolvedRouteNo = routeNoOverride?.takeIf { it.isNotBlank() }
            ?: varMeta?.first?.takeIf { it.isNotBlank() }
            ?: _activeRoute.value?.takeIf { it.id == telemetry.routeId }?.routeNo.orEmpty()
        val resolvedShortName = variantShortNameOverride?.takeIf { it.isNotBlank() }
            ?: varMeta?.second?.takeIf { it.isNotBlank() }
            ?: _activeVariant.value?.takeIf { it.routeId == telemetry.routeId && it.id == telemetry.varId }?.shortName.orEmpty()
        val renderedAt = System.currentTimeMillis()
        return TrackedVehicleState(
            routeId = telemetry.routeId,
            varId = telemetry.varId,
            stopId = displayStopId,
            stopName = displayStopName,
            plateNumber = telemetry.formattedPlate,
            speedKmH = telemetry.speedKmH,
            rawDistanceMeters = telemetry.rawDistanceMeters,
            effectiveDistanceMeters = displayDistance,
            projectedDistanceMeters = position.projectedDistanceMeters,
            etaSeconds = displayEta,
            timestampIso = telemetry.gpsTimestampIso,
            gpsAgeSeconds = position.gpsAgeSeconds,
            isGpsTimestampUnchanged = telemetry.isGpsTimestampUnchanged,
            compensationStatus = position.compensationStatus,
            lat = position.lat,
            lng = position.lng,
            bearing = position.bearing,
            updatedAtMillis = renderedAt,
            routeNo = resolvedRouteNo,
            variantShortName = resolvedShortName,
            selectedStopId = activeSelectedId,
            selectedStopName = activeSelectedName,
            distanceToSelectedStopMeters = position.distanceToSelectedStopMeters,
            nextStopId = position.nextStopId,
            nextStopName = position.nextStopName,
            distanceToNextStopMeters = position.distanceToNextStopMeters,
            etaToNextStopSeconds = position.etaToNextStopSeconds,
            checkpointStopId = telemetry.checkpointStopId,
            predictionTargetStopId = telemetry.predictionTargetStopId,
            gpsTimestampMillis = position.gpsTimestampMillis ?: telemetry.gpsTimestampMillis,
            requestStartedAtMillis = telemetry.requestStartedAtMillis,
            responseReceivedAtMillis = telemetry.responseReceivedAtMillis,
            predictionUpdatedAtMillis = telemetry.predictionUpdatedAtMillis,
            renderedAtMillis = renderedAt,
            latencyCategory = position.latencyCategory,
            arrivalStatus = position.arrivalStatus,
            positionSource = position.positionSource,
            hasValidHeading = position.hasValidHeading,
            isAgedAdaptiveProjection = position.isAgedAdaptiveProjection
        )
    }

    fun updateUserLocation(lat: Double, lng: Double, bearing: Float? = null, accuracyMeters: Float? = null) {
        if (!isValidWgs84Coordinate(lat, lng)) {
            _userLocation.value = null
            _userBearing.value = null
            _userAccuracyMeters.value = null
            _isUserLocationUnavailable.value = true
            return
        }
        _userLocation.value = LatLng(lat, lng)
        _userBearing.value = bearing
        _userAccuracyMeters.value = accuracyMeters
        _isUserLocationUnavailable.value = false
    }

    fun setLocationPermissionGranted(granted: Boolean) {
        _isLocationPermissionGranted.value = granted
        if (!granted) {
            _userLocation.value = null
            _userBearing.value = null
            _userAccuracyMeters.value = null
            _isUserLocationUnavailable.value = true
        }
    }

    fun markUserLocationUnavailable() {
        _userLocation.value = null
        _userBearing.value = null
        _userAccuracyMeters.value = null
        _isUserLocationUnavailable.value = true
    }

    fun toggleStopsLayer() {
        _showStopsLayer.value = !_showStopsLayer.value
    }

    fun findNearbyStops(radiusMeters: Double = 1500.0) {
        val loc = _userLocation.value ?: return
        viewModelScope.launch {
            val latDelta = (radiusMeters / 111320.0) * 1.2
            val lngDelta = (radiusMeters / (111320.0 * kotlin.math.cos(Math.toRadians(loc.latitude)))) * 1.2

            repository.getStopsInBounds(
                minLat = loc.latitude - latDelta,
                maxLat = loc.latitude + latDelta,
                minLng = loc.longitude - lngDelta,
                maxLng = loc.longitude + lngDelta
            ).firstOrNull()?.let { stops ->
                val list = stops.mapNotNull { stop ->
                    if (stop.lat == 0.0 && stop.lng == 0.0) return@mapNotNull null
                    val dist = VehicleInterpolationEngine.computeDistanceMeters(
                        LatLngPoint(loc.latitude, loc.longitude),
                        LatLngPoint(stop.lat, stop.lng)
                    )
                    if (dist <= radiusMeters) NearbyBusStop(stop, dist) else null
                }.sortedBy { it.distanceMeters }.take(10)

                _nearbyStops.value = list
            }
        }
    }

    fun clearNearbyStops() {
        _nearbyStops.value = emptyList()
    }

    fun trackVehicle(
        routeId: Int,
        varId: Int,
        stopId: Int,
        plate: String,
        distanceMeters: Double,
        speedKmH: Double,
        timestampIso: String? = null,
        etaSeconds: Int? = null
    ) {
        routeJob?.cancel()
        routeJob = viewModelScope.launch {
            val initiatedAt = System.currentTimeMillis()
            _isLoading.value = true
            focusedSelectedStopId = stopId
            repository.ensureInitialStaticDatasetLoaded()

            var route = repository.getRouteById(routeId).firstOrNull()
            var variants = repository.getVariantsForRoute(routeId).firstOrNull() ?: emptyList()
            if (variants.isEmpty()) {
                repository.syncRouteDetailAndVariants(routeId)
                route = repository.getRouteById(routeId).firstOrNull()
                variants = repository.getVariantsForRoute(routeId).firstOrNull() ?: emptyList()
            }

            _activeRoute.value = route
            _routeVariants.value = variants
            val targetVariant = variants.firstOrNull { it.id == varId }
                ?: variants.firstOrNull { it.isOutbound }
                ?: variants.firstOrNull()
            _activeVariant.value = targetVariant

            val activeVarId = targetVariant?.id ?: varId
            loadVariantDetails(routeId, activeVarId)

            val path = _activeRoutePath.value
            val stops = _activeRouteStops.value
            val stop = repository.getStopById(stopId).firstOrNull() ?: stops.firstOrNull { it.id == stopId }
            focusedSelectedStopName = stop?.name

            val hasValidPathGeometry = path != null &&
                path.points.size >= 2 &&
                path.points.all { isValidCoordinate(it.lat, it.lng) }
            val hasValidStopGeometry = stop != null && isValidCoordinate(stop.lat, stop.lng)

            if (hasValidPathGeometry && hasValidStopGeometry) {
                val validPath = path!!
                val validStop = stop!!
                val stopPoint = LatLngPoint(validStop.lat, validStop.lng)
                val prevVehicle = _trackedVehicle.value
                val previousPos = if (prevVehicle != null && prevVehicle.plateNumber == plate) {
                    InterpolatedVehiclePosition(
                        lat = prevVehicle.lat,
                        lng = prevVehicle.lng,
                        bearing = prevVehicle.bearing,
                        plateNumber = prevVehicle.plateNumber,
                        speedKmH = prevVehicle.speedKmH,
                        targetStopId = prevVehicle.predictionTargetStopId,
                        cumulativeDistanceMeters = 0.0,
                        updatedAtMillis = prevVehicle.updatedAtMillis,
                        hasValidHeading = prevVehicle.hasValidHeading
                    )
                } else null

                val nowMs = System.currentTimeMillis()
                val interpolated = VehicleInterpolationEngine.interpolatePosition(
                    polylinePoints = validPath.points,
                    targetStopLocation = stopPoint,
                    targetStopId = stopId,
                    distanceToStopMeters = distanceMeters,
                    plateNumber = plate,
                    speedKmH = speedKmH,
                    timestampIso = timestampIso,
                    responseReceivedAtMillis = nowMs,
                    currentTimeMillis = nowMs,
                    routeStops = stops,
                    previousPosition = previousPos,
                    selectedStopId = stopId,
                    rawEtaSeconds = etaSeconds,
                    isDirectionValid = true,
                    allowAdaptiveExtendedProjection = true
                )

                if (interpolated != null && isValidCoordinate(interpolated.lat, interpolated.lng)) {
                    val renderedAt = System.currentTimeMillis()
                    _selectedVehiclePlate.value = plate
                    _trackedVehicle.value = TrackedVehicleState(
                        routeId = routeId,
                        varId = activeVarId,
                        stopId = stopId,
                        stopName = validStop.name,
                        plateNumber = plate,
                        speedKmH = speedKmH,
                        rawDistanceMeters = distanceMeters,
                        effectiveDistanceMeters = interpolated.effectiveDistanceMeters,
                        projectedDistanceMeters = interpolated.projectedDistanceMeters,
                        etaSeconds = etaSeconds ?: interpolated.etaToNextStopSeconds,
                        timestampIso = timestampIso,
                        gpsAgeSeconds = interpolated.gpsAgeSeconds,
                        compensationStatus = interpolated.compensationStatus,
                        lat = interpolated.lat,
                        lng = interpolated.lng,
                        bearing = interpolated.bearing,
                        updatedAtMillis = renderedAt,
                        routeNo = route?.routeNo.orEmpty(),
                        variantShortName = targetVariant?.shortName.orEmpty(),
                        selectedStopId = stopId,
                        selectedStopName = validStop.name,
                        distanceToSelectedStopMeters = interpolated.distanceToSelectedStopMeters ?: interpolated.effectiveDistanceMeters,
                        nextStopId = interpolated.nextStopId,
                        nextStopName = interpolated.nextStopName,
                        distanceToNextStopMeters = interpolated.distanceToNextStopMeters,
                        etaToNextStopSeconds = interpolated.etaToNextStopSeconds,
                        checkpointStopId = stopId,
                        predictionTargetStopId = stopId,
                        gpsTimestampMillis = interpolated.gpsTimestampMillis,
                        requestStartedAtMillis = initiatedAt,
                        responseReceivedAtMillis = nowMs,
                        predictionUpdatedAtMillis = nowMs,
                        renderedAtMillis = renderedAt,
                        latencyCategory = interpolated.latencyCategory,
                        arrivalStatus = interpolated.arrivalStatus,
                        positionSource = interpolated.positionSource,
                        hasValidHeading = interpolated.hasValidHeading,
                        isAgedAdaptiveProjection = interpolated.isAgedAdaptiveProjection
                    )
                    _selectedStop.value = validStop
                    _cameraWarningMessage.value = null
                    lastFollowTargetLatLng = LatLng(interpolated.lat, interpolated.lng)
                    _cameraMode.value = VehicleCameraMode.FOCUS_VEHICLE
                    _cameraFocusRequestId.value += 1L
                } else {
                    _selectedVehiclePlate.value = null
                    _trackedVehicle.value = null
                    lastFollowTargetLatLng = null
                    _cameraMode.value = VehicleCameraMode.IDLE
                    _cameraWarningMessage.value = "Không thể xác định tọa độ hợp lệ trên tuyến cho xe $plate"
                }
            } else {
                _selectedVehiclePlate.value = null
                _trackedVehicle.value = null
                lastFollowTargetLatLng = null
                _cameraMode.value = VehicleCameraMode.IDLE
                _cameraWarningMessage.value = "Thiếu dữ liệu lộ trình hoặc tọa độ trạm hợp lệ cho xe $plate"
            }
            _isLoading.value = false
            if (isMapInForeground) {
                startRouteWideVehiclePolling(routeId, activeVarId)
            }
        }
    }

    fun clearTrackedVehicle() {
        focusedSelectedStopId = null
        focusedSelectedStopName = null
        _trackedVehicle.value = null
        _selectedVehiclePlate.value = null
        lastFollowTargetLatLng = null
        _cameraMode.value = VehicleCameraMode.IDLE
        _cameraWarningMessage.value = null
    }

    // --- Feature C (v1.2.0): Dual Vehicle Tracking ---

    private fun syncDualSlotsAfterPoll(
        polledKeys: Set<Pair<Int, Int>>,
        updatedModelsByKey: Map<Pair<Int, Int>, List<RouteActiveVehicleUiModel>>,
        erroredKeys: Set<Pair<Int, Int>>
    ) {
        _dualTracking.update { cur ->
            val updatedSlot1 = cur.slot1?.let { updateDualSlotFromPoll(it, polledKeys, updatedModelsByKey, erroredKeys) }
            val updatedSlot2 = cur.slot2?.let { updateDualSlotFromPoll(it, polledKeys, updatedModelsByKey, erroredKeys) }
            cur.copy(slot1 = updatedSlot1, slot2 = updatedSlot2)
        }
    }

    private fun updateDualSlotFromPoll(
        slot: DualTrackedBus,
        polledKeys: Set<Pair<Int, Int>>,
        updatedModelsByKey: Map<Pair<Int, Int>, List<RouteActiveVehicleUiModel>>,
        erroredKeys: Set<Pair<Int, Int>>
    ): DualTrackedBus {
        val key = slot.vehicle.routeId to slot.vehicle.varId
        if (key !in polledKeys) return slot
        if (key in erroredKeys) {
            return slot.copy(status = DualSlotStatus.STALE)
        }
        val models = updatedModelsByKey[key] ?: return slot
        val targetNorm = LicensePlateNormalizer.normalize(slot.vehicle.plateNumber)
        val match = models.firstOrNull {
            LicensePlateNormalizer.normalize(it.telemetry.plateNumber) == targetNorm
        }
        return if (match != null) {
            val freshTracked = match.toTrackedVehicleState(
                routeNoOverride = slot.vehicle.routeNo,
                variantShortNameOverride = slot.vehicle.variantShortName
            )
            val newStatus = if (
                match.telemetry.freshnessState == GpsFreshnessState.STALE ||
                freshTracked.latencyCategory == GpsLatencyCategory.STALE ||
                freshTracked.isAgedAdaptiveProjection
            ) {
                DualSlotStatus.STALE
            } else {
                DualSlotStatus.LIVE
            }
            slot.copy(
                vehicle = freshTracked,
                status = newStatus,
                consecutiveMisses = 0
            )
        } else {
            val misses = slot.consecutiveMisses + 1
            val newStatus = if (misses >= 2) DualSlotStatus.SIGNAL_LOST else DualSlotStatus.STALE
            slot.copy(
                status = newStatus,
                consecutiveMisses = misses
            )
        }
    }

    fun assignDualVehicle(slotIndex: Int, summary: ActiveVehicleSummary) {
        if (slotIndex !in 1..2) return
        val normPlate = summary.normalizedPlate.ifBlank { LicensePlateNormalizer.normalize(summary.plateNumber) }
        if (normPlate.isBlank()) return

        variantMetaCache[summary.routeId to summary.varId] = summary.routeNo to summary.directionName

        // If already in the active routeVehicles list in memory, resolve immediately without async wait
        val immediateMatch = _routeVehicles.value.firstOrNull {
            it.telemetry.routeId == summary.routeId &&
                it.telemetry.varId == summary.varId &&
                LicensePlateNormalizer.normalize(it.telemetry.plateNumber) == normPlate
        }
        if (immediateMatch != null) {
            val tracked = immediateMatch.toTrackedVehicleState(
                routeNoOverride = summary.routeNo,
                variantShortNameOverride = summary.directionName
            )
            commitDualSlotAssignment(slotIndex, tracked, DualSlotStatus.LIVE)
            return
        }

        val assignJob = viewModelScope.launch {
            val key = summary.routeId to summary.varId
            val geom = variantGeometryCache[key] ?: loadVariantGeometryForPolling(summary.routeId, summary.varId)
            val path = geom?.first
            val stops = geom?.second.orEmpty()
            val checkpointStop = repository.getStopById(summary.checkpointStopId).firstOrNull()
                ?: stops.firstOrNull { it.id == summary.checkpointStopId }

            val nowMs = System.currentTimeMillis()
            val interpolated = if (path != null && path.points.size >= 2 && checkpointStop != null && isValidCoordinate(checkpointStop.lat, checkpointStop.lng)) {
                VehicleInterpolationEngine.interpolatePosition(
                    polylinePoints = path.points,
                    targetStopLocation = LatLngPoint(checkpointStop.lat, checkpointStop.lng),
                    targetStopId = summary.checkpointStopId,
                    distanceToStopMeters = summary.distanceMeters,
                    plateNumber = summary.plateNumber,
                    speedKmH = summary.speedKmH,
                    timestampIso = summary.gpsTimestampIso,
                    responseReceivedAtMillis = nowMs,
                    currentTimeMillis = nowMs,
                    routeStops = stops,
                    previousPosition = null,
                    selectedStopId = summary.checkpointStopId,
                    rawEtaSeconds = summary.etaSeconds,
                    isDirectionValid = true,
                    allowAdaptiveExtendedProjection = true
                )
            } else null

            val tracked = if (interpolated != null && isValidCoordinate(interpolated.lat, interpolated.lng)) {
                TrackedVehicleState(
                    routeId = summary.routeId,
                    varId = summary.varId,
                    stopId = summary.checkpointStopId,
                    stopName = interpolated.nextStopName ?: summary.checkpointStopName,
                    plateNumber = summary.formattedPlate.ifBlank { LicensePlateNormalizer.formatDisplay(summary.plateNumber) },
                    speedKmH = summary.speedKmH,
                    rawDistanceMeters = summary.distanceMeters,
                    effectiveDistanceMeters = interpolated.distanceToNextStopMeters ?: interpolated.effectiveDistanceMeters,
                    projectedDistanceMeters = interpolated.projectedDistanceMeters,
                    etaSeconds = interpolated.etaToNextStopSeconds ?: summary.etaSeconds,
                    timestampIso = summary.gpsTimestampIso,
                    gpsAgeSeconds = interpolated.gpsAgeSeconds,
                    compensationStatus = interpolated.compensationStatus,
                    lat = interpolated.lat,
                    lng = interpolated.lng,
                    bearing = interpolated.bearing,
                    updatedAtMillis = nowMs,
                    routeNo = summary.routeNo,
                    variantShortName = summary.directionName,
                    nextStopId = interpolated.nextStopId,
                    nextStopName = interpolated.nextStopName,
                    distanceToNextStopMeters = interpolated.distanceToNextStopMeters,
                    etaToNextStopSeconds = interpolated.etaToNextStopSeconds,
                    checkpointStopId = summary.checkpointStopId,
                    predictionTargetStopId = summary.checkpointStopId,
                    gpsTimestampMillis = interpolated.gpsTimestampMillis ?: summary.gpsTimestampMillis,
                    latencyCategory = interpolated.latencyCategory,
                    arrivalStatus = interpolated.arrivalStatus,
                    positionSource = interpolated.positionSource,
                    hasValidHeading = interpolated.hasValidHeading,
                    isAgedAdaptiveProjection = interpolated.isAgedAdaptiveProjection
                )
            } else if (checkpointStop != null && isValidCoordinate(checkpointStop.lat, checkpointStop.lng)) {
                TrackedVehicleState(
                    routeId = summary.routeId,
                    varId = summary.varId,
                    stopId = summary.checkpointStopId,
                    stopName = checkpointStop.name,
                    plateNumber = summary.formattedPlate.ifBlank { LicensePlateNormalizer.formatDisplay(summary.plateNumber) },
                    speedKmH = summary.speedKmH,
                    rawDistanceMeters = summary.distanceMeters,
                    effectiveDistanceMeters = summary.distanceMeters,
                    projectedDistanceMeters = summary.distanceMeters,
                    etaSeconds = summary.etaSeconds.takeIf { it > 0 },
                    timestampIso = summary.gpsTimestampIso,
                    gpsAgeSeconds = summary.gpsTimestampMillis?.let { ((nowMs - it) / 1000L).coerceAtLeast(0L) } ?: 0L,
                    compensationStatus = CompensationStatus.STALE_DATA,
                    lat = checkpointStop.lat,
                    lng = checkpointStop.lng,
                    bearing = 0f,
                    updatedAtMillis = nowMs,
                    routeNo = summary.routeNo,
                    variantShortName = summary.directionName,
                    nextStopId = summary.checkpointStopId,
                    nextStopName = checkpointStop.name,
                    etaToNextStopSeconds = summary.etaSeconds.takeIf { it > 0 },
                    checkpointStopId = summary.checkpointStopId,
                    predictionTargetStopId = summary.checkpointStopId,
                    gpsTimestampMillis = summary.gpsTimestampMillis,
                    latencyCategory = summary.latencyCategory,
                    arrivalStatus = VehicleArrivalStatus.UNKNOWN,
                    positionSource = PositionSource.HELD_AT_LAST_VALID_GPS,
                    hasValidHeading = false
                )
            } else {
                _cameraWarningMessage.value = "Chưa đủ dữ liệu tọa độ tuyến ${summary.routeNo} cho xe ${summary.formattedPlate}"
                return@launch
            }

            val initialStatus = if (tracked.latencyCategory == GpsLatencyCategory.STALE) {
                DualSlotStatus.STALE
            } else {
                DualSlotStatus.LIVE
            }
            commitDualSlotAssignment(slotIndex, tracked, initialStatus)
        }
        if (slotIndex == 1) {
            dualAssignSlot1Job?.cancel()
            dualAssignSlot1Job = assignJob
        } else {
            dualAssignSlot2Job?.cancel()
            dualAssignSlot2Job = assignJob
        }
    }

    fun assignDualVehicleFromTracked(slotIndex: Int, tracked: TrackedVehicleState) {
        if (slotIndex !in 1..2) return
        val status = if (tracked.latencyCategory == GpsLatencyCategory.STALE) {
            DualSlotStatus.STALE
        } else {
            DualSlotStatus.LIVE
        }
        commitDualSlotAssignment(slotIndex, tracked, status)
    }

    private fun commitDualSlotAssignment(
        slotIndex: Int,
        tracked: TrackedVehicleState,
        status: DualSlotStatus
    ) {
        val normNew = LicensePlateNormalizer.normalize(tracked.plateNumber)
        _dualTracking.update { cur ->
            val cleanedSlot1 = cur.slot1?.takeIf {
                slotIndex != 2 || LicensePlateNormalizer.normalize(it.vehicle.plateNumber) != normNew
            }
            val cleanedSlot2 = cur.slot2?.takeIf {
                slotIndex != 1 || LicensePlateNormalizer.normalize(it.vehicle.plateNumber) != normNew
            }
            val assignedBus = DualTrackedBus(
                slotIndex = slotIndex,
                vehicle = tracked,
                status = status,
                consecutiveMisses = 0
            )
            val nextSlot1 = if (slotIndex == 1) assignedBus else cleanedSlot1
            val nextSlot2 = if (slotIndex == 2) assignedBus else cleanedSlot2
            val nextMode = when {
                nextSlot1 != null && nextSlot2 != null -> DualCameraFocusMode.SHOW_BOTH
                slotIndex == 1 -> DualCameraFocusMode.FOCUS_SLOT_1
                else -> DualCameraFocusMode.FOCUS_SLOT_2
            }
            cur.copy(
                slot1 = nextSlot1,
                slot2 = nextSlot2,
                cameraFocusMode = nextMode,
                cameraRequestId = cur.cameraRequestId + 1L,
                isComparisonExpanded = true
            )
        }
        if (isMapInForeground) {
            ensureUnifiedPollingRunning(newTargetKey = tracked.routeId to tracked.varId)
        }
    }

    fun removeDualVehicle(slotIndex: Int) {
        _dualTracking.update { cur ->
            val next1 = if (slotIndex == 1) null else cur.slot1
            val next2 = if (slotIndex == 2) null else cur.slot2
            val nextMode = when {
                next1 == null && next2 == null -> DualCameraFocusMode.NONE
                next1 != null && next2 == null -> DualCameraFocusMode.FOCUS_SLOT_1
                next1 == null && next2 != null -> DualCameraFocusMode.FOCUS_SLOT_2
                else -> cur.cameraFocusMode
            }
            cur.copy(
                slot1 = next1,
                slot2 = next2,
                cameraFocusMode = nextMode,
                cameraRequestId = if (next1 == null && next2 == null) cur.cameraRequestId else cur.cameraRequestId + 1L
            )
        }
        if (!_dualTracking.value.hasAnySlot && (_activeRoute.value == null || _activeVariant.value == null)) {
            routePollingJob?.cancel()
            routePollingJob = null
            activePollingRouteVar = null
        }
    }

    fun swapDualSlots() {
        _dualTracking.update { cur ->
            cur.copy(
                slot1 = cur.slot2?.copy(slotIndex = 1),
                slot2 = cur.slot1?.copy(slotIndex = 2),
                cameraRequestId = cur.cameraRequestId + 1L
            )
        }
    }

    fun clearAllDualVehicles() {
        dualAssignSlot1Job?.cancel()
        dualAssignSlot2Job?.cancel()
        activePolledTargetKeys = emptySet()
        _dualTracking.value = DualVehicleTrackingState()
        if (_activeRoute.value == null || _activeVariant.value == null) {
            routePollingJob?.cancel()
            routePollingJob = null
            activePollingRouteVar = null
        }
    }

    fun focusDualSlot(slotIndex: Int) {
        val cur = _dualTracking.value
        val target = if (slotIndex == 1) cur.slot1 else cur.slot2
        if (target == null) return
        if (!isValidCoordinate(target.vehicle.lat, target.vehicle.lng)) {
            _cameraWarningMessage.value = "Chưa có tọa độ hợp lệ cho Xe $slotIndex"
            return
        }
        val mode = if (slotIndex == 1) DualCameraFocusMode.FOCUS_SLOT_1 else DualCameraFocusMode.FOCUS_SLOT_2
        _dualTracking.update {
            it.copy(
                cameraFocusMode = mode,
                cameraRequestId = it.cameraRequestId + 1L
            )
        }
    }

    fun focusBothDualVehicles() {
        val cur = _dualTracking.value
        if (!cur.isDualActive) return
        _dualTracking.update {
            it.copy(
                cameraFocusMode = DualCameraFocusMode.SHOW_BOTH,
                cameraRequestId = it.cameraRequestId + 1L
            )
        }
    }

    fun toggleDualComparisonExpanded() {
        _dualTracking.update { it.copy(isComparisonExpanded = !it.isComparisonExpanded) }
    }

    fun discoverRouteVehiclesForPicker(route: Route) {
        pickerDiscoveryJob?.cancel()
        pickerDiscoveryJob = viewModelScope.launch {
            _pickerDiscovery.value = PickerRouteDiscoveryState(
                routeId = route.id,
                routeNo = route.routeNo,
                isLoading = true
            )
            val variants = repository.getVariantsForRoute(route.id).firstOrNull().orEmpty()
                .ifEmpty {
                    repository.syncRouteDetailAndVariants(route.id)
                    repository.getVariantsForRoute(route.id).firstOrNull().orEmpty()
                }
            val targetVariant = variants.firstOrNull { it.isOutbound } ?: variants.firstOrNull()
            if (targetVariant == null) {
                _pickerDiscovery.value = PickerRouteDiscoveryState(
                    routeId = route.id,
                    routeNo = route.routeNo,
                    isLoading = false,
                    message = "Không tìm thấy chiều chạy cho tuyến ${route.routeNo}"
                )
                return@launch
            }
            variantMetaCache[route.id to targetVariant.id] = route.routeNo to targetVariant.shortName
            val geom = variantGeometryCache[route.id to targetVariant.id]
                ?: loadVariantGeometryForPolling(route.id, targetVariant.id)
            val stops = geom?.second.orEmpty()
            if (stops.isEmpty()) {
                _pickerDiscovery.value = PickerRouteDiscoveryState(
                    routeId = route.id,
                    routeNo = route.routeNo,
                    isLoading = false,
                    message = "Chưa có danh sách trạm cho tuyến ${route.routeNo}"
                )
                return@launch
            }

            when (val res = repository.fetchRouteVariantVehicles(route.id, targetVariant.id, stops, emptyMap())) {
                is NetworkResult.Success -> {
                    ActiveFleetRegistry.recordFleet(
                        telemetries = res.data.vehicles,
                        routeNo = route.routeNo,
                        routeName = route.name,
                        directionName = targetVariant.shortName
                    )
                    val summaries = res.data.vehicles.map { t ->
                        ActiveVehicleSummary(
                            plateNumber = t.plateNumber,
                            formattedPlate = t.formattedPlate,
                            normalizedPlate = LicensePlateNormalizer.normalize(t.plateNumber),
                            routeId = t.routeId,
                            routeNo = route.routeNo,
                            routeName = route.name,
                            varId = t.varId,
                            directionName = targetVariant.shortName,
                            checkpointStopId = t.checkpointStopId,
                            checkpointStopName = t.checkpointStopName,
                            distanceMeters = t.rawDistanceMeters,
                            speedKmH = t.speedKmH,
                            etaSeconds = t.etaSeconds,
                            gpsTimestampIso = t.gpsTimestampIso,
                            gpsTimestampMillis = t.gpsTimestampMillis,
                            lastSeenMillis = System.currentTimeMillis(),
                            latencyCategory = t.latencyCategory
                        )
                    }
                    _pickerDiscovery.value = PickerRouteDiscoveryState(
                        routeId = route.id,
                        routeNo = route.routeNo,
                        isLoading = false,
                        discoveredVehicles = summaries,
                        message = if (summaries.isEmpty()) "Hiện không có xe hoạt động trên tuyến ${route.routeNo}" else null
                    )
                }
                is NetworkResult.Error -> {
                    _pickerDiscovery.value = PickerRouteDiscoveryState(
                        routeId = route.id,
                        routeNo = route.routeNo,
                        isLoading = false,
                        message = "Không tải được xe trực tiếp cho tuyến ${route.routeNo}"
                    )
                }
                is NetworkResult.Loading -> {}
            }
        }
    }

    fun clearPickerDiscovery() {
        pickerDiscoveryJob?.cancel()
        _pickerDiscovery.value = null
    }

    /**
     * Observes the persisted last-seen sighting for [plate] from Room v5 (24h TTL) so
     * VehicleTrackingScreen can honestly render LAST KNOWN when a bus is not live.
     */
    fun observeLastSeenVehicle(plate: String): kotlinx.coroutines.flow.Flow<com.hcmcbustracker.core.model.VehicleLastSeen?> =
        repository.observeVehicleLastSeen(plate)

    override fun onCleared() {
        super.onCleared()
        routePollingJob?.cancel()
        routeJob?.cancel()
        dualAssignSlot1Job?.cancel()
        dualAssignSlot2Job?.cancel()
        pickerDiscoveryJob?.cancel()
        stopsJob?.cancel()
        cameraDebounceJob?.cancel()
    }
}
