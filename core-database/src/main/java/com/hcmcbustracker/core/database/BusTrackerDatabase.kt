package com.hcmcbustracker.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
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
import com.hcmcbustracker.core.database.entity.ArrivalWatchConfigEntity
import com.hcmcbustracker.core.database.entity.BackgroundSyncAuditEntity
import com.hcmcbustracker.core.database.entity.BusStopEntity
import com.hcmcbustracker.core.database.entity.BusStopFtsEntity
import com.hcmcbustracker.core.database.entity.CachedTimetableEntity
import com.hcmcbustracker.core.database.entity.CachedTripEntity
import com.hcmcbustracker.core.database.entity.CorridorSpeedStatEntity
import com.hcmcbustracker.core.database.entity.FavoriteRouteEntity
import com.hcmcbustracker.core.database.entity.FavoriteStopEntity
import com.hcmcbustracker.core.database.entity.RecentPlaceEntity
import com.hcmcbustracker.core.database.entity.RouteEntity
import com.hcmcbustracker.core.database.entity.RoutePathEntity
import com.hcmcbustracker.core.database.entity.RouteStopCrossReference
import com.hcmcbustracker.core.database.entity.RouteVariantEntity
import com.hcmcbustracker.core.database.entity.StaticDatasetMetadataEntity
import com.hcmcbustracker.core.database.entity.StopHeadwayStatEntity
import com.hcmcbustracker.core.database.entity.SyncMetadataEntity
import com.hcmcbustracker.core.database.entity.VehicleLastSeenEntity

@Database(
    entities = [
        RouteEntity::class,
        RouteVariantEntity::class,
        BusStopEntity::class,
        BusStopFtsEntity::class,
        RouteStopCrossReference::class,
        RoutePathEntity::class,
        FavoriteStopEntity::class,
        FavoriteRouteEntity::class,
        SyncMetadataEntity::class,
        StaticDatasetMetadataEntity::class,
        CachedTimetableEntity::class,
        CachedTripEntity::class,
        // v1.2.1 (Room v5) passive telemetry & watch entities
        CorridorSpeedStatEntity::class,
        StopHeadwayStatEntity::class,
        VehicleLastSeenEntity::class,
        ArrivalWatchConfigEntity::class,
        RecentPlaceEntity::class,
        BackgroundSyncAuditEntity::class
    ],
    version = 5,
    exportSchema = false
)
abstract class BusTrackerDatabase : RoomDatabase() {

    abstract fun routeDao(): RouteDao
    abstract fun routeVariantDao(): RouteVariantDao
    abstract fun busStopDao(): BusStopDao
    abstract fun routePathDao(): RoutePathDao
    abstract fun favoriteStopDao(): FavoriteStopDao
    abstract fun favoriteRouteDao(): FavoriteRouteDao
    abstract fun syncMetadataDao(): SyncMetadataDao
    abstract fun staticDatasetMetadataDao(): StaticDatasetMetadataDao
    abstract fun timetableCacheDao(): TimetableCacheDao

    // v1.2.1 (Room v5) DAOs
    abstract fun corridorSpeedStatDao(): CorridorSpeedStatDao
    abstract fun stopHeadwayStatDao(): StopHeadwayStatDao
    abstract fun vehicleLastSeenDao(): VehicleLastSeenDao
    abstract fun arrivalWatchConfigDao(): ArrivalWatchConfigDao
    abstract fun recentPlaceDao(): RecentPlaceDao
    abstract fun backgroundSyncAuditDao(): BackgroundSyncAuditDao

    companion object {
        const val DATABASE_NAME = "hcmc_bus_tracker.db"
    }
}
