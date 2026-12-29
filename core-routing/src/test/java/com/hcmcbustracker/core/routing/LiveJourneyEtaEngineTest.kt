package com.hcmcbustracker.core.routing

import com.hcmcbustracker.core.database.repository.BusRepository
import com.hcmcbustracker.core.database.repository.RouteStopLink
import com.hcmcbustracker.core.model.ActiveFleetRegistry
import com.hcmcbustracker.core.model.ArrivalVehicle
import com.hcmcbustracker.core.model.BusStop
import com.hcmcbustracker.core.model.NetworkResult
import com.hcmcbustracker.core.model.Prediction
import com.hcmcbustracker.core.model.Route
import com.hcmcbustracker.core.model.RouteVariant
import com.hcmcbustracker.core.model.RouteVehicleTelemetry
import com.hcmcbustracker.core.model.Timetable
import com.hcmcbustracker.core.model.Trip
import com.hcmcbustracker.core.routing.engine.JourneyPlannerEngine
import com.hcmcbustracker.core.routing.eta.DynamicJourneyMonitor
import com.hcmcbustracker.core.routing.eta.JourneyLiveEtaEnricher
import com.hcmcbustracker.core.routing.eta.LiveVehicleSpeedEstimator
import com.hcmcbustracker.core.routing.eta.StopArrivalEstimator
import com.hcmcbustracker.core.routing.eta.VehicleRejectionReason
import com.hcmcbustracker.core.routing.eta.WaitingTimeResolver
import com.hcmcbustracker.core.routing.graph.TransitGraphBuilder
import com.hcmcbustracker.core.routing.model.EtaConfidence
import com.hcmcbustracker.core.routing.model.JourneyLocation
import com.hcmcbustracker.core.routing.model.JourneySearchConstraints
import com.hcmcbustracker.core.routing.model.RouteVariantKey
import com.hcmcbustracker.core.routing.model.TransferRisk
import com.hcmcbustracker.core.routing.model.TransitGraph
import com.hcmcbustracker.core.routing.session.ActiveJourneySessionHolder
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

class LiveJourneyEtaEngineTest {

    private val vnZone = ZoneId.of("Asia/Ho_Chi_Minh")
    private val nowMillis = ZonedDateTime.of(2026, 11, 26, 12, 0, 0, 0, vnZone)
        .toInstant().toEpochMilli()

    private val speedEstimator = LiveVehicleSpeedEstimator()
    private val stopArrivalEstimator = StopArrivalEstimator(speedEstimator)
    private val waitingTimeResolver = WaitingTimeResolver()

    @Before
    fun setup() {
        ActiveFleetRegistry.clear()
    }

    @After
    fun teardown() {
        ActiveFleetRegistry.clear()
    }

    private fun isoAtAgeSeconds(ageSeconds: Long): String {
        val ts = Instant.ofEpochMilli(nowMillis - ageSeconds * 1000L)
        return DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(ts.atZone(vnZone))
    }

    private fun buildSampleGraph(): TransitGraph {
        val stops = listOf(
            BusStop(1, "S1", "Bến A", "Trạm", "Q1", null, "", "", true, "Đang khai thác", 10.7700, 106.6600, "", listOf("01")),
            BusStop(2, "S2", "Trạm B", "Trạm", "Q1", null, "", "", true, "Đang khai thác", 10.7700, 106.6750, "", listOf("01", "02")),
            BusStop(3, "S3", "Trạm C", "Trạm", "Q1", null, "", "", true, "Đang khai thác", 10.7700, 106.6900, "", listOf("01", "02")),
            BusStop(4, "S4", "Bến D", "Trạm", "Q1", null, "", "", true, "Đang khai thác", 10.7700, 106.7050, "", listOf("02", "03"))
        )
        val routes = listOf(
            Route(1, "01", "Tuyến 01", headway = "10 - 15", operationTime = "05:00 - 22:00"),
            Route(2, "02", "Tuyến 02", headway = "10 - 15", operationTime = "05:00 - 22:00"),
            Route(3, "03", "Tuyến 03", headway = "10", operationTime = "05:00 - 22:00")
        )
        val variants = listOf(
            RouteVariant(1, 1, "Lượt đi 01", "Chợ Lớn", "01", "Bến A", "Trạm C", 4500.0, true, 12),
            RouteVariant(2, 1, "Lượt về 01", "Bến A", "01", "Trạm C", "Bến A", 4500.0, false, 12),
            RouteVariant(1, 2, "Lượt đi 02", "Bến D", "02", "Trạm B", "Bến D", 4500.0, true, 10),
            RouteVariant(1, 3, "Lượt đi 03", "Bến D", "03", "Bến A", "Bến D", 6500.0, true, 30)
        )
        val links = listOf(
            RouteStopLink(1, 1, 1, 0),
            RouteStopLink(1, 1, 2, 1),
            RouteStopLink(1, 1, 3, 2),
            RouteStopLink(1, 2, 3, 0),
            RouteStopLink(1, 2, 2, 1),
            RouteStopLink(1, 2, 1, 2),
            RouteStopLink(2, 1, 2, 0),
            RouteStopLink(2, 1, 3, 1),
            RouteStopLink(2, 1, 4, 2),
            RouteStopLink(3, 1, 1, 0),
            RouteStopLink(3, 1, 4, 1)
        )
        return TransitGraphBuilder().build("v1", "chk", routes, variants, stops, links, emptyList())
    }

