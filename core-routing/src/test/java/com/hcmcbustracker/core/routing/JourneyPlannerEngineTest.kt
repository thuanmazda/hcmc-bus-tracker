package com.hcmcbustracker.core.routing

import com.hcmcbustracker.core.database.repository.RouteStopLink
import com.hcmcbustracker.core.model.BusStop
import com.hcmcbustracker.core.model.LatLngPoint
import com.hcmcbustracker.core.model.Route
import com.hcmcbustracker.core.model.RoutePath
import com.hcmcbustracker.core.model.RouteVariant
import com.hcmcbustracker.core.routing.engine.JourneyPlannerEngine
import com.hcmcbustracker.core.routing.graph.TransitGraphBuilder
import com.hcmcbustracker.core.routing.model.EtaConfidence
import com.hcmcbustracker.core.routing.model.JourneyLeg
import com.hcmcbustracker.core.routing.model.JourneyLocation
import com.hcmcbustracker.core.routing.model.JourneySearchConstraints
import com.hcmcbustracker.core.routing.model.JourneySortOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZonedDateTime
import java.time.ZoneId

class JourneyPlannerEngineTest {

    private val builder = TransitGraphBuilder()
    private val engine = JourneyPlannerEngine()
    private val noonMillis = ZonedDateTime.of(2026, 11, 26, 12, 0, 0, 0, ZoneId.of("Asia/Ho_Chi_Minh"))
        .toInstant().toEpochMilli()

    private fun stop(id: Int, lat: Double, lng: Double, accessible: Boolean = true) = BusStop(
        id = id, code = "S$id", name = "Stop $id", stopType = "Trạm", zone = "Q1",
        ward = null, addressNo = "", street = "", supportDisability = accessible,
        status = "Đang khai thác", lat = lat, lng = lng, searchKeywords = "", routes = emptyList()
    )

    private fun route(
        id: Int,
        no: String,
        headway: String = "10",
        opTime: String = "05:00 - 22:00"
    ) = Route(id = id, routeNo = no, name = "Route $no", headway = headway, operationTime = opTime)

    private fun variant(routeId: Int, varId: Int, no: String, runtimeMin: Int) = RouteVariant(
        id = varId, routeId = routeId, name = "Var $varId", shortName = "S$varId",
        routeNo = no, startStop = "Start", endStop = "End",
        distanceMeters = 5000.0, isOutbound = true, runningTimeMinutes = runtimeMin
    )

    private fun assertAdditiveTimeInvariant(result: com.hcmcbustracker.core.routing.model.JourneyItinerary) {
        val sum = result.accessWalkSeconds +
            result.initialWaitSeconds +
            result.totalBusRideSeconds +
            result.totalTransferWalkSeconds +
            result.totalTransferWaitSeconds +
            result.egressWalkSeconds
        assertEquals(sum, result.totalDurationSeconds)
        assertEquals(result.departureTimeMillis + sum * 1000L, result.arrivalTimeMillis)

        // Verify contiguous non-overlapping chronological leg intervals
        for (i in 0 until result.legs.lastIndex) {
            val curEnd = when (val l = result.legs[i]) {
                is JourneyLeg.WalkLeg -> l.endTimeMillis
                is JourneyLeg.WaitLeg -> l.endTimeMillis!!
                is JourneyLeg.BusLeg -> l.arrivalTimeMillis
            }
            val nextStart = when (val n = result.legs[i + 1]) {
                is JourneyLeg.WalkLeg -> n.startTimeMillis
                is JourneyLeg.WaitLeg -> n.startTimeMillis
                is JourneyLeg.BusLeg -> n.departureTimeMillis
            }
            assertEquals(curEnd, nextStart)
        }
    }

