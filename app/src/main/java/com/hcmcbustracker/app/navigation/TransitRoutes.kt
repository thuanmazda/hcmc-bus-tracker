package com.hcmcbustracker.app.navigation

/**
 * Single source of truth for every navigation destination in HCMC Bus Tracker 1.2.0.
 *
 * Why a registry instead of raw strings scattered through the NavHost: the 1.1.0 shell derived
 * the selected tab from a `rememberSaveable` ordinal, so any recomposition or process restore
 * could show the wrong tab highlighted while the content behind it was different. The selected
 * destination must be *derived from the back stack*, and that requires the back stack to speak
 * one vocabulary. This object is that vocabulary.
 *
 * Deliberately free of Android types so the whole navigation contract is verifiable on a bare JVM.
 *
 * See `docs/PHASE_17_NAVIGATION_SPEC.md` sections 2-4 and 9.
 */
object TransitRoutes {

    // ---------------------------------------------------------------- top level (5, zero args)
    // These are the only destinations the navigation surface (bottom bar / rail) points at.
    // Each MUST be enterable with no arguments, otherwise a cold `restoreState` would fail.
    const val HOME: String = "home"
    const val PLAN: String = "plan"
    const val MAP: String = "map"
    const val ROUTES: String = "routes"
    const val NEARBY: String = "nearby"

    /** Ordered exactly as the 1.2.0 navigation surface renders them. */
    val topLevel: List<String> = listOf(HOME, PLAN, MAP, ROUTES, NEARBY)

    // ---------------------------------------------------------------- drill-down (nav visible)
    const val JOURNEY_DETAIL: String = "journey_detail/{journeyId}"
    const val ROUTE_DETAIL: String = "route_detail/{routeId}"
    const val STOP_PREDICTION: String = "stop_prediction/{stopId}"
    const val VEHICLE_TRACKING: String = "vehicle_tracking/{plate}"
    const val SAVED: String = "saved"
    const val SETTINGS: String = "settings"

    // ---------------------------------------------------------------- immersive (nav hidden)
    // Full-bleed task surfaces: while the rider is picking a route to compare, or reading search
    // results, a persistent tab bar is a distraction and an invitation to lose their work.
    const val SEARCH: String = "search"
    const val COMPARE: String = "compare"
    const val STOPS: String = "stops"

    val immersive: Set<String> = setOf(SEARCH, COMPARE, STOPS)

    // ------------------------------------------- retained 1.1.0 destinations (behaviour locked)
    // Kept byte-compatible with 1.1.0 so MapViewModel's eight optional arguments, and the
    // map_point_picker A/B round-trip into JourneyPlannerViewModel, keep working untouched.
    const val JOURNEY_MAP: String = "interactive_map"
    const val JOURNEY_MAP_FULL: String =
        "interactive_map?routeId={routeId}&varId={varId}&stopId={stopId}&plate={plate}" +
            "&distance={distance}&speed={speed}&dts={dts}&eta={eta}"
    const val MAP_POINT_PICKER: String = "map_point_picker/{slot}"

    /**
     * Every drill-down destination mapped to the top-level anchor it belongs under.
     *
     * The shell uses this to decide what "up" means when a rider backs out of a detail screen,
     * and to highlight the correct tab while a detail screen is on top. A detail screen reached
     * from `nearby` must pop back to `nearby`, not to `home`; that per-visit parent is recorded by
     * the caller, this map is only the documented default.
     */
    val drillDownParent: Map<String, String> = mapOf(
        JOURNEY_DETAIL to PLAN,
        ROUTE_DETAIL to ROUTES,
        STOP_PREDICTION to ROUTES,
        VEHICLE_TRACKING to MAP,
        SAVED to HOME,
        SETTINGS to HOME
    )

    /** Deep-navigation parents for the immersive surfaces, mirroring section 2.4 of the spec. */
    val immersiveParent: Map<String, String> = mapOf(
        SEARCH to HOME,
        COMPARE to HOME,
        STOPS to ROUTES
    )

    /** True when the destination is one of the five the navigation surface points at. */
    fun isTopLevel(route: String?): Boolean = route != null && topLevel.contains(route)

    /** True when the navigation surface must be hidden entirely for this destination. */
    fun isImmersive(route: String?): Boolean {
        if (route == null) return false
        return immersive.any { base ->
            route == base || route.startsWith("$base/") || route.startsWith("$base?")
        }
    }

    /**
     * Resolves the top-level anchor for any destination, so the shell can highlight a tab even
     * while a detail screen is on top. Returns null for destinations with no anchor (the
     * retained 1.1.0 map surfaces are intentionally anchorless: they are opened *over* a tab
     * and pop back to wherever they came from).
     */
    fun topLevelAnchorOf(route: String?): String? {
        if (route == null) return null
        if (isTopLevel(route)) return route
        drillDownParent[route]?.let { return it }
        immersiveParent[route]?.let { return it }
        // Pattern routes arrive with values substituted, e.g. "route_detail/42".
        drillDownParent.entries.firstOrNull { (pattern, _) ->
            route.startsWith(pattern.substringBefore('{').trimEnd('/') + "/")
        }?.let { return it.value }
        return null
    }

