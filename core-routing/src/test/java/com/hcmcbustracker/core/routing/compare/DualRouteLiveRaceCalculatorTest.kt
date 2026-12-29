package com.hcmcbustracker.core.routing.compare

import com.hcmcbustracker.core.model.RouteVehicleTelemetry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class DualRouteLiveRaceCalculatorTest {

    @Test
    fun calculatesSharedStopRaceAndRejectsStaleVehicles() {
        val now = 1_700_000_000_000L
        val freshIso = Instant.ofEpochMilli(now - 20_000L).toString()
        val staleIso = Instant.ofEpochMilli(now - 240_000L).toString()

        val sideA = ComparisonSide(1, 1, "01", "A", "Đi", true, 1, emptyList(), 9000.0, null, 40, "10p", "5-21h", "100")
        val sideB = ComparisonSide(56, 1, "56", "B", "Đi", true, 1, emptyList(), 12000.0, null, 50, "12p", "5-21h", "90")
        val shared = ComparedStop(101, "Q1", "Bến Thành", 10.772, 106.698, StopRelation.SHARED, 0, 0)
        val comparison = RouteComparisonResult(
            request = RouteComparisonRequest(1, 56, 1, 1),
            sideA = sideA,
            sideB = sideB,
            comparedStops = listOf(shared),
            corridors = emptyList(),
            metrics = emptyList(),
            sharedStopCount = 1,
            uniqueToACount = 0,
            uniqueToBCount = 0,
            overlapRatio = 1.0
        )

        val vehiclesA = listOf(
            RouteVehicleTelemetry(
                routeId = 1, varId = 1, plateNumber = "51B-001", formattedPlate = "51B-001",
                checkpointStopId = 101, checkpointStopName = "BT", rawDistanceMeters = 500.0,
                speedKmH = 20.0, etaSeconds = 90, gpsTimestampIso = freshIso,
                gpsTimestampMillis = now - 20_000L, requestStartedAtMillis = now - 200L,
                responseReceivedAtMillis = now, predictionReceivedAtMillis = now, statusCode = 0
            )
        )
        val vehiclesB = listOf(
            // Stale faster vehicle must be ignored
            RouteVehicleTelemetry(
                routeId = 56, varId = 1, plateNumber = "51B-999", formattedPlate = "51B-999",
                checkpointStopId = 101, checkpointStopName = "BT", rawDistanceMeters = 100.0,
                speedKmH = 20.0, etaSeconds = 20, gpsTimestampIso = staleIso,
                gpsTimestampMillis = now - 240_000L, requestStartedAtMillis = now - 200L,
                responseReceivedAtMillis = now, predictionReceivedAtMillis = now, statusCode = 0
            ),
            // Fresh slower vehicle participates
            RouteVehicleTelemetry(
                routeId = 56, varId = 1, plateNumber = "51B-002", formattedPlate = "51B-002",
                checkpointStopId = 101, checkpointStopName = "BT", rawDistanceMeters = 900.0,
                speedKmH = 20.0, etaSeconds = 180, gpsTimestampIso = freshIso,
                gpsTimestampMillis = now - 20_000L, requestStartedAtMillis = now - 200L,
                responseReceivedAtMillis = now, predictionReceivedAtMillis = now, statusCode = 0
            )
        )

        val summary = DualRouteLiveRaceCalculator().calculate(comparison, vehiclesA, vehiclesB, nowMillis = now)
        assertEquals(1, summary.activeFreshCountA)
        assertEquals(1, summary.activeFreshCountB)
        assertEquals(2, summary.totalObservedCountB)
        val race = summary.sharedStopRaces.single()
        assertEquals(RaceLeadingSide.SIDE_A, race.leadingSide)
        assertEquals(90, race.deltaEtaSeconds)
        assertEquals("51B-001", race.nextVehicleA?.plateNumber)
        assertEquals("51B-002", race.nextVehicleB?.plateNumber)

        val emptySummary = DualRouteLiveRaceCalculator().calculate(comparison, emptyList(), emptyList(), now)
        assertEquals(RaceLeadingSide.NONE, emptySummary.sharedStopRaces.single().leadingSide)
        assertNull(emptySummary.sharedStopRaces.single().deltaEtaSeconds)
    }
}
