package com.hcmcbustracker.core.designsystem.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

val LocalIsDarkTheme = staticCompositionLocalOf { false }
val LocalIsAmoledTheme = staticCompositionLocalOf { false }

/**
 * 1.2.0 colour scheme.
 *
 * `primary` is the indigo brand. `secondary` stays a cool blue for informational
 * emphasis. `tertiary` is deliberately NOT green — green only ever means LIVE, so
 * it lives in the semantic tokens ([LiveActive]) rather than in a Material role
 * that components would apply decoratively.
 */
val DarkColorScheme = darkColorScheme(
    primary = IndigoPrimaryLight,
    onPrimary = BackgroundDark,
    primaryContainer = IndigoContainerDark,
    onPrimaryContainer = Indigo50,
    secondary = BlueSecondaryLight,
    onSecondary = BackgroundDark,
    secondaryContainer = BlueContainerDark,
    onSecondaryContainer = Indigo50,
    tertiary = OrangeAccent,
    onTertiary = BackgroundDark,
    tertiaryContainer = AmberContainerDark,
    onTertiaryContainer = OrangeAccent,
    background = BackgroundDark,
    surface = SurfaceDark,
    surfaceVariant = SurfaceVariantDark,
    surfaceContainerLowest = BackgroundDark,
    surfaceContainerLow = SurfaceContainerLowDark,
    surfaceContainer = SurfaceContainerDark,
    surfaceContainerHigh = SurfaceContainerHighDark,
    surfaceContainerHighest = SurfaceVariantDark,
    onBackground = TextPrimaryDark,
    onSurface = TextPrimaryDark,
    onSurfaceVariant = TextSecondaryDark,
    error = RedApproaching,
    onError = Color.White,
    outline = DividerDark,
    outlineVariant = BorderSubtleDark
)

val LightColorScheme = lightColorScheme(
    primary = IndigoPrimary,
    onPrimary = SurfaceLight,
    primaryContainer = IndigoContainerLight,
    onPrimaryContainer = IndigoPrimaryDark,
    secondary = BlueSecondary,
    onSecondary = SurfaceLight,
    secondaryContainer = BlueContainerLight,
    onSecondaryContainer = BlueSecondaryDark,
    tertiary = OrangeAccent,
    onTertiary = SurfaceLight,
    tertiaryContainer = AmberContainerLight,
    onTertiaryContainer = Color(0xFF92400E),
    background = BackgroundLight,
    surface = SurfaceLight,
    surfaceVariant = SurfaceVariantLight,
    surfaceContainerLowest = SurfaceLight,
    surfaceContainerLow = SurfaceContainerLowLight,
    surfaceContainer = SurfaceContainerLight,
    surfaceContainerHigh = SurfaceContainerHighLight,
    surfaceContainerHighest = SurfaceVariantLight,
    onBackground = TextPrimaryLight,
    onSurface = TextPrimaryLight,
    onSurfaceVariant = TextSecondaryLight,
    error = RedApproaching,
    onError = Color.White,
    outline = DividerLight,
    outlineVariant = BorderSubtleLight
)

val AmoledColorScheme = darkColorScheme(
    primary = IndigoPrimaryLight,
    onPrimary = BackgroundAmoled,
    primaryContainer = IndigoContainerDark,
    onPrimaryContainer = Indigo50,
    secondary = BlueSecondaryLight,
    onSecondary = BackgroundAmoled,
    secondaryContainer = BlueContainerDark,
    onSecondaryContainer = Indigo50,
    tertiary = OrangeAccent,
    onTertiary = BackgroundAmoled,
    tertiaryContainer = AmberContainerDark,
    onTertiaryContainer = OrangeAccent,
    background = BackgroundAmoled,
    surface = SurfaceAmoled,
    surfaceVariant = SurfaceVariantAmoled,
    surfaceContainerLowest = BackgroundAmoled,
    surfaceContainerLow = SurfaceContainerLowAmoled,
    surfaceContainer = SurfaceContainerAmoled,
    surfaceContainerHigh = SurfaceContainerHighAmoled,
    surfaceContainerHighest = SurfaceVariantAmoled,
    onBackground = TextPrimaryDark,
    onSurface = TextPrimaryDark,
    onSurfaceVariant = TextSecondaryDark,
    error = RedApproaching,
    onError = Color.White,
    outline = DividerAmoled,
    outlineVariant = BorderSubtleAmoled
)

/**
 * Accessor for subtle hairline borders adapted to active app theme (including manual Light/Dark/AMOLED override).
 */
val ColorScheme.borderSubtle: Color
    @Composable
    @ReadOnlyComposable
    get() = when {
        LocalIsAmoledTheme.current -> BorderSubtleAmoled
        LocalIsDarkTheme.current -> BorderSubtleDark
        else -> BorderSubtleLight
    }

/**
 * Accessor for shimmer base color adapted to active app theme.
 */
val ColorScheme.shimmerBase: Color
    @Composable
    @ReadOnlyComposable
    get() = if (LocalIsDarkTheme.current) ShimmerBaseDark else ShimmerBaseLight

/**
 * Accessor for shimmer highlight color adapted to active app theme.
 */
val ColorScheme.shimmerHighlight: Color
    @Composable
    @ReadOnlyComposable
    get() = if (LocalIsDarkTheme.current) ShimmerHighlightDark else ShimmerHighlightLight