    /**
     * Deepest position in the back stack that is still a top-level destination.
     *
     * Used by the exit contract: pressing back on a tab returns to Home, but pressing back on a
     * detail screen pops exactly one level first.
     */
    fun popTargetFor(currentRoute: String?): String = when {
        routeAboveTopLevel(currentRoute) -> currentRoute ?: HOME
        else -> HOME
    }

    private fun routeAboveTopLevel(route: String?): Boolean =
        route != null && !isTopLevel(route)

    // ---------------------------------------------------------------- builders
    // Argument-carrying routes are only ever built through these, so an argument name can never
    // drift between the NavHost declaration and a call site.

    fun home(): String = HOME

    fun plan(): String = PLAN

    fun map(): String = MAP

    fun routes(): String = ROUTES

    fun nearby(): String = NEARBY

    fun journeyDetail(journeyId: String): String = "$JOURNEY_DETAIL_BASE/$journeyId"

    fun routeDetail(routeId: Int, varId: Int = -1): String =
        if (varId > 0) "$ROUTE_DETAIL_BASE/$routeId?varId=$varId" else "$ROUTE_DETAIL_BASE/$routeId"

    fun stopPrediction(stopId: Int): String = "$STOP_PREDICTION_BASE/$stopId"

    /**
     * Plate is required: this destination tracks a vehicle already known to the app, and the
     * navigation layer refuses to turn it into a fleet-wide plate search.
     *
     * Encoded locally rather than with `android.net.Uri.encode` so this registry stays free of
     * Android types and its contract tests run on the bare JVM.
     */
    fun vehicleTracking(plate: String): String =
        "$VEHICLE_TRACKING_BASE/${encodePathSegment(plate)}"

    fun saved(): String = SAVED

    fun settings(): String = SETTINGS

    fun search(initialQuery: String = ""): String =
        if (initialQuery.isBlank()) SEARCH else "$SEARCH?initialQuery=$initialQuery"

    /** Compare route selection is owned by CompareRoutesScreen's ViewModel. */
    fun compare(): String = COMPARE

    fun stops(filter: String = "all"): String = "$STOPS?filter=$filter"

    fun journeyMap(
        routeId: Int = -1,
        varId: Int = -1,
        stopId: Int = -1,
        plate: String = "",
        distance: Double = 0.0,
        speed: Double = 0.0,
        dts: String = "",
        eta: Int = -1
    ): String =
        "$JOURNEY_MAP?routeId=$routeId&varId=$varId&stopId=$stopId&plate=$plate" +
            "&distance=$distance&speed=$speed&dts=$dts&eta=$eta"

    fun mapPointPicker(slotName: String): String = "$MAP_POINT_PICKER_BASE/$slotName"

    /**
     * Percent-encodes a single path segment. Unreserved characters (RFC 3986) pass through, so a
     * plate like `51A12345` stays readable while a space or slash cannot break the route.
     */
    fun encodePathSegment(raw: String): String {
        if (raw.isEmpty()) return ""
        val builder = StringBuilder(raw.length + 8)
        raw.toByteArray(Charsets.UTF_8).forEach { byte ->
            val unsigned = byte.toInt() and 0xFF
            val char = unsigned.toChar()
            val unreserved = char in 'A'..'Z' || char in 'a'..'z' ||
                char in '0'..'9' || char == '-' || char == '_' || char == '.' || char == '~'
            if (unreserved) {
                builder.append(char)
            } else {
                builder.append('%')
                builder.append(HEX_DIGITS[(unsigned shr 4) and 0x0F])
                builder.append(HEX_DIGITS[unsigned and 0x0F])
            }
        }
        return builder.toString()
    }

    private const val HEX_DIGITS: String = "0123456789ABCDEF"

    // Bare path segments, kept private so call sites cannot hand-build a pattern.
    private const val JOURNEY_DETAIL_BASE: String = "journey_detail"
    private const val ROUTE_DETAIL_BASE: String = "route_detail"
    private const val STOP_PREDICTION_BASE: String = "stop_prediction"
    private const val VEHICLE_TRACKING_BASE: String = "vehicle_tracking"
    private const val MAP_POINT_PICKER_BASE: String = "map_point_picker"

    // ---------------------------------------------------------------- argument names
    object Args {
        const val JOURNEY_ID: String = "journeyId"
        const val ROUTE_ID: String = "routeId"
        const val VAR_ID: String = "varId"
        const val STOP_ID: String = "stopId"
        const val PLATE: String = "plate"
        const val INITIAL_QUERY: String = "initialQuery"
        const val FILTER: String = "filter"
        const val SLOT: String = "slot"

        // Retained 1.1.0 journey-map arguments, names must not change.
        const val DISTANCE: String = "distance"
        const val SPEED: String = "speed"
        const val DTS: String = "dts"
        const val ETA: String = "eta"

        /** Sentinel for "no route chosen", never a real route id (EBMS ids are positive). */
        const val UNSET_INT: Int = -1
    }

    /** Stop-list filter values accepted by [stops]. */
    object StopFilter {
        const val ALL: String = "all"
        const val SAVED: String = "saved"
        const val ROUTE_PREFIX: String = "route:"

        fun forRoute(routeId: Int): String = "$ROUTE_PREFIX$routeId"
    }
}
