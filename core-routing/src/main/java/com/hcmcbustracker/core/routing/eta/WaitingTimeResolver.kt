package com.hcmcbustracker.core.routing.eta

import com.hcmcbustracker.core.model.LicensePlateNormalizer
import com.hcmcbustracker.core.model.PositionCompensationEngine
import com.hcmcbustracker.core.model.Prediction
import com.hcmcbustracker.core.model.Trip
import com.hcmcbustracker.core.routing.model.EtaConfidence
import com.hcmcbustracker.core.routing.model.RouteScheduleMetadata
import com.hcmcbustracker.core.routing.model.VariantPattern
import com.hcmcbustracker.core.routing.model.VariantStopNode
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max

data class ResolvedWait(
    val waitSeconds: Int?,
    val endTimeMillis: Long?,
    val confidence: EtaConfidence,
    val confidenceReason: String,
    val matchedVehiclePlate: String? = null,
    val gpsAgeSeconds: Long? = null,
    val hadUnreachableEarlierBus: Boolean = false
)

/**
 * Resolves boarding waiting times using strict 4-tier evidence priority:
 * 1. Confirmed live approaching vehicle
 * 2. Valid direct stop real-time prediction (`t`)
 * 3. Verified EBMS terminal timetable departure shifted by stop offset
 * 4. Static operational window contextual fallback (never fabricates exact clock schedules)
 */
@Singleton
class WaitingTimeResolver @Inject constructor() {

