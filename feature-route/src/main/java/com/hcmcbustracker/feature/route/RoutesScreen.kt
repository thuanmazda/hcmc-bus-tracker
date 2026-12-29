package com.hcmcbustracker.feature.route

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hcmcbustracker.core.designsystem.component.BusSearchBar
import com.hcmcbustracker.core.designsystem.component.EmptyState
import com.hcmcbustracker.core.designsystem.component.ErrorState
import com.hcmcbustracker.core.designsystem.component.FloatingCircleIconButton
import com.hcmcbustracker.core.designsystem.component.LoadingState
import com.hcmcbustracker.core.designsystem.component.OfflineBanner
import com.hcmcbustracker.core.designsystem.component.RouteCard
import com.hcmcbustracker.core.designsystem.component.StudioScreenHeader
import com.hcmcbustracker.core.designsystem.component.TransitFilterChip
import com.hcmcbustracker.core.designsystem.theme.TransitDimens
import com.hcmcbustracker.core.designsystem.theme.tabularNumbers

/**
 * Routes Directory — Saigon Transit 3.0 (MultiGo-inspired outdoor-first list).
 */
@Composable
fun RoutesScreen(
    viewModel: RoutesViewModel,
    onRouteSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onNavigateToCompare: (() -> Unit)? = null,
    onNavigateToStops: (() -> Unit)? = null
) {
    val state by viewModel.uiState.collectAsState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        StudioScreenHeader(
            title = "Tuyến xe buýt",
            subtitle = if (state.totalRouteCount > 0) "${state.totalRouteCount} tuyến đang lưu cục bộ" else "Danh mục tuyến TP.HCM",
            trailing = {
                if (onNavigateToCompare != null) {
                    FloatingCircleIconButton(
                        icon = Icons.AutoMirrored.Filled.CompareArrows,
                        contentDescription = "So sánh 2 tuyến",
                        onClick = onNavigateToCompare,
                        tint = MaterialTheme.colorScheme.primary,
                        size = 40.dp
                    )
                }
                if (onNavigateToStops != null) {
                    FloatingCircleIconButton(
                        icon = Icons.Default.Place,
                        contentDescription = "Danh bạ trạm dừng",
                        onClick = onNavigateToStops,
                        size = 40.dp
                    )
                }
                FloatingCircleIconButton(
                    icon = Icons.Default.Refresh,
                    contentDescription = "Đồng bộ danh sách tuyến",
                    onClick = viewModel::syncRoutes,
                    size = 40.dp
                )
            }
        )

        OfflineBanner(
            isSyncing = state.isSyncing,
            isOffline = false
        )

        // Elevated Search Capsule
        Box(
            modifier = Modifier.padding(
                horizontal = TransitDimens.SpacingBase,
                vertical = TransitDimens.SpacingSm
            )
        ) {
            BusSearchBar(
                query = state.query,
                onQueryChange = viewModel::onQueryChanged,
                placeholder = "Tìm số tuyến (vd: 01, 150) hoặc tên tuyến..."
            )
        }

        // Route Group Filter Pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = TransitDimens.SpacingBase, vertical = TransitDimens.SpacingXs),
            horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
        ) {
            RouteFilterType.entries.forEach { filter ->
                TransitFilterChip(
                    text = filter.labelVi,
                    selected = filter == state.selectedFilter,
                    onClick = { viewModel.onFilterSelected(filter) }
                )
            }
        }

        // Results Counter
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = TransitDimens.SpacingBase, vertical = TransitDimens.SpacingXs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val headerText = when {
                state.query.isNotBlank() -> "Kết quả tìm kiếm (${state.routes.size})"
                state.selectedFilter != RouteFilterType.ALL -> "${state.selectedFilter.labelVi} (${state.routes.size} / ${state.totalRouteCount})"
                else -> "Tất cả tuyến (${state.routes.size})"
            }
            Text(
                text = headerText,
                style = MaterialTheme.typography.labelMedium.tabularNumbers().copy(
                    fontWeight = FontWeight.SemiBold
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Box(modifier = Modifier.fillMaxSize()) {
            when {
                state.isLoading || (state.routes.isEmpty() && state.isSyncing) -> {
                    LoadingState(message = "Đang tải danh sách tuyến xe...")
                }
                state.errorMessage != null && state.routes.isEmpty() -> {
                    ErrorState(
                        message = state.errorMessage ?: "Đã xảy ra lỗi kết nối.",
                        onRetry = viewModel::syncRoutes
                    )
                }
                state.query.isNotBlank() && state.routes.isEmpty() -> {
                    EmptyState(
                        title = "Không tìm thấy tuyến xe nào",
                        message = "Không có tuyến buýt nào khớp với \"${state.query}\". Hãy kiểm tra lại số hiệu hoặc tên tuyến.",
                        actionLabel = "Xóa tìm kiếm",
                        onActionClick = { viewModel.onQueryChanged("") }
                    )
                }
                state.selectedFilter != RouteFilterType.ALL && state.routes.isEmpty() -> {
                    EmptyState(
                        title = "Không có tuyến ${state.selectedFilter.labelVi.lowercase()}",
                        message = "Hiện chưa có tuyến xe buýt nào thuộc nhóm này trong hệ thống.",
                        actionLabel = "Xem tất cả tuyến",
                        onActionClick = { viewModel.onFilterSelected(RouteFilterType.ALL) }
                    )
                }
                state.query.isBlank() && state.routes.isEmpty() -> {
                    EmptyState(
                        title = "Chưa có dữ liệu tuyến xe",
                        message = "Chưa có dữ liệu tuyến xe buýt lưu trong máy. Bấm nút bên dưới để tải về từ hệ thống EBMS.",
                        actionLabel = "Tải dữ liệu ngay",
                        onActionClick = viewModel::syncRoutes
                    )
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            horizontal = TransitDimens.SpacingBase,
                            vertical = TransitDimens.SpacingXs
                        ),
                        verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm + 2.dp)
                    ) {
                        items(
                            items = state.routes,
                            key = { it.id }
                        ) { route ->
                            RouteCard(
                                route = route,
                                isFavorite = route.id in state.favoriteRouteIds,
                                onFavoriteToggle = { viewModel.toggleFavorite(route.id) },
                                onClick = { onRouteSelected(route.id) }
                            )
                        }
                        item {
                            Spacer(modifier = Modifier.height(TransitDimens.SpacingBase))
                        }
                    }
                }
            }
        }
    }
}
