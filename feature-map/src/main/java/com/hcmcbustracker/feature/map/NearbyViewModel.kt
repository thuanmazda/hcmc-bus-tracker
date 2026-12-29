package com.hcmcbustracker.feature.map

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hcmcbustracker.core.database.repository.BusRepository
import com.hcmcbustracker.core.location.LocationPermissionStatus
import com.hcmcbustracker.core.location.LocationProfile
import com.hcmcbustracker.core.location.UnifiedLocationRepository
import com.hcmcbustracker.core.model.BusStop
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Where the nearby search centre came from.
 *
 * The app holds no location permission, so none of these is ever the device position. The UI renders
 * [labelVi] verbatim next to the coordinates, which is what keeps the screen from implying that a
 * GPS fix exists when it does not.
 */
enum class NearbyOrigin(val labelVi: String) {
    /** Filtered device GPS fix from :core-location (kept in RAM only). */
    DEVICE_GPS("Vị trí GPS của bạn"),

    /** The rider picked the point on the map or in the journey planner. */
    USER_SELECTED("Điểm đã chọn"),

    /** The centre of the map surface the rider was last looking at. */
    MAP_VIEWPORT("Tâm bản đồ"),

    /** The documented central-HCMC fallback used until a real centre exists. */
    DEFAULT_AREA("Khu vực mặc định")
}

/**
 * A stop plus its great-circle distance from the active search centre.
 *
 * [distanceMeters] is measured from the centre the rider is currently searching, not from the
 * device, so the list is honest about what it is ranking.
 */
data class NearbyStop(
    val stop: BusStop,
    val distanceMeters: Double
)

data class NearbyUiState(
    val centerLatitude: Double = NearbyViewModel.DEFAULT_LATITUDE,
    val centerLongitude: Double = NearbyViewModel.DEFAULT_LONGITUDE,
    val origin: NearbyOrigin = NearbyOrigin.DEFAULT_AREA,
    val gpsAccuracyMeters: Float? = null,
    val radiusMeters: Int = NearbyViewModel.DEFAULT_RADIUS_METERS,
    val stops: List<NearbyStop> = emptyList(),
    val favoriteStopIds: Set<Int> = emptySet(),
    val isLoading: Boolean = true,
    val errorMessage: String? = null
) {

    /** Radii the rider can switch between, in metres. */
    val radiusOptions: List<Int>
        get() = RADIUS_OPTIONS

    /** True only when a genuine search centre exists; the default fallback is not one. */
    val hasRealCenter: Boolean
        get() = origin != NearbyOrigin.DEFAULT_AREA

    companion object {
        val RADIUS_OPTIONS = listOf(300, 500, 1000, 2000, 3000)
    }
}

/** Axis-aligned query box, expressed in the repository's `(minLat, maxLat, minLng, maxLng)` order. */
internal data class NearbyBoundingBox(
    val minLat: Double,
    val maxLat: Double,
    val minLng: Double,
    val maxLng: Double
)

/**
 * Discovery list for stops around a chosen point.
 *
 * Deliberately holds no map, no camera and no vehicle layer: that is `MapScreen`'s job. This screen
 * answers one question — which stops are near here, and how far away are they — using the real
 * static dataset through [BusRepository.getStopsInBounds].
 *
 * The search centre is never read from the device. It comes from [NearbySearchOrigin], which is fed
 * either by the map point picker or by the map surface reporting its camera centre.
 */
