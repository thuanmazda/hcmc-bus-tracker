package com.hcmcbustracker.core.routing.graph

import com.hcmcbustracker.core.routing.geometry.PolylineStopProjector
import com.hcmcbustracker.core.routing.model.StopNode
import kotlin.math.ceil
import kotlin.math.floor

/**
 * Uniform spatial grid index over usable bus stops for fast radius lookups without scanning 6,000+ nodes.
 */
class StopSpatialGrid(
    stops: Collection<StopNode>,
    private val cellSizeDeg: Double = 0.004
) {
    private data class CellKey(val latBucket: Int, val lngBucket: Int)

    private val buckets: Map<CellKey, List<StopNode>>

    init {
        val map = HashMap<CellKey, MutableList<StopNode>>()
        for (stop in stops) {
            if (!stop.isUsableForTransit) continue
            val key = cellFor(stop.lat, stop.lng)
            map.getOrPut(key) { ArrayList() }.add(stop)
        }
        buckets = map
    }

    fun findStopsWithinRadius(
        lat: Double,
        lng: Double,
        radiusMeters: Double
    ): List<Pair<StopNode, Double>> {
        if (!lat.isFinite() || !lng.isFinite() || radiusMeters <= 0.0) return emptyList()

        val degRadius = (radiusMeters / 111_000.0) + cellSizeDeg
        val minLatBucket = floor((lat - degRadius) / cellSizeDeg).toInt()
        val maxLatBucket = ceil((lat + degRadius) / cellSizeDeg).toInt()
        val minLngBucket = floor((lng - degRadius) / cellSizeDeg).toInt()
        val maxLngBucket = ceil((lng + degRadius) / cellSizeDeg).toInt()

        val matches = ArrayList<Pair<StopNode, Double>>()
        for (latB in minLatBucket..maxLatBucket) {
            for (lngB in minLngBucket..maxLngBucket) {
                val cellStops = buckets[CellKey(latB, lngB)] ?: continue
                for (stop in cellStops) {
                    val dist = PolylineStopProjector.haversineMeters(lat, lng, stop.lat, stop.lng)
                    if (dist <= radiusMeters) {
                        matches.add(stop to dist)
                    }
                }
            }
        }
        matches.sortBy { it.second }
        return matches
    }

    private fun cellFor(lat: Double, lng: Double): CellKey {
        return CellKey(
            latBucket = floor(lat / cellSizeDeg).toInt(),
            lngBucket = floor(lng / cellSizeDeg).toInt()
        )
    }
}
