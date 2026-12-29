package com.hcmcbustracker.core.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hcmcbustracker.core.designsystem.theme.Indigo600
import com.hcmcbustracker.core.designsystem.theme.Indigo700
import com.hcmcbustracker.core.designsystem.theme.Indigo800
import com.hcmcbustracker.core.designsystem.theme.Indigo900
import com.hcmcbustracker.core.designsystem.theme.Indigo950
import com.hcmcbustracker.core.designsystem.theme.LocalIsDarkTheme
import com.hcmcbustracker.core.designsystem.theme.OrangeAccent
import com.hcmcbustracker.core.designsystem.theme.StatusFresh
import com.hcmcbustracker.core.designsystem.theme.StatusStale
import com.hcmcbustracker.core.designsystem.theme.TransitDimens
import com.hcmcbustracker.core.designsystem.theme.liveAccent
import com.hcmcbustracker.core.designsystem.theme.liveAccentOnSurface
import com.hcmcbustracker.core.designsystem.theme.liveContainer
import com.hcmcbustracker.core.designsystem.theme.neutralText
import com.hcmcbustracker.core.designsystem.theme.tabularNumbers
import com.hcmcbustracker.core.designsystem.theme.warningAccent

/**
 * Signal tier for rendering compact GPS freshness arc indicators on tabular vehicle rows.
 */
enum class GpsSignalTier {
    FRESH,
    SLIGHT_DELAY,
    DELAYED,
    STALE,
    UNKNOWN
}

/**
 * Curved Indigo brand header adapted from modern transit stop detail layouts.
 * Keeps Indigo as the brand surface (never green) with translucent circular icon actions.
 */
@Composable
fun CurvedTransitHeader(
    title: String,
    subtitle: String? = null,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val isDark = LocalIsDarkTheme.current
    val gradientColors = if (isDark) {
        listOf(Indigo950, Indigo900, Indigo800)
    } else {
        listOf(Indigo800, Indigo700, Indigo600)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                brush = Brush.linearGradient(colors = gradientColors),
                shape = RoundedCornerShape(
                    bottomStart = TransitDimens.RadiusSheet,
                    bottomEnd = TransitDimens.RadiusSheet
                )
            )
            .statusBarsPadding()
            .padding(
                start = TransitDimens.SpacingBase,
                end = TransitDimens.SpacingBase,
                top = TransitDimens.SpacingSm,
                bottom = TransitDimens.SpacingLg
            )
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingMd)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.16f),
                    border = BorderStroke(TransitDimens.CardBorderWidth, Color.White.copy(alpha = 0.2f))
                ) {
                    IconButton(
                        onClick = onBackClick,
                        modifier = Modifier.size(TransitDimens.ButtonHeightSmall + TransitDimens.SpacingXs)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Quay lại",
                            tint = Color.White
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm),
                    verticalAlignment = Alignment.CenterVertically,
                    content = actions
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingXs)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.88f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Translucent circular icon button tailored for [CurvedTransitHeader].
 */
@Composable
fun HeaderCircleIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = Color.White.copy(alpha = 0.16f),
        border = BorderStroke(TransitDimens.CardBorderWidth, Color.White.copy(alpha = 0.2f)),
        modifier = modifier
    ) {
        IconButton(
            onClick = onClick,
            modifier = Modifier.size(TransitDimens.ButtonHeightSmall + TransitDimens.SpacingXs),
            content = content
        )
    }
}

/**
 * Horizontal bus-to-stop progress track: solid stroke behind the moving bus icon,
 * dashed muted remaining segment ahead, and a bullseye stop pin at the destination.
 */
@Composable
fun BusToStopProgressTrack(
    progress: Float,
    accentColor: Color,
    modifier: Modifier = Modifier,
    destinationColor: Color = MaterialTheme.colorScheme.error,
    trackColor: Color = MaterialTheme.colorScheme.outlineVariant
) {
    val clamped = progress.coerceIn(0.06f, 0.94f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(28.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
        ) {
            val cy = size.height / 2f
            val endX = size.width - 10.dp.toPx()
            val busX = endX * clamped
            val strokePx = 4.dp.toPx()

            // Solid progress track behind the vehicle
            drawLine(
                color = accentColor,
                start = Offset(4.dp.toPx(), cy),
                end = Offset(busX, cy),
                strokeWidth = strokePx,
                cap = StrokeCap.Round
            )

            // Dashed remaining track ahead to target stop
            drawLine(
                color = trackColor,
                start = Offset(busX + 12.dp.toPx(), cy),
                end = Offset(endX - 10.dp.toPx(), cy),
                strokeWidth = strokePx,
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 14f), 0f)
            )

            // Bullseye stop destination marker
            drawCircle(
                color = destinationColor.copy(alpha = 0.22f),
                radius = 9.dp.toPx(),
                center = Offset(endX, cy)
            )
            drawCircle(
                color = destinationColor,
                radius = 5.5.dp.toPx(),
                center = Offset(endX, cy)
            )
            drawCircle(
                color = Color.White,
                radius = 2.2.dp.toPx(),
                center = Offset(endX, cy)
            )
        }

        // Mini bus badge positioned smoothly along the track
        Row(modifier = Modifier.fillMaxWidth()) {
            Spacer(modifier = Modifier.weight(clamped))
            Surface(
                shape = CircleShape,
                color = accentColor,
                shadowElevation = TransitDimens.ElevationLow,
                modifier = Modifier.size(22.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.DirectionsBus,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(TransitDimens.IconXs)
                    )
                }
            }
            Spacer(modifier = Modifier.weight((1f - clamped).coerceAtLeast(0.01f)))
        }
    }
}

