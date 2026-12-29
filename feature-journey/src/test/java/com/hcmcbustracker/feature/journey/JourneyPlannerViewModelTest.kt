package com.hcmcbustracker.feature.journey

import com.hcmcbustracker.core.database.repository.BusRepository
import com.hcmcbustracker.core.database.repository.RouteStopLink
import com.hcmcbustracker.core.database.repository.TransitStaticSnapshot
import com.hcmcbustracker.core.designsystem.component.ConfidenceBadgeLevel
import com.hcmcbustracker.core.model.BusStop
import com.hcmcbustracker.core.model.LatLngPoint
import com.hcmcbustracker.core.model.Route
import com.hcmcbustracker.core.model.RoutePath
import com.hcmcbustracker.core.model.RouteVariant
import com.hcmcbustracker.core.routing.engine.JourneyPlannerEngine
import com.hcmcbustracker.core.routing.eta.JourneyLiveEtaEnricher
import com.hcmcbustracker.core.routing.graph.TransitGraphBuilder
import com.hcmcbustracker.core.routing.graph.TransitGraphRepository
import com.hcmcbustracker.core.routing.model.EtaConfidence
import com.hcmcbustracker.core.routing.model.GeoPoint
import com.hcmcbustracker.core.routing.model.JourneyLeg
import com.hcmcbustracker.core.routing.model.JourneyLocation
import com.hcmcbustracker.core.routing.model.JourneySortOption
import com.hcmcbustracker.core.routing.session.ActiveJourneySessionHolder
import com.hcmcbustracker.core.routing.session.JourneyLocationSlot
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

