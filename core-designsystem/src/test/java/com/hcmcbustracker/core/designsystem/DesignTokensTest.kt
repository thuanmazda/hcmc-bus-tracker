package com.hcmcbustracker.core.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.hcmcbustracker.core.designsystem.component.parseRouteColor
import com.hcmcbustracker.core.designsystem.theme.AmoledColorScheme
import com.hcmcbustracker.core.designsystem.theme.BackgroundAmoled
import com.hcmcbustracker.core.designsystem.theme.BlueContainerDark
import com.hcmcbustracker.core.designsystem.theme.BlueContainerLight
import com.hcmcbustracker.core.designsystem.theme.BusSlot1Color
import com.hcmcbustracker.core.designsystem.theme.BusSlot2Color
import com.hcmcbustracker.core.designsystem.theme.CompareSideA
import com.hcmcbustracker.core.designsystem.theme.CompareSideB
import com.hcmcbustracker.core.designsystem.theme.ConfidenceApprox
import com.hcmcbustracker.core.designsystem.theme.ConfidenceLive
import com.hcmcbustracker.core.designsystem.theme.DarkColorScheme
import com.hcmcbustracker.core.designsystem.theme.DefaultRouteColor
import com.hcmcbustracker.core.designsystem.theme.HcmcTypography
import com.hcmcbustracker.core.designsystem.theme.IndigoPrimary
import com.hcmcbustracker.core.designsystem.theme.LightColorScheme
import com.hcmcbustracker.core.designsystem.theme.LiveActive
import com.hcmcbustracker.core.designsystem.theme.StatusFresh
import com.hcmcbustracker.core.designsystem.theme.SurfaceContainerDark
import com.hcmcbustracker.core.designsystem.theme.SurfaceContainerLight
import com.hcmcbustracker.core.designsystem.theme.TransitDimens
import com.hcmcbustracker.core.designsystem.theme.tabularNumbers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class DesignTokensTest {

    @Test
    fun parseRouteColor_handlesNullAndBlank() {
        assertEquals(DefaultRouteColor, parseRouteColor(null))
        assertEquals(DefaultRouteColor, parseRouteColor(""))
        assertEquals(DefaultRouteColor, parseRouteColor("   "))
    }

    @Test
    fun parseRouteColor_handlesInvalidHex() {
        assertEquals(DefaultRouteColor, parseRouteColor("invalid"))
        assertEquals(DefaultRouteColor, parseRouteColor("#XYZ"))
        assertEquals(DefaultRouteColor, parseRouteColor("00FF00")) // missing leading #
    }

    @Test
    fun parseRouteColor_parsesStandard6DigitHex() {
        val color = parseRouteColor("#FF0000")
        assertEquals(Color(0xFFFF0000), color)

        val blueColor = parseRouteColor("#007AFF")
        assertEquals(Color(0xFF007AFF), blueColor)
    }

    @Test
    fun parseRouteColor_parses8DigitHexWithAlpha() {
        val transparentRed = parseRouteColor("#80FF0000")
        assertEquals(Color(0x80FF0000), transparentRed)
    }

    @Test
    fun transitDimens_verifyTouchTargetsAndShapeRamp() {
        assertEquals(48.dp, TransitDimens.ButtonHeightDefault)
        assertEquals(48.dp, TransitDimens.MinTouchTargetSize)
        assertEquals(52.dp, TransitDimens.SearchBarHeight)
        // 1.2.0 shape overhaul — cards and sheets are rounder than the Material default.
        assertEquals(10.dp, TransitDimens.RadiusSm)
        assertEquals(14.dp, TransitDimens.RadiusMd)
        assertEquals(20.dp, TransitDimens.RadiusCard)
        assertEquals(28.dp, TransitDimens.RadiusSheet)
        assertEquals(999.dp, TransitDimens.RadiusPill)
    }

    @Test
    fun transitDimens_radiusRampIsMonotonic() {
        val ramp = listOf(
            TransitDimens.RadiusNone,
            TransitDimens.Radius2xs,
            TransitDimens.RadiusXs,
            TransitDimens.RadiusSm,
            TransitDimens.RadiusMd,
            TransitDimens.RadiusLg,
            TransitDimens.RadiusCard,
            TransitDimens.RadiusXl,
            TransitDimens.RadiusSheet,
            TransitDimens.Radius2xl
        )
        ramp.zipWithNext().forEach { (smaller, larger) ->
            assert(smaller < larger) { "Radius ramp must increase: $smaller !< $larger" }
        }
    }

    @Test
    fun transitDimens_elevationContractIsOrdered() {
        assertEquals(0.dp, TransitDimens.ElevationNone)
        assertEquals(1.dp, TransitDimens.ElevationLow)
        assertEquals(3.dp, TransitDimens.ElevationMedium)
        assertEquals(6.dp, TransitDimens.ElevationHigh)
        assertEquals(10.dp, TransitDimens.ElevationFloating)
    }

    @Test
    fun v120ColorSchemes_setExplicitNonLavenderContainersAndDistinctSlots() {
        assertEquals(BlueContainerLight, LightColorScheme.secondaryContainer)
        assertEquals(BlueContainerDark, DarkColorScheme.secondaryContainer)
        assertEquals(SurfaceContainerLight, LightColorScheme.surfaceContainer)
        assertEquals(SurfaceContainerDark, DarkColorScheme.surfaceContainer)
        assertNotEquals(BusSlot1Color, BusSlot2Color)
        assertNotEquals(ConfidenceLive, ConfidenceApprox)
        assertEquals("tnum", HcmcTypography.titleLarge.tabularNumbers().fontFeatureSettings)
    }

    /**
     * The identity contract, as an assertion: indigo is the brand primary in both
     * themes, the two comparison sides never collide with each other or with brand,
     * and green exists only under LIVE semantics.
     */
    @Test
    fun v120Identity_indigoIsBrandAndGreenIsLiveOnly() {
        assertEquals(IndigoPrimary, LightColorScheme.primary)
        assertEquals(DefaultRouteColor, IndigoPrimary)
        assertNotEquals(IndigoPrimary, CompareSideA)
        assertNotEquals(IndigoPrimary, CompareSideB)
        assertNotEquals(CompareSideA, CompareSideB)
        assertEquals(CompareSideA, BusSlot1Color)
        assertEquals(CompareSideB, BusSlot2Color)
        // Green is reachable only through LIVE semantics — never as a brand role.
        assertEquals(LiveActive, ConfidenceLive)
        assertEquals(LiveActive, StatusFresh)
        assertNotEquals(LiveActive, LightColorScheme.primary)
        assertNotEquals(LiveActive, DarkColorScheme.primary)
        assertNotEquals(LiveActive, LightColorScheme.tertiary)
        assertNotEquals(LiveActive, LightColorScheme.secondary)
    }

    @Test
    fun typography_v120ScaleIsLifted() {
        assertEquals(34f, HcmcTypography.displayLarge.fontSize.value)
        assertEquals(30f, HcmcTypography.displayMedium.fontSize.value)
        assertEquals(26f, HcmcTypography.displaySmall.fontSize.value)
        assertEquals(24f, HcmcTypography.headlineLarge.fontSize.value)
        assertEquals(21f, HcmcTypography.headlineMedium.fontSize.value)
        assertEquals(18f, HcmcTypography.headlineSmall.fontSize.value)
        // Accessibility floor: label text must never drop below 11sp.
        assertEquals(11f, HcmcTypography.labelSmall.fontSize.value)
    }

    @Test
    fun amoledColorScheme_usesTrueBlackAndPreservesIdentityContract() {
        assertEquals(BackgroundAmoled, AmoledColorScheme.background)
        assertEquals(Color(0xFF000000), AmoledColorScheme.background)
        assertNotEquals(LiveActive, AmoledColorScheme.primary)
        assertNotEquals(LiveActive, AmoledColorScheme.secondary)
        assertNotEquals(LiveActive, AmoledColorScheme.tertiary)
        assertEquals(SurfaceContainerDark, DarkColorScheme.surfaceContainer)
    }
}
