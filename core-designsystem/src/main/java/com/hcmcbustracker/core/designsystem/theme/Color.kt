package com.hcmcbustracker.core.designsystem.theme

import androidx.compose.ui.graphics.Color

// =============================================================================================
// HCMC BUS TRACKER 1.2.0 — COLOUR TOKENS
//
// IDENTITY CONTRACT (enforced by DesignTokensTest):
//   1. Indigo is the brand colour. Used for navigation, primary actions, selection, structure.
//   2. Green is SEMANTIC ONLY. Reserved exclusively for LIVE / ACTIVE / FRESH states (a vehicle
//      broadcasting GPS, a matched live vehicle, an arrival derived from realtime data).
//      It must never be used as a brand or decorative colour.
//   3. Indigo / burnt-orange are the comparison-side colours, for side A / side B
//      differentiation in Compare Routes and dual-vehicle tracking.
// =============================================================================================

// ---------------------------------------------------------------------------------------------
// Indigo brand ramp
// ---------------------------------------------------------------------------------------------
val Indigo50 = Color(0xFFEEF1FF)
val Indigo100 = Color(0xFFDDE3FF)
val Indigo200 = Color(0xFFBFC9FF)
val Indigo300 = Color(0xFF94A6FF)
val Indigo400 = Color(0xFF6C81F7)
val Indigo500 = Color(0xFF4A5FE0)
val Indigo600 = Color(0xFF3446C4)
val Indigo700 = Color(0xFF24349E)
val Indigo800 = Color(0xFF1A2775)
val Indigo900 = Color(0xFF131C55)
val Indigo950 = Color(0xFF0C123D)

// Brand aliases — the primary identity surface
val IndigoPrimary = Indigo700            // Light-mode primary
val IndigoPrimaryDark = Indigo900        // Deep brand, on-container text in light mode
val IndigoPrimaryLight = Indigo300       // Dark-mode primary (contrast on BackgroundDark)
val IndigoContainerLight = Indigo100
val IndigoContainerDark = Indigo900

// ---------------------------------------------------------------------------------------------
// LIVE / ACTIVE semantic green — the ONLY sanctioned use of green in the product
// ---------------------------------------------------------------------------------------------
val LiveActive = Color(0xFF00A86B)              // Live marker fill, live status dot (light)
val LiveActiveText = Color(0xFF00734A)          // Live text on light surfaces (>= 4.5:1)
val LiveActiveDark = Color(0xFF34D399)          // Live marker / text on dark surfaces
val LiveActiveContainer = Color(0xFFD1FAE5)     // Light live chip background
val LiveActiveContainerDark = Color(0xFF064E3B) // Dark live chip background
val LiveActiveOutline = Color(0xFF059669)

// ---------------------------------------------------------------------------------------------
// WARNING / ATTENTION semantics — amber.
//
// Amber is the "degraded but not failed" signal: a stale GPS fix, a delay, a data-quality
// caveat, a service notice. It is deliberately NOT green (that is LIVE only) and NOT red
// (that is failure). Screens must read these instead of hardcoding amber hex values.
// ---------------------------------------------------------------------------------------------
val WarningContainerLight = Color(0xFFFEF3C7)
val WarningContainerDark = Color(0xFF451A03)
val WarningTextLight = Color(0xFF92400E)        // Warning text on light surfaces (>= 4.5:1)
val WarningTextDark = Color(0xFFFBBF24)         // Warning text on dark surfaces
val WarningAccentLight = Color(0xFFD97706)      // Warning icon / marker on light surfaces
val WarningAccentDark = Color(0xFFF59E0B)       // Warning icon / marker on dark surfaces

// ---------------------------------------------------------------------------------------------
// NEUTRAL / MUTED semantics — deliberately desaturated slate.
//
// For content that is present but carries no urgency: disabled or unknown values, unchanged
// routes, "scheduled time only" placeholders, secondary metadata chips. Using Neutral keeps
// such content from being mistaken for LIVE (green) or WARNING (amber).
// ---------------------------------------------------------------------------------------------
val NeutralContainerLight = Color(0xFFF1F5F9)
val NeutralContainerDark = Color(0xFF232C48)
val NeutralTextLight = Color(0xFF64748B)
val NeutralTextDark = Color(0xFF94A3B8)