    fun resolve(
        routeMeta: RouteScheduleMetadata?,
        variant: VariantPattern,
        boardVStop: VariantStopNode,
        readyToBoardMillis: Long,
        nowMillis: Long,
        transferBufferSeconds: Int,
        liveStopMatch: StopArrivalMatchResult?,
        directPrediction: Prediction?,
        timetableTrips: List<Trip>,
        defaultApproximateWaitSeconds: Int
    ): ResolvedWait {
        val minCatchableMillis = readyToBoardMillis + transferBufferSeconds * 1000L

        // Tier 1: Confirmed live approaching vehicle along variant
        val bestLive = liveStopMatch?.bestCatchableVehicle
        val hadEarlierLive = liveStopMatch?.allApproachingVehicles?.any {
            it.estimatedArrivalTimeMillis < minCatchableMillis
        } == true

        if (bestLive != null) {
            val waitSec = ((bestLive.estimatedArrivalTimeMillis - readyToBoardMillis) / 1000L)
                .toInt()
                .coerceAtLeast(transferBufferSeconds)
            return ResolvedWait(
                waitSeconds = waitSec,
                endTimeMillis = readyToBoardMillis + waitSec * 1000L,
                confidence = bestLive.confidence,
                confidenceReason = bestLive.reason,
                matchedVehiclePlate = bestLive.formattedPlate,
                gpsAgeSeconds = bestLive.gpsAgeSeconds,
                hadUnreachableEarlierBus = hadEarlierLive
            )
        }

        // Tier 2: Valid direct stop real-time prediction (`predictbystopid`)
        var hadEarlierDirect = false
        if (directPrediction != null &&
            directPrediction.routeId == variant.key.routeId &&
            directPrediction.varId == variant.key.varId
        ) {
            val validDirects = directPrediction.vehicles.mapNotNull { vehicle ->
                if (vehicle.status < 0 || !vehicle.distanceMeters.isFinite() || vehicle.distanceMeters < 0.0) {
                    return@mapNotNull null
                }
                val gpsAge = vehicle.getGpsAgeSeconds(nowMillis)
                if (gpsAge < 0L || gpsAge > PositionCompensationEngine.STALE_THRESHOLD_SECONDS) {
                    return@mapNotNull null
                }
                val adjEtaSec = max(0, vehicle.etaSeconds - gpsAge.toInt())
                val arrivalMillis = nowMillis + adjEtaSec * 1000L
                Triple(vehicle, gpsAge, arrivalMillis)
            }.sortedBy { it.third }

            if (validDirects.any { it.third < minCatchableMillis }) {
                hadEarlierDirect = true
            }
            val catchableDirect = validDirects.firstOrNull { it.third >= minCatchableMillis }
            if (catchableDirect != null) {
                val (veh, gpsAge, arrMillis) = catchableDirect
                val waitSec = ((arrMillis - readyToBoardMillis) / 1000L)
                    .toInt()
                    .coerceAtLeast(transferBufferSeconds)
                val confidence = if (
                    gpsAge <= PositionCompensationEngine.MAX_PROJECTION_AGE_SECONDS &&
                    veh.speedKmH > PositionCompensationEngine.MIN_MOVING_SPEED_KMH
                ) {
                    EtaConfidence.LIVE_VEHICLE
                } else {
                    EtaConfidence.APPROXIMATE
                }
                val plate = LicensePlateNormalizer.formatDisplay(veh.plateNumber)
                    .ifBlank { veh.plateNumber }
                return ResolvedWait(
                    waitSeconds = waitSec,
                    endTimeMillis = readyToBoardMillis + waitSec * 1000L,
                    confidence = confidence,
                    confidenceReason = if (confidence == EtaConfidence.LIVE_VEHICLE) {
                        "Dự báo EBMS tại trạm đón (GPS ${gpsAge}s)"
                    } else {
                        "Dự báo tại trạm (tín hiệu trễ ${gpsAge}s hoặc xe đang dừng)"
                    },
                    matchedVehiclePlate = plate.ifBlank { null },
                    gpsAgeSeconds = gpsAge,
                    hadUnreachableEarlierBus = hadEarlierLive || hadEarlierDirect
                )
            }
        }

        // Tier 3: Verified EBMS timetable departure shifted by along-route stop offset
        if (timetableTrips.isNotEmpty()) {
            val zdt = ZonedDateTime.ofInstant(Instant.ofEpochMilli(readyToBoardMillis), VN_ZONE_ID)
            val baseDate = zdt.toLocalDate()
            val candidateArrivals = ArrayList<Long>(timetableTrips.size)

            for (trip in timetableTrips) {
                val parsedHm = parseHourMinute(trip.startTime) ?: continue
                val tripDeparture = baseDate.atTime(parsedHm.first, parsedHm.second)
                    .atZone(VN_ZONE_ID)
                    .toInstant()
                    .toEpochMilli()
                val estStopArrival = tripDeparture + boardVStop.estimatedOffsetSecondsFromStart * 1000L
                if (estStopArrival >= minCatchableMillis) {
                    candidateArrivals.add(estStopArrival)
                }
            }

            val earliestTripArrival = candidateArrivals.minOrNull()
            if (earliestTripArrival != null) {
                val waitSec = ((earliestTripArrival - readyToBoardMillis) / 1000L)
                    .toInt()
                    .coerceAtLeast(transferBufferSeconds)
                return ResolvedWait(
                    waitSeconds = waitSec,
                    endTimeMillis = readyToBoardMillis + waitSec * 1000L,
                    confidence = EtaConfidence.SCHEDULE_BASED,
                    confidenceReason = "Theo lịch xuất bến EBMS và thời gian chạy ước tính đến trạm",
                    matchedVehiclePlate = null,
                    gpsAgeSeconds = null,
                    hadUnreachableEarlierBus = hadEarlierLive || hadEarlierDirect
                )
            }
        }

        // Tier 4: Static operational window context only (never invent exact schedule departures)
        val readyZdt = ZonedDateTime.ofInstant(Instant.ofEpochMilli(readyToBoardMillis), VN_ZONE_ID)
        val readyMinuteOfDay = readyZdt.hour * 60 + readyZdt.minute
        val opWindow = routeMeta?.operatingWindow
        if (opWindow != null && !opWindow.isOperatingAt(readyMinuteOfDay)) {
            return ResolvedWait(
                waitSeconds = null,
                endTimeMillis = null,
                confidence = EtaConfidence.INSUFFICIENT_DATA,
                confidenceReason = "Ngoài khung giờ hoạt động của tuyến",
                matchedVehiclePlate = null,
                gpsAgeSeconds = null,
                hadUnreachableEarlierBus = hadEarlierLive || hadEarlierDirect
            )
        }

        val fallbackWait = defaultApproximateWaitSeconds.coerceAtLeast(transferBufferSeconds)
        return ResolvedWait(
            waitSeconds = fallbackWait,
            endTimeMillis = readyToBoardMillis + fallbackWait * 1000L,
            confidence = EtaConfidence.APPROXIMATE,
            confidenceReason = "Ước lượng theo khung giờ hoạt động (chưa có xe trực tiếp hoặc lịch bến)",
            matchedVehiclePlate = null,
            gpsAgeSeconds = null,
            hadUnreachableEarlierBus = hadEarlierLive || hadEarlierDirect
        )
    }

    companion object {
        private val VN_ZONE_ID = ZoneId.of("Asia/Ho_Chi_Minh")
        private val HM_REGEX = Regex("""(\d{1,2})\s*[:hH]\s*(\d{2})""")

        fun parseHourMinute(raw: String?): Pair<Int, Int>? {
            if (raw.isNullOrBlank()) return null
            val match = HM_REGEX.find(raw) ?: return null
            val hour = match.groupValues[1].toIntOrNull() ?: return null
            val minute = match.groupValues[2].toIntOrNull() ?: return null
            if (hour !in 0..23 || minute !in 0..59) return null
            return hour to minute
        }
    }
}
