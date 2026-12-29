package com.hcmcbustracker.core.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.outlined.NotificationsActive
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.hcmcbustracker.core.designsystem.theme.CardShape
import com.hcmcbustracker.core.designsystem.theme.HcmcBusTrackerTheme
import com.hcmcbustracker.core.designsystem.theme.PillShape
import com.hcmcbustracker.core.designsystem.theme.RedApproaching
import com.hcmcbustracker.core.designsystem.theme.TransitDimens
import com.hcmcbustracker.core.designsystem.theme.borderSubtle
import com.hcmcbustracker.core.designsystem.theme.tabularNumbers
import com.hcmcbustracker.core.model.BusStop

/**
 * Standard bus stop card — Saigon Transit 3.0 (MultiGo-inspired outdoor-first card).
 * Includes an optional [distanceLabel] pill for Nearby discovery without adding extra rows below.
 */
@Composable
fun StopCard(
    stop: BusStop,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isFavorite: Boolean = false,
    onFavoriteToggle: (() -> Unit)? = null,
    distanceLabel: String? = null,
    onWatchClick: (() -> Unit)? = null
) {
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
            Row(
                verticalAlignment = Alignment.Top,
                modifier = Modifier.fillMaxWidth()
            ) {
                // Double-ringed transit stop marker well
                Surface(
                    shape = RoundedCornerShape(TransitDimens.RadiusMd),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(TransitDimens.SpacingMd))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingXs)
                    ) {
                        if (stop.code.isNotBlank()) {
                            Surface(
                                shape = PillShape,
                                color = MaterialTheme.colorScheme.surfaceContainer
                            ) {
                                Text(
                                    text = stop.code,
                                    style = MaterialTheme.typography.labelSmall.tabularNumbers().copy(
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(
                                        horizontal = TransitDimens.SpacingSm,
                                        vertical = TransitDimens.Spacing2xs
                                    )
                                )
                            }
                        }

                        if (!distanceLabel.isNullOrBlank()) {
                            Surface(
                                shape = PillShape,
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = distanceLabel,
                                    style = MaterialTheme.typography.labelSmall.tabularNumbers().copy(
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(
                                        horizontal = TransitDimens.SpacingSm,
                                        vertical = TransitDimens.Spacing2xs
                                    )
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(TransitDimens.SpacingXs))

                    Text(
                        text = stop.name,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (stop.fullAddress.isNotBlank()) {
                        Spacer(modifier = Modifier.height(TransitDimens.Spacing2xs))
                        Text(
                            text = stop.fullAddress,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (onWatchClick != null || onFavoriteToggle != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (onWatchClick != null) {
                            IconButton(
                                onClick = onWatchClick,
                                modifier = Modifier.size(TransitDimens.MinTouchTargetSize)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.NotificationsActive,
                                    contentDescription = "Báo khi xe đến trạm",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(TransitDimens.IconMd)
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
                                    contentDescription = if (isFavorite) "Bỏ lưu trạm" else "Lưu trạm yêu thích",
                                    tint = if (isFavorite) RedApproaching else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(TransitDimens.IconMd)
                                )
                            }
                        }
                    }
                }
            }

            if (stop.routes.isNotEmpty()) {
                Spacer(modifier = Modifier.height(TransitDimens.SpacingSm + 2.dp))
                HorizontalDivider(
                    thickness = TransitDimens.CardBorderWidth,
                    color = MaterialTheme.colorScheme.borderSubtle
                )
                Spacer(modifier = Modifier.height(TransitDimens.SpacingSm))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingXs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${stop.routes.size} tuyến",
                        style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(end = TransitDimens.SpacingXs)
                    )
                    stop.routes.forEach { routeNo ->
                        Surface(
                            shape = PillShape,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(TransitDimens.CardBorderWidth, MaterialTheme.colorScheme.borderSubtle)
                        ) {
                            Text(
                                text = routeNo,
                                style = MaterialTheme.typography.labelSmall.tabularNumbers().copy(
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(
                                    horizontal = TransitDimens.SpacingSm,
                                    vertical = TransitDimens.SpacingXs
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun StopCardPreviewLight() {
    HcmcBusTrackerTheme(darkTheme = false) {
        Box(modifier = Modifier.padding(16.dp)) {
            StopCard(
                stop = DesignPreviewData.sampleStop,
                isFavorite = true,
                distanceLabel = "180 m",
                onFavoriteToggle = {},
                onClick = {}
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun StopCardPreviewDark() {
    HcmcBusTrackerTheme(darkTheme = true) {
        Box(modifier = Modifier.padding(16.dp)) {
            StopCard(
                stop = DesignPreviewData.sampleStopChoLon,
                isFavorite = false,
                onFavoriteToggle = {},
                onClick = {}
            )
        }
    }
}