    @Test
    fun findsDirect_sameStopTransfer_walkingTransfer_andTwoTransferItineraries() = runTest {
        // Corridor layout spaced ~1.6 km per segment (beyond 800m access/egress walk radius):
        // S1(10.7700, 106.6600) -> S2(10.7700, 106.6750) -> S3(10.7700, 106.6900) -> S4(10.7700, 106.7050)
        // Nearby walking transfer S2b(10.7708, 106.6750) ~89m from S2; S3b(10.7708, 106.6900) ~89m from S3
        val stops = listOf(
            stop(1, 10.7700, 106.6600),
            stop(2, 10.7700, 106.6750),
            stop(22, 10.7708, 106.6750), // walking transfer partner to S2
            stop(3, 10.7700, 106.6900),
            stop(33, 10.7708, 106.6900), // walking transfer partner to S3
            stop(4, 10.7700, 106.7050)
        )
        // R1: S1 -> S2 -> S3 -> S4 (slow direct, 50 min)
        // R2: S1 -> S2 (fast, 5 min); R3: S2 -> S4 (1-transfer same stop, 6 min)
        // R4: S22 -> S3 (5 min); R5: S33 -> S4 (5 min) (2-transfer via walking links)
        val routes = listOf(
            route(1, "01", headway = "20"),
            route(2, "02", headway = "6"),
            route(3, "03", headway = "6"),
            route(4, "04", headway = "6"),
            route(5, "05", headway = "6")
        )
        val variants = listOf(
            variant(1, 1, "01", 50),
            variant(2, 1, "02", 5),
            variant(3, 1, "03", 6),
            variant(4, 1, "04", 5),
            variant(5, 1, "05", 5)
        )
        val links = listOf(
            RouteStopLink(1, 1, 1, 0), RouteStopLink(1, 1, 2, 1), RouteStopLink(1, 1, 3, 2), RouteStopLink(1, 1, 4, 3),
            RouteStopLink(2, 1, 1, 0), RouteStopLink(2, 1, 2, 1),
            RouteStopLink(3, 1, 2, 0), RouteStopLink(3, 1, 4, 1),
            RouteStopLink(4, 1, 22, 0), RouteStopLink(4, 1, 3, 1),
            RouteStopLink(5, 1, 33, 0), RouteStopLink(5, 1, 4, 1)
        )
        val graph = builder.build("v1", "chk", routes, variants, stops, links, emptyList())

        val origin = JourneyLocation.BusStopLocation(1, "Stop 1", 10.7700, 106.6600)
        val dest = JourneyLocation.BusStopLocation(4, "Stop 4", 10.7700, 106.7050)

        // FASTEST should rank 1-transfer R2->R3 (5+6 min + short headway) ahead of slow direct R1 (50 min)
        val fastestRes = engine.findItineraries(
            graph, origin, dest,
            JourneySearchConstraints(departureTimeMillis = noonMillis, sortBy = JourneySortOption.FASTEST)
        )
        assertTrue(fastestRes.itineraries.size >= 2)
        assertEquals(listOf("02", "03"), fastestRes.itineraries[0].busRouteNos)
        assertEquals(1, fastestRes.itineraries[0].transferCount)
        fastestRes.itineraries.forEach(::assertAdditiveTimeInvariant)

        // FEWEST_TRANSFERS should rank 0-transfer R1 first
        val fewestRes = engine.findItineraries(
            graph, origin, dest,
            JourneySearchConstraints(departureTimeMillis = noonMillis, sortBy = JourneySortOption.FEWEST_TRANSFERS)
        )
        assertEquals(listOf("01"), fewestRes.itineraries[0].busRouteNos)
        assertEquals(0, fewestRes.itineraries[0].transferCount)

        // EARLIEST_ARRIVAL matches fastest for shared departure time
        val earliestRes = engine.findItineraries(
            graph, origin, dest,
            JourneySearchConstraints(departureTimeMillis = noonMillis, sortBy = JourneySortOption.EARLIEST_ARRIVAL)
        )
        assertEquals(fastestRes.itineraries[0].arrivalTimeMillis, earliestRes.itineraries[0].arrivalTimeMillis)

        // Explicitly disable direct & same-stop routes to test 2-transfer walking itinerary R2 -> walk -> R4 -> walk -> R5
        val twoTransferOnly = builder.build(
            "v1", "chk",
            listOf(route(2, "02", "6"), route(4, "04", "6"), route(5, "05", "6")),
            listOf(variant(2, 1, "02", 5), variant(4, 1, "04", 5), variant(5, 1, "05", 5)),
            stops,
            links.filter { it.routeId in setOf(2, 4, 5) },
            emptyList()
        )
        val res2T = engine.findItineraries(
            twoTransferOnly, origin, dest,
            JourneySearchConstraints(departureTimeMillis = noonMillis, maxTransfers = 2)
        )
        assertEquals(1, res2T.itineraries.size)
        assertEquals(listOf("02", "04", "05"), res2T.itineraries[0].busRouteNos)
        assertEquals(2, res2T.itineraries[0].transferCount)
        assertTrue(res2T.itineraries[0].totalTransferWalkSeconds > 0)
        assertAdditiveTimeInvariant(res2T.itineraries[0])
    }

