package com.hcmcbustracker.core.routing.compare

import com.hcmcbustracker.core.model.LatLngPoint
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure geometry helpers for the Compare Routes feature.
 *
 * Everything here is side-effect free and allocation-light so it can be unit tested without a
 * database, a map, or a network. The engine composes these; nothing here reads or writes state.
 */
object RouteOverlapGeometry {

    private const val EARTH_RADIUS_METERS = 6_371_008.8

    /** Great-circle distance in metres between two coordinates. */
    fun haversineMeters(a: LatLngPoint, b: LatLngPoint): Double {
        val lat1 = Math.toRadians(a.lat)
        val lat2 = Math.toRadians(b.lat)
        val dLat = lat2 - lat1
        val dLng = Math.toRadians(b.lng - a.lng)
        val h = sin(dLat / 2).let { it * it } +
            cos(lat1) * cos(lat2) * sin(dLng / 2).let { it * it }
        return 2 * EARTH_RADIUS_METERS * atan2(sqrt(h), sqrt(1 - h))
    }

    /**
     * Total length of a polyline in metres.
     *
     * Returns `null` for a degenerate polyline (fewer than two points) so callers can fall back to
     * a dataset-supplied distance instead of silently reporting `0.0` as a measured value.
     */
    fun polylineLengthMeters(points: List<LatLngPoint>): Double? {
        if (points.size < 2) return null
        var total = 0.0
        for (i in 1 until points.size) {
            total += haversineMeters(points[i - 1], points[i])
        }
        return total
    }

    /**
     * Splits an ordered list of shared stop ids into contiguous runs.
     *
     * A "run" is a maximal sequence of shared stops that are also adjacent on side A's stop
     * sequence. Two shared stops separated on A by at least one non-shared stop start a new run.
     *
     * @param sharedIdsInAOrder shared stop ids, already ordered exactly as they appear on A.
     * @param orderIndexByStopId map of stopId -> position on side A.
     * @return list of runs, each an ordered list of stop ids. Empty when nothing is shared.
     */
    fun splitIntoCorridorRuns(
        sharedIdsInAOrder: List<Int>,
        orderIndexByStopId: Map<Int, Int>
    ): List<List<Int>> {
        if (sharedIdsInAOrder.isEmpty()) return emptyList()
        val runs = mutableListOf<MutableList<Int>>()
        var current = mutableListOf(sharedIdsInAOrder.first())
        for (i in 1 until sharedIdsInAOrder.size) {
            val prev = orderIndexByStopId[current.last()]
            val next = orderIndexByStopId[sharedIdsInAOrder[i]]
            val adjacent = prev != null && next != null && next == prev + 1
            if (adjacent) {
                current.add(sharedIdsInAOrder[i])
            } else {
                runs.add(current)
                current = mutableListOf(sharedIdsInAOrder[i])
            }
        }
        runs.add(current)
        return runs.map { it.toList() }
    }

    /**
     * Jaccard-style overlap ratio over stop sets: |A ∩ B| / |A ∪ B|.
     *
     * Returns `0.0` when the union is empty rather than dividing by zero.
     */
    fun overlapRatio(sharedCount: Int, sizeA: Int, sizeB: Int): Double {
        val union = sizeA + sizeB - sharedCount
        if (union <= 0) return 0.0
        return sharedCount.toDouble() / union.toDouble()
    }

    /** Removes consecutive duplicate coordinates within [epsilonMeters]; keeps endpoints. */
    fun dedupeConsecutive(
        points: List<LatLngPoint>,
        epsilonMeters: Double = 1.0
    ): List<LatLngPoint> {
        if (points.size < 2) return points
        val out = ArrayList<LatLngPoint>(points.size)
        out.add(points.first())
        for (i in 1 until points.size) {
            if (haversineMeters(out.last(), points[i]) > epsilonMeters) {
                out.add(points[i])
            }
        }
        if (out.last() != points.last()) out.add(points.last())
        return out
    }

    /**
     * Best-effort sub-polyline covering the stops in [orderedStopIds], taken from [path].
     *
     * For each stop we find the nearest path vertex, then return the slice of [path] between the
     * first and last matched indices. This is a rendering aid, not a precision claim: it is only
     * used to draw the shared corridor, and callers must label it as approximate when the path is
     * a coarse simplification.
     *
     * Returns an empty list when fewer than two stops can be matched.
     */
    fun corridorSlice(
        path: List<LatLngPoint>,
        orderedStopCoords: List<LatLngPoint>
    ): List<LatLngPoint> {
        if (path.size < 2 || orderedStopCoords.size < 2) return emptyList()
        val indices = orderedStopCoords.map { stop -> nearestVertexIndex(path, stop) }
        val first = indices.minOrNull() ?: return emptyList()
        val last = indices.maxOrNull() ?: return emptyList()
        if (last - first < 1) return emptyList()
        return path.subList(first, last + 1).toList()
    }

    /** Index of the path vertex closest to [target]. Callers must ensure [path] is non-empty. */
    fun nearestVertexIndex(path: List<LatLngPoint>, target: LatLngPoint): Int {
        if (path.isEmpty()) return -1
        var bestIndex = 0
        var bestDistance = Double.MAX_VALUE
        for (i in path.indices) {
            // Cheap planar pre-filter keeps this linear scan affordable on long polylines.
            val dLat = abs(path[i].lat - target.lat)
            val dLng = abs(path[i].lng - target.lng)
            if (dLat > 0.5 || dLng > 0.5) continue
            val d = haversineMeters(path[i], target)
            if (d < bestDistance) {
                bestDistance = d
                bestIndex = i
            }
        }
        return bestIndex
    }
}
