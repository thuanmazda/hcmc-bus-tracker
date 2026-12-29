package com.hcmcbustracker.feature.map

import android.util.DisplayMetrics
import app.cash.turbine.test
import com.hcmcbustracker.core.database.repository.BusRepository
import com.hcmcbustracker.core.model.ActiveFleetRegistry
import com.hcmcbustracker.core.model.ActiveVehicleSummary
import com.hcmcbustracker.core.model.BusStop
import com.hcmcbustracker.core.model.GpsFreshnessState
import com.hcmcbustracker.core.model.GpsLatencyCategory
import com.hcmcbustracker.core.model.LatLngPoint
import com.hcmcbustracker.core.model.NetworkResult
import com.hcmcbustracker.core.model.Route
import com.hcmcbustracker.core.model.RoutePath
import com.hcmcbustracker.core.model.RouteVariant
import com.hcmcbustracker.core.model.RouteVariantPollingTarget
import com.hcmcbustracker.core.model.RouteVehicleAggregator
import com.hcmcbustracker.core.model.RouteVehicleTelemetry
import com.hcmcbustracker.core.model.UserPreferences
import com.hcmcbustracker.feature.map.render.CoachFreshTier
import com.hcmcbustracker.feature.map.render.CoachIconSpec
import com.hcmcbustracker.feature.map.render.CoachStatusBadge
import com.hcmcbustracker.feature.map.render.LabelIconSpec
import com.hcmcbustracker.feature.map.render.LabelZoomTier
import com.hcmcbustracker.feature.map.render.VehicleMarkerBitmapFactory
import com.hcmcbustracker.feature.map.render.VehicleRenderDiffer
import com.hcmcbustracker.feature.map.tile.TileProviderManager
import com.hcmcbustracker.feature.map.util.RoutePathGeoJsonConverter
import io.mockk.clearMocks
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@OptIn(ExperimentalCoroutinesApi::class)
class DualVehicleTrackingTest {

    private val testDispatcher = StandardTestDispatcher()
    private val repository = mockk<BusRepository>(relaxed = true)
    private val tileProviderManager = TileProviderManager()
    private lateinit var viewModel: MapViewModel

    private val route1 = Route(id = 1, routeNo = "01", name = "Bến Thành - Chợ Lớn")
    private val route150 = Route(id = 150, routeNo = "150", name = "Chợ Lớn - Tân Vạn")

    private val var101 = RouteVariant(
        id = 101, routeId = 1, name = "Đi 01", shortName = "Bến Thành - Chợ Lớn",
        routeNo = "01", startStop = "S1", endStop = "S2",
        distanceMeters = 5000.0, isOutbound = true, runningTimeMinutes = 25
    )
    private val var201 = RouteVariant(
        id = 201, routeId = 150, name = "Đi 150", shortName = "Chợ Lớn - Tân Vạn",
        routeNo = "150", startStop = "S3", endStop = "S4",
        distanceMeters = 8000.0, isOutbound = true, runningTimeMinutes = 35
    )

    private val stop1 = BusStop(10, "Q1_1", "Bến Thành", "Trạm", "Q1", null, "", "", true, "Đang khai thác", 10.770, 106.690, "", listOf("01"))
    private val stop2 = BusStop(11, "Q5_1", "Chợ Lớn", "Trạm", "Q5", null, "", "", true, "Đang khai thác", 10.753, 106.654, "", listOf("01"))
    private val stop3 = BusStop(20, "BT_1", "Ngã 4 Hàng Xanh", "Trạm", "BTh", null, "", "", true, "Đang khai thác", 10.801, 106.711, "", listOf("150"))
    private val stop4 = BusStop(21, "TD_1", "Suối Tiên", "Trạm", "TĐ", null, "", "", true, "Đang khai thác", 10.865, 106.802, "", listOf("150"))

    private val path1 = RoutePath(1, 101, listOf(LatLngPoint(10.770, 106.690), LatLngPoint(10.753, 106.654)))
    private val path150 = RoutePath(150, 201, listOf(LatLngPoint(10.801, 106.711), LatLngPoint(10.865, 106.802)))

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        ActiveFleetRegistry.clear()
        every { repository.getUserPreferences() } returns flowOf(UserPreferences(pollingIntervalSeconds = 10))
        every { repository.getAllRoutes() } returns flowOf(listOf(route1, route150))
        every { repository.getRouteById(1) } returns flowOf(route1)
        every { repository.getRouteById(150) } returns flowOf(route150)
        every { repository.getVariantsForRoute(1) } returns flowOf(listOf(var101))
        every { repository.getVariantsForRoute(150) } returns flowOf(listOf(var201))
        every { repository.getStopsForRouteVar(1, 101) } returns flowOf(listOf(stop1, stop2))
        every { repository.getStopsForRouteVar(150, 201) } returns flowOf(listOf(stop3, stop4))
        every { repository.getRoutePath(1, 101) } returns flowOf(path1)
        every { repository.getRoutePath(150, 201) } returns flowOf(path150)
        every { repository.getStopById(10) } returns flowOf(stop1)
        every { repository.getStopById(11) } returns flowOf(stop2)
        every { repository.getStopById(20) } returns flowOf(stop3)
        every { repository.getStopById(21) } returns flowOf(stop4)