@OptIn(ExperimentalCoroutinesApi::class)
class JourneyPlannerViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var busRepository: BusRepository
    private lateinit var transitGraphRepository: TransitGraphRepository
    private lateinit var journeyLiveEtaEnricher: JourneyLiveEtaEnricher
    private lateinit var activeJourneySessionHolder: ActiveJourneySessionHolder
    private lateinit var addressGeocoder: JourneyAddressGeocoder
    private lateinit var viewModel: JourneyPlannerViewModel

    private val noonMillis = ZonedDateTime.of(2026, 11, 26, 12, 0, 0, 0, ZoneId.of("Asia/Ho_Chi_Minh"))
        .toInstant().toEpochMilli()

    private val stop1 = BusStop(
        id = 1, code = "S1", name = "Bến Thành", stopType = "Bến bãi", zone = "Q1",
        ward = null, addressNo = "", street = "", supportDisability = true,
        status = "Đang khai thác", lat = 10.7700, lng = 106.6600, searchKeywords = "ben thanh", routes = listOf("01", "03")
    )
    private val stop2 = BusStop(
        id = 2, code = "S2", name = "Chợ Lớn", stopType = "Bến bãi", zone = "Q5",
        ward = null, addressNo = "", street = "", supportDisability = true,
        status = "Đang khai thác", lat = 10.7700, lng = 106.6900, searchKeywords = "cho lon", routes = listOf("01", "03")
    )

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)

        val snapshot = TransitStaticSnapshot(
            datasetVersion = "test-v1",
            checksum = "chk-1",
            routes = listOf(
                Route(id = 1, routeNo = "01", name = "Bến Thành - Chợ Lớn", headway = "10", operationTime = "05:00 - 22:00"),
                Route(id = 3, routeNo = "03", name = "Tuyến Nhanh 03", headway = "12", operationTime = "05:00 - 22:00")
            ),
            variants = listOf(
                RouteVariant(
                    id = 10, routeId = 1, name = "Lượt đi 01", shortName = "Đi",
                    routeNo = "01", startStop = "Bến Thành", endStop = "Chợ Lớn",
                    distanceMeters = 3300.0, isOutbound = true, runningTimeMinutes = 25
                ),
                RouteVariant(
                    id = 30, routeId = 3, name = "Lượt đi 03", shortName = "Đi",
                    routeNo = "03", startStop = "Bến Thành", endStop = "Chợ Lớn",
                    distanceMeters = 3300.0, isOutbound = true, runningTimeMinutes = 14
                )
            ),
            stops = listOf(stop1, stop2),
            routeStopLinks = listOf(
                RouteStopLink(routeId = 1, varId = 10, stopId = 1, orderIndex = 0),
                RouteStopLink(routeId = 1, varId = 10, stopId = 2, orderIndex = 1),
                RouteStopLink(routeId = 3, varId = 30, stopId = 1, orderIndex = 0),
                RouteStopLink(routeId = 3, varId = 30, stopId = 2, orderIndex = 1)
            ),
            paths = listOf(
                RoutePath(1, 10, listOf(LatLngPoint(stop1.lat, stop1.lng), LatLngPoint(stop2.lat, stop2.lng))),
                RoutePath(3, 30, listOf(LatLngPoint(stop1.lat, stop1.lng), LatLngPoint(stop2.lat, stop2.lng)))
            )
        )
        val builtGraph = TransitGraphBuilder().build(snapshot)

        busRepository = mockk(relaxed = true)
        every { busRepository.searchStops(any()) } answers {
            val q = firstArg<String>().lowercase()
            val matches = listOf(stop1, stop2).filter {
                it.name.lowercase().contains(q) || it.searchKeywords.contains(q)
            }
            flowOf(matches)
        }

        transitGraphRepository = mockk(relaxed = true)
        coEvery { transitGraphRepository.getGraph(any()) } returns builtGraph

        journeyLiveEtaEnricher = mockk(relaxed = true)
        coEvery { journeyLiveEtaEnricher.enrichItinerary(any(), any(), any(), any()) } answers {
            val orig = secondArg<com.hcmcbustracker.core.routing.model.JourneyItinerary>()
            orig.copy(overallConfidence = EtaConfidence.LIVE_VEHICLE)
        }

        activeJourneySessionHolder = ActiveJourneySessionHolder()
        addressGeocoder = object : JourneyAddressGeocoder {
            override suspend fun searchInHcmc(query: String): List<JourneyLocation.AddressPoint> {
                return listOf(
                    JourneyLocation.AddressPoint(
                        name = "Nhà thờ Đức Bà",
                        address = "01 Công xã Paris, Q.1, TP.HCM",
                        lat = 10.7798,
                        lng = 106.6990
                    )
                )
            }
        }

        viewModel = JourneyPlannerViewModel(
            transitGraphRepository = transitGraphRepository,
            journeyPlannerEngine = JourneyPlannerEngine(),
            journeyLiveEtaEnricher = journeyLiveEtaEnricher,
            activeJourneySessionHolder = activeJourneySessionHolder,
            busRepository = busRepository,
            addressGeocoder = addressGeocoder,
            computeDispatcher = testDispatcher
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `setting origin and destination executes RAPTOR search and enriches live ETA`() = runTest {
        advanceUntilIdle()
        viewModel.setOrigin(JourneyLocation.BusStopLocation(stop1.id, stop1.name, stop1.lat, stop1.lng))
        viewModel.setDestination(JourneyLocation.BusStopLocation(stop2.id, stop2.name, stop2.lat, stop2.lng))
        viewModel.searchJourneys(nowMillis = noonMillis)
        advanceUntilIdle()

        val result = viewModel.uiState.value.searchResult
        assertNotNull(result)
        assertEquals(2, result!!.itineraries.size)
        // Faster route 03 (14m + 6m wait = 20m) beats route 01 (25m + 5m wait = 30m)
        assertEquals(listOf("03"), result.itineraries.first().busRouteNos)
        assertEquals(EtaConfidence.LIVE_VEHICLE, result.itineraries.first().overallConfidence)
        assertFalse(viewModel.uiState.value.isSearching)
        assertFalse(viewModel.uiState.value.isEnrichingLive)
    }

    @Test
    fun `swapping origin and destination updates slots cleanly`() = runTest {
        advanceUntilIdle()
        val a = JourneyLocation.BusStopLocation(stop1.id, stop1.name, stop1.lat, stop1.lng)
        val b = JourneyLocation.BusStopLocation(stop2.id, stop2.name, stop2.lat, stop2.lng)
        viewModel.setOrigin(a)
        viewModel.setDestination(b)
        advanceUntilIdle()

        viewModel.swapLocations()
        advanceUntilIdle()

        assertEquals(b, viewModel.uiState.value.origin)
        assertEquals(a, viewModel.uiState.value.destination)
    }

    @Test
    fun `pending map point pick from ActiveJourneySessionHolder fills matching slot and clears pick`() = runTest {
        advanceUntilIdle()
        val picked = JourneyLocation.MapPoint(10.7712, 106.6612, "Gần trạm Bến Thành")
        activeJourneySessionHolder.deliverPickedMapPoint(JourneyLocationSlot.ORIGIN, picked)
        advanceUntilIdle()

        assertEquals(picked, viewModel.uiState.value.origin)
        assertNull(activeJourneySessionHolder.pendingMapPick.value)
    }

    @Test
    fun `selecting itinerary stores session in ActiveJourneySessionHolder and picker searches stops plus addresses`() = runTest {
        advanceUntilIdle()
        viewModel.openLocationPicker(JourneyLocationSlot.DESTINATION)
        viewModel.onPickerQueryChanged("Bến Thành")
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.stopSuggestions.any { it.id == stop1.id })
        assertTrue(viewModel.uiState.value.addressSuggestions.isNotEmpty())

        viewModel.setOrigin(JourneyLocation.BusStopLocation(stop1.id, stop1.name, stop1.lat, stop1.lng))
        viewModel.setDestination(JourneyLocation.BusStopLocation(stop2.id, stop2.name, stop2.lat, stop2.lng))
        viewModel.searchJourneys(nowMillis = noonMillis)
        advanceUntilIdle()

        viewModel.selectSortOption(JourneySortOption.LEAST_WALKING)
        advanceUntilIdle()
        assertEquals(JourneySortOption.LEAST_WALKING, viewModel.uiState.value.sortBy)

        val chosen = viewModel.uiState.value.searchResult!!.itineraries.first()
        viewModel.selectItinerary(chosen)
        assertEquals(chosen.id, activeJourneySessionHolder.session.value?.selectedItinerary?.id)
    }

    @Test
    fun `formatting utilities render Vietnamese durations distances clock and confidence levels`() {
        assertEquals("< 1 phút", formatDurationVi(40))
        assertEquals("18 phút", formatDurationVi(18 * 60))
        assertEquals("1 giờ 15 phút", formatDurationVi(75 * 60))
        assertEquals("240 m", formatDistanceVi(240.0))
        assertEquals("1.5 km", formatDistanceVi(1500.0))
        assertEquals("12:00", formatClockTime(noonMillis, ZoneId.of("Asia/Ho_Chi_Minh")))
        assertEquals("GPS 25 giây trước", formatGpsFreshnessVi(25L))
        assertEquals("GPS 2 phút trước", formatGpsFreshnessVi(120L))
        assertNull(formatGpsFreshnessVi(null))
        assertEquals(ConfidenceBadgeLevel.LIVE, EtaConfidence.LIVE_VEHICLE.toBadgeLevel())
        assertEquals(ConfidenceBadgeLevel.SCHEDULE, EtaConfidence.SCHEDULE_BASED.toBadgeLevel())
        assertEquals("sắp đến (< 1 phút)", formatMinutesCountdownVi(25))
        assertEquals("trong 6 phút", formatMinutesCountdownVi(360))
        assertEquals("trong 75 phút", formatMinutesCountdownVi(75 * 60))
        assertEquals("hướng Bắc", formatWalkingDirectionVi(GeoPoint(10.7700, 106.6900), GeoPoint(10.7750, 106.6900)))
        assertEquals("hướng Đông", formatWalkingDirectionVi(GeoPoint(10.7700, 106.6900), GeoPoint(10.7700, 106.6950)))
        assertEquals("hướng Nam", formatWalkingDirectionVi(GeoPoint(10.7750, 106.6900), GeoPoint(10.7700, 106.6900)))
        assertEquals("hướng Tây", formatWalkingDirectionVi(GeoPoint(10.7700, 106.6950), GeoPoint(10.7700, 106.6900)))
    }

    @Test
    fun `selecting exact OSM address prediction routes door to door with walking legs`() = runTest {
        advanceUntilIdle()
        viewModel.setOrigin(JourneyLocation.AddressPoint("Điểm gần Bến Thành", "10 Lê Lợi, Q1", 10.7715, 106.6600))
        viewModel.openLocationPicker(JourneyLocationSlot.DESTINATION)

        val osmPrediction = PlacePredictionItem(
            placeId = "osm_nom_42",
            primaryText = "120 Nguyễn Trãi",
            secondaryText = "Phường 3, Quận 5, TP.HCM",
            source = PlaceSuggestionSource.OSM_ADDRESS,
            lat = 10.7715,
            lng = 106.6900
        )
        viewModel.onPlacePredictionSelected(osmPrediction)
        viewModel.searchJourneys(nowMillis = noonMillis)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.destination is JourneyLocation.AddressPoint)
        assertEquals("120 Nguyễn Trãi", state.destination?.displayName)
        val itineraries = state.searchResult?.itineraries.orEmpty()
        assertTrue(itineraries.isNotEmpty())
        val firstLegs = itineraries.first().legs
        assertTrue(firstLegs.first() is JourneyLeg.WalkLeg)
        assertTrue(firstLegs.last() is JourneyLeg.WalkLeg)
        assertTrue(firstLegs.any { it is JourneyLeg.BusLeg })
    }

    @Test
    fun `outer address beyond 800m automatically relaxes walk radius to 1500m with notice`() = runTest {
        advanceUntilIdle()
        // ~1.05 km north of stop2 (exceeds default 800m walk limit, within 1500m auto-relaxation)
        viewModel.setOrigin(JourneyLocation.BusStopLocation(stop1.id, stop1.name, stop1.lat, stop1.lng))
        viewModel.setDestination(
            JourneyLocation.AddressPoint(
                name = "Hẻm 99 Xa Trạm",
                address = "Quận 5, TP.HCM",
                lat = 10.7795,
                lng = 106.6900
            )
        )
        viewModel.searchJourneys(nowMillis = noonMillis)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.searchResult?.itineraries?.isNotEmpty() == true)
        assertTrue(state.searchResult!!.notices.any { it.contains("1.5 km") })
    }
}