    private fun telemetry(
        routeId: Int = 1,
        varId: Int = 1,
        plate: String = "50E-111.11",
        checkpointStopId: Int = 2,
        rawDistanceMeters: Double = 1000.0,
        speedKmH: Double = 24.0,
        etaSeconds: Int = 150,
        ageSeconds: Long = 20L,
        statusCode: Int = 0
    ): RouteVehicleTelemetry {
        return RouteVehicleTelemetry(
            routeId = routeId,
            varId = varId,
            plateNumber = plate,
            formattedPlate = plate,
            checkpointStopId = checkpointStopId,
            checkpointStopName = "Trạm $checkpointStopId",
            rawDistanceMeters = rawDistanceMeters,
            speedKmH = speedKmH,
            etaSeconds = etaSeconds,
            gpsTimestampIso = isoAtAgeSeconds(ageSeconds),
            gpsTimestampMillis = nowMillis - ageSeconds * 1000L,
            requestStartedAtMillis = nowMillis - 200L,
            responseReceivedAtMillis = nowMillis,
            predictionReceivedAtMillis = nowMillis,
            statusCode = statusCode,
            predictionTargetStopId = checkpointStopId
        )
    }

    @Test
    fun scenario1_movingVehicle_freshGps_producesLiveVehicleEta() {
        val graph = buildSampleGraph()
        val variant = graph.variantsByKey[RouteVariantKey(1, 1)]!!
        val res = stopArrivalEstimator.estimateApproachingVehicles(
            variant = variant,
            targetStopId = 2,
            targetSequenceIndex = 1,
            vehicles = listOf(telemetry(checkpointStopId = 2, rawDistanceMeters = 1000.0, speedKmH = 24.0, etaSeconds = 160, ageSeconds = 20L)),
            nowMillis = nowMillis
        )
        val best = res.bestCatchableVehicle
        assertNotNull(best)
        assertEquals(EtaConfidence.LIVE_VEHICLE, best?.confidence)
        assertEquals(140, best?.estimatedArrivalSeconds) // direct ETA 160 - 20s age
        assertEquals("50E-111.11", best?.formattedPlate)
        assertTrue(best!!.usedDirectServerEta)
    }

    @Test
    fun scenario2_stationaryVehicle_doesNotDivideByZero_andMarksApproximateWithPenalty() {
        val graph = buildSampleGraph()
        val variant = graph.variantsByKey[RouteVariantKey(1, 1)]!!
        val res = stopArrivalEstimator.estimateApproachingVehicles(
            variant = variant,
            targetStopId = 2,
            targetSequenceIndex = 1,
            vehicles = listOf(telemetry(checkpointStopId = 2, rawDistanceMeters = 900.0, speedKmH = 0.0, etaSeconds = 0, ageSeconds = 20L)),
            nowMillis = nowMillis
        )
        val best = res.bestCatchableVehicle
        assertNotNull(best)
        assertTrue(best!!.speedEstimate.isStationary)
        assertTrue(best.speedEstimate.stationaryPenaltySeconds >= 30)
        assertEquals(EtaConfidence.APPROXIMATE, best.confidence)
        assertTrue(best.estimatedArrivalSeconds in 60..600)
    }

