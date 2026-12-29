package com.hcmcbustracker.core.routing.compare

/**
 * How a stop participates in the comparison of two routes.
 *
 * A stop is SHARED only when both routes serve it. Sharedness is a property of the pair, so the
 * same stop can be SHARED in one comparison and UNIQUE in another.
 */
enum class StopRelation {
    SHARED,
    UNIQUE_A,
    UNIQUE_B
}

/**
 * Provenance of every number the comparison shows.
 *
 * This is the honesty backbone of the feature. The UI must render each value together with its
 * provenance so a rider can tell an operator-published figure from something we computed.
 */
enum class ComparisonConfidence {
    /** Computed by us from geometry or from an ordered stop sequence we read. */
    MEASURED,

    /** Arithmetic over dataset fields (e.g. summing variant distances). Still ours, not theirs. */
    DERIVED,

    /** Free text authored by the operator and passed through verbatim (headway, operating time). */
    DECLARED,

    /** The dataset does not carry this value for this route. Shown as unavailable, never invented. */
    UNAVAILABLE
}

/**
 * One stop line in the comparison, carrying its relation and its position on each side.
 *
 * [orderIndexA] / [orderIndexB] are null when the route does not serve the stop, which is exactly
 * what lets the UI render "unique to A, sits between shared stop 4 and 5".
 */
data class ComparedStop(
    val stopId: Int,
    val code: String,
    val name: String,
    val lat: Double,
    val lng: Double,
    val relation: StopRelation,
    val orderIndexA: Int? = null,
    val orderIndexB: Int? = null
) {
    val isShared: Boolean get() = relation == StopRelation.SHARED
}

/**
 * A single comparable row between the two routes.
 *
 * [rawTextA] / [rawTextB] hold exactly what we can justify showing; [numericA] / [numericB] are
 * populated only when the value is genuinely comparable, and only then may the UI compute a delta.
 */
data class ComparisonMetric(
    val key: String,
    val label: String,
    val rawTextA: String,
    val rawTextB: String,
    val confidence: ComparisonConfidence,
    val numericA: Double? = null,
    val numericB: Double? = null,
    val unit: String? = null
) {
    /** True only when both sides carry a number, i.e. a delta is meaningful. */
    val isComparable: Boolean get() = numericA != null && numericB != null

    /** B minus A, or null when the row is not numerically comparable. */
    val delta: Double?
        get() = if (isComparable) numericB!! - numericA!! else null
}

/**
 * Everything the comparison knows about one side.
 *
 * [polyline] is the operator's alignment when available and empty when we have none; the UI must
 * treat an empty polyline as "no map geometry", never as "zero-length route".
 */
data class ComparisonSide(
    val routeId: Int,
    val varId: Int,
    val routeNo: String,
    val routeName: String,
    val variantName: String,
    val isOutbound: Boolean,
    val stopCount: Int,
    val polyline: List<com.hcmcbustracker.core.model.LatLngPoint>,
    val distanceMetersDeclared: Double?,
    val distanceMetersMeasured: Double?,
    val runningTimeMinutes: Int?,
    val headway: String?,
    val operationTime: String?,
    val totalTrips: String?
) {
    val hasGeometry: Boolean get() = polyline.size >= 2

    /**
     * Distance we are willing to display, with its provenance.
     *
     * The operator's declared distance wins because it is the published figure; our measured
     * polyline length is the fallback and is flagged differently by the caller.
     */
    val effectiveDistanceMeters: Double?
        get() = distanceMetersDeclared ?: distanceMetersMeasured

    val effectiveDistanceConfidence: ComparisonConfidence
        get() = when {
            distanceMetersDeclared != null -> ComparisonConfidence.DECLARED
            distanceMetersMeasured != null -> ComparisonConfidence.MEASURED
            else -> ComparisonConfidence.UNAVAILABLE
        }
}

/**
 * A maximal run of consecutive stops served by both routes, in order.
 *
 * [polyline] is a rendering aid taken from side A's path between the first and last shared stop;
 * it is approximate by construction and must be labelled as such where drawn.
 */
data class SharedCorridor(
    val stopIds: List<Int>,
    val stopNames: List<String>,
    val polyline: List<com.hcmcbustracker.core.model.LatLngPoint>,
    val lengthMetersMeasured: Double?
) {
    val stopCount: Int get() = stopIds.size
}

/**
 * The complete, immutable result of comparing two route variants.
 *
 * [request] is echoed back so a ViewModel can confirm that a delivered result still matches the
 * selectors the user is currently looking at.
 */
data class RouteComparisonResult(
    val request: RouteComparisonRequest,
    val sideA: ComparisonSide,
    val sideB: ComparisonSide,
    val comparedStops: List<ComparedStop>,
    val corridors: List<SharedCorridor>,
    val metrics: List<ComparisonMetric>,
    val sharedStopCount: Int,
    val uniqueToACount: Int,
    val uniqueToBCount: Int,
    val overlapRatio: Double,
    val warnings: List<String> = emptyList()
) {
    val isSameRoute: Boolean get() = request.routeA == request.routeB

    /** Shared stops in the order they appear on side A. */
    val sharedStops: List<ComparedStop>
        get() = comparedStops.filter { it.relation == StopRelation.SHARED }

    val uniqueToA: List<ComparedStop>
        get() = comparedStops.filter { it.relation == StopRelation.UNIQUE_A }

    val uniqueToB: List<ComparedStop>
        get() = comparedStops.filter { it.relation == StopRelation.UNIQUE_B }

    val hasAnyGeometry: Boolean get() = sideA.hasGeometry || sideB.hasGeometry
}

/**
 * What the user asked to compare. `varId` of -1 means "pick the route's default variant".
 */
data class RouteComparisonRequest(
    val routeA: Int,
    val varA: Int = -1,
    val routeB: Int,
    val varB: Int = -1
)
