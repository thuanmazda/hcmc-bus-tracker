package com.hcmcbustracker.feature.compare

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hcmcbustracker.core.designsystem.component.CompareSelectorField
import com.hcmcbustracker.core.designsystem.component.ComparisonRow
import com.hcmcbustracker.core.designsystem.component.ComparisonTable
import com.hcmcbustracker.core.designsystem.component.ConfidenceChipTone
import com.hcmcbustracker.core.designsystem.component.DualRouteBadgeStrip
import com.hcmcbustracker.core.designsystem.component.EmptyState
import com.hcmcbustracker.core.designsystem.component.ErrorState
import com.hcmcbustracker.core.designsystem.component.FloatingCircleIconButton
import com.hcmcbustracker.core.designsystem.component.LivePulseDot
import com.hcmcbustracker.core.designsystem.component.LoadingState
import com.hcmcbustracker.core.designsystem.component.SectionHeader
import com.hcmcbustracker.core.designsystem.component.SharedUniqueLegend
import com.hcmcbustracker.core.designsystem.component.StatusTag
import com.hcmcbustracker.core.designsystem.component.StudioNoticeBanner
import com.hcmcbustracker.core.designsystem.component.StudioScreenHeader
import com.hcmcbustracker.core.designsystem.component.StudioSegmentedTabs
import com.hcmcbustracker.core.designsystem.component.TransitSecondaryButton
import com.hcmcbustracker.core.designsystem.theme.CardShape
import com.hcmcbustracker.core.designsystem.theme.PillShape
import com.hcmcbustracker.core.designsystem.theme.TransitDimens
import com.hcmcbustracker.core.designsystem.theme.borderSubtle
import com.hcmcbustracker.core.designsystem.theme.compareSharedCorridor
import com.hcmcbustracker.core.designsystem.theme.compareSideA
import com.hcmcbustracker.core.designsystem.theme.compareSideB
import com.hcmcbustracker.core.designsystem.theme.liveAccentOnSurface
import com.hcmcbustracker.core.designsystem.theme.tabularNumbers
import com.hcmcbustracker.core.model.ActiveArrivalWatchCoordinator
import com.hcmcbustracker.core.model.ArrivalWatchState
import com.hcmcbustracker.core.model.WatchTargetMode
import com.hcmcbustracker.core.routing.compare.ComparisonConfidence
import com.hcmcbustracker.core.routing.compare.ComparisonMetric
import com.hcmcbustracker.core.routing.compare.ComparisonSide
import com.hcmcbustracker.core.routing.compare.DualRouteLiveSummary
import com.hcmcbustracker.core.routing.compare.RaceLeadingSide
import com.hcmcbustracker.core.routing.compare.RouteComparisonResult
import com.hcmcbustracker.feature.map.tile.TileProvider
import com.hcmcbustracker.feature.map.util.CompareMapGeoJsonConverter

/**
 * The dual-route comparison surface.
 *
 * Layout follows the ratified Phase 17 design: selectors at the top, then the two-route map as
 * supporting evidence, then the provenance-tagged table which is the feature's actual payload.
 * The map answers "do these routes actually run near each other"; the table answers "which one
 * suits me", and every row says where its number came from.
 *
 * Honesty rules enforced here, not in the engine:
 *  - A row whose [ComparisonMetric.confidence] is [ComparisonConfidence.UNAVAILABLE] is rendered
 *    with the "Not published" chip and never given a delta, because there is nothing to subtract.
 *  - Fares and per-stop timetables are absent from [RouteComparisonResult] by construction and
 *    therefore cannot appear. They are alluded to only once, in the footnote that explains the
 *    omission, rather than being faked.
 */
