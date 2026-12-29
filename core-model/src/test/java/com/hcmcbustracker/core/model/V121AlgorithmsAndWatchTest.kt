package com.hcmcbustracker.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V121AlgorithmsAndWatchTest {

    @Test
    fun trajectoryBufferRetainsChronologicalWindowOf8Samples() {
        VehicleTrajectoryBuffer.clearAll()
        val base = 1_700_000_000_000L
        for (i in 1..10) {
            VehicleTrajectoryBuffer.record(
                plateNumber = "51B-123.45",
                routeId = 1,
                varId = 1,
                sample = VehicleGpsSample(
                    distanceMeters = 2000.0 - i * 100.0,
                    speedKmH = 25.0,
                    timestampMillis = base + i * 15_000L,
                    responseReceivedMillis = base + i * 15_000L
                )
            )
        }
        val samples = VehicleTrajectoryBuffer.getSamples("51B12345", 1, 1, nowMillis = base + 160_000L)
        assertEquals(VehicleTrajectoryBuffer.MAX_SAMPLES, samples.size)
        assertTrue(samples.first().timestampMillis < samples.last().timestampMillis)
        // Duplicate timestamp must not be inserted twice
        VehicleTrajectoryBuffer.record(
            plateNumber = "51B-123.45",
            routeId = 1,
            varId = 1,
            sample = samples.last()
        )
        assertEquals(VehicleTrajectoryBuffer.MAX_SAMPLES, VehicleTrajectoryBuffer.getSamples("51B-123.45", 1, 1, base + 160_000L).size)
        VehicleTrajectoryBuffer.clearAll()
    }

    @Test
    fun kalmanAlongRouteSmoothsNoiseAndPreventsBackwardJumpWhenFrozen() {
        val t0 = 1_000_000L
        val s0 = KalmanAlongRouteFilter.update(
            previous = null,
            measuredPositionMeters = 500.0,
            measuredSpeedMps = 6.0,
            measurementTimeMillis = t0,
            gpsAgeSeconds = 10L,
            isGpsFrozen = false
        )
        val s1 = KalmanAlongRouteFilter.update(
            previous = s0,
            measuredPositionMeters = 620.0,
            measuredSpeedMps = 7.0,
            measurementTimeMillis = t0 + 20_000L,
            gpsAgeSeconds = 15L,
            isGpsFrozen = false
        )
        assertTrue("Expected smooth forward move, got ${s1.positionMeters}", s1.positionMeters > 550.0)

        // Frozen packet with backward jitter must hold previous position
        val sFrozen = KalmanAlongRouteFilter.update(
            previous = s1,
            measuredPositionMeters = s1.positionMeters - 80.0,
            measuredSpeedMps = 0.0,
            measurementTimeMillis = t0 + 60_000L,
            gpsAgeSeconds = 140L,
            isGpsFrozen = true
        )
        assertEquals(s1.positionMeters, sFrozen.positionMeters, 1e-6)
    }

    @Test
    fun arrivalWatchCoordinatorEnforcesCapStaleGpsSnoozeAndCooldown() {
        ActiveArrivalWatchCoordinator.clearForTest()
        val now = 1_700_000_000_000L

        assertTrue(ActiveArrivalWatchCoordinator.startOrUpdateWatch(
            ArrivalWatchState("w1", WatchTargetMode.SINGLE_STOP_ROUTE, 10, "Bến Thành", 1, "01", timeThresholdMinutes = 5, distanceThresholdMeters = 1000.0)
        ))
        assertTrue(ActiveArrivalWatchCoordinator.startOrUpdateWatch(
            ArrivalWatchState("w2", WatchTargetMode.SINGLE_STOP_ROUTE, 20, "Chợ Lớn", 2, "02")
        ))
        assertTrue(ActiveArrivalWatchCoordinator.startOrUpdateWatch(
            ArrivalWatchState("w3", WatchTargetMode.DUAL_ROUTE_STOP, 30, "Lê Lợi", 1, "01", secondaryRouteId = 56, secondaryRouteNo = "56")
        ))
        // 4th watch rejected when cap = 3
        assertEquals(false, ActiveArrivalWatchCoordinator.startOrUpdateWatch(
            ArrivalWatchState("w4", WatchTargetMode.SINGLE_STOP_ROUTE, 40, "X", 4, "04")
        ))

        // Stale GPS (>180s) must NOT emit alert
        val stale = ActiveArrivalWatchCoordinator.reportObservation(
            watchId = "w1", routeId = 1, routeNo = "01", varId = 1,
            plateNumber = "51B-123.45", distanceMeters = 300.0, etaSeconds = 60,
            gpsAgeSeconds = 210L, nowMillis = now
        )
        assertNull(stale)

        // Fresh approaching alert fires
        val alert1 = ActiveArrivalWatchCoordinator.reportObservation(
            watchId = "w1", routeId = 1, routeNo = "01", varId = 1,
            plateNumber = "51B-123.45", distanceMeters = 600.0, etaSeconds = 150,
            gpsAgeSeconds = 20L, nowMillis = now
        )
        assertNotNull(alert1)
        assertEquals(WatchAlertSeverity.APPROACHING, alert1!!.severity)

        // Duplicate within 5 min cooldown suppressed
        val dup = ActiveArrivalWatchCoordinator.reportObservation(
            watchId = "w1", routeId = 1, routeNo = "01", varId = 1,
            plateNumber = "51B-123.45", distanceMeters = 550.0, etaSeconds = 140,
            gpsAgeSeconds = 20L, nowMillis = now + 60_000L
        )
        assertNull(dup)

        // Escalation to ARRIVING allowed immediately
        val escalating = ActiveArrivalWatchCoordinator.reportObservation(
            watchId = "w1", routeId = 1, routeNo = "01", varId = 1,
            plateNumber = "51B-123.45", distanceMeters = 90.0, etaSeconds = 25,
            gpsAgeSeconds = 15L, nowMillis = now + 90_000L
        )
        assertNotNull(escalating)
        assertEquals(WatchAlertSeverity.ARRIVING, escalating!!.severity)

        // Snooze suppresses subsequent alerts
        ActiveArrivalWatchCoordinator.snoozeWatch("w1", minutes = 2, nowMillis = now + 100_000L)
        val snoozed = ActiveArrivalWatchCoordinator.reportObservation(
            watchId = "w1", routeId = 1, routeNo = "01", varId = 1,
            plateNumber = "51B-123.45", distanceMeters = 20.0, etaSeconds = 0,
            gpsAgeSeconds = 10L, nowMillis = now + 120_000L
        )
        assertNull(snoozed)

        // Quiet hours silence sound & vibration
        assertTrue(ActiveArrivalWatchCoordinator.isQuietHour(23, enabled = true, startHour = 22, endHour = 6))
        assertTrue(ActiveArrivalWatchCoordinator.isQuietHour(5, enabled = true, startHour = 22, endHour = 6))
        assertEquals(false, ActiveArrivalWatchCoordinator.isQuietHour(12, enabled = true, startHour = 22, endHour = 6))

        ActiveArrivalWatchCoordinator.clearForTest()
    }
}
