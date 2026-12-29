package com.hcmcbustracker.core.location

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure-Kotlin 3-layer device location filter designed for HCMC urban environments:
 *
 * 1. Validity & Outlier Gate:
 *    - Rejects `(0, 0)`, NaN/Inf, out-of-region coordinates (HCMC buffer).
 *    - Rejects stale fixes (`elapsedRealtimeNanos` older than [MAX_SAMPLE_AGE_NANOS]).
 *    - Rejects indoor multipath jumps (`accuracy > 80m` when a better recent fix exists,
 *      or implied velocity `> 45 m/s` / ~162 km/h).
 * 2. 2D Adaptive Kalman Filter:
 *    - Smooths lat/lng with measurement variance `R = accuracy^2` and dynamic process noise `Q`.
 *    - Stationary deadband suppresses dot jitter when standing still at a bus stop.
 * 3. Circular Heading Smoothing / Sensor Fusion:
 *    - Uses GPS course when moving (`>= 1.2 m/s`), compass vector when stationary.
 *    - Interpolates angles via `sin`/`cos` so 359° <-> 1° never flips across north.
 */
class UserLocationFilterEngine(
    private val maxAccuracyMeters: Float = 80f,
    private val maxSampleAgeNanos: Long = 30_000_000_000L, // 30s
    private val maxPlausibleSpeedMps: Double = 45.0, // ~162 km/h
    private val stationarySpeedThresholdMps: Float = 0.8f,
    private val gpsBearingMinSpeedMps: Float = 1.2f
) {
    private var stateLat: Double = 0.0
    private var stateLng: Double = 0.0
    private var varianceSqMeters: Double = 0.0
    private var lastElapsedNanos: Long = 0L
    private var lastTimestampMillis: Long = 0L
    private var lastGoodAccuracyMeters: Float = Float.MAX_VALUE
    private var lastFiltered: FilteredUserLocation? = null
    private var smoothedBearingDeg: Float? = null

    fun process(
        sample: RawLocationSample,
        nowElapsedNanos: Long,
        compassHeadingDeg: Float? = null
    ): FilteredUserLocation? {
        // Layer 1: Validity & Region Gate
        if (!sample.latitude.isFinite() || !sample.longitude.isFinite()) return lastFiltered
        if (abs(sample.latitude) < 1e-5 && abs(sample.longitude) < 1e-5) return lastFiltered
        if (sample.latitude !in HCMC_MIN_LAT..HCMC_MAX_LAT ||
            sample.longitude !in HCMC_MIN_LNG..HCMC_MAX_LNG
        ) {
            return lastFiltered
        }
        if (sample.accuracyMeters <= 0f || !sample.accuracyMeters.isFinite()) return lastFiltered

        val sampleAgeNanos = nowElapsedNanos - sample.elapsedRealtimeNanos
        if (sampleAgeNanos > maxSampleAgeNanos) {
            return lastFiltered
        }

        val current = lastFiltered
        if (current != null) {
            val dtSec = max(0.05, (sample.elapsedRealtimeNanos - lastElapsedNanos) / 1_000_000_000.0)
            // Ignore out-of-order samples
            if (sample.elapsedRealtimeNanos <= lastElapsedNanos) {
                return current
            }

            // Reject severe indoor accuracy degradation when we recently had a good fix
            val recentGoodFix = dtSec <= 20.0 && lastGoodAccuracyMeters <= 35f
            if (recentGoodFix && sample.accuracyMeters > maxAccuracyMeters) {
                return current
            }

            // Reject unphysical teleportation spikes
            val jumpMeters = haversineMeters(
                current.latitude,
                current.longitude,
                sample.latitude,
                sample.longitude
            )
            val impliedSpeed = jumpMeters / dtSec
            if (impliedSpeed > maxPlausibleSpeedMps && sample.accuracyMeters > 12f) {
                return current
            }

            // Layer 2: Stationary Deadband (standing at a bus stop)
            val deadbandMeters = max(6.0, 0.5 * sample.accuracyMeters.toDouble())
            val isStationary = sample.speedMps < stationarySpeedThresholdMps && jumpMeters < deadbandMeters

            val r = (sample.accuracyMeters.toDouble() * sample.accuracyMeters.toDouble()).coerceAtLeast(9.0)
            val qPerSec = when {
                isStationary -> 0.5
                sample.accuracyMeters <= 10f && sample.speedMps >= 1.5f -> 18.0
                else -> 6.0
            }
            val predVar = varianceSqMeters + qPerSec * dtSec
            val k = (predVar / (predVar + r)).coerceIn(0.05, 0.95)

            if (!isStationary) {
                stateLat += k * (sample.latitude - stateLat)
                stateLng += k * (sample.longitude - stateLng)
            }
            varianceSqMeters = max(4.0, (1.0 - k) * predVar)
            lastElapsedNanos = sample.elapsedRealtimeNanos
            lastTimestampMillis = sample.timestampMillis
            if (sample.accuracyMeters < lastGoodAccuracyMeters || dtSec > 20.0) {
                lastGoodAccuracyMeters = sample.accuracyMeters
            }

            val (bearing, source) = resolveBearing(sample, compassHeadingDeg)
            val filtered = FilteredUserLocation(
                latitude = stateLat,
                longitude = stateLng,
                accuracyMeters = sqrt(varianceSqMeters).toFloat().coerceAtLeast(sample.accuracyMeters * 0.5f),
                speedMps = max(0f, sample.speedMps),
                bearingDegrees = bearing,
                bearingSource = source,
                timestampMillis = sample.timestampMillis,
                isStationary = isStationary,
                isFiltered = true
            )
            lastFiltered = filtered
            return filtered
        }

        // First valid fix initializes filter state
        if (sample.accuracyMeters > maxAccuracyMeters * 2f) {
            return null
        }
        stateLat = sample.latitude
        stateLng = sample.longitude
        varianceSqMeters = (sample.accuracyMeters.toDouble() * sample.accuracyMeters.toDouble()).coerceAtLeast(9.0)
        lastElapsedNanos = sample.elapsedRealtimeNanos
        lastTimestampMillis = sample.timestampMillis
        lastGoodAccuracyMeters = sample.accuracyMeters

        val (bearing, source) = resolveBearing(sample, compassHeadingDeg)
        val initial = FilteredUserLocation(
            latitude = stateLat,
            longitude = stateLng,
            accuracyMeters = sample.accuracyMeters,
            speedMps = max(0f, sample.speedMps),
            bearingDegrees = bearing,
            bearingSource = source,
            timestampMillis = sample.timestampMillis,
            isStationary = sample.speedMps < stationarySpeedThresholdMps,
            isFiltered = false
        )
        lastFiltered = initial
        return initial
    }

    fun updateCompassHeadingOnly(compassHeadingDeg: Float): FilteredUserLocation? {
        val current = lastFiltered ?: return null
        if (current.speedMps >= gpsBearingMinSpeedMps) return current
        val smooth = smoothAngleCircular(smoothedBearingDeg, compassHeadingDeg, alpha = 0.15)
        smoothedBearingDeg = smooth
        val updated = current.copy(bearingDegrees = smooth, bearingSource = BearingSource.COMPASS_FUSION)
        lastFiltered = updated
        return updated
    }

    fun reset() {
        stateLat = 0.0
        stateLng = 0.0
        varianceSqMeters = 0.0
        lastElapsedNanos = 0L
        lastTimestampMillis = 0L
        lastGoodAccuracyMeters = Float.MAX_VALUE
        lastFiltered = null
        smoothedBearingDeg = null
    }

    private fun resolveBearing(
        sample: RawLocationSample,
        compassHeadingDeg: Float?
    ): Pair<Float?, BearingSource> {
        val useGps = sample.speedMps >= gpsBearingMinSpeedMps &&
            sample.bearingDegrees != null && sample.bearingDegrees.isFinite()
        return if (useGps) {
            val smooth = smoothAngleCircular(smoothedBearingDeg, sample.bearingDegrees!!, alpha = 0.35)
            smoothedBearingDeg = smooth
            smooth to BearingSource.GPS_COURSE
        } else if (compassHeadingDeg != null && compassHeadingDeg.isFinite()) {
            val smooth = smoothAngleCircular(smoothedBearingDeg, compassHeadingDeg, alpha = 0.15)
            smoothedBearingDeg = smooth
            smooth to BearingSource.COMPASS_FUSION
        } else {
            smoothedBearingDeg to (if (smoothedBearingDeg != null) BearingSource.COMPASS_FUSION else BearingSource.NONE)
        }
    }

    companion object {
        const val HCMC_MIN_LAT = 10.20
        const val HCMC_MAX_LAT = 11.35
        const val HCMC_MIN_LNG = 106.15
        const val HCMC_MAX_LNG = 107.20
        private const val EARTH_RADIUS_METERS = 6_371_000.0

        fun smoothAngleCircular(previousDeg: Float?, targetDeg: Float, alpha: Double): Float {
            val normalizedTarget = ((targetDeg % 360f) + 360f) % 360f
            if (previousDeg == null) return normalizedTarget
            val prevRad = previousDeg * PI / 180.0
            val targRad = normalizedTarget * PI / 180.0
            val sinBlend = (1.0 - alpha) * sin(prevRad) + alpha * sin(targRad)
            val cosBlend = (1.0 - alpha) * cos(prevRad) + alpha * cos(targRad)
            val deg = (atan2(sinBlend, cosBlend) * 180.0 / PI).toFloat()
            return ((deg % 360f) + 360f) % 360f
        }

        fun haversineMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
            val dLat = (lat2 - lat1) * PI / 180.0
            val dLng = (lng2 - lng1) * PI / 180.0
            val rLat1 = lat1 * PI / 180.0
            val rLat2 = lat2 * PI / 180.0
            val a = sin(dLat / 2) * sin(dLat / 2) +
                cos(rLat1) * cos(rLat2) * sin(dLng / 2) * sin(dLng / 2)
            val c = 2 * atan2(sqrt(a), sqrt(1.0 - a))
            return EARTH_RADIUS_METERS * c
        }
    }
}
