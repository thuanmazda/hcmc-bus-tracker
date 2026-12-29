package com.hcmcbustracker.core.model

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.ConcurrentHashMap

enum class WatchTargetMode {
    SINGLE_STOP_ROUTE,
    SINGLE_VEHICLE,
    DUAL_ROUTE_STOP
}

enum class WatchAlertSeverity {
    APPROACHING,
    ARRIVING,
    AT_STOP
}

data class ArrivalWatchState(
    val watchId: String,
    val mode: WatchTargetMode,
    val stopId: Int,
    val stopName: String,
    val routeId: Int,
    val routeNo: String,
    val varId: Int = -1,
    val targetPlate: String = "",
    val secondaryRouteId: Int? = null,
    val secondaryRouteNo: String? = null,
    val timeThresholdMinutes: Int = 5,
    val distanceThresholdMeters: Double = 1000.0,
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val currentPlate: String? = null,
    val currentRouteNo: String? = null,
    val currentEtaSeconds: Int? = null,
    val currentDistanceMeters: Double? = null,
    val gpsAgeSeconds: Long? = null,
    val statusText: String = "Đang chờ dữ liệu trực tiếp...",
    val isLiveFresh: Boolean = false,
    val snoozedUntilMillis: Long = 0L,
    val startedAtMillis: Long = System.currentTimeMillis(),
    val maxDurationMinutes: Int = 45,
    val progressFraction: Float = 0f
) {
    val isSnoozed: Boolean
        get() = snoozedUntilMillis > System.currentTimeMillis()
}

data class InAppArrivalAlert(
    val alertId: String,
    val watchId: String,
    val stopId: Int,
    val stopName: String,
    val routeId: Int,
    val routeNo: String,
    val varId: Int,
    val plateNumber: String,
    val distanceMeters: Double,
    val etaSeconds: Int,
    val severity: WatchAlertSeverity,
    val gpsAgeSeconds: Long,
    val playSound: Boolean,
    val vibrate: Boolean,
    val createdAtMillis: Long = System.currentTimeMillis()
)

data class ArrivalWatchAlertRecord(
    val alertId: String,
    val watchId: String,
    val routeNo: String,
    val plateNumber: String,
    val stopName: String,
    val distanceMeters: Double,
    val etaSeconds: Int,
    val severity: WatchAlertSeverity,
    val timestampMillis: Long
)

/**
 * Pure-Kotlin process-wide coordinator for in-app arrival watches (up to 3 concurrent sessions).
 * Synchronizes UI (GlobalLiveWatchPill, InAppArrivalAlertBanner, ArrivalWatchCenterSheet)
 * with background tracking services without introducing module cycles.
 *
 * Enforces strict honesty rules:
 * - Maximum 3 concurrent watches to respect battery and EBMS API limits.
 * - Rejects stale GPS (> 180s) and never emits alerts from stale data.
 * - 5-minute anti-spam cooldown per (stopId, normalizedPlate, routeNo).
 * - Respects snooze windows and quiet hours.
 */
object ActiveArrivalWatchCoordinator {
    const val MAX_CONCURRENT_WATCHES = 3
    const val COOLDOWN_DURATION_MS = 5 * 60 * 1000L
    const val STALE_GPS_LIMIT_SECONDS = 180L
    private const val MAX_HISTORY_RECORDS = 30

    private val _activeWatches = MutableStateFlow<List<ArrivalWatchState>>(emptyList())
    val activeWatches: StateFlow<List<ArrivalWatchState>> = _activeWatches.asStateFlow()

