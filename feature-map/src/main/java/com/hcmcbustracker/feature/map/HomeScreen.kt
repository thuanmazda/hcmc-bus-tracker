package com.hcmcbustracker.feature.map

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hcmcbustracker.core.designsystem.component.ArrivalCard
import com.hcmcbustracker.core.designsystem.component.CurvedHeroHeader
import com.hcmcbustracker.core.designsystem.component.GpsFreshnessStatus
import com.hcmcbustracker.core.designsystem.component.LivePulseDot
import com.hcmcbustracker.core.designsystem.component.MetroEtaTile
import com.hcmcbustracker.core.designsystem.component.OfflineBanner
import com.hcmcbustracker.core.designsystem.component.QuickActionTile
import com.hcmcbustracker.core.designsystem.component.RouteBadge
import com.hcmcbustracker.core.designsystem.component.RouteCard
import com.hcmcbustracker.core.designsystem.component.SectionHeader
import com.hcmcbustracker.core.designsystem.component.SkeletonArrivalCard
import com.hcmcbustracker.core.designsystem.component.TransitGhostButton
import com.hcmcbustracker.core.designsystem.component.TransitModeTile
import com.hcmcbustracker.core.designsystem.theme.CardShape
import com.hcmcbustracker.core.designsystem.theme.PillShape
import com.hcmcbustracker.core.designsystem.theme.TransitDimens
import com.hcmcbustracker.core.designsystem.theme.borderSubtle
import com.hcmcbustracker.core.designsystem.theme.compareSideB
import com.hcmcbustracker.core.designsystem.theme.liveAccentOnSurface
import com.hcmcbustracker.core.designsystem.theme.liveContainer
import com.hcmcbustracker.core.designsystem.theme.tabularNumbers