// ---------------------------------------------------------------------------------------------
// Compare Routes side colours (side A / side B must stay maximally distinguishable,
// and side A must never collapse onto the brand primary — it carries a lighter indigo plus
// a deep casing so the pair still reads as "same family, different route").
// ---------------------------------------------------------------------------------------------
val CompareSideA = Indigo500                    // Side A — lighter indigo, distinct from Indigo700
val CompareSideACasing = Indigo800              // Side A casing / outline
val CompareSideADark = Indigo300                // Side A on dark surfaces

val CompareSideB = Color(0xFFC2410C)            // Side B — burnt orange
val CompareSideBCasing = Color(0xFF7C2D12)
val CompareSideBDark = Color(0xFFFB923C)

val CompareSharedCorridor = Color(0xFF475569)   // Shared geometry — deliberately neutral
val CompareSharedCorridorDark = Color(0xFFCBD5E1)
val CompareSharedStop = Color(0xFF111827)
val CompareSharedStopDark = Color(0xFFF8FAFC)

// Semantic aliases for the two dual-tracking slots. Previously Emerald/Sapphire; emerald is
// now reserved for LIVE, so slot 1 moved into the indigo family.
val BusSlot1Color = CompareSideA
val BusSlot2Color = CompareSideB

// CDN-supplied route colours fall back to the brand primary
val DefaultRouteColor = IndigoPrimary

// ---------------------------------------------------------------------------------------------
// JOURNEY ENDPOINT semantics — origin / destination markers for a route or leg.
//
// These are STRUCTURAL, NOT LIVE. An endpoint marker says "the journey starts here / ends
// here" — it is not a realtime signal, so it must never be rendered in the LIVE green. Origin
// resolves to the indigo brand family (structure/navigation) and destination to the burnt-
// orange Compare Side B accent, keeping the pair distinguishable without borrowing green.
// Declared after the indigo and Compare ramp above so the aliases resolve to initialised values.
// ---------------------------------------------------------------------------------------------
val EndpointOrigin = IndigoPrimary              // Leg/route start marker (light)
val EndpointOriginDark = IndigoPrimaryLight     // Leg/route start marker (dark)
val EndpointDestination = CompareSideB          // Leg/route end marker (light)
val EndpointDestinationDark = CompareSideBDark  // Leg/route end marker (dark)

// ---------------------------------------------------------------------------------------------
// Tonal containers (kept non-brand so they do not compete with indigo)
// ---------------------------------------------------------------------------------------------
val BlueContainerLight = Color(0xFFDBEAFE)
val BlueContainerDark = Color(0xFF1E3A5F)
val AmberContainerLight = Color(0xFFFEF3C7)
val AmberContainerDark = Color(0xFF451A03)

// ---------------------------------------------------------------------------------------------
// Secondary & accent
// ---------------------------------------------------------------------------------------------
val BlueSecondary = Color(0xFF2563EB)
val BlueSecondaryLight = Color(0xFF60A5FA)
val BlueSecondaryDark = Color(0xFF1D4ED8)
val OrangeAccent = Color(0xFFFF9500)
val RedApproaching = Color(0xFFFF3B30)
val YellowWarning = Color(0xFFFFCC00)
val PurpleMetro = Color(0xFF5856D6)
val TealEco = Color(0xFF30B0C7)

// ---------------------------------------------------------------------------------------------
// Backwards-compatible aliases.
//
// Retained so existing call sites keep compiling. They now resolve to the INDIGO brand family:
// the green names are intentionally no longer green, because green is reserved for LIVE state.
// New code must use the semantic names (IndigoPrimary, LiveActive, CompareSideA, ...).
// ---------------------------------------------------------------------------------------------
val GreenPrimary = IndigoPrimary
val GreenPrimaryDark = IndigoPrimaryDark
val GreenPrimaryLight = IndigoPrimaryLight
val GreenContainerLight = IndigoContainerLight
val GreenContainerDark = IndigoContainerDark

