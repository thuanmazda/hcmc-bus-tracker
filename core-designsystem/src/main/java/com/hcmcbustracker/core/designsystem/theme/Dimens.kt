package com.hcmcbustracker.core.designsystem.theme

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Standardized spacing, sizing, radius, and elevation tokens for HCMC Bus Tracker.
 *
 * Follows a 4dp/8dp grid system with Apple HIG touch target guidelines, and the
 * Phase 17 design-system overhaul (see `docs/PHASE_17_DESIGN_SYSTEM_SPEC.md`).
 *
 * The radius ramp was widened in 1.2.0 to give surfaces a softer, more
 * contemporary silhouette: cards are now 20dp and sheets 28dp. Every consumer
 * reads the semantic token (`RadiusCard`, `RadiusSheet`, ...) rather than a raw
 * dp literal, so the whole app re-shapes from this single file.
 */
object TransitDimens {
    // Spacing
    val Spacing2xs: Dp = 2.dp
    val SpacingXs: Dp = 4.dp
    val SpacingSm: Dp = 8.dp
    val SpacingMd: Dp = 12.dp
    val SpacingBase: Dp = 16.dp
    val SpacingLg: Dp = 20.dp
    val SpacingXl: Dp = 24.dp
    val Spacing2xl: Dp = 32.dp
    val Spacing3xl: Dp = 40.dp
    val Spacing4xl: Dp = 48.dp

    // Corner Radii (1.2.0 ramp: 4 / 6 / 10 / 14 / 16 / 20 / 24 / 28)
    val RadiusNone: Dp = 0.dp
    val Radius2xs: Dp = 4.dp
    val RadiusXs: Dp = 6.dp
    val RadiusSm: Dp = 10.dp
    val RadiusMd: Dp = 14.dp
    val RadiusLg: Dp = 16.dp
    val RadiusCard: Dp = 20.dp
    val RadiusXl: Dp = 24.dp
    val RadiusSheet: Dp = 28.dp
    val Radius2xl: Dp = 32.dp
    val RadiusPill: Dp = 999.dp

    // Elevation (contract: 0 / 1 / 3 / 6 / 10)
    val ElevationNone: Dp = 0.dp
    val ElevationLow: Dp = 1.dp
    val ElevationMedium: Dp = 3.dp
    val ElevationHigh: Dp = 6.dp
    val ElevationFloating: Dp = 10.dp

    // Icon Sizes
    val Icon2xs: Dp = 12.dp
    val IconXs: Dp = 14.dp
    val IconSm: Dp = 16.dp
    val IconMd: Dp = 20.dp
    val IconLg: Dp = 24.dp
    val IconXl: Dp = 32.dp
    val Icon2xl: Dp = 48.dp

    // Component Dimensions
    val ButtonHeightDefault: Dp = 48.dp
    val ButtonHeightSmall: Dp = 36.dp
    val SearchBarHeight: Dp = 52.dp
    val MinTouchTargetSize: Dp = 48.dp
    val BadgeHeight: Dp = 24.dp
    val SheetHandleWidth: Dp = 36.dp
    val SheetHandleHeight: Dp = 4.dp
    val CardBorderWidth: Dp = 0.5.dp

    // Navigation shell
    val NavigationBarHeight: Dp = 80.dp
    val NavigationRailWidth: Dp = 88.dp
    val NavigationRailExpandedWidth: Dp = 200.dp

    // Content breathing room
    val ScreenHorizontalPadding: Dp = 16.dp
    val SectionGap: Dp = 24.dp
}