    @Test
    fun scenario3_delayedGps150s_lowersConfidenceToApproximate_andSuspendsProjectionBeyond120s() {
        val graph = buildSampleGraph()
        val variant = graph.variantsByKey[RouteVariantKey(1, 1)]!!
        // age = 150s is in 121..180s: must NOT project beyond 120s (unclampedProjection == 0) and must mark APPROXIMATE
        val res = stopArrivalEstimator.estimateApproachingVehicles(
            variant = variant,
            targetStopId = 2,
            targetSequenceIndex = 1,
            vehicles = listOf(telemetry(checkpointStopId = 2, rawDistanceMeters = 1000.0, speedKmH = 24.0, etaSeconds = 160, ageSeconds = 150L)),
            nowMillis = nowMillis
        )
        val best = res.bestCatchableVehicle
        assertNotNull(best)
        assertEquals(EtaConfidence.APPROXIMATE, best?.confidence)
        assertEquals(1000.0, best!!.distanceRemainingMeters, 1.0)
        assertTrue(!best.usedDirectServerEta)
    }

    @Test
    fun scenario4_staleGpsOver180s_isRejectedAndNeverPresentedAsLive() {
        val graph = buildSampleGraph()
        val variant = graph.variantsByKey[RouteVariantKey(1, 1)]!!
        val res = stopArrivalEstimator.estimateApproachingVehicles(
            variant = variant,
            targetStopId = 2,
            targetSequenceIndex = 1,
            vehicles = listOf(
                telemetry(plate = "50E-240S", ageSeconds = 240L),
                telemetry(plate = "50E-360S", ageSeconds = 360L)
            ),
            nowMillis = nowMillis
        )
        assertNull(res.bestCatchableVehicle)
        assertEquals(VehicleRejectionReason.STALE_GPS, res.rejectedVehicles["50E-240S"])
        assertEquals(VehicleRejectionReason.STALE_GPS, res.rejectedVehicles["50E-360S"])
    }

    @Test
    fun scenario5_vehicleAlreadyPassedStop_isRejected() {
        val graph = buildSampleGraph()
        val variant = graph.variantsByKey[RouteVariantKey(1, 1)]!!
        // Vehicle checkpoint is Stop 3 (downstream of Stop 2 by ~2100m), rawDistanceMeters = 100m -> bus is ~2000m PAST Stop 2!
        val res = stopArrivalEstimator.estimateApproachingVehicles(
            variant = variant,
            targetStopId = 2,
            targetSequenceIndex = 1,
            vehicles = listOf(
                telemetry(plate = "50E-PASSED", checkpointStopId = 3, rawDistanceMeters = 100.0, speedKmH = 20.0, ageSeconds = 15L)
            ),
            nowMillis = nowMillis
        )
        assertNull(res.bestCatchableVehicle)
        assertEquals(VehicleRejectionReason.ALREADY_PASSED_STOP, res.rejectedVehicles["50E-PASSED"])
    }

    @Test
    fun scenario6_wrongDirectionVariant_isRejected() {
        val graph = buildSampleGraph()
        val variant = graph.variantsByKey[RouteVariantKey(1, 1)]!! // Outbound varId=1
        val res = stopArrivalEstimator.estimateApproachingVehicles(
            variant = variant,
            targetStopId = 2,
            targetSequenceIndex = 1,
            vehicles = listOf(
                telemetry(routeId = 1, varId = 2, plate = "50E-WRONGDIR", checkpointStopId = 2, ageSeconds = 15L)
            ),
            nowMillis = nowMillis
        )
        assertNull(res.bestCatchableVehicle)
        assertEquals(VehicleRejectionReason.WRONG_ROUTE_OR_DIRECTION, res.rejectedVehicles["50E-WRONGDIR"])
    }

    @Test
    fun scenario7_multipleApproachingBuses_picksEarliestCatchableAfterTransferBuffer() {
        val graph = buildSampleGraph()
        val variant = graph.variantsByKey[RouteVariantKey(2, 1)]!!
        val minCatchable = nowMillis + 120_000L // User arrives & clears buffer in 120s
        val busTooEarly = telemetry(routeId = 2, varId = 1, plate = "50E-EARLY", checkpointStopId = 2, rawDistanceMeters = 300.0, etaSeconds = 50, ageSeconds = 15L)
        val busCatchable = telemetry(routeId = 2, varId = 1, plate = "50E-CATCH", checkpointStopId = 2, rawDistanceMeters = 1500.0, etaSeconds = 260, ageSeconds = 20L)
        val busLater = telemetry(routeId = 2, varId = 1, plate = "50E-LATER", checkpointStopId = 2, rawDistanceMeters = 3200.0, etaSeconds = 520, ageSeconds = 20L)

        val res = stopArrivalEstimator.estimateApproachingVehicles(
            variant = variant,
            targetStopId = 2,
            targetSequenceIndex = 0,
            vehicles = listOf(busTooEarly, busCatchable, busLater),
            nowMillis = nowMillis,
            minCatchableTimeMillis = minCatchable
        )
        assertEquals(3, res.allApproachingVehicles.size)
        assertEquals("50E-CATCH", res.bestCatchableVehicle?.formattedPlate)
    }

