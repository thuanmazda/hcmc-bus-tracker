package com.hcmcbustracker.core.location

enum class LocationProfile {
    /** Map & point picker: ~2s intervals, fine accuracy. */
    HIGH_PRECISION,

    /** Nearby discovery & quick hub: ~5s balanced power accuracy. */
    BALANCED_DISCOVERY
}

enum class LocationPermissionStatus {
    GRANTED_FINE,
    GRANTED_COARSE,
    DENIED
}

enum class BearingSource {
    GPS_COURSE,
    COMPASS_FUSION,
    NONE
}

data class RawLocationSample(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val speedMps: Float = 0f,
    val bearingDegrees: Float? = null,
    val elapsedRealtimeNanos: Long,
    val timestampMillis: Long
)

data class FilteredUserLocation(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val speedMps: Float,
    val bearingDegrees: Float?,
    val bearingSource: BearingSource,
    val timestampMillis: Long,
    val isStationary: Boolean,
    val isFiltered: Boolean
)
