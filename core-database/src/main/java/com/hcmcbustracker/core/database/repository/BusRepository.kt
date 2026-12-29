package com.hcmcbustracker.core.database.repository

import com.hcmcbustracker.core.model.AppThemeMode
import com.hcmcbustracker.core.model.BusStop
import com.hcmcbustracker.core.model.DatasetSyncProgress
import com.hcmcbustracker.core.model.DatasetUpdateOutcome
import com.hcmcbustracker.core.model.NetworkResult
import com.hcmcbustracker.core.model.PollingDiagnosticsSnapshot
import com.hcmcbustracker.core.model.Prediction
import com.hcmcbustracker.core.model.Route
import com.hcmcbustracker.core.model.RoutePath
import com.hcmcbustracker.core.model.RouteVariant
import com.hcmcbustracker.core.model.RouteVariantPollingTarget
import com.hcmcbustracker.core.model.RouteVehicleAggregator
import com.hcmcbustracker.core.model.RouteVehicleTelemetry
import com.hcmcbustracker.core.model.SearchHistoryItem
import com.hcmcbustracker.core.model.SearchHistoryType
import com.hcmcbustracker.core.model.StaticDatasetMetadata
import com.hcmcbustracker.core.model.Timetable
import com.hcmcbustracker.core.model.Trip
import com.hcmcbustracker.core.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/**
 * Ordered link associating a route variant with a bus stop in Room.
 */
data class RouteStopLink(
    val routeId: Int,
    val varId: Int,
    val stopId: Int,
    val orderIndex: Int
)

/**
 * Consistent read-only snapshot of static transit data used by the routing graph builder.
 */
data class TransitStaticSnapshot(
    val datasetVersion: String,
    val checksum: String,
    val routes: List<Route>,
    val variants: List<RouteVariant>,
    val stops: List<BusStop>,
    val routeStopLinks: List<RouteStopLink>,
    val paths: List<RoutePath>
)

/**
 * Single source of truth repository for public bus transit in HCMC.
 */
interface BusRepository {

    // --- Offline-First Local Data Streams ---
    fun getAllRoutes(): Flow<List<Route>>
    fun getRouteById(routeId: Int): Flow<Route?>
    fun getVariantsForRoute(routeId: Int): Flow<List<RouteVariant>>
    fun getRoutePath(routeId: Int, varId: Int): Flow<RoutePath?>
    fun searchRoutes(query: String): Flow<List<Route>>
    fun searchStops(query: String): Flow<List<BusStop>>
    fun getStopsInBounds(minLat: Double, maxLat: Double, minLng: Double, maxLng: Double): Flow<List<BusStop>>
    fun getStopById(stopId: Int): Flow<BusStop?>
    fun getStopsForRouteVar(routeId: Int, varId: Int): Flow<List<BusStop>>

    // --- Phase 10: Offline Static Transit Dataset Lifecycle ---
    fun observeStaticDatasetMetadata(): Flow<StaticDatasetMetadata?>
    fun observeDatasetSyncProgress(): Flow<DatasetSyncProgress?>
    suspend fun getStaticDatasetMetadata(): StaticDatasetMetadata?
    suspend fun ensureInitialStaticDatasetLoaded(): Boolean
    suspend fun updateFullStaticDatasetFromEbms(): DatasetUpdateOutcome

    // --- Synchronization Operations (Engine) ---
    suspend fun syncRoutes(): NetworkResult<Int>
    suspend fun syncStops(): NetworkResult<Int>
    suspend fun syncRouteDetailAndVariants(routeId: Int): NetworkResult<Route>
    suspend fun syncStopsForRouteVar(routeId: Int, varId: Int): NetworkResult<List<BusStop>>
    suspend fun ensureRoutePath(routeId: Int, varId: Int): NetworkResult<RoutePath>
    suspend fun getLastSyncTimestamp(syncType: String): Long?
    suspend fun getRouteCount(): Int
    suspend fun getStopCount(): Int

    // --- Realtime Network Operations ---
    suspend fun fetchRealtimePrediction(stopId: Int): NetworkResult<List<Prediction>>
    suspend fun fetchRealtimePredictionByCode(stopCode: String): NetworkResult<List<Prediction>>
    suspend fun fetchPredictNextStops(routeId: Int, varId: Int, stopId: Int, maxNextStops: Int = 3): NetworkResult<List<Prediction>>
    suspend fun fetchRouteVariantVehicles(
        routeId: Int,
        varId: Int,
        routeStops: List<BusStop>,
        previousVehicles: Map<String, RouteVehicleTelemetry> = emptyMap()
    ): NetworkResult<RouteVehicleAggregator.DeduplicationResult>

    fun observePollingDiagnostics(): Flow<PollingDiagnosticsSnapshot> = emptyFlow()

    suspend fun fetchMultiRouteVehicles(
        targets: List<RouteVariantPollingTarget>,
        priorityRouteId: Int? = null,
        previousByRouteVar: Map<Pair<Int, Int>, Map<String, RouteVehicleTelemetry>> = emptyMap()
    ): Map<Pair<Int, Int>, NetworkResult<RouteVehicleAggregator.DeduplicationResult>> = emptyMap()

    // --- Phase 13: Timetable & Operating Hours ---
    suspend fun getTimetablesForRoute(routeId: Int): NetworkResult<List<Timetable>> =
        NetworkResult.Success(emptyList())
    suspend fun getTripsForTimetable(routeId: Int, timetableId: Int): NetworkResult<List<Trip>> =
        NetworkResult.Success(emptyList())

