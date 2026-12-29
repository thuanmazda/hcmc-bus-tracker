package com.hcmcbustracker.feature.search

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
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hcmcbustracker.core.designsystem.component.BusSearchBar
import com.hcmcbustracker.core.designsystem.component.EmptyState
import com.hcmcbustracker.core.designsystem.component.ErrorState
import com.hcmcbustracker.core.designsystem.component.FloatingCircleIconButton
import com.hcmcbustracker.core.designsystem.component.LoadingState
import com.hcmcbustracker.core.designsystem.component.OfflineBanner
import com.hcmcbustracker.core.designsystem.component.StopCard
import com.hcmcbustracker.core.designsystem.component.StudioScreenHeader
import com.hcmcbustracker.core.designsystem.component.TransitFilterChip
import com.hcmcbustracker.core.designsystem.theme.TransitDimens
import com.hcmcbustracker.core.designsystem.theme.tabularNumbers

/**
 * Stop directory — Saigon Transit 3.0.
 */
@Composable
fun StopsScreen(
    viewModel: StopsViewModel,
    onStopSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    filter: String = "all",
    onStopWatchSelected: ((Int) -> Unit)? = null
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(filter) { viewModel.setFilter(filter) }

    val suggestions = listOf(
        "Bến Thành",
        "Hàm Nghi",
        "Chợ Lớn",
        "Đại học Quốc Gia",
        "Bến xe Miền Đông",
        "Sân bay Tân Sơn Nhất"
    )

    val isScopedToRoute = state.filter.startsWith("route:")
    val isScopedToSaved = state.filter == "saved"

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        StudioScreenHeader(
            title = when {
                isScopedToSaved -> "Trạm đã lưu"
                isScopedToRoute -> "Trạm của tuyến"
                else -> "Danh bạ trạm dừng"
            },
            subtitle = when {
                isScopedToSaved -> "${state.stops.size} trạm yêu thích"
                isScopedToRoute -> "${state.stops.size} trạm trên tuyến đang xem"
                else -> "Tìm trạm theo tên, đường hoặc khu vực"
            },
            trailing = {
                FloatingCircleIconButton(
                    icon = Icons.Default.Refresh,
                    contentDescription = "Đồng bộ danh sách trạm",
                    onClick = viewModel::syncStops,
                    size = 40.dp
                )
            }
        )

        OfflineBanner(
            isSyncing = state.isSyncing,
            isOffline = false
        )

        if (!isScopedToRoute) {
            Box(
                modifier = Modifier.padding(
                    horizontal = TransitDimens.ScreenHorizontalPadding,
                    vertical = TransitDimens.SpacingSm
                )
            ) {
                BusSearchBar(
                    query = state.query,
                    onQueryChange = viewModel::onQueryChanged,
                    placeholder = "Tìm trạm dừng, tên đường (vd: Hàm Nghi, Chợ Lớn)..."
                )
            }
        }

        if (!isScopedToRoute && !isScopedToSaved) {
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
                suggestions.forEach { keyword ->
                    TransitFilterChip(
                        text = keyword,
                        selected = state.query == keyword,
                        onClick = {
                            if (state.query == keyword) viewModel.onQueryChanged("")
                            else viewModel.onQueryChanged(keyword)
                        }
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = TransitDimens.ScreenHorizontalPadding,
                    vertical = TransitDimens.SpacingXs
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = when {
                    isScopedToSaved -> "Đã lưu (${state.stops.size} trạm)"
                    isScopedToRoute -> "Tuyến này phục vụ ${state.stops.size} trạm"
                    state.query.isBlank() -> "Trạm dừng khu vực trung tâm (${state.stops.size})"
                    else -> "Kết quả tìm kiếm (${state.stops.size} trạm)"
                },
                style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Box(modifier = Modifier.fillMaxSize()) {
            when {
                state.isLoading || (state.stops.isEmpty() && state.isSyncing) -> {
                    LoadingState(message = "Đang tải danh sách trạm dừng...")
                }

                state.errorMessage != null && state.stops.isEmpty() -> {
                    ErrorState(
                        message = state.errorMessage ?: "Đã xảy ra lỗi kết nối.",
                        onRetry = viewModel::syncStops
                    )
                }

                state.isRouteFilterUnresolved -> {
                    EmptyState(
                        title = "Chưa có dữ liệu cho tuyến này",
                        message = "Tuyến chưa có chiều chạy nào được lưu trong máy, nên chưa thể " +
                            "liệt kê trạm. Hãy đồng bộ dữ liệu tuyến rồi thử lại.",
                        actionLabel = "Đồng bộ dữ liệu",
                        onActionClick = viewModel::syncStops
                    )
                }

                isScopedToSaved && state.stops.isEmpty() -> {
                    EmptyState(
                        title = "Chưa lưu trạm nào",
                        message = "Bạn chưa lưu trạm dừng nào. Nhấn biểu tượng trái tim trên " +
                            "thẻ trạm để lưu lại và xem nhanh giờ xe tại đây."
                    )
                }

                state.query.isNotBlank() && state.stops.isEmpty() -> {
                    EmptyState(
                        title = "Không tìm thấy trạm dừng nào",
                        message = "Không tìm thấy trạm nào khớp với \"${state.query}\". " +
                            "Bạn có thể tìm bằng tiếng Việt không dấu (vd: \"ham nghi\").",
                        actionLabel = "Xóa tìm kiếm",
                        onActionClick = { viewModel.onQueryChanged("") }
                    )
                }

                state.stops.isEmpty() -> {
                    EmptyState(
                        title = "Chưa có dữ liệu trạm dừng",
                        message = "Chưa có dữ liệu trạm dừng lưu trong máy. " +
                            "Bấm nút bên dưới để tải về từ hệ thống EBMS.",
                        actionLabel = "Tải dữ liệu ngay",
                        onActionClick = viewModel::syncStops
                    )
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            horizontal = TransitDimens.ScreenHorizontalPadding,
                            vertical = TransitDimens.SpacingXs
                        ),
                        verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm + 2.dp)
                    ) {
                        items(
                            items = state.stops,
                            key = { it.id }
                        ) { stop ->
                            StopCard(
                                stop = stop,
                                isFavorite = state.favoriteStopIds.contains(stop.id),
                                onFavoriteToggle = { viewModel.toggleFavorite(stop.id) },
                                onWatchClick = onStopWatchSelected?.let { handler -> { handler(stop.id) } },
                                onClick = { onStopSelected(stop.id) }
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
