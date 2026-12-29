package com.hcmcbustracker.core.routing

import com.hcmcbustracker.core.database.repository.RouteStopLink
import com.hcmcbustracker.core.model.BusStop
import com.hcmcbustracker.core.model.LatLngPoint
import com.hcmcbustracker.core.model.Route
import com.hcmcbustracker.core.model.RoutePath
import com.hcmcbustracker.core.model.RouteVariant
import com.hcmcbustracker.core.routing.graph.TransitGraphBuilder
import com.hcmcbustracker.core.routing.model.RouteVariantKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TransitGraphBuilderTest {

    private val builder = TransitGraphBuilder()

    private fun stop(
        id: Int,
        lat: Double,
        lng: Double,
        status: String = "Đang khai thác",
        accessible: Boolean = true
    ) = BusStop(
        id = id,
        code = "C$id",
        name = "Stop $id",
        stopType = "Trạm dừng",
        zone = "Quận 1",
        ward = null,
        addressNo = "",
        street = "Đường $id",
        supportDisability = accessible,
        status = status,
        lat = lat,
        lng = lng,
        searchKeywords = "",
        routes = emptyList()
    )

    private fun route(id: Int, no: String) = Route(
        id = id,
        routeNo = no,
        name = "Tuyến $no",
        headway = "10 - 15",
        operationTime = "05:00 - 22:00"
    )

    private fun variant(routeId: Int, varId: Int, routeNo: String, isOutbound: Boolean = true, runtime: Int = 30) =
        RouteVariant(
            id = varId,
            routeId = routeId,
            name = if (isOutbound) "Lượt đi" else "Lượt về",
            shortName = "Dir $varId",
            routeNo = routeNo,
            startStop = "Start",
            endStop = "End",
            distanceMeters = 5000.0,
            isOutbound = isOutbound,
            runningTimeMinutes = runtime
        )

    @Test
    fun buildsDirectionalRoutes_multipleVariantsSharingVarId_andCircularRoute() {
        val r1 = route(1, "01")
        val r2 = route(2, "02")
        // Both route 1 and route 2 use varId = 1 (verifying composite key RouteVariantKey)
        val v1Out = variant(1, 1, "01", isOutbound = true, runtime = 20)
        val v1In = variant(1, 2, "01", isOutbound = false, runtime = 20)
        val v2Loop = variant(2, 1, "02", isOutbound = true, runtime = 0) // tests 0 runtime approximate fallback

        val s1 = stop(1, 10.7700, 106.6900)
        val s2 = stop(2, 10.7720, 106.6950)
        val s3 = stop(3, 10.7750, 106.6950)

        val links = listOf(
            RouteStopLink(1, 1, 1, 0),
            RouteStopLink(1, 1, 2, 1),
            RouteStopLink(1, 2, 2, 0),
            RouteStopLink(1, 2, 1, 1),
            // Circular route revisiting stop 1 at end
            RouteStopLink(2, 1, 1, 0),
            RouteStopLink(2, 1, 2, 1),
            RouteStopLink(2, 1, 3, 2),
            RouteStopLink(2, 1, 1, 3)
        )
        val paths = listOf(
            RoutePath(1, 1, listOf(LatLngPoint(10.7700, 106.6900), LatLngPoint(10.7720, 106.6950))),
            RoutePath(1, 2, listOf(LatLngPoint(10.7720, 106.6950), LatLngPoint(10.7700, 106.6900))),
            RoutePath(2, 1, listOf(
                LatLngPoint(10.7700, 106.6900),
                LatLngPoint(10.7720, 106.6950),
                LatLngPoint(10.7750, 106.6950),
                LatLngPoint(10.7700, 106.6900)
            ))
        )

        val graph = builder.build("v1", "chk", listOf(r1, r2), listOf(v1Out, v1In, v2Loop), listOf(s1, s2, s3), links, paths)

        assertEquals(3, graph.variantsByKey.size)
        assertNotNull(graph.variantsByKey[RouteVariantKey(1, 1)])
        assertNotNull(graph.variantsByKey[RouteVariantKey(2, 1)])
        val loopPattern = graph.variantsByKey[RouteVariantKey(2, 1)]!!
        assertTrue(loopPattern.isApproximateTiming)
        assertEquals(4, loopPattern.stops.size)
        assertEquals(listOf(0, 3), loopPattern.indicesOfStop(1))
        assertTrue(loopPattern.segments.all { it.estimatedTravelSeconds >= 15 })
    }

    @Test
    fun filtersZeroAndOutOfRegionCoords_andInactiveStops_whilePreservingConDao() {
        val r = route(173, "173")
        val v = variant(173, 1, "173")
        val validConDao1 = stop(9501, 8.686167, 106.608715)
        val validConDao2 = stop(9502, 8.730273, 106.628312)
        val zeroCoord = stop(9901, 0.0, 0.0)
        val outOfBounds = stop(9902, 21.0285, 105.8542) // Hanoi
        val cancelledStop = stop(9903, 8.6900, 106.6150, status = "Đã hủy")
        val suspendedStop = stop(9904, 8.7000, 106.6200, status = "Tạm ngưng khai thác")

        val links = listOf(
            RouteStopLink(173, 1, 9501, 0),
            RouteStopLink(173, 1, 9901, 1),
            RouteStopLink(173, 1, 9903, 2),
            RouteStopLink(173, 1, 9904, 3),
            RouteStopLink(173, 1, 9502, 4)
        )

        val graph = builder.build(
            "v1", "chk",
            listOf(r), listOf(v),
            listOf(validConDao1, validConDao2, zeroCoord, outOfBounds, cancelledStop, suspendedStop),
            links,
            emptyList()
        )

        assertEquals(2, graph.stopsById.size)
        assertTrue(9501 in graph.stopsById && 9502 in graph.stopsById)
        assertFalse(9901 in graph.stopsById || 9902 in graph.stopsById || 9903 in graph.stopsById || 9904 in graph.stopsById)
        assertEquals(4, graph.stats.rejectedStopsCount)
        assertTrue(graph.validationIssues.any { it.code == "INVALID_STOP_COORDS" })
        assertTrue(graph.validationIssues.any { it.code == "INACTIVE_STOP" })
    }

    @Test
    fun rejectsInvalidSequences_andBlocksWaterwayTransfers_andHandlesDisconnectedComponents() {
        val r1 = route(1, "01")
        val r2 = route(2, "02")
        val rBroken = route(3, "03")
        val v1 = variant(1, 1, "01")
        val v2 = variant(2, 1, "02")
        val vBroken = variant(3, 1, "03")

        // Route 1 south of Kenh Te East (stop 1 -> stop 2)
        // Route 2 north of Kenh Te East (stop 3 -> stop 4), with stop 3 only 167m from stop 2 across Kenh Te water!
        // Route 3 disconnected island (only 1 valid stop after negative orderIndex filtered)
        val s1 = stop(1, 10.7480, 106.7090, accessible = true)
        val s2 = stop(2, 10.75174, 106.70905, accessible = true)
        val s3 = stop(3, 10.75324, 106.70901, accessible = false)
        val s4 = stop(4, 10.7580, 106.7090, accessible = true)
        // Nearby walkable same-side stop 150m from stop 1 serving Route 2 as well (reachable transfer!)
        val s5 = stop(5, 10.7492, 106.7090, accessible = true)

        val links = listOf(
            RouteStopLink(1, 1, 1, 0),
            RouteStopLink(1, 1, 2, 1),
            RouteStopLink(2, 1, 3, 0),
            RouteStopLink(2, 1, 4, 1),
            RouteStopLink(2, 1, 5, 2),
            RouteStopLink(3, 1, 1, -1), // negative orderIndex
            RouteStopLink(3, 1, 4, 0)   // only 1 valid stop left -> variant rejected
        )

        val graph = builder.build(
            "v1", "chk",
            listOf(r1, r2, rBroken),
            listOf(v1, v2, vBroken),
            listOf(s1, s2, s3, s4, s5),
            links,
            emptyList()
        )

        assertEquals(2, graph.variantsByKey.size)
        assertEquals(1, graph.stats.rejectedVariantsCount)
        assertTrue(graph.stats.blockedByBarrierCount > 0)

        // Transfer from s2 to s3 (across Kenh Te East) must NOT exist
        val fromS2 = graph.transfersFromStop[2].orEmpty()
        assertTrue(fromS2.none { it.toStopId == 3 })

        // Transfer from s1 to s5 (133m same side, introduces Route 2) MUST exist
        val fromS1 = graph.transfersFromStop[1].orEmpty()
        assertTrue(fromS1.any { it.toStopId == 5 })
    }
}
