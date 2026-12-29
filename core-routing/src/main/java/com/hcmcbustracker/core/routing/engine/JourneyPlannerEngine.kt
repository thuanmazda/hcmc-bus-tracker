package com.hcmcbustracker.core.routing.engine

import com.hcmcbustracker.core.routing.geometry.PolylineStopProjector
import com.hcmcbustracker.core.routing.graph.WaterwayBarrierChecker
import com.hcmcbustracker.core.routing.model.EtaConfidence
import com.hcmcbustracker.core.routing.model.GeoPoint
import com.hcmcbustracker.core.routing.model.IntermediateStopEstimate
import com.hcmcbustracker.core.routing.model.JourneyItinerary
import com.hcmcbustracker.core.routing.model.JourneyLeg
import com.hcmcbustracker.core.routing.model.JourneyLocation
import com.hcmcbustracker.core.routing.model.JourneySearchConstraints
import com.hcmcbustracker.core.routing.model.JourneySearchResult
import com.hcmcbustracker.core.routing.model.JourneySortOption
import com.hcmcbustracker.core.routing.model.RouteScheduleMetadata
import com.hcmcbustracker.core.routing.model.RouteVariantKey
import com.hcmcbustracker.core.routing.model.StopNode
import com.hcmcbustracker.core.routing.model.StopOperationalStatus
import com.hcmcbustracker.core.routing.model.TransferRisk
import com.hcmcbustracker.core.routing.model.TransitGraph
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Frequency-Adapted Multi-Criteria Round-Based RAPTOR engine for A-to-B bus routing across HCMC.
 */
@Singleton
class JourneyPlannerEngine @Inject constructor() {

    private data class StopCandidate(
        val stop: StopNode,
        val straightMeters: Double,
        val walkMeters: Double,
        val walkSeconds: Int
    )

    private data class AccessStep(
        val stopId: Int,
        val straightMeters: Double,
        val walkMeters: Double,
        val walkSeconds: Int
    )

    /**
     * Immutable linked node for zero-copy route/stop history traversal during RAPTOR rounds.
     */
    private class RideNode(
        val prevReady: ReadyLabel,
        val variantKey: RouteVariantKey,
        val boardListIndex: Int,
        val alightListIndex: Int,
        val waitSeconds: Int,
        val waitBufferSeconds: Int,
        val waitConfidence: EtaConfidence,
        val waitReason: String,
        val rideSeconds: Int,
        val rideDistanceMeters: Double,
        val lastBoardStopId: Int
    ) {
        fun hasUsedRoute(routeId: Int): Boolean {
            var cur: RideNode? = this
            while (cur != null) {
                if (cur.variantKey.routeId == routeId) return true
                cur = cur.prevReady.lastRide
            }
            return false
        }

        fun hasVisitedBoardStop(stopId: Int): Boolean {
            var cur: RideNode? = this
            while (cur != null) {
                if (cur.lastBoardStopId == stopId) return true
                cur = cur.prevReady.lastRide
            }
            return false
        }

        fun routeSignature(): String {
            val ids = ArrayList<Int>(4)
            var cur: RideNode? = this
            while (cur != null) {
                ids.add(cur.variantKey.routeId)
                cur = cur.prevReady.lastRide
            }
            ids.reverse()
            return ids.joinToString("->")
        }

        fun toListReversed(): List<RideNode> {
            val list = ArrayList<RideNode>(4)
            var cur: RideNode? = this
            while (cur != null) {
                list.add(cur)
                cur = cur.prevReady.lastRide
            }
            list.reverse()
            return list
        }
    }

    private class ReadyLabel(
        val stopId: Int,
        val roundCompleted: Int,
        val elapsedSeconds: Int,
        val totalWalkMeters: Double,
        val pendingTransferBufferSeconds: Int,
        val lastRide: RideNode?,
        val accessStep: AccessStep,
        val transferWalkFromStopId: Int?,
        val transferWalkStraightMeters: Double,
        val transferWalkMeters: Double,
        val transferWalkSeconds: Int
    )

    private class PostRideLabel(
        val stopId: Int,
        val roundCompleted: Int,
        val elapsedSeconds: Int,
        val totalWalkMeters: Double,
        val lastRide: RideNode,
        val accessStep: AccessStep
    )

    private class ActiveBoarding(
        val readyLabel: ReadyLabel,
        val boardListIndex: Int,
        val waitSeconds: Int,
        val waitConfidence: EtaConfidence,
        val waitReason: String,
        val baseTimeOffset: Int
    )

    private class ParetoPoint(
        val elapsedSeconds: Int,
        val walkMeters: Double
    )

    private class DestinationSolution(
        val postRideLabel: PostRideLabel,
        val egressCandidate: StopCandidate,
        val totalDurationSeconds: Int,
        val transferCount: Int,
        val totalWalkMeters: Double,
        val patternSignature: String,
        val firstBoardStopId: Int,
        val lastAlightStopId: Int
    )