    @Test
    fun scenario8_missingTimetable_fallsBackToApproximateInHours_andInsufficientDataOutsideHours() {
        val graph = buildSampleGraph()
        val routeMeta = graph.routesById[1]!! // 05:00 - 22:00
        val variant = graph.variantsByKey[RouteVariantKey(1, 1)]!!
        val boardVStop = variant.stops.first()

        // Inside operating hours (12:00) with no live bus & empty timetable -> APPROXIMATE
        val inHours = waitingTimeResolver.resolve(
            routeMeta = routeMeta,
            variant = variant,
            boardVStop = boardVStop,
            readyToBoardMillis = nowMillis,
            nowMillis = nowMillis,
            transferBufferSeconds = 0,
            liveStopMatch = null,
            directPrediction = null,
            timetableTrips = emptyList(),
            defaultApproximateWaitSeconds = 360
        )
        assertEquals(EtaConfidence.APPROXIMATE, inHours.confidence)
        assertEquals(360, inHours.waitSeconds)

        // Outside operating hours (23:30 ICT) -> INSUFFICIENT_DATA with null waitSeconds (never fabricates clock)
        val lateMillis = ZonedDateTime.of(2026, 11, 26, 23, 30, 0, 0, vnZone)
            .toInstant().toEpochMilli()
        val outHours = waitingTimeResolver.resolve(
            routeMeta = routeMeta,
            variant = variant,
            boardVStop = boardVStop,
            readyToBoardMillis = lateMillis,
            nowMillis = lateMillis,
            transferBufferSeconds = 0,
            liveStopMatch = null,
            directPrediction = null,
            timetableTrips = emptyList(),
            defaultApproximateWaitSeconds = 360
        )
        assertEquals(EtaConfidence.INSUFFICIENT_DATA, outHours.confidence)
        assertNull(outHours.waitSeconds)
        assertNull(outHours.endTimeMillis)
    }

    @Test
    fun scenario9_invalidAndNegativeSpeeds_useSafeFallbackPrior() {
        val negative = speedEstimator.estimateTravelSpeed(instantSpeedKmH = -5.0, routeTypicalSpeedKmH = 20.0)
        val absurdHigh = speedEstimator.estimateTravelSpeed(instantSpeedKmH = 120.0, routeTypicalSpeedKmH = 20.0)
        assertTrue(negative.usedFallbackPrior)
        assertTrue(absurdHigh.usedFallbackPrior)
        assertEquals(20.0, negative.effectiveSpeedKmH, 0.1)
        assertEquals(20.0, absurdHigh.effectiveSpeedKmH, 0.1)

        val graph = buildSampleGraph()
        val variant = graph.variantsByKey[RouteVariantKey(1, 1)]!!
        val res = stopArrivalEstimator.estimateApproachingVehicles(
            variant = variant,
            targetStopId = 2,
            targetSequenceIndex = 1,
            vehicles = listOf(telemetry(checkpointStopId = 2, rawDistanceMeters = 1000.0, speedKmH = 120.0, etaSeconds = 0, ageSeconds = 15L)),
            nowMillis = nowMillis
        )
        assertNotNull(res.bestCatchableVehicle)
        assertEquals(EtaConfidence.APPROXIMATE, res.bestCatchableVehicle?.confidence)
    }

