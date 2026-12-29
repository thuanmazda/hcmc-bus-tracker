package com.hcmcbustracker.core.model

import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId

/**
 * Local transit time-of-day buckets (Asia/Ho_Chi_Minh) used for empirical corridor speed
 * and headway statistics collected passively from public EBMS responses.
 */
enum class TimeBucket(val labelVi: String) {
    MORNING_PEAK("Cao điểm sáng (6:30–9:00)"),
    DAYTIME("Ban ngày (9:00–16:30)"),
    EVENING_PEAK("Cao điểm chiều (16:30–19:30)"),
    OFF_PEAK_NIGHT("Tối/Đêm (19:30–6:30)");

    companion object {
        private val VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh")

        fun fromEpochMillis(epochMillis: Long): Pair<TimeBucket, Boolean> {
            val zdt = Instant.ofEpochMilli(epochMillis).atZone(VN_ZONE)
            val isWeekend = zdt.dayOfWeek == DayOfWeek.SATURDAY || zdt.dayOfWeek == DayOfWeek.SUNDAY
            val minuteOfDay = zdt.hour * 60 + zdt.minute
            val bucket = when {
                minuteOfDay in (6 * 60 + 30) until (9 * 60) -> MORNING_PEAK
                minuteOfDay in (9 * 60) until (16 * 60 + 30) -> DAYTIME
                minuteOfDay in (16 * 60 + 30) until (19 * 60 + 30) -> EVENING_PEAK
                else -> OFF_PEAK_NIGHT
            }
            return bucket to isWeekend
        }
    }
}

/**
 * Empirical corridor average speed maintained locally using EMA (alpha = 0.25).
 * Strictly derived from public EBMS vehicle telemetry — zero personal data.
 */
data class CorridorSpeedStat(
    val routeId: Int,
    val varId: Int,
    val segmentIndex: Int,
    val timeBucket: TimeBucket,
    val isWeekend: Boolean,
    val avgSpeedMps: Double,
    val sampleCount: Int,
    val updatedAtMillis: Long
)

/**
 * Empirical stop-level headway interval between consecutive distinct vehicles on a variant.
 */
data class StopHeadwayStat(
    val routeId: Int,
    val varId: Int,
    val stopId: Int,
    val timeBucket: TimeBucket,
    val avgHeadwaySeconds: Double,
    val sampleCount: Int,
    val lastPlateNumber: String,
    val lastPassedAtMillis: Long,
    val updatedAtMillis: Long
)

/**
 * Last observed public vehicle snapshot persisted in Room with a 24h TTL so
 * VehicleTrackingScreen can honestly display LAST KNOWN data with timestamp.
 */
data class VehicleLastSeen(
    val normalizedPlate: String,
    val displayPlate: String,
    val routeId: Int,
    val routeNo: String,
    val varId: Int,
    val lastStopId: Int,
    val lastStopName: String,
    val lastSeenAtMillis: Long,
    val gpsTimestampMillis: Long?
)

/**
 * User-configured watch rule persisted in Room v5.
 */
data class ArrivalWatchConfig(
    val watchId: String,
    val stopId: Int,
    val stopName: String,
    val routeId: Int,
    val routeNo: String,
    val varId: Int = -1,
    val plateNumber: String = "",
    val secondaryRouteId: Int? = null,
    val secondaryRouteNo: String? = null,
    val timeThresholdMinutes: Int = 5,
    val distanceThresholdMeters: Double = 1000.0,
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val isEnabled: Boolean = true,
    val createdAtMillis: Long = System.currentTimeMillis()
)

enum class RecentPlaceType {
    BUS_STOP,
    GOOGLE_PLACE,
    HOME_PIN,
    WORK_PIN
}

/**
 * Recent or pinned place for Journey Planner.
 * Per Google Maps Platform Terms §3.2.3, Google place entries store `placeId` and user-visible
 * display labels only — never permanently cached Google latitude/longitude coordinates.
 * Bus stop coordinates come from the public EBMS dataset.
 */
data class RecentPlace(
    val placeKey: String,
    val placeId: String? = null,
    val stopId: Int? = null,
    val primaryLabel: String,
    val secondaryLabel: String = "",
    val placeType: RecentPlaceType,
    val stopLat: Double? = null,
    val stopLng: Double? = null,
    val lastUsedAtMillis: Long = System.currentTimeMillis()
)

/**
 * Summary of local background optimization usage displayed transparently in Settings.
 */
data class BackgroundSyncSummary(
    val requestsLast24h: Int = 0,
    val bytesLast24h: Long = 0L,
    val hourlyBudgetLimit: Int = 60,
    val corridorSampleRows: Int = 0,
    val headwaySampleRows: Int = 0,
    val lastSeenVehicleRows: Int = 0,
    val lastWorkerRunAtMillis: Long? = null,
    val lastWorkerName: String? = null
)
