package com.hcmcbustracker.core.model

import kotlin.math.max
import kotlin.math.min

/**
 * 1D along-route Kalman / alpha-beta filter tracking vehicle state `[s, v]` along a route
 * polyline's cumulative distance coordinate `s` (metres) and velocity `v` (m/s).
 *
 * Benefits over raw linear snapping:
 * - Suppresses EBMS GPS jitter and momentary traffic-light speed spikes.
 * - Handles smooth cross-checkpoint handoffs because `s` lives on the route polyline axis,
 *   independent of which downstream stopId was queried.
 * - Scales measurement noise variance `R` upward when GPS age increases or packet is frozen.
 */
data class AlongRouteKalmanState(
    val positionMeters: Double,
    val velocityMps: Double,
    val positionVariance: Double,
    val lastTimestampMillis: Long
)

object KalmanAlongRouteFilter {
    private const val MIN_VELOCITY_MPS = 0.0
    private const val MAX_VELOCITY_MPS = 25.0 // 90 km/h city hard ceiling
    private const val BASE_MEASUREMENT_VARIANCE = 625.0 // ~25m std dev on fresh bus GPS
    private const val PROCESS_POSITION_NOISE_PER_SEC = 16.0 // ~4m/sqrt(s)
    private const val MAX_RESET_JUMP_METERS = 1200.0

    fun update(
        previous: AlongRouteKalmanState?,
        measuredPositionMeters: Double,
        measuredSpeedMps: Double,
        measurementTimeMillis: Long,
        gpsAgeSeconds: Long,
        isGpsFrozen: Boolean,
        corridorPriorSpeedMps: Double? = null,
        maxRouteLengthMeters: Double = Double.MAX_VALUE
    ): AlongRouteKalmanState {
        val clampedSpeed = measuredSpeedMps.coerceIn(MIN_VELOCITY_MPS, MAX_VELOCITY_MPS)
        val clampedPos = measuredPositionMeters.coerceIn(0.0, maxRouteLengthMeters)

        if (previous == null ||
            measurementTimeMillis <= previous.lastTimestampMillis ||
            kotlin.math.abs(clampedPos - previous.positionMeters) > MAX_RESET_JUMP_METERS
        ) {
            return AlongRouteKalmanState(
                positionMeters = clampedPos,
                velocityMps = blendWithPrior(clampedSpeed, corridorPriorSpeedMps, gpsAgeSeconds),
                positionVariance = measurementVariance(gpsAgeSeconds, isGpsFrozen),
                lastTimestampMillis = measurementTimeMillis
            )
        }

        val dtSeconds = ((measurementTimeMillis - previous.lastTimestampMillis) / 1000.0)
            .coerceIn(0.1, 300.0)

        // Predict step
        val predPos = (previous.positionMeters + previous.velocityMps * dtSeconds)
            .coerceIn(0.0, maxRouteLengthMeters)
        val predVar = previous.positionVariance + PROCESS_POSITION_NOISE_PER_SEC * dtSeconds

        // Measurement noise increases with age & frozen flag
        val r = measurementVariance(gpsAgeSeconds, isGpsFrozen)
        val kalmanGain = (predVar / (predVar + r)).coerceIn(0.05, 0.95)

        val innovation = clampedPos - predPos
        // Prevent small backward jitter when GPS is stale or frozen
        val correctedPos = if ((isGpsFrozen || gpsAgeSeconds > 90L) && innovation < 0.0) {
            previous.positionMeters
        } else {
            (predPos + kalmanGain * innovation).coerceIn(0.0, maxRouteLengthMeters)
        }

        val correctedVar = max(16.0, (1.0 - kalmanGain) * predVar)

        // Observed average segment velocity blended gently with reported speed & corridor prior
        val observedVel = ((correctedPos - previous.positionMeters) / dtSeconds)
            .coerceIn(MIN_VELOCITY_MPS, MAX_VELOCITY_MPS)
        val targetVel = blendWithPrior(clampedSpeed, corridorPriorSpeedMps, gpsAgeSeconds)
        val alphaVel = if (isGpsFrozen) 0.15 else 0.45
        val blendedVel = (
            previous.velocityMps * (1.0 - alphaVel) +
                (0.6 * targetVel + 0.4 * observedVel) * alphaVel
            ).coerceIn(MIN_VELOCITY_MPS, MAX_VELOCITY_MPS)

        return AlongRouteKalmanState(
            positionMeters = correctedPos,
            velocityMps = blendedVel,
            positionVariance = correctedVar,
            lastTimestampMillis = measurementTimeMillis
        )
    }

    private fun measurementVariance(gpsAgeSeconds: Long, isGpsFrozen: Boolean): Double {
        val agePenalty = max(0L, gpsAgeSeconds).toDouble() * 12.0
        val frozenPenalty = if (isGpsFrozen) 2500.0 else 0.0
        return BASE_MEASUREMENT_VARIANCE + agePenalty * agePenalty * 0.08 + frozenPenalty
    }

    private fun blendWithPrior(
        measuredSpeedMps: Double,
        corridorPriorSpeedMps: Double?,
        gpsAgeSeconds: Long
    ): Double {
        if (corridorPriorSpeedMps == null || corridorPriorSpeedMps <= 0.5 || corridorPriorSpeedMps > MAX_VELOCITY_MPS) {
            return measuredSpeedMps
        }
        val priorWeight = when {
            gpsAgeSeconds > 120L -> 0.55
            gpsAgeSeconds > 60L -> 0.30
            else -> 0.10
        }
        return min(MAX_VELOCITY_MPS, measuredSpeedMps * (1.0 - priorWeight) + corridorPriorSpeedMps * priorWeight)
    }
}