    private val _inAppAlertEvents = MutableSharedFlow<InAppArrivalAlert>(
        replay = 0,
        extraBufferCapacity = 8,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val inAppAlertEvents: SharedFlow<InAppArrivalAlert> = _inAppAlertEvents.asSharedFlow()

    private val _currentBannerAlert = MutableStateFlow<InAppArrivalAlert?>(null)
    val currentBannerAlert: StateFlow<InAppArrivalAlert?> = _currentBannerAlert.asStateFlow()

    private val _alertHistory = MutableStateFlow<List<ArrivalWatchAlertRecord>>(emptyList())
    val alertHistory: StateFlow<List<ArrivalWatchAlertRecord>> = _alertHistory.asStateFlow()

    private val lastAlertTimestampByKey = ConcurrentHashMap<String, Long>()

    fun startOrUpdateWatch(watch: ArrivalWatchState): Boolean {
        var added = false
        _activeWatches.update { current ->
            val existingIndex = current.indexOfFirst { it.watchId == watch.watchId }
            if (existingIndex >= 0) {
                added = true
                current.toMutableList().apply { set(existingIndex, watch) }
            } else if (current.size < MAX_CONCURRENT_WATCHES) {
                added = true
                current + watch
            } else {
                // Replace oldest watch only if explicitly requested via replaceOldestWatch
                current
            }
        }
        return added
    }

    fun replaceOldestOrAddWatch(watch: ArrivalWatchState) {
        _activeWatches.update { current ->
            val existingIndex = current.indexOfFirst { it.watchId == watch.watchId }
            if (existingIndex >= 0) {
                current.toMutableList().apply { set(existingIndex, watch) }
            } else if (current.size < MAX_CONCURRENT_WATCHES) {
                current + watch
            } else {
                current.drop(1) + watch
            }
        }
    }

    fun stopWatch(watchId: String) {
        _activeWatches.update { list -> list.filterNot { it.watchId == watchId } }
        if (_currentBannerAlert.value?.watchId == watchId) {
            _currentBannerAlert.value = null
        }
    }

    fun stopAllWatches() {
        _activeWatches.value = emptyList()
        _currentBannerAlert.value = null
    }

    fun snoozeWatch(watchId: String, minutes: Int = 2, nowMillis: Long = System.currentTimeMillis()) {
        val until = nowMillis + (minutes.coerceIn(1, 15) * 60_000L)
        _activeWatches.update { list ->
            list.map { if (it.watchId == watchId) it.copy(snoozedUntilMillis = until) else it }
        }
        if (_currentBannerAlert.value?.watchId == watchId) {
            _currentBannerAlert.value = null
        }
    }

    fun dismissBanner() {
        _currentBannerAlert.value = null
    }

    fun updateWatchThresholds(watchId: String, timeMinutes: Int, distanceMeters: Double) {
        _activeWatches.update { list ->
            list.map {
                if (it.watchId == watchId) {
                    it.copy(
                        timeThresholdMinutes = timeMinutes.coerceIn(1, 30),
                        distanceThresholdMeters = distanceMeters.coerceIn(200.0, 5000.0)
                    )
                } else it
            }
        }
    }

    /**
     * Evaluates a live observation against a registered watch, updating the pill state and
     * emitting an [InAppArrivalAlert] if fresh, within thresholds, not snoozed, and off cooldown.
     *
     * Returns the emitted alert or null if suppressed.
     */
    fun reportObservation(
        watchId: String,
        routeId: Int,
        routeNo: String,
        varId: Int,
        plateNumber: String,
        distanceMeters: Double,
        etaSeconds: Int,
        gpsAgeSeconds: Long,
        nowMillis: Long = System.currentTimeMillis(),
        quietHoursActive: Boolean = false
    ): InAppArrivalAlert? {
        val watch = _activeWatches.value.firstOrNull { it.watchId == watchId } ?: return null
        val isFresh = gpsAgeSeconds in 0L..STALE_GPS_LIMIT_SECONDS &&
            distanceMeters.isFinite() && distanceMeters >= 0.0 && etaSeconds >= 0

        val progress = if (isFresh && watch.distanceThresholdMeters > 0.0) {
            val referenceDist = maxOf(watch.distanceThresholdMeters * 2.5, 2500.0)
            (1.0 - (distanceMeters / referenceDist)).toFloat().coerceIn(0f, 1f)
        } else {
            watch.progressFraction
        }

        val statusLabel = when {
            !isFresh -> "GPS cũ (${gpsAgeSeconds}s) • Tạm ngưng cảnh báo"
            etaSeconds <= 20 || distanceMeters <= 85.0 -> "Đang vào trạm • ${distanceMeters.toInt()}m"
            else -> "Còn ${formatEtaShort(etaSeconds)} • ${formatDistanceShort(distanceMeters)}"
        }

        _activeWatches.update { list ->
            list.map {
                if (it.watchId == watchId) {
                    it.copy(
                        currentPlate = plateNumber.ifBlank { it.currentPlate },
                        currentRouteNo = routeNo.ifBlank { it.routeNo },
                        currentEtaSeconds = if (isFresh) etaSeconds else null,
                        currentDistanceMeters = if (isFresh) distanceMeters else null,
                        gpsAgeSeconds = gpsAgeSeconds,
                        isLiveFresh = isFresh,
                        statusText = statusLabel,
                        progressFraction = progress
                    )
                } else it
            }
        }

        // Strict suppression checks
        if (!isFresh) return null
        if (watch.snoozedUntilMillis > nowMillis) return null

        val satisfiesTime = etaSeconds in 0..(watch.timeThresholdMinutes * 60)
        val satisfiesDistance = distanceMeters in 0.0..watch.distanceThresholdMeters
        if (!satisfiesTime && !satisfiesDistance) return null

        val severity = when {
            distanceMeters <= 40.0 || etaSeconds == 0 -> WatchAlertSeverity.AT_STOP
            distanceMeters <= 120.0 || etaSeconds <= 45 -> WatchAlertSeverity.ARRIVING
            else -> WatchAlertSeverity.APPROACHING
        }

        val normPlate = LicensePlateNormalizer.normalize(plateNumber).ifBlank { plateNumber }
        val cooldownKey = "${watch.stopId}_${normPlate}_${routeNo}_${severity.name}"
        val lastFired = lastAlertTimestampByKey[cooldownKey]
        if (lastFired != null && (nowMillis - lastFired) < COOLDOWN_DURATION_MS) {
            return null
        }

        // If approaching already fired recently and now AT_STOP / ARRIVING, allow escalation immediately.
        val alert = InAppArrivalAlert(
            alertId = "${watchId}_${nowMillis}",
            watchId = watchId,
            stopId = watch.stopId,
            stopName = watch.stopName,
            routeId = routeId,
            routeNo = routeNo,
            varId = varId,
            plateNumber = plateNumber,
            distanceMeters = distanceMeters,
            etaSeconds = etaSeconds,
            severity = severity,
            gpsAgeSeconds = gpsAgeSeconds,
            playSound = watch.soundEnabled && !quietHoursActive,
            vibrate = watch.vibrationEnabled && !quietHoursActive,
            createdAtMillis = nowMillis
        )

        lastAlertTimestampByKey[cooldownKey] = nowMillis
        _currentBannerAlert.value = alert
        _inAppAlertEvents.tryEmit(alert)
        _alertHistory.update { existing ->
            (listOf(
                ArrivalWatchAlertRecord(
                    alertId = alert.alertId,
                    watchId = watchId,
                    routeNo = routeNo,
                    plateNumber = plateNumber,
                    stopName = watch.stopName,
                    distanceMeters = distanceMeters,
                    etaSeconds = etaSeconds,
                    severity = severity,
                    timestampMillis = nowMillis
                )
            ) + existing).take(MAX_HISTORY_RECORDS)
        }
        return alert
    }

    fun isQuietHour(
        hourOfDay: Int,
        enabled: Boolean,
        startHour: Int,
        endHour: Int
    ): Boolean {
        if (!enabled) return false
        return if (startHour <= endHour) {
            hourOfDay in startHour until endHour
        } else {
            // Wraps midnight, e.g. 22 -> 6
            hourOfDay >= startHour || hourOfDay < endHour
        }
    }

    fun clearForTest() {
        _activeWatches.value = emptyList()
        _currentBannerAlert.value = null
        _alertHistory.value = emptyList()
        lastAlertTimestampByKey.clear()
    }

    private fun formatEtaShort(seconds: Int): String {
        val mins = (seconds + 30) / 60
        return if (mins <= 0) "dưới 1 phút" else "$mins phút"
    }

    private fun formatDistanceShort(meters: Double): String =
        if (meters >= 1000.0) String.format("%.1f km", meters / 1000.0) else "${meters.toInt()}m"
}
