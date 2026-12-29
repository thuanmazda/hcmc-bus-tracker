package com.hcmcbustracker.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Empirical corridor speed average collected passively from public EBMS responses (zero extra API calls).
 */
@Entity(
    tableName = "corridor_speed_stats",
    indices = [
        Index(value = ["routeId", "varId", "timeBucket", "isWeekend"]),
        Index(value = ["updatedAtMillis"])
    ]
)
data class CorridorSpeedStatEntity(
    @PrimaryKey val compositeKey: String, // "${routeId}_${varId}_${segmentIndex}_${timeBucket}_${isWeekend}"
    val routeId: Int,
    val varId: Int,
    val segmentIndex: Int,
    val timeBucket: String,
    val isWeekend: Boolean,
    val avgSpeedMps: Double,
    val sampleCount: Int,
    val updatedAtMillis: Long
)

/**
 * Empirical stop-level headway interval between consecutive distinct vehicles on the same variant.
 */
@Entity(
    tableName = "stop_headway_stats",
    indices = [
        Index(value = ["routeId", "varId", "stopId"]),
        Index(value = ["updatedAtMillis"])
    ]
)
data class StopHeadwayStatEntity(
    @PrimaryKey val compositeKey: String, // "${routeId}_${varId}_${stopId}_${timeBucket}"
    val routeId: Int,
    val varId: Int,
    val stopId: Int,
    val timeBucket: String,
    val avgHeadwaySeconds: Double,
    val sampleCount: Int,
    val lastPlateNumber: String,
    val lastPassedAtMillis: Long,
    val updatedAtMillis: Long
)

/**
 * Last observed public vehicle snapshot (24h TTL) backing honest LAST KNOWN display on VehicleTrackingScreen.
 */
@Entity(
    tableName = "vehicle_last_seen",
    indices = [
        Index(value = ["lastSeenAtMillis"]),
        Index(value = ["routeId", "varId"])
    ]
)
data class VehicleLastSeenEntity(
    @PrimaryKey val normalizedPlate: String,
    val displayPlate: String,
    val routeId: Int,
    val routeNo: String,
    val varId: Int,
    val lastStopId: Int,
    val lastStopName: String,
    val lastSeenAtMillis: Long,
    val gpsTimestampMillis: Long?
)

/**
 * Persisted arrival alert watch rule (single route/stop, specific plate, or dual-route stop watch).
 */
@Entity(
    tableName = "arrival_watch_configs",
    indices = [
        Index(value = ["stopId"]),
        Index(value = ["isEnabled"])
    ]
)
data class ArrivalWatchConfigEntity(
    @PrimaryKey val watchId: String,
    val stopId: Int,
    val stopName: String,
    val routeId: Int,
    val routeNo: String,
    val varId: Int,
    val plateNumber: String,
    val secondaryRouteId: Int?,
    val secondaryRouteNo: String?,
    val timeThresholdMinutes: Int,
    val distanceThresholdMeters: Double,
    val soundEnabled: Boolean,
    val vibrationEnabled: Boolean,
    val isEnabled: Boolean,
    val createdAtMillis: Long
)

/**
 * Recent or pinned places (Home/Work) for Journey Planner.
 * Google Places entries persist `placeId` and user-visible labels only (never lat/lng), per Google Maps ToS §3.2.3.
 */
@Entity(
    tableName = "recent_places",
    indices = [
        Index(value = ["placeType"]),
        Index(value = ["lastUsedAtMillis"])
    ]
)
data class RecentPlaceEntity(
    @PrimaryKey val placeKey: String,
    val placeId: String?,
    val stopId: Int?,
    val primaryLabel: String,
    val secondaryLabel: String,
    val placeType: String,
    val stopLat: Double?,
    val stopLng: Double?,
    val lastUsedAtMillis: Long
)

/**
 * Rolling 7-day audit trail of background optimization workers for transparent display in Settings.
 */
@Entity(
    tableName = "background_sync_audit",
    indices = [Index(value = ["recordedAtMillis"])]
)
data class BackgroundSyncAuditEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val workerName: String,
    val requestCount: Int,
    val bytesTransferred: Long,
    val succeeded: Boolean,
    val note: String,
    val recordedAtMillis: Long
)
