package com.hcmcbustracker.feature.map

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hcmcbustracker.core.designsystem.component.EmptyState
import com.hcmcbustracker.core.designsystem.component.ErrorState
import com.hcmcbustracker.core.designsystem.component.LoadingState
import com.hcmcbustracker.core.designsystem.component.StopCard
import com.hcmcbustracker.core.designsystem.component.StudioScreenHeader
import com.hcmcbustracker.core.designsystem.component.TransitFilterChip
import com.hcmcbustracker.core.designsystem.theme.CardShape
import com.hcmcbustracker.core.designsystem.theme.PillShape
import com.hcmcbustracker.core.designsystem.theme.TransitDimens
import com.hcmcbustracker.core.designsystem.theme.borderSubtle
import com.hcmcbustracker.core.designsystem.theme.liveAccent
import com.hcmcbustracker.core.designsystem.theme.liveAccentOnSurface
import com.hcmcbustracker.core.designsystem.theme.liveContainer
import com.hcmcbustracker.core.designsystem.theme.tabularNumbers
import java.util.Locale

/**
 * Nearby discovery surface — Saigon Transit 3.0 (MultiGo-inspired).
 *
 * Keeps strict scope & honesty invariants:
 * - No map/camera/vehicle fleet here (owned by [MapScreen]).
 * - Explicitly reports search center provenance ([NearbyOrigin]) and never claims a GPS fix
 *   when using default/selected/map-viewport coordinates.
 */
@Composable
fun NearbyScreen(
    viewModel: NearbyViewModel,
    onStopSelected: (Int) -> Unit,
    onRouteSelected: (Int) -> Unit,
    onOpenMap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    NearbyContent(
        state = state,
        onRadiusSelected = viewModel::setRadius,
        onUseDeviceGps = viewModel::requestDeviceGpsRefresh,
        onUseMapCenter = {
            val reported = NearbySearchOrigin.lastReportedCenter
            if (reported != null) {
                viewModel.setSearchCenter(reported.first, reported.second, NearbyOrigin.MAP_VIEWPORT)
            } else {
                onOpenMap()
            }
        },
        onOpenMap = onOpenMap,
        onStopSelected = onStopSelected,
        onFavoriteToggle = viewModel::toggleFavorite,
        onRetry = viewModel::retry,
        modifier = modifier
    )
}

@Composable
private fun NearbyContent(
    state: NearbyUiState,
    onRadiusSelected: (Int) -> Unit,
    onUseDeviceGps: () -> Unit,
    onUseMapCenter: () -> Unit,
    onOpenMap: () -> Unit,
    onStopSelected: (Int) -> Unit,
    onFavoriteToggle: (Int) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        StudioScreenHeader(
            title = "Quanh đây",
            subtitle = if (state.origin == NearbyOrigin.DEVICE_GPS) {
                "Định vị GPS đã lọc · chỉ giữ trong RAM"
            } else {
                "Khám phá trạm dừng quanh điểm chọn hoặc tâm bản đồ"
            },
            trailing = {
                if (state.origin == NearbyOrigin.DEVICE_GPS) {
                    val acc = state.gpsAccuracyMeters?.let { "±${it.toInt()}m" } ?: "GPS"
                    Surface(
                        shape = PillShape,
                        color = MaterialTheme.colorScheme.liveContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = TransitDimens.SpacingSm + 2.dp, vertical = TransitDimens.SpacingXs),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.liveAccent)
                            )
                            Text(
                                text = acc,
                                style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.liveAccentOnSurface
                            )
                        }
                    }
                }
            }
        )

        OriginCard(
            state = state,
            onUseDeviceGps = onUseDeviceGps,
            onUseMapCenter = onUseMapCenter,
            onOpenMap = onOpenMap,
            modifier = Modifier.padding(
                horizontal = TransitDimens.ScreenHorizontalPadding,
                vertical = TransitDimens.SpacingSm
            )
        )

        RadiusRow(
            selectedRadiusMeters = state.radiusMeters,
            onRadiusSelected = onRadiusSelected
        )

        Box(modifier = Modifier.fillMaxSize()) {
            when {
                state.errorMessage != null -> ErrorState(
                    message = state.errorMessage,
                    onRetry = onRetry,
                    modifier = Modifier.align(Alignment.Center)
                )

                state.isLoading && state.stops.isEmpty() -> LoadingState(
                    modifier = Modifier.align(Alignment.Center)
                )

                state.stops.isEmpty() -> EmptyState(
                    title = "Không có trạm nào trong bán kính này",
                    message = buildString {
                        append("Không tìm thấy trạm dừng nào trong ")
                        append(formatDistanceVi(state.radiusMeters.toDouble()))
                        append(" quanh ")
                        append(state.origin.labelVi.lowercase(Locale.US))
                        append(". Thử mở rộng bán kính hoặc chọn khu vực khác.")
                    },
                    actionLabel = "Mở bản đồ",
                    onActionClick = onOpenMap,
                    modifier = Modifier.align(Alignment.Center)
                )

                else -> NearbyStopList(
                    state = state,
                    onStopSelected = onStopSelected,
                    onFavoriteToggle = onFavoriteToggle
                )
            }
        }
    }
}

