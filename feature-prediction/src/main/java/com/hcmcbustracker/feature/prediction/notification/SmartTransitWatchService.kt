package com.hcmcbustracker.feature.prediction.notification

import android.Manifest
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.hcmcbustracker.core.database.repository.BusRepository
import com.hcmcbustracker.core.model.ActiveArrivalWatchCoordinator
import com.hcmcbustracker.core.model.ArrivalWatchState
import com.hcmcbustracker.core.model.LicensePlateNormalizer
import com.hcmcbustracker.core.model.NetworkResult
import com.hcmcbustracker.core.model.PositionCompensationEngine
import com.hcmcbustracker.core.model.WatchTargetMode
import com.hcmcbustracker.feature.prediction.R
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Calendar
import javax.inject.Inject

/**
 * Upgraded v1.2.1 Foreground Service (`FOREGROUND_SERVICE_TYPE_DATA_SYNC`) synchronized two-way
 * with [ActiveArrivalWatchCoordinator].
 *
 * Capabilities:
 * - Supports up to 3 concurrent watches (single stop+route, specific plate, or dual-route stop race).
 * - Deduplicates stop polling across watches targeting the same stopId.
 * - Adaptive polling backoff (60s far / 25s mid / 15s near) protecting battery & EBMS API.
 * - Respects user timeout (30/45/60/90 min), quiet hours, and pauses automatically when battery < 15%.
 * - Emits system notification using custom transit vector icon + progress bar + Deep Link URI (`hcmcbus://stop/{stopId}`).
 */
@AndroidEntryPoint
class SmartTransitWatchService : Service() {

    @Inject
    lateinit var repository: BusRepository

