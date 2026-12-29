package com.hcmcbustracker.feature.prediction.notification

import org.junit.Assert.assertEquals
import org.junit.Test

class SmartTransitWatchAdaptiveIntervalTest {

    @Test
    fun adaptivePollingIntervalTightensAsBusApproaches() {
        assertEquals(60_000L, SmartTransitWatchService.computeAdaptiveIntervalMs(null))
        assertEquals(60_000L, SmartTransitWatchService.computeAdaptiveIntervalMs(1200))
        assertEquals(25_000L, SmartTransitWatchService.computeAdaptiveIntervalMs(600))
        assertEquals(15_000L, SmartTransitWatchService.computeAdaptiveIntervalMs(240))
        assertEquals(15_000L, SmartTransitWatchService.computeAdaptiveIntervalMs(0))
    }
}
