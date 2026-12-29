package com.hcmcbustracker.core.database.di

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.hcmcbustracker.core.database.BusTrackerDatabase
import com.hcmcbustracker.core.database.dao.ArrivalWatchConfigDao
import com.hcmcbustracker.core.database.dao.BackgroundSyncAuditDao
import com.hcmcbustracker.core.database.dao.BusStopDao
import com.hcmcbustracker.core.database.dao.CorridorSpeedStatDao
import com.hcmcbustracker.core.database.dao.FavoriteRouteDao
import com.hcmcbustracker.core.database.dao.FavoriteStopDao
import com.hcmcbustracker.core.database.dao.RecentPlaceDao
import com.hcmcbustracker.core.database.dao.RouteDao
import com.hcmcbustracker.core.database.dao.RoutePathDao
import com.hcmcbustracker.core.database.dao.RouteVariantDao
import com.hcmcbustracker.core.database.dao.StaticDatasetMetadataDao
import com.hcmcbustracker.core.database.dao.StopHeadwayStatDao
import com.hcmcbustracker.core.database.dao.SyncMetadataDao
import com.hcmcbustracker.core.database.dao.TimetableCacheDao
import com.hcmcbustracker.core.database.dao.VehicleLastSeenDao
import com.hcmcbustracker.core.database.repository.BusRepository
import com.hcmcbustracker.core.database.repository.BusRepositoryImpl
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS `favorite_routes` (
                `routeId` INTEGER NOT NULL, 
                `addedAtTimestamp` INTEGER NOT NULL, 
                PRIMARY KEY(`routeId`)
            )
        """.trimIndent())
    }
}

val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS `static_dataset_metadata` (
                `id` TEXT NOT NULL,
                `datasetVersion` TEXT NOT NULL,
                `datasetCreatedAt` INTEGER NOT NULL,
                `datasetUpdatedAt` INTEGER NOT NULL,
                `source` TEXT NOT NULL,
                `totalRoutes` INTEGER NOT NULL,
                `totalVariants` INTEGER NOT NULL,
                `totalStops` INTEGER NOT NULL,
                `totalPolylines` INTEGER NOT NULL,
                `checksum` TEXT NOT NULL,
                `lastSyncStatus` TEXT NOT NULL,
                `lastErrorMessage` TEXT,
                PRIMARY KEY(`id`)
            )
        """.trimIndent())

        db.execSQL("""
            CREATE TABLE IF NOT EXISTS `route_variants_new` (
                `id` INTEGER NOT NULL,
                `routeId` INTEGER NOT NULL,
                `name` TEXT NOT NULL,
                `shortName` TEXT NOT NULL,
                `routeNo` TEXT NOT NULL,
                `startStop` TEXT NOT NULL,
                `endStop` TEXT NOT NULL,
                `distanceMeters` REAL NOT NULL,
                `isOutbound` INTEGER NOT NULL,
                `runningTimeMinutes` INTEGER NOT NULL,
                PRIMARY KEY(`routeId`, `id`)
            )
        """.trimIndent())
        val tableCheck = db.query("SELECT name FROM sqlite_master WHERE type='table' AND name='route_variants'")
        val hasOldTable = tableCheck.moveToFirst()
        tableCheck.close()
        if (hasOldTable) {
            db.execSQL("""
                INSERT OR IGNORE INTO `route_variants_new` (
                    `id`, `routeId`, `name`, `shortName`, `routeNo`,
                    `startStop`, `endStop`, `distanceMeters`, `isOutbound`, `runningTimeMinutes`
                )
                SELECT `id`, `routeId`, `name`, `shortName`, `routeNo`,
                       `startStop`, `endStop`, `distanceMeters`, `isOutbound`, `runningTimeMinutes`
                FROM `route_variants`
            """.trimIndent())
            db.execSQL("DROP TABLE `route_variants`")
        }
        db.execSQL("ALTER TABLE `route_variants_new` RENAME TO `route_variants`")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_route_variants_routeId` ON `route_variants` (`routeId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_route_variants_routeNo` ON `route_variants` (`routeNo`)")
    }
}

val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS `cached_timetables` (
                `compositeKey` TEXT NOT NULL,
                `id` INTEGER NOT NULL,
                `routeId` INTEGER NOT NULL,
                `varId` INTEGER NOT NULL,
                `varShortName` TEXT NOT NULL,
                `runningTime` TEXT,
                `headway` TEXT,
                `totalTrip` INTEGER,
                `operationTime` TEXT,
                `applyDates` TEXT,
                `isCurrent` INTEGER NOT NULL,
                `cachedAtMillis` INTEGER NOT NULL,
                PRIMARY KEY(`compositeKey`)
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_cached_timetables_routeId` ON `cached_timetables` (`routeId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_cached_timetables_routeId_varId` ON `cached_timetables` (`routeId`, `varId`)")

        db.execSQL("""
            CREATE TABLE IF NOT EXISTS `cached_trips` (
                `compositeKey` TEXT NOT NULL,
                `id` INTEGER NOT NULL,
                `routeId` INTEGER NOT NULL,
                `timetableId` INTEGER NOT NULL,
                `startTime` TEXT NOT NULL,
                `endTime` TEXT NOT NULL,
                `cachedAtMillis` INTEGER NOT NULL,
                PRIMARY KEY(`compositeKey`)
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_cached_trips_routeId_timetableId` ON `cached_trips` (`routeId`, `timetableId`)")
    }
}

val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS `corridor_speed_stats` (
                `compositeKey` TEXT NOT NULL,
                `routeId` INTEGER NOT NULL,
                `varId` INTEGER NOT NULL,
                `segmentIndex` INTEGER NOT NULL,
                `timeBucket` TEXT NOT NULL,
                `isWeekend` INTEGER NOT NULL,
                `avgSpeedMps` REAL NOT NULL,
                `sampleCount` INTEGER NOT NULL,
                `updatedAtMillis` INTEGER NOT NULL,
                PRIMARY KEY(`compositeKey`)
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_corridor_speed_stats_routeId_varId_timeBucket_isWeekend` ON `corridor_speed_stats` (`routeId`, `varId`, `timeBucket`, `isWeekend`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_corridor_speed_stats_updatedAtMillis` ON `corridor_speed_stats` (`updatedAtMillis`)")

        db.execSQL("""
            CREATE TABLE IF NOT EXISTS `stop_headway_stats` (
                `compositeKey` TEXT NOT NULL,
                `routeId` INTEGER NOT NULL,
                `varId` INTEGER NOT NULL,
                `stopId` INTEGER NOT NULL,
                `timeBucket` TEXT NOT NULL,
                `avgHeadwaySeconds` REAL NOT NULL,
                `sampleCount` INTEGER NOT NULL,
                `lastPlateNumber` TEXT NOT NULL,
                `lastPassedAtMillis` INTEGER NOT NULL,
                `updatedAtMillis` INTEGER NOT NULL,
                PRIMARY KEY(`compositeKey`)
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_stop_headway_stats_routeId_varId_stopId` ON `stop_headway_stats` (`routeId`, `varId`, `stopId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_stop_headway_stats_updatedAtMillis` ON `stop_headway_stats` (`updatedAtMillis`)")

        db.execSQL("""
            CREATE TABLE IF NOT EXISTS `vehicle_last_seen` (
                `normalizedPlate` TEXT NOT NULL,
                `displayPlate` TEXT NOT NULL,
                `routeId` INTEGER NOT NULL,
                `routeNo` TEXT NOT NULL,
                `varId` INTEGER NOT NULL,
                `lastStopId` INTEGER NOT NULL,
                `lastStopName` TEXT NOT NULL,
                `lastSeenAtMillis` INTEGER NOT NULL,
                `gpsTimestampMillis` INTEGER,
                PRIMARY KEY(`normalizedPlate`)
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_vehicle_last_seen_lastSeenAtMillis` ON `vehicle_last_seen` (`lastSeenAtMillis`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_vehicle_last_seen_routeId_varId` ON `vehicle_last_seen` (`routeId`, `varId`)")

        db.execSQL("""
            CREATE TABLE IF NOT EXISTS `arrival_watch_configs` (
                `watchId` TEXT NOT NULL,
                `stopId` INTEGER NOT NULL,
                `stopName` TEXT NOT NULL,
                `routeId` INTEGER NOT NULL,
                `routeNo` TEXT NOT NULL,
                `varId` INTEGER NOT NULL,
                `plateNumber` TEXT NOT NULL,
                `secondaryRouteId` INTEGER,
                `secondaryRouteNo` TEXT,
                `timeThresholdMinutes` INTEGER NOT NULL,
                `distanceThresholdMeters` REAL NOT NULL,
                `soundEnabled` INTEGER NOT NULL,
                `vibrationEnabled` INTEGER NOT NULL,
                `isEnabled` INTEGER NOT NULL,
                `createdAtMillis` INTEGER NOT NULL,
                PRIMARY KEY(`watchId`)
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_arrival_watch_configs_stopId` ON `arrival_watch_configs` (`stopId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_arrival_watch_configs_isEnabled` ON `arrival_watch_configs` (`isEnabled`)")

        db.execSQL("""
            CREATE TABLE IF NOT EXISTS `recent_places` (
                `placeKey` TEXT NOT NULL,
                `placeId` TEXT,
                `stopId` INTEGER,
                `primaryLabel` TEXT NOT NULL,
                `secondaryLabel` TEXT NOT NULL,
                `placeType` TEXT NOT NULL,
                `stopLat` REAL,
                `stopLng` REAL,
                `lastUsedAtMillis` INTEGER NOT NULL,
                PRIMARY KEY(`placeKey`)
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_recent_places_placeType` ON `recent_places` (`placeType`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_recent_places_lastUsedAtMillis` ON `recent_places` (`lastUsedAtMillis`)")

        db.execSQL("""
            CREATE TABLE IF NOT EXISTS `background_sync_audit` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `workerName` TEXT NOT NULL,
                `requestCount` INTEGER NOT NULL,
                `bytesTransferred` INTEGER NOT NULL,
                `succeeded` INTEGER NOT NULL,
                `note` TEXT NOT NULL,
                `recordedAtMillis` INTEGER NOT NULL
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_background_sync_audit_recordedAtMillis` ON `background_sync_audit` (`recordedAtMillis`)")
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    @Binds
    @Singleton
    abstract fun bindBusRepository(impl: BusRepositoryImpl): BusRepository
}

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): BusTrackerDatabase {
        return Room.databaseBuilder(
            context,
            BusTrackerDatabase::class.java,
            BusTrackerDatabase.DATABASE_NAME
        )
        .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
        .build()
    }

    @Provides
    fun provideRouteDao(db: BusTrackerDatabase): RouteDao = db.routeDao()

    @Provides
    fun provideRouteVariantDao(db: BusTrackerDatabase): RouteVariantDao = db.routeVariantDao()

    @Provides
    fun provideBusStopDao(db: BusTrackerDatabase): BusStopDao = db.busStopDao()

    @Provides
    fun provideRoutePathDao(db: BusTrackerDatabase): RoutePathDao = db.routePathDao()

    @Provides
    fun provideFavoriteStopDao(db: BusTrackerDatabase): FavoriteStopDao = db.favoriteStopDao()

    @Provides
    fun provideFavoriteRouteDao(db: BusTrackerDatabase): FavoriteRouteDao = db.favoriteRouteDao()

    @Provides
    fun provideSyncMetadataDao(db: BusTrackerDatabase): SyncMetadataDao = db.syncMetadataDao()

    @Provides
    fun provideStaticDatasetMetadataDao(db: BusTrackerDatabase): StaticDatasetMetadataDao = db.staticDatasetMetadataDao()

    @Provides
    fun provideTimetableCacheDao(db: BusTrackerDatabase): TimetableCacheDao = db.timetableCacheDao()

    @Provides
    fun provideCorridorSpeedStatDao(db: BusTrackerDatabase): CorridorSpeedStatDao = db.corridorSpeedStatDao()

    @Provides
    fun provideStopHeadwayStatDao(db: BusTrackerDatabase): StopHeadwayStatDao = db.stopHeadwayStatDao()

    @Provides
    fun provideVehicleLastSeenDao(db: BusTrackerDatabase): VehicleLastSeenDao = db.vehicleLastSeenDao()

    @Provides
    fun provideArrivalWatchConfigDao(db: BusTrackerDatabase): ArrivalWatchConfigDao = db.arrivalWatchConfigDao()

    @Provides
    fun provideRecentPlaceDao(db: BusTrackerDatabase): RecentPlaceDao = db.recentPlaceDao()

    @Provides
    fun provideBackgroundSyncAuditDao(db: BusTrackerDatabase): BackgroundSyncAuditDao = db.backgroundSyncAuditDao()
}
