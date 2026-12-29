package com.hcmcbustracker.core.network.polling

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackgroundBudgetLimiterTest {

    @Test
    fun enforcesHourlyRequestCapAndRecoversAfterWindowRolls() {
        var now = 1_000_000L
        val limiter = BackgroundBudgetLimiter(hourlyRequestCap = 3, nowMillis = { now })

        assertTrue(limiter.tryAcquireSlot())
        assertTrue(limiter.tryAcquireSlot())
        assertTrue(limiter.tryAcquireSlot())
        assertFalse(limiter.tryAcquireSlot())
        assertEquals(0, limiter.remainingBudgetInHour())

        // Roll forward 61 minutes
        now += 61 * 60 * 1000L
        assertTrue(limiter.tryAcquireSlot())
        assertEquals(2, limiter.remainingBudgetInHour())
    }

    @Test
    fun pausesOnLowBatteryAndCooldown() {
        var now = 1_000_000L
        val limiter = BackgroundBudgetLimiter(hourlyRequestCap = 10, nowMillis = { now })

        limiter.setLowBattery(true)
        assertFalse(limiter.tryAcquireSlot())
        limiter.setLowBattery(false)
        assertTrue(limiter.tryAcquireSlot())

        limiter.pauseForCooldown(30_000L)
        assertFalse(limiter.tryAcquireSlot())
        now += 31_000L
        assertTrue(limiter.tryAcquireSlot())
    }
}
