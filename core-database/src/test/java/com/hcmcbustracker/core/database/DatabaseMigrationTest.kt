package com.hcmcbustracker.core.database

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.hcmcbustracker.core.database.di.MIGRATION_1_2
import com.hcmcbustracker.core.database.di.MIGRATION_2_3
import com.hcmcbustracker.core.database.di.MIGRATION_3_4
import com.hcmcbustracker.core.database.di.MIGRATION_4_5
import com.hcmcbustracker.core.database.entity.BusStopEntity
import com.hcmcbustracker.core.database.entity.CachedTimetableEntity
import com.hcmcbustracker.core.database.entity.CachedTripEntity
import com.hcmcbustracker.core.database.entity.RouteEntity
import com.hcmcbustracker.core.database.entity.RoutePathEntity
import com.hcmcbustracker.core.database.entity.RouteStopCrossReference
import com.hcmcbustracker.core.database.entity.RouteVariantEntity
import com.hcmcbustracker.core.database.repository.BusRepositoryImpl
import com.hcmcbustracker.core.network.api.EbmsApiService
import com.hcmcbustracker.core.network.dto.TimetableDto
import com.hcmcbustracker.core.network.dto.TripDto
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class DatabaseMigrationTest {

    private lateinit var context: Context
    private val json = Json { ignoreUnknownKeys = true }
    private var openDb: BusTrackerDatabase? = null

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        openDb?.close()
    }

    @Test
    fun migration_3_to_4_preservesFavoritesAndStaticData_andPassesRoomSchemaValidation() = runTest {
        val dbName = "test_migration_3_4_room_validated.db"
        context.deleteDatabase(dbName)

        // Build full v3 SQLite schema matching Room v3 definition
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(3) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS `routes` (`id` INTEGER NOT NULL, `routeNo` TEXT NOT NULL, `name` TEXT NOT NULL, `color` TEXT, `type` TEXT, `distanceMeters` REAL, `headway` TEXT, `operationTime` TEXT, `orgs` TEXT, `tickets` TEXT, `outBoundDesc` TEXT, `inBoundDesc` TEXT, `totalTrips` TEXT, `normalizedSearch` TEXT NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_routes_routeNo` ON `routes` (`routeNo`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_routes_normalizedSearch` ON `routes` (`normalizedSearch`)")

                        db.execSQL("CREATE TABLE IF NOT EXISTS `route_variants` (`id` INTEGER NOT NULL, `routeId` INTEGER NOT NULL, `name` TEXT NOT NULL, `shortName` TEXT NOT NULL, `routeNo` TEXT NOT NULL, `startStop` TEXT NOT NULL, `endStop` TEXT NOT NULL, `distanceMeters` REAL NOT NULL, `isOutbound` INTEGER NOT NULL, `runningTimeMinutes` INTEGER NOT NULL, PRIMARY KEY(`routeId`, `id`))")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_route_variants_routeId` ON `route_variants` (`routeId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_route_variants_routeNo` ON `route_variants` (`routeNo`)")

                        db.execSQL("CREATE TABLE IF NOT EXISTS `bus_stops` (`id` INTEGER NOT NULL, `code` TEXT NOT NULL, `name` TEXT NOT NULL, `stopType` TEXT NOT NULL, `zone` TEXT NOT NULL, `ward` TEXT, `addressNo` TEXT NOT NULL, `street` TEXT NOT NULL, `supportDisability` INTEGER NOT NULL, `status` TEXT NOT NULL, `lat` REAL NOT NULL, `lng` REAL NOT NULL, `searchKeywords` TEXT NOT NULL, `routesRaw` TEXT NOT NULL, `normalizedSearch` TEXT NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_bus_stops_code` ON `bus_stops` (`code`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_bus_stops_lat_lng` ON `bus_stops` (`lat`, `lng`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_bus_stops_normalizedSearch` ON `bus_stops` (`normalizedSearch`)")
                        db.execSQL("CREATE VIRTUAL TABLE IF NOT EXISTS `bus_stops_fts` USING FTS4(`name` TEXT NOT NULL, `code` TEXT NOT NULL, `street` TEXT NOT NULL, `zone` TEXT NOT NULL, `normalizedSearch` TEXT NOT NULL, content=`bus_stops`)")

                        db.execSQL("CREATE TABLE IF NOT EXISTS `route_stop_cross_reference` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `routeId` INTEGER NOT NULL, `varId` INTEGER NOT NULL, `stopId` INTEGER NOT NULL, `orderIndex` INTEGER NOT NULL)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_route_stop_cross_reference_routeId_varId` ON `route_stop_cross_reference` (`routeId`, `varId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_route_stop_cross_reference_stopId` ON `route_stop_cross_reference` (`stopId`)")
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_route_stop_cross_reference_routeId_varId_stopId` ON `route_stop_cross_reference` (`routeId`, `varId`, `stopId`)")

                        db.execSQL("CREATE TABLE IF NOT EXISTS `route_paths` (`compositeKey` TEXT NOT NULL, `routeId` INTEGER NOT NULL, `varId` INTEGER NOT NULL, `latsJson` TEXT NOT NULL, `lngsJson` TEXT NOT NULL, `pointCount` INTEGER NOT NULL, `cachedAtTimestamp` INTEGER NOT NULL, PRIMARY KEY(`compositeKey`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `favorite_stops` (`stopId` INTEGER NOT NULL, `addedAtTimestamp` INTEGER NOT NULL, `customNote` TEXT, PRIMARY KEY(`stopId`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `favorite_routes` (`routeId` INTEGER NOT NULL, `addedAtTimestamp` INTEGER NOT NULL, PRIMARY KEY(`routeId`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `sync_metadata` (`syncType` TEXT NOT NULL, `lastSyncTimestamp` INTEGER NOT NULL, `itemCount` INTEGER NOT NULL, `isSuccess` INTEGER NOT NULL, `errorMessage` TEXT, PRIMARY KEY(`syncType`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `static_dataset_metadata` (`id` TEXT NOT NULL, `datasetVersion` TEXT NOT NULL, `datasetCreatedAt` INTEGER NOT NULL, `datasetUpdatedAt` INTEGER NOT NULL, `source` TEXT NOT NULL, `totalRoutes` INTEGER NOT NULL, `totalVariants` INTEGER NOT NULL, `totalStops` INTEGER NOT NULL, `totalPolylines` INTEGER NOT NULL, `checksum` TEXT NOT NULL, `lastSyncStatus` TEXT NOT NULL, `lastErrorMessage` TEXT, PRIMARY KEY(`id`))")

                        // Populate sample user favorites and static entities
                        db.execSQL("INSERT INTO `routes` VALUES (1, '01', 'Bến Thành - Chợ Lớn', '#00A86B', 'Phổ thông', 9000.0, '10 - 15', '05:00 - 22:00', NULL, NULL, NULL, NULL, NULL, '01 ben thanh cho lon')")
                        db.execSQL("INSERT INTO `routes` VALUES (2, '03', 'Bến Thành - Thạnh Xuân', '#007AFF', 'Phổ thông', 18000.0, '12 - 18', '04:30 - 21:00', NULL, NULL, NULL, NULL, NULL, '03 ben thanh thanh xuan')")
                        db.execSQL("INSERT INTO `route_variants` VALUES (1, 1, 'Lượt đi 01', 'Chợ Lớn', '01', 'A', 'B', 9000.0, 1, 40)")
                        db.execSQL("INSERT INTO `route_variants` VALUES (1, 2, 'Lượt đi 03', 'Thạnh Xuân', '03', 'A', 'C', 18000.0, 1, 60)")
                        db.execSQL("INSERT INTO `bus_stops` VALUES (101, 'Q1 001', 'Bến Thành', 'Trạm', 'Quận 1', NULL, '1', 'Lê Lợi', 1, 'Đang khai thác', 10.772, 106.698, 'BT', '01, 03', 'q1 001 ben thanh')")
                        db.execSQL("INSERT INTO `route_stop_cross_reference` (`routeId`, `varId`, `stopId`, `orderIndex`) VALUES (1, 1, 101, 0)")
                        db.execSQL("INSERT INTO `route_stop_cross_reference` (`routeId`, `varId`, `stopId`, `orderIndex`) VALUES (2, 1, 101, 0)")
                        db.execSQL("INSERT INTO `route_paths` VALUES ('1_1', 1, 1, '[10.772,10.751]', '[106.698,106.650]', 2, 1000)")
                        db.execSQL("INSERT INTO `favorite_stops` VALUES (101, 55555, 'My Stop')")
                        db.execSQL("INSERT INTO `favorite_routes` VALUES (1, 66666)")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                })
                .build()
        )
        helper.writableDatabase.close()

        // Open with Room at version 5 using full migration chain — validates Room identity & schema
        val roomDb = Room.databaseBuilder(context, BusTrackerDatabase::class.java, dbName)
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
            .allowMainThreadQueries()
            .build()
        openDb = roomDb

        // Verify existing favorites and static rows survived intact
        val favStops = roomDb.favoriteStopDao().getFavoriteStops().first()
        val favRoutes = roomDb.favoriteRouteDao().getFavoriteRoutes().first()
        assertEquals(1, favStops.size)
        assertEquals(101, favStops[0].id)
        assertEquals(1, favRoutes.size)
        assertEquals(1, favRoutes[0].id)

        // Verify composite-key safe getVariantByRouteAndId
        val varRoute1 = roomDb.routeVariantDao().getVariantByRouteAndId(1, 1)
        val varRoute2 = roomDb.routeVariantDao().getVariantByRouteAndId(2, 1)
        assertNotNull(varRoute1)
        assertNotNull(varRoute2)
        assertEquals("01", varRoute1?.routeNo)
        assertEquals("03", varRoute2?.routeNo)

        // Verify new bulk-read queries
        assertEquals(2, roomDb.routeDao().getAllRoutesOnce().size)
        assertEquals(2, roomDb.routeVariantDao().getAllVariantsOnce().size)
        assertEquals(1, roomDb.busStopDao().getAllStopsOnce().size)
        assertEquals(2, roomDb.busStopDao().getAllRouteStopRefsOnce().size)
        assertEquals(2, roomDb.busStopDao().getRouteVarsForStop(101).size)
        assertEquals(1, roomDb.routePathDao().getAllPathsOnce().size)

        // Verify TimetableCacheDao works on migrated v4 DB
        val now = System.currentTimeMillis()
        roomDb.timetableCacheDao().insertTimetables(
            listOf(
                CachedTimetableEntity("1_1_10", 10, 1, 1, "Chợ Lớn", "40", "10-15", 100, "05:00 - 22:00", "T2-CN", true, now)
            )
        )
        roomDb.timetableCacheDao().insertTrips(
            listOf(
                CachedTripEntity("1_10_500", 500, 1, 10, "05:00", "05:40", now)
            )
        )
        assertEquals(1, roomDb.timetableCacheDao().getTimetablesForRouteOnce(1).size)
        assertEquals(1, roomDb.timetableCacheDao().getTripsForTimetableOnce(1, 10).size)

        // Verify v5 tables exist and accept inserts/queries
        roomDb.vehicleLastSeenDao().upsertAll(
            listOf(
                com.hcmcbustracker.core.database.entity.VehicleLastSeenEntity(
                    normalizedPlate = "51B12345",
                    displayPlate = "51B-123.45",
                    routeId = 1,
                    routeNo = "01",
                    varId = 1,
                    lastStopId = 101,
                    lastStopName = "Bến Thành",
                    lastSeenAtMillis = now,
                    gpsTimestampMillis = now - 5_000L
                )
            )
        )
        assertEquals("01", roomDb.vehicleLastSeenDao().getByNormalizedPlate("51B12345")?.routeNo)
        assertEquals(0, roomDb.corridorSpeedStatDao().count())
        assertEquals(0, roomDb.stopHeadwayStatDao().count())
        assertEquals(0, roomDb.backgroundSyncAuditDao().sumRequestsSince(0L))

        roomDb.close()
        openDb = null
        context.deleteDatabase(dbName)
    }

    @Test
    fun cachedTimetableAndTrips_respectCacheTtl_andRefreshOnExpiry() = runTest {
        val db = Room.inMemoryDatabaseBuilder(context, BusTrackerDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        openDb = db
        val apiService: EbmsApiService = mockk()
        val repo = BusRepositoryImpl(db, apiService, json, context)

        coEvery { apiService.getTimetableByRoute(1) } returns listOf(
            TimetableDto(routeId = 1, routeVarId = 1, timetableId = 10, isCurrent = true, operationTime = "05:00 - 22:00")
        )
        coEvery { apiService.getTripsByTimetable(1, 10) } returns listOf(
            TripDto(routeId = 1, tripId = 1001, timetableId = 10, startTime = "05:00", endTime = "05:40")
        )

        // First fetch hits network and caches
        val tt1 = repo.getCachedOrFetchTimetables(1)
        val tr1 = repo.getCachedOrFetchTrips(1, 10)
        assertTrue(tt1.isSuccess && tt1.getOrNull()?.firstOrNull()?.isCurrent == true)
        assertTrue(tr1.isSuccess && tr1.getOrNull()?.size == 1)

        // Second fetch within TTL hits Room cache without extra API calls
        val tt2 = repo.getCachedOrFetchTimetables(1)
        val tr2 = repo.getCachedOrFetchTrips(1, 10)
        assertTrue(tt2.isSuccess && tr2.isSuccess)
        coVerify(exactly = 1) { apiService.getTimetableByRoute(1) }
        coVerify(exactly = 1) { apiService.getTripsByTimetable(1, 10) }

        // Expired TTL (-1ms forces expiry) triggers fresh network fetch
        val tt3 = repo.getCachedOrFetchTimetables(1, maxCacheAgeMs = -1L)
        assertTrue(tt3.isSuccess)
        coVerify(exactly = 2) { apiService.getTimetableByRoute(1) }
    }
}
