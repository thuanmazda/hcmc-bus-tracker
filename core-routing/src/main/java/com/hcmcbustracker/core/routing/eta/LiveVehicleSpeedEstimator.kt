package com.hcmcbustracker.core.routing.eta

import com.hcmcbustracker.core.model.PositionCompensationEngine
import com.hcmcbustracker.core.model.VehicleGpsSample
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

data class SpeedEstimate(
    val effectiveSpeedKmH: Double,
    val effectiveSpeedMps: Double,
    val isStationary: Boolean,
    val stationaryPenaltySeconds: Int,
    val usedFallbackPrior: Boolean,
    val reason: String
)

/**
 * Estimates reliable transit travel speed without dividing by near-zero stationary readings
 * or trusting single-point invalid speeds.
 */
@Singleton
class LiveVehicleSpeedEstimator @Inject constructor() {

    fun estimateTravelSpeed(
        instantSpeedKmH: Double,
        recentSamples: List<VehicleGpsSample> = emptyList(),
        routeTypicalSpeedKmH: Double? = null,
        stationaryDurationSeconds: Long = 0L
    ): SpeedEstimate {
        val priorKmH = routeTypicalSpeedKmH
            ?.takeIf { it.isFinite() && it in MIN_RELIABLE_CRUISE_SPEED_KMH..MAX_CRUISE_SPEED_KMH }
            ?: DEFAULT_URBAN_BUS_SPEED_KMH

        val validHistorySpeeds = recentSamples
            .map { it.speedKmH }
            .filter {
                it.isFinite() &&
                    it > PositionCompensationEngine.MIN_MOVING_SPEED_KMH &&
                    it <= PositionCompensationEngine.MAX_VALID_SPEED_KMH
            }
            .sorted()

        val recentMedianKmH = if (validHistorySpeeds.isNotEmpty()) {
            val mid = validHistorySpeeds.size / 2
            if (validHistorySpeeds.size % 2 == 1) {
                validHistorySpeeds[mid]
            } else {
                (validHistorySpeeds[mid - 1] + validHistorySpeeds[mid]) / 2.0
            }
        } else {
            null
        }

        // Invalid / missing speed: fall back to history median or corridor prior
        if (!instantSpeedKmH.isFinite() ||
            instantSpeedKmH < 0.0 ||
            instantSpeedKmH > PositionCompensationEngine.MAX_VALID_SPEED_KMH
        ) {
            val fallbackKmH = (recentMedianKmH ?: priorKmH)
                .coerceIn(MIN_RELIABLE_CRUISE_SPEED_KMH, MAX_CRUISE_SPEED_KMH)
            return SpeedEstimate(
                effectiveSpeedKmH = fallbackKmH,
                effectiveSpeedMps = fallbackKmH / 3.6,
                isStationary = false,
                stationaryPenaltySeconds = 0,
                usedFallbackPrior = true,
                reason = if (recentMedianKmH != null) {
                    "Tốc độ tức thời không hợp lệ — ước lượng theo lịch sử (${fallbackKmH.roundToInt()} km/h)"
                } else {
                    "Thiếu tốc độ hợp lệ — ước lượng theo tuyến (${fallbackKmH.roundToInt()} km/h)"
                }
            )
        }

        // Stationary vehicle (traffic light / terminal dwell): NEVER divide distance by <= 1.5 km/h
        if (instantSpeedKmH <= PositionCompensationEngine.MIN_MOVING_SPEED_KMH) {
            val conservativeKmH = (0.8 * (recentMedianKmH ?: priorKmH)).coerceIn(8.0, 28.0)
            val penaltySec = when {
                stationaryDurationSeconds > 180L -> 90
                stationaryDurationSeconds >= 60L -> 60
                else -> 30
            }
            return SpeedEstimate(
                effectiveSpeedKmH = conservativeKmH,
                effectiveSpeedMps = conservativeKmH / 3.6,
                isStationary = true,
                stationaryPenaltySeconds = penaltySec,
                usedFallbackPrior = true,
                reason = "Xe đang dừng — dùng tốc độ hành trình ước lượng (${conservativeKmH.roundToInt()} km/h)"
            )
        }

        // Moving vehicle: smooth instant reading with recent history and typical corridor speed
        val blendedKmH = if (recentMedianKmH != null) {
            (0.50 * instantSpeedKmH + 0.30 * recentMedianKmH + 0.20 * priorKmH)
                .coerceIn(MIN_RELIABLE_CRUISE_SPEED_KMH, MAX_CRUISE_SPEED_KMH)
        } else {
            (0.70 * instantSpeedKmH + 0.30 * priorKmH)
                .coerceIn(MIN_RELIABLE_CRUISE_SPEED_KMH, MAX_CRUISE_SPEED_KMH)
        }

        return SpeedEstimate(
            effectiveSpeedKmH = blendedKmH,
            effectiveSpeedMps = blendedKmH / 3.6,
            isStationary = false,
            stationaryPenaltySeconds = 0,
            usedFallbackPrior = false,
            reason = "Tốc độ tổng hợp theo tuyến (${blendedKmH.roundToInt()} km/h)"
        )
    }

    companion object {
        const val MIN_RELIABLE_CRUISE_SPEED_KMH = 6.0
        const val MAX_CRUISE_SPEED_KMH = 50.0
        const val DEFAULT_URBAN_BUS_SPEED_KMH = 18.0
    }
}
