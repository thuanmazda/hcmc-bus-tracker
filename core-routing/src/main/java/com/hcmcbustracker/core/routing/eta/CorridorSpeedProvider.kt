package com.hcmcbustracker.core.routing.eta

import com.hcmcbustracker.core.database.repository.BusRepository
import com.hcmcbustracker.core.model.TimeBucket
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Provides empirical corridor average speed (m/s) collected passively from public EBMS responses
 * in Room v5, falling back to null when fewer than [MIN_CONFIDENT_SAMPLES] exist.
 */
@Singleton
class CorridorSpeedProvider @Inject constructor(
    private val repository: BusRepository
) {
    suspend fun resolveEmpiricalSpeedMps(
        routeId: Int,
        varId: Int,
        epochMillis: Long = System.currentTimeMillis()
    ): Double? {
        val (bucket, isWeekend) = TimeBucket.fromEpochMillis(epochMillis)
        return repository.getCorridorSpeedPrior(
            routeId = routeId,
            varId = varId,
            timeBucket = bucket,
            isWeekend = isWeekend,
            minSamples = MIN_CONFIDENT_SAMPLES
        )
    }

    companion object {
        const val MIN_CONFIDENT_SAMPLES = 5
    }
}