/**
 * Compact 3-arc GPS signal freshness icon rendered beside ETA cells in dense vehicle tables.
 */
@Composable
fun GpsSignalBarsIcon(
    tier: GpsSignalTier,
    modifier: Modifier = Modifier,
    size: Dp = 18.dp
) {
    val activeColor = when (tier) {
        GpsSignalTier.FRESH -> StatusFresh
        GpsSignalTier.SLIGHT_DELAY -> MaterialTheme.colorScheme.warningAccent
        GpsSignalTier.DELAYED -> OrangeAccent
        GpsSignalTier.STALE -> StatusStale
        GpsSignalTier.UNKNOWN -> MaterialTheme.colorScheme.neutralText
    }
    val inactiveColor = activeColor.copy(alpha = 0.25f)
    val litArcs = when (tier) {
        GpsSignalTier.FRESH -> 3
        GpsSignalTier.SLIGHT_DELAY -> 2
        GpsSignalTier.DELAYED -> 2
        GpsSignalTier.STALE -> 1
        GpsSignalTier.UNKNOWN -> 0
    }

    Canvas(modifier = modifier.size(size)) {
        val origin = Offset(this.size.width * 0.16f, this.size.height * 0.84f)
        val strokeWidth = (this.size.minDimension * 0.11f).coerceAtLeast(1.5f)
        val radii = listOf(0.32f, 0.56f, 0.80f)

        // Corner broadcast dot
        drawCircle(
            color = if (litArcs > 0) activeColor else inactiveColor,
            radius = strokeWidth * 0.72f,
            center = origin
        )

        radii.forEachIndexed { idx, factor ->
            val r = this.size.minDimension * factor
            drawArc(
                color = if (idx < litArcs) activeColor else inactiveColor,
                startAngle = 270f,
                sweepAngle = 90f,
                useCenter = false,
                topLeft = Offset(origin.x - r, origin.y - r),
                size = Size(r * 2f, r * 2f),
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
        }
    }
}

/**
 * Highlighted ETA + remaining distance box used in live vehicle tracking sheets.
 * Green container is used EXCLUSIVELY when [isLive] is true and [isUrgent] is false.
 */
@Composable
fun EtaHighlightBox(
    etaValueText: String,
    remainingDistanceText: String,
    targetStopText: String,
    isLive: Boolean,
    modifier: Modifier = Modifier,
    isUrgent: Boolean = false
) {
    val containerColor = when {
        isUrgent -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)
        isLive -> MaterialTheme.colorScheme.liveContainer.copy(alpha = 0.6f)
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    }
    val etaColor = when {
        isUrgent -> MaterialTheme.colorScheme.error
        isLive -> MaterialTheme.colorScheme.liveAccentOnSurface
        else -> MaterialTheme.colorScheme.onSurface
    }
    val pinTint = if (isUrgent || isLive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(TransitDimens.RadiusLg),
        color = containerColor,
        border = BorderStroke(
            width = TransitDimens.CardBorderWidth,
            color = when {
                isUrgent -> MaterialTheme.colorScheme.error.copy(alpha = 0.3f)
                isLive -> MaterialTheme.colorScheme.liveAccent.copy(alpha = 0.28f)
                else -> MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = TransitDimens.SpacingBase, vertical = TransitDimens.SpacingMd),
            verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingXs)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Text(
                    text = etaValueText,
                    style = MaterialTheme.typography.displaySmall.tabularNumbers(),
                    fontWeight = FontWeight.Bold,
                    color = etaColor,
                    maxLines = 1
                )
                Text(
                    text = remainingDistanceText,
                    style = MaterialTheme.typography.titleMedium.tabularNumbers(),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingXs)
            ) {
                Icon(
                    imageVector = Icons.Default.Place,
                    contentDescription = null,
                    tint = pinTint,
                    modifier = Modifier.size(TransitDimens.IconSm)
                )
                Text(
                    text = targetStopText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
