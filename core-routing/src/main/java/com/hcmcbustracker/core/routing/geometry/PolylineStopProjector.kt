package com.hcmcbustracker.core.routing.geometry

import com.hcmcbustracker.core.routing.model.GeoPoint
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class PolylineProjection(
    val projectedPoint: GeoPoint,
    val cumulativeDistanceMeters: Double,
    val snapErrorMeters: Double,
    val segmentIndex: Int
)

data class ProjectedStop(
    val stopId: Int,
    val sequenceIndex: Int,
    val cumulativeDistanceMeters: Double,
    val snapErrorMeters: Double
)

/**
 * Pure geometric utilities for projecting stops onto route polylines monotonically
 * and slicing accurate polyline sub-paths between boarding and alighting stops.
 */
object PolylineStopProjector {

    private const val EARTH_RADIUS_METERS = 6371000.0
    private const val METERS_PER_DEG_LAT = 111320.0

    fun haversineMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        if (!lat1.isFinite() || !lng1.isFinite() || !lat2.isFinite() || !lng2.isFinite()) return 0.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2.0) * sin(dLat / 2.0) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLng / 2.0) * sin(dLng / 2.0)
        val c = 2.0 * asin(sqrt(a.coerceIn(0.0, 1.0)))
        return EARTH_RADIUS_METERS * c
    }

    fun haversineMeters(a: GeoPoint, b: GeoPoint): Double =
        haversineMeters(a.lat, a.lng, b.lat, b.lng)

    fun buildCumulativeDistances(points: List<GeoPoint>): DoubleArray {
        if (points.isEmpty()) return DoubleArray(0)
        val cum = DoubleArray(points.size)
        for (i in 1 until points.size) {
            cum[i] = cum[i - 1] + haversineMeters(points[i - 1], points[i])
        }
        return cum
    }

    /**
     * Projects [point] onto [polyline] at or after [minCumulativeDist] using local Cartesian orthogonal projection.
     */
    fun projectPointOntoPolyline(
        polyline: List<GeoPoint>,
        cumDist: DoubleArray,
        point: GeoPoint,
        minCumulativeDist: Double = 0.0
    ): PolylineProjection {
        if (polyline.isEmpty()) {
            return PolylineProjection(point, minCumulativeDist, Double.MAX_VALUE, 0)
        }
        if (polyline.size == 1) {
            val err = haversineMeters(point, polyline[0])
            return PolylineProjection(polyline[0], max(minCumulativeDist, 0.0), err, 0)
        }

        val cosLat = cos(Math.toRadians(point.lat)).coerceAtLeast(0.1)
        val px = point.lng * METERS_PER_DEG_LAT * cosLat
        val py = point.lat * METERS_PER_DEG_LAT

        var bestError = Double.MAX_VALUE
        var bestCumDist = minCumulativeDist
        var bestPoint = polyline.last()
        var bestSegIdx = polyline.lastIndex - 1

        for (i in 0 until polyline.lastIndex) {
            val segStartCum = cumDist[i]
            val segEndCum = cumDist[i + 1]
            if (segEndCum < minCumulativeDist - 1e-6) continue

            val a = polyline[i]
            val b = polyline[i + 1]
            val ax = a.lng * METERS_PER_DEG_LAT * cosLat
            val ay = a.lat * METERS_PER_DEG_LAT
            val bx = b.lng * METERS_PER_DEG_LAT * cosLat
            val by = b.lat * METERS_PER_DEG_LAT

            val dx = bx - ax
            val dy = by - ay
            val lenSq = dx * dx + dy * dy
            val segLen = segEndCum - segStartCum

            val minT = if (segLen > 1e-6 && minCumulativeDist > segStartCum) {
                ((minCumulativeDist - segStartCum) / segLen).coerceIn(0.0, 1.0)
            } else {
                0.0
            }

            val t = if (lenSq <= 1e-9) {
                minT
            } else {
                val rawT = ((px - ax) * dx + (py - ay) * dy) / lenSq
                rawT.coerceIn(minT, 1.0)
            }

            val projLat = a.lat + t * (b.lat - a.lat)
            val projLng = a.lng + t * (b.lng - a.lng)
            val projPoint = GeoPoint(projLat, projLng)
            val projCum = max(minCumulativeDist, segStartCum + t * segLen)
            val err = haversineMeters(point, projPoint)

            val isBetterError = err < bestError - 0.5
            val isTieWithEarlierProgress = err <= bestError + 0.5 && projCum < bestCumDist
            if (isBetterError || isTieWithEarlierProgress) {
                bestError = err
                bestCumDist = projCum
                bestPoint = projPoint
                bestSegIdx = i
            }
        }

        // Fallback if minCumulativeDist slightly exceeded total length due to floating point drift
        if (bestError == Double.MAX_VALUE) {
            val last = polyline.last()
            bestPoint = last
            bestCumDist = max(minCumulativeDist, cumDist.last())
            bestError = haversineMeters(point, last)
            bestSegIdx = polyline.lastIndex - 1
        }

        return PolylineProjection(
            projectedPoint = bestPoint,
            cumulativeDistanceMeters = bestCumDist,
            snapErrorMeters = bestError,
            segmentIndex = bestSegIdx
        )
    }

    /**
     * Projects an ordered stop list [(sequenceIndex, stopId, GeoPoint)] monotonically along [polyline].
     * When [polyline] has fewer than 2 points, falls back to cumulative Haversine distances scaled by [detourFallback].
     */
    fun projectStopsMonotonically(
        polyline: List<GeoPoint>,
        orderedStops: List<Triple<Int, Int, GeoPoint>>,
        detourFallback: Double = 1.28
    ): List<ProjectedStop> {
        if (orderedStops.isEmpty()) return emptyList()

        if (polyline.size < 2) {
            val fallback = ArrayList<ProjectedStop>(orderedStops.size)
            var runningDist = 0.0
            for (idx in orderedStops.indices) {
                val (seqIdx, stopId, pt) = orderedStops[idx]
                if (idx > 0) {
                    runningDist += haversineMeters(orderedStops[idx - 1].third, pt) * detourFallback
                }
                fallback.add(
                    ProjectedStop(
                        stopId = stopId,
                        sequenceIndex = seqIdx,
                        cumulativeDistanceMeters = runningDist,
                        snapErrorMeters = 0.0
                    )
                )
            }
            return fallback
        }

        val cumDist = buildCumulativeDistances(polyline)
        val result = ArrayList<ProjectedStop>(orderedStops.size)
        var currentMinDist = 0.0

        for ((seqIdx, stopId, pt) in orderedStops) {
            val projection = projectPointOntoPolyline(
                polyline = polyline,
                cumDist = cumDist,
                point = pt,
                minCumulativeDist = currentMinDist
            )
            currentMinDist = max(currentMinDist, projection.cumulativeDistanceMeters)
            result.add(
                ProjectedStop(
                    stopId = stopId,
                    sequenceIndex = seqIdx,
                    cumulativeDistanceMeters = currentMinDist,
                    snapErrorMeters = projection.snapErrorMeters
                )
            )
        }
        return result
    }

    /**
     * Extracts the road-accurate polyline slice between [startCumDist] and [endCumDist].
     */
    fun slicePolylineBetween(
        polyline: List<GeoPoint>,
        cumDist: DoubleArray,
        startCumDist: Double,
        endCumDist: Double
    ): List<GeoPoint> {
        if (polyline.size < 2 || cumDist.size != polyline.size) return polyline
        val total = cumDist.last()
        val s = min(startCumDist, endCumDist).coerceIn(0.0, total)
        val e = max(startCumDist, endCumDist).coerceIn(0.0, total)
        if (e - s <= 1e-3) {
            val pt = samplePointAtDistance(polyline, cumDist, s)
            return listOf(pt)
        }

        val sliced = ArrayList<GeoPoint>()
        sliced.add(samplePointAtDistance(polyline, cumDist, s))

        for (i in polyline.indices) {
            val d = cumDist[i]
            if (d > s + 0.5 && d < e - 0.5) {
                sliced.add(polyline[i])
            }
        }

        sliced.add(samplePointAtDistance(polyline, cumDist, e))
        return sliced
    }

    fun samplePointAtDistance(
        polyline: List<GeoPoint>,
        cumDist: DoubleArray,
        targetDist: Double
    ): GeoPoint {
        if (polyline.isEmpty()) return GeoPoint(0.0, 0.0)
        if (polyline.size == 1 || targetDist <= 0.0) return polyline.first()
        val total = cumDist.last()
        if (targetDist >= total) return polyline.last()

        var lo = 0
        var hi = cumDist.lastIndex
        while (lo < hi - 1) {
            val mid = (lo + hi) ushr 1
            if (cumDist[mid] <= targetDist) lo = mid else hi = mid
        }
        val segLen = cumDist[hi] - cumDist[lo]
        if (segLen <= 1e-6) return polyline[lo]
        val fraction = ((targetDist - cumDist[lo]) / segLen).coerceIn(0.0, 1.0)
        return GeoPoint(
            lat = polyline[lo].lat + fraction * (polyline[hi].lat - polyline[lo].lat),
            lng = polyline[lo].lng + fraction * (polyline[hi].lng - polyline[lo].lng)
        )
    }
}
