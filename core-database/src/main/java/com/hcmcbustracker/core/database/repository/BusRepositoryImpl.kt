package com.hcmcbustracker.core.database.repository

import android.content.Context
import androidx.room.withTransaction
import com.hcmcbustracker.core.database.BusTrackerDatabase
import com.hcmcbustracker.core.database.entity.BusStopEntity
import com.hcmcbustracker.core.database.entity.FavoriteRouteEntity
import com.hcmcbustracker.core.database.entity.FavoriteStopEntity
import com.hcmcbustracker.core.database.entity.RouteEntity
import com.hcmcbustracker.core.database.entity.RouteStopCrossReference
import com.hcmcbustracker.core.database.entity.SyncMetadataEntity
import com.hcmcbustracker.core.database.mapper.toCachedEntity
import com.hcmcbustracker.core.database.mapper.toDomain
import com.hcmcbustracker.core.database.mapper.toEntity
import com.hcmcbustracker.core.database.seed.StaticDatasetManager
import com.hcmcbustracker.core.database.seed.StaticDatasetManager.toDomain
import com.hcmcbustracker.core.model.AppThemeMode
import com.hcmcbustracker.core.model.BusStop
import com.hcmcbustracker.core.model.DatasetSyncProgress
import com.hcmcbustracker.core.model.DatasetUpdateOutcome
import com.hcmcbustracker.core.model.EndpointCapabilityRegistry
import com.hcmcbustracker.core.model.NetworkResult
import com.hcmcbustracker.core.model.PollingDiagnosticsSnapshot
import com.hcmcbustracker.core.model.Prediction
import com.hcmcbustracker.core.model.Route
import com.hcmcbustracker.core.model.RouteNumberComparator
import com.hcmcbustracker.core.model.RoutePath
import com.hcmcbustracker.core.model.RouteVariant
import com.hcmcbustracker.core.model.RouteVariantPollingTarget
import com.hcmcbustracker.core.model.RouteVehicleAggregator
import com.hcmcbustracker.core.model.RouteVehicleTelemetry
import com.hcmcbustracker.core.model.SearchHistoryItem
import com.hcmcbustracker.core.model.SearchHistoryType
import com.hcmcbustracker.core.model.StaticDatasetMetadata
import com.hcmcbustracker.core.model.UserPreferences
import com.hcmcbustracker.core.model.VietnameseNormalizer
import com.hcmcbustracker.core.network.api.EbmsApiService
import com.hcmcbustracker.core.network.mapper.toDomain
import com.hcmcbustracker.core.network.polling.GlobalPollingCoordinator
import com.hcmcbustracker.core.network.polling.PollingResourceKey
import com.hcmcbustracker.core.network.util.SafeApiCall
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BusRepositoryImpl @Inject constructor(
    private val database: BusTrackerDatabase,
    private val apiService: EbmsApiService,
    private val json: Json,
    @ApplicationContext private val context: Context,
    private val pollingCoordinator: GlobalPollingCoordinator
) : BusRepository {

    constructor(
        database: BusTrackerDatabase,
        apiService: EbmsApiService,
        json: Json,
        context: Context
    ) : this(database, apiService, json, context, GlobalPollingCoordinator())

    private val routeDao = database.routeDao()
    private val routeVariantDao = database.routeVariantDao()
    private val busStopDao = database.busStopDao()
    private val routePathDao = database.routePathDao()
    private val favoriteStopDao = database.favoriteStopDao()
    private val favoriteRouteDao = database.favoriteRouteDao()
    private val syncMetadataDao = database.syncMetadataDao()
    private val staticDatasetMetadataDao = database.staticDatasetMetadataDao()
    private val timetableCacheDao = database.timetableCacheDao()
    private val passiveCollector = com.hcmcbustracker.core.database.collector.PassiveTransitCollector(
        database = database,
        scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO),
        isEnabledProvider = { _userPreferencesFlow.value.backgroundOptimizationEnabled }
    )

    private val prefs = context.getSharedPreferences("hcmc_bus_tracker_prefs", Context.MODE_PRIVATE)
    private val _userPreferencesFlow = MutableStateFlow(loadInitialPreferences())
    private val _searchHistoryFlow = MutableStateFlow<List<SearchHistoryItem>>(loadInitialSearchHistory())
    private val _datasetSyncProgress = MutableStateFlow<DatasetSyncProgress?>(null)

    private fun loadInitialPreferences(): UserPreferences {
        val themeOrdinal = prefs.getInt("pref_theme_mode", AppThemeMode.SYSTEM.ordinal)
        val themeMode = AppThemeMode.entries.getOrElse(themeOrdinal) { AppThemeMode.SYSTEM }
        val pollingSec = prefs.getInt("pref_polling_interval", 15)
        val notifEnabled = prefs.getBoolean("pref_notifications_enabled", true)
        val timeMin = prefs.getInt("pref_alert_time_minutes", 5)
        val distMeters = prefs.getFloat("pref_alert_distance_meters", 1000f).toDouble()
        val disabledStops = prefs.getStringSet("pref_disabled_stop_notifications", emptySet())
            ?.mapNotNull { it.toIntOrNull() }
            ?.toSet()
            .orEmpty()
        val pairsRaw = prefs.getString("pref_favorite_route_pairs", null)
        val pairs = if (pairsRaw != null) {
            try {
                json.decodeFromString<List<com.hcmcbustracker.core.model.FavoriteRoutePair>>(pairsRaw)
            } catch (_: Exception) {
                emptyList()
            }
        } else emptyList()
        return UserPreferences(
            themeMode = themeMode,
            pollingIntervalSeconds = pollingSec,
            notificationsEnabled = notifEnabled,
            alertTimeMinutes = timeMin,
            alertDistanceMeters = distMeters,
            disabledStopNotificationIds = disabledStops,
            alertSoundEnabled = prefs.getBoolean("pref_alert_sound", true),
            alertVibrationEnabled = prefs.getBoolean("pref_alert_vibration", true),
            quietHoursEnabled = prefs.getBoolean("pref_quiet_hours_enabled", false),
            quietHoursStartHour = prefs.getInt("pref_quiet_hours_start", 22),
            quietHoursEndHour = prefs.getInt("pref_quiet_hours_end", 6),
            watchMaxDurationMinutes = prefs.getInt("pref_watch_max_duration_min", 45),
            backgroundOptimizationEnabled = prefs.getBoolean("pref_bg_optimization", true),
            wifiOnlyStaticSync = prefs.getBoolean("pref_wifi_only_static_sync", true),
            autoCheckUpdates = prefs.getBoolean("pref_auto_check_updates", true),
            skippedUpdateVersionCode = prefs.getInt("pref_skipped_update_vc", -1),
            favoriteRoutePairs = pairs
        )
    }

    private fun loadInitialSearchHistory(): List<SearchHistoryItem> {
        val raw = prefs.getString("pref_search_history", null) ?: return emptyList()
        return try {
            json.decodeFromString<List<SearchHistoryItem>>(raw)
        } catch (_: Exception) {
            emptyList()
        }
    }

    override fun getAllRoutes(): Flow<List<Route>> =
        routeDao.getAllRoutes().map { entities ->
            entities.map { it.toDomain() }.sortedWith(RouteNumberComparator.ROUTE_COMPARATOR)
        }

    override fun getRouteById(routeId: Int): Flow<Route?> =
        routeDao.getRouteById(routeId).map { it?.toDomain() }

    override fun getVariantsForRoute(routeId: Int): Flow<List<RouteVariant>> =
        routeVariantDao.getVariantsForRoute(routeId).map { entities -> entities.map { it.toDomain() } }

    override fun getRoutePath(routeId: Int, varId: Int): Flow<RoutePath?> =
        routePathDao.getPath("${routeId}_${varId}").map { it?.toDomain(json) }

    override fun searchRoutes(query: String): Flow<List<Route>> {
        val cleanQuery = VietnameseNormalizer.removeAccents(query)
        return routeDao.searchRoutes(cleanQuery).map { entities ->
            entities.map { it.toDomain() }.sortedWith(RouteNumberComparator.ROUTE_COMPARATOR)
        }
    }

    override fun searchStops(query: String): Flow<List<BusStop>> {
        val cleanQuery = VietnameseNormalizer.removeAccents(query)
        return busStopDao.searchStops(cleanQuery).map { entities -> entities.map { it.toDomain() } }
    }

    override fun getStopsInBounds(minLat: Double, maxLat: Double, minLng: Double, maxLng: Double): Flow<List<BusStop>> =
        busStopDao.getStopsInBounds(minLat, maxLat, minLng, maxLng).map { entities -> entities.map { it.toDomain() } }

    override fun getStopById(stopId: Int): Flow<BusStop?> =
        busStopDao.getStopById(stopId).map { it?.toDomain() }

    override fun getStopsForRouteVar(routeId: Int, varId: Int): Flow<List<BusStop>> =
        busStopDao.getStopsForRouteVar(routeId, varId).map { entities -> entities.map { it.toDomain() } }

    // --- PHASE 10: OFFLINE STATIC TRANSIT DATASET LIFECYCLE ---

    override fun observeStaticDatasetMetadata(): Flow<StaticDatasetMetadata?> =
        staticDatasetMetadataDao.observeMetadata().map { it?.toDomain() }

    override fun observeDatasetSyncProgress(): Flow<DatasetSyncProgress?> =
        _datasetSyncProgress.asStateFlow()

    override suspend fun getStaticDatasetMetadata(): StaticDatasetMetadata? =
        staticDatasetMetadataDao.getMetadataOnce()?.toDomain()

    override suspend fun ensureInitialStaticDatasetLoaded(): Boolean =
        StaticDatasetManager.ensureInitialStaticDatasetLoaded(
            database = database,
            context = context,
            json = json,
            progressFlow = _datasetSyncProgress
        )

    override suspend fun updateFullStaticDatasetFromEbms(): DatasetUpdateOutcome =
        StaticDatasetManager.updateFullStaticDatasetFromEbms(
            database = database,
            apiService = apiService,
            context = context,
            json = json,
            progressFlow = _datasetSyncProgress
        )

    // --- DATA SYNC OPERATIONS ---

    override suspend fun syncRoutes(): NetworkResult<Int> {
        return executeWithRetry {
            val comboDtos = apiService.getRoutesForCombo()
            val entities = comboDtos.map { dto ->
                val domain = dto.toDomain()
                val searchStr = "${domain.routeNo} ${domain.name} ${VietnameseNormalizer.removeAccents(domain.name)}"
                RouteEntity(
                    id = domain.id,
                    routeNo = domain.routeNo,
                    name = domain.name,
                    normalizedSearch = VietnameseNormalizer.removeAccents(searchStr)
                )
            }

            database.withTransaction {
                routeDao.insertRoutes(entities)
                syncMetadataDao.recordSync(
                    SyncMetadataEntity(
                        syncType = "ROUTES",
                        lastSyncTimestamp = System.currentTimeMillis(),
                        itemCount = entities.size,
                        isSuccess = true
                    )
                )
            }
            entities.size
        }
    }

    override suspend fun syncStops(): NetworkResult<Int> {
        return executeWithRetry {
            val autocompleteDto = apiService.getStopsForAutocomplete()
            val labels = autocompleteDto.l
            val values = autocompleteDto.v
            val ids = autocompleteDto.g

            val count = minOf(values.size, ids.size)
            val entities = ArrayList<BusStopEntity>(count)

            for (i in 0 until count) {
                val stopId = ids[i]
                val rawValue = values[i] // e.g. "[Q1 031] Bến Bạch Đằng (21 Tôn Đức Thắng, Quận 1)"
                val rawLabel = if (i < labels.size) labels[i] else ""

                var code = ""
                var name = rawValue
                var address = ""

                // Extract code from [CODE]
                val codeMatch = Regex("\\[(.*?)\\]\\s*(.*)").find(rawValue)
                if (codeMatch != null) {
                    code = codeMatch.groupValues[1]
                    name = codeMatch.groupValues[2]
                }

                // Extract address in parenthesis e.g. (21 Tôn Đức Thắng, Quận 1)
                val parenMatch = Regex("(.*?)\\s*\\((.*)\\)").find(name)
                if (parenMatch != null) {
                    name = parenMatch.groupValues[1].trim()
                    address = parenMatch.groupValues[2].trim()
                }

                val searchStr = "$code $name $address $rawLabel ${VietnameseNormalizer.removeAccents(name)} ${VietnameseNormalizer.removeAccents(address)}"

                entities.add(
                    BusStopEntity(
                        id = stopId,
                        code = code,
                        name = name,
                        stopType = "Trạm dừng",
                        zone = address,
                        ward = null,
                        addressNo = "",
                        street = address,
                        supportDisability = false,
                        status = "Đang khai thác",
                        lat = 0.0, // Detailed Lat/Lng updated when route stops are fetched
                        lng = 0.0,
                        searchKeywords = rawLabel,
                        routesRaw = "",
                        normalizedSearch = VietnameseNormalizer.removeAccents(searchStr)
                    )
                )
            }

            database.withTransaction {
                busStopDao.insertStops(entities)
                syncMetadataDao.recordSync(
                    SyncMetadataEntity(
                        syncType = "STOPS",
                        lastSyncTimestamp = System.currentTimeMillis(),
                        itemCount = entities.size,
                        isSuccess = true
                    )
                )
            }
            entities.size
        }
    }

    override suspend fun syncRouteDetailAndVariants(routeId: Int): NetworkResult<Route> {
        return executeWithRetry {
            val detailDto = apiService.getRouteById(routeId)
            val variantDtos = apiService.getVarsByRoute(routeId)

            val domainRoute = detailDto.toDomain()
            val domainVariants = variantDtos.map { it.toDomain() }

            database.withTransaction {
                routeDao.insertRoute(domainRoute.toEntity())
                routeVariantDao.insertVariants(domainVariants.map { it.toEntity() })
            }
            domainRoute
        }
    }

    override suspend fun syncStopsForRouteVar(routeId: Int, varId: Int): NetworkResult<List<BusStop>> {
        return executeWithRetry {
            val stopDtos = apiService.getStopsByVar(routeId, varId)
            val domainStops = stopDtos.map { it.toDomain() }

            val stopEntities = domainStops.map { it.toEntity() }
            val crossRefs = domainStops.mapIndexed { index, stop ->
                RouteStopCrossReference(
                    routeId = routeId,
                    varId = varId,
                    stopId = stop.id,
                    orderIndex = index
                )
            }

            database.withTransaction {
                busStopDao.insertStops(stopEntities)
                busStopDao.replaceRouteStopRefs(routeId, varId, crossRefs)
            }
            domainStops
        }
    }

    override suspend fun ensureRoutePath(routeId: Int, varId: Int): NetworkResult<RoutePath> {
        val compositeKey = "${routeId}_${varId}"
        val cached = routePathDao.getPathOnce(compositeKey)
        if (cached != null) {
            return NetworkResult.Success(cached.toDomain(json))
        }

        return executeWithRetry {
            val dto = apiService.getPathsByVar(routeId, varId)
            val domainPath = dto.toDomain(routeId, varId)
            routePathDao.insertPath(domainPath.toEntity(json))
            domainPath
        }
    }

    override suspend fun getLastSyncTimestamp(syncType: String): Long? {
        return syncMetadataDao.getSyncMetadata(syncType)?.lastSyncTimestamp
    }

    override suspend fun getRouteCount(): Int {
        return routeDao.getRouteCount()
    }

    override suspend fun getStopCount(): Int {
        return busStopDao.getTotalStopCount()
    }

    // --- REALTIME PREDICTION OPERATIONS ---

    override fun observePollingDiagnostics(): Flow<PollingDiagnosticsSnapshot> =
        pollingCoordinator.diagnostics

    override suspend fun fetchRealtimePrediction(stopId: Int): NetworkResult<List<Prediction>> {
        val result = executePredictionListCall(
            key = PollingResourceKey(
                endpointId = EndpointCapabilityRegistry.ENDPOINT_PREDICT_BY_STOP_ID,
                scopeParams = mapOf("stopId" to stopId.toString())
            ),
            bypassCache = true
        ) { apiService.getPredictionByStopId(stopId) }
        if (result is NetworkResult.Success && result.data.isNotEmpty()) {
            passiveCollector.onStopPredictionsObserved(stopId, "", result.data)
        }
        return result
    }

    override suspend fun fetchRealtimePredictionByCode(stopCode: String): NetworkResult<List<Prediction>> =
        executePredictionListCall(
            key = PollingResourceKey(
                endpointId = EndpointCapabilityRegistry.ENDPOINT_PREDICT_BY_STOP_CODE,
                scopeParams = mapOf("stopCode" to stopCode.trim())
            ),
            bypassCache = true
        ) { apiService.getPredictionByStopCode(stopCode) }

    override suspend fun fetchPredictNextStops(
        routeId: Int,
        varId: Int,
        stopId: Int,
        maxNextStops: Int
    ): NetworkResult<List<Prediction>> =
        executePredictionListCall(
            key = PollingResourceKey(
                endpointId = EndpointCapabilityRegistry.ENDPOINT_PREDICT_NEXT_STOPS,
                scopeParams = mapOf(
                    "routeId" to routeId.toString(),
                    "varId" to varId.toString(),
                    "stopId" to stopId.toString(),
                    "max" to maxNextStops.toString()
                )
            ),
            bypassCache = true
        ) { apiService.getPredictNextStops(routeId, varId, stopId, maxNextStops) }

    private suspend fun executePredictionListCall(
        key: PollingResourceKey,
        bypassCache: Boolean,
        timeoutMs: Long = 10_000L,
        block: suspend () -> List<com.hcmcbustracker.core.network.dto.PredictionDto>
    ): NetworkResult<List<Prediction>> {
        return pollingCoordinator.executeCoalesced(
            key = key,
            bypassCache = bypassCache
        ) {
            val requestStartedAt = System.currentTimeMillis()
            val netRes = SafeApiCall.execute(timeoutMs = timeoutMs, block = block)
            val responseTime = System.currentTimeMillis()
            when (netRes) {
                is NetworkResult.Success -> {
                    val receivedAt = System.currentTimeMillis()
                    NetworkResult.Success(
                        netRes.data.map {
                            it.toDomain(
                                receivedTimeMillis = responseTime,
                                requestStartedTimeMillis = requestStartedAt,
                                predictionReceivedTimeMillis = receivedAt
                            )
                        }
                    )
                }
                is NetworkResult.Error -> netRes
                is NetworkResult.Loading -> netRes
            }
        }
    }

    override suspend fun fetchRouteVariantVehicles(
        routeId: Int,
        varId: Int,
        routeStops: List<BusStop>,
        previousVehicles: Map<String, RouteVehicleTelemetry>
    ): NetworkResult<RouteVehicleAggregator.DeduplicationResult> {
        val resultMap = fetchMultiRouteVehicles(
            targets = listOf(RouteVariantPollingTarget(routeId = routeId, varId = varId, routeStops = routeStops)),
            priorityRouteId = routeId,
            previousByRouteVar = mapOf((routeId to varId) to previousVehicles)
        )
        return resultMap[routeId to varId] ?: NetworkResult.Success(
            RouteVehicleAggregator.DeduplicationResult(
                vehicles = emptyList(),
                totalRawRecords = 0,
                duplicatesRemoved = 0
            )
        )
    }

    override suspend fun fetchMultiRouteVehicles(
        targets: List<RouteVariantPollingTarget>,
        priorityRouteId: Int?,
        previousByRouteVar: Map<Pair<Int, Int>, Map<String, RouteVehicleTelemetry>>
    ): Map<Pair<Int, Int>, NetworkResult<RouteVehicleAggregator.DeduplicationResult>> {
        if (targets.isEmpty()) return emptyMap()
        val cycleStartedAt = System.currentTimeMillis()

        // Never sacrifice active/priority route freshness behind background routes
        val orderedTargets = targets.sortedBy { if (it.routeId == priorityRouteId) 0 else 1 }
        val checkpointsByTarget = LinkedHashMap<Pair<Int, Int>, List<BusStop>>(orderedTargets.size)
        for (target in orderedTargets) {
            val effectiveStops = target.routeStops.ifEmpty {
                busStopDao.getStopsForRouteVar(target.routeId, target.varId)
                    .firstOrNull()?.map { it.toDomain() } ?: emptyList()
            }
            checkpointsByTarget[target.routeId to target.varId] = selectCheckpointStops(effectiveStops)
        }

        // Collect unique checkpoint stops across targets while marking priority checkpoints bypassCache=true
        val priorityStopIds = HashSet<Int>()
        val allUniqueStops = LinkedHashMap<Int, BusStop>()
        for (target in orderedTargets) {
            val cps = checkpointsByTarget[target.routeId to target.varId].orEmpty()
            val isPriority = target.routeId == priorityRouteId
            for (stop in cps) {
                if (isPriority) priorityStopIds.add(stop.id)
                allUniqueStops.putIfAbsent(stop.id, stop)
            }
        }

        if (allUniqueStops.isEmpty()) {
            return orderedTargets.associate { (rId, vId, _) ->
                (rId to vId) to NetworkResult.Success(
                    RouteVehicleAggregator.DeduplicationResult(emptyList(), 0, 0)
                )
            }
        }

        // Order stop queries so priority route stops acquire permits first
        val sortedStopList = allUniqueStops.values.sortedBy { if (it.id in priorityStopIds) 0 else 1 }
        val requestStartedAt = System.currentTimeMillis()

        val stopResponses: Map<Int, NetworkResult<List<Prediction>>> = coroutineScope {
            sortedStopList.map { stop ->
                async {
                    val key = PollingResourceKey(
                        endpointId = EndpointCapabilityRegistry.ENDPOINT_PREDICT_BY_STOP_ID,
                        scopeParams = mapOf("stopId" to stop.id.toString())
                    )
                    val res = executePredictionListCall(
                        key = key,
                        bypassCache = stop.id in priorityStopIds,
                        timeoutMs = 8_000L
                    ) { apiService.getPredictionByStopId(stop.id) }
                    stop.id to res
                }
            }.awaitAll().toMap()
        }

        val processingStart = System.currentTimeMillis()
        val outcomes = LinkedHashMap<Pair<Int, Int>, NetworkResult<RouteVehicleAggregator.DeduplicationResult>>(orderedTargets.size)
        val allAges = mutableListOf<Long>()
        var newDtsCount = 0
        var totalMergedVehicles = 0

        for (target in orderedTargets) {
            val key = target.routeId to target.varId
            val checkpoints = checkpointsByTarget[key].orEmpty()
            if (checkpoints.isEmpty()) {
                outcomes[key] = NetworkResult.Success(
                    RouteVehicleAggregator.DeduplicationResult(emptyList(), 0, 0)
                )
                continue
            }

            var successCount = 0
            var firstError: NetworkResult.Error? = null
            val targetPredictions = mutableListOf<Prediction>()

            for (cp in checkpoints) {
                when (val stopRes = stopResponses[cp.id]) {
                    is NetworkResult.Success -> {
                        successCount++
                        targetPredictions.addAll(stopRes.data)
                    }
                    is NetworkResult.Error -> {
                        if (firstError == null || stopRes.code == 429) {
                            firstError = stopRes
                        }
                    }
                    else -> {}
                }
            }

            if (successCount == 0 && firstError != null) {
                outcomes[key] = firstError
            } else {
                val nowMs = System.currentTimeMillis()
                val merged = RouteVehicleAggregator.aggregateAndMerge(
                    routeId = target.routeId,
                    varId = target.varId,
                    predictions = targetPredictions,
                    requestStartedAtMillis = requestStartedAt,
                    predictionReceivedAtMillis = nowMs,
                    previousVehicles = previousByRouteVar[key].orEmpty(),
                    currentMillis = nowMs
                )
                outcomes[key] = NetworkResult.Success(merged)
                if (merged.vehicles.isNotEmpty()) {
                    passiveCollector.onRouteVehiclesObserved(
                        routeId = target.routeId,
                        varId = target.varId,
                        vehicles = merged.vehicles
                    )
                }
                for (v in merged.vehicles) {
                    totalMergedVehicles++
                    if (!v.isGpsTimestampUnchanged) newDtsCount++
                    val age = v.computeGpsAgeSeconds(nowMs)
                    if (age >= 0L) allAges.add(age)
                }
            }
        }

        val finishedAt = System.currentTimeMillis()
        pollingCoordinator.recordCycleMetrics(
            cycleDurationMs = finishedAt - cycleStartedAt,
            processingDelayMs = finishedAt - processingStart,
            gpsAgesSeconds = allAges,
            newDtsCount = newDtsCount,
            totalComparedCount = totalMergedVehicles
        )

        return outcomes
    }

    /**
     * Selects up to 5 evenly distributed checkpoints covering 20%..100% along the variant corridor.
     */
    internal fun selectCheckpointStops(stops: List<BusStop>): List<BusStop> {
        if (stops.isEmpty()) return emptyList()
        val n = stops.size
        if (n <= 4) {
            return stops.takeLast(minOf(3, n)).distinctBy { it.id }
        }
        val indices = listOf(
            n / 5,
            (2 * n) / 5,
            (3 * n) / 5,
            (4 * n) / 5,
            n - 1
        ).distinct()
        return indices.mapNotNull { idx -> stops.getOrNull(idx) }.distinctBy { it.id }
    }

    // --- USER FAVORITES ---

    override fun isStopFavorite(stopId: Int): Flow<Boolean> =
        favoriteStopDao.isFavorite(stopId)

    override suspend fun toggleFavoriteStop(stopId: Int) {
        val isFav = favoriteStopDao.isFavorite(stopId).firstOrNull() ?: false
        if (isFav) {
            favoriteStopDao.removeFavorite(stopId)
        } else {
            favoriteStopDao.addFavorite(FavoriteStopEntity(stopId = stopId))
        }
    }

    override fun getFavoriteStops(): Flow<List<BusStop>> =
        favoriteStopDao.getFavoriteStops().map { entities -> entities.map { it.toDomain() } }

    override fun isRouteFavorite(routeId: Int): Flow<Boolean> =
        favoriteRouteDao.isFavorite(routeId)

    override suspend fun toggleFavoriteRoute(routeId: Int) {
        val isFav = favoriteRouteDao.isFavorite(routeId).firstOrNull() ?: false
        if (isFav) {
            favoriteRouteDao.removeFavorite(routeId)
        } else {
            favoriteRouteDao.addFavorite(FavoriteRouteEntity(routeId = routeId))
        }
    }

    override fun getFavoriteRoutes(): Flow<List<Route>> =
        favoriteRouteDao.getFavoriteRoutes().map { entities -> entities.map { it.toDomain() } }

    override suspend fun cleanupOrphanFavorites() {
        favoriteStopDao.cleanupOrphanFavorites()
        favoriteRouteDao.cleanupOrphanFavorites()
    }

    // --- SEARCH HISTORY ---

    override fun getSearchHistory(): Flow<List<SearchHistoryItem>> = _searchHistoryFlow.asStateFlow()

    override suspend fun addSearchHistory(query: String, type: SearchHistoryType) {
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) return
        val currentList = _searchHistoryFlow.value.toMutableList()
        currentList.removeAll { it.query.equals(cleanQuery, ignoreCase = true) }
        currentList.add(0, SearchHistoryItem(query = cleanQuery, type = type, timestamp = System.currentTimeMillis()))
        val trimmed = currentList.take(15)
        _searchHistoryFlow.value = trimmed
        try {
            val serialized = json.encodeToString(trimmed)
            prefs.edit().putString("pref_search_history", serialized).apply()
        } catch (_: Exception) {}
    }

    override suspend fun removeSearchHistoryItem(query: String) {
        val cleanQuery = query.trim()
        val updated = _searchHistoryFlow.value.filterNot { it.query.equals(cleanQuery, ignoreCase = true) }
        _searchHistoryFlow.value = updated
        try {
            val serialized = json.encodeToString(updated)
            prefs.edit().putString("pref_search_history", serialized).apply()
        } catch (_: Exception) {}
    }

    override suspend fun clearSearchHistory() {
        _searchHistoryFlow.value = emptyList()
        prefs.edit().remove("pref_search_history").apply()
    }

    // --- APP SETTINGS & USER PREFERENCES ---

    override fun getUserPreferences(): Flow<UserPreferences> = _userPreferencesFlow.asStateFlow()

    override suspend fun setThemeMode(mode: AppThemeMode) {
        prefs.edit().putInt("pref_theme_mode", mode.ordinal).apply()
        _userPreferencesFlow.value = _userPreferencesFlow.value.copy(themeMode = mode)
    }

    override suspend fun setPollingIntervalSeconds(seconds: Int) {
        val safeSeconds = seconds.coerceIn(10, 120)
        prefs.edit().putInt("pref_polling_interval", safeSeconds).apply()
        _userPreferencesFlow.value = _userPreferencesFlow.value.copy(pollingIntervalSeconds = safeSeconds)
    }

    override suspend fun setNotificationsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("pref_notifications_enabled", enabled).apply()
        _userPreferencesFlow.value = _userPreferencesFlow.value.copy(notificationsEnabled = enabled)
    }

    override suspend fun setArrivalAlertThresholds(timeMinutes: Int, distanceMeters: Double) {
        val safeMin = timeMinutes.coerceIn(1, 30)
        val safeDist = distanceMeters.coerceIn(200.0, 5000.0)
        prefs.edit()
            .putInt("pref_alert_time_minutes", safeMin)
            .putFloat("pref_alert_distance_meters", safeDist.toFloat())
            .apply()
        _userPreferencesFlow.value = _userPreferencesFlow.value.copy(
            alertTimeMinutes = safeMin,
            alertDistanceMeters = safeDist
        )
    }

    override suspend fun toggleStopNotification(stopId: Int, enabled: Boolean) {
        val current = _userPreferencesFlow.value.disabledStopNotificationIds.toMutableSet()
        if (enabled) {
            current.remove(stopId)
        } else {
            current.add(stopId)
        }
        val stringSet = current.map { it.toString() }.toSet()
        prefs.edit().putStringSet("pref_disabled_stop_notifications", stringSet).apply()
        _userPreferencesFlow.value = _userPreferencesFlow.value.copy(disabledStopNotificationIds = current)
    }

    override suspend fun clearCache() {
        routePathDao.clearAllPaths()
    }

    // --- v1.2.1 (Room v5): Passive Analytics, Last-Known Vehicles, Watches & Recent Places ---

    override suspend fun getCorridorSpeedPrior(
        routeId: Int,
        varId: Int,
        timeBucket: com.hcmcbustracker.core.model.TimeBucket,
        isWeekend: Boolean,
        minSamples: Int
    ): Double? {
        val rows = database.corridorSpeedStatDao()
            .getForVariantBucket(routeId, varId, timeBucket.name, isWeekend)
            .filter { it.sampleCount >= minSamples && it.avgSpeedMps in 0.8..25.0 }
        if (rows.isEmpty()) return null
        val totalWeight = rows.sumOf { it.sampleCount }.toDouble()
        return rows.sumOf { it.avgSpeedMps * it.sampleCount } / totalWeight
    }

    override suspend fun getVehicleLastSeen(plateNumber: String): com.hcmcbustracker.core.model.VehicleLastSeen? {
        val norm = com.hcmcbustracker.core.model.LicensePlateNormalizer.normalize(plateNumber)
        if (norm.isBlank()) return null
        return database.vehicleLastSeenDao().getByNormalizedPlate(norm)?.let { e ->
            com.hcmcbustracker.core.model.VehicleLastSeen(
                normalizedPlate = e.normalizedPlate,
                displayPlate = e.displayPlate,
                routeId = e.routeId,
                routeNo = e.routeNo,
                varId = e.varId,
                lastStopId = e.lastStopId,
                lastStopName = e.lastStopName,
                lastSeenAtMillis = e.lastSeenAtMillis,
                gpsTimestampMillis = e.gpsTimestampMillis
            )
        }
    }

    override fun observeVehicleLastSeen(plateNumber: String): Flow<com.hcmcbustracker.core.model.VehicleLastSeen?> {
        val norm = com.hcmcbustracker.core.model.LicensePlateNormalizer.normalize(plateNumber)
        return database.vehicleLastSeenDao().observeByNormalizedPlate(norm).map { e ->
            e?.let {
                com.hcmcbustracker.core.model.VehicleLastSeen(
                    normalizedPlate = it.normalizedPlate,
                    displayPlate = it.displayPlate,
                    routeId = it.routeId,
                    routeNo = it.routeNo,
                    varId = it.varId,
                    lastStopId = it.lastStopId,
                    lastStopName = it.lastStopName,
                    lastSeenAtMillis = it.lastSeenAtMillis,
                    gpsTimestampMillis = it.gpsTimestampMillis
                )
            }
        }
    }

    override fun observeArrivalWatchConfigs(): Flow<List<com.hcmcbustracker.core.model.ArrivalWatchConfig>> =
        database.arrivalWatchConfigDao().observeAll().map { list ->
            list.map { e ->
                com.hcmcbustracker.core.model.ArrivalWatchConfig(
                    watchId = e.watchId,
                    stopId = e.stopId,
                    stopName = e.stopName,
                    routeId = e.routeId,
                    routeNo = e.routeNo,
                    varId = e.varId,
                    plateNumber = e.plateNumber,
                    secondaryRouteId = e.secondaryRouteId,
                    secondaryRouteNo = e.secondaryRouteNo,
                    timeThresholdMinutes = e.timeThresholdMinutes,
                    distanceThresholdMeters = e.distanceThresholdMeters,
                    soundEnabled = e.soundEnabled,
                    vibrationEnabled = e.vibrationEnabled,
                    isEnabled = e.isEnabled,
                    createdAtMillis = e.createdAtMillis
                )
            }
        }

    override suspend fun saveArrivalWatchConfig(config: com.hcmcbustracker.core.model.ArrivalWatchConfig) {
        database.arrivalWatchConfigDao().upsert(
            com.hcmcbustracker.core.database.entity.ArrivalWatchConfigEntity(
                watchId = config.watchId,
                stopId = config.stopId,
                stopName = config.stopName,
                routeId = config.routeId,
                routeNo = config.routeNo,
                varId = config.varId,
                plateNumber = config.plateNumber,
                secondaryRouteId = config.secondaryRouteId,
                secondaryRouteNo = config.secondaryRouteNo,
                timeThresholdMinutes = config.timeThresholdMinutes,
                distanceThresholdMeters = config.distanceThresholdMeters,
                soundEnabled = config.soundEnabled,
                vibrationEnabled = config.vibrationEnabled,
                isEnabled = config.isEnabled,
                createdAtMillis = config.createdAtMillis
            )
        )
    }

    override suspend fun deleteArrivalWatchConfig(watchId: String) {
        database.arrivalWatchConfigDao().deleteById(watchId)
    }

    override fun observeRecentPlaces(limit: Int): Flow<List<com.hcmcbustracker.core.model.RecentPlace>> =
        database.recentPlaceDao().observeRecent(limit).map { list ->
            list.map { e ->
                val type = runCatching {
                    com.hcmcbustracker.core.model.RecentPlaceType.valueOf(e.placeType)
                }.getOrDefault(com.hcmcbustracker.core.model.RecentPlaceType.BUS_STOP)
                com.hcmcbustracker.core.model.RecentPlace(
                    placeKey = e.placeKey,
                    placeId = e.placeId,
                    stopId = e.stopId,
                    primaryLabel = e.primaryLabel,
                    secondaryLabel = e.secondaryLabel,
                    placeType = type,
                    // Never surface persisted lat/lng for non-public-stop Google place entries
                    stopLat = if (type == com.hcmcbustracker.core.model.RecentPlaceType.BUS_STOP) e.stopLat else null,
                    stopLng = if (type == com.hcmcbustracker.core.model.RecentPlaceType.BUS_STOP) e.stopLng else null,
                    lastUsedAtMillis = e.lastUsedAtMillis
                )
            }
        }

    override suspend fun saveRecentPlace(place: com.hcmcbustracker.core.model.RecentPlace) {
        // Google Maps Platform ToS §3.2.3: never persist lat/lng for Google Places entries
        val isPublicBusStop = place.placeType == com.hcmcbustracker.core.model.RecentPlaceType.BUS_STOP
        database.recentPlaceDao().upsert(
            com.hcmcbustracker.core.database.entity.RecentPlaceEntity(
                placeKey = place.placeKey,
                placeId = place.placeId,
                stopId = place.stopId,
                primaryLabel = place.primaryLabel,
                secondaryLabel = place.secondaryLabel,
                placeType = place.placeType.name,
                stopLat = if (isPublicBusStop) place.stopLat else null,
                stopLng = if (isPublicBusStop) place.stopLng else null,
                lastUsedAtMillis = place.lastUsedAtMillis
            )
        )
    }

    override suspend fun deleteRecentPlace(placeKey: String) {
        database.recentPlaceDao().deleteByKey(placeKey)
    }

    override suspend fun getPinnedPlace(type: com.hcmcbustracker.core.model.RecentPlaceType): com.hcmcbustracker.core.model.RecentPlace? {
        return database.recentPlaceDao().getPinnedByType(type.name)?.let { e ->
            com.hcmcbustracker.core.model.RecentPlace(
                placeKey = e.placeKey,
                placeId = e.placeId,
                stopId = e.stopId,
                primaryLabel = e.primaryLabel,
                secondaryLabel = e.secondaryLabel,
                placeType = type,
                stopLat = null,
                stopLng = null,
                lastUsedAtMillis = e.lastUsedAtMillis
            )
        }
    }

    override suspend fun getBackgroundSyncSummary(): com.hcmcbustracker.core.model.BackgroundSyncSummary {
        val since24h = System.currentTimeMillis() - 24L * 60 * 60 * 1000L
        val latest = database.backgroundSyncAuditDao().getLatest()
        return com.hcmcbustracker.core.model.BackgroundSyncSummary(
            requestsLast24h = database.backgroundSyncAuditDao().sumRequestsSince(since24h),
            bytesLast24h = database.backgroundSyncAuditDao().sumBytesSince(since24h),
            hourlyBudgetLimit = com.hcmcbustracker.core.network.polling.BackgroundBudgetLimiter.DEFAULT_HOURLY_CAP,
            corridorSampleRows = database.corridorSpeedStatDao().count(),
            headwaySampleRows = database.stopHeadwayStatDao().count(),
            lastSeenVehicleRows = database.vehicleLastSeenDao().count(),
            lastWorkerRunAtMillis = latest?.recordedAtMillis,
            lastWorkerName = latest?.workerName
        )
    }

    override suspend fun clearLocalAnalyticsData() {
        database.corridorSpeedStatDao().clearAll()
        database.stopHeadwayStatDao().clearAll()
        database.vehicleLastSeenDao().clearAll()
        database.backgroundSyncAuditDao().clearAll()
    }

    override suspend fun setAlertSoundVibration(soundEnabled: Boolean, vibrationEnabled: Boolean) {
        prefs.edit()
            .putBoolean("pref_alert_sound", soundEnabled)
            .putBoolean("pref_alert_vibration", vibrationEnabled)
            .apply()
        _userPreferencesFlow.value = _userPreferencesFlow.value.copy(
            alertSoundEnabled = soundEnabled,
            alertVibrationEnabled = vibrationEnabled
        )
    }

    override suspend fun setQuietHours(enabled: Boolean, startHour: Int, endHour: Int) {
        val s = startHour.coerceIn(0, 23)
        val e = endHour.coerceIn(0, 23)
        prefs.edit()
            .putBoolean("pref_quiet_hours_enabled", enabled)
            .putInt("pref_quiet_hours_start", s)
            .putInt("pref_quiet_hours_end", e)
            .apply()
        _userPreferencesFlow.value = _userPreferencesFlow.value.copy(
            quietHoursEnabled = enabled,
            quietHoursStartHour = s,
            quietHoursEndHour = e
        )
    }

    override suspend fun setWatchMaxDurationMinutes(minutes: Int) {
        val safe = minutes.coerceIn(15, 90)
        prefs.edit().putInt("pref_watch_max_duration_min", safe).apply()
        _userPreferencesFlow.value = _userPreferencesFlow.value.copy(watchMaxDurationMinutes = safe)
    }

    override suspend fun setBackgroundOptimization(enabled: Boolean, wifiOnlyStaticSync: Boolean) {
        prefs.edit()
            .putBoolean("pref_bg_optimization", enabled)
            .putBoolean("pref_wifi_only_static_sync", wifiOnlyStaticSync)
            .apply()
        _userPreferencesFlow.value = _userPreferencesFlow.value.copy(
            backgroundOptimizationEnabled = enabled,
            wifiOnlyStaticSync = wifiOnlyStaticSync
        )
        if (enabled) {
            com.hcmcbustracker.core.database.worker.BackgroundWorkScheduler.scheduleAll(context, wifiOnlyStaticSync)
        } else {
            com.hcmcbustracker.core.database.worker.BackgroundWorkScheduler.cancelAllNetworkWorkers(context)
        }
    }

    override suspend fun setAutoCheckUpdates(enabled: Boolean) {
        prefs.edit().putBoolean("pref_auto_check_updates", enabled).apply()
        _userPreferencesFlow.value = _userPreferencesFlow.value.copy(autoCheckUpdates = enabled)
    }

    override suspend fun setSkippedUpdateVersionCode(versionCode: Int) {
        prefs.edit().putInt("pref_skipped_update_vc", versionCode).apply()
        _userPreferencesFlow.value = _userPreferencesFlow.value.copy(skippedUpdateVersionCode = versionCode)
    }

    override suspend fun toggleFavoriteRoutePair(pair: com.hcmcbustracker.core.model.FavoriteRoutePair) {
        val current = _userPreferencesFlow.value.favoriteRoutePairs.toMutableList()
        val removed = current.removeAll { it.pairKey == pair.pairKey }
        if (!removed) {
            current.add(0, pair)
        }
        val trimmed = current.take(12)
        try {
            prefs.edit().putString("pref_favorite_route_pairs", json.encodeToString(trimmed)).apply()
        } catch (_: Exception) {}
        _userPreferencesFlow.value = _userPreferencesFlow.value.copy(favoriteRoutePairs = trimmed)
    }

    override suspend fun getTimetablesForRoute(routeId: Int): NetworkResult<List<com.hcmcbustracker.core.model.Timetable>> {
        return executeWithRetry {
            val dtos = apiService.getTimetableByRoute(routeId)
            dtos.map { it.toDomain() }
        }
    }

    override suspend fun getTripsForTimetable(routeId: Int, timetableId: Int): NetworkResult<List<com.hcmcbustracker.core.model.Trip>> {
        return executeWithRetry {
            val dtos = apiService.getTripsByTimetable(routeId, timetableId)
            dtos.map { it.toDomain() }
        }
    }

    override suspend fun loadTransitStaticSnapshot(): TransitStaticSnapshot = withContext(Dispatchers.IO) {
        if (routeDao.getRouteCount() == 0 || routeVariantDao.getVariantCount() == 0) {
            ensureInitialStaticDatasetLoaded()
        }
        val metadata = staticDatasetMetadataDao.getMetadataOnce()
        val routes = routeDao.getAllRoutesOnce().map { it.toDomain() }
        val variants = routeVariantDao.getAllVariantsOnce().map { it.toDomain() }
        val stops = busStopDao.getAllStopsOnce().map { it.toDomain() }
        val links = busStopDao.getAllRouteStopRefsOnce().map { ref ->
            RouteStopLink(
                routeId = ref.routeId,
                varId = ref.varId,
                stopId = ref.stopId,
                orderIndex = ref.orderIndex
            )
        }
        val paths = routePathDao.getAllPathsOnce().map { it.toDomain(json) }
        TransitStaticSnapshot(
            datasetVersion = metadata?.datasetVersion.orEmpty(),
            checksum = metadata?.checksum.orEmpty(),
            routes = routes,
            variants = variants,
            stops = stops,
            routeStopLinks = links,
            paths = paths
        )
    }

    override suspend fun getCachedOrFetchTimetables(
        routeId: Int,
        maxCacheAgeMs: Long
    ): NetworkResult<List<com.hcmcbustracker.core.model.Timetable>> {
        val now = System.currentTimeMillis()
        val cached = timetableCacheDao.getTimetablesForRouteOnce(routeId)
        if (cached.isNotEmpty() && cached.all { (now - it.cachedAtMillis) in 0L..maxCacheAgeMs }) {
            return NetworkResult.Success(cached.map { it.toDomain() })
        }
        val networkResult = getTimetablesForRoute(routeId)
        if (networkResult is NetworkResult.Success) {
            val fetchedAt = System.currentTimeMillis()
            database.withTransaction {
                timetableCacheDao.clearTimetablesForRoute(routeId)
                if (networkResult.data.isNotEmpty()) {
                    timetableCacheDao.insertTimetables(networkResult.data.map { it.toCachedEntity(fetchedAt) })
                }
            }
        }
        return networkResult
    }

    override suspend fun getCachedOrFetchTrips(
        routeId: Int,
        timetableId: Int,
        maxCacheAgeMs: Long
    ): NetworkResult<List<com.hcmcbustracker.core.model.Trip>> {
        val now = System.currentTimeMillis()
        val cached = timetableCacheDao.getTripsForTimetableOnce(routeId, timetableId)
        if (cached.isNotEmpty() && cached.all { (now - it.cachedAtMillis) in 0L..maxCacheAgeMs }) {
            return NetworkResult.Success(cached.map { it.toDomain() })
        }
        val networkResult = getTripsForTimetable(routeId, timetableId)
        if (networkResult is NetworkResult.Success) {
            val fetchedAt = System.currentTimeMillis()
            database.withTransaction {
                timetableCacheDao.clearTripsForTimetable(routeId, timetableId)
                if (networkResult.data.isNotEmpty()) {
                    timetableCacheDao.insertTrips(networkResult.data.map { it.toCachedEntity(fetchedAt) })
                }
            }
        }
        return networkResult
    }

    /**
     * Executes network actions with limited bounded retries and exponential backoff (1s, 2s).
     */
    private suspend fun <T> executeWithRetry(
        maxAttempts: Int = 3,
        block: suspend () -> T
    ): NetworkResult<T> {
        var currentAttempt = 0
        var lastException: Exception? = null

        while (currentAttempt < maxAttempts) {
            try {
                val result = block()
                return NetworkResult.Success(result)
            } catch (e: IOException) {
                lastException = e
                currentAttempt++
                if (currentAttempt < maxAttempts) {
                    delay(1000L * currentAttempt)
                }
            } catch (e: Exception) {
                return NetworkResult.Error(message = e.localizedMessage ?: "Lỗi dữ liệu", throwable = e)
            }
        }

        return NetworkResult.Error(
            message = lastException?.localizedMessage ?: "Kết nối mạng thất bại sau $maxAttempts lần thử",
            throwable = lastException
        )
    }
}