// ---------------------------------------------------------------------------------------------
// ETA confidence semantics — "Live" is green because it genuinely means LIVE
// ---------------------------------------------------------------------------------------------
val ConfidenceLive = LiveActive
val ConfidenceSchedule = Color(0xFF2563EB)
val ConfidenceApprox = Color(0xFFD97706)
val ConfidenceInsufficient = Color(0xFF64748B)

// Transfer risk semantics
val TransferComfortable = Color(0xFF059669)
val TransferTight = Color(0xFFD97706)
val TransferMissed = Color(0xFFDC2626)

// ---------------------------------------------------------------------------------------------
// GPS / realtime freshness semantics
// ---------------------------------------------------------------------------------------------
val StatusFresh = LiveActive
val StatusSlightDelay = Color(0xFFFFCC00)
val StatusDelayed = Color(0xFFFF9500)
val StatusStale = Color(0xFF8E8E93)
val StatusSuccess = LiveActive

// ---------------------------------------------------------------------------------------------
// Neutral surfaces — Light
// ---------------------------------------------------------------------------------------------
val BackgroundLight = Color(0xFFF5F7FA)
val SurfaceLight = Color(0xFFFFFFFF)
val SurfaceVariantLight = Color(0xFFE9EEF5)
val SurfaceContainerLowLight = Color(0xFFF8FAFC)
val SurfaceContainerLight = Color(0xFFF1F5F9)
val SurfaceContainerHighLight = Color(0xFFE2E8F0)
val TextPrimaryLight = Color(0xFF0F172A)
val TextSecondaryLight = Color(0xFF475569)
val TextTertiaryLight = Color(0xFF64748B)
val DividerLight = Color(0xFFE2E8F0)
val BorderSubtleLight = Color(0x1A0F172A)

// ---------------------------------------------------------------------------------------------
// Neutral surfaces — Dark (indigo-tinted slate so it reads as part of the brand)
// ---------------------------------------------------------------------------------------------
val BackgroundDark = Color(0xFF0A0E1A)
val SurfaceDark = Color(0xFF141A2B)
val SurfaceVariantDark = Color(0xFF1D2540)
val SurfaceContainerLowDark = Color(0xFF0F1424)
val SurfaceContainerDark = Color(0xFF171E32)
val SurfaceContainerHighDark = Color(0xFF232C48)
val TextPrimaryDark = Color(0xFFF1F5F9)
val TextSecondaryDark = Color(0xFF94A3B8)
val TextTertiaryDark = Color(0xFF64748B)
val DividerDark = Color(0xFF2A3352)
val BorderSubtleDark = Color(0x26F1F5F9)

// ---------------------------------------------------------------------------------------------
// Neutral surfaces — AMOLED True Black (v1.2.1 OLED battery-saving theme)
// ---------------------------------------------------------------------------------------------
val BackgroundAmoled = Color(0xFF000000)
val SurfaceAmoled = Color(0xFF0B0E17)
val SurfaceVariantAmoled = Color(0xFF141A2A)
val SurfaceContainerLowAmoled = Color(0xFF070A11)
val SurfaceContainerAmoled = Color(0xFF0E1320)
val SurfaceContainerHighAmoled = Color(0xFF1A2238)
val DividerAmoled = Color(0xFF1F2842)
val BorderSubtleAmoled = Color(0x2EF1F5F9)

// ---------------------------------------------------------------------------------------------
// Shimmer
// ---------------------------------------------------------------------------------------------
val ShimmerBaseLight = Color(0xFFE2E8F0)
val ShimmerHighlightLight = Color(0xFFF8FAFC)
val ShimmerBaseDark = Color(0xFF1E293B)
val ShimmerHighlightDark = Color(0xFF334155)