/**
 * The single sanctioned LIVE / ACTIVE green, theme-resolved.
 *
 * Any surface that renders a genuinely live signal (a vehicle reporting GPS, an
 * ETA computed from realtime data, a matched in-service vehicle) must read its
 * accent from here. Nothing else may use green — see `Color.kt` for the identity
 * contract enforced by `DesignTokensTest`.
 */
val ColorScheme.liveAccent: Color
    @Composable
    @ReadOnlyComposable
    get() = if (LocalIsDarkTheme.current) LiveActiveDark else LiveActive

/** Theme-resolved LIVE text colour that clears 4.5:1 on the matching surface. */
val ColorScheme.liveAccentOnSurface: Color
    @Composable
    @ReadOnlyComposable
    get() = if (LocalIsDarkTheme.current) LiveActiveDark else LiveActiveText

/** Theme-resolved LIVE chip container. */
val ColorScheme.liveContainer: Color
    @Composable
    @ReadOnlyComposable
    get() = if (LocalIsDarkTheme.current) LiveActiveContainerDark else LiveActiveContainer

/**
 * Theme-resolved WARNING / ATTENTION accent (icon, marker, hairline).
 *
 * Amber means "degraded or needs notice": stale tracking, a delay, a data-quality caveat.
 * It carries no liveness, so it must never be swapped for the LIVE green.
 */
val ColorScheme.warningAccent: Color
    @Composable
    @ReadOnlyComposable
    get() = if (LocalIsDarkTheme.current) WarningAccentDark else WarningAccentLight

/**
 * Theme-resolved WARNING text colour that clears 4.5:1 on [warningContainer].
 */
val ColorScheme.warningText: Color
    @Composable
    @ReadOnlyComposable
    get() = if (LocalIsDarkTheme.current) WarningTextDark else WarningTextLight

/**
 * Theme-resolved WARNING chip / banner container.
 */
val ColorScheme.warningContainer: Color
    @Composable
    @ReadOnlyComposable
    get() = if (LocalIsDarkTheme.current) WarningContainerDark else WarningContainerLight

/**
 * Theme-resolved NEUTRAL container for content with no urgency at all — unknown or
 * disabled values, unchanged routes, schedule-only placeholders, secondary metadata chips.
 */
val ColorScheme.neutralContainer: Color
    @Composable
    @ReadOnlyComposable
    get() = if (LocalIsDarkTheme.current) NeutralContainerDark else NeutralContainerLight

/**
 * Theme-resolved NEUTRAL text colour for the same low-urgency content. Deliberately
 * desaturated so it cannot be mistaken for LIVE (green) or WARNING (amber).
 */
val ColorScheme.neutralText: Color
    @Composable
    @ReadOnlyComposable
    get() = if (LocalIsDarkTheme.current) NeutralTextDark else NeutralTextLight

/**
 * Theme-resolved JOURNEY ORIGIN marker — the structural start of a route or leg.
 *
 * Endpoints are STRUCTURAL, NOT LIVE: an origin marker only says where a journey begins.
 * It is therefore an indigo brand colour and green must NOT be used here — green is
 * reserved for genuinely live/active signals (see [liveAccent]).
 */
val ColorScheme.endpointOrigin: Color
    @Composable
    @ReadOnlyComposable
    get() = if (LocalIsDarkTheme.current) EndpointOriginDark else EndpointOrigin

/**
 * Theme-resolved JOURNEY DESTINATION marker — the structural end of a route or leg.
 *
 * Endpoints are STRUCTURAL, NOT LIVE: a destination marker only says where a journey ends.
 * It uses the burnt-orange Compare Side B accent for contrast against [endpointOrigin], and
 * green must NOT be used here — green is reserved for genuinely live/active signals.
 */
val ColorScheme.endpointDestination: Color
    @Composable
    @ReadOnlyComposable
    get() = if (LocalIsDarkTheme.current) EndpointDestinationDark else EndpointDestination

/** Theme-resolved comparison side A colour (indigo family). */
val ColorScheme.compareSideA: Color
    @Composable
    @ReadOnlyComposable
    get() = if (LocalIsDarkTheme.current) CompareSideADark else CompareSideA

/** Theme-resolved comparison side B colour (burnt orange). */
val ColorScheme.compareSideB: Color
    @Composable
    @ReadOnlyComposable
    get() = if (LocalIsDarkTheme.current) CompareSideBDark else CompareSideB

/** Theme-resolved neutral colour for geometry shared by both compared routes. */
val ColorScheme.compareSharedCorridor: Color
    @Composable
    @ReadOnlyComposable
    get() = if (LocalIsDarkTheme.current) CompareSharedCorridorDark else CompareSharedCorridor

/** Theme-resolved marker colour for a stop served by both compared routes. */
val ColorScheme.compareSharedStop: Color
    @Composable
    @ReadOnlyComposable
    get() = if (LocalIsDarkTheme.current) CompareSharedStopDark else CompareSharedStop

@Composable
fun HcmcBusTrackerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    amoledTheme: Boolean = false,
    dynamicColor: Boolean = false, // Default false to enforce unified transit brand identity
    content: @Composable () -> Unit
) {
    val effectiveDark = darkTheme || amoledTheme
    val colorScheme = when {
        amoledTheme -> AmoledColorScheme
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (effectiveDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        effectiveDark -> DarkColorScheme
        else -> LightColorScheme
    }

    CompositionLocalProvider(
        LocalIsDarkTheme provides effectiveDark,
        LocalIsAmoledTheme provides amoledTheme
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = HcmcTypography,
            shapes = HcmcShapes,
            content = content
        )
    }
}