    @Test
    fun scenario10_networkTimeout_degradesGracefullyToTimetableOrApproximate() = runTest {
        val graph = buildSampleGraph()
        val planner = JourneyPlannerEngine()
        val search = planner.findItineraries(
            graph = graph,
            origin = JourneyLocation.BusStopLocation(1, "Bến A", 10.7700, 106.6600),
            destination = JourneyLocation.BusStopLocation(4, "Bến D", 10.7700, 106.7050),
            constraints = JourneySearchConstraints(departureTimeMillis = nowMillis, maxTransfers = 1)
        )
        val oneTransfer = search.itineraries.first { it.transferCount == 1 }

        val repo: BusRepository = mockk()
        // Simulate HTTP 408 timeout on realtime prediction, while cached timetable exists for Route 01
        coEvery { repo.fetchRealtimePrediction(any()) } returns NetworkResult.Error("Timeout", code = 408)
        coEvery { repo.getCachedOrFetchTimetables(1, any()) } returns NetworkResult.Success(
            listOf(Timetable(10, 1, 1, "Chợ Lớn", "12", "15", 50, "05:00 - 22:00", "T2-CN", isCurrent = true))
        )
        coEvery { repo.getCachedOrFetchTrips(1, 10, any()) } returns NetworkResult.Success(
            listOf(Trip(100, 1, 10, "12:05", "12:17"))
        )
        coEvery { repo.getCachedOrFetchTimetables(2, any()) } returns NetworkResult.Error("Timeout", code = 408)

        val enricher = JourneyLiveEtaEnricher(repo, stopArrivalEstimator, waitingTimeResolver)
        val enriched = enricher.enrichItinerary(graph, oneTransfer, nowMillis = nowMillis)

        assertEquals(EtaConfidence.SCHEDULE_BASED, enriched.waitLegs[0].confidence)
        assertEquals(EtaConfidence.APPROXIMATE, enriched.waitLegs[1].confidence)
        assertEquals(EtaConfidence.APPROXIMATE, enriched.overallConfidence)
        assertEquals(
            enriched.accessWalkSeconds + enriched.initialWaitSeconds + enriched.totalBusRideSeconds +
                enriched.totalTransferWalkSeconds + enriched.totalTransferWaitSeconds + enriched.egressWalkSeconds,
            enriched.totalDurationSeconds
        )
    }

    @Test
    fun endToEnd_liveEnrichmentTransferRisks_andDynamicJourneyMonitorHysteresis() = runTest {
        val graph = buildSampleGraph()
        val planner = JourneyPlannerEngine()
        val origin = JourneyLocation.BusStopLocation(1, "Bến A", 10.7700, 106.6600)
        val dest = JourneyLocation.BusStopLocation(4, "Bến D", 10.7700, 106.7050)
        val search = planner.findItineraries(
            graph = graph,
            origin = origin,
            destination = dest,
            constraints = JourneySearchConstraints(departureTimeMillis = nowMillis, maxTransfers = 1)
        )
        val oneTransfer = search.itineraries.first { it.transferCount == 1 }
        val repo: BusRepository = mockk(relaxed = true)

        // Leg 1 live bus arrives in 60s (12:01:00) + 6 min ride (arrives at Stop 2 at 12:07:00 = now + 420s)
        // Leg 2 live bus at Stop 2:
        // Case A: Tight transfer (arrives at 12:09:00 = now + 540s -> 120s wait, buffer=90, slackBeyondBuffer=30 < 120 -> TIGHT)
        coEvery { repo.fetchRealtimePrediction(1) } returns NetworkResult.Success(
            listOf(
                Prediction(
                    1, "01", "Tuyến 01", 1, "Bến A", 1, "Chợ Lớn",
                    listOf(ArrivalVehicle("50E11111", 80, 400.0, 24.0, isoAtAgeSeconds(20L), 0))
                )
            )
        )
        coEvery { repo.fetchRealtimePrediction(2) } returns NetworkResult.Success(
            listOf(
                Prediction(
                    2, "02", "Tuyến 02", 2, "Trạm B", 1, "Bến D",
                    listOf(ArrivalVehicle("50E22222", 560, 2200.0, 24.0, isoAtAgeSeconds(20L), 0))
                )
            )
        )

        val enricher = JourneyLiveEtaEnricher(repo, stopArrivalEstimator, waitingTimeResolver)
        val tightEnriched = enricher.enrichItinerary(graph, oneTransfer, nowMillis = nowMillis, fetchTimetableFallback = false)

        assertEquals(EtaConfidence.LIVE_VEHICLE, tightEnriched.overallConfidence)
        assertEquals(TransferRisk.TIGHT, tightEnriched.waitLegs[1].transferRisk)
        assertEquals("50E-111.11", tightEnriched.busLegs[0].matchedVehiclePlate)
        assertEquals("50E-222.22", tightEnriched.busLegs[1].matchedVehiclePlate)
        assertTrue(tightEnriched.busLegs[0].intermediateStops.all { it.estimatedArrivalMillis >= tightEnriched.busLegs[0].departureTimeMillis })

        // DynamicJourneyMonitor: throttled < 30s when only TIGHT (not MISSED_CONNECTION)
        val monitor = DynamicJourneyMonitor(planner)
        val throttledAlert = monitor.evaluateUpdate(
            graph = graph,
            baseline = oneTransfer,
            updated = tightEnriched,
            origin = origin,
            destination = dest,
            constraints = JourneySearchConstraints(departureTimeMillis = nowMillis),
            lastRecalcAtMillis = nowMillis - 10_000L,
            nowMillis = nowMillis
        )
        assertNull(throttledAlert)

        // After 40s cooldown, TIGHT transfer triggers non-intrusive DynamicRecalculationAlert
        val activeAlert = monitor.evaluateUpdate(
            graph = graph,
            baseline = oneTransfer,
            updated = tightEnriched,
            origin = origin,
            destination = dest,
            constraints = JourneySearchConstraints(departureTimeMillis = nowMillis),
            lastRecalcAtMillis = nowMillis - 40_000L,
            nowMillis = nowMillis
        )
        assertNotNull(activeAlert)
        assertTrue(activeAlert!!.hasMissedOrTightTransfer)

        // Verify ActiveJourneySessionHolder updates cleanly
        val sessionHolder = ActiveJourneySessionHolder()
        sessionHolder.setSession(origin, dest, tightEnriched, search.itineraries)
        sessionHolder.setDynamicAlert(activeAlert)
        assertEquals(activeAlert, sessionHolder.session.value?.dynamicAlert)
    }

