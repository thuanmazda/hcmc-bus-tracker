package com.hcmcbustracker.core.routing

import com.hcmcbustracker.core.database.repository.RouteStopLink
import com.hcmcbustracker.core.database.seed.StaticSeedDataset
import com.hcmcbustracker.core.model.BusStop
import com.hcmcbustracker.core.model.LatLngPoint
import com.hcmcbustracker.core.model.Route
import com.hcmcbustracker.core.model.RoutePath
import com.hcmcbustracker.core.model.RouteVariant
import com.hcmcbustracker.core.routing.engine.JourneyPlannerEngine
import com.hcmcbustracker.core.routing.graph.TransitGraphBuilder
import com.hcmcbustracker.core.routing.model.JourneyLocation
import com.hcmcbustracker.core.routing.model.JourneySearchConstraints
import com.hcmcbustracker.core.routing.model.TransitGraph
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.zip.GZIPInputStream

class RealHcmcDatasetRoutingTest {

    private val json = Json { ignoreUnknownKeys = true }

    private fun loadRealHcmcGraph(): TransitGraph {
        val assetFile = listOf(
            File("../core-database/src/main/assets/ebms_static_dataset.json.gz"),
            File("core-database/src/main/assets/ebms_static_dataset.json.gz")
        ).firstOrNull { it.exists() }
        assertNotNull("Bundled ebms_static_dataset.json.gz must exist", assetFile)

        val seedText = assetFile!!.inputStream().use { raw ->
            GZIPInputStream(raw).bufferedReader(Charsets.UTF_8).readText()
        }
        val seed = json.decodeFromString<StaticSeedDataset>(seedText)

        val routes = seed.routes.map {
            Route(
                id = it.id, routeNo = it.routeNo, name = it.name, color = it.color,
                type = it.type, distanceMeters = it.distanceMeters, headway = it.headway,
                operationTime = it.operationTime, orgs = it.orgs, tickets = it.tickets,
                outBoundDesc = it.outBoundDesc, inBoundDesc = it.inBoundDesc, totalTrips = it.totalTrips
            )
        }
        val variants = seed.variants.map {
            RouteVariant(
                id = it.id, routeId = it.routeId, name = it.name, shortName = it.shortName,
                routeNo = it.routeNo, startStop = it.startStop, endStop = it.endStop,
                distanceMeters = it.distanceMeters, isOutbound = it.isOutbound,
                runningTimeMinutes = it.runningTimeMinutes
            )
        }
        val stops = seed.stops.map {
            BusStop(
                id = it.id, code = it.code, name = it.name, stopType = it.stopType,
                zone = it.zone, ward = it.ward, addressNo = it.addressNo, street = it.street,
                supportDisability = it.supportDisability, status = it.status,
                lat = it.lat, lng = it.lng, searchKeywords = it.searchKeywords, routes = it.routes
            )
        }
        val links = seed.crossRefs.map {
            RouteStopLink(routeId = it.routeId, varId = it.varId, stopId = it.stopId, orderIndex = it.orderIndex)
        }
        val paths = seed.paths.map { p ->
            RoutePath(
                routeId = p.routeId,
                varId = p.varId,
                points = p.lats.zip(p.lngs).map { (la, ln) -> LatLngPoint(la, ln) }
            )
        }

        return TransitGraphBuilder().build(
            datasetVersion = seed.datasetVersion,
            datasetChecksum = "real-asset-test",
            routes = routes,
            variants = variants,
            stops = stops,
            routeStopLinks = links,
            paths = paths
        )
    }

