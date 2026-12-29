package com.hcmcbustracker.core.routing.graph

import com.hcmcbustracker.core.routing.model.GeoPoint
import com.hcmcbustracker.core.routing.model.StopNode
import kotlin.math.max
import kotlin.math.min

/**
 * Evaluates whether two geographically close stops are physically reachable on foot.
 */
interface TransferReachabilityChecker {
    fun isReachable(from: StopNode, to: StopNode, straightDistanceMeters: Double): Boolean
}

data class BarrierSegment(
    val name: String,
    val start: GeoPoint,
    val end: GeoPoint
)

/**
 * Prevents impossible pedestrian transfer edges across unbridged HCMC rivers and open canal channels.
 * Coordinates leave gaps at actual bridge crossings (e.g., Cầu Kênh Tẻ, Cầu Calmette, Cầu Khánh Hội, Cầu Thủ Thiêm).
 */
class WaterwayBarrierChecker(
    private val barriers: List<BarrierSegment> = DEFAULT_HCMC_WATERWAY_BARRIERS
) : TransferReachabilityChecker {

    override fun isReachable(from: StopNode, to: StopNode, straightDistanceMeters: Double): Boolean {
        val a = from.location
        val b = to.location
        if (!a.isValidInRegion() || !b.isValidInRegion()) return false
        for (barrier in barriers) {
            if (segmentsIntersect(a, b, barrier.start, barrier.end)) {
                return false
            }
        }
        return true
    }

    companion object {
        val DEFAULT_HCMC_WATERWAY_BARRIERS: List<BarrierSegment> = listOf(
            // Saigon River: Bến Bạch Đằng - Thủ Thiêm open water (south of Ba Son Bridge to District 4 mouth)
            BarrierSegment(
                name = "Saigon River - Bach Dang / Thu Thiem",
                start = GeoPoint(10.7795, 106.7078),
                end = GeoPoint(10.7685, 106.7090)
            ),
            // Saigon River: Thu Thiem Bridge 1 to Sai Gon Bridge open water
            BarrierSegment(
                name = "Saigon River - Thu Thiem to Sai Gon Bridge",
                start = GeoPoint(10.7865, 106.7185),
                end = GeoPoint(10.7975, 106.7245)
            ),
            // Saigon River: Thanh Da - Thao Dien channel
            BarrierSegment(
                name = "Saigon River - Thanh Da / Thao Dien",
                start = GeoPoint(10.8065, 106.7275),
                end = GeoPoint(10.8180, 106.7305)
            ),
            // Kênh Tẻ West: between Cầu Rạch Ông/Him Lam (106.687) and Cầu Kênh Tẻ (106.702)
            BarrierSegment(
                name = "Kenh Te West Channel",
                start = GeoPoint(10.7523, 106.6890),
                end = GeoPoint(10.7523, 106.7005)
            ),
            // Kênh Tẻ East: between Cầu Kênh Tẻ (106.702) and Cầu Tân Thuận (106.718)
            BarrierSegment(
                name = "Kenh Te East Channel",
                start = GeoPoint(10.7525, 106.7038),
                end = GeoPoint(10.7525, 106.7165)
            ),
            // Bến Nghé Canal: between Cầu Nguyễn Văn Cừ (106.6905) and Cầu Ông Lãnh (106.6955)
            BarrierSegment(
                name = "Ben Nghe West Channel",
                start = GeoPoint(10.7575, 106.6915),
                end = GeoPoint(10.7595, 106.6942)
            ),
            // Bến Nghé Canal: between Cầu Mống (106.7022) and Cầu Khánh Hội (106.7060)
            BarrierSegment(
                name = "Ben Nghe East Channel",
                start = GeoPoint(10.7655, 106.7028),
                end = GeoPoint(10.7672, 106.7052)
            )
        )

        /**
         * Exact 2D segment intersection test using cross-product orientation + bounding-box overlap.
         */
        fun segmentsIntersect(p1: GeoPoint, q1: GeoPoint, p2: GeoPoint, q2: GeoPoint): Boolean {
            if (max(p1.lng, q1.lng) < min(p2.lng, q2.lng) - 1e-12 ||
                max(p2.lng, q2.lng) < min(p1.lng, q1.lng) - 1e-12 ||
                max(p1.lat, q1.lat) < min(p2.lat, q2.lat) - 1e-12 ||
                max(p2.lat, q2.lat) < min(p1.lat, q1.lat) - 1e-12
            ) {
                return false
            }

            val o1 = orientation(p1, q1, p2)
            val o2 = orientation(p1, q1, q2)
            val o3 = orientation(p2, q2, p1)
            val o4 = orientation(p2, q2, q1)

            if (o1 != o2 && o3 != o4) return true
            if (o1 == 0 && onSegment(p1, p2, q1)) return true
            if (o2 == 0 && onSegment(p1, q2, q1)) return true
            if (o3 == 0 && onSegment(p2, p1, q2)) return true
            if (o4 == 0 && onSegment(p2, q1, q2)) return true
            return false
        }

        private fun orientation(p: GeoPoint, q: GeoPoint, r: GeoPoint): Int {
            val cross = (q.lat - p.lat) * (r.lng - q.lng) - (q.lng - p.lng) * (r.lat - q.lat)
            return when {
                cross > 1e-12 -> 1
                cross < -1e-12 -> 2
                else -> 0
            }
        }

        private fun onSegment(p: GeoPoint, q: GeoPoint, r: GeoPoint): Boolean {
            return q.lng <= max(p.lng, r.lng) + 1e-12 &&
                q.lng >= min(p.lng, r.lng) - 1e-12 &&
                q.lat <= max(p.lat, r.lat) + 1e-12 &&
                q.lat >= min(p.lat, r.lat) - 1e-12
        }
    }
}
