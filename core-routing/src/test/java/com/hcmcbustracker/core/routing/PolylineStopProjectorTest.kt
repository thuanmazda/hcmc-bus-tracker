package com.hcmcbustracker.core.routing

import com.hcmcbustracker.core.routing.geometry.PolylineStopProjector
import com.hcmcbustracker.core.routing.model.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PolylineStopProjectorTest {

    @Test
    fun projectStopsMonotonically_maintainsNonDecreasingDistanceAlongCorridor() {
        val polyline = listOf(
            GeoPoint(10.7700, 106.6900),
            GeoPoint(10.7700, 106.7000),
            GeoPoint(10.7700, 106.7100)
        )
        val stops = listOf(
            Triple(0, 1, GeoPoint(10.7701, 106.6910)),
            Triple(1, 2, GeoPoint(10.7702, 106.7010)),
            Triple(2, 3, GeoPoint(10.7701, 106.7090))
        )

        val projected = PolylineStopProjector.projectStopsMonotonically(polyline, stops)
        assertEquals(3, projected.size)
        assertTrue(projected[1].cumulativeDistanceMeters > projected[0].cumulativeDistanceMeters)
        assertTrue(projected[2].cumulativeDistanceMeters > projected[1].cumulativeDistanceMeters)
        assertTrue(projected.all { it.snapErrorMeters < 40.0 })
    }

    @Test
    fun projectStopsMonotonically_supportsCircularLoopReturningToStartStop() {
        // Loop: West -> North -> East -> South (returns to start coordinate)
        val polyline = listOf(
            GeoPoint(10.7700, 106.6900),
            GeoPoint(10.7750, 106.6900),
            GeoPoint(10.7750, 106.6950),
            GeoPoint(10.7700, 106.6950),
            GeoPoint(10.7700, 106.6900)
        )
        val stops = listOf(
            Triple(0, 10, GeoPoint(10.7700, 106.6900)), // Start A
            Triple(1, 20, GeoPoint(10.7750, 106.6900)), // B
            Triple(2, 30, GeoPoint(10.7750, 106.6950)), // C
            Triple(3, 10, GeoPoint(10.7700, 106.6900))  // Return to A
        )

        val projected = PolylineStopProjector.projectStopsMonotonically(polyline, stops)
        assertEquals(4, projected.size)
        assertEquals(0.0, projected[0].cumulativeDistanceMeters, 1.0)
        val totalLen = PolylineStopProjector.buildCumulativeDistances(polyline).last()
        assertEquals(totalLen, projected[3].cumulativeDistanceMeters, 5.0)
        assertTrue(projected[3].snapErrorMeters < 5.0)
    }

    @Test
    fun projectStopsMonotonically_fallsBackToHaversineDetourWhenPolylineMissing() {
        val stops = listOf(
            Triple(0, 1, GeoPoint(10.7700, 106.6900)),
            Triple(1, 2, GeoPoint(10.7700, 106.6950))
        )
        val projected = PolylineStopProjector.projectStopsMonotonically(emptyList(), stops, detourFallback = 1.28)
        assertEquals(2, projected.size)
        val straight = PolylineStopProjector.haversineMeters(stops[0].third, stops[1].third)
        assertEquals(straight * 1.28, projected[1].cumulativeDistanceMeters, 1.0)
    }

    @Test
    fun slicePolylineBetween_extractsSubpathWithExactEndpoints() {
        val polyline = listOf(
            GeoPoint(10.7700, 106.6900),
            GeoPoint(10.7700, 106.6950),
            GeoPoint(10.7700, 106.7000)
        )
        val cum = PolylineStopProjector.buildCumulativeDistances(polyline)
        val total = cum.last()
        val sliced = PolylineStopProjector.slicePolylineBetween(
            polyline = polyline,
            cumDist = cum,
            startCumDist = total * 0.25,
            endCumDist = total * 0.75
        )
        assertEquals(3, sliced.size)
        assertTrue(sliced.first().lng > 106.691 && sliced.first().lng < 106.694)
        assertTrue(sliced.last().lng > 106.696 && sliced.last().lng < 106.699)
    }
}
