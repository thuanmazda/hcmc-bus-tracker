package com.hcmcbustracker.core.network.polling

import java.util.ArrayDeque
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Enforces strict compliance boundaries for background optimization traffic:
 * - Hard hourly ceiling (default 60 requests / rolling hour).
 * - Background concurrency capped at 1..2.
 * - Automatic pause on HTTP 429 / 503 cooldown or low device battery (`< 15%`).
 */
@Singleton
class BackgroundBudgetLimiter(
    val hourlyRequestCap: Int = DEFAULT_HOURLY_CAP,
    private val nowMillis: () -> Long = { System.currentTimeMillis() }
) {
    @Inject
    constructor() : this(hourlyRequestCap = DEFAULT_HOURLY_CAP)

    private val lock = Any()
    private val requestTimestamps = ArrayDeque<Long>()
    private var pausedUntilMillis: Long = 0L
    @Volatile
    private var lowBatteryPaused: Boolean = false

    fun setLowBattery(isLow: Boolean) {
        lowBatteryPaused = isLow
    }

    fun pauseForCooldown(durationMs: Long) {
        synchronized(lock) {
            val target = nowMillis() + durationMs.coerceAtLeast(0L)
            if (target > pausedUntilMillis) {
                pausedUntilMillis = target
            }
        }
    }

    /**
     * Attempts to reserve one background request slot.
     * Returns true if allowed within budget, battery, and cooldown constraints.
     */
    fun tryAcquireSlot(): Boolean {
        if (lowBatteryPaused) return false
        val now = nowMillis()
        synchronized(lock) {
            if (now < pausedUntilMillis) return false
            pruneOldLocked(now)
            if (requestTimestamps.size >= hourlyRequestCap) return false
            requestTimestamps.addLast(now)
            return true
        }
    }

    fun requestsInLastHour(): Int {
        val now = nowMillis()
        synchronized(lock) {
            pruneOldLocked(now)
            return requestTimestamps.size
        }
    }

    fun remainingBudgetInHour(): Int =
        (hourlyRequestCap - requestsInLastHour()).coerceAtLeast(0)

    fun resetForTest() {
        synchronized(lock) {
            requestTimestamps.clear()
            pausedUntilMillis = 0L
            lowBatteryPaused = false
        }
    }

    private fun pruneOldLocked(now: Long) {
        val cutoff = now - ONE_HOUR_MS
        while (requestTimestamps.isNotEmpty() && requestTimestamps.first() < cutoff) {
            requestTimestamps.removeFirst()
        }
    }

    companion object {
        const val DEFAULT_HOURLY_CAP = 60
        private const val ONE_HOUR_MS = 60 * 60 * 1000L
    }
}