@HiltViewModel
class NearbyViewModel private constructor(
    private val repository: BusRepository,
    private val locationRepository: UnifiedLocationRepository?,
    @Suppress("UNUSED_PARAMETER") marker: Unit
) : ViewModel() {

    @Inject
    constructor(
        repository: BusRepository,
        locationRepository: UnifiedLocationRepository
    ) : this(repository = repository, locationRepository = locationRepository, marker = Unit)

    constructor(repository: BusRepository) : this(repository = repository, locationRepository = null, marker = Unit)

    private val _uiState = MutableStateFlow(NearbyUiState())
    val uiState: StateFlow<NearbyUiState> = _uiState.asStateFlow()

    /**
     * The current query, as a value the collection below can restart on.
     *
     * A shared flow rather than a state flow on purpose: `retry()` must re-run the read even when
     * the query is byte-for-byte identical, and `StateFlow` conflates equal values, which would
     * swallow that retry.
     */
    private val query = MutableSharedFlow<Query>(
        replay = 1,
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    private data class Query(val lat: Double, val lng: Double, val radiusMeters: Int)

    init {
        query.tryEmit(
            Query(
                lat = DEFAULT_LATITUDE,
                lng = DEFAULT_LONGITUDE,
                radiusMeters = DEFAULT_RADIUS_METERS
            )
        )
        adoptReportedCentre()
        observeDeviceGpsIfPermitted()
        observeFavorites()
        observeStops()
    }

    private fun observeDeviceGpsIfPermitted() {
        val locRepo = locationRepository ?: return
        viewModelScope.launch {
            if (locRepo.refreshPermissionStatus() == LocationPermissionStatus.DENIED) return@launch
            locRepo.observeFilteredLocation(LocationProfile.BALANCED_DISCOVERY).collect { fix ->
                if (fix != null && _uiState.value.origin != NearbyOrigin.USER_SELECTED) {
                    _uiState.update {
                        it.copy(
                            centerLatitude = fix.latitude,
                            centerLongitude = fix.longitude,
                            origin = NearbyOrigin.DEVICE_GPS,
                            gpsAccuracyMeters = fix.accuracyMeters,
                            isLoading = true,
                            errorMessage = null
                        )
                    }
                    query.tryEmit(Query(fix.latitude, fix.longitude, _uiState.value.radiusMeters))
                }
            }
        }
    }

    fun requestDeviceGpsRefresh() {
        val locRepo = locationRepository ?: return
        viewModelScope.launch {
            val fix = locRepo.requestFreshFix(LocationProfile.BALANCED_DISCOVERY) ?: return@launch
            _uiState.update {
                it.copy(
                    centerLatitude = fix.latitude,
                    centerLongitude = fix.longitude,
                    origin = NearbyOrigin.DEVICE_GPS,
                    gpsAccuracyMeters = fix.accuracyMeters,
                    isLoading = true,
                    errorMessage = null
                )
            }
            query.tryEmit(Query(fix.latitude, fix.longitude, _uiState.value.radiusMeters))
        }
    }

    /**
     * Picks up a centre reported by the map surface, if one exists. [NearbySearchOrigin] keeps the
     * value in memory for the process lifetime; without it the screen opens on the default area.
     */
    private fun adoptReportedCentre() {
        val reported = NearbySearchOrigin.lastReportedCenter ?: return
        applyCenter(reported.first, reported.second, NearbyOrigin.MAP_VIEWPORT)
    }

    private fun observeFavorites() {
        viewModelScope.launch {
            try {
                repository.getFavoriteStops().collect { stops ->
                    _uiState.update { it.copy(favoriteStopIds = stops.map { stop -> stop.id }.toSet()) }
                }
            } catch (error: Exception) {
                Log.w(TAG, "Favourite stops unavailable; heart state stays empty", error)
            }
        }
    }

    /**
     * Re-queries the static dataset whenever the centre or radius changes.
     *
     * `flatMapLatest` cancels the previous query, so switching the radius twice in quick succession
     * cannot interleave two result sets and show stops from a stale bounding box.
     */
    private fun observeStops() {
        viewModelScope.launch {
            query
                .flatMapLatest { q -> streamStops(q) }
                .collect { ranked -> _uiState.update { it.copy(stops = ranked) } }
        }
    }

    /**
     * One bounding-box read plus the haversine ranking.
     *
     * The DAO box is rectangular, so the radius filter is applied again here: a corner of the box is
     * `radius * sqrt(2)` from the centre, and a stop in that corner is not within the radius.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun streamStops(q: Query) = run {
        val box = boundingBox(q.lat, q.lng, q.radiusMeters)
        repository.getStopsInBounds(box.minLat, box.maxLat, box.minLng, box.maxLng)
            .map { stops ->
                _uiState.update { it.copy(isLoading = false) }
                stops
                    .map { stop -> NearbyStop(stop, haversineMeters(q.lat, q.lng, stop.lat, stop.lng)) }
                    .filter { it.distanceMeters <= q.radiusMeters }
                    .sortedBy { it.distanceMeters }
            }
            .onStart { _uiState.update { it.copy(isLoading = true, errorMessage = null) } }
            .catch { error ->
                Log.e(TAG, "Nearby bounding-box query failed", error)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = "Không đọc được danh sách trạm đã lưu trong máy. Thử lại sau."
                    )
                }
                emit(emptyList())
            }
    }

    /**
     * Sets the centre from the map point picker or the map surface.
     *
     * @param latitude search centre latitude.
     * @param longitude search centre longitude.
     * @param origin provenance, surfaced in the UI so the rider knows this is not a GPS fix.
     */
    fun setSearchCenter(latitude: Double, longitude: Double, origin: NearbyOrigin) {
        if (!latitude.isFinite() || !longitude.isFinite()) return
        if (abs(latitude) > 90.0 || abs(longitude) > 180.0) return
        applyCenter(latitude, longitude, origin)
    }

    private fun applyCenter(latitude: Double, longitude: Double, origin: NearbyOrigin) {
        _uiState.update {
            it.copy(
                centerLatitude = latitude,
                centerLongitude = longitude,
                origin = origin,
                isLoading = true,
                errorMessage = null
            )
        }
        query.tryEmit(Query(latitude, longitude, _uiState.value.radiusMeters))
    }

    fun setRadius(meters: Int) {
        if (meters !in NearbyUiState.RADIUS_OPTIONS) return
        _uiState.update { it.copy(radiusMeters = meters, isLoading = true) }
        query.tryEmit(Query(_uiState.value.centerLatitude, _uiState.value.centerLongitude, meters))
    }

    fun toggleFavorite(stopId: Int) {
        viewModelScope.launch {
            try {
                repository.toggleFavoriteStop(stopId)
            } catch (error: Exception) {
                Log.w(TAG, "Favourite toggle failed for stop $stopId", error)
            }
        }
    }

    /**
     * Re-runs the query without changing the centre.
     *
     * Only the in-memory dataset is re-read; nothing is fetched, so a retry cannot fabricate stops
     * that the shipped dataset does not contain.
     */
    fun retry() {
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        query.tryEmit(
            Query(
                lat = _uiState.value.centerLatitude,
                lng = _uiState.value.centerLongitude,
                radiusMeters = _uiState.value.radiusMeters
            )
        )
    }

    companion object {
        private const val TAG = "NearbyViewModel"

        /** Central HCMC (Bến Thành market). A documented default, never presented as the device position. */
        const val DEFAULT_LATITUDE = 10.7721
        const val DEFAULT_LONGITUDE = 106.6980

        const val DEFAULT_RADIUS_METERS = 1000

        private const val METERS_PER_DEGREE_LATITUDE = 111_320.0

        /**
         * Longitude degrees shrink with latitude, plus a small margin so the box never clips a stop
         * that the haversine filter would have kept.
         */
        internal fun boundingBox(latitude: Double, longitude: Double, radiusMeters: Int): NearbyBoundingBox {
            val latDelta = radiusMeters / METERS_PER_DEGREE_LATITUDE
            val metersPerDegreeLongitude =
                (METERS_PER_DEGREE_LATITUDE * cos(Math.toRadians(latitude))).coerceAtLeast(1.0)
            val lngDelta = (radiusMeters / metersPerDegreeLongitude) * 1.2
            return NearbyBoundingBox(
                minLat = (latitude - latDelta).coerceAtLeast(-90.0),
                maxLat = (latitude + latDelta).coerceAtMost(90.0),
                minLng = (longitude - lngDelta).coerceAtLeast(-180.0),
                maxLng = (longitude + lngDelta).coerceAtMost(180.0)
            )
        }

        /** Great-circle distance in metres. */
        internal fun haversineMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
            val earthRadius = 6_371_000.0
            val dLat = Math.toRadians(lat2 - lat1)
            val dLng = Math.toRadians(lng2 - lng1)
            val a = sin(dLat / 2).pow(2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLng / 2).pow(2)
            val c = 2 * asin(min(1.0, sqrt(a)))
            return earthRadius * c
        }
    }
}

/**
 * Process-lifetime hand-off of the map camera centre to the Nearby screen.
 *
 * The map's camera lives inside MapLibre's `CameraPosition`, not in observable ViewModel state, so a
 * plain property is the smallest honest bridge: `MapScreen` writes here when the camera settles,
 * [NearbyViewModel] reads it once on creation. Nothing is persisted across processes, and a missing
 * value simply means the default area is used.
 */
object NearbySearchOrigin {

    @Volatile
    var lastReportedCenter: Pair<Double, Double>? = null
        private set

    fun report(latitude: Double, longitude: Double) {
        if (!latitude.isFinite() || !longitude.isFinite()) return
        if (abs(latitude) > 90.0 || abs(longitude) > 180.0) return
        lastReportedCenter = latitude to longitude
    }

    fun clear() {
        lastReportedCenter = null
    }
}