    @Test
    fun realHcmcDataset_buildsValidTransitGraph_andFindsRealRoutesWithinLatencyBudget() = runTest {
        val graph = loadRealHcmcGraph()
        val s = graph.stats
        println(
            "REAL_HCMC_GRAPH_BENCHMARK: version=${s.datasetVersion} routes=${s.activeVariantsCount}/${s.totalInputRoutes} " +
                "usableStops=${s.usableStopsCount} rejectedStops=${s.rejectedStopsCount} " +
                "segments=${s.totalSegmentEdges} transfers=${s.totalTransferEdges} " +
                "barrierBlocked=${s.blockedByBarrierCount} approxVariants=${s.approximateTimingVariantsCount} " +
                "buildMs=${s.buildDurationMs}"
        )

        assertEquals(181, graph.routesById.size)
        // 337 of 338 variants are routable; DL04 (routeId=386, varId=1) has only 1 stop in EBMS and is cleanly rejected
        assertEquals(337, graph.variantsByKey.size)
        assertEquals(1, graph.stats.rejectedVariantsCount)
        assertTrue(s.usableStopsCount >= 5800)
        assertTrue(s.totalTransferEdges > 1000)
        assertTrue(s.blockedByBarrierCount > 0)
        assertTrue("Graph build (${s.buildDurationMs} ms) should stay well under 10s", s.buildDurationMs < 10_000L)

        val engine = JourneyPlannerEngine()
        val noonMillis = ZonedDateTime.of(2026, 11, 26, 12, 0, 0, 0, ZoneId.of("Asia/Ho_Chi_Minh"))
            .toInstant().toEpochMilli()

        val odPairs = listOf(
            Triple("BenThanh_to_ChoLon", JourneyLocation.MapPoint(10.7725, 106.6980, "Bến Thành"), JourneyLocation.MapPoint(10.7511, 106.6505, "Chợ Lớn")),
            Triple("BenThanh_to_TanSonNhat", JourneyLocation.MapPoint(10.7725, 106.6980, "Bến Thành"), JourneyLocation.MapPoint(10.8156, 106.6638, "Sân bay Tân Sơn Nhất")),
            Triple("BenThanh_to_DHQG_ThuDuc", JourneyLocation.MapPoint(10.7725, 106.6980, "Bến Thành"), JourneyLocation.MapPoint(10.8700, 106.8030, "ĐHQG Thủ Đức")),
            Triple("ChoLon_to_BX_MienDongMoi", JourneyLocation.MapPoint(10.7511, 106.6505, "Chợ Lớn"), JourneyLocation.MapPoint(10.8794, 106.8141, "BX Miền Đông Mới"))
        )

        for ((label, origin, dest) in odPairs) {
            val res = engine.findItineraries(
                graph = graph,
                origin = origin,
                destination = dest,
                constraints = JourneySearchConstraints(
                    departureTimeMillis = noonMillis,
                    maxTransfers = 2,
                    maxResults = 8
                )
            )
            val best = res.itineraries.firstOrNull()
            println(
                "REAL_HCMC_ROUTE_BENCHMARK[$label]: returned=${res.itineraries.size} totalFeasible=${res.totalFeasibleFound} " +
                    "latencyMs=${res.searchDurationMs} bestRoutes=${best?.busRouteNos} " +
                    "transfers=${best?.transferCount} durationMin=${best?.totalDurationSeconds?.div(60)} " +
                    "walkM=${best?.totalWalkDistanceMeters?.toInt()}"
            )

            assertTrue("$label must find at least 1 valid itinerary", res.itineraries.isNotEmpty())
            assertTrue("$label query latency (${res.searchDurationMs} ms) must be < 500 ms", res.searchDurationMs < 500L)
            for (it in res.itineraries) {
                assertEquals(
                    it.accessWalkSeconds + it.initialWaitSeconds + it.totalBusRideSeconds +
                        it.totalTransferWalkSeconds + it.totalTransferWaitSeconds + it.egressWalkSeconds,
                    it.totalDurationSeconds
                )
                assertTrue(it.busLegs.isNotEmpty())
                for (leg in it.busLegs) {
                    assertTrue("Bus leg polyline must have >=2 points", leg.polylinePoints.size >= 2)
                }
            }
        }
    }
}
