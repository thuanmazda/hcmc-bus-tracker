package com.hcmcbustracker.feature.journey

import com.hcmcbustracker.core.designsystem.component.ConfidenceBadgeLevel
import com.hcmcbustracker.core.routing.model.EtaConfidence
import com.hcmcbustracker.core.routing.model.GeoPoint
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val clockFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
private val hcmcZoneId: ZoneId = ZoneId.of("Asia/Ho_Chi_Minh")

fun formatDurationVi(seconds: Int): String {
    val safeSec = seconds.coerceAtLeast(0)
    if (safeSec < 60) return "< 1 phút"
    val totalMinutes = (safeSec + 30) / 60
    if (totalMinutes < 60) return "$totalMinutes phút"
    val hours = totalMinutes / 60
    val remMinutes = totalMinutes % 60
    return if (remMinutes == 0) "$hours giờ" else "$hours giờ $remMinutes phút"
}

fun formatDurationShortVi(seconds: Int): String {
    val safeSec = seconds.coerceAtLeast(0)
    if (safeSec < 60) return "<1p"
    val totalMinutes = (safeSec + 30) / 60
    if (totalMinutes < 60) return "${totalMinutes}p"
    val hours = totalMinutes / 60
    val remMinutes = totalMinutes % 60
    return if (remMinutes == 0) "${hours}g" else "${hours}g${remMinutes}p"
}

fun formatDistanceVi(meters: Double): String {
    val safeMeters = meters.coerceAtLeast(0.0)
    return if (safeMeters < 1000.0) {
        "${safeMeters.roundToInt()} m"
    } else {
        String.format(Locale.US, "%.1f km", safeMeters / 1000.0)
    }
}

fun formatClockTime(epochMillis: Long, zoneId: ZoneId = hcmcZoneId): String {
    return Instant.ofEpochMilli(epochMillis)
        .atZone(zoneId)
        .format(clockFormatter)
}

fun formatGpsFreshnessVi(ageSeconds: Long?): String? {
    val age = ageSeconds?.coerceAtLeast(0L) ?: return null
    return when {
        age < 60L -> "GPS $age giây trước"
        else -> "GPS ${age / 60L} phút trước"
    }
}

fun EtaConfidence.toBadgeLevel(): ConfidenceBadgeLevel = when (this) {
    EtaConfidence.LIVE_VEHICLE -> ConfidenceBadgeLevel.LIVE
    EtaConfidence.SCHEDULE_BASED -> ConfidenceBadgeLevel.SCHEDULE
    EtaConfidence.APPROXIMATE -> ConfidenceBadgeLevel.APPROXIMATE
    EtaConfidence.INSUFFICIENT_DATA -> ConfidenceBadgeLevel.INSUFFICIENT
}

/**
 * Computes honest 8-point Vietnamese compass direction from [from] to [to] using spherical bearing.
 */
fun formatWalkingDirectionVi(from: GeoPoint, to: GeoPoint): String {
    if (!from.isValidInRegion() || !to.isValidInRegion()) return ""
    val lat1 = Math.toRadians(from.lat)
    val lat2 = Math.toRadians(to.lat)
    val dLon = Math.toRadians(to.lng - from.lng)
    val y = sin(dLon) * cos(lat2)
    val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
    if (x == 0.0 && y == 0.0) return ""
    val deg = (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
    val sector = ((deg + 22.5) / 45.0).toInt() % 8
    return when (sector) {
        0 -> "hướng Bắc"
        1 -> "hướng Đông Bắc"
        2 -> "hướng Đông"
        3 -> "hướng Đông Nam"
        4 -> "hướng Nam"
        5 -> "hướng Tây Nam"
        6 -> "hướng Tây"
        else -> "hướng Tây Bắc"
    }
}

/**
 * Renders concise Google Maps-style arrival countdown for bus boarding.
 */
fun formatMinutesCountdownVi(waitSeconds: Int): String {
    val safe = waitSeconds.coerceAtLeast(0)
    return if (safe < 60) "sắp đến (< 1 phút)" else "trong ${(safe + 30) / 60} phút"
}
