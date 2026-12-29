package com.hcmcbustracker.core.model

import kotlinx.serialization.Serializable

/**
 * Visual theme mode selection for the application.
 */
enum class AppThemeMode(val displayName: String) {
    SYSTEM("Theo hệ thống"),
    LIGHT("Giao diện sáng"),
    DARK("Giao diện tối"),
    AMOLED("Đen tuyệt đối (AMOLED)")
}

/**
 * Saved pair of routes for quick Dual-Route Live tracking and comparison.
 */
@Serializable
data class FavoriteRoutePair(
    val routeAId: Int,
    val routeANo: String,
    val routeBId: Int,
    val routeBNo: String,
    val varAId: Int = -1,
    val varBId: Int = -1,
    val label: String = "",
    val addedAtMillis: Long = System.currentTimeMillis()
) {
    val pairKey: String
        get() = if (routeAId <= routeBId) "${routeAId}_${routeBId}" else "${routeBId}_${routeAId}"
}

/**
 * User personalization and runtime configuration preferences.
 * All v1.2.1 properties have backwards-compatible defaults so existing call sites keep working.
 */
data class UserPreferences(
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val pollingIntervalSeconds: Int = 15,
    val notificationsEnabled: Boolean = true,
    val alertTimeMinutes: Int = 5,
    val alertDistanceMeters: Double = 1000.0,
    val disabledStopNotificationIds: Set<Int> = emptySet(),
    // v1.2.1 alert & watch preferences
    val alertSoundEnabled: Boolean = true,
    val alertVibrationEnabled: Boolean = true,
    val quietHoursEnabled: Boolean = false,
    val quietHoursStartHour: Int = 22,
    val quietHoursEndHour: Int = 6,
    val watchMaxDurationMinutes: Int = 45,
    // v1.2.1 background optimization preferences
    val backgroundOptimizationEnabled: Boolean = true,
    val wifiOnlyStaticSync: Boolean = true,
    // v1.2.1 in-app updater preferences
    val autoCheckUpdates: Boolean = true,
    val skippedUpdateVersionCode: Int = -1,
    // v1.2.1 quick dual-route pairs
    val favoriteRoutePairs: List<FavoriteRoutePair> = emptyList()
)