    suspend fun findItineraries(
        graph: TransitGraph,
        origin: JourneyLocation,
        destination: JourneyLocation,
        constraints: JourneySearchConstraints = JourneySearchConstraints()
    ): JourneySearchResult {
        val startNs = System.nanoTime()
        currentCoroutineContext().ensureActive()

        val originPt = origin.coordinates
        val destPt = destination.coordinates
        if (!originPt.isValidInRegion() || !destPt.isValidInRegion()) {
            return emptyResult(
                startNs = startNs,
                constraints = constraints,
                notices = listOf("Tọa độ điểm đi hoặc điểm đến nằm ngoài khu vực phục vụ TP.HCM.")
            )
        }

        val directDistance = PolylineStopProjector.haversineMeters(originPt, destPt)
        if ((origin is JourneyLocation.BusStopLocation &&
                destination is JourneyLocation.BusStopLocation &&
                origin.stopId == destination.stopId) ||
            directDistance < TRIVIAL_DISTANCE_METERS
        ) {
            return emptyResult(
                startNs = startNs,
                constraints = constraints,
                notices = listOf("Điểm đi và điểm đến rất gần nhau (${directDistance.roundToInt()} m). Bạn có thể đi bộ trực tiếp.")
            )
        }

        val walkSpeed = constraints.walkSpeedMetersPerSec.coerceAtLeast(0.5)
        val barrierChecker = WaterwayBarrierChecker()

        val originCandidates = resolveTerminalCandidates(
            graph = graph,
            location = origin,
            maxWalkMeters = constraints.maxAccessWalkMeters,
            walkSpeed = walkSpeed,
            requireAccessible = constraints.requireAccessibleStops,
            limit = constraints.candidateOriginStopsLimit,
            barrierChecker = barrierChecker
        )
        val destCandidates = resolveTerminalCandidates(
            graph = graph,
            location = destination,
            maxWalkMeters = constraints.maxEgressWalkMeters,
            walkSpeed = walkSpeed,
            requireAccessible = constraints.requireAccessibleStops,
            limit = constraints.candidateDestinationStopsLimit,
            barrierChecker = barrierChecker
        )

        if (originCandidates.isEmpty() || destCandidates.isEmpty()) {
            val missing = buildList {
                if (originCandidates.isEmpty()) add("không tìm thấy trạm đón xe buýt phù hợp trong bán kính đi bộ")
                if (destCandidates.isEmpty()) add("không tìm thấy trạm trả khách phù hợp gần điểm đến")
            }.joinToString(" và ")
            return emptyResult(
                startNs = startNs,
                constraints = constraints,
                notices = listOf("Không thể lập lộ trình vì $missing.")
            )
        }

        val destCandidateByStopId = HashMap<Int, StopCandidate>(destCandidates.size * 2)
        var minPossibleEgressWalk = Double.MAX_VALUE
        var minPossibleEgressSec = Int.MAX_VALUE
        for (dc in destCandidates) {
            destCandidateByStopId[dc.stop.stopId] = dc
            if (dc.walkMeters < minPossibleEgressWalk) minPossibleEgressWalk = dc.walkMeters
            if (dc.walkSeconds < minPossibleEgressSec) minPossibleEgressSec = dc.walkSeconds
        }

        val maxRounds = constraints.maxTransfers.coerceIn(0, 3) + 1
        val departureZdt = ZonedDateTime.ofInstant(
            Instant.ofEpochMilli(constraints.departureTimeMillis),
            VN_ZONE_ID
        )
        val departureMinuteOfDay = departureZdt.hour * 60 + departureZdt.minute

        // Round 0: initialize access walk labels at origin stops
        val readyToBoardLabels = HashMap<Int, MutableList<ReadyLabel>>(originCandidates.size * 2)
        val markedStops = HashSet<Int>(originCandidates.size * 2)
        val bestParetoAtStop = HashMap<Int, MutableList<ParetoPoint>>(2048)

        for (cand in originCandidates) {
            val access = AccessStep(
                stopId = cand.stop.stopId,
                straightMeters = cand.straightMeters,
                walkMeters = cand.walkMeters,
                walkSeconds = cand.walkSeconds
            )
            val label = ReadyLabel(
                stopId = cand.stop.stopId,
                roundCompleted = 0,
                elapsedSeconds = cand.walkSeconds,
                totalWalkMeters = cand.walkMeters,
                pendingTransferBufferSeconds = 0,
                lastRide = null,
                accessStep = access,
                transferWalkFromStopId = null,
                transferWalkStraightMeters = 0.0,
                transferWalkMeters = 0.0,
                transferWalkSeconds = 0
            )
            readyToBoardLabels.getOrPut(cand.stop.stopId) { ArrayList(2) }.add(label)
            markedStops.add(cand.stop.stopId)
            updateParetoFrontier(bestParetoAtStop, cand.stop.stopId, cand.walkSeconds, cand.walkMeters)
        }

        val solutionsByPattern = HashMap<String, MutableList<DestinationSolution>>(64)
        val lowerRoundSkyline = ArrayList<ParetoPoint>(16)
        var activeMarkedStops: Set<Int> = markedStops
        var currentReadyMap: Map<Int, List<ReadyLabel>> = readyToBoardLabels

        for (round in 1..maxRounds) {
            currentCoroutineContext().ensureActive()
            if (activeMarkedStops.isEmpty()) break

            val roundSolutions = ArrayList<DestinationSolution>()

            // Collect variants to scan together with earliest marked stop listIndex on each variant
            val variantsEarliestIdx = HashMap<RouteVariantKey, Int>(256)
            for (stopId in activeMarkedStops) {
                val occurrences = graph.variantsServingStop[stopId] ?: continue
                for (occ in occurrences) {
                    val prev = variantsEarliestIdx[occ.variantKey]
                    if (prev == null || occ.listIndex < prev) {
                        variantsEarliestIdx[occ.variantKey] = occ.listIndex
                    }
                }
            }

            val postRideByStop = HashMap<Int, MutableList<PostRideLabel>>(1024)

            for ((variantKey, startIdx) in variantsEarliestIdx) {
                currentCoroutineContext().ensureActive()
                val variant = graph.variantsByKey[variantKey] ?: continue
                val routeMeta = graph.routesById[variantKey.routeId] ?: continue
                if (!isRouteGloballyEligible(routeMeta, constraints)) continue

                val activeBoardings = ArrayList<ActiveBoarding>(MAX_PARETO_LABELS_PER_STOP)
                val stops = variant.stops

                for (i in startIdx until stops.size) {
                    val vStop = stops[i]
                    val stopNode = graph.stopsById[vStop.stopId] ?: continue

                    // Step A: Alight active boardings at stop i
                    if (activeBoardings.isNotEmpty() &&
                        (!constraints.requireAccessibleStops || stopNode.supportDisability)
                    ) {
                        val destEgress = destCandidateByStopId[vStop.stopId]
                        for (bIdx in activeBoardings.indices) {
                            val boarding = activeBoardings[bIdx]
                            if (i <= boarding.boardListIndex) continue

                            val boardStopNode = stops[boarding.boardListIndex]
                            val rideSec = max(
                                MIN_SEGMENT_RIDE_SECONDS,
                                vStop.estimatedOffsetSecondsFromStart - boardStopNode.estimatedOffsetSecondsFromStart
                            )
                            val arrivalElapsed =
                                boarding.readyLabel.elapsedSeconds + boarding.waitSeconds + rideSec

                            if (destEgress != null) {
                                val totalDur = arrivalElapsed + destEgress.walkSeconds
                                val totalWalk = boarding.readyLabel.totalWalkMeters + destEgress.walkMeters
                                if (round > 1 && isDominatedByLowerRound(lowerRoundSkyline, totalDur, totalWalk)) {
                                    continue
                                }
                            } else {
                                if (round > 1 && isDominatedByLowerRound(
                                        skyline = lowerRoundSkyline,
                                        minFinalSec = arrivalElapsed + minPossibleEgressSec,
                                        minFinalWalk = boarding.readyLabel.totalWalkMeters + minPossibleEgressWalk
                                    )
                                ) {
                                    continue
                                }
                                if (isDominatedByFrontier(
                                        frontier = bestParetoAtStop[vStop.stopId],
                                        elapsed = arrivalElapsed,
                                        walk = boarding.readyLabel.totalWalkMeters
                                    )
                                ) {
                                    continue
                                }
                            }

                            val rideDist = max(
                                0.0,
                                vStop.cumulativeDistanceMeters - boardStopNode.cumulativeDistanceMeters
                            )
                            val rideNode = RideNode(
                                prevReady = boarding.readyLabel,
                                variantKey = variantKey,
                                boardListIndex = boarding.boardListIndex,
                                alightListIndex = i,
                                waitSeconds = boarding.waitSeconds,
                                waitBufferSeconds = boarding.readyLabel.pendingTransferBufferSeconds,
                                waitConfidence = boarding.waitConfidence,
                                waitReason = boarding.waitReason,
                                rideSeconds = rideSec,
                                rideDistanceMeters = rideDist,
                                lastBoardStopId = boardStopNode.stopId
                            )

                            val newPostRide = PostRideLabel(
                                stopId = vStop.stopId,
                                roundCompleted = round,
                                elapsedSeconds = arrivalElapsed,
                                totalWalkMeters = boarding.readyLabel.totalWalkMeters,
                                lastRide = rideNode,
                                accessStep = boarding.readyLabel.accessStep
                            )

                            if (destEgress != null) {
                                val totalDur = arrivalElapsed + destEgress.walkSeconds
                                val totalWalk = boarding.readyLabel.totalWalkMeters + destEgress.walkMeters
                                val sig = rideNode.routeSignature()
                                val sol = DestinationSolution(
                                    postRideLabel = newPostRide,
                                    egressCandidate = destEgress,
                                    totalDurationSeconds = totalDur,
                                    transferCount = round - 1,
                                    totalWalkMeters = totalWalk,
                                    patternSignature = sig,
                                    firstBoardStopId = newPostRide.accessStep.stopId,
                                    lastAlightStopId = vStop.stopId
                                )
                                val bucket = solutionsByPattern.getOrPut(sig) { ArrayList(4) }
                                if (insertIntoPatternBucket(bucket, sol, constraints.sortBy)) {
                                    roundSolutions.add(sol)
                                }
                            }
                            if (round < maxRounds &&
                                !(destination is JourneyLocation.BusStopLocation && vStop.stopId == destination.stopId)
                            ) {
                                val list = postRideByStop.getOrPut(vStop.stopId) { ArrayList(MAX_PARETO_LABELS_PER_STOP) }
                                insertParetoPostRideLabel(list, newPostRide, MAX_PARETO_LABELS_PER_STOP)
                            }

                            updateParetoFrontier(
                                frontierMap = bestParetoAtStop,
                                stopId = vStop.stopId,
                                elapsed = arrivalElapsed,
                                walk = boarding.readyLabel.totalWalkMeters
                            )
                        }
                    }

                    // Step B: Board at stop i if stop is marked in current round
                    if (vStop.stopId in activeMarkedStops &&
                        (!constraints.requireAccessibleStops || stopNode.supportDisability)
                    ) {
                        val readyList = currentReadyMap[vStop.stopId] ?: continue
                        for (rIdx in readyList.indices) {
                            val readyLabel = readyList[rIdx]
                            if (round > 1 && isDominatedByLowerRound(
                                    skyline = lowerRoundSkyline,
                                    minFinalSec = readyLabel.elapsedSeconds + MIN_EXPECTED_WAIT_CUTOFF_SEC + minPossibleEgressSec,
                                    minFinalWalk = readyLabel.totalWalkMeters + minPossibleEgressWalk
                                )
                            ) {
                                continue
                            }
                            val prevRide = readyLabel.lastRide
                            if (prevRide != null) {
                                if (prevRide.hasUsedRoute(variantKey.routeId)) continue
                                if (prevRide.hasVisitedBoardStop(vStop.stopId)) continue
                            }

                            if (constraints.respectOperatingHours && routeMeta.operatingWindow != null) {
                                val estBoardMinute = departureMinuteOfDay + (readyLabel.elapsedSeconds / 60)
                                if (!routeMeta.operatingWindow.isOperatingAt(estBoardMinute)) continue
                            }

                            val (waitSec, waitConf, waitReason) = estimateOfflineWait(
                                routeMeta = routeMeta,
                                isInitial = (round == 1),
                                transferBufferSeconds = readyLabel.pendingTransferBufferSeconds
                            )

                            val candidateBaseTime =
                                readyLabel.elapsedSeconds + waitSec - vStop.estimatedOffsetSecondsFromStart

                            val candidate = ActiveBoarding(
                                readyLabel = readyLabel,
                                boardListIndex = i,
                                waitSeconds = waitSec,
                                waitConfidence = waitConf,
                                waitReason = waitReason,
                                baseTimeOffset = candidateBaseTime
                            )

                            insertParetoActiveBoarding(activeBoardings, candidate, MAX_PARETO_LABELS_PER_STOP)
                        }
                    }
                }
            }

            if (round >= maxRounds || postRideByStop.isEmpty()) break

            // Fold round solutions into lowerRoundSkyline before expanding transfers for round + 1
            for (sIdx in roundSolutions.indices) {
                val sol = roundSolutions[sIdx]
                addToSkyline(lowerRoundSkyline, sol.totalDurationSeconds, sol.totalWalkMeters)
            }

            // Transfer relaxation for round + 1
            val nextReadyMap = HashMap<Int, MutableList<ReadyLabel>>(postRideByStop.size * 2)
            val nextMarked = HashSet<Int>(postRideByStop.size * 2)

            for ((stopId, labels) in postRideByStop) {
                if (destination is JourneyLocation.BusStopLocation && stopId == destination.stopId) {
                    continue
                }

                for (lIdx in labels.indices) {
                    val postLabel = labels[lIdx]
                    if (isDominatedByLowerRound(
                            skyline = lowerRoundSkyline,
                            minFinalSec = postLabel.elapsedSeconds + MIN_EXPECTED_WAIT_CUTOFF_SEC + minPossibleEgressSec,
                            minFinalWalk = postLabel.totalWalkMeters + minPossibleEgressWalk
                        )
                    ) {
                        continue
                    }

                    // 1. Same-stop transfer
                    val sameStopReady = ReadyLabel(
                        stopId = stopId,
                        roundCompleted = round,
                        elapsedSeconds = postLabel.elapsedSeconds,
                        totalWalkMeters = postLabel.totalWalkMeters,
                        pendingTransferBufferSeconds = graph.config.sameStopTransferBufferSeconds,
                        lastRide = postLabel.lastRide,
                        accessStep = postLabel.accessStep,
                        transferWalkFromStopId = null,
                        transferWalkStraightMeters = 0.0,
                        transferWalkMeters = 0.0,
                        transferWalkSeconds = 0
                    )
                    val sameList = nextReadyMap.getOrPut(stopId) { ArrayList(MAX_PARETO_LABELS_PER_STOP) }
                    if (insertParetoReadyLabel(sameList, sameStopReady, MAX_PARETO_LABELS_PER_STOP)) {
                        nextMarked.add(stopId)
                    }

                    // 2. Walking transfer to nearby reachable stops
                    val walkEdges = graph.transfersFromStop[stopId] ?: continue
                    for (eIdx in walkEdges.indices) {
                        val edge = walkEdges[eIdx]
                        if (!edge.isPhysicallyReachable) continue
                        if (edge.walkingDistanceMeters > constraints.maxTransferWalkMeters) continue
                        if (constraints.requireAccessibleStops && !edge.isAccessible) continue

                        val walkSec = max(
                            15,
                            ceil(edge.walkingDistanceMeters / walkSpeed).toInt()
                        )
                        val newElapsed = postLabel.elapsedSeconds + walkSec
                        val newWalk = postLabel.totalWalkMeters + edge.walkingDistanceMeters
                        if (isDominatedByLowerRound(
                                skyline = lowerRoundSkyline,
                                minFinalSec = newElapsed + MIN_EXPECTED_WAIT_CUTOFF_SEC + minPossibleEgressSec,
                                minFinalWalk = newWalk + minPossibleEgressWalk
                            )
                        ) {
                            continue
                        }
                        if (isDominatedByFrontier(bestParetoAtStop[edge.toStopId], newElapsed, newWalk)) {
                            continue
                        }
                        updateParetoFrontier(bestParetoAtStop, edge.toStopId, newElapsed, newWalk)

                        val walkReady = ReadyLabel(
                            stopId = edge.toStopId,
                            roundCompleted = round,
                            elapsedSeconds = newElapsed,
                            totalWalkMeters = newWalk,
                            pendingTransferBufferSeconds = edge.transferBufferSeconds,
                            lastRide = postLabel.lastRide,
                            accessStep = postLabel.accessStep,
                            transferWalkFromStopId = stopId,
                            transferWalkStraightMeters = edge.straightDistanceMeters,
                            transferWalkMeters = edge.walkingDistanceMeters,
                            transferWalkSeconds = walkSec
                        )
                        val walkList = nextReadyMap.getOrPut(edge.toStopId) { ArrayList(MAX_PARETO_LABELS_PER_STOP) }
                        if (insertParetoReadyLabel(walkList, walkReady, MAX_PARETO_LABELS_PER_STOP)) {
                            nextMarked.add(edge.toStopId)
                        }
                    }
                }
            }

            currentReadyMap = nextReadyMap
            activeMarkedStops = nextMarked
        }

        // Prune dominated solutions via O(M * |skyline|) round-layered skyline & deduplicate BEFORE polyline slicing
        val preDedupList = ArrayList<DestinationSolution>(solutionsByPattern.size * 2)
        for ((_, bucket) in solutionsByPattern) {
            preDedupList.addAll(deduplicatePatternBucket(bucket, constraints.sortBy))
        }
        val prunedSolutions = pruneDominatedByTransferTier(preDedupList, maxRounds - 1)
        val sortedSolutions = sortSolutions(prunedSolutions, constraints.sortBy)

        val totalFeasibleFound = sortedSolutions.size
        val targetCount = constraints.maxResults.coerceAtLeast(1)
        val limitedSolutions = sortedSolutions.take(targetCount)

        val polylineCumCache = HashMap<RouteVariantKey, DoubleArray>()
        val itineraries = ArrayList<JourneyItinerary>(limitedSolutions.size)
        for (sol in limitedSolutions) {
            currentCoroutineContext().ensureActive()
            val built = reconstructItinerary(
                graph = graph,
                origin = origin,
                destination = destination,
                solution = sol,
                departureTimeMillis = constraints.departureTimeMillis,
                polylineCumCache = polylineCumCache
            )
            if (built != null) {
                itineraries.add(built)
            }
        }

        val hasMore = totalFeasibleFound > itineraries.size
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L

        val notices = buildList {
            if (itineraries.isEmpty()) {
                add("Không tìm thấy lộ trình xe buýt phù hợp trong giới hạn tối đa ${constraints.maxTransfers} lần đổi tuyến.")
            } else if (hasMore) {
                add("Đang hiển thị ${itineraries.size}/$totalFeasibleFound lộ trình khả dụng tốt nhất trong phạm vi tìm kiếm.")
            }
        }

        return JourneySearchResult(
            itineraries = itineraries,
            totalFeasibleFound = totalFeasibleFound,
            hasMoreAlternatives = hasMore,
            searchDurationMs = elapsedMs,
            constraints = constraints,
            notices = notices
        )
    }