@Composable
fun CompareRoutesScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CompareRoutesViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        StudioScreenHeader(
            title = "So sánh 2 tuyến",
            subtitle = if (state.bothSidesChosen) "Đang đua live & phân tích trạm chung" else "Chọn tuyến A và B để đối chiếu",
            onBackClick = onBack,
            trailing = {
                if (state.result != null) {
                    FloatingCircleIconButton(
                        icon = if (state.isPairSaved) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                        contentDescription = "Lưu cặp tuyến",
                        onClick = viewModel::toggleSaveCurrentPair,
                        tint = MaterialTheme.colorScheme.primary,
                        size = 40.dp
                    )
                    FloatingCircleIconButton(
                        icon = Icons.Filled.Refresh,
                        contentDescription = "Làm mới xe trực tiếp",
                        onClick = viewModel::refreshDualRouteLive,
                        size = 40.dp
                    )
                }
            }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = TransitDimens.ScreenHorizontalPadding, vertical = TransitDimens.SpacingMd)
        ) {
            SelectorBlock(
                state = state,
                onOpenPicker = viewModel::openPicker,
                onClearSide = viewModel::clearSide,
                onSwap = viewModel::swapSides
            )

            Spacer(modifier = Modifier.height(TransitDimens.SpacingBase))

            when {
                state.isRouteListLoading -> {
                    LoadingState(message = "Đang tải danh sách tuyến...")
                }

                state.errorMessage != null -> {
                    ErrorState(
                        message = state.errorMessage.orEmpty(),
                        onRetry = viewModel::retry
                    )
                }

                !state.bothSidesChosen -> {
                    EmptyState(
                        title = "Chọn hai tuyến để so sánh",
                        message = "Chọn tuyến A và tuyến B để xem lộ trình chồng lên nhau " +
                            "trên cùng một bản đồ, cùng các trạm dùng chung và trạm riêng.",
                        icon = Icons.AutoMirrored.Filled.CompareArrows
                    )
                }

                state.isLoading && state.result == null -> {
                    LoadingState(message = "Đang so sánh hai tuyến...")
                }

                else -> {
                    val result = state.result
                    if (result != null) {
                        StudioSegmentedTabs(
                            tabs = listOf("Đang chạy (Live)", "Thông số tĩnh"),
                            selectedIndex = state.activeTab,
                            onTabSelected = { viewModel.selectTab(it) }
                        )
                        Spacer(modifier = Modifier.height(TransitDimens.SpacingMd))
                        if (state.activeTab == 0) {
                            DualRouteLiveTab(
                                result = result,
                                liveSummary = state.liveSummary,
                                isLoading = state.isLiveLoading,
                                errorMessage = state.liveErrorMessage,
                                onRefresh = viewModel::refreshDualRouteLive
                            )
                        } else {
                            ResultBlock(result = result, warnings = state.warnings)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(TransitDimens.Spacing2xl))
        }
    }

    // The picker is hosted outside the scrolling column so its ModalBottomSheet chrome is not
    // clipped by the parent layout.
    val activeSelector = state.activeSelector
    if (activeSelector != null) {
        CompareRoutePickerSheet(
            side = activeSelector,
            routes = state.filteredRoutes,
            query = state.routeQuery,
            onQueryChange = viewModel::onQueryChange,
            variants = state.activeSelectorVariants,
            currentRouteId = state.activeSelection?.routeId,
            selectedVarId = state.activeSelection?.varId ?: CompareRoutesViewModel.UNSET,
            onRouteSelected = { route -> viewModel.selectRoute(activeSelector, route) },
            onVariantSelected = { variant -> viewModel.selectVariant(activeSelector, variant) },
            onChangeRoute = viewModel::showRouteList,
            onDismiss = viewModel::closePicker
        )
    }
}

@Composable
private fun DualRouteLiveTab(
    result: RouteComparisonResult,
    liveSummary: DualRouteLiveSummary?,
    isLoading: Boolean,
    errorMessage: String?,
    onRefresh: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingMd)) {
        DualRouteBadgeStrip(
            routeANo = result.sideA.routeNo,
            routeBNo = result.sideB.routeNo,
            liveCountA = liveSummary?.activeFreshCountA,
            liveCountB = liveSummary?.activeFreshCountB
        )
        Text(
            text = "Trạm chung được gộp request 1 lần qua SharedStopCoalescer. Xe có GPS cũ (>180s) bị loại khỏi bảng đua.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        when {
            isLoading && liveSummary == null -> LoadingState(message = "Đang tải đội xe live cho cả 2 tuyến...")
            errorMessage != null && liveSummary == null -> ErrorState(message = errorMessage, onRetry = onRefresh)
            liveSummary == null || liveSummary.sharedStopRaces.isEmpty() -> {
                EmptyState(
                    title = "Không có trạm chung để đua ETA",
                    message = "Hai tuyến này không dùng chung trạm trên chiều đang chọn, hoặc chưa có xe báo GPS trực tiếp."
                )
            }
            else -> {
                val activeRaces = liveSummary.sharedStopRaces.filter {
                    it.nextVehicleA != null || it.nextVehicleB != null
                }
                if (activeRaces.isEmpty()) {
                    StudioNoticeBanner(
                        text = "Đã quan sát ${liveSummary.activeFreshCountA} xe tươi tuyến ${result.sideA.routeNo} và " +
                            "${liveSummary.activeFreshCountB} xe tươi tuyến ${result.sideB.routeNo}, chưa có xe nào đang hướng tới trạm chung ngay lúc này."
                    )
                } else {
                    activeRaces.take(8).forEach { race ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = CardShape,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = androidx.compose.foundation.BorderStroke(
                                TransitDimens.CardBorderWidth,
                                MaterialTheme.colorScheme.borderSubtle
                            )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(TransitDimens.SpacingMd),
                                verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingXs)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = race.stopName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    val winnerLabel = when (race.leadingSide) {
                                        RaceLeadingSide.SIDE_A -> "Tuyến ${result.sideA.routeNo} đến trước"
                                        RaceLeadingSide.SIDE_B -> "Tuyến ${result.sideB.routeNo} đến trước"
                                        RaceLeadingSide.TIE -> "Sát nhau"
                                        RaceLeadingSide.NONE -> "Chưa có xe"
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        LivePulseDot(size = 6.dp, isLive = true)
                                        Spacer(modifier = Modifier.size(TransitDimens.Spacing2xs))
                                        Text(
                                            text = winnerLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.liveAccentOnSurface
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    val aEta = race.nextVehicleA?.let { "${(it.etaSeconds + 30) / 60}p (${it.plateNumber})" } ?: "—"
                                    val bEta = race.nextVehicleB?.let { "${(it.etaSeconds + 30) / 60}p (${it.plateNumber})" } ?: "—"
                                    Text(
                                        text = "T${result.sideA.routeNo}: $aEta",
                                        style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                                        color = MaterialTheme.colorScheme.compareSideA
                                    )
                                    Text(
                                        text = "T${result.sideB.routeNo}: $bEta",
                                        style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                                        color = MaterialTheme.colorScheme.compareSideB
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        ActiveArrivalWatchCoordinator.replaceOldestOrAddWatch(
                                            ArrivalWatchState(
                                                watchId = "dual_${race.stopId}_${result.sideA.routeId}_${result.sideB.routeId}",
                                                mode = WatchTargetMode.DUAL_ROUTE_STOP,
                                                stopId = race.stopId,
                                                stopName = race.stopName,
                                                routeId = result.sideA.routeId,
                                                routeNo = result.sideA.routeNo,
                                                varId = result.sideA.varId,
                                                secondaryRouteId = result.sideB.routeId,
                                                secondaryRouteNo = result.sideB.routeNo
                                            )
                                        )
                                    },
                                    shape = PillShape
                                ) {
                                    Icon(Icons.Filled.NotificationsActive, contentDescription = null, modifier = Modifier.size(TransitDimens.IconXs))
                                    Spacer(modifier = Modifier.size(TransitDimens.SpacingXs))
                                    Text("Canh cả 2 tuyến tại trạm này", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectorBlock(
    state: CompareRoutesUiState,
    onOpenPicker: (CompareSide) -> Unit,
    onClearSide: (CompareSide) -> Unit,
    onSwap: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)) {
        CompareSelectorField(
            sideLabel = "A",
            routeTitle = state.sideA?.let { "Tuyến ${it.routeNo}" } ?: "",
            variantSubtitle = state.sideA?.variantName,
            sideColor = MaterialTheme.colorScheme.compareSideA,
            onClick = { onOpenPicker(CompareSide.A) },
            placeholder = "Chọn tuyến A"
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
        ) {
            if (state.sideA != null) {
                TransitSecondaryButton(
                    text = "Bỏ A",
                    onClick = { onClearSide(CompareSide.A) },
                    modifier = Modifier.weight(1f)
                )
            }
            if (state.sideA != null || state.sideB != null) {
                TransitSecondaryButton(
                    text = "Hoán đổi",
                    onClick = onSwap,
                    modifier = Modifier.weight(1f),
                    icon = Icons.Filled.SwapVert
                )
            }
            if (state.sideB != null) {
                TransitSecondaryButton(
                    text = "Bỏ B",
                    onClick = { onClearSide(CompareSide.B) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        CompareSelectorField(
            sideLabel = "B",
            routeTitle = state.sideB?.let { "Tuyến ${it.routeNo}" } ?: "",
            variantSubtitle = state.sideB?.variantName,
            sideColor = MaterialTheme.colorScheme.compareSideB,
            onClick = { onOpenPicker(CompareSide.B) },
            placeholder = "Chọn tuyến B"
        )
    }
}

@Composable
private fun ResultBlock(
    result: RouteComparisonResult,
    warnings: List<String>
) {
    Column(verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingBase)) {
        // ---------------------------------------------------------------- map
        if (result.hasAnyGeometry) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp)
                    .clip(CardShape)
            ) {
                CompareRoutesMap(
                    bundle = result.toCompareBundle(),
                    modifier = Modifier.fillMaxSize(),
                    tileProvider = TileProvider.FPT_STIS,
                    cameraPaddingTop = 48,
                    cameraPaddingBottom = 48
                )
            }
            SharedUniqueLegend(
                labelShared = "Trạm dùng chung",
                labelUniqueA = "Chỉ tuyến A",
                labelUniqueB = "Chỉ tuyến B",
                routeNoA = result.sideA.routeNo,
                routeNoB = result.sideB.routeNo,
                colorA = MaterialTheme.colorScheme.compareSideA,
                colorB = MaterialTheme.colorScheme.compareSideB,
                colorShared = MaterialTheme.colorScheme.compareSharedCorridor
            )
        } else {
            EmptyState(
                title = "Chưa có lộ trình trên bản đồ",
                message = "Hai tuyến này chưa có dữ liệu hình học từ hệ thống, nên chỉ có " +
                    "phần so sánh số liệu bên dưới.",
                icon = Icons.AutoMirrored.Filled.CompareArrows
            )
        }

        // ------------------------------------------------------------- coverage
        OverlapSummary(result = result)

        // -------------------------------------------------------------- metrics
        SectionHeader(
            title = "So sánh số liệu",
            subtitle = "Mỗi dòng ghi rõ nguồn gốc của số liệu"
        )
        ComparisonTable(
            headerA = "Tuyến ${result.sideA.routeNo}",
            headerB = "Tuyến ${result.sideB.routeNo}",
            rows = result.metrics.map(::toComparisonRow),
            accentA = MaterialTheme.colorScheme.compareSideA,
            accentB = MaterialTheme.colorScheme.compareSideB
        )

        if (warnings.isNotEmpty()) {
            SettingsNoteBlock(warnings = warnings)
        }

        // ------------------------------------------------------------- footnote
        HonestyFootnote()
    }
}

@Composable
private fun OverlapSummary(result: RouteComparisonResult) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CardShape,
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier.padding(TransitDimens.SpacingBase),
            verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
            ) {
                Text(
                    text = "Mức trùng lặp lộ trình",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                StatusTag(
                    text = "${(result.overlapRatio * 100).toInt()}%",
                    color = MaterialTheme.colorScheme.compareSharedCorridor
                )
            }

            Text(
                text = "${result.sharedStopCount} trạm dùng chung · " +
                    "${result.uniqueToACount} trạm riêng tuyến A · " +
                    "${result.uniqueToBCount} trạm riêng tuyến B",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            val corridor = result.corridors.firstOrNull()
            if (corridor != null && corridor.stopNames.isNotEmpty()) {
                Text(
                    text = "Đoạn chung dài nhất: ${corridor.stopCount} trạm, " +
                        "${corridor.stopNames.first()} → ${corridor.stopNames.last()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            RouteSideSummary(
                side = result.sideA,
                sideColor = MaterialTheme.colorScheme.compareSideA
            )
            RouteSideSummary(
                side = result.sideB,
                sideColor = MaterialTheme.colorScheme.compareSideB
            )
        }
    }
}

@Composable
private fun RouteSideSummary(side: ComparisonSide, sideColor: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(RoundedCornerShape(TransitDimens.RadiusPill))
                .background(sideColor)
        )
        Text(
            text = buildString {
                append("Tuyến ${side.routeNo}")
                append(" · ")
                append(if (side.isOutbound) "Lượt đi" else "Lượt về")
                append(" · ")
                append(side.stopCount)
                append(" trạm")
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SettingsNoteBlock(warnings: List<String>) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CardShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier.padding(TransitDimens.SpacingBase),
            verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingXs)
        ) {
            Text(
                text = "Lưu ý về dữ liệu",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            warnings.forEach { warning ->
                Text(
                    text = "• $warning",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * States plainly what this screen will not show.
 *
 * Stated once, at the bottom, instead of being scattered as fake rows. The HCMC dataset does not
 * carry per-route fares or per-stop timetables, so the comparison neither invents them nor
 * pretends they were unavailable for these two routes specifically.
 */
@Composable
private fun HonestyFootnote() {
    Text(
        text = "Giá vé và giờ xe chi tiết từng trạm không có trong dữ liệu hiện có, " +
            "nên không được hiển thị ở đây. Các chỉ số đánh dấu \"Đo lường\" được tính từ " +
            "hình học lộ trình, \"Suy ra\" được tính từ dữ liệu tuyến, " +
            "\"Dữ liệu đơn vị\" là thông tin do đơn vị vận tải công bố.",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

/**
 * Maps one engine metric onto a table row.
 *
 * The confidence is carried through unchanged so the chip tone in the table always matches the
 * engine's own claim about that number. Deltas are attached only when the engine marked the row
 * numerically comparable — an unavailable row gets no delta because subtracting nothing from
 * nothing would produce a confident-looking "0".
 */
private fun toComparisonRow(metric: ComparisonMetric): ComparisonRow {
    val delta = metric.delta?.let { raw ->
        val sign = if (raw > 0) "+" else ""
        val unit = metric.unit?.let { " $it" }.orEmpty()
        "$sign${trimNumber(raw)}$unit"
    }
    return ComparisonRow(
        label = metricLabel(metric),
        valueA = metric.rawTextA,
        valueB = metric.rawTextB,
        confidence = metric.confidence.toChipTone(),
        delta = if (metric.isComparable) delta else null
    )
}

private fun ComparisonConfidence.toChipTone(): ConfidenceChipTone = when (this) {
    ComparisonConfidence.MEASURED -> ConfidenceChipTone.MEASURED
    ComparisonConfidence.DERIVED -> ConfidenceChipTone.DERIVED
    ComparisonConfidence.DECLARED -> ConfidenceChipTone.DECLARED
    ComparisonConfidence.UNAVAILABLE -> ConfidenceChipTone.UNAVAILABLE
}

/**
 * Vietnamese labels for the engine's metric keys.
 *
 * Keyed on `key`, not `label`, so the engine stays free to change its English label without
 * silently breaking the localised screen; an unknown key falls back to the engine label rather
 * than disappearing.
 */
private fun metricLabel(metric: ComparisonMetric): String = when (metric.key) {
    "stops" -> "Số trạm phục vụ"
    "shared_stops" -> "Trạm dùng chung"
    "unique_stops" -> "Trạm riêng mỗi tuyến"
    "distance" -> "Chiều dài tuyến"
    "running_time" -> "Thời gian chạy (đầu → cuối)"
    "headway" -> "Giãn cách chuyến"
    "operation_time" -> "Giờ hoạt động"
    "total_trips" -> "Số chuyến mỗi ngày"
    else -> metric.label
}

/** Trims a delta to at most one decimal place without trailing ".0". */
private fun trimNumber(value: Double): String {
    val rounded = kotlin.math.round(value * 10.0) / 10.0
    return if (rounded == kotlin.math.floor(rounded)) {
        rounded.toLong().toString()
    } else {
        rounded.toString()
    }
}

/**
 * Converts a result into the overlay bundle the map consumes.
 *
 * Delegates to the `feature-map` converter — the same one the ViewModel uses — so the map drawn
 * here cannot diverge from `state.bundle`.
 */
private fun RouteComparisonResult.toCompareBundle() =
    CompareMapGeoJsonConverter.toGeoJsonBundle(this)
