package com.hcmcbustracker.feature.prediction

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hcmcbustracker.core.designsystem.component.DualRouteBadgeStrip
import com.hcmcbustracker.core.designsystem.component.EmptyState
import com.hcmcbustracker.core.designsystem.component.RouteCard
import com.hcmcbustracker.core.designsystem.component.StopCard
import com.hcmcbustracker.core.designsystem.component.StudioScreenHeader
import com.hcmcbustracker.core.designsystem.component.TransitFilterChip
import com.hcmcbustracker.core.designsystem.theme.CardShape
import com.hcmcbustracker.core.designsystem.theme.PillShape
import com.hcmcbustracker.core.designsystem.theme.TransitDimens
import com.hcmcbustracker.core.designsystem.theme.borderSubtle
import com.hcmcbustracker.core.model.FavoriteRoutePair
import com.hcmcbustracker.core.model.RecentPlaceType

/**
 * Saved Screen 2.0 (v1.2.1): 4 distinct collections backed by [SavedViewModel]
 * — Favorite Stops, Favorite Routes, Saved Dual-Route Pairs, and Pinned/Recent Places.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedScreen(
    onBackClick: () -> Unit,
    onStopSelected: (Int) -> Unit,
    onRouteSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onComparePairSelected: ((FavoriteRoutePair) -> Unit)? = null,
    viewModel: SavedViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            StudioScreenHeader(
                title = "Đã lưu",
                subtitle = "Trạm, tuyến, cặp so sánh & địa điểm ghim",
                onBackClick = onBackClick
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(
                        horizontal = TransitDimens.SpacingBase,
                        vertical = TransitDimens.SpacingSm
                    ),
                horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
            ) {
                SavedSection.entries.forEach { section ->
                    val count = when (section) {
                        SavedSection.STOPS -> state.favoriteStops.size
                        SavedSection.ROUTES -> state.favoriteRoutes.size
                        SavedSection.PAIRS -> state.favoritePairs.size
                        SavedSection.PLACES -> state.recentPlaces.size
                    }
                    TransitFilterChip(
                        text = section.label,
                        selected = state.selectedSection == section,
                        onClick = { viewModel.selectSection(section) },
                        badgeCount = count
                    )
                }
            }

            Box(modifier = Modifier.fillMaxSize()) {
                when (state.selectedSection) {
                    SavedSection.STOPS -> {
                        if (state.favoriteStops.isEmpty()) {
                            EmptyState(
                                title = "Chưa có trạm dừng yêu thích",
                                message = "Nhấn biểu tượng trái tim ở bất kỳ trạm dừng nào để truy cập nhanh."
                            )
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(TransitDimens.SpacingBase),
                                verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
                            ) {
                                items(state.favoriteStops, key = { it.id }) { stop ->
                                    val isMuted = stop.id in state.disabledStopNotificationIds
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = CardShape,
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                        border = BorderStroke(TransitDimens.CardBorderWidth, MaterialTheme.colorScheme.borderSubtle)
                                    ) {
                                        Column(modifier = Modifier.padding(bottom = TransitDimens.SpacingSm)) {
                                            StopCard(
                                                stop = stop,
                                                isFavorite = true,
                                                onFavoriteToggle = { viewModel.removeFavoriteStop(stop.id) },
                                                onClick = { onStopSelected(stop.id) }
                                            )
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = TransitDimens.SpacingBase),
                                                horizontalArrangement = Arrangement.End
                                            ) {
                                                Surface(
                                                    shape = PillShape,
                                                    color = if (isMuted) MaterialTheme.colorScheme.surfaceVariant
                                                    else MaterialTheme.colorScheme.primaryContainer,
                                                    modifier = Modifier.clickable {
                                                        viewModel.toggleStopNotification(stop.id, isMuted)
                                                    }
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(
                                                            horizontal = TransitDimens.SpacingMd,
                                                            vertical = TransitDimens.SpacingXs
                                                        ),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Icon(
                                                            imageVector = if (isMuted) Icons.Default.NotificationsOff else Icons.Default.Notifications,
                                                            contentDescription = null,
                                                            modifier = Modifier.size(TransitDimens.IconXs),
                                                            tint = if (isMuted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary
                                                        )
                                                        Spacer(modifier = Modifier.width(TransitDimens.SpacingXs))
                                                        Text(
                                                            text = if (isMuted) "Đã tắt chuông" else "Báo khi xe đến",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = if (isMuted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    SavedSection.ROUTES -> {
                        if (state.favoriteRoutes.isEmpty()) {
                            EmptyState(
                                title = "Chưa có tuyến xe yêu thích",
                                message = "Lưu tuyến xe thường đi để xem lộ trình và lịch trình tức thì."
                            )
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(TransitDimens.SpacingBase),
                                verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
                            ) {
                                items(state.favoriteRoutes, key = { it.id }) { route ->
                                    RouteCard(
                                        route = route,
                                        isFavorite = true,
                                        onFavoriteToggle = { viewModel.removeFavoriteRoute(route.id) },
                                        onClick = { onRouteSelected(route.id) }
                                    )
                                }
                            }
                        }
                    }

                    SavedSection.PAIRS -> {
                        if (state.favoritePairs.isEmpty()) {
                            EmptyState(
                                title = "Chưa có cặp tuyến đã lưu",
                                message = "Mở màn hình So sánh 2 tuyến hoặc Theo dõi 2 tuyến trực tiếp để lưu cặp tuyến hay dùng."
                            )
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(TransitDimens.SpacingBase),
                                verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
                            ) {
                                items(state.favoritePairs, key = { it.pairKey }) { pair ->
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onComparePairSelected?.invoke(pair) },
                                        shape = CardShape,
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                        border = BorderStroke(TransitDimens.CardBorderWidth, MaterialTheme.colorScheme.borderSubtle)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(TransitDimens.SpacingBase),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingXs)) {
                                                DualRouteBadgeStrip(
                                                    routeANo = pair.routeANo,
                                                    routeBNo = pair.routeBNo
                                                )
                                                if (pair.label.isNotBlank()) {
                                                    Text(
                                                        text = pair.label,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                            IconButton(onClick = { viewModel.removeFavoritePair(pair) }) {
                                                Icon(
                                                    imageVector = Icons.Default.Delete,
                                                    contentDescription = "Xóa cặp tuyến",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    SavedSection.PLACES -> {
                        if (state.recentPlaces.isEmpty()) {
                            EmptyState(
                                title = "Chưa có địa điểm gần đây",
                                message = "Tìm đường A → B hoặc ghim Nhà / Cơ quan để mở nhanh lộ trình hằng ngày."
                            )
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(TransitDimens.SpacingBase),
                                verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
                            ) {
                                items(state.recentPlaces, key = { it.placeKey }) { place ->
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = CardShape,
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                        border = BorderStroke(TransitDimens.CardBorderWidth, MaterialTheme.colorScheme.borderSubtle)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(TransitDimens.SpacingBase),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = when (place.placeType) {
                                                    RecentPlaceType.HOME_PIN -> Icons.Default.Home
                                                    RecentPlaceType.WORK_PIN -> Icons.Default.Work
                                                    else -> Icons.Default.Place
                                                },
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                            Spacer(modifier = Modifier.width(TransitDimens.SpacingMd))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = place.primaryLabel,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                if (place.secondaryLabel.isNotBlank()) {
                                                    Text(
                                                        text = place.secondaryLabel,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                            IconButton(onClick = { viewModel.removeRecentPlace(place.placeKey) }) {
                                                Icon(
                                                    imageVector = Icons.Default.Delete,
                                                    contentDescription = "Xóa địa điểm",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
