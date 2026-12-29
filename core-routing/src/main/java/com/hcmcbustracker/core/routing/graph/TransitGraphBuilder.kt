package com.hcmcbustracker.core.routing.graph

import com.hcmcbustracker.core.database.repository.RouteStopLink
import com.hcmcbustracker.core.database.repository.TransitStaticSnapshot
import com.hcmcbustracker.core.model.BusStop
import com.hcmcbustracker.core.model.Route
import com.hcmcbustracker.core.model.RoutePath
import com.hcmcbustracker.core.model.RouteVariant
import com.hcmcbustracker.core.routing.geometry.PolylineStopProjector
import com.hcmcbustracker.core.routing.model.GeoPoint
import com.hcmcbustracker.core.routing.model.GraphBuildConfig
import com.hcmcbustracker.core.routing.model.GraphBuildStats
import com.hcmcbustracker.core.routing.model.GraphValidationIssue
import com.hcmcbustracker.core.routing.model.GraphValidationSeverity
import com.hcmcbustracker.core.routing.model.HeadwayRange
import com.hcmcbustracker.core.routing.model.OperatingWindow
import com.hcmcbustracker.core.routing.model.RouteScheduleMetadata
import com.hcmcbustracker.core.routing.model.RouteSegmentEdge
import com.hcmcbustracker.core.routing.model.RouteVariantKey
import com.hcmcbustracker.core.routing.model.StopNode
import com.hcmcbustracker.core.routing.model.StopOperationalStatus
import com.hcmcbustracker.core.routing.model.TransferEdge
import com.hcmcbustracker.core.routing.model.TransferType
import com.hcmcbustracker.core.routing.model.TransitGraph
import com.hcmcbustracker.core.routing.model.VariantPattern
import com.hcmcbustracker.core.routing.model.VariantStopNode
import com.hcmcbustracker.core.routing.model.VariantStopOccurrence
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Builds a validated, barrier-aware HCMC transit graph from Room/EBMS static data.
 */
@Singleton
class TransitGraphBuilder @Inject constructor() {

    fun build(
        snapshot: TransitStaticSnapshot,
        config: GraphBuildConfig = GraphBuildConfig(),
        reachabilityChecker: TransferReachabilityChecker = WaterwayBarrierChecker()
    ): TransitGraph {
        return build(
            datasetVersion = snapshot.datasetVersion,
            datasetChecksum = snapshot.checksum,
            routes = snapshot.routes,
            variants = snapshot.variants,
            stops = snapshot.stops,
            routeStopLinks = snapshot.routeStopLinks,
            paths = snapshot.paths,
            config = config,
            reachabilityChecker = reachabilityChecker
        )
    }

