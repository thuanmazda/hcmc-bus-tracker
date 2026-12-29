package com.hcmcbustracker.core.database.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.hcmcbustracker.core.database.BusTrackerDatabase
import com.hcmcbustracker.core.database.entity.BackgroundSyncAuditEntity
import com.hcmcbustracker.core.database.repository.BusRepository
import com.hcmcbustracker.core.model.DatasetUpdateOutcome
import com.hcmcbustracker.core.network.polling.BackgroundBudgetLimiter
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.firstOrNull
import java.util.concurrent.TimeUnit

/**
 * Periodic worker (every 7 days, Wi-Fi + battery not low) ensuring static route metadata stays fresh
 * without overwriting user favorites or consuming cellular data.
 */
@HiltWorker
class StaticDatasetCheckWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val repository: BusRepository,
    private val database: BusTrackerDatabase,
    private val budgetLimiter: BackgroundBudgetLimiter
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = repository.getUserPreferences().firstOrNull()
        if (prefs != null && (!prefs.backgroundOptimizationEnabled || !prefs.wifiOnlyStaticSync)) {
            return Result.success()
        }
        val meta = repository.getStaticDatasetMetadata()
        val ageMs = meta?.let { System.currentTimeMillis() - it.datasetUpdatedAt } ?: Long.MAX_VALUE
        if (ageMs < SEVEN_DAYS_MS) {
            return Result.success()
        }
        if (!budgetLimiter.tryAcquireSlot()) {
            return Result.retry()
        }
        val outcome = repository.updateFullStaticDatasetFromEbms()
        val succeeded = outcome !is DatasetUpdateOutcome.Failed
        database.backgroundSyncAuditDao().insert(
            BackgroundSyncAuditEntity(
                workerName = WORK_NAME,
                requestCount = if (succeeded) 1 else 0,
                bytesTransferred = 0L,
                succeeded = succeeded,
                note = when (outcome) {
                    is DatasetUpdateOutcome.Updated -> "Cập nhật ${outcome.metadata.totalRoutes} tuyến"
                    is DatasetUpdateOutcome.AlreadyUpToDate -> "Dữ liệu đã mới nhất"
                    is DatasetUpdateOutcome.Failed -> outcome.message
                },
                recordedAtMillis = System.currentTimeMillis()
            )
        )
        return if (succeeded) Result.success() else Result.retry()
    }

    companion object {
        const val WORK_NAME = "hcmc_static_dataset_check"
        private const val SEVEN_DAYS_MS = 7L * 24 * 60 * 60 * 1000L
    }
}

/**
 * Daily Wi-Fi + battery-not-low pre-warmer fetching timetables & trips for up to 15 favorite routes
 * at a gentle pace (1.5s spacing) so Journey Planner and Route Detail open instantly offline.
 */
@HiltWorker
class FavoriteTimetablePrewarmWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val repository: BusRepository,
    private val database: BusTrackerDatabase,
    private val budgetLimiter: BackgroundBudgetLimiter
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = repository.getUserPreferences().firstOrNull()
        if (prefs != null && !prefs.backgroundOptimizationEnabled) {
            return Result.success()
        }
        val favorites = repository.getFavoriteRoutes().firstOrNull().orEmpty().take(MAX_ROUTES_PER_RUN)
        if (favorites.isEmpty()) return Result.success()

        var requestsUsed = 0
        for (route in favorites) {
            if (isStopped) break
            if (!budgetLimiter.tryAcquireSlot()) break
            val ttResult = repository.getCachedOrFetchTimetables(route.id, maxCacheAgeMs = ONE_DAY_MS)
            requestsUsed++
            if (ttResult.isSuccess) {
                val activeTt = ttResult.getOrNull()?.firstOrNull { it.isCurrent }
                if (activeTt != null && budgetLimiter.tryAcquireSlot()) {
                    repository.getCachedOrFetchTrips(route.id, activeTt.id, maxCacheAgeMs = ONE_DAY_MS)
                    requestsUsed++
                }
            }
            delay(PACE_DELAY_MS)
        }

        database.backgroundSyncAuditDao().insert(
            BackgroundSyncAuditEntity(
                workerName = WORK_NAME,
                requestCount = requestsUsed,
                bytesTransferred = 0L,
                succeeded = true,
                note = "Làm ấm lịch trình cho ${favorites.size} tuyến yêu thích",
                recordedAtMillis = System.currentTimeMillis()
            )
        )
        return Result.success()
    }

    companion object {
        const val WORK_NAME = "hcmc_favorite_timetable_prewarm"
        private const val MAX_ROUTES_PER_RUN = 15
        private const val ONE_DAY_MS = 24L * 60 * 60 * 1000L
        private const val PACE_DELAY_MS = 1_500L
    }
}