    private fun resolveTerminalCandidates(
        graph: TransitGraph,
        location: JourneyLocation,
        maxWalkMeters: Double,
        walkSpeed: Double,
        requireAccessible: Boolean,
        limit: Int,
        barrierChecker: WaterwayBarrierChecker
    ): List<StopCandidate> {
        val pt = location.coordinates
        val detour = graph.config.walkDetourFactor
        val results = ArrayList<StopCandidate>()
        val seenIds = HashSet<Int>()

        if (location is JourneyLocation.BusStopLocation) {
            val exact = graph.stopsById[location.stopId]
            if (exact != null && (!requireAccessible || exact.supportDisability)) {
                results.add(StopCandidate(exact, 0.0, 0.0, 0))
                seenIds.add(exact.stopId)
            }
        }

        val maxStraight = maxWalkMeters / detour
        val syntheticUserStop = StopNode(
            stopId = -1,
            code = "",
            name = location.displayName,
            fullAddress = "",
            zone = "",
            lat = pt.lat,
            lng = pt.lng,
            supportDisability = true,
            operationalStatus = StopOperationalStatus.ACTIVE
        )

        val nearby = graph.spatialIndex.findStopsWithinRadius(pt.lat, pt.lng, maxStraight)
        for ((stop, straightDist) in nearby) {
            if (stop.stopId in seenIds) continue
            if (requireAccessible && !stop.supportDisability) continue
            if (!barrierChecker.isReachable(syntheticUserStop, stop, straightDist)) continue

            val walkDist = straightDist * detour
            if (walkDist > maxWalkMeters) continue
            val walkSec = if (walkDist <= 1.0) 0 else max(15, ceil(walkDist / walkSpeed).toInt())

            results.add(
                StopCandidate(
                    stop = stop,
                    straightMeters = straightDist,
                    walkMeters = walkDist,
                    walkSeconds = walkSec
                )
            )
            seenIds.add(stop.stopId)
            if (results.size >= limit) break
        }

        return results
    }