    fun build(
        datasetVersion: String,
        datasetChecksum: String,
        routes: List<Route>,
        variants: List<RouteVariant>,
        stops: List<BusStop>,
        routeStopLinks: List<RouteStopLink>,
        paths: List<RoutePath>,
        config: GraphBuildConfig = GraphBuildConfig(),
        reachabilityChecker: TransferReachabilityChecker = WaterwayBarrierChecker()
    ): TransitGraph {
        val startTimeNs = System.nanoTime()
        val issues = ArrayList<GraphValidationIssue>()

        // 1. Validate Routes
        val routesById = LinkedHashMap<Int, RouteScheduleMetadata>(routes.size)
        for (route in routes) {
            if (route.id <= 0 || route.routeNo.isBlank()) {
                issues.add(
                    GraphValidationIssue(
                        severity = GraphValidationSeverity.REJECTED,
                        code = "INVALID_ROUTE",
                        message = "Rejected route id=${route.id} routeNo='${route.routeNo}'"
                    )
                )
                continue
            }
            val typeLower = route.type.orEmpty().lowercase()
            routesById[route.id] = RouteScheduleMetadata(
                routeId = route.id,
                routeNo = route.routeNo.trim(),
                routeName = route.name.trim(),
                colorHex = route.color,
                routeType = route.type,
                operatingWindow = OperatingWindow.parse(route.operationTime),
                headwayRange = HeadwayRange.parse(route.headway),
                totalTripsText = route.totalTrips,
                isSchoolRoute = typeLower.contains("học sinh") || typeLower.contains("hoc sinh"),
                isTouristRoute = typeLower.contains("du lịch") || typeLower.contains("du lich")
            )
        }

        // 2. Validate Stops (reject invalid/zero coords and inactive statuses from transit graph)
        val stopsById = LinkedHashMap<Int, StopNode>(stops.size)
        var rejectedStopsCount = 0
        for (stop in stops) {
            if (stop.id <= 0) {
                rejectedStopsCount++
                continue
            }
            val pt = GeoPoint(stop.lat, stop.lng)
            if (!pt.isValidInRegion()) {
                rejectedStopsCount++
                issues.add(
                    GraphValidationIssue(
                        severity = GraphValidationSeverity.REJECTED,
                        code = "INVALID_STOP_COORDS",
                        message = "Stop ${stop.id} (${stop.name}) has invalid coordinates (${stop.lat}, ${stop.lng})"
                    )
                )
                continue
            }
            val status = StopOperationalStatus.fromRawStatus(stop.status)
            val node = StopNode(
                stopId = stop.id,
                code = stop.code,
                name = stop.name,
                fullAddress = stop.fullAddress,
                zone = stop.zone,
                lat = stop.lat,
                lng = stop.lng,
                supportDisability = stop.supportDisability,
                operationalStatus = status
            )
            if (!node.isUsableForTransit) {
                rejectedStopsCount++
                issues.add(
                    GraphValidationIssue(
                        severity = GraphValidationSeverity.WARNING,
                        code = "INACTIVE_STOP",
                        message = "Stop ${stop.id} (${stop.name}) status=${stop.status} excluded from boarding/alighting"
                    )
                )
                continue
            }
            stopsById[stop.id] = node
        }

        // 3. Index Route Paths & Ordered Stop Links by composite RouteVariantKey(routeId, varId)
        val pathsByKey = HashMap<RouteVariantKey, List<GeoPoint>>(paths.size)
        for (path in paths) {
            val validPoints = path.points
                .map { GeoPoint(it.lat, it.lng) }
                .filter { it.isValidInRegion() }
            if (validPoints.size >= 2) {
                pathsByKey[RouteVariantKey(path.routeId, path.varId)] = validPoints
            }
        }

        val linksByVariant = HashMap<RouteVariantKey, MutableList<RouteStopLink>>()
        for (link in routeStopLinks) {
            if (link.orderIndex < 0) {
                issues.add(
                    GraphValidationIssue(
                        severity = GraphValidationSeverity.WARNING,
                        code = "NEGATIVE_STOP_ORDER",
                        message = "Ignored negative orderIndex=${link.orderIndex} on route=${link.routeId} var=${link.varId} stop=${link.stopId}"
                    )
                )
                continue
            }
            linksByVariant.getOrPut(RouteVariantKey(link.routeId, link.varId)) { ArrayList() }.add(link)
        }

        // 4. Build VariantPatterns & RouteSegmentEdges
        val variantsByKey = LinkedHashMap<RouteVariantKey, VariantPattern>(variants.size)
        val variantsServingStop = HashMap<Int, MutableList<VariantStopOccurrence>>()
        var rejectedVariantsCount = 0
        var totalSegmentEdges = 0
        var approximateTimingVariantsCount = 0

        for (variant in variants) {
            val key = RouteVariantKey(variant.routeId, variant.id)
            val routeMeta = routesById[variant.routeId]
            if (routeMeta == null || variant.id <= 0) {
                rejectedVariantsCount++
                issues.add(
                    GraphValidationIssue(
                        severity = GraphValidationSeverity.REJECTED,
                        code = "ORPHAN_VARIANT",
                        message = "Variant ($key) references missing route or invalid varId"
                    )
                )
                continue
            }

            val rawLinks = linksByVariant[key]?.sortedBy { it.orderIndex }.orEmpty()
            val validOrderedStops = ArrayList<Triple<Int, Int, GeoPoint>>(rawLinks.size)
            val seenOrderIndices = HashSet<Int>(rawLinks.size)
            for (link in rawLinks) {
                if (!seenOrderIndices.add(link.orderIndex)) {
                    issues.add(
                        GraphValidationIssue(
                            severity = GraphValidationSeverity.WARNING,
                            code = "DUPLICATE_ORDER_INDEX",
                            message = "Ignored duplicate orderIndex=${link.orderIndex} on route=${link.routeId} var=${link.varId} stop=${link.stopId}"
                        )
                    )
                    continue
                }
                val stopNode = stopsById[link.stopId] ?: continue
                validOrderedStops.add(Triple(link.orderIndex, link.stopId, stopNode.location))
            }

            if (validOrderedStops.size < 2) {
                rejectedVariantsCount++
                issues.add(
                    GraphValidationIssue(
                        severity = GraphValidationSeverity.REJECTED,
                        code = "INSUFFICIENT_VARIANT_STOPS",
                        message = "Variant (${variant.routeNo} ${key}) has only ${validOrderedStops.size} usable stops"
                    )
                )
                continue
            }

            val polyline = pathsByKey[key].orEmpty()
            if (polyline.size < 2) {
                issues.add(
                    GraphValidationIssue(
                        severity = GraphValidationSeverity.WARNING,
                        code = "MISSING_POLYLINE",
                        message = "Variant (${variant.routeNo} ${key}) missing polyline; using Haversine detour estimate"
                    )
                )
            }

            val projectedStops = PolylineStopProjector.projectStopsMonotonically(
                polyline = polyline,
                orderedStops = validOrderedStops,
                detourFallback = config.walkDetourFactor
            )

            // Allocate travel durations along segments proportionally to along-route distances
            val baseOffset = projectedStops.first().cumulativeDistanceMeters
            val normalizedCumDists = DoubleArray(projectedStops.size) { i ->
                max(0.0, projectedStops[i].cumulativeDistanceMeters - baseOffset)
            }
            val totalSpanMeters = max(
                normalizedCumDists.last(),
                if (variant.distanceMeters > 0.0) variant.distanceMeters else 0.0
            )
            val hasExplicitRunningTime = variant.runningTimeMinutes > 0
            val isApproxTiming = !hasExplicitRunningTime || polyline.size < 2
            if (isApproxTiming) approximateTimingVariantsCount++

            val totalDurationSeconds = if (hasExplicitRunningTime) {
                variant.runningTimeMinutes * 60
            } else {
                val fallbackMps = config.fallbackBusSpeedKmH / 3.6
                max(60, ceil(totalSpanMeters / fallbackMps).toInt())
            }

            val stopCount = projectedStops.size
            val totalDwellSeconds = (stopCount - 1) * config.stopDwellSeconds
            val netMotionSeconds = max(stopCount - 1, totalDurationSeconds - totalDwellSeconds)
            val motionSpan = max(1.0, normalizedCumDists.last())

            val variantStopNodes = ArrayList<VariantStopNode>(stopCount)
            val segmentEdges = ArrayList<RouteSegmentEdge>(stopCount - 1)

            // Compute cumulative arrival offset per stop
            val stopOffsets = IntArray(stopCount)
            for (i in 1 until stopCount) {
                val segDist = max(0.0, normalizedCumDists[i] - normalizedCumDists[i - 1])
                val proportionalRunSec = if (normalizedCumDists.last() > 1.0) {
                    ((segDist / motionSpan) * netMotionSeconds).roundToInt()
                } else {
                    max(30, totalDurationSeconds / (stopCount - 1))
                }
                val segTravelSec = max(15, proportionalRunSec + config.stopDwellSeconds)
                stopOffsets[i] = stopOffsets[i - 1] + segTravelSec
            }

            // Re-scale offsets linearly if total differed significantly from variant running time
            if (hasExplicitRunningTime && stopOffsets.last() > 0 && variant.runningTimeMinutes * 60 >= stopCount * 15) {
                val targetTotal = variant.runningTimeMinutes * 60.0
                val scale = targetTotal / stopOffsets.last().toDouble()
                for (i in 1 until stopCount) {
                    stopOffsets[i] = max(stopOffsets[i - 1] + 15, (stopOffsets[i] * scale).roundToInt())
                }
            }

            for (i in 0 until stopCount) {
                val proj = projectedStops[i]
                variantStopNodes.add(
                    VariantStopNode(
                        stopId = proj.stopId,
                        sequenceIndex = proj.sequenceIndex,
                        cumulativeDistanceMeters = proj.cumulativeDistanceMeters,
                        snapErrorMeters = proj.snapErrorMeters,
                        estimatedOffsetSecondsFromStart = stopOffsets[i]
                    )
                )
                variantsServingStop
                    .getOrPut(proj.stopId) { ArrayList() }
                    .add(
                        VariantStopOccurrence(
                            variantKey = key,
                            sequenceIndex = proj.sequenceIndex,
                            listIndex = i
                        )
                    )
            }

            for (i in 0 until stopCount - 1) {
                val fromStop = variantStopNodes[i]
                val toStop = variantStopNodes[i + 1]
                val segDist = max(0.0, toStop.cumulativeDistanceMeters - fromStop.cumulativeDistanceMeters)
                val segSec = max(15, toStop.estimatedOffsetSecondsFromStart - fromStop.estimatedOffsetSecondsFromStart)
                segmentEdges.add(
                    RouteSegmentEdge(
                        routeId = variant.routeId,
                        varId = variant.id,
                        fromStopId = fromStop.stopId,
                        toStopId = toStop.stopId,
                        fromSequenceIndex = fromStop.sequenceIndex,
                        toSequenceIndex = toStop.sequenceIndex,
                        distanceMeters = segDist,
                        estimatedTravelSeconds = segSec,
                        isApproximateTiming = isApproxTiming
                    )
                )
            }

            totalSegmentEdges += segmentEdges.size
            variantsByKey[key] = VariantPattern(
                key = key,
                routeNo = routeMeta.routeNo,
                routeName = routeMeta.routeName,
                shortName = variant.shortName,
                isOutbound = variant.isOutbound,
                distanceMeters = if (variant.distanceMeters > 0.0) variant.distanceMeters else normalizedCumDists.last(),
                runningTimeMinutes = variant.runningTimeMinutes,
                isApproximateTiming = isApproxTiming,
                stops = variantStopNodes,
                segments = segmentEdges,
                polylinePoints = polyline
            )
        }

        // 5. Build spatial index ONLY over connected, usable stops
        val connectedStopNodes = variantsServingStop.keys.mapNotNull { stopsById[it] }
        val connectedStopsMap = connectedStopNodes.associateBy { it.stopId }
        val spatialIndex = StopSpatialGrid(connectedStopNodes, config.spatialGridCellDeg)

        // 6. Build reachable walking TransferEdges between distinct stops that unlock new route variants
        val transfersFromStop = HashMap<Int, List<TransferEdge>>(connectedStopNodes.size)
        var totalTransferEdges = 0
        var blockedByBarrierCount = 0

        val variantSetByStop = HashMap<Int, Set<RouteVariantKey>>(variantsServingStop.size)
        for ((stopId, occurrences) in variantsServingStop) {
            variantSetByStop[stopId] = occurrences.mapTo(HashSet()) { it.variantKey }
        }

        for (fromStop in connectedStopNodes) {
            val fromVariants = variantSetByStop[fromStop.stopId].orEmpty()
            val nearby = spatialIndex.findStopsWithinRadius(
                lat = fromStop.lat,
                lng = fromStop.lng,
                radiusMeters = config.maxTransferWalkStraightMeters
            )
            if (nearby.isEmpty()) continue

            val edges = ArrayList<TransferEdge>()
            for ((toStop, straightDist) in nearby) {
                if (toStop.stopId == fromStop.stopId) continue
                val toVariants = variantSetByStop[toStop.stopId].orEmpty()
                // Skip walking transfer if target stop does not offer any new route variant
                val introducesNewVariant = toVariants.any { it !in fromVariants }
                if (!introducesNewVariant) continue

                val reachable = reachabilityChecker.isReachable(fromStop, toStop, straightDist)
                if (!reachable) {
                    blockedByBarrierCount++
                    continue
                }

                val walkDist = straightDist * config.walkDetourFactor
                val walkSec = max(15, ceil(walkDist / config.walkSpeedMetersPerSec).toInt())
                edges.add(
                    TransferEdge(
                        fromStopId = fromStop.stopId,
                        toStopId = toStop.stopId,
                        type = TransferType.WALKING_NEARBY,
                        straightDistanceMeters = straightDist,
                        walkingDistanceMeters = walkDist,
                        walkingTimeSeconds = walkSec,
                        transferBufferSeconds = config.walkTransferBufferSeconds,
                        isAccessible = fromStop.supportDisability && toStop.supportDisability,
                        isPhysicallyReachable = true
                    )
                )
            }
            if (edges.isNotEmpty()) {
                transfersFromStop[fromStop.stopId] = edges
                totalTransferEdges += edges.size
            }
        }

        val buildDurationMs = (System.nanoTime() - startTimeNs) / 1_000_000L

        return TransitGraph(
            datasetVersion = datasetVersion,
            datasetChecksum = datasetChecksum,
            buildTimestampMillis = System.currentTimeMillis(),
            config = config,
            routesById = routesById,
            stopsById = connectedStopsMap,
            variantsByKey = variantsByKey,
            variantsServingStop = variantsServingStop,
            transfersFromStop = transfersFromStop,
            spatialIndex = spatialIndex,
            validationIssues = issues,
            stats = GraphBuildStats(
                datasetVersion = datasetVersion,
                datasetChecksum = datasetChecksum,
                totalInputRoutes = routes.size,
                totalInputVariants = variants.size,
                totalInputStops = stops.size,
                usableStopsCount = connectedStopsMap.size,
                rejectedStopsCount = rejectedStopsCount,
                activeVariantsCount = variantsByKey.size,
                rejectedVariantsCount = rejectedVariantsCount,
                totalSegmentEdges = totalSegmentEdges,
                totalTransferEdges = totalTransferEdges,
                blockedByBarrierCount = blockedByBarrierCount,
                approximateTimingVariantsCount = approximateTimingVariantsCount,
                buildDurationMs = buildDurationMs
            )
        )
    }
}