        viewModel = MapViewModel(repository, tileProviderManager).apply {
            computeDispatcher = testDispatcher
        }
    }

    @After
    fun tearDown() {
        try {
            if (this::viewModel.isInitialized) {
                viewModel.onMapPaused()
            }
        } finally {
            ActiveFleetRegistry.clear()
            clearMocks(repository)
            Dispatchers.resetMain()
        }
    }

    private fun makeSummary(
        plate: String,
        routeId: Int,
        routeNo: String,
        varId: Int,
        stopId: Int,
        stopName: String
    ) = ActiveVehicleSummary(
        plateNumber = plate,
        formattedPlate = plate,
        normalizedPlate = plate.replace("-", "").replace(".", ""),
        routeId = routeId,
        routeNo = routeNo,
        routeName = "Route $routeNo",
        varId = varId,
        directionName = "Đi",
        checkpointStopId = stopId,
        checkpointStopName = stopName,
        distanceMeters = 500.0,
        speedKmH = 28.0,
        etaSeconds = 95,
        gpsTimestampIso = Instant.now().toString(),
        gpsTimestampMillis = System.currentTimeMillis()
    )

    private fun makeTelemetry(
        plate: String,
        routeId: Int,
        varId: Int,
        stopId: Int,
        stopName: String,
        speed: Double = 32.0,
        eta: Int = 60
    ): RouteVehicleTelemetry {
        val now = System.currentTimeMillis()
        return RouteVehicleTelemetry(
            routeId = routeId,
            varId = varId,
            plateNumber = plate,
            formattedPlate = plate,
            checkpointStopId = stopId,
            checkpointStopName = stopName,
            rawDistanceMeters = 350.0,
            speedKmH = speed,
            etaSeconds = eta,
            gpsTimestampIso = Instant.ofEpochMilli(now).toString(),
            gpsTimestampMillis = now,
            requestStartedAtMillis = now,
            responseReceivedAtMillis = now,
            predictionReceivedAtMillis = now,
            statusCode = 0,
            freshnessState = GpsFreshnessState.FRESH
        )
    }

    @Test
    fun `cross-route dual tracking uses one unified fetchMultiRouteVehicles poll without duplicate loops`() = runTest {
        coEvery { repository.fetchMultiRouteVehicles(any(), any(), any()) } returns mapOf(
            (1 to 101) to NetworkResult.Success(
                RouteVehicleAggregator.DeduplicationResult(
                    vehicles = listOf(makeTelemetry("51B-111.11", 1, 101, 10, "Bến Thành", speed = 36.0)),
                    totalRawRecords = 1,
                    duplicatesRemoved = 0
                )
            ),
            (150 to 201) to NetworkResult.Success(
                RouteVehicleAggregator.DeduplicationResult(
                    vehicles = listOf(makeTelemetry("51B-222.22", 150, 201, 20, "Hàng Xanh", speed = 40.0)),
                    totalRawRecords = 1,
                    duplicatesRemoved = 0
                )
            )
        )

        viewModel.uiState.test {
            try {
                awaitItem()
                viewModel.onMapResumed()
                viewModel.assignDualVehicle(1, makeSummary("51B-111.11", 1, "01", 101, 10, "Bến Thành"))
                testDispatcher.scheduler.runCurrent()
                viewModel.assignDualVehicle(2, makeSummary("51B-222.22", 150, "150", 201, 20, "Hàng Xanh"))
                testDispatcher.scheduler.runCurrent()

                val state = expectMostRecentItem()
                assertTrue(state.dualTracking.isDualActive)
                assertEquals(DualCameraFocusMode.SHOW_BOTH, state.dualTracking.cameraFocusMode)
                assertEquals("51B-111.11", state.dualTracking.slot1?.vehicle?.plateNumber)
                assertEquals("51B-222.22", state.dualTracking.slot2?.vehicle?.plateNumber)
                assertEquals(DualSlotStatus.LIVE, state.dualTracking.slot1?.status)
                assertEquals(DualSlotStatus.LIVE, state.dualTracking.slot2?.status)

                coVerify(atLeast = 1) {
                    repository.fetchMultiRouteVehicles(
                        match<List<RouteVariantPollingTarget>> { targets ->
                            targets.map { it.routeId to it.varId }.toSet() == setOf(1 to 101, 150 to 201)
                        },
                        any(),
                        any()
                    )
                }
            } finally {
                viewModel.onMapPaused()
                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    @Test
    fun `same-route dual tracking deduplicates to a single fetchRouteVariantVehicles request per cycle`() = runTest {
        coEvery { repository.fetchRouteVariantVehicles(1, 101, any(), any()) } returns NetworkResult.Success(
            RouteVehicleAggregator.DeduplicationResult(
                vehicles = listOf(
                    makeTelemetry("51B-111.11", 1, 101, 10, "Bến Thành", speed = 25.0),
                    makeTelemetry("51B-333.33", 1, 101, 10, "Bến Thành", speed = 30.0)
                ),
                totalRawRecords = 2,
                duplicatesRemoved = 0
            )
        )

        viewModel.uiState.test {
            try {
                awaitItem()
                viewModel.assignDualVehicle(1, makeSummary("51B-111.11", 1, "01", 101, 10, "Bến Thành"))
                testDispatcher.scheduler.runCurrent()
                viewModel.assignDualVehicle(2, makeSummary("51B-333.33", 1, "01", 101, 10, "Bến Thành"))
                testDispatcher.scheduler.runCurrent()
                viewModel.onMapResumed()
                testDispatcher.scheduler.runCurrent()

                val state = expectMostRecentItem()
                assertTrue(state.dualTracking.isDualActive)
                coVerify(exactly = 1) { repository.fetchRouteVariantVehicles(1, 101, any(), any()) }
                coVerify(exactly = 0) { repository.fetchMultiRouteVehicles(any(), any(), any()) }
            } finally {
                viewModel.onMapPaused()
                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    @Test
    fun `missing telemetry marks disappearing bus SIGNAL_LOST independently without disturbing healthy slot`() = runTest {
        coEvery { repository.fetchMultiRouteVehicles(any(), any(), any()) } returns mapOf(
            (1 to 101) to NetworkResult.Success(
                RouteVehicleAggregator.DeduplicationResult(
                    vehicles = emptyList(), // Slot 1 bus disappeared
                    totalRawRecords = 0,
                    duplicatesRemoved = 0
                )
            ),
            (150 to 201) to NetworkResult.Success(
                RouteVehicleAggregator.DeduplicationResult(
                    vehicles = listOf(makeTelemetry("51B-222.22", 150, 201, 20, "Hàng Xanh", speed = 42.0)),
                    totalRawRecords = 1,
                    duplicatesRemoved = 0
                )
            )
        )

        viewModel.uiState.test {
            try {
                awaitItem()
                viewModel.assignDualVehicle(1, makeSummary("51B-111.11", 1, "01", 101, 10, "Bến Thành"))
                testDispatcher.scheduler.runCurrent()
                viewModel.assignDualVehicle(2, makeSummary("51B-222.22", 150, "150", 201, 20, "Hàng Xanh"))
                testDispatcher.scheduler.runCurrent()

                viewModel.onMapResumed()
                testDispatcher.scheduler.runCurrent() // Poll 1 miss -> STALE
                val afterPoll1 = expectMostRecentItem()
                assertEquals(DualSlotStatus.STALE, afterPoll1.dualTracking.slot1?.status)
                assertEquals(DualSlotStatus.LIVE, afterPoll1.dualTracking.slot2?.status)

                testDispatcher.scheduler.advanceTimeBy(10_500L)
                testDispatcher.scheduler.runCurrent() // Poll 2 miss -> SIGNAL_LOST while holding last valid coordinates
                val afterPoll2 = expectMostRecentItem()
                assertEquals(DualSlotStatus.SIGNAL_LOST, afterPoll2.dualTracking.slot1?.status)
                assertNotNull(afterPoll2.dualTracking.slot1?.vehicle?.lat)
                assertEquals(DualSlotStatus.LIVE, afterPoll2.dualTracking.slot2?.status)
            } finally {
                viewModel.onMapPaused()
                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    @Test
    fun `slot removal swap camera focus and user gesture cancellation behave cleanly`() = runTest {
        viewModel.uiState.test {
            try {
                awaitItem()
                viewModel.assignDualVehicle(1, makeSummary("51B-111.11", 1, "01", 101, 10, "Bến Thành"))
                testDispatcher.scheduler.runCurrent()
                viewModel.assignDualVehicle(2, makeSummary("51B-222.22", 150, "150", 201, 20, "Hàng Xanh"))
                testDispatcher.scheduler.runCurrent()

                viewModel.focusDualSlot(1)
                testDispatcher.scheduler.runCurrent()
                val sAfterF1 = expectMostRecentItem()
                assertEquals(DualCameraFocusMode.FOCUS_SLOT_1, sAfterF1.dualTracking.cameraFocusMode)
                val reqAfter1 = sAfterF1.dualTracking.cameraRequestId

                viewModel.focusDualSlot(2)
                testDispatcher.scheduler.runCurrent()
                val sAfterF2 = expectMostRecentItem()
                assertEquals(DualCameraFocusMode.FOCUS_SLOT_2, sAfterF2.dualTracking.cameraFocusMode)
                assertTrue(sAfterF2.dualTracking.cameraRequestId > reqAfter1)

                viewModel.onUserMapGesture()
                testDispatcher.scheduler.runCurrent()
                assertEquals(DualCameraFocusMode.USER_CONTROLLED, expectMostRecentItem().dualTracking.cameraFocusMode)

                viewModel.focusBothDualVehicles()
                testDispatcher.scheduler.runCurrent()
                assertEquals(DualCameraFocusMode.SHOW_BOTH, expectMostRecentItem().dualTracking.cameraFocusMode)

                viewModel.swapDualSlots()
                testDispatcher.scheduler.runCurrent()
                val swapped = expectMostRecentItem()
                assertEquals("51B-222.22", swapped.dualTracking.slot1?.vehicle?.plateNumber)
                assertEquals(1, swapped.dualTracking.slot1?.slotIndex)
                assertEquals("51B-111.11", swapped.dualTracking.slot2?.vehicle?.plateNumber)
                assertEquals(2, swapped.dualTracking.slot2?.slotIndex)

                viewModel.removeDualVehicle(1)
                testDispatcher.scheduler.runCurrent()
                val afterRem = expectMostRecentItem()
                assertNull(afterRem.dualTracking.slot1)
                assertNotNull(afterRem.dualTracking.slot2)
                assertTrue(afterRem.dualTracking.hasAnySlot)

                viewModel.clearAllDualVehicles()
                testDispatcher.scheduler.runCurrent()
                val cleared = expectMostRecentItem()
                assertFalse(cleared.dualTracking.hasAnySlot)
                assertEquals(DualCameraFocusMode.NONE, cleared.dualTracking.cameraFocusMode)
            } finally {
                viewModel.onMapPaused()
                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    @Test
    fun `dual slot markers and GeoJSON snapshots produce distinct Slot 1 and Slot 2 icons and properties`() {
        val factory = VehicleMarkerBitmapFactory(DisplayMetrics.DENSITY_XHIGH)
        val spec0 = CoachIconSpec(true, CoachFreshTier.ACTIVE, CoachStatusBadge.NONE, true, true, dualSlot = 0)
        val spec1 = spec0.copy(dualSlot = 1)
        val spec2 = spec0.copy(dualSlot = 2)

        assertNotEquals(spec0.toIconId(), spec1.toIconId())
        assertNotEquals(spec1.toIconId(), spec2.toIconId())

        val lbl1 = LabelIconSpec("111.11", LabelZoomTier.FULL, isSelected = true, isStale = false, dualSlot = 1)
        val lbl2 = LabelIconSpec("222.22", LabelZoomTier.FULL, isSelected = true, isStale = false, dualSlot = 2)
        assertNotEquals(lbl1.toIconId(), lbl2.toIconId())

        assertNotNull(factory.getOrCreateCoachBitmap(spec1))
        assertNotNull(factory.getOrCreateCoachBitmap(spec2))

        val s1 = TrackedVehicleState(
            routeId = 1, varId = 101, stopId = 10, plateNumber = "51B-111.11",
            speedKmH = 30.0, rawDistanceMeters = 100.0, effectiveDistanceMeters = 100.0,
            projectedDistanceMeters = 100.0, lat = 10.770, lng = 106.690, bearing = 45f,
            latencyCategory = GpsLatencyCategory.FRESH
        )
        val s2 = TrackedVehicleState(
            routeId = 150, varId = 201, stopId = 20, plateNumber = "51B-222.22",
            speedKmH = 35.0, rawDistanceMeters = 200.0, effectiveDistanceMeters = 200.0,
            projectedDistanceMeters = 200.0, lat = 10.801, lng = 106.711, bearing = 90f,
            latencyCategory = GpsLatencyCategory.FRESH
        )

        val snapshots = VehicleRenderDiffer.buildSnapshots(
            vehicles = emptyList(),
            selectedPlate = null,
            dualSlot1 = s1,
            dualSlot2 = s2
        )
        assertEquals(1, snapshots["51B11111"]?.dualSlot)
        assertEquals(2, snapshots["51B22222"]?.dualSlot)

        val fc = RoutePathGeoJsonConverter.toRouteVehiclesFeatureCollection(
            vehicles = emptyList(),
            selectedPlate = null,
            dualSlot1 = s1,
            dualSlot2 = s2
        )
        val features = fc.features().orEmpty()
        assertEquals(2, features.size)
        assertEquals(1, features[0].getNumberProperty("dual_slot").toInt())
        assertEquals(2, features[1].getNumberProperty("dual_slot").toInt())
    }
}