    private fun isRouteGloballyEligible(
        meta: RouteScheduleMetadata,
        constraints: JourneySearchConstraints
    ): Boolean {
        if (!constraints.includeSchoolRoutes && meta.isSchoolRoute) return false
        if (!constraints.includeTouristRoutes && meta.isTouristRoute) return false
        return true
    }

    private fun estimateOfflineWait(
        routeMeta: RouteScheduleMetadata,
        isInitial: Boolean,
        transferBufferSeconds: Int
    ): Triple<Int, EtaConfidence, String> {
        val headway = routeMeta.headwayRange
        val expectedHeadwayWait = if (headway != null) {
            val halfMidSec = (headway.midpointMinutes * 30.0).roundToInt()
            if (isInitial) {
                halfMidSec.coerceIn(180, 600)
            } else {
                halfMidSec.coerceIn(120, 480)
            }
        } else {
            if (isInitial) DEFAULT_INITIAL_WAIT_SECONDS else DEFAULT_TRANSFER_HEADWAY_WAIT_SECONDS
        }

        val totalWaitSec = if (isInitial) {
            expectedHeadwayWait
        } else {
            transferBufferSeconds + expectedHeadwayWait
        }

        val reason = if (headway != null) {
            val label = if (headway.minMinutes == headway.maxMinutes) {
                "${headway.minMinutes} phút"
            } else {
                "${headway.minMinutes}–${headway.maxMinutes} phút"
            }
            "Ước lượng theo giãn cách tuyến ($label)"
        } else {
            "Ước lượng sơ bộ (chưa có dữ liệu chuyến thực tế)"
        }

        return Triple(totalWaitSec, EtaConfidence.APPROXIMATE, reason)
    }

