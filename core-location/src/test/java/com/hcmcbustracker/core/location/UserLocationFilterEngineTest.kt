package com.hcmcbustracker.core.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class UserLocationFilterEngineTest {

    private val sec = 1_000_000_000L

    @Test
    fun rejectsZeroOriginAndOutOfHcmcCoordinates() {
        val engine = UserLocationFilterEngine()
        assertNull(
            engine.process(
                RawLocationSample(0.0, 0.0, 10f, elapsedRealtimeNanos = 10 * sec, timestampMillis = 10_000L),
                nowElapsedNanos = 12 * sec
            )
        )
        assertNull(
            engine.process(
                RawLocationSample(21.0285, 105.8542, 10f, elapsedRealtimeNanos = 10 * sec, timestampMillis = 10_000L),
                nowElapsedNanos = 12 * sec
            )
        )
    }

    @Test
    fun rejectsStaleElapsedRealtimeSample() {
        val engine = UserLocationFilterEngine()
        val stale = RawLocationSample(
            latitude = 10.772,
            longitude = 106.698,
            accuracyMeters = 10f,
            elapsedRealtimeNanos = 10 * sec,
            timestampMillis = 10_000L
        )
        assertNull(engine.process(stale, nowElapsedNanos = 45 * sec))
    }

    @Test
    fun rejectsIndoorMultipathDegradationAfterGoodFix() {
        val engine = UserLocationFilterEngine()
        val good = engine.process(
            RawLocationSample(10.7720, 106.6980, 10f, elapsedRealtimeNanos = 10 * sec, timestampMillis = 10_000L),
            nowElapsedNanos = 11 * sec
        )
        assertNotNull(good)

        val badIndoor = engine.process(
            RawLocationSample(10.7740, 106.7010, 150f, elapsedRealtimeNanos = 14 * sec, timestampMillis = 14_000L),
            nowElapsedNanos = 15 * sec
        )
        assertNotNull(badIndoor)
        assertEquals(good!!.latitude, badIndoor!!.latitude, 1e-6)
        assertEquals(good.longitude, badIndoor.longitude, 1e-6)
    }

    @Test
    fun rejectsUnphysicalTeleportationSpike() {
        val engine = UserLocationFilterEngine()
        val first = engine.process(
            RawLocationSample(10.7720, 106.6980, 15f, elapsedRealtimeNanos = 10 * sec, timestampMillis = 10_000L),
            nowElapsedNanos = 11 * sec
        )!!
        val spike = engine.process(
            RawLocationSample(10.7900, 106.7150, 25f, elapsedRealtimeNanos = 12 * sec, timestampMillis = 12_000L),
            nowElapsedNanos = 13 * sec
        )!!
        assertEquals(first.latitude, spike.latitude, 1e-6)
        assertEquals(first.longitude, spike.longitude, 1e-6)
    }

    @Test
    fun stationaryDeadbandHoldsPositionDuringSmallJitter() {
        val engine = UserLocationFilterEngine()
        val first = engine.process(
            RawLocationSample(10.77200, 106.69800, 20f, speedMps = 0f, elapsedRealtimeNanos = 10 * sec, timestampMillis = 10_000L),
            nowElapsedNanos = 11 * sec
        )!!
        val jitter = engine.process(
            RawLocationSample(10.77204, 106.69803, 20f, speedMps = 0.2f, elapsedRealtimeNanos = 13 * sec, timestampMillis = 13_000L),
            nowElapsedNanos = 14 * sec
        )!!
        assertTrue(jitter.isStationary)
        assertEquals(first.latitude, jitter.latitude, 1e-7)
        assertEquals(first.longitude, jitter.longitude, 1e-7)
    }

    @Test
    fun kalmanFilterMovesSmoothlyAndConvergesWhenUserWalksOrRides() {
        val engine = UserLocationFilterEngine()
        var last = engine.process(
            RawLocationSample(10.77200, 106.69800, 8f, speedMps = 5f, elapsedRealtimeNanos = 10 * sec, timestampMillis = 10_000L),
            nowElapsedNanos = 11 * sec
        )!!
        val targetLat = 10.77350
        for (step in 1..6) {
            val t = (10 + step * 2) * sec
            last = engine.process(
                RawLocationSample(targetLat, 106.69800, 6f, speedMps = 5f, elapsedRealtimeNanos = t, timestampMillis = t / 1_000_000L),
                nowElapsedNanos = t + sec
            )!!
        }
        assertTrue("Kalman should converge near target", abs(last.latitude - targetLat) < 0.0004)
        assertTrue(last.isFiltered)
    }

    @Test
    fun circularBearingSmoothingWrapsCleanlyAcrossNorth() {
        val blended = UserLocationFilterEngine.smoothAngleCircular(355f, 5f, alpha = 0.5)
        assertTrue("Expected near 0°, got $blended", blended <= 5f || blended >= 355f)
    }

    @Test
    fun compassFusionAppliesWhenStationaryButGpsWinsWhenMoving() {
        val engine = UserLocationFilterEngine()
        val fixed = engine.process(
            RawLocationSample(10.7720, 106.6980, 10f, speedMps = 0f, elapsedRealtimeNanos = 10 * sec, timestampMillis = 10_000L),
            nowElapsedNanos = 11 * sec,
            compassHeadingDeg = 90f
        )!!
        assertEquals(BearingSource.COMPASS_FUSION, fixed.bearingSource)

        val moving = engine.process(
            RawLocationSample(10.7725, 106.6980, 8f, speedMps = 4f, bearingDegrees = 180f, elapsedRealtimeNanos = 14 * sec, timestampMillis = 14_000L),
            nowElapsedNanos = 15 * sec,
            compassHeadingDeg = 90f
        )!!
        assertEquals(BearingSource.GPS_COURSE, moving.bearingSource)
    }

    @Test
    fun rejectsOutOfOrderElapsedRealtimeSample() {
        val engine = UserLocationFilterEngine()
        val newer = engine.process(
            RawLocationSample(10.7720, 106.6980, 10f, elapsedRealtimeNanos = 20 * sec, timestampMillis = 20_000L),
            nowElapsedNanos = 21 * sec
        )!!
        val older = engine.process(
            RawLocationSample(10.7750, 106.7000, 5f, elapsedRealtimeNanos = 15 * sec, timestampMillis = 15_000L),
            nowElapsedNanos = 21 * sec
        )!!
        assertEquals(newer.latitude, older.latitude, 1e-7)
    }

    @Test
    fun ignoresHugeInitialFixWithTerribleAccuracy() {
        val engine = UserLocationFilterEngine()
        assertNull(
            engine.process(
                RawLocationSample(10.7720, 106.6980, 300f, elapsedRealtimeNanos = 10 * sec, timestampMillis = 10_000L),
                nowElapsedNanos = 11 * sec
            )
        )
    }

    @Test
    fun resetClearsPriorStateCleanly() {
        val engine = UserLocationFilterEngine()
        engine.process(
            RawLocationSample(10.7720, 106.6980, 10f, elapsedRealtimeNanos = 10 * sec, timestampMillis = 10_000L),
            nowElapsedNanos = 11 * sec
        )
        engine.reset()
        val fresh = engine.process(
            RawLocationSample(10.8000, 106.6500, 12f, elapsedRealtimeNanos = 12 * sec, timestampMillis = 12_000L),
            nowElapsedNanos = 13 * sec
        )!!
        assertEquals(10.8000, fresh.latitude, 1e-6)
        assertEquals(false, fresh.isFiltered)
    }

    @Test
    fun haversineMatchesExpectedUrbanDistance() {
        val dist = UserLocationFilterEngine.haversineMeters(10.7720, 106.6980, 10.7810, 106.6980)
        assertTrue("Expected ~1000m, got $dist", dist in 980.0..1020.0)
    }
}
