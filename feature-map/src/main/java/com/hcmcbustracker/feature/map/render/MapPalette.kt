package com.hcmcbustracker.feature.map.render

/**
 * Map-layer colour tokens for the 1.2.0 identity.
 *
 * Every colour drawn by [MapLayerManager] resolves from this object so MapLibre output obeys
 * exactly the same contract as the Compose design system (see
 * `docs/PHASE_17_DESIGN_SYSTEM_SPEC.md` and `core-designsystem/theme/Color.kt`):
 *
 *  1. **Indigo is the brand.** Route geometry, stops, hand-picked points and selection all live in
 *     the indigo ramp.
 *  2. **Green means LIVE and nothing else.** Only a vehicle actually broadcasting GPS may be
 *     tinted with [LIVE_ACTIVE]. Terminal stops used to be green; they are now deep indigo.
 *  3. **Side A is indigo, side B is burnt orange.** The pair must stay distinguishable for the
 *     ~8% of riders with red-green colour vision deficiency, which is why side B is not green
 *     and not a second indigo.
 *
 * Hex strings are the MapLibre interchange format; they are the same values as the Compose tokens,
 * duplicated here because `feature-map` must not depend on the design-system module for rendering.
 */
object MapPalette {

    // ---- Indigo brand ramp ----
    const val INDIGO_300 = "#94A6FF"
    const val INDIGO_500 = "#4A5FE0"
    const val INDIGO_700 = "#24349E"
    const val INDIGO_800 = "#1A2775"
    const val INDIGO_900 = "#131C55"

    /** Primary route line (both directions share the brand; direction is stated in the UI). */
    const val ROUTE_INNER = INDIGO_700
    const val ROUTE_CASING = INDIGO_900

    /** Inbound direction: a lighter indigo rather than a second hue. */
    const val ROUTE_INNER_INBOUND = INDIGO_500
    const val ROUTE_CASING_INBOUND = INDIGO_800

    // ---- Stops ----
    const val STOP_FILL = INDIGO_500
    const val TERMINAL_FILL = INDIGO_800
    const val SELECTED_STOP_FILL = "#FF8F00"
    const val STOP_STROKE = "#FFFFFF"

    // ---- User location (deliberately not brand: it is a device signal, not app identity) ----
    const val USER_LOCATION = "#4285F4"

    // ---- LIVE / ACTIVE semantic green — the only green in the map ----
    const val LIVE_ACTIVE = "#00A86B"

    // ---- Compare Routes ----
    const val COMPARE_SIDE_A = "#4A5FE0"
    const val COMPARE_SIDE_A_CASING = "#1A2775"
    const val COMPARE_SIDE_B = "#C2410C"
    const val COMPARE_SIDE_B_CASING = "#7C2D12"
    const val COMPARE_SHARED_CORRIDOR = "#475569"
    const val COMPARE_STOP_SHARED = "#111827"
    const val COMPARE_STOP_UNIQUE_A = "#4A5FE0"
    const val COMPARE_STOP_UNIQUE_B = "#C2410C"

    // ---- Journey overlay ----
    const val JOURNEY_ALT = "#94A3B8"
    const val JOURNEY_WALK = "#475569"
    const val JOURNEY_BUS_CASING = "#0F172A"
    const val JOURNEY_MARKER_ORIGIN = INDIGO_500
    const val JOURNEY_MARKER_DESTINATION = "#2563EB"
    const val JOURNEY_MARKER_TRANSFER = "#F59E0B"
    const val JOURNEY_MARKER_BOARD = INDIGO_700
    const val JOURNEY_MARKER_ALIGHT = INDIGO_800
}
