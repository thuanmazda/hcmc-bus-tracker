package com.hcmcbustracker.core.routing

import com.hcmcbustracker.core.database.repository.BusRepository
import com.hcmcbustracker.core.database.repository.RouteStopLink
import com.hcmcbustracker.core.database.seed.StaticSeedDataset
import com.hcmcbustracker.core.model.ActiveFleetRegistry
import com.hcmcbustracker.core.model.BusStop
import com.hcmcbustracker.core.model.LatLngPoint
import com.hcmcbustracker.core.model.NetworkResult
import com.hcmcbustracker.core.model.Route
import com.hcmcbustracker.core.model.RoutePath
import com.hcmcbustracker.core.model.RouteVariant
import com.hcmcbustracker.core.routing.engine.JourneyPlannerEngine
import com.hcmcbustracker.core.routing.eta.JourneyLiveEtaEnricher
import com.hcmcbustracker.core.routing.eta.StopArrivalEstimator
import com.hcmcbustracker.core.routing.eta.WaitingTimeResolver
import com.hcmcbustracker.core.routing.graph.TransitGraphBuilder
import com.hcmcbustracker.core.routing.model.EtaConfidence
import com.hcmcbustracker.core.routing.model.JourneyLocation
import com.hcmcbustracker.core.routing.model.JourneySearchConstraints
import com.hcmcbustracker.core.routing.model.TransitGraph
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.zip.GZIPInputStream

class PerformanceIntegrationBenchmarkTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Before
    fun setUp() {
        ActiveFleetRegistry.clear()
    }

    @After
    fun tearDown() {
        ActiveFleetRegistry.clear()
    }

    private fun loadSeedDataset(): StaticSeedDataset {
        val assetFile = listOf(
            File("../core-database/src/main/assets/ebms_static_dataset.json.gz"),
            File("core-database/src/main/assets/ebms_static_dataset.json.gz")
        ).firstOrNull { it.exists() }
        assertNotNull("Bundled ebms_static_dataset.json.gz must exist", assetFile)

        val seedText = assetFile!!.inputStream().use { raw ->
            GZIPInputStream(raw).bufferedReader(Charsets.UTF_8).readText()
        }
        return json.decodeFromString<StaticSeedDataset>(seedText)
    }

    private fun buildRealGraph(seed: StaticSeedDataset): TransitGraph {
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
            datasetChecksum = "bench-${seed.datasetVersion}",
            routes = routes,
            variants = variants,
            stops = stops,
            routeStopLinks = links,
            paths = paths
        )
    }

    @Test
    fun benchmarkRealHcmcGraphBuild_8RaptorScenarios_andLiveEtaOfflineFallback() = runTest {
        val seed = loadSeedDataset()

        val rt = Runtime.getRuntime()
        System.gc()
        val heapBeforeBytes = rt.totalMemory() - rt.freeMemory()
        val graph = buildRealGraph(seed)
        val heapAfterBytes = rt.totalMemory() - rt.freeMemory()
        val heapDeltaMb = (heapAfterBytes - heapBeforeBytes).coerceAtLeast(0L) / (1024.0 * 1024.0)

        val stats = graph.stats
        println(
            String.format(
                "PHASE7_GRAPH_BENCHMARK: version=%s buildMs=%d usableStops=%d variants=%d segments=%d transfers=%d barrierBlocked=%d approxHeapDeltaMb=%.2f",
                stats.datasetVersion,
                stats.buildDurationMs,
                stats.usableStopsCount,
                stats.activeVariantsCount,
                stats.totalSegmentEdges,
                stats.totalTransferEdges,
                stats.blockedByBarrierCount,
                heapDeltaMb
            )
        )
        assertTrue("Graph build (${stats.buildDurationMs} ms) must be < 5000 ms", stats.buildDurationMs < 5_000L)

        val engine = JourneyPlannerEngine()
        val noonMillis = ZonedDateTime.of(2026, 11, 26, 12, 0, 0, 0, ZoneId.of("Asia/Ho_Chi_Minh"))
            .toInstant().toEpochMilli()
        val nightMillis = ZonedDateTime.of(2026, 11, 26, 2, 0, 0, 0, ZoneId.of("Asia/Ho_Chi_Minh"))
            .toInstant().toEpochMilli()

        data class Scenario(
            val name: String,
            val origin: JourneyLocation,
            val dest: JourneyLocation,
            val constraints: JourneySearchConstraints,
            val expectAtLeastOne: Boolean
        )

        val scenarios = listOf(
            Scenario(
                "1_BenThanh_to_ChoLon",
                JourneyLocation.MapPoint(10.7725, 106.6980, "Bến Thành"),
                JourneyLocation.MapPoint(10.7505, 106.6525, "Chợ Lớn"),
                JourneySearchConstraints(departureTimeMillis = noonMillis, maxTransfers = 2, maxResults = 8),
                expectAtLeastOne = true
            ),
            Scenario(
                "2_BenThanh_to_TanSonNhat",
                JourneyLocation.MapPoint(10.7725, 106.6980, "Bến Thành"),
                JourneyLocation.MapPoint(10.8156, 106.6638, "Tân Sơn Nhất"),
                JourneySearchConstraints(departureTimeMillis = noonMillis, maxTransfers = 2, maxResults = 8),
                expectAtLeastOne = true
            ),
            Scenario(
                "3_BenThanh_to_DHQG_ThuDuc",
                JourneyLocation.MapPoint(10.7725, 106.6980, "Bến Thành"),
                JourneyLocation.MapPoint(10.8700, 106.8030, "ĐHQG Thủ Đức"),
                JourneySearchConstraints(departureTimeMillis = noonMillis, maxTransfers = 2, maxResults = 8),
                expectAtLeastOne = true
            ),
            Scenario(
                "4_ChoLon_to_BXMienDongMoi",
                JourneyLocation.MapPoint(10.7505, 106.6525, "Chợ Lớn"),
                JourneyLocation.MapPoint(10.8794, 106.8140, "BX Miền Đông Mới"),
                JourneySearchConstraints(departureTimeMillis = noonMillis, maxTransfers = 2, maxResults = 8),
                expectAtLeastOne = true
            ),
            Scenario(
                "5_BXMienTay_to_HangXanh",
                JourneyLocation.MapPoint(10.7410, 106.6194, "BX Miền Tây"),
                JourneyLocation.MapPoint(10.8012, 106.7115, "Hàng Xanh"),
                JourneySearchConstraints(departureTimeMillis = noonMillis, maxTransfers = 2, maxResults = 8),
                expectAtLeastOne = true
            ),
            Scenario(
                "6_ChoLon_to_TanSonNhat",
                JourneyLocation.MapPoint(10.7505, 106.6525, "Chợ Lớn"),
                JourneyLocation.MapPoint(10.8156, 106.6638, "Tân Sơn Nhất"),
                JourneySearchConstraints(departureTimeMillis = noonMillis, maxTransfers = 2, maxResults = 8),
                expectAtLeastOne = true
            ),
            Scenario(
                "7_OffHours_02AM_BenThanh_to_ChoLon",
                JourneyLocation.MapPoint(10.7725, 106.6980, "Bến Thành"),
                JourneyLocation.MapPoint(10.7505, 106.6525, "Chợ Lớn"),
                JourneySearchConstraints(departureTimeMillis = nightMillis, maxTransfers = 2, maxResults = 8),
                expectAtLeastOne = false
            ),
            Scenario(
                "8_AccessibleOnly_BenThanh_to_ChoLon",
                JourneyLocation.MapPoint(10.7725, 106.6980, "Bến Thành"),
                JourneyLocation.MapPoint(10.7505, 106.6525, "Chợ Lớn"),
                JourneySearchConstraints(
                    departureTimeMillis = noonMillis,
                    maxTransfers = 2,
                    maxResults = 8,
                    requireAccessibleStops = true
                ),
                expectAtLeastOne = true
            )
        )

        val latencies = ArrayList<Long>(scenarios.size)
        var sampleItineraryForEta = scenarios.first().let { null as com.hcmcbustracker.core.routing.model.JourneyItinerary? }

        for (sc in scenarios) {
            val res = engine.findItineraries(graph, sc.origin, sc.dest, sc.constraints)
            latencies.add(res.searchDurationMs)
            val best = res.itineraries.firstOrNull()
            if (sampleItineraryForEta == null && best != null) {
                sampleItineraryForEta = best
            }

            println(
                "PHASE7_OD_BENCHMARK[${sc.name}]: latencyMs=${res.searchDurationMs} " +
                    "returned=${res.itineraries.size} totalFeasible=${res.totalFeasibleFound} " +
                    "best=${best?.busRouteNos} durationMin=${best?.totalDurationSeconds?.div(60)} " +
                    "transfers=${best?.transferCount} walkM=${best?.totalWalkDistanceMeters?.toInt()}"
            )

            assertTrue("${sc.name} latency (${res.searchDurationMs} ms) must be < 600 ms", res.searchDurationMs < 600L)
            if (sc.expectAtLeastOne) {
                assertTrue("${sc.name} expected >= 1 itinerary", res.itineraries.isNotEmpty())
            }

            // Ensure no duplicate patterns and strict additive duration invariant
            val patterns = res.itineraries.map { it.routePatternSignature }
            assertEquals(patterns.size, patterns.toSet().size)
            for (itin in res.itineraries) {
                val sum = itin.accessWalkSeconds + itin.initialWaitSeconds + itin.totalBusRideSeconds +
                    itin.totalTransferWalkSeconds + itin.totalTransferWaitSeconds + itin.egressWalkSeconds
                assertEquals(sum, itin.totalDurationSeconds)
            }
        }

        val sortedLat = latencies.sorted()
        val p50 = sortedLat[sortedLat.size / 2]
        val maxLat = sortedLat.last()
        println("PHASE7_RAPTOR_SUMMARY: scenarios=${scenarios.size} p50Ms=$p50 maxMs=$maxLat")

        // Offline Live-ETA Enricher benchmark & graceful fallback check
        val targetItin = sampleItineraryForEta
        assertNotNull("Need sample itinerary for ETA enricher benchmark", targetItin)
        val offlineRepo = mockk<BusRepository>(relaxed = true)
        coEvery { offlineRepo.fetchRealtimePrediction(any()) } returns NetworkResult.Error("Offline")
        coEvery { offlineRepo.getCachedOrFetchTimetables(any(), any()) } returns NetworkResult.Error("Offline")

        val enricher = JourneyLiveEtaEnricher(offlineRepo, StopArrivalEstimator(), WaitingTimeResolver())
        val t0 = System.nanoTime()
        val enrichedOffline = enricher.enrichItinerary(
            graph = graph,
            itinerary = targetItin!!,
            nowMillis = noonMillis,
            fetchTimetableFallback = true
        )
        val etaElapsedMs = (System.nanoTime() - t0) / 1_000_000.0
        println(
            String.format(
                "PHASE7_ETA_OFFLINE_BENCHMARK: elapsedMs=%.2f confidence=%s durationMin=%d",
                etaElapsedMs,
                enrichedOffline.overallConfidence.name,
                enrichedOffline.totalDurationSeconds / 60
            )
        )
        assertTrue(
            "Offline ETA fallback confidence must not claim LIVE_VEHICLE",
            enrichedOffline.overallConfidence != EtaConfidence.LIVE_VEHICLE
        )
        assertTrue("Offline ETA enrichment CPU overhead (${etaElapsedMs}ms) must stay fast (<200ms)", etaElapsedMs < 200.0)
    }
}
