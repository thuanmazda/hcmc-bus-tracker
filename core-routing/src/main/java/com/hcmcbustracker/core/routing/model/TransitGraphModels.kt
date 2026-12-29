package com.hcmcbustracker.core.routing.model

import com.hcmcbustracker.core.routing.graph.StopSpatialGrid

/**
 * Geographic point in WGS84 decimal degrees.
 */
data class GeoPoint(
    val lat: Double,
    val lng: Double
) {
    fun isValidInRegion(): Boolean {
        return lat.isFinite() &&
            lng.isFinite() &&
            !(lat == 0.0 && lng == 0.0) &&
            lat in MIN_VALID_LAT..MAX_VALID_LAT &&
            lng in MIN_VALID_LNG..MAX_VALID_LNG
    }

    companion object {
        const val MIN_VALID_LAT = 8.0
        const val MAX_VALID_LAT = 13.0
        const val MIN_VALID_LNG = 104.0
        const val MAX_VALID_LNG = 109.0
    }
}

/**
 * Operational state parsed from EBMS bus stop status field.
 */
enum class StopOperationalStatus {
    ACTIVE,
    NOT_YET_OPERATING,
    SUSPENDED,
    CANCELLED,
    UNKNOWN;

    companion object {
        fun fromRawStatus(raw: String?): StopOperationalStatus {
            val clean = raw?.trim()?.lowercase().orEmpty()
            if (clean.isBlank() || clean == "không có" || clean == "khong co") return UNKNOWN
            return when {
                clean.contains("đã hủy") || clean.contains("da huy") -> CANCELLED
                clean.contains("tạm ngưng") || clean.contains("tam ngung") -> SUSPENDED
                clean.contains("chưa khai thác") || clean.contains("chua khai thac") -> NOT_YET_OPERATING
                clean.contains("đang khai thác") || clean.contains("dang khai thac") -> ACTIVE
                else -> UNKNOWN
            }
        }
    }
}

/**
 * Validated stop vertex in the HCMC transit graph.
 */
data class StopNode(
    val stopId: Int,
    val code: String,
    val name: String,
    val fullAddress: String,
    val zone: String,
    val lat: Double,
    val lng: Double,
    val supportDisability: Boolean,
    val operationalStatus: StopOperationalStatus
) {
    val location: GeoPoint get() = GeoPoint(lat, lng)

    val isUsableForTransit: Boolean
        get() = operationalStatus != StopOperationalStatus.SUSPENDED &&
            operationalStatus != StopOperationalStatus.CANCELLED &&
            location.isValidInRegion()
}

/**
 * Composite variant identifier because EBMS varIds are scoped per routeId, not globally unique.
 */
data class RouteVariantKey(
    val routeId: Int,
    val varId: Int
)

/**
 * Daily operating window in minutes from midnight (0..1440).
 */
data class OperatingWindow(
    val startMinuteOfDay: Int,
    val endMinuteOfDay: Int
) {
    fun isOperatingAt(minuteOfDay: Int): Boolean {
        val m = ((minuteOfDay % 1440) + 1440) % 1440
        return if (startMinuteOfDay <= endMinuteOfDay) {
            m in startMinuteOfDay..endMinuteOfDay
        } else {
            m >= startMinuteOfDay || m <= endMinuteOfDay
        }
    }

    companion object {
        private val TIME_TOKEN_REGEX = Regex("""(\d{1,2})\s*[:hH]\s*(\d{2})""")

        fun parse(raw: String?): OperatingWindow? {
            if (raw.isNullOrBlank()) return null
            val matches = TIME_TOKEN_REGEX.findAll(raw).toList()
            if (matches.size < 2) return null

            val startHour = matches[0].groupValues[1].toIntOrNull() ?: return null
            val startMin = matches[0].groupValues[2].toIntOrNull() ?: return null
            val endHour = matches[1].groupValues[1].toIntOrNull() ?: return null
            val endMin = matches[1].groupValues[2].toIntOrNull() ?: return null

            if (startHour !in 0..23 || startMin !in 0..59) return null
            if (endHour !in 0..24 || endMin !in 0..59) return null
            if (endHour == 24 && endMin > 0) return null

            val startTotal = startHour * 60 + startMin
            val endTotal = endHour * 60 + endMin
            return OperatingWindow(startTotal, endTotal)
        }
    }
}

/**
 * Parsed headway interval range in minutes (e.g., "8 - 20" or "30").
 */
data class HeadwayRange(
    val minMinutes: Int,
    val maxMinutes: Int
) {
    val midpointMinutes: Double
        get() = (minMinutes + maxMinutes) / 2.0

    companion object {
        private val NUMBER_REGEX = Regex("""\d+""")

        fun parse(raw: String?): HeadwayRange? {
            if (raw.isNullOrBlank()) return null
            val positives = NUMBER_REGEX.findAll(raw)
                .mapNotNull { it.value.toIntOrNull() }
                .filter { it > 0 }
                .toList()
            if (positives.isEmpty()) return null
            val minVal = positives.min()
            val maxVal = positives.max()
            return HeadwayRange(minMinutes = minVal, maxMinutes = maxVal)
        }
    }
}

