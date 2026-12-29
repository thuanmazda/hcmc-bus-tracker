package com.hcmcbustracker.core.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hcmcbustracker.core.designsystem.theme.BadgeShape
import com.hcmcbustracker.core.designsystem.theme.IndigoPrimary
import com.hcmcbustracker.core.designsystem.theme.PillShape
import com.hcmcbustracker.core.designsystem.theme.RedApproaching
import com.hcmcbustracker.core.designsystem.theme.TransitDimens
import com.hcmcbustracker.core.designsystem.theme.borderSubtle
import com.hcmcbustracker.core.designsystem.theme.liveAccentOnSurface
import com.hcmcbustracker.core.designsystem.theme.liveContainer
import com.hcmcbustracker.core.designsystem.theme.tabularNumbers

/**
 * Standard bus route identifier badge — Saigon Transit 3.0.
 * High-contrast pill silhouette with tabular numerals and balanced minimum width
 * so single-digit ("01") and 3-digit ("150") badges align in vertical lists.
 */
@Composable
fun RouteBadge(
    routeNo: String,
    modifier: Modifier = Modifier,
    backgroundColor: Color = IndigoPrimary,
    contentColor: Color = Color.White
) {
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 44.dp, minHeight = 28.dp)
            .clip(BadgeShape)
            .background(backgroundColor)
            .padding(
                horizontal = TransitDimens.SpacingSm + 2.dp,
                vertical = TransitDimens.SpacingXs
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = routeNo,
            color = contentColor,
            maxLines = 1,
            softWrap = false,
            style = MaterialTheme.typography.labelLarge.tabularNumbers().copy(
                fontWeight = FontWeight.ExtraBold
            )
        )
    }
}

/**
 * Arrival ETA chip displaying approaching urgency with strict semantic color coding:
 * - Error red when approaching (< 1 min)
 * - Live green ONLY when [isLive] is true
 * - Neutral indigo/slate otherwise
 */
@Composable
fun ArrivalTimeChip(
    etaMinutes: Int,
    isApproaching: Boolean,
    modifier: Modifier = Modifier,
    isLive: Boolean = true
) {
    val containerColor = when {
        isApproaching -> RedApproaching.copy(alpha = 0.14f)
        isLive -> MaterialTheme.colorScheme.liveContainer
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    val contentColor = when {
        isApproaching -> RedApproaching
        isLive -> MaterialTheme.colorScheme.liveAccentOnSurface
        else -> MaterialTheme.colorScheme.primary
    }
    val text = if (isApproaching) "< 1 phút" else "$etaMinutes phút"

    Surface(
        modifier = modifier,
        shape = PillShape,
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = TransitDimens.SpacingMd,
                vertical = TransitDimens.SpacingXs + 2.dp
            ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.DirectionsBus,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(TransitDimens.IconSm)
            )
            Spacer(modifier = Modifier.width(TransitDimens.SpacingXs))
            Text(
                text = text,
                color = contentColor,
                maxLines = 1,
                softWrap = false,
                style = MaterialTheme.typography.labelMedium.tabularNumbers().copy(
                    fontWeight = FontWeight.Bold
                )
            )
        }
    }
}

/**
 * Universal loading state indicator inside a clean elevated pill surface.
 */
@Composable
fun LoadingState(
    modifier: Modifier = Modifier,
    message: String = "Đang tải dữ liệu..."
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(TransitDimens.Spacing2xl),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = PillShape,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(TransitDimens.CardBorderWidth, MaterialTheme.colorScheme.borderSubtle),
            shadowElevation = TransitDimens.ElevationLow
        ) {
            Row(
                modifier = Modifier.padding(
                    horizontal = TransitDimens.SpacingLg,
                    vertical = TransitDimens.SpacingMd
                ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.5.dp,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(TransitDimens.SpacingMd))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Medium
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