    private fun isDominatedByLowerRound(
        skyline: List<ParetoPoint>,
        minFinalSec: Int,
        minFinalWalk: Double
    ): Boolean {
        for (i in skyline.indices) {
            val p = skyline[i]
            if (p.elapsedSeconds <= minFinalSec && p.walkMeters <= minFinalWalk + 10.0) {
                return true
            }
        }
        return false
    }

    private fun addToSkyline(
        skyline: MutableList<ParetoPoint>,
        durationSec: Int,
        walkMeters: Double
    ) {
        val iterator = skyline.iterator()
        while (iterator.hasNext()) {
            val p = iterator.next()
            if (p.elapsedSeconds <= durationSec && p.walkMeters <= walkMeters + 10.0) {
                return
            }
            if (durationSec <= p.elapsedSeconds && walkMeters <= p.walkMeters + 10.0) {
                iterator.remove()
            }
        }
        skyline.add(ParetoPoint(durationSec, walkMeters))
    }

    private fun isDominatedByFrontier(
        frontier: List<ParetoPoint>?,
        elapsed: Int,
        walk: Double
    ): Boolean {
        if (frontier == null) return false
        for (i in frontier.indices) {
            val p = frontier[i]
            if (p.elapsedSeconds <= elapsed && p.walkMeters <= walk + 1.0) {
                return true
            }
        }
        return false
    }

    private fun updateParetoFrontier(
        frontierMap: HashMap<Int, MutableList<ParetoPoint>>,
        stopId: Int,
        elapsed: Int,
        walk: Double
    ) {
        val list = frontierMap.getOrPut(stopId) { ArrayList(2) }
        val iterator = list.iterator()
        while (iterator.hasNext()) {
            val p = iterator.next()
            if (p.elapsedSeconds <= elapsed && p.walkMeters <= walk + 1.0) {
                return
            }
            if (elapsed <= p.elapsedSeconds && walk <= p.walkMeters + 1.0) {
                iterator.remove()
            }
        }
        list.add(ParetoPoint(elapsed, walk))
        if (list.size > MAX_PARETO_LABELS_PER_STOP) {
            list.sortWith(compareBy<ParetoPoint> { it.elapsedSeconds }.thenBy { it.walkMeters })
            while (list.size > MAX_PARETO_LABELS_PER_STOP) list.removeAt(list.lastIndex)
        }
    }