    // --- Phase 1.2.0: Transit Graph Snapshot & Cached Schedule Access ---
    suspend fun loadTransitStaticSnapshot(): TransitStaticSnapshot =
        TransitStaticSnapshot(
            datasetVersion = "",
            checksum = "",
            routes = emptyList(),
            variants = emptyList(),
            stops = emptyList(),
            routeStopLinks = emptyList(),
            paths = emptyList()
        )

    suspend fun getCachedOrFetchTimetables(
        routeId: Int,
        maxCacheAgeMs: Long = 24 * 60 * 60 * 1000L
    ): NetworkResult<List<Timetable>> = getTimetablesForRoute(routeId)

    suspend fun getCachedOrFetchTrips(
        routeId: Int,
        timetableId: Int,
        maxCacheAgeMs: Long = 24 * 60 * 60 * 1000L
    ): NetworkResult<List<Trip>> = getTripsForTimetable(routeId, timetableId)

    // --- Phase 13: License Plate Fleet Lookup ---
    fun searchActiveVehiclesByPlate(query: String): List<com.hcmcbustracker.core.model.ActiveVehicleSummary> =
        com.hcmcbustracker.core.model.ActiveFleetRegistry.searchByPlate(query)
    fun getActiveVehicleByPlate(plateNumber: String): com.hcmcbustracker.core.model.ActiveVehicleSummary? =
        com.hcmcbustracker.core.model.ActiveFleetRegistry.getVehicle(plateNumber)

    // --- User Favorites ---
    fun isStopFavorite(stopId: Int): Flow<Boolean>
    suspend fun toggleFavoriteStop(stopId: Int)
    fun getFavoriteStops(): Flow<List<BusStop>>

    fun isRouteFavorite(routeId: Int): Flow<Boolean>
    suspend fun toggleFavoriteRoute(routeId: Int)
    fun getFavoriteRoutes(): Flow<List<Route>>
    suspend fun cleanupOrphanFavorites()

    // --- Search History ---
    fun getSearchHistory(): Flow<List<SearchHistoryItem>>
    suspend fun addSearchHistory(query: String, type: SearchHistoryType = SearchHistoryType.GENERAL)
    suspend fun removeSearchHistoryItem(query: String)
    suspend fun clearSearchHistory()

    // --- App Settings & User Preferences ---
    fun getUserPreferences(): Flow<UserPreferences>
    suspend fun setThemeMode(mode: AppThemeMode)
    suspend fun setPollingIntervalSeconds(seconds: Int)
    suspend fun setNotificationsEnabled(enabled: Boolean)
    suspend fun setArrivalAlertThresholds(timeMinutes: Int, distanceMeters: Double)
    suspend fun toggleStopNotification(stopId: Int, enabled: Boolean)
    suspend fun clearCache()

    // --- v1.2.1 (Room v5): Passive Analytics, Last-Known Vehicles, Watches & Recent Places ---
    suspend fun getCorridorSpeedPrior(
        routeId: Int,
        varId: Int,
        timeBucket: com.hcmcbustracker.core.model.TimeBucket,
        isWeekend: Boolean,
        minSamples: Int = 5
    ): Double? = null

    suspend fun getVehicleLastSeen(plateNumber: String): com.hcmcbustracker.core.model.VehicleLastSeen? = null
    fun observeVehicleLastSeen(plateNumber: String): Flow<com.hcmcbustracker.core.model.VehicleLastSeen?> = emptyFlow()

    fun observeArrivalWatchConfigs(): Flow<List<com.hcmcbustracker.core.model.ArrivalWatchConfig>> = emptyFlow()
    suspend fun saveArrivalWatchConfig(config: com.hcmcbustracker.core.model.ArrivalWatchConfig) {}
    suspend fun deleteArrivalWatchConfig(watchId: String) {}

    fun observeRecentPlaces(limit: Int = 20): Flow<List<com.hcmcbustracker.core.model.RecentPlace>> = emptyFlow()
    suspend fun saveRecentPlace(place: com.hcmcbustracker.core.model.RecentPlace) {}
    suspend fun deleteRecentPlace(placeKey: String) {}
    suspend fun getPinnedPlace(type: com.hcmcbustracker.core.model.RecentPlaceType): com.hcmcbustracker.core.model.RecentPlace? = null

    suspend fun getBackgroundSyncSummary(): com.hcmcbustracker.core.model.BackgroundSyncSummary =
        com.hcmcbustracker.core.model.BackgroundSyncSummary()
    suspend fun clearLocalAnalyticsData() {}

    suspend fun setAlertSoundVibration(soundEnabled: Boolean, vibrationEnabled: Boolean) {}
    suspend fun setQuietHours(enabled: Boolean, startHour: Int, endHour: Int) {}
    suspend fun setWatchMaxDurationMinutes(minutes: Int) {}
    suspend fun setBackgroundOptimization(enabled: Boolean, wifiOnlyStaticSync: Boolean) {}
    suspend fun setAutoCheckUpdates(enabled: Boolean) {}
    suspend fun setSkippedUpdateVersionCode(versionCode: Int) {}
    suspend fun toggleFavoriteRoutePair(pair: com.hcmcbustracker.core.model.FavoriteRoutePair) {}
}