/**
 * Saigon Transit 3.0 — Home Hub (v1.3.0, MultiGo-inspired outdoor-first mobility).
 *
 * Key upgrades:
 * - Full-bleed curved Indigo gradient hero header with overlapping white floating route-finder capsule.
 * - Quick commute chips inside hero (Nhà / Cơ quan / Tuyến-Biển số).
 * - Horizontal scrollable Transit Mode Strip exposing every top-level and secondary destination.
 * - Live Favorite Stop Arrival Carousel with bold tabular [MetroEtaTile] countdown tiles.
 * - Zero embedded MapView inside LazyColumn (silky 60/120fps scroll).
 */
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onNavigateToSearch: () -> Unit,
    onNavigateToMap: () -> Unit,
    onRouteSelected: (Int) -> Unit,
    onStopSelected: (Int) -> Unit,
    onQuickPredictionClick: () -> Unit,
    modifier: Modifier = Modifier,
    onNavigateToRoutes: (() -> Unit)? = null,
    onNavigateToPlateSearch: (() -> Unit)? = null,
    onNavigateToJourney: (() -> Unit)? = null,
    onNavigateToCompare: (() -> Unit)? = null,
    onNavigateToSaved: (() -> Unit)? = null,
    onNavigateToSettings: (() -> Unit)? = null,
    onNavigateToStops: (() -> Unit)? = null,
    onNavigateToNearby: (() -> Unit)? = null,
    hasUpdateAvailable: Boolean = false
) {
    val state by viewModel.uiState.collectAsState()

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(bottom = TransitDimens.SpacingXl),
        verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingBase)
    ) {
        // 1. Curved full-bleed Indigo hero header with overlapping floating search capsule
        item(key = "hero") {
            CurvedHeroHeader(
                headline = "Đi đâu hôm nay?",
                subtitle = if (state.totalRoutesCount > 0) {
                    "${state.totalRoutesCount} tuyến xe buýt TP.HCM · Tìm theo địa chỉ hoặc trạm dừng"
                } else {
                    "Giao thông công cộng TP.HCM · Trực tiếp & ngoại tuyến"
                },
                topBarContent = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.16f),
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.DirectionsBus,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(TransitDimens.IconSm)
                                )
                            }
                        }
                        Surface(
                            shape = PillShape,
                            color = Color.White.copy(alpha = 0.14f),
                            border = BorderStroke(TransitDimens.CardBorderWidth, Color.White.copy(alpha = 0.22f))
                        ) {
                            Row(
                                modifier = Modifier.padding(
                                    horizontal = TransitDimens.SpacingSm + 2.dp,
                                    vertical = TransitDimens.SpacingXs
                                ),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "HCMC Bus Tracker",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingXs)) {
                        if (onNavigateToSaved != null) {
                            HeroActionIcon(
                                icon = Icons.Default.Bookmark,
                                contentDescription = "Đã lưu",
                                onClick = onNavigateToSaved
                            )
                        }
                        if (onNavigateToSettings != null) {
                            Box {
                                HeroActionIcon(
                                    icon = Icons.Default.Settings,
                                    contentDescription = "Cài đặt",
                                    onClick = onNavigateToSettings
                                )
                                if (hasUpdateAvailable) {
                                    Box(
                                        modifier = Modifier
                                            .size(9.dp)
                                            .align(Alignment.TopEnd)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.error)
                                    )
                                }
                            }
                        }
                    }
                },
                chipsRow = null,
                floatingCapsule = {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(TransitDimens.SearchBarHeight + 4.dp)
                            .clickable { onNavigateToJourney?.invoke() ?: onNavigateToSearch() },
                        shape = PillShape,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(TransitDimens.CardBorderWidth, MaterialTheme.colorScheme.borderSubtle),
                        shadowElevation = TransitDimens.ElevationHigh
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = TransitDimens.SpacingBase),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm + 2.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Search,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(TransitDimens.IconSm + 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = "Nhập điểm đến, địa chỉ hoặc trạm...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Surface(
                                shape = PillShape,
                                color = MaterialTheme.colorScheme.primary
                            ) {
                                Row(
                                    modifier = Modifier.padding(
                                        horizontal = TransitDimens.SpacingSm + 2.dp,
                                        vertical = TransitDimens.SpacingXs + 2.dp
                                    ),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "A→B",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(TransitDimens.Icon2xs)
                                    )
                                }
                            }
                        }
                    }
                }
            )
        }

        item(key = "offline_banner") {
            Box(modifier = Modifier.padding(horizontal = TransitDimens.SpacingBase)) {
                OfflineBanner(isSyncing = state.isSyncing, isOffline = false)
            }
        }

        // 2. Horizontal scrollable Transit Mode Strip (MultiGo signature)
        item(key = "mode_strip") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = TransitDimens.SpacingSm),
                horizontalArrangement = Arrangement.spacedBy(TransitDimens.Spacing2xs)
            ) {
                TransitModeTile(
                    label = "Tìm A→B",
                    icon = Icons.AutoMirrored.Filled.AltRoute,
                    accentColor = MaterialTheme.colorScheme.primary,
                    onClick = { onNavigateToJourney?.invoke() ?: onNavigateToSearch() }
                )
                TransitModeTile(
                    label = "So sánh",
                    icon = Icons.AutoMirrored.Filled.CompareArrows,
                    accentColor = MaterialTheme.colorScheme.compareSideB,
                    badgeDot = true,
                    onClick = { onNavigateToCompare?.invoke() ?: onNavigateToMap() }
                )
                TransitModeTile(
                    label = "Bản đồ",
                    icon = Icons.Default.Map,
                    accentColor = MaterialTheme.colorScheme.secondary,
                    onClick = onNavigateToMap
                )
                TransitModeTile(
                    label = "Tuyến xe",
                    icon = Icons.Default.DirectionsBus,
                    accentColor = MaterialTheme.colorScheme.primary,
                    onClick = { onNavigateToRoutes?.invoke() ?: onNavigateToSearch() }
                )
                TransitModeTile(
                    label = "Trạm dừng",
                    icon = Icons.Default.Place,
                    accentColor = MaterialTheme.colorScheme.secondary,
                    onClick = { onNavigateToStops?.invoke() ?: onNavigateToSearch() }
                )
                TransitModeTile(
                    label = "Gần bạn",
                    icon = Icons.Default.NearMe,
                    accentColor = MaterialTheme.colorScheme.liveAccentOnSurface,
                    onClick = { onNavigateToNearby?.invoke() ?: onQuickPredictionClick() }
                )
                TransitModeTile(
                    label = "Đã lưu",
                    icon = Icons.Default.Bookmark,
                    accentColor = MaterialTheme.colorScheme.error,
                    onClick = { onNavigateToSaved?.invoke() ?: onNavigateToStops?.invoke() ?: onNavigateToSearch() }
                )
                TransitModeTile(
                    label = "Cài đặt",
                    icon = Icons.Default.Settings,
                    accentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    badgeDot = hasUpdateAvailable,
                    onClick = { onNavigateToSettings?.invoke() ?: onNavigateToSearch() }
                )
            }
        }

        // 3. Favorite Stop Live ETA Section
        item(key = "fav_eta") {
            Box(modifier = Modifier.padding(horizontal = TransitDimens.SpacingBase)) {
                FavoriteStopLiveEtaCard(
                    favoriteEta = state.favoriteEta,
                    hasFavoriteStops = state.favoriteStops.isNotEmpty(),
                    onRefresh = viewModel::refreshFavoriteEta,
                    onStopSelected = onStopSelected,
                    onExploreStops = { onNavigateToStops?.invoke() ?: onNavigateToSearch() }
                )
            }
        }

        // 5. Popular Routes Section
        if (state.popularRoutes.isNotEmpty()) {
            item(key = "popular_header") {
                SectionHeader(
                    title = "Tuyến buýt phổ biến",
                    subtitle = "Chạm vào tuyến để xem bản đồ & lịch chạy",
                    trailing = if (onNavigateToRoutes != null) {
                        {
                            TransitGhostButton(
                                text = "Xem tất cả",
                                onClick = onNavigateToRoutes
                            )
                        }
                    } else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = TransitDimens.SpacingBase)
                )
            }
            items(state.popularRoutes, key = { it.id }) { route ->
                Box(modifier = Modifier.padding(horizontal = TransitDimens.SpacingBase)) {
                    RouteCard(
                        route = route,
                        isFavorite = state.favoriteRoutes.any { it.id == route.id },
                        onFavoriteToggle = { viewModel.toggleFavoriteRoute(route.id) },
                        onClick = { onRouteSelected(route.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroActionIcon(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .size(38.dp)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = Color.White.copy(alpha = 0.16f),
        border = BorderStroke(TransitDimens.CardBorderWidth, Color.White.copy(alpha = 0.22f))
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = Color.White,
                modifier = Modifier.size(TransitDimens.IconMd - 2.dp)
            )
        }
    }
}

@Composable
private fun HeroGlassChip(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier.clickable(onClick = onClick),
        shape = PillShape,
        color = Color.White.copy(alpha = 0.14f),
        border = BorderStroke(TransitDimens.CardBorderWidth, Color.White.copy(alpha = 0.22f))
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = TransitDimens.SpacingMd,
                vertical = TransitDimens.SpacingXs + 2.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingXs)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(TransitDimens.IconXs)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun FavoriteStopLiveEtaCard(
    favoriteEta: FavoriteStopLiveEta?,
    hasFavoriteStops: Boolean,
    onRefresh: () -> Unit,
    onStopSelected: (Int) -> Unit,
    onExploreStops: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = CardShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(TransitDimens.CardBorderWidth, MaterialTheme.colorScheme.borderSubtle),
        elevation = CardDefaults.cardElevation(defaultElevation = TransitDimens.ElevationLow)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(TransitDimens.SpacingBase),
            verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm + 2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                        modifier = Modifier.size(30.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Favorite,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(TransitDimens.IconSm)
                            )
                        }
                    }
                    Text(
                        text = "Trạm yêu thích",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (favoriteEta != null && favoriteEta.predictions.isNotEmpty()) {
                        Surface(
                            shape = PillShape,
                            color = MaterialTheme.colorScheme.liveContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(
                                    horizontal = TransitDimens.SpacingSm,
                                    vertical = TransitDimens.Spacing2xs + 1.dp
                                ),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                LivePulseDot(size = 6.dp, isLive = true)
                                Spacer(modifier = Modifier.width(TransitDimens.SpacingXs))
                                Text(
                                    text = "LIVE",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.liveAccentOnSurface
                                )
                            }
                        }
                    }
                }
                if (hasFavoriteStops) {
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier.size(TransitDimens.Spacing2xl)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Làm mới dự báo trạm yêu thích",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(TransitDimens.IconSm + 2.dp)
                        )
                    }
                }
            }

            when {
                !hasFavoriteStops -> {
                    Text(
                        text = "Đánh dấu trái tim một trạm dừng để xem bảng đếm ngược giờ xe đến ngay tại Trang chủ.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TransitGhostButton(
                        text = "Khám phá trạm dừng",
                        onClick = onExploreStops
                    )
                }
                favoriteEta == null || favoriteEta.isLoading -> {
                    SkeletonArrivalCard()
                }
                favoriteEta.predictions.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onStopSelected(favoriteEta.stop.id) }
                    ) {
                        Text(
                            text = favoriteEta.stop.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(TransitDimens.Spacing2xs))
                        Text(
                            text = "Hiện chưa có xe phát tín hiệu GPS trực tiếp gần trạm này. Nhấn để xem chi tiết.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                else -> {
                    Text(
                        text = favoriteEta.stop.name,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable { onStopSelected(favoriteEta.stop.id) }
                    )
                    val flatNext = favoriteEta.predictions.mapNotNull { prediction ->
                        prediction.vehicles.minByOrNull { it.etaSeconds }?.let { prediction to it }
                    }.sortedBy { it.second.etaSeconds }

                    if (flatNext.size > 1) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)) {
                            items(flatNext.take(4)) { (prediction, bus) ->
                                val freshness = GpsFreshnessStatus.fromTimestamp(bus.gpsTimestampMillis)
                                Surface(
                                    modifier = Modifier
                                        .width(210.dp)
                                        .clickable { onStopSelected(favoriteEta.stop.id) },
                                    shape = CardShape,
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    border = BorderStroke(TransitDimens.CardBorderWidth, MaterialTheme.colorScheme.borderSubtle)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(TransitDimens.SpacingMd),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingXs)
                                        ) {
                                            RouteBadge(routeNo = prediction.routeNo)
                                            Text(
                                                text = prediction.routeName,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${bus.plateNumber.ifBlank { "Xe buýt" }} · ${bus.formattedDistance}",
                                                style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        MetroEtaTile(
                                            etaMinutes = bus.etaMinutes,
                                            isApproaching = bus.isApproaching,
                                            isLiveFresh = freshness == GpsFreshnessStatus.FRESH,
                                            isStale = freshness == GpsFreshnessStatus.STALE || freshness == GpsFreshnessStatus.DELAYED
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        flatNext.take(1).forEach { (prediction, nextBus) ->
                            ArrivalCard(
                                routeNo = prediction.routeNo,
                                destination = prediction.routeName,
                                vehicle = nextBus,
                                onClick = { onStopSelected(favoriteEta.stop.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}