    @Test
    fun scenario13_liveEnricherPopulatesUpToThreeUpcomingDeparturesInChronologicalOrder() = runTest {
        val graph = buildSampleGraph()
        val planner = JourneyPlannerEngine()
        val origin = JourneyLocation.BusStopLocation(1, "Bến A", 10.7700, 106.6600)
        val dest = JourneyLocation.BusStopLocation(3, "Trạm C", 10.7700, 106.6900)
        val search = planner.findItineraries(
            graph = graph,
            origin = origin,
            destination = dest,
            constraints = JourneySearchConstraints(departureTimeMillis = nowMillis, maxTransfers = 0)
        )
        val directRoute01 = search.itineraries.first { it.busRouteNos == listOf("01") }
        val repo: BusRepository = mockk(relaxed = true)
        coEvery { repo.fetchRealtimePrediction(1) } returns NetworkResult.Success(
            listOf(
                Prediction(
                    1, "01", "Tuyến 01", 1, "Bến A", 1, "Chợ Lớn",
                    listOf(
                        ArrivalVehicle("50E33333", 740, 3200.0, 24.0, isoAtAgeSeconds(20L), 0),
                        ArrivalVehicle("50E11111", 140, 600.0, 24.0, isoAtAgeSeconds(20L), 0),
                        ArrivalVehicle("50E44444", 1100, 4800.0, 24.0, isoAtAgeSeconds(20L), 0),
                        ArrivalVehicle("50E22222", 440, 1900.0, 24.0, isoAtAgeSeconds(20L), 0)
                    )
                )
            )
        )

        val enricher = JourneyLiveEtaEnricher(repo, stopArrivalEstimator, waitingTimeResolver)
        val enriched = enricher.enrichItinerary(graph, directRoute01, nowMillis = nowMillis, fetchTimetableFallback = false)

        val waitDepartures = enriched.waitLegs.first().upcomingDepartures
        val busDepartures = enriched.busLegs.first().upcomingDepartures
        assertEquals(3, waitDepartures.size)
        assertEquals(waitDepartures, busDepartures)
        assertEquals("50E-111.11", waitDepartures[0].plateNumber)
        assertEquals("50E-222.22", waitDepartures[1].plateNumber)
        assertEquals("50E-333.33", waitDepartures[2].plateNumber)
        assertTrue(waitDepartures[0].departureTimeMillis < waitDepartures[1].departureTimeMillis)
        assertTrue(waitDepartures[1].departureTimeMillis < waitDepartures[2].departureTimeMillis)
    }
}