    private fun insertParetoActiveBoarding(
        list: MutableList<ActiveBoarding>,
        candidate: ActiveBoarding,
        cap: Int
    ) {
        val iterator = list.iterator()
        while (iterator.hasNext()) {
            val existing = iterator.next()
            if (existing.baseTimeOffset <= candidate.baseTimeOffset &&
                existing.readyLabel.totalWalkMeters <= candidate.readyLabel.totalWalkMeters + 1.0
            ) {
                return
            }
            if (candidate.baseTimeOffset <= existing.baseTimeOffset &&
                candidate.readyLabel.totalWalkMeters <= existing.readyLabel.totalWalkMeters + 1.0
            ) {
                iterator.remove()
            }
        }
        list.add(candidate)
        if (list.size > cap) {
            list.sortWith(compareBy<ActiveBoarding> { it.baseTimeOffset }.thenBy { it.readyLabel.totalWalkMeters })
            while (list.size > cap) list.removeAt(list.lastIndex)
        }
    }

    private fun insertParetoPostRideLabel(
        list: MutableList<PostRideLabel>,
        candidate: PostRideLabel,
        cap: Int
    ): Boolean {
        val iterator = list.iterator()
        while (iterator.hasNext()) {
            val existing = iterator.next()
            if (existing.elapsedSeconds <= candidate.elapsedSeconds &&
                existing.totalWalkMeters <= candidate.totalWalkMeters + 1.0
            ) {
                return false
            }
            if (candidate.elapsedSeconds <= existing.elapsedSeconds &&
                candidate.totalWalkMeters <= existing.totalWalkMeters + 1.0
            ) {
                iterator.remove()
            }
        }
        list.add(candidate)
        if (list.size > cap) {
            list.sortWith(compareBy<PostRideLabel> { it.elapsedSeconds }.thenBy { it.totalWalkMeters })
            while (list.size > cap) list.removeAt(list.lastIndex)
        }
        return list.any { it === candidate }
    }

    private fun insertParetoReadyLabel(
        list: MutableList<ReadyLabel>,
        candidate: ReadyLabel,
        cap: Int
    ): Boolean {
        val iterator = list.iterator()
        while (iterator.hasNext()) {
            val existing = iterator.next()
            if (existing.elapsedSeconds <= candidate.elapsedSeconds &&
                existing.totalWalkMeters <= candidate.totalWalkMeters + 1.0
            ) {
                return false
            }
            if (candidate.elapsedSeconds <= existing.elapsedSeconds &&
                candidate.totalWalkMeters <= existing.totalWalkMeters + 1.0
            ) {
                iterator.remove()
            }
        }
        list.add(candidate)
        if (list.size > cap) {
            list.sortWith(compareBy<ReadyLabel> { it.elapsedSeconds }.thenBy { it.totalWalkMeters })
            while (list.size > cap) list.removeAt(list.lastIndex)
        }
        return list.any { it === candidate }
    }

    private fun insertIntoPatternBucket(
        bucket: MutableList<DestinationSolution>,
        candidate: DestinationSolution,
        sortBy: JourneySortOption
    ): Boolean {
        val iterator = bucket.iterator()
        while (iterator.hasNext()) {
            val existing = iterator.next()
            if (existing.totalDurationSeconds <= candidate.totalDurationSeconds &&
                existing.totalWalkMeters <= candidate.totalWalkMeters + 10.0
            ) {
                return false
            }
            if (candidate.totalDurationSeconds <= existing.totalDurationSeconds &&
                candidate.totalWalkMeters <= existing.totalWalkMeters + 10.0
            ) {
                iterator.remove()
            }
        }
        bucket.add(candidate)
        if (bucket.size > MAX_CANDIDATES_PER_PATTERN) {
            val sorted = sortSolutions(bucket, sortBy)
            bucket.clear()
            bucket.addAll(sorted.take(MAX_CANDIDATES_PER_PATTERN))
        }
        return bucket.any { it === candidate }
    }

    private fun deduplicatePatternBucket(
        bucket: List<DestinationSolution>,
        sortBy: JourneySortOption
    ): List<DestinationSolution> {
        if (bucket.size <= 1) return bucket
        val sorted = sortSolutions(bucket, sortBy)
        val best = sorted.first()
        val kept = ArrayList<DestinationSolution>(2)
        kept.add(best)
        for (alt in sorted.drop(1)) {
            val savesWalk = best.totalWalkMeters - alt.totalWalkMeters >= 180.0
            val savesTime = best.totalDurationSeconds - alt.totalDurationSeconds >= 180
            val differentEndpoints = alt.firstBoardStopId != best.firstBoardStopId &&
                alt.lastAlightStopId != best.lastAlightStopId &&
                abs(alt.totalWalkMeters - best.totalWalkMeters) >= 150.0
            if (savesWalk || savesTime || differentEndpoints) {
                kept.add(alt)
            }
        }
        return kept
    }

    private fun pruneDominatedByTransferTier(
        list: List<DestinationSolution>,
        maxTransfers: Int
    ): List<DestinationSolution> {
        if (list.size <= 1) return list
        val byTier = Array(maxTransfers + 1) { ArrayList<DestinationSolution>() }
        for (sol in list) {
            val t = sol.transferCount.coerceIn(0, maxTransfers)
            byTier[t].add(sol)
        }
        val cumulativeSkyline = ArrayList<ParetoPoint>(16)
        val kept = ArrayList<DestinationSolution>(list.size)
        for (t in 0..maxTransfers) {
            val tier = byTier[t]
            val tierSurvivors = ArrayList<DestinationSolution>(tier.size)
            for (sol in tier) {
                if (t == 0 || !isDominatedByLowerRound(cumulativeSkyline, sol.totalDurationSeconds, sol.totalWalkMeters)) {
                    tierSurvivors.add(sol)
                }
            }
            for (sol in tierSurvivors) {
                kept.add(sol)
                addToSkyline(cumulativeSkyline, sol.totalDurationSeconds, sol.totalWalkMeters)
            }
        }
        return kept
    }

