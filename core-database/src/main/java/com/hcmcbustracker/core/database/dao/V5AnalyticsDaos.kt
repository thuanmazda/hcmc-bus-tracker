package com.hcmcbustracker.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.hcmcbustracker.core.database.entity.ArrivalWatchConfigEntity
import com.hcmcbustracker.core.database.entity.BackgroundSyncAuditEntity
import com.hcmcbustracker.core.database.entity.CorridorSpeedStatEntity
import com.hcmcbustracker.core.database.entity.RecentPlaceEntity
import com.hcmcbustracker.core.database.entity.StopHeadwayStatEntity
import com.hcmcbustracker.core.database.entity.VehicleLastSeenEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CorridorSpeedStatDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<CorridorSpeedStatEntity>)

    @Query("SELECT * FROM corridor_speed_stats WHERE compositeKey = :key LIMIT 1")
    suspend fun getByKey(key: String): CorridorSpeedStatEntity?

    @Query("""
        SELECT * FROM corridor_speed_stats
        WHERE routeId = :routeId AND varId = :varId AND timeBucket = :timeBucket AND isWeekend = :isWeekend
    """)
    suspend fun getForVariantBucket(
        routeId: Int,
        varId: Int,
        timeBucket: String,
        isWeekend: Boolean
    ): List<CorridorSpeedStatEntity>

    @Query("SELECT COUNT(*) FROM corridor_speed_stats")
    suspend fun count(): Int

    @Query("DELETE FROM corridor_speed_stats WHERE updatedAtMillis < :cutoffMillis")
    suspend fun pruneOlderThan(cutoffMillis: Long): Int

    @Query("DELETE FROM corridor_speed_stats")
    suspend fun clearAll()
}

@Dao
interface StopHeadwayStatDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<StopHeadwayStatEntity>)

    @Query("SELECT * FROM stop_headway_stats WHERE compositeKey = :key LIMIT 1")
    suspend fun getByKey(key: String): StopHeadwayStatEntity?

    @Query("""
        SELECT * FROM stop_headway_stats
        WHERE routeId = :routeId AND varId = :varId AND stopId = :stopId AND timeBucket = :timeBucket
        LIMIT 1
    """)
    suspend fun getForStopBucket(
        routeId: Int,
        varId: Int,
        stopId: Int,
        timeBucket: String
    ): StopHeadwayStatEntity?

    @Query("SELECT COUNT(*) FROM stop_headway_stats")
    suspend fun count(): Int

    @Query("DELETE FROM stop_headway_stats WHERE updatedAtMillis < :cutoffMillis")
    suspend fun pruneOlderThan(cutoffMillis: Long): Int

    @Query("DELETE FROM stop_headway_stats")
    suspend fun clearAll()
}

@Dao
interface VehicleLastSeenDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<VehicleLastSeenEntity>)

    @Query("SELECT * FROM vehicle_last_seen WHERE normalizedPlate = :normalizedPlate LIMIT 1")
    suspend fun getByNormalizedPlate(normalizedPlate: String): VehicleLastSeenEntity?

    @Query("SELECT * FROM vehicle_last_seen WHERE normalizedPlate = :normalizedPlate LIMIT 1")
    fun observeByNormalizedPlate(normalizedPlate: String): Flow<VehicleLastSeenEntity?>

    @Query("SELECT COUNT(*) FROM vehicle_last_seen")
    suspend fun count(): Int

    @Query("DELETE FROM vehicle_last_seen WHERE lastSeenAtMillis < :cutoffMillis")
    suspend fun pruneOlderThan(cutoffMillis: Long): Int

    @Query("DELETE FROM vehicle_last_seen")
    suspend fun clearAll()
}

@Dao
interface ArrivalWatchConfigDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: ArrivalWatchConfigEntity)

    @Query("SELECT * FROM arrival_watch_configs ORDER BY createdAtMillis DESC")
    fun observeAll(): Flow<List<ArrivalWatchConfigEntity>>

    @Query("SELECT * FROM arrival_watch_configs WHERE isEnabled = 1 ORDER BY createdAtMillis DESC")
    suspend fun getEnabledOnce(): List<ArrivalWatchConfigEntity>

    @Query("DELETE FROM arrival_watch_configs WHERE watchId = :watchId")
    suspend fun deleteById(watchId: String)

    @Query("DELETE FROM arrival_watch_configs")
    suspend fun clearAll()
}

@Dao
interface RecentPlaceDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: RecentPlaceEntity)

    @Query("SELECT * FROM recent_places ORDER BY CASE WHEN placeType IN ('HOME_PIN','WORK_PIN') THEN 0 ELSE 1 END, lastUsedAtMillis DESC LIMIT :limit")
    fun observeRecent(limit: Int = 20): Flow<List<RecentPlaceEntity>>

    @Query("SELECT * FROM recent_places WHERE placeType = :type LIMIT 1")
    suspend fun getPinnedByType(type: String): RecentPlaceEntity?

    @Query("DELETE FROM recent_places WHERE placeKey = :placeKey")
    suspend fun deleteByKey(placeKey: String)

    @Query("DELETE FROM recent_places WHERE placeType NOT IN ('HOME_PIN','WORK_PIN')")
    suspend fun clearNonPinned()
}

@Dao
interface BackgroundSyncAuditDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: BackgroundSyncAuditEntity)

    @Query("SELECT COALESCE(SUM(requestCount), 0) FROM background_sync_audit WHERE recordedAtMillis >= :sinceMillis")
    suspend fun sumRequestsSince(sinceMillis: Long): Int

    @Query("SELECT COALESCE(SUM(bytesTransferred), 0) FROM background_sync_audit WHERE recordedAtMillis >= :sinceMillis")
    suspend fun sumBytesSince(sinceMillis: Long): Long

    @Query("SELECT * FROM background_sync_audit ORDER BY recordedAtMillis DESC LIMIT 1")
    suspend fun getLatest(): BackgroundSyncAuditEntity?

    @Query("DELETE FROM background_sync_audit WHERE recordedAtMillis < :cutoffMillis")
    suspend fun pruneOlderThan(cutoffMillis: Long): Int

    @Query("DELETE FROM background_sync_audit")
    suspend fun clearAll()
}