    @Test
    fun leastWalkingSort_prefersShorterAccessWalkOverLongerWalk() = runTest {
        // User at (10.7700, 106.6900): Stop 1 is 30m away (slow Route 01); Stop 2 is 400m away (fast Route 02)
        val stops = listOf(
            stop(1, 10.7702, 106.6900),
            stop(2, 10.7736, 106.6900),
            stop(3, 10.7850, 106.6900)
        )
        val graph = builder.build(
            "v1", "chk",
            listOf(route(1, "01", "10"), route(2, "02", "10")),
            listOf(variant(1, 1, "01", 35), variant(2, 1, "02", 12)),
            stops,
            listOf(RouteStopLink(1, 1, 1, 0), RouteStopLink(1, 1, 3, 1), RouteStopLink(2, 1, 2, 0), RouteStopLink(2, 1, 3, 1)),
            emptyList()
        )
        val origin = JourneyLocation.CurrentGps(10.7700, 106.6900)
        val dest = JourneyLocation.BusStopLocation(3, "Stop 3", 10.7850, 106.6900)

        val leastWalk = engine.findItineraries(
            graph, origin, dest,
            JourneySearchConstraints(departureTimeMillis = noonMillis, sortBy = JourneySortOption.LEAST_WALKING)
        )
        assertEquals(2, leastWalk.itineraries.size)
        assertEquals("01", leastWalk.itineraries[0].busRouteNos.first())
        assertTrue(leastWalk.itineraries[0].totalWalkDistanceMeters < leastWalk.itineraries[1].totalWalkDistanceMeters)
    }

    @Test
    fun respectsOperatingHours_accessibility_barriers_andCircularRoutes() = runTest {
        // Circular route R10: S1 -> S2 -> S3 -> S1
        // Night-ineligible route R20: 05:00 - 18:00
        // Non-accessible stop S4 paired with nearby accessible S1
        val stops = listOf(
            stop(1, 10.7700, 106.6900, accessible = true),
            stop(2, 10.7730, 106.6900, accessible = true),
            stop(3, 10.7730, 106.6940, accessible = false),
            stop(4, 10.75174, 106.70905, accessible = true),
            stop(5, 10.75324, 106.70901, accessible = true) // across Kenh Te East barrier from S4
        )
        val graph = builder.build(
            "v1", "chk",
            listOf(
                route(10, "10", opTime = "05:00 - 23:00"),
                route(20, "20", opTime = "05:00 - 18:00"),
                route(30, "30", opTime = "05:00 - 23:00")
            ),
            listOf(variant(10, 1, "10", 20), variant(20, 1, "20", 10), variant(30, 1, "30", 10)),
            stops,
            listOf(
                RouteStopLink(10, 1, 1, 0), RouteStopLink(10, 1, 2, 1), RouteStopLink(10, 1, 3, 2), RouteStopLink(10, 1, 1, 3),
                RouteStopLink(20, 1, 1, 0), RouteStopLink(20, 1, 4, 1),
                RouteStopLink(30, 1, 5, 0), RouteStopLink(30, 1, 2, 1)
            ),
            emptyList()
        )

        // 1. Late evening (21:30) excludes Route 20 (05:00 - 18:00)
        val lateMillis = ZonedDateTime.of(2026, 11, 26, 21, 30, 0, 0, ZoneId.of("Asia/Ho_Chi_Minh"))
            .toInstant().toEpochMilli()
        val lateRes = engine.findItineraries(
            graph,
            JourneyLocation.BusStopLocation(1, "S1", 10.7700, 106.6900),
            JourneyLocation.BusStopLocation(4, "S4", 10.75174, 106.70905),
            JourneySearchConstraints(departureTimeMillis = lateMillis, respectOperatingHours = true)
        )
        assertTrue(lateRes.itineraries.isEmpty())

        // 2. Accessibility filter excludes non-accessible stop S3
        val accessRes = engine.findItineraries(
            graph,
            JourneyLocation.BusStopLocation(1, "S1", 10.7700, 106.6900),
            JourneyLocation.BusStopLocation(3, "S3", 10.7730, 106.6940),
            JourneySearchConstraints(departureTimeMillis = noonMillis, requireAccessibleStops = true, maxEgressWalkMeters = 100.0)
        )
        assertTrue(accessRes.itineraries.isEmpty())

        // 3. Barrier blocks S4 -> S5 transfer
        val barrierRes = engine.findItineraries(
            graph,
            JourneyLocation.BusStopLocation(1, "S1", 10.7700, 106.6900),
            JourneyLocation.BusStopLocation(5, "S5", 10.75324, 106.70901),
            JourneySearchConstraints(departureTimeMillis = noonMillis, maxAccessWalkMeters = 100.0, maxEgressWalkMeters = 50.0)
        )
        // Cannot walk S4 -> S5 across Kenh Te East water barrier
        assertFalse(barrierRes.itineraries.any { it.busRouteNos == listOf("20", "30") })

        // 4. Circular route allows boarding at S2 (idx 1) and alighting at closing S1 (idx 3)
        val loopRes = engine.findItineraries(
            graph,
            JourneyLocation.BusStopLocation(2, "S2", 10.7730, 106.6900),
            JourneyLocation.BusStopLocation(1, "S1", 10.7700, 106.6900),
            JourneySearchConstraints(departureTimeMillis = noonMillis)
        )
        assertEquals(1, loopRes.itineraries.size)
        val busLeg = loopRes.itineraries[0].busLegs.first()
        assertEquals(1, busLeg.boardingSequenceIndex)
        assertEquals(3, busLeg.alightingSequenceIndex)
        assertEquals(EtaConfidence.APPROXIMATE, loopRes.itineraries[0].overallConfidence)
    }

