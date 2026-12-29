package com.hcmcbustracker.core.routing.model

/**
 * Represents an origin or destination location selected by the user.
 */
sealed class JourneyLocation {
    abstract val coordinates: GeoPoint
    abstract val displayName: String

    data class CurrentGps(
        val lat: Double,
        val lng: Double,
        val label: String = "Vị trí hiện tại"
    ) : JourneyLocation() {
        override val coordinates: GeoPoint get() = GeoPoint(lat, lng)
        override val displayName: String get() = label
    }

    data class BusStopLocation(
        val stopId: Int,
        val stopName: String,
        val lat: Double,
        val lng: Double
    ) : JourneyLocation() {
        override val coordinates: GeoPoint get() = GeoPoint(lat, lng)
        override val displayName: String get() = stopName
    }

    data class MapPoint(
        val lat: Double,
        val lng: Double,
        val label: String = "Điểm chọn trên bản đồ"
    ) : JourneyLocation() {
        override val coordinates: GeoPoint get() = GeoPoint(lat, lng)
        override val displayName: String get() = label
    }

    data class AddressPoint(
        val name: String,
        val address: String,
        val lat: Double,
        val lng: Double
    ) : JourneyLocation() {
        override val coordinates: GeoPoint get() = GeoPoint(lat, lng)
        override val displayName: String get() = name
    }
}

enum class JourneySortOption(val labelVi: String) {
    FASTEST("Nhanh nhất"),
    FEWEST_TRANSFERS("Ít đổi tuyến"),
    LEAST_WALKING("Ít đi bộ"),
    EARLIEST_ARRIVAL("Đến sớm nhất")
}

enum class EtaConfidence(val labelVi: String) {
    LIVE_VEHICLE("Xe trực tiếp"),
    SCHEDULE_BASED("Theo lịch trình"),
    APPROXIMATE("Ước lượng"),
    INSUFFICIENT_DATA("Thiếu dữ liệu")
}

enum class TransferRisk(val labelVi: String) {
    COMFORTABLE("Dư dả thời gian"),
    TIGHT("Chuyển tuyến gấp"),
    MISSED_CONNECTION("Nguy cơ trễ chuyến"),
    UNKNOWN("Chưa rõ")
}

data class JourneySearchConstraints(
    val departureTimeMillis: Long = System.currentTimeMillis(),
    val maxTransfers: Int = 2,
    val maxAccessWalkMeters: Double = 800.0,
    val maxEgressWalkMeters: Double = 800.0,
    val maxTransferWalkMeters: Double = 320.0,
    val maxResults: Int = 8,
    val sortBy: JourneySortOption = JourneySortOption.FASTEST,
    val requireAccessibleStops: Boolean = false,
    val includeSchoolRoutes: Boolean = false,
    val includeTouristRoutes: Boolean = false,
    val walkSpeedMetersPerSec: Double = 1.25,
    val respectOperatingHours: Boolean = true,
    val candidateOriginStopsLimit: Int = 10,
    val candidateDestinationStopsLimit: Int = 10
)

data class IntermediateStopEstimate(
    val stopId: Int,
    val stopName: String,
    val stopCode: String,
    val sequenceIndex: Int,
    val lat: Double,
    val lng: Double,
    val cumulativeDistanceFromBoardMeters: Double,
    val estimatedArrivalMillis: Long,
    val offsetFromBoardSeconds: Int
)

data class UpcomingBusDeparture(
    val departureTimeMillis: Long,
    val waitSeconds: Int,
    val plateNumber: String? = null,
    val distanceMeters: Double? = null,
    val confidence: EtaConfidence = EtaConfidence.LIVE_VEHICLE,
    val gpsAgeSeconds: Long? = null
)

sealed class JourneyLeg {
    data class WalkLeg(
        val fromName: String,
        val toName: String,
        val fromPoint: GeoPoint,
        val toPoint: GeoPoint,
        val straightDistanceMeters: Double,
        val distanceMeters: Double,
        val durationSeconds: Int,
        val startTimeMillis: Long,
        val endTimeMillis: Long,
        val isTransferWalk: Boolean,
        val fromStopId: Int? = null,
        val toStopId: Int? = null
    ) : JourneyLeg()

    data class WaitLeg(
        val atStopId: Int,
        val atStopName: String,
        val nextRouteId: Int,
        val nextRouteNo: String,
        val nextVarId: Int,
        val isInitialWait: Boolean,
        val waitSeconds: Int?,
        val transferBufferSeconds: Int,
        val startTimeMillis: Long,
        val endTimeMillis: Long?,
        val confidence: EtaConfidence,
        val confidenceReason: String,
        val transferRisk: TransferRisk = TransferRisk.UNKNOWN,
        val matchedVehiclePlate: String? = null,
        val gpsAgeSeconds: Long? = null,
        val upcomingDepartures: List<UpcomingBusDeparture> = emptyList()
    ) : JourneyLeg()

    data class BusLeg(
        val routeId: Int,
        val routeNo: String,
        val routeName: String,
        val routeColorHex: String?,
        val varId: Int,
        val variantShortName: String,
        val boardingStopId: Int,
        val boardingStopName: String,
        val boardingStopCode: String,
        val alightingStopId: Int,
        val alightingStopName: String,
        val alightingStopCode: String,
        val boardingSequenceIndex: Int,
        val alightingSequenceIndex: Int,
        val stopCount: Int,
        val intermediateStops: List<IntermediateStopEstimate>,
        val rideDistanceMeters: Double,
        val rideDurationSeconds: Int,
        val departureTimeMillis: Long,
        val arrivalTimeMillis: Long,
        val polylinePoints: List<GeoPoint>,
        val confidence: EtaConfidence,
        val matchedVehiclePlate: String? = null,
        val gpsAgeSeconds: Long? = null,
        val upcomingDepartures: List<UpcomingBusDeparture> = emptyList()
    ) : JourneyLeg()
}

data class JourneyItinerary(
    val id: String,
    val legs: List<JourneyLeg>,
    val busRouteNos: List<String>,
    val transferCount: Int,
    val transferStopNames: List<String>,
    val totalWalkDistanceMeters: Double,
    val accessWalkSeconds: Int,
    val initialWaitSeconds: Int,
    val totalBusRideSeconds: Int,
    val totalTransferWalkSeconds: Int,
    val totalTransferWaitSeconds: Int,
    val egressWalkSeconds: Int,
    val totalDurationSeconds: Int,
    val departureTimeMillis: Long,
    val arrivalTimeMillis: Long,
    val overallConfidence: EtaConfidence,
    val routePatternSignature: String
) {
    val totalWaitSeconds: Int
        get() = initialWaitSeconds + totalTransferWaitSeconds

    val busLegs: List<JourneyLeg.BusLeg>
        get() = legs.filterIsInstance<JourneyLeg.BusLeg>()

    val walkLegs: List<JourneyLeg.WalkLeg>
        get() = legs.filterIsInstance<JourneyLeg.WalkLeg>()

    val waitLegs: List<JourneyLeg.WaitLeg>
        get() = legs.filterIsInstance<JourneyLeg.WaitLeg>()
}

data class JourneySearchResult(
    val itineraries: List<JourneyItinerary>,
    val totalFeasibleFound: Int,
    val hasMoreAlternatives: Boolean,
    val searchDurationMs: Long,
    val constraints: JourneySearchConstraints,
    val notices: List<String> = emptyList()
)