    @Inject
    lateinit var notificationManager: BusArrivalNotificationManager

    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var loopJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_SYNC -> startWatchLoop()
            ACTION_SNOOZE_WATCH -> {
                val watchId = intent.getStringExtra(EXTRA_WATCH_ID)
                if (!watchId.isNullOrBlank()) {
                    ActiveArrivalWatchCoordinator.snoozeWatch(watchId, minutes = 2)
                }
            }
            ACTION_STOP_ALL -> {
                ActiveArrivalWatchCoordinator.stopAllWatches()
                stopSelf()
            }
            else -> {
                if (ActiveArrivalWatchCoordinator.activeWatches.value.isEmpty()) stopSelf()
                else startWatchLoop()
            }
        }
        return START_NOT_STICKY
    }

    private fun startWatchLoop() {
        val initialWatches = ActiveArrivalWatchCoordinator.activeWatches.value
        if (initialWatches.isEmpty()) {
            stopSelf()
            return
        }

        val ongoingNotif = buildSummaryNotification(initialWatches.first(), initialWatches.size, "Đang kết nối dữ liệu trực tiếp...")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, ongoingNotif.build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIFICATION_ID, ongoingNotif.build())
        }

        if (loopJob?.isActive == true) return
        loopJob = serviceScope.launch {
            val startedAt = System.currentTimeMillis()
            while (isActive) {
                val watches = ActiveArrivalWatchCoordinator.activeWatches.value
                if (watches.isEmpty()) break

                val prefs = repository.getUserPreferences().firstOrNull()
                val maxDurationMs = (prefs?.watchMaxDurationMinutes ?: 45).coerceIn(15, 90) * 60_000L
                if (System.currentTimeMillis() - startedAt >= maxDurationMs) {
                    ActiveArrivalWatchCoordinator.stopAllWatches()
                    break
                }

                // Battery safety guard: pause polling if battery < 15% and not charging
                if (isBatteryCriticallyLow(this@SmartTransitWatchService)) {
                    updateNotificationSafe(
                        buildSummaryNotification(watches.first(), watches.size, "Tạm ngưng do pin yếu (< 15%)")
                    )
                    delay(60_000L)
                    continue
                }

                val nowHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                val quietActive = prefs != null && ActiveArrivalWatchCoordinator.isQuietHour(
                    hourOfDay = nowHour,
                    enabled = prefs.quietHoursEnabled,
                    startHour = prefs.quietHoursStartHour,
                    endHour = prefs.quietHoursEndHour
                )

                // Deduplicate stop queries across concurrent watches
                val uniqueStopIds = watches.map { it.stopId }.distinct()
                val predictionsByStop = LinkedHashMap<Int, List<com.hcmcbustracker.core.model.Prediction>>(uniqueStopIds.size)
                for (stopId in uniqueStopIds) {
                    val res = repository.fetchRealtimePrediction(stopId)
                    if (res is NetworkResult.Success) {
                        predictionsByStop[stopId] = res.data
                    }
                }

                val nowMs = System.currentTimeMillis()
                var minEtaSeconds = Int.MAX_VALUE

                for (watch in watches) {
                    val preds = predictionsByStop[watch.stopId].orEmpty()
                    val candidateRouteNos = listOfNotNull(watch.routeNo, watch.secondaryRouteNo)
                    val matchingPreds = preds.filter { p ->
                        candidateRouteNos.any { r -> p.routeNo.equals(r, ignoreCase = true) }
                    }
                    val bestMatch = matchingPreds
                        .flatMap { p -> p.vehicles.map { v -> p to v } }
                        .filter { (_, v) ->
                            if (watch.mode == WatchTargetMode.SINGLE_VEHICLE && watch.targetPlate.isNotBlank()) {
                                LicensePlateNormalizer.normalize(v.plateNumber) ==
                                    LicensePlateNormalizer.normalize(watch.targetPlate)
                            } else true
                        }
                        .filter { (_, v) -> v.etaSeconds >= 0 && !v.isGpsStale(nowMs) }
                        .minByOrNull { (_, v) -> v.etaSeconds }

                    if (bestMatch != null) {
                        val (pred, veh) = bestMatch
                        val gpsMs = veh.gpsTimestampMillis ?: PositionCompensationEngine.parseGpsTimestampMillis(veh.timestampIso)
                        val ageSec = if (gpsMs != null) ((nowMs - gpsMs) / 1000L).coerceAtLeast(0L) else 999L
                        minEtaSeconds = minOf(minEtaSeconds, veh.etaSeconds)

                        val alert = ActiveArrivalWatchCoordinator.reportObservation(
                            watchId = watch.watchId,
                            routeId = pred.routeId,
                            routeNo = pred.routeNo,
                            varId = pred.varId,
                            plateNumber = veh.plateNumber,
                            distanceMeters = veh.distanceMeters,
                            etaSeconds = veh.etaSeconds,
                            gpsAgeSeconds = ageSec,
                            nowMillis = nowMs,
                            quietHoursActive = quietActive
                        )

                        if (alert != null && (prefs == null || prefs.notificationsEnabled)) {
                            notificationManager.sendArrivalAlert(
                                stopName = watch.stopName,
                                stopId = watch.stopId,
                                routeNo = pred.routeNo,
                                vehicle = veh,
                                currentTimeMillis = nowMs,
                                thresholds = ArrivalAlertThresholds(
                                    enableTimeThreshold = true,
                                    timeThresholdMinutes = watch.timeThresholdMinutes,
                                    enableDistanceThreshold = true,
                                    distanceThresholdMeters = watch.distanceThresholdMeters
                                ),
                                isStopMuted = prefs?.disabledStopNotificationIds?.contains(watch.stopId) == true
                            )
                        }
                    }
                }

                val latestWatches = ActiveArrivalWatchCoordinator.activeWatches.value
                if (latestWatches.isNotEmpty()) {
                    val primary = latestWatches.first()
                    updateNotificationSafe(
                        buildSummaryNotification(primary, latestWatches.size, primary.statusText)
                    )
                }

                delay(computeAdaptiveIntervalMs(minEtaSeconds.takeIf { it != Int.MAX_VALUE }))
            }
            stopSelf()
        }
    }

    private fun buildSummaryNotification(
        primary: ArrivalWatchState,
        totalCount: Int,
        statusText: String
    ): NotificationCompat.Builder {
        val stopUri = Uri.parse("hcmcbus://stop/${primary.stopId}")
        val contentIntent = PendingIntent.getActivity(
            this,
            primary.stopId,
            Intent(Intent.ACTION_VIEW, stopUri).setPackage(packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val snoozeIntent = PendingIntent.getService(
            this,
            10,
            Intent(this, SmartTransitWatchService::class.java).apply {
                action = ACTION_SNOOZE_WATCH
                putExtra(EXTRA_WATCH_ID, primary.watchId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            11,
            Intent(this, SmartTransitWatchService::class.java).apply {
                action = ACTION_STOP_ALL
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val routeLabel = if (!primary.secondaryRouteNo.isNullOrBlank()) {
            "Tuyến ${primary.routeNo} & ${primary.secondaryRouteNo}"
        } else {
            "Tuyến ${primary.routeNo}"
        }
        val suffix = if (totalCount > 1) " (+${totalCount - 1} phiên khác)" else ""

        return NotificationCompat.Builder(this, BusArrivalNotificationManager.TRACKING_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_bus_transit)
            .setContentTitle("$routeLabel → ${primary.stopName}$suffix")
            .setContentText(statusText)
            .setProgress(100, (primary.progressFraction * 100).toInt().coerceIn(0, 100), primary.progressFraction <= 0f)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(contentIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(0, "Hoãn 2p", snoozeIntent)
            .addAction(0, "Dừng canh", stopIntent)
    }

    private fun updateNotificationSafe(builder: NotificationCompat.Builder) {
        val canPost = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (canPost) {
            try {
                NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, builder.build())
            } catch (_: SecurityException) {
                // Permission revoked asynchronously
            }
        }
    }

    override fun onDestroy() {
        loopJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START_SYNC = "com.hcmcbustracker.action.SMART_WATCH_START"
        const val ACTION_SNOOZE_WATCH = "com.hcmcbustracker.action.SMART_WATCH_SNOOZE"
        const val ACTION_STOP_ALL = "com.hcmcbustracker.action.SMART_WATCH_STOP_ALL"
        const val EXTRA_WATCH_ID = "extra_watch_id"
        private const val NOTIFICATION_ID = 9902

        /**
         * Adaptive backoff interval respecting battery & EBMS load:
         * - Near (`<= 5 min`): 15s
         * - Mid (`5..15 min`): 25s
         * - Far (`> 15 min` or unknown): 60s
         */
        fun computeAdaptiveIntervalMs(minEtaSeconds: Int?): Long = when {
            minEtaSeconds == null -> 60_000L
            minEtaSeconds <= 300 -> 15_000L
            minEtaSeconds <= 900 -> 25_000L
            else -> 60_000L
        }

        private fun isBatteryCriticallyLow(context: Context): Boolean {
            return try {
                val batteryStatus = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                val level = batteryStatus?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
                val scale = batteryStatus?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
                val status = batteryStatus?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
                val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
                if (isCharging || level < 0 || scale <= 0) false
                else (level * 100f / scale.toFloat()) < 15f
            } catch (_: Exception) {
                false
            }
        }

        fun startOrSync(context: Context) {
            val intent = Intent(context, SmartTransitWatchService::class.java).apply {
                action = ACTION_START_SYNC
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopAll(context: Context) {
            val intent = Intent(context, SmartTransitWatchService::class.java).apply {
                action = ACTION_STOP_ALL
            }
            context.startService(intent)
        }
    }
}
