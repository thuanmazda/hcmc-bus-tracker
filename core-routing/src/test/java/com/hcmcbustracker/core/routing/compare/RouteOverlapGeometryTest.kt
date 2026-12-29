package com.hcmcbustracker.core.routing.compare

import com.hcmcbustracker.core.model.LatLngPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for the pure geometry helpers behind Compare Routes.
 *
 * These deliberately assert *behaviour under degradation* (missing geometry, empty inputs) because
 * the honesty contract of the feature depends on those paths returning "unavailable" rather than a
 * confident zero.
 */
class RouteOverlapGeometryTest {

    private fun p(lat: Double, lng: Double) = LatLngPoint(lat, lng)

    @Test
    fun haversine_matchesKnownDistance_benThanhToDamSen() {
        // Ben Thanh Market to Dam Sen Park is roughly 6.5 km in a straight line.
        val benThanh = p(10.7725, 106.6980)
        val damSen = p(10.7683, 106.6370)
        val metres = RouteOverlapGeometry.haversineMeters(benThanh, damSen)
        assertTrue("expected ~6.7km, got $metres", metres > 6_000 && metres < 7_400)
    }

    @Test
    fun haversine_isZeroForIdenticalPoints() {
        val a = p(10.7725, 106.6980)
        assertEquals(0.0, RouteOverlapGeometry.haversineMeters(a, a), 0.0001)
    }

    @Test
    fun polylineLength_returnsNullForDegenerateInput() {
        assertNull(RouteOverlapGeometry.polylineLengthMeters(emptyList()))
        assertNull(RouteOverlapGeometry.polylineLengthMeters(listOf(p(10.0, 106.0))))
    }

    @Test
    fun polylineLength_sumsSegments() {
        val path = listOf(
            p(10.7700, 106.6900),
            p(10.7710, 106.6900),
            p(10.7720, 106.6900)
        )
        val total = RouteOverlapGeometry.polylineLengthMeters(path)
        assertNotNull(total)
        // Each segment is ~111 m of latitude.
        assertTrue("expected ~222m, got $total", total!! > 200 && total < 240)
    }

    @Test
    fun splitIntoCorridorRuns_groupsOnlyAdjacentSharedStops() {
        // Shared stops are at A-positions 0,1, then 4,5,6.
        val shared = listOf(100, 101, 104, 105, 106)
        val orderIndex = mapOf(100 to 0, 101 to 1, 104 to 4, 105 to 5, 106 to 6)
        val runs = RouteOverlapGeometry.splitIntoCorridorRuns(shared, orderIndex)
        assertEquals(2, runs.size)
        assertEquals(listOf(100, 101), runs[0])
        assertEquals(listOf(104, 105, 106), runs[1])
    }

    @Test
    fun splitIntoCorridorRuns_handlesEmptyAndSingle() {
        assertTrue(RouteOverlapGeometry.splitIntoCorridorRuns(emptyList(), emptyMap()).isEmpty())
        val one = RouteOverlapGeometry.splitIntoCorridorRuns(listOf(7), mapOf(7 to 0))
        assertEquals(1, one.size)
        assertEquals(listOf(7), one[0])
    }

    @Test
    fun splitIntoCorridorRuns_singleRunWhenFullyContiguous() {
        val shared = listOf(1, 2, 3, 4)
        val order = mapOf(1 to 0, 2 to 1, 3 to 2, 4 to 3)
        val runs = RouteOverlapGeometry.splitIntoCorridorRuns(shared, order)
        assertEquals(1, runs.size)
        assertEquals(shared, runs[0])
    }

    @Test
    fun overlapRatio_isJaccardAndNeverDividesByZero() {
        assertEquals(0.0, RouteOverlapGeometry.overlapRatio(0, 0, 0), 0.0001)
        // 6 shared, 8 on A, 8 on B -> union 10 -> 0.6
        assertEquals(0.6, RouteOverlapGeometry.overlapRatio(6, 8, 8), 0.0001)
        // Identical routes: fully shared.
        assertEquals(1.0, RouteOverlapGeometry.overlapRatio(10, 10, 10), 0.0001)
    }

    @Test
    fun dedupeConsecutive_keepsEndpointsAndDropsRepeats() {
        val path = listOf(
            p(10.7700, 106.6900),
            p(10.7700, 106.6900),
            p(10.7800, 106.6900)
        )
        val deduped = RouteOverlapGeometry.dedupeConsecutive(path)
        assertEquals(2, deduped.size)
        assertEquals(path.first(), deduped.first())
        assertEquals(path.last(), deduped.last())
    }

    @Test
    fun nearestVertexIndex_findsClosestVertex() {
        val path = listOf(
            p(10.7700, 106.6900),
            p(10.7710, 106.6900),
            p(10.7720, 106.6900)
        )
        assertEquals(1, RouteOverlapGeometry.nearestVertexIndex(path, p(10.77105, 106.69005)))
        assertEquals(0, RouteOverlapGeometry.nearestVertexIndex(path, p(10.7699, 106.6900)))
    }

    @Test
    fun corridorSlice_returnsEmptyWhenStopsCannotFormSegment() {
        val path = listOf(p(10.7700, 106.6900), p(10.7710, 106.6900))
        assertTrue(RouteOverlapGeometry.corridorSlice(path, emptyList()).isEmpty())
        assertTrue(RouteOverlapGeometry.corridorSlice(emptyList(), listOf(p(10.77, 106.69), p(10.78, 106.69))).isEmpty())
    }

    @Test
    fun corridorSlice_returnsPathSegmentBetweenExtremeStops() {
        val path = (0..9).map { p(10.7700 + it * 0.001, 106.6900) }
        val stops = listOf(p(10.7702, 106.6900), p(10.7706, 106.6900))
        val slice = RouteOverlapGeometry.corridorSlice(path, stops)
        assertTrue("expected a non-trivial slice, got ${slice.size}", slice.size >= 2)
    }

    @Test
    fun corridorSlice_isEmptyWhenBothStopsMapToSameVertex() {
        val path = listOf(p(10.7700, 106.6900), p(10.7710, 106.6900))
        val stops = listOf(p(10.77000, 106.6900), p(10.77001, 106.6900))
        // Both stop points project onto vertex 0, so there is no corridor to draw.
        assertFalse(RouteOverlapGeometry.corridorSlice(path, stops).size > 1)
    }
}