    private fun sortSolutions(
        list: List<DestinationSolution>,
        sortBy: JourneySortOption
    ): List<DestinationSolution> {
        val comparator = when (sortBy) {
            JourneySortOption.FASTEST, JourneySortOption.EARLIEST_ARRIVAL ->
                compareBy<DestinationSolution> { it.totalDurationSeconds }
                    .thenBy { it.transferCount }
                    .thenBy { it.totalWalkMeters }
            JourneySortOption.FEWEST_TRANSFERS ->
                compareBy<DestinationSolution> { it.transferCount }
                    .thenBy { it.totalDurationSeconds }
                    .thenBy { it.totalWalkMeters }
            JourneySortOption.LEAST_WALKING ->
                compareBy<DestinationSolution> { it.totalWalkMeters }
                    .thenBy { it.totalDurationSeconds }
                    .thenBy { it.transferCount }
        }
        return list.sortedWith(comparator)
    }

    private fun reconstructItinerary(
        graph: TransitGraph,
        origin: JourneyLocation,
        destination: JourneyLocation,
        solution: DestinationSolution,
        departureTimeMillis: Long,
        polylineCumCache: HashMap<RouteVariantKey, DoubleArray>
    ): JourneyItinerary? {
        val post = solution.postRideLabel
        val rides = post.lastRide.toListReversed()
        if (rides.isEmpty()) return null

        val legs = ArrayList<JourneyLeg>(rides.size * 3 + 2)
        val busRouteNos = ArrayList<String>(rides.size)
        val transferStopNames = ArrayList<String>(rides.size)

        var cursorMillis = departureTimeMillis
        var totalWalkDist = 0.0
        var accessWalkSec = 0
        var initialWaitSec = 0
        var totalBusRideSec = 0
        var totalTransferWalkSec = 0
        var totalTransferWaitSec = 0
        var egressWalkSec = 0

        // 1. Access Walk (if > 0s)
        val firstStop = graph.stopsById[post.accessStep.stopId] ?: return null
        if (post.accessStep.walkSeconds > 0 && post.accessStep.walkMeters > 1.0) {
            val endMillis = cursorMillis + post.accessStep.walkSeconds * 1000L
            legs.add(
                JourneyLeg.WalkLeg(
                    fromName = origin.displayName,
                    toName = firstStop.name,
                    fromPoint = origin.coordinates,
                    toPoint = firstStop.location,
                    straightDistanceMeters = post.accessStep.straightMeters,
                    distanceMeters = post.accessStep.walkMeters,
                    durationSeconds = post.accessStep.walkSeconds,
                    startTimeMillis = cursorMillis,
                    endTimeMillis = endMillis,
                    isTransferWalk = false,
                    fromStopId = (origin as? JourneyLocation.BusStopLocation)?.stopId,
                    toStopId = firstStop.stopId
                )
            )
            cursorMillis = endMillis
            accessWalkSec = post.accessStep.walkSeconds
            totalWalkDist += post.accessStep.walkMeters
        }

        // 2. Chronological Wait -> Optional Transfer Walk -> Bus Legs
        for (idx in rides.indices) {
            val ride = rides[idx]
            val variant = graph.variantsByKey[ride.variantKey] ?: return null
            val routeMeta = graph.routesById[ride.variantKey.routeId] ?: return null
            val boardVStop = variant.stops.getOrNull(ride.boardListIndex) ?: return null
            val alightVStop = variant.stops.getOrNull(ride.alightListIndex) ?: return null
            val boardStop = graph.stopsById[boardVStop.stopId] ?: return null
            val alightStop = graph.stopsById[alightVStop.stopId] ?: return null

            val isFirstRide = (idx == 0)

            // Transfer walk before wait (for idx > 0 when switching physical stops)
            if (!isFirstRide) {
                val ready = ride.prevReady
                if (ready.transferWalkFromStopId != null &&
                    ready.transferWalkSeconds > 0 &&
                    ready.transferWalkMeters > 1.0
                ) {
                    val prevAlightStop = graph.stopsById[ready.transferWalkFromStopId] ?: return null
                    val endWalkMs = cursorMillis + ready.transferWalkSeconds * 1000L
                    legs.add(
                        JourneyLeg.WalkLeg(
                            fromName = prevAlightStop.name,
                            toName = boardStop.name,
                            fromPoint = prevAlightStop.location,
                            toPoint = boardStop.location,
                            straightDistanceMeters = ready.transferWalkStraightMeters,
                            distanceMeters = ready.transferWalkMeters,
                            durationSeconds = ready.transferWalkSeconds,
                            startTimeMillis = cursorMillis,
                            endTimeMillis = endWalkMs,
                            isTransferWalk = true,
                            fromStopId = prevAlightStop.stopId,
                            toStopId = boardStop.stopId
                        )
                    )
                    cursorMillis = endWalkMs
                    totalTransferWalkSec += ready.transferWalkSeconds
                    totalWalkDist += ready.transferWalkMeters
                    transferStopNames.add("${prevAlightStop.name} → ${boardStop.name}")
                } else {
                    transferStopNames.add(boardStop.name)
                }
            }

            // Wait Leg
            val endWaitMs = cursorMillis + ride.waitSeconds * 1000L
            legs.add(
                JourneyLeg.WaitLeg(
                    atStopId = boardStop.stopId,
                    atStopName = boardStop.name,
                    nextRouteId = routeMeta.routeId,
                    nextRouteNo = routeMeta.routeNo,
                    nextVarId = variant.key.varId,
                    isInitialWait = isFirstRide,
                    waitSeconds = ride.waitSeconds,
                    transferBufferSeconds = ride.waitBufferSeconds,
                    startTimeMillis = cursorMillis,
                    endTimeMillis = endWaitMs,
                    confidence = ride.waitConfidence,
                    confidenceReason = ride.waitReason,
                    transferRisk = if (isFirstRide) TransferRisk.UNKNOWN else TransferRisk.COMFORTABLE
                )
            )
            cursorMillis = endWaitMs
            if (isFirstRide) {
                initialWaitSec += ride.waitSeconds
            } else {
                totalTransferWaitSec += ride.waitSeconds
            }

            // Bus Leg + Intermediate Stops + Sliced Polyline
            val depMillis = cursorMillis
            val arrMillis = depMillis + ride.rideSeconds * 1000L
            val intermediates = ArrayList<IntermediateStopEstimate>(
                (ride.alightListIndex - ride.boardListIndex + 1).coerceAtLeast(0)
            )
            for (sIdx in ride.boardListIndex..ride.alightListIndex) {
                val vs = variant.stops[sIdx]
                val sNode = graph.stopsById[vs.stopId] ?: continue
                val offsetSec = max(0, vs.estimatedOffsetSecondsFromStart - boardVStop.estimatedOffsetSecondsFromStart)
                intermediates.add(
                    IntermediateStopEstimate(
                        stopId = sNode.stopId,
                        stopName = sNode.name,
                        stopCode = sNode.code,
                        sequenceIndex = vs.sequenceIndex,
                        lat = sNode.lat,
                        lng = sNode.lng,
                        cumulativeDistanceFromBoardMeters = max(
                            0.0,
                            vs.cumulativeDistanceMeters - boardVStop.cumulativeDistanceMeters
                        ),
                        estimatedArrivalMillis = depMillis + offsetSec * 1000L,
                        offsetFromBoardSeconds = offsetSec
                    )
                )
            }

            val legPolyline = if (variant.polylinePoints.size >= 2) {
                val cum = polylineCumCache.getOrPut(variant.key) {
                    PolylineStopProjector.buildCumulativeDistances(variant.polylinePoints)
                }
                PolylineStopProjector.slicePolylineBetween(
                    polyline = variant.polylinePoints,
                    cumDist = cum,
                    startCumDist = boardVStop.cumulativeDistanceMeters,
                    endCumDist = alightVStop.cumulativeDistanceMeters
                )
            } else {
                intermediates.map { GeoPoint(it.lat, it.lng) }
            }

            legs.add(
                JourneyLeg.BusLeg(
                    routeId = routeMeta.routeId,
                    routeNo = routeMeta.routeNo,
                    routeName = routeMeta.routeName,
                    routeColorHex = routeMeta.colorHex,
                    varId = variant.key.varId,
                    variantShortName = variant.shortName,
                    boardingStopId = boardStop.stopId,
                    boardingStopName = boardStop.name,
                    boardingStopCode = boardStop.code,
                    alightingStopId = alightStop.stopId,
                    alightingStopName = alightStop.name,
                    alightingStopCode = alightStop.code,
                    boardingSequenceIndex = boardVStop.sequenceIndex,
                    alightingSequenceIndex = alightVStop.sequenceIndex,
                    stopCount = ride.alightListIndex - ride.boardListIndex + 1,
                    intermediateStops = intermediates,
                    rideDistanceMeters = ride.rideDistanceMeters,
                    rideDurationSeconds = ride.rideSeconds,
                    departureTimeMillis = depMillis,
                    arrivalTimeMillis = arrMillis,
                    polylinePoints = legPolyline,
                    confidence = EtaConfidence.APPROXIMATE
                )
            )
            cursorMillis = arrMillis
            totalBusRideSec += ride.rideSeconds
            busRouteNos.add(routeMeta.routeNo)
        }

        // 3. Egress Walk (if > 0s)
        val egress = solution.egressCandidate
        if (egress.walkSeconds > 0 && egress.walkMeters > 1.0) {
            val endMillis = cursorMillis + egress.walkSeconds * 1000L
            legs.add(
                JourneyLeg.WalkLeg(
                    fromName = egress.stop.name,
                    toName = destination.displayName,
                    fromPoint = egress.stop.location,
                    toPoint = destination.coordinates,
                    straightDistanceMeters = egress.straightMeters,
                    distanceMeters = egress.walkMeters,
                    durationSeconds = egress.walkSeconds,
                    startTimeMillis = cursorMillis,
                    endTimeMillis = endMillis,
                    isTransferWalk = false,
                    fromStopId = egress.stop.stopId,
                    toStopId = (destination as? JourneyLocation.BusStopLocation)?.stopId
                )
            )
            cursorMillis = endMillis
            egressWalkSec = egress.walkSeconds
            totalWalkDist += egress.walkMeters
        }

        val totalDurationSec = accessWalkSec +
            initialWaitSec +
            totalBusRideSec +
            totalTransferWalkSec +
            totalTransferWaitSec +
            egressWalkSec

        val uniqueId = buildString {
            append(solution.patternSignature)
            append(":")
            append(post.accessStep.stopId)
            for (r in rides) {
                append("_${r.variantKey.varId}@${r.boardListIndex}-${r.alightListIndex}")
            }
            append(":${egress.stop.stopId}")
        }

        return JourneyItinerary(
            id = uniqueId,
            legs = legs,
            busRouteNos = busRouteNos,
            transferCount = (rides.size - 1).coerceAtLeast(0),
            transferStopNames = transferStopNames,
            totalWalkDistanceMeters = totalWalkDist,
            accessWalkSeconds = accessWalkSec,
            initialWaitSeconds = initialWaitSec,
            totalBusRideSeconds = totalBusRideSec,
            totalTransferWalkSeconds = totalTransferWalkSec,
            totalTransferWaitSeconds = totalTransferWaitSec,
            egressWalkSeconds = egressWalkSec,
            totalDurationSeconds = totalDurationSec,
            departureTimeMillis = departureTimeMillis,
            arrivalTimeMillis = departureTimeMillis + totalDurationSec * 1000L,
            overallConfidence = EtaConfidence.APPROXIMATE,
            routePatternSignature = solution.patternSignature
        )
    }

    private fun emptyResult(
        startNs: Long,
        constraints: JourneySearchConstraints,
        notices: List<String>
    ): JourneySearchResult {
        return JourneySearchResult(
            itineraries = emptyList(),
            totalFeasibleFound = 0,
            hasMoreAlternatives = false,
            searchDurationMs = (System.nanoTime() - startNs) / 1_000_000L,
            constraints = constraints,
            notices = notices
        )
    }

    companion object {
        private val VN_ZONE_ID = ZoneId.of("Asia/Ho_Chi_Minh")
        private const val TRIVIAL_DISTANCE_METERS = 80.0
        private const val MIN_SEGMENT_RIDE_SECONDS = 15
        private const val MAX_PARETO_LABELS_PER_STOP = 3
        private const val MAX_CANDIDATES_PER_PATTERN = 4
        private const val MIN_EXPECTED_WAIT_CUTOFF_SEC = 180
        private const val DEFAULT_INITIAL_WAIT_SECONDS = 300
        private const val DEFAULT_TRANSFER_HEADWAY_WAIT_SECONDS = 240
    }
}