/**
 * Static operational metadata for a bus route.
 */
data class RouteScheduleMetadata(
    val routeId: Int,
    val routeNo: String,
    val routeName: String,
    val colorHex: String?,
    val routeType: String?,
    val operatingWindow: OperatingWindow?,
    val headwayRange: HeadwayRange?,
    val totalTripsText: String?,
    val isSchoolRoute: Boolean,
    val isTouristRoute: Boolean
)

/**
 * A stop positioned along a specific route variant sequence.
 */
data class VariantStopNode(
    val stopId: Int,
    val sequenceIndex: Int,
    val cumulativeDistanceMeters: Double,
    val snapErrorMeters: Double,
    val estimatedOffsetSecondsFromStart: Int
)

/**
 * Directed edge connecting consecutive stops on a route variant.
 */
data class RouteSegmentEdge(
    val routeId: Int,
    val varId: Int,
    val fromStopId: Int,
    val toStopId: Int,
    val fromSequenceIndex: Int,
    val toSequenceIndex: Int,
    val distanceMeters: Double,
    val estimatedTravelSeconds: Int,
    val isApproximateTiming: Boolean
)

/**
 * Ordered operational pattern of a route direction/variant.
 */
data class VariantPattern(
    val key: RouteVariantKey,
    val routeNo: String,
    val routeName: String,
    val shortName: String,
    val isOutbound: Boolean,
    val distanceMeters: Double,
    val runningTimeMinutes: Int,
    val isApproximateTiming: Boolean,
    val stops: List<VariantStopNode>,
    val segments: List<RouteSegmentEdge>,
    val polylinePoints: List<GeoPoint>
) {
    fun indicesOfStop(stopId: Int): List<Int> {
        val result = ArrayList<Int>(2)
        for (i in stops.indices) {
            if (stops[i].stopId == stopId) result.add(i)
        }
        return result
    }
}

enum class TransferType {
    SAME_STOP,
    WALKING_NEARBY
}

/**
 * Transfer link between two distinct stops verified against walking bounds and physical barriers.
 */
data class TransferEdge(
    val fromStopId: Int,
    val toStopId: Int,
    val type: TransferType,
    val straightDistanceMeters: Double,
    val walkingDistanceMeters: Double,
    val walkingTimeSeconds: Int,
    val transferBufferSeconds: Int,
    val isAccessible: Boolean,
    val isPhysicallyReachable: Boolean
)

/**
 * Index entry linking a stopId to every variant pattern occurrence serving it.
 */
data class VariantStopOccurrence(
    val variantKey: RouteVariantKey,
    val sequenceIndex: Int,
    val listIndex: Int
)

enum class GraphValidationSeverity {
    INFO,
    WARNING,
    REJECTED
}

data class GraphValidationIssue(
    val severity: GraphValidationSeverity,
    val code: String,
    val message: String
)

data class GraphBuildConfig(
    val maxTransferWalkStraightMeters: Double = 250.0,
    val walkDetourFactor: Double = 1.28,
    val walkSpeedMetersPerSec: Double = 1.25,
    val sameStopTransferBufferSeconds: Int = 90,
    val walkTransferBufferSeconds: Int = 120,
    val fallbackBusSpeedKmH: Double = 18.0,
    val stopDwellSeconds: Int = 15,
    val spatialGridCellDeg: Double = 0.004
)

data class GraphBuildStats(
    val datasetVersion: String,
    val datasetChecksum: String,
    val totalInputRoutes: Int,
    val totalInputVariants: Int,
    val totalInputStops: Int,
    val usableStopsCount: Int,
    val rejectedStopsCount: Int,
    val activeVariantsCount: Int,
    val rejectedVariantsCount: Int,
    val totalSegmentEdges: Int,
    val totalTransferEdges: Int,
    val blockedByBarrierCount: Int,
    val approximateTimingVariantsCount: Int,
    val buildDurationMs: Long
)

/**
 * Complete validated in-memory HCMC transit network graph used by the journey planner and ETA engine.
 */
data class TransitGraph(
    val datasetVersion: String,
    val datasetChecksum: String,
    val buildTimestampMillis: Long,
    val config: GraphBuildConfig,
    val routesById: Map<Int, RouteScheduleMetadata>,
    val stopsById: Map<Int, StopNode>,
    val variantsByKey: Map<RouteVariantKey, VariantPattern>,
    val variantsServingStop: Map<Int, List<VariantStopOccurrence>>,
    val transfersFromStop: Map<Int, List<TransferEdge>>,
    val spatialIndex: StopSpatialGrid,
    val validationIssues: List<GraphValidationIssue>,
    val stats: GraphBuildStats
)
