package com.hcmcbustracker.feature.journey

import com.hcmcbustracker.core.database.repository.TransitStaticSnapshot
import com.hcmcbustracker.core.model.BusStop
import com.hcmcbustracker.core.routing.eta.DynamicJourneyMonitor
import com.hcmcbustracker.core.routing.eta.DynamicRecalculationAlert
import com.hcmcbustracker.core.routing.eta.JourneyLiveEtaEnricher
import com.hcmcbustracker.core.routing.graph.TransitGraphBuilder
import com.hcmcbustracker.core.routing.graph.TransitGraphRepository
import com.hcmcbustracker.core.routing.model.EtaConfidence
import com.hcmcbustracker.core.routing.model.JourneyItinerary
import com.hcmcbustracker.core.routing.model.JourneyLocation
import com.hcmcbustracker.core.routing.session.ActiveJourneySessionHolder
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class JourneyDetailViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var sessionHolder: ActiveJourneySessionHolder
    private lateinit var transitGraphRepository: TransitGraphRepository
    private lateinit var enricher: JourneyLiveEtaEnricher
    private lateinit var monitor: DynamicJourneyMonitor
    private lateinit var viewModel: JourneyDetailViewModel

    private val origin = JourneyLocation.BusStopLocation(1, "Bến Thành", 10.7700, 106.6600)
    private val destination = JourneyLocation.BusStopLocation(2, "Chợ Lớn", 10.7700, 106.6900)

    private val baseItinerary = JourneyItinerary(
        id = "itin_01",
        legs = emptyList(),
        busRouteNos = listOf("01"),
        transferCount = 0,
        transferStopNames = emptyList(),
        totalWalkDistanceMeters = 100.0,
        accessWalkSeconds = 60,
        initialWaitSeconds = 300,
        totalBusRideSeconds = 900,
        totalTransferWalkSeconds = 0,
        totalTransferWaitSeconds = 0,
        egressWalkSeconds = 60,
        totalDurationSeconds = 1320,
        departureTimeMillis = 1_000_000L,
        arrivalTimeMillis = 2_320_000L,
        overallConfidence = EtaConfidence.APPROXIMATE,
        routePatternSignature = "1"
    )

    private val fastAltItinerary = baseItinerary.copy(
        id = "itin_03",
        busRouteNos = listOf("03"),
        totalDurationSeconds = 900,
        arrivalTimeMillis = 1_900_000L,
        routePatternSignature = "3"
    )

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)

        val emptyGraph = TransitGraphBuilder().build(
            TransitStaticSnapshot("v1", "c1", emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
        )

        sessionHolder = ActiveJourneySessionHolder().apply {
            setSession(
                origin = origin,
                destination = destination,
                selectedItinerary = baseItinerary,
                alternatives = listOf(baseItinerary, fastAltItinerary)
            )
        }
        transitGraphRepository = mockk()
        coEvery { transitGraphRepository.getGraph(any()) } returns emptyGraph
        enricher = mockk()
        monitor = mockk()

        viewModel = JourneyDetailViewModel(
            activeJourneySessionHolder = sessionHolder,
            transitGraphRepository = transitGraphRepository,
            journeyLiveEtaEnricher = enricher,
            dynamicJourneyMonitor = monitor
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `refreshLiveEta updates itinerary and surfaces dynamic alert without auto-switching`() = runTest {
        val delayedUpdate = baseItinerary.copy(
            totalDurationSeconds = 1700,
            overallConfidence = EtaConfidence.LIVE_VEHICLE
        )
        val alert = DynamicRecalculationAlert(
            reasonVi = "Hành trình dự kiến chậm hơn 6 phút",
            delayDeltaSeconds = 380,
            hasMissedOrTightTransfer = false,
            updatedItinerary = delayedUpdate,
            suggestedAlternative = fastAltItinerary,
            createdAtMillis = 2_000_000L
        )
        coEvery { enricher.enrichItinerary(any(), any(), any(), any()) } returns delayedUpdate
        coEvery { monitor.evaluateUpdate(any(), any(), any(), any(), any(), any(), any(), any()) } returns alert

        viewModel.refreshLiveEta(nowMillis = 2_000_000L)
        advanceUntilIdle()

        val session = viewModel.uiState.value.session
        assertNotNull(session)
        // Must preserve user's selected route rather than silently auto-switching
        assertEquals("itin_01", session!!.selectedItinerary.id)
        assertEquals(EtaConfidence.LIVE_VEHICLE, session.selectedItinerary.overallConfidence)
        assertNotNull(session.dynamicAlert)

        // Accepting suggested alternative switches explicitly and clears alert
        viewModel.acceptSuggestedAlternative()
        advanceUntilIdle()
        assertEquals("itin_03", viewModel.uiState.value.session?.selectedItinerary?.id)
        assertNull(viewModel.uiState.value.session?.dynamicAlert)
    }

    @Test
    fun `dismissDynamicAlert keeps active itinerary and toggling intermediate stops tracks indices`() = runTest {
        val alert = DynamicRecalculationAlert(
            reasonVi = "Chuyến tiếp có thể gấp",
            delayDeltaSeconds = 200,
            hasMissedOrTightTransfer = true,
            updatedItinerary = baseItinerary,
            suggestedAlternative = fastAltItinerary,
            createdAtMillis = 2_000_000L
        )
        coEvery { enricher.enrichItinerary(any(), any(), any(), any()) } returns baseItinerary
        coEvery { monitor.evaluateUpdate(any(), any(), any(), any(), any(), any(), any(), any()) } returns alert

        viewModel.refreshLiveEta(nowMillis = 2_000_000L)
        advanceUntilIdle()
        assertNotNull(viewModel.uiState.value.session?.dynamicAlert)

        viewModel.dismissDynamicAlert()
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.session?.dynamicAlert)
        assertEquals("itin_01", viewModel.uiState.value.session?.selectedItinerary?.id)

        viewModel.toggleIntermediateStops(2)
        assertTrue(2 in viewModel.uiState.value.expandedBusLegIndices)
        viewModel.toggleIntermediateStops(2)
        assertTrue(2 !in viewModel.uiState.value.expandedBusLegIndices)

        viewModel.selectLeg(0)
        advanceUntilIdle()
        assertEquals(0, viewModel.uiState.value.session?.highlightedLegIndex)
    }
}