/**
 * Weekly maintenance worker enforcing rolling retention limits (24h last-seen, 30d corridor/headway,
 * 7d audit log) and optimizing SQLite query plans.
 */
@HiltWorker
class LocalAnalyticsPruneWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val database: BusTrackerDatabase
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val now = System.currentTimeMillis()
        val deletedLastSeen = database.vehicleLastSeenDao().pruneOlderThan(now - ONE_DAY_MS)
        val deletedSpeed = database.corridorSpeedStatDao().pruneOlderThan(now - THIRTY_DAYS_MS)
        val deletedHeadway = database.stopHeadwayStatDao().pruneOlderThan(now - THIRTY_DAYS_MS)
        val deletedAudit = database.backgroundSyncAuditDao().pruneOlderThan(now - SEVEN_DAYS_MS)

        try {
            database.openHelper.writableDatabase.execSQL("PRAGMA optimize")
        } catch (_: Exception) {
            // Optional maintenance hint
        }

        database.backgroundSyncAuditDao().insert(
            BackgroundSyncAuditEntity(
                workerName = WORK_NAME,
                requestCount = 0,
                bytesTransferred = 0L,
                succeeded = true,
                note = "Đã dọn $deletedLastSeen last-seen, $deletedSpeed speed, $deletedHeadway headway, $deletedAudit audit",
                recordedAtMillis = now
            )
        )
        return Result.success()
    }

    companion object {
        const val WORK_NAME = "hcmc_local_analytics_prune"
        private const val ONE_DAY_MS = 24L * 60 * 60 * 1000L
        private const val SEVEN_DAYS_MS = 7L * 24 * 60 * 60 * 1000L
        private const val THIRTY_DAYS_MS = 30L * 24 * 60 * 60 * 1000L
    }
}

object BackgroundWorkScheduler {
    fun scheduleAll(context: Context, wifiOnlyStaticSync: Boolean = true) {
        val wm = WorkManager.getInstance(context)

        val staticConstraints = Constraints.Builder()
            .setRequiredNetworkType(if (wifiOnlyStaticSync) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .setRequiresBatteryNotLow(true)
            .build()
        wm.enqueueUniquePeriodicWork(
            StaticDatasetCheckWorker.WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<StaticDatasetCheckWorker>(7, TimeUnit.DAYS)
                .setConstraints(staticConstraints)
                .build()
        )

        val prewarmConstraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.UNMETERED)
            .setRequiresBatteryNotLow(true)
            .build()
        wm.enqueueUniquePeriodicWork(
            FavoriteTimetablePrewarmWorker.WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<FavoriteTimetablePrewarmWorker>(24, TimeUnit.HOURS)
                .setConstraints(prewarmConstraints)
                .build()
        )

        val pruneConstraints = Constraints.Builder()
            .setRequiresBatteryNotLow(true)
            .build()
        wm.enqueueUniquePeriodicWork(
            LocalAnalyticsPruneWorker.WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<LocalAnalyticsPruneWorker>(7, TimeUnit.DAYS)
                .setConstraints(pruneConstraints)
                .build()
        )
    }

    fun cancelAllNetworkWorkers(context: Context) {
        val wm = WorkManager.getInstance(context)
        wm.cancelUniqueWork(StaticDatasetCheckWorker.WORK_NAME)
        wm.cancelUniqueWork(FavoriteTimetablePrewarmWorker.WORK_NAME)
    }
}