@Composable
private fun OriginCard(
    state: NearbyUiState,
    onUseDeviceGps: () -> Unit,
    onUseMapCenter: () -> Unit,
    onOpenMap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isGps = state.origin == NearbyOrigin.DEVICE_GPS
    val icon = when {
        isGps -> Icons.Default.MyLocation
        state.hasRealCenter -> Icons.Default.Place
        else -> Icons.Default.LocationOn
    }
    val title = when {
        isGps -> {
            val acc = state.gpsAccuracyMeters?.let { " (±${it.toInt()}m)" }.orEmpty()
            "Vị trí GPS của bạn$acc"
        }
        state.hasRealCenter -> "Đang tìm quanh ${state.origin.labelVi.lowercase(Locale.US)}"
        else -> "Chưa chọn điểm tìm kiếm"
    }
    val detail = buildString {
        append(String.format(Locale.US, "%.5f, %.5f", state.centerLatitude, state.centerLongitude))
        if (!state.hasRealCenter) {
            append(" · trung tâm TP.HCM mặc định")
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = CardShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(TransitDimens.CardBorderWidth, MaterialTheme.colorScheme.borderSubtle),
        shadowElevation = TransitDimens.ElevationLow
    ) {
        Column(
            modifier = Modifier.padding(TransitDimens.SpacingMd + 2.dp),
            verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm + 2.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(TransitDimens.RadiusMd),
                    color = if (isGps) MaterialTheme.colorScheme.liveContainer
                    else MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (isGps) MaterialTheme.colorScheme.liveAccentOnSurface
                            else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(TransitDimens.IconMd)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = detail,
                        style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
            ) {
                FilledTonalButton(
                    onClick = onUseDeviceGps,
                    shape = PillShape,
                    contentPadding = PaddingValues(horizontal = TransitDimens.SpacingMd, vertical = 6.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier.height(36.dp)
                ) {
                    Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(TransitDimens.IconXs))
                    Spacer(modifier = Modifier.width(TransitDimens.SpacingXs))
                    Text("GPS", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onUseMapCenter,
                    shape = PillShape,
                    contentPadding = PaddingValues(horizontal = TransitDimens.SpacingMd, vertical = 6.dp),
                    modifier = Modifier.height(36.dp)
                ) {
                    Text("Tâm bản đồ", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = onOpenMap,
                    shape = PillShape,
                    contentPadding = PaddingValues(horizontal = TransitDimens.SpacingMd, vertical = 6.dp),
                    modifier = Modifier.height(36.dp)
                ) {
                    Icon(Icons.Default.Map, contentDescription = null, modifier = Modifier.size(TransitDimens.IconXs))
                    Spacer(modifier = Modifier.width(TransitDimens.SpacingXs))
                    Text("Bản đồ", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun RadiusRow(
    selectedRadiusMeters: Int,
    onRadiusSelected: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(
                horizontal = TransitDimens.ScreenHorizontalPadding,
                vertical = TransitDimens.SpacingXs
            ),
        horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
    ) {
        NearbyUiState.RADIUS_OPTIONS.forEach { radius ->
            TransitFilterChip(
                text = formatDistanceVi(radius.toDouble()),
                selected = radius == selectedRadiusMeters,
                onClick = { onRadiusSelected(radius) }
            )
        }
    }
}

@Composable
private fun NearbyStopList(
    state: NearbyUiState,
    onStopSelected: (Int) -> Unit,
    onFavoriteToggle: (Int) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = TransitDimens.ScreenHorizontalPadding,
            end = TransitDimens.ScreenHorizontalPadding,
            top = TransitDimens.SpacingSm,
            bottom = TransitDimens.Spacing2xl
        ),
        verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm + 2.dp)
    ) {
        item(key = "summary") {
            Text(
                text = "${state.stops.size} trạm trong bán kính ${formatDistanceVi(state.radiusMeters.toDouble())}",
                style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = TransitDimens.Spacing2xs)
            )
        }

        items(items = state.stops, key = { it.stop.id }) { nearby ->
            StopCard(
                stop = nearby.stop,
                onClick = { onStopSelected(nearby.stop.id) },
                isFavorite = nearby.stop.id in state.favoriteStopIds,
                onFavoriteToggle = { onFavoriteToggle(nearby.stop.id) },
                distanceLabel = formatDistanceVi(nearby.distanceMeters)
            )
        }
    }
}

/**
 * Metres below 1 km, kilometres above. Inlined rather than importing `feature-journey`,
 * which `feature-map` does not depend on.
 */
internal fun formatDistanceVi(meters: Double): String = when {
    !meters.isFinite() || meters <= 0.0 -> "0 m"
    meters < 1_000.0 -> "${meters.toInt()} m"
    else -> String.format(Locale.US, "%.1f km", meters / 1_000.0)
}
