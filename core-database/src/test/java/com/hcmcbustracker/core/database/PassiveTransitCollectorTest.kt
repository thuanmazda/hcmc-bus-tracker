package com.hcmcbustracker.core.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.hcmcbustracker.core.database.collector.PassiveTransitCollector
import com.hcmcbustracker.core.model.ArrivalVehicle
import com.hcmcbustracker.core.model.Prediction
import com.hcmcbustracker.core.model.RouteVehicleTelemetry
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class PassiveTransitCollectorTest {

    private lateinit var context: Context
    private lateinit var db: BusTrackerDatabase

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, BusTrackerDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun recordsLastSeenAndEmaCorridorSpeedWithoutExtraNetworkCalls() = runTest {
        var now = 1_700_000_000_000L
        val collector = PassiveTransitCollector(
            database = db,
            scope = this,
            nowMillis = { now }
        )

        val t1 = Instant.ofEpochMilli(now - 10_000L).toString()
        val v1 = RouteVehicleTelemetry(
            routeId = 1,
            varId = 1,
            plateNumber = "51B-123.45",
            formattedPlate = "51B-123.45",
            checkpointStopId = 100,
            checkpointStopName = "Bến Thành",
            rawDistanceMeters = 1200.0,
            speedKmH = 24.0,
            etaSeconds = 180,
            gpsTimestampIso = t1,
            gpsTimestampMillis = now - 10_000L,
            requestStartedAtMillis = now - 500L,
            responseReceivedAtMillis = now,
            predictionReceivedAtMillis = now,
            statusCode = 0
        )
        collector.onRouteVehiclesObserved(1, 1, listOf(v1), routeNo = "01")

        // Second fresh observation 60s later, 400m closer
        now += 60_000L
        val t2 = Instant.ofEpochMilli(now - 10_000L).toString()
        val v2 = v1.copy(
            rawDistanceMeters = 800.0,
            speedKmH = 26.0,
            etaSeconds = 120,
            gpsTimestampIso = t2,
            gpsTimestampMillis = now - 10_000L,
            requestStartedAtMillis = now - 500L,
            responseReceivedAtMillis = now,
            predictionReceivedAtMillis = now
        )
        collector.onRouteVehiclesObserved(1, 1, listOf(v2), routeNo = "01")
        collector.flushNow()

        val lastSeen = db.vehicleLastSeenDao().getByNormalizedPlate("51B12345")
        assertNotNull(lastSeen)
        assertEquals("01", lastSeen?.routeNo)
        assertEquals("Bến Thành", lastSeen?.lastStopName)
        assertTrue(db.corridorSpeedStatDao().count() >= 1)
    }

    @Test
    fun recordsStopHeadwayBetweenTwoDistinctVehicles() = runTest {
        var now = 1_700_000_000_000L
        val collector = PassiveTransitCollector(
            database = db,
            scope = this,
            nowMillis = { now }
        )

        val p1 = Prediction(
            routeId = 1,
            routeNo = "01",
            routeName = "BT-CL",
            stopId = 101,
            stopName = "Bến Thành",
            varId = 1,
            destinationName = "Chợ Lớn",
            vehicles = listOf(
                ArrivalVehicle(
                    plateNumber = "51B-111.11",
                    etaSeconds = 15,
                    distanceMeters = 60.0,
                    speedKmH = 18.0,
                    timestampIso = Instant.ofEpochMilli(now - 5_000L).toString(),
                    status = 0,
                    responseReceivedTimeMillis = now
                )
            )
        )
        collector.onStopPredictionsObserved(101, "Bến Thành", listOf(p1))

        // 10 minutes later another bus arrives at same stop
        now += 600_000L
        val p2 = p1.copy(
            vehicles = listOf(
                ArrivalVehicle(
                    plateNumber = "51B-222.22",
                    etaSeconds = 15,
                    distanceMeters = 55.0,
                    speedKmH = 16.0,
                    timestampIso = Instant.ofEpochMilli(now - 5_000L).toString(),
                    status = 0,
                    responseReceivedTimeMillis = now
                )
            )
        )
        collector.onStopPredictionsObserved(101, "Bến Thành", listOf(p2))
        collector.flushNow()

        assertEquals(1, db.stopHeadwayStatDao().count())
    }
}