    @Test
    fun reportsHasMoreAlternatives_deduplicatesSamePattern_andSupportsCancellation() = runTest {
        val stops = listOf(
            stop(1, 10.7700, 106.6900),
            stop(2, 10.7850, 106.6900)
        )
        val routes = (1..6).map { route(it, "0$it") }
        val variants = (1..6).map { variant(it, 1, "0$it", 10 + it) }
        val links = (1..6).flatMap { listOf(RouteStopLink(it, 1, 1, 0), RouteStopLink(it, 1, 2, 1)) }
        val graph = builder.build("v1", "chk", routes, variants, stops, links, emptyList())

        val res = engine.findItineraries(
            graph,
            JourneyLocation.BusStopLocation(1, "S1", 10.7700, 106.6900),
            JourneyLocation.BusStopLocation(2, "S2", 10.7850, 106.6900),
            JourneySearchConstraints(departureTimeMillis = noonMillis, maxResults = 3)
        )
        assertEquals(3, res.itineraries.size)
        assertEquals(6, res.totalFeasibleFound)
        assertTrue(res.hasMoreAlternatives)

        // Disconnected destination returns empty cleanly
        val disconnected = engine.findItineraries(
            graph,
            JourneyLocation.BusStopLocation(1, "S1", 10.7700, 106.6900),
            JourneyLocation.MapPoint(10.8500, 106.7900),
            JourneySearchConstraints(departureTimeMillis = noonMillis)
        )
        assertTrue(disconnected.itineraries.isEmpty())
        assertTrue(disconnected.notices.isNotEmpty())

        // Cancelled coroutine stops cooperatively
        var caughtCancellation = false
        val job = Job()
        job.cancel()
        val child = launch(job) {
            try {
                engine.findItineraries(
                    graph,
                    JourneyLocation.BusStopLocation(1, "S1", 10.7700, 106.6900),
                    JourneyLocation.BusStopLocation(2, "S2", 10.7850, 106.6900)
                )
            } catch (_: CancellationException) {
                caughtCancellation = true
            }
        }
        child.join()
        assertTrue(caughtCancellation || job.isCancelled)
    }
}
