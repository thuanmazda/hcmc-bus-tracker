package com.hcmcbustracker.core.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.hcmcbustracker.core.designsystem.theme.CardShape
import com.hcmcbustracker.core.designsystem.theme.DefaultRouteColor
import com.hcmcbustracker.core.designsystem.theme.HcmcBusTrackerTheme
import com.hcmcbustracker.core.designsystem.theme.PillShape
import com.hcmcbustracker.core.designsystem.theme.RedApproaching
import com.hcmcbustracker.core.designsystem.theme.TransitDimens
import com.hcmcbustracker.core.designsystem.theme.borderSubtle
import com.hcmcbustracker.core.designsystem.theme.tabularNumbers
import com.hcmcbustracker.core.model.Route

/**
 * Standard transit route card — Saigon Transit 3.0 (MultiGo-inspired outdoor-first card).
 */
@Composable
fun RouteCard(
    route: Route,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isFavorite: Boolean = false,
    onFavoriteToggle: (() -> Unit)? = null
) {
    val routeTint = parseRouteColor(route.color)
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = CardShape,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(
            width = TransitDimens.CardBorderWidth,
            color = MaterialTheme.colorScheme.borderSubtle
        ),
        elevation = CardDefaults.cardElevation(
            defaultElevation = TransitDimens.ElevationLow,
            pressedElevation = TransitDimens.ElevationMedium
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(TransitDimens.SpacingBase)
        ) {
            // Header: Accent rail + Badge + Route Name + Type Pill + Favorite
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(36.dp)
                        .clip(PillShape)
                        .background(routeTint)
                )

                Spacer(modifier = Modifier.width(TransitDimens.SpacingSm + 2.dp))

                RouteBadge(
                    routeNo = route.routeNo,
                    backgroundColor = routeTint
                )

                Spacer(modifier = Modifier.width(TransitDimens.SpacingMd))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = route.name,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (!route.type.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(TransitDimens.Spacing2xs))
                        Text(
                            text = route.type.orEmpty(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (onFavoriteToggle != null) {
                    IconButton(
                        onClick = onFavoriteToggle,
                        modifier = Modifier.size(TransitDimens.MinTouchTargetSize)
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = if (isFavorite) "Bỏ yêu thích" else "Yêu thích",
                            tint = if (isFavorite) RedApproaching else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(TransitDimens.IconMd)
                        )
                    }
                }
            }

            // Terminals: Outbound Description inside soft tonal pill
            if (!route.outBoundDesc.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(TransitDimens.SpacingSm + 2.dp))
                Surface(
                    shape = RoundedCornerShape(TransitDimens.RadiusSm),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(
                            horizontal = TransitDimens.SpacingSm + 2.dp,
                            vertical = TransitDimens.SpacingXs + 2.dp
                        )
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "Lộ trình",
                            tint = routeTint,
                            modifier = Modifier.size(TransitDimens.IconXs)
                        )
                        Spacer(modifier = Modifier.width(TransitDimens.SpacingSm))
                        Text(
                            text = route.outBoundDesc.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(TransitDimens.SpacingSm + 2.dp))
            HorizontalDivider(
                thickness = TransitDimens.CardBorderWidth,
                color = MaterialTheme.colorScheme.borderSubtle
            )
            Spacer(modifier = Modifier.height(TransitDimens.SpacingSm))

            // Footer: Operating Time Pill & 2-Way Direction Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!route.operationTime.isNullOrBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.AccessTime,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(TransitDimens.IconXs)
                        )
                        Spacer(modifier = Modifier.width(TransitDimens.SpacingXs))
                        Text(
                            text = route.operationTime.orEmpty(),
                            style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.width(TransitDimens.SpacingXs))
                }

                Surface(
                    shape = PillShape,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                ) {
                    Row(
                        modifier = Modifier.padding(
                            horizontal = TransitDimens.SpacingSm + 2.dp,
                            vertical = TransitDimens.Spacing2xs + 1.dp
                        ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.SwapHoriz,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(TransitDimens.IconXs)
                        )
                        Spacer(modifier = Modifier.width(TransitDimens.SpacingXs))
                        Text(
                            text = "2 chiều",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

/**
 * Robust route hex colour parser.
 *
 * Falls back to [DefaultRouteColor] (the indigo brand primary) when the CDN value is
 * null, blank, or unparseable. It must NOT fall back to green: green is reserved for
 * LIVE state, and a route badge carries no liveness guarantee.
 */
fun parseRouteColor(hexColor: String?): Color {
    if (hexColor.isNullOrBlank() || !hexColor.startsWith("#")) {
        return DefaultRouteColor
    }
    return try {
        val clean = hexColor.removePrefix("#")
        val hexValue = clean.toLong(16)
        when (clean.length) {
            6 -> Color(0xFF000000 or hexValue)
            8 -> Color(hexValue)
            else -> DefaultRouteColor
        }
    } catch (_: Exception) {
        DefaultRouteColor
    }
}

@Preview(showBackground = true)
@Composable
private fun RouteCardPreviewLight() {
    HcmcBusTrackerTheme(darkTheme = false) {
        Box(modifier = Modifier.padding(16.dp)) {
            RouteCard(route = DesignPreviewData.sampleRoute, onClick = {})
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun RouteCardPreviewDark() {
    HcmcBusTrackerTheme(darkTheme = true) {
        Box(modifier = Modifier.padding(16.dp)) {
            RouteCard(route = DesignPreviewData.sampleRoute150, onClick = {})
        }
    }
}
