package com.hcmcbustracker.core.routing.compare

import com.hcmcbustracker.core.database.repository.BusRepository
import com.hcmcbustracker.core.model.BusStop
import com.hcmcbustracker.core.model.LatLngPoint
import com.hcmcbustracker.core.model.Route
import com.hcmcbustracker.core.model.RoutePath
import com.hcmcbustracker.core.model.RouteVariant
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

/**
 * Computes a side-by-side comparison of two bus routes.
 *
 * Design constraints that are enforced here rather than in the UI:
 *
 *  1. **No invented data.** Every displayed value is either read from the dataset or computed from
 *     geometry we actually have. Anything absent becomes [ComparisonConfidence.UNAVAILABLE] with a
 *     warning, never a plausible-looking placeholder.
 *  2. **No fares, no per-stop schedules.** The dataset does not carry structured fares (tickets are
 *     operator free text) and carries no stop-level times, so this engine does not attempt either.
 *  3. **Measured is labelled measured.** Polyline lengths we compute are marked MEASURED; the
 *     operator's published distance is marked DECLARED and takes precedence.
 *
 * The engine is stateless and safe to call concurrently.
 */
@Singleton
class RouteComparisonEngine @Inject constructor(
    private val repository: BusRepository
) {

    suspend fun compare(request: RouteComparisonRequest): RouteComparisonResult {
        val warnings = mutableListOf<String>()

        val routeA = repository.getRouteById(request.routeA).first()
            ?: return failure(request, "Route ${request.routeA} was not found in the dataset.")
        val routeB = if (request.routeB == request.routeA && request.varB == request.varA) {
            routeA
        } else {
            repository.getRouteById(request.routeB).first()
                ?: return failure(request, "Route ${request.routeB} was not found in the dataset.")
        }

        val varA = resolveVariant(request.routeA, request.varA)
            ?: return failure(request, "Route ${routeA.routeNo} has no usable direction data.")
        val varB = resolveVariant(request.routeB, request.varB)
            ?: return failure(request, "Route ${routeB.routeNo} has no usable direction data.")

        val stopsA = repository.getStopsForRouteVar(varA.routeId, varA.id).first()
        val stopsB = if (varA.routeId == varB.routeId && varA.id == varB.id) {
            stopsA
        } else {
            repository.getStopsForRouteVar(varB.routeId, varB.id).first()
        }

        if (stopsA.isEmpty()) warnings += "Route ${routeA.routeNo} has no stop sequence in the dataset."
        if (stopsB.isEmpty()) warnings += "Route ${routeB.routeNo} has no stop sequence in the dataset."

        val polylineA = loadPolyline(varA, warnings, routeA.routeNo)
        val polylineB = if (varA == varB) polylineA else loadPolyline(varB, warnings, routeB.routeNo)

        val sideA = buildSide(routeA, varA, stopsA, polylineA)
        val sideB = buildSide(routeB, varB, stopsB, polylineB)

        val comparedStops = buildComparedStops(stopsA, stopsB)
        val sharedIdsInAOrder = comparedStops
            .filter { it.relation == StopRelation.SHARED }
            .mapNotNull { it.orderIndexA?.let { idx -> idx to it.stopId } }
            .sortedBy { it.first }
            .map { it.second }

        val orderIndexByA = comparedStops
            .mapNotNull { cs -> cs.orderIndexA?.let { cs.stopId to it } }
            .toMap()

        val corridors = buildCorridors(sharedIdsInAOrder, orderIndexByA, comparedStops, stopsA, polylineA)

        val sharedCount = comparedStops.count { it.relation == StopRelation.SHARED }
        val uniqueA = comparedStops.count { it.relation == StopRelation.UNIQUE_A }
        val uniqueB = comparedStops.count { it.relation == StopRelation.UNIQUE_B }

        val metrics = buildMetrics(sideA, sideB, sharedCount, uniqueA, uniqueB)

        if (!sideA.hasGeometry) warnings += "Map geometry is unavailable for route ${routeA.routeNo}."
        if (!sideB.hasGeometry) warnings += "Map geometry is unavailable for route ${routeB.routeNo}."

        return RouteComparisonResult(
            request = request.copy(varA = varA.id, varB = varB.id),
            sideA = sideA,
            sideB = sideB,
            comparedStops = comparedStops,
            corridors = corridors,
            metrics = metrics,
            sharedStopCount = sharedCount,
            uniqueToACount = uniqueA,
            uniqueToBCount = uniqueB,
            overlapRatio = RouteOverlapGeometry.overlapRatio(sharedCount, stopsA.size, stopsB.size),
            warnings = warnings
        )
    }

    // ---------------------------------------------------------------------------------------
    // Variant / geometry resolution
    // ---------------------------------------------------------------------------------------

    private suspend fun resolveVariant(routeId: Int, requestedVarId: Int): RouteVariant? {
        val variants = repository.getVariantsForRoute(routeId).first()
        if (variants.isEmpty()) return null
        if (requestedVarId >= 0) {
            variants.firstOrNull { it.id == requestedVarId }?.let { return it }
        }
        // Deterministic default: prefer the outbound variant, then the lowest id.
        return variants.filter { it.isOutbound }.minByOrNull { it.id } ?: variants.minByOrNull { it.id }
    }

    private suspend fun loadPolyline(
        variant: RouteVariant,
        warnings: MutableList<String>,
        routeNo: String
    ): List<LatLngPoint> {
        val path: RoutePath? = repository.getRoutePath(variant.routeId, variant.id).first()
        val points = path?.points.orEmpty()
        if (points.size < 2) {
            warnings += "No alignment published for route $routeNo (${variant.shortName})."
            return emptyList()
        }
        return RouteOverlapGeometry.dedupeConsecutive(points)
    }

    private fun buildSide(
        route: Route,
        variant: RouteVariant,
        stops: List<BusStop>,
        polyline: List<LatLngPoint>
    ): ComparisonSide = ComparisonSide(
        routeId = route.id,
        varId = variant.id,
        routeNo = route.routeNo,
        routeName = route.name,
        variantName = variant.shortName.ifBlank { variant.name },
        isOutbound = variant.isOutbound,
        stopCount = stops.size,
        polyline = polyline,
        distanceMetersDeclared = route.distanceMeters ?: variant.distanceMeters.takeIf { it > 0 },
        distanceMetersMeasured = RouteOverlapGeometry.polylineLengthMeters(polyline),
        runningTimeMinutes = variant.runningTimeMinutes.takeIf { it > 0 },
        headway = route.headway?.takeIf { it.isNotBlank() },
        operationTime = route.operationTime?.takeIf { it.isNotBlank() },
        totalTrips = route.totalTrips?.takeIf { it.isNotBlank() }
    )

    // ---------------------------------------------------------------------------------------
    // Stop relation
    // ---------------------------------------------------------------------------------------

    private fun buildComparedStops(
        stopsA: List<BusStop>,
        stopsB: List<BusStop>
    ): List<ComparedStop> {
        val indexBById = HashMap<Int, Int>(stopsB.size * 2)
        stopsB.forEachIndexed { i, s -> if (!indexBById.containsKey(s.id)) indexBById[s.id] = i }

        val out = ArrayList<ComparedStop>(stopsA.size + stopsB.size)
        val seen = HashSet<Int>(stopsA.size * 2)

        stopsA.forEachIndexed { i, s ->
            if (!seen.add(s.id)) return@forEachIndexed
            val j = indexBById[s.id]
            out += ComparedStop(
                stopId = s.id,
                code = s.code,
                name = s.name,
                lat = s.lat,
                lng = s.lng,
                relation = if (j != null) StopRelation.SHARED else StopRelation.UNIQUE_A,
                orderIndexA = i,
                orderIndexB = j
            )
        }

        val indexAById = HashMap<Int, Int>(stopsA.size * 2)
        stopsA.forEachIndexed { i, s -> if (!indexAById.containsKey(s.id)) indexAById[s.id] = i }

        stopsB.forEachIndexed { j, s ->
            if (!seen.add(s.id)) return@forEachIndexed
            out += ComparedStop(
                stopId = s.id,
                code = s.code,
                name = s.name,
                lat = s.lat,
                lng = s.lng,
                relation = StopRelation.UNIQUE_B,
                orderIndexA = indexAById[s.id],
                orderIndexB = j
            )
        }
        return out
    }

    // ---------------------------------------------------------------------------------------
    // Corridors
    // ---------------------------------------------------------------------------------------

    private fun buildCorridors(
        sharedIdsInAOrder: List<Int>,
        orderIndexByA: Map<Int, Int>,
        comparedStops: List<ComparedStop>,
        stopsA: List<BusStop>,
        polylineA: List<LatLngPoint>
    ): List<SharedCorridor> {
        val runs = RouteOverlapGeometry.splitIntoCorridorRuns(sharedIdsInAOrder, orderIndexByA)
        if (runs.isEmpty()) return emptyList()
        val byId = comparedStops.associateBy { it.stopId }

        return runs.map { run ->
            val names = run.mapNotNull { byId[it]?.name }
            val coords = run.mapNotNull { id -> byId[id]?.let { LatLngPoint(it.lat, it.lng) } }
            val slice = if (polylineA.size >= 2 && coords.size >= 2) {
                RouteOverlapGeometry.corridorSlice(polylineA, coords)
            } else {
                emptyList()
            }
            SharedCorridor(
                stopIds = run,
                stopNames = names,
                polyline = slice,
                lengthMetersMeasured = RouteOverlapGeometry.polylineLengthMeters(slice)
            )
        }
    }

    // ---------------------------------------------------------------------------------------
    // Metrics
    // ---------------------------------------------------------------------------------------

    private fun buildMetrics(
        a: ComparisonSide,
        b: ComparisonSide,
        shared: Int,
        uniqueA: Int,
        uniqueB: Int
    ): List<ComparisonMetric> {
        val out = mutableListOf<ComparisonMetric>()

        out += ComparisonMetric(
            key = "stops",
            label = "Stops served",
            rawTextA = a.stopCount.toString(),
            rawTextB = b.stopCount.toString(),
            confidence = if (a.stopCount > 0 && b.stopCount > 0) {
                ComparisonConfidence.MEASURED
            } else {
                ComparisonConfidence.UNAVAILABLE
            },
            numericA = a.stopCount.toDouble().takeIf { a.stopCount > 0 },
            numericB = b.stopCount.toDouble().takeIf { b.stopCount > 0 },
            unit = "stops"
        )

        out += ComparisonMetric(
            key = "shared_stops",
            label = "Shared stops",
            rawTextA = shared.toString(),
            rawTextB = shared.toString(),
            confidence = ComparisonConfidence.DERIVED,
            numericA = shared.toDouble(),
            numericB = shared.toDouble(),
            unit = "stops"
        )

        out += ComparisonMetric(
            key = "unique_stops",
            label = "Stops unique to each route",
            rawTextA = uniqueA.toString(),
            rawTextB = uniqueB.toString(),
            confidence = ComparisonConfidence.DERIVED,
            numericA = uniqueA.toDouble(),
            numericB = uniqueB.toDouble(),
            unit = "stops"
        )

        val distA = a.effectiveDistanceMeters
        val distB = b.effectiveDistanceMeters
        val distConfidence = when {
            a.effectiveDistanceConfidence == ComparisonConfidence.DECLARED &&
                b.effectiveDistanceConfidence == ComparisonConfidence.DECLARED ->
                ComparisonConfidence.DECLARED
            distA != null && distB != null -> ComparisonConfidence.MEASURED
            else -> ComparisonConfidence.UNAVAILABLE
        }
        out += ComparisonMetric(
            key = "distance",
            label = "Route length",
            rawTextA = distA?.let { formatKm(it) } ?: "Not published",
            rawTextB = distB?.let { formatKm(it) } ?: "Not published",
            confidence = distConfidence,
            numericA = distA,
            numericB = distB,
            unit = "km"
        )

        out += ComparisonMetric(
            key = "running_time",
            label = "Running time (end to end)",
            rawTextA = a.runningTimeMinutes?.let { "$it min" } ?: "Not published",
            rawTextB = b.runningTimeMinutes?.let { "$it min" } ?: "Not published",
            confidence = if (a.runningTimeMinutes != null && b.runningTimeMinutes != null) {
                ComparisonConfidence.DECLARED
            } else {
                ComparisonConfidence.UNAVAILABLE
            },
            numericA = a.runningTimeMinutes?.toDouble(),
            numericB = b.runningTimeMinutes?.toDouble(),
            unit = "min"
        )

        out += ComparisonMetric(
            key = "headway",
            label = "Headway",
            rawTextA = a.headway ?: "Not published",
            rawTextB = b.headway ?: "Not published",
            confidence = if (a.headway != null && b.headway != null) {
                ComparisonConfidence.DECLARED
            } else {
                ComparisonConfidence.UNAVAILABLE
            }
        )

        out += ComparisonMetric(
            key = "operation_time",
            label = "Operating hours",
            rawTextA = a.operationTime ?: "Not published",
            rawTextB = b.operationTime ?: "Not published",
            confidence = if (a.operationTime != null && b.operationTime != null) {
                ComparisonConfidence.DECLARED
            } else {
                ComparisonConfidence.UNAVAILABLE
            }
        )

        out += ComparisonMetric(
            key = "total_trips",
            label = "Trips per day",
            rawTextA = a.totalTrips ?: "Not published",
            rawTextB = b.totalTrips ?: "Not published",
            confidence = if (a.totalTrips != null && b.totalTrips != null) {
                ComparisonConfidence.DECLARED
            } else {
                ComparisonConfidence.UNAVAILABLE
            }
        )

        // Deliberately absent: fares and per-stop schedules. The dataset carries fares only as
        // operator free text and carries no stop-level times, so presenting either as a comparable
        // metric would be fabrication. This is intentional, not an oversight.

        return out
    }

    private fun formatKm(meters: Double): String {
        val km = meters / 1000.0
        return if (abs(km) >= 100) {
            "${Math.round(km)} km"
        } else {
            String.format(java.util.Locale.US, "%.1f km", km)
        }
    }

    private fun failure(request: RouteComparisonRequest, message: String): RouteComparisonResult {
        val empty = ComparisonSide(
            routeId = request.routeA,
            varId = request.varA,
            routeNo = "",
            routeName = "",
            variantName = "",
            isOutbound = true,
            stopCount = 0,
            polyline = emptyList(),
            distanceMetersDeclared = null,
            distanceMetersMeasured = null,
            runningTimeMinutes = null,
            headway = null,
            operationTime = null,
            totalTrips = null
        )
        return RouteComparisonResult(
            request = request,
            sideA = empty,
            sideB = empty.copy(routeId = request.routeB, varId = request.varB),
            comparedStops = emptyList(),
            corridors = emptyList(),
            metrics = emptyList(),
            sharedStopCount = 0,
            uniqueToACount = 0,
            uniqueToBCount = 0,
            overlapRatio = 0.0,
            warnings = listOf(message)
        )
    }
}
