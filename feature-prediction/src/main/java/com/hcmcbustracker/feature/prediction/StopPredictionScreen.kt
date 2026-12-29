package com.hcmcbustracker.feature.prediction

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Accessible
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hcmcbustracker.core.designsystem.component.CurvedTransitHeader
import com.hcmcbustracker.core.designsystem.component.EmptyState
import com.hcmcbustracker.core.designsystem.component.ErrorState
import com.hcmcbustracker.core.designsystem.component.GpsSignalBarsIcon
import com.hcmcbustracker.core.designsystem.component.GpsSignalTier
import com.hcmcbustracker.core.designsystem.component.HeaderCircleIconButton
import com.hcmcbustracker.core.designsystem.component.LivePulseDot
import com.hcmcbustracker.core.designsystem.component.LoadingState
import com.hcmcbustracker.core.designsystem.component.RouteBadge
import com.hcmcbustracker.core.designsystem.component.TransitFilterChip
import com.hcmcbustracker.core.designsystem.theme.BottomSheetShape
import com.hcmcbustracker.core.designsystem.theme.CardShape
import com.hcmcbustracker.core.designsystem.theme.PillShape
import com.hcmcbustracker.core.designsystem.theme.TransitDimens
import com.hcmcbustracker.core.designsystem.theme.borderSubtle
import com.hcmcbustracker.core.designsystem.theme.liveAccent
import com.hcmcbustracker.core.designsystem.theme.liveAccentOnSurface
import com.hcmcbustracker.core.designsystem.theme.liveContainer
import com.hcmcbustracker.core.designsystem.theme.neutralContainer
import com.hcmcbustracker.core.designsystem.theme.neutralText
import com.hcmcbustracker.core.designsystem.theme.tabularNumbers
import com.hcmcbustracker.core.designsystem.theme.warningAccent
import com.hcmcbustracker.core.designsystem.theme.warningContainer
import com.hcmcbustracker.core.designsystem.theme.warningText
import com.hcmcbustracker.core.model.ActiveArrivalWatchCoordinator
import com.hcmcbustracker.core.model.ArrivalVehicle
import com.hcmcbustracker.core.model.ArrivalWatchState
import com.hcmcbustracker.core.model.BusStop
import com.hcmcbustracker.core.model.GpsLatencyCategory
import com.hcmcbustracker.core.model.Prediction
import com.hcmcbustracker.core.model.PredictionFeedStatus
import com.hcmcbustracker.core.model.Route
import com.hcmcbustracker.core.model.WatchTargetMode
import com.hcmcbustracker.feature.prediction.notification.SmartTransitWatchService

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StopPredictionScreen(
    viewModel: PredictionViewModel,
    onBackClick: () -> Unit,
    onRouteClick: (Int) -> Unit,
    onViewVehicleOnMap: ((routeId: Int, varId: Int, stopId: Int, plate: String, distanceMeters: Double, speedKmH: Double, dts: String?, etaSeconds: Int?) -> Unit)? = null,
    modifier: Modifier = Modifier,
    openWatchPickerOnLaunch: Boolean = false
) {
    val state by viewModel.uiState.collectAsState()
    val activeWatches by ActiveArrivalWatchCoordinator.activeWatches.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current

    var showWatchCenter by rememberSaveable { mutableStateOf(false) }
    var showStopInfo by rememberSaveable { mutableStateOf(false) }
    var showWatchPicker by rememberSaveable { mutableStateOf(openWatchPickerOnLaunch) }
    var watchPickerInitialRouteId by rememberSaveable { mutableStateOf<Int?>(null) }

    LaunchedEffect(openWatchPickerOnLaunch) {
        if (openWatchPickerOnLaunch) {
            showWatchPicker = true
        }
    }

    // Strict lifecycle observer: pause polling on background, resume on foreground, cancel on exit
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.startRealtimePolling()
                Lifecycle.Event.ON_PAUSE -> viewModel.stopRealtimePolling()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.stopRealtimePolling()
        }
    }

    val watchesForThisStop = remember(activeWatches, state.stop?.id, viewModel.stopId) {
        val targetId = state.stop?.id ?: viewModel.stopId
        activeWatches.count { it.stopId == targetId }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            StopPredictionBottomDock(
                activeWatchCount = watchesForThisStop,
                onAlertsClick = { showWatchCenter = true },
                onWatchStopClick = {
                    if (state.predictions.isNotEmpty()) {
                        watchPickerInitialRouteId = state.predictions.firstOrNull()?.routeId
                        showWatchPicker = true
                    } else {
                        showWatchCenter = true
                    }
                },
                onInfoClick = { showStopInfo = true }
            )
        },
        modifier = modifier
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Curved Indigo Brand Header (MultiGo layout adapted to HCMC Indigo identity)
            CurvedTransitHeader(
                title = state.stop?.name ?: "Dự báo xe đến trạm",
                subtitle = state.stop?.fullAddress,
                onBackClick = onBackClick,
                actions = {
                    HeaderCircleIconButton(onClick = viewModel::refresh) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Làm mới",
                            tint = Color.White
                        )
                    }
                    HeaderCircleIconButton(onClick = viewModel::toggleFavorite) {
                        Icon(
                            imageVector = if (state.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Yêu thích",
                            tint = if (state.isFavorite) MaterialTheme.colorScheme.error else Color.White
                        )
                    }
                }
            )

            // Compact live status strip below curved header
            StatusBanner(
                state = state,
                onRefresh = viewModel::refresh
            )

            when {
                state.status == PredictionFeedStatus.LOADING && state.predictions.isEmpty() -> {
                    LoadingState(message = "Đang kết nối hệ thống dự báo xe buýt EBMS...")
                }
                (state.status == PredictionFeedStatus.API_ERROR || state.status == PredictionFeedStatus.OFFLINE) && state.predictions.isEmpty() -> {
                    ErrorState(
                        message = state.errorMessage ?: "Không thể kết nối máy chủ",
                        onRetry = viewModel::refresh
                    )
                }
                state.status == PredictionFeedStatus.EMPTY || state.predictions.isEmpty() -> {
                    EmptyState(
                        title = "Chưa có xe đang đến",
                        message = "Hiện không có xe buýt nào đang di chuyển về trạm này theo dữ liệu thời gian thực từ EBMS.",
                        actionLabel = "Làm mới dữ liệu",
                        onActionClick = viewModel::refresh
                    )
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            horizontal = TransitDimens.SpacingBase,
                            vertical = TransitDimens.SpacingMd
                        ),
                        verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingMd)
                    ) {
                        items(state.predictions, key = { "${it.routeId}_${it.varId}" }) { prediction ->
                            val key = "${prediction.routeId}_${prediction.varId}"
                            val nextStops = state.expandedNextStops[key]
                            val routeMeta = state.routeMetadataById[prediction.routeId]

                            PredictionRouteCard(
                                prediction = prediction,
                                nextStops = nextStops,
                                onToggleNextStops = { viewModel.toggleNextStops(prediction) },
                                onRouteBadgeClick = { onRouteClick(prediction.routeId) },
                                onViewVehicleOnMap = onViewVehicleOnMap,
                                onWatchRouteClick = {
                                    watchPickerInitialRouteId = prediction.routeId
                                    showWatchPicker = true
                                },
                                isRouteWatched = activeWatches.any {
                                    it.stopId == prediction.stopId &&
                                        (it.routeId == prediction.routeId || it.secondaryRouteId == prediction.routeId)
                                },
                                routeMetadata = routeMeta
                            )
                        }
                    }
                }
            }
        }
    }

    if (showWatchPicker) {
        StopWatchPickerSheet(
            stopName = state.stop?.name ?: state.predictions.firstOrNull()?.stopName.orEmpty().ifBlank { "Trạm dừng" },
            predictions = state.predictions,
            initialRouteId = watchPickerInitialRouteId,
            isLoading = state.status == PredictionFeedStatus.LOADING && state.predictions.isEmpty(),
            onDismiss = {
                showWatchPicker = false
                watchPickerInitialRouteId = null
            },
            onConfirmWatch = { pred, targetPlate, leadMinutes ->
                val stopName = state.stop?.name ?: pred.stopName.ifBlank { "Trạm dừng" }
                val isSpecificPlate = !targetPlate.isNullOrBlank()
                val watchId = if (isSpecificPlate) {
                    "stop_${pred.stopId}_${pred.routeId}_${targetPlate}"
                } else {
                    "stop_${pred.stopId}_${pred.routeId}"
                }
                ActiveArrivalWatchCoordinator.replaceOldestOrAddWatch(
                    ArrivalWatchState(
                        watchId = watchId,
                        mode = if (isSpecificPlate) WatchTargetMode.SINGLE_VEHICLE else WatchTargetMode.SINGLE_STOP_ROUTE,
                        stopId = pred.stopId,
                        stopName = stopName,
                        routeId = pred.routeId,
                        routeNo = pred.routeNo,
                        varId = pred.varId,
                        targetPlate = targetPlate.orEmpty(),
                        timeThresholdMinutes = leadMinutes
                    )
                )
                SmartTransitWatchService.startOrSync(context)
                val toastText = if (isSpecificPlate) {
                    "Sẽ báo xe $targetPlate (tuyến ${pred.routeNo}) trước ${leadMinutes} phút"
                } else {
                    "Sẽ báo tuyến ${pred.routeNo} tại $stopName trước ${leadMinutes} phút"
                }
                Toast.makeText(context, toastText, Toast.LENGTH_SHORT).show()
                showWatchPicker = false
                watchPickerInitialRouteId = null
            }
        )
    }

    if (showWatchCenter) {
        ArrivalWatchCenterSheet(
            onDismiss = { showWatchCenter = false },
            onOpenStop = { showWatchCenter = false }
        )
    }

    if (showStopInfo) {
        StopMetadataInfoSheet(
            stop = state.stop,
            onDismiss = { showStopInfo = false }
        )
    }
}

/**
 * Sticky 3-part bottom dock matching modern transit stop screens:
 * Báo xe đến | [Theo dõi trạm] | Thông tin
 */
@Composable
private fun StopPredictionBottomDock(
    activeWatchCount: Int,
    onAlertsClick: () -> Unit,
    onWatchStopClick: () -> Unit,
    onInfoClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = TransitDimens.ElevationHigh,
        border = BorderStroke(TransitDimens.CardBorderWidth, MaterialTheme.colorScheme.borderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = TransitDimens.SpacingBase, vertical = TransitDimens.SpacingSm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Left: Báo xe đến (watch center)
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(TransitDimens.RadiusMd))
                    .clickable(onClick = onAlertsClick)
                    .padding(horizontal = TransitDimens.SpacingMd, vertical = TransitDimens.SpacingXs),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box {
                    Icon(
                        imageVector = Icons.Default.DirectionsBus,
                        contentDescription = "Báo xe đến",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(TransitDimens.IconLg)
                    )
                    if (activeWatchCount > 0) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.liveAccent,
                            modifier = Modifier
                                .size(18.dp)
                                .align(Alignment.TopEnd)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "$activeWatchCount",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Báo xe đến",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            // Center: Primary Indigo pill CTA "Theo dõi trạm"
            Button(
                onClick = onWatchStopClick,
                shape = PillShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                contentPadding = PaddingValues(
                    horizontal = TransitDimens.SpacingXl,
                    vertical = TransitDimens.SpacingMd
                ),
                modifier = Modifier.height(TransitDimens.ButtonHeightDefault)
            ) {
                Icon(
                    imageVector = Icons.Default.NotificationsActive,
                    contentDescription = null,
                    modifier = Modifier.size(TransitDimens.IconMd)
                )
                Spacer(modifier = Modifier.width(TransitDimens.SpacingSm))
                Text(
                    text = "Theo dõi trạm",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }

            // Right: Thông tin
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(TransitDimens.RadiusMd))
                    .clickable(onClick = onInfoClick)
                    .padding(horizontal = TransitDimens.SpacingMd, vertical = TransitDimens.SpacingXs),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = "Thông tin trạm",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(TransitDimens.IconLg)
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Thông tin",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

/**
 * Compact live status strip showing feed freshness, elapsed seconds, and last response timestamp.
 */
@Composable
private fun StatusBanner(
    state: PredictionUiState,
    onRefresh: () -> Unit
) {
    Surface(
        color = when (state.status) {
            PredictionFeedStatus.LIVE -> MaterialTheme.colorScheme.liveContainer.copy(alpha = 0.45f)
            PredictionFeedStatus.STALE -> MaterialTheme.colorScheme.warningContainer.copy(alpha = 0.7f)
            PredictionFeedStatus.OFFLINE, PredictionFeedStatus.API_ERROR -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f)
            PredictionFeedStatus.LOADING, PredictionFeedStatus.EMPTY -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
        },
        shape = RoundedCornerShape(TransitDimens.RadiusMd),
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = TransitDimens.SpacingBase,
                end = TransitDimens.SpacingBase,
                top = TransitDimens.SpacingMd
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = TransitDimens.SpacingMd, vertical = TransitDimens.SpacingSm),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                LivePulseDot(
                    isLive = state.status == PredictionFeedStatus.LIVE,
                    size = TransitDimens.SpacingSm
                )
                Spacer(modifier = Modifier.width(TransitDimens.SpacingSm))
                Column {
                    Text(
                        text = when (state.status) {
                            PredictionFeedStatus.LIVE -> "LIVE • Cập nhật ${if (state.secondsAgo == 0) "vừa xong" else "${state.secondsAgo}s trước"}"
                            PredictionFeedStatus.STALE -> "DỮ LIỆU CŨ • Cập nhật ${state.secondsAgo}s trước"
                            PredictionFeedStatus.OFFLINE -> "NGOẠI TUYẾN • Không có mạng internet"
                            PredictionFeedStatus.API_ERROR -> "LỖI KẾT NỐI • Máy chủ không phản hồi"
                            PredictionFeedStatus.LOADING -> "ĐANG TẢI DỮ LIỆU..."
                            PredictionFeedStatus.EMPTY -> "TRẠM TRỐNG • Chưa có xe đến"
                        },
                        style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                        fontWeight = FontWeight.Bold,
                        color = when (state.status) {
                            PredictionFeedStatus.LIVE -> MaterialTheme.colorScheme.liveAccentOnSurface
                            PredictionFeedStatus.STALE -> MaterialTheme.colorScheme.warningText
                            PredictionFeedStatus.OFFLINE, PredictionFeedStatus.API_ERROR -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.onSurface
                        }
                    )
                    state.lastResponseTime?.let { time ->
                        Text(
                            text = if (state.isGpsTimestampUnchanged) "$time · GPS chưa đổi" else "Cập nhật lúc $time",
                            style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (state.isRefreshing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary
                )
            } else {
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Làm mới",
                        modifier = Modifier.size(TransitDimens.IconMd),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private const val MAX_DEFAULT_VISIBLE_VEHICLES = 4

@Composable
fun PredictionRouteCard(
    prediction: Prediction,
    nextStops: List<Prediction>?,
    onToggleNextStops: () -> Unit,
    onRouteBadgeClick: () -> Unit,
    onViewVehicleOnMap: ((routeId: Int, varId: Int, stopId: Int, plate: String, distanceMeters: Double, speedKmH: Double, dts: String?, etaSeconds: Int?) -> Unit)? = null,
    onWatchRouteClick: (() -> Unit)? = null,
    isRouteWatched: Boolean = false,
    routeMetadata: Route? = null
) {
    val context = LocalContext.current
    val leadVehicle = prediction.vehicles.firstOrNull()
    val leadIsFresh = leadVehicle != null && !leadVehicle.isGpsStale()
    var showAllVehicles by rememberSaveable(prediction.routeId, prediction.varId) { mutableStateOf(false) }
    val hiddenVehicleCount = (prediction.vehicles.size - MAX_DEFAULT_VISIBLE_VEHICLES).coerceAtLeast(0)
    val visibleVehicles = if (showAllVehicles || hiddenVehicleCount == 0) {
        prediction.vehicles
    } else {
        prediction.vehicles.take(MAX_DEFAULT_VISIBLE_VEHICLES)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
        shape = CardShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(TransitDimens.CardBorderWidth, MaterialTheme.colorScheme.borderSubtle),
        elevation = CardDefaults.cardElevation(defaultElevation = TransitDimens.ElevationLow)
    ) {
        Column(modifier = Modifier.padding(TransitDimens.SpacingBase)) {
            // Route header row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onRouteBadgeClick),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RouteBadge(routeNo = prediction.routeNo)
                Spacer(modifier = Modifier.width(TransitDimens.SpacingMd))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Tuyến xe ${prediction.routeNo}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (prediction.destinationName.isNotBlank()) {
                            "Hướng: ${prediction.destinationName}"
                        } else {
                            prediction.routeName
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (onWatchRouteClick != null) {
                    IconButton(
                        onClick = onWatchRouteClick,
                        modifier = Modifier.size(TransitDimens.MinTouchTargetSize)
                    ) {
                        Icon(
                            imageVector = if (isRouteWatched) Icons.Default.NotificationsActive else Icons.Outlined.NotificationsActive,
                            contentDescription = "Chọn xe báo đến trạm",
                            tint = if (isRouteWatched) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(TransitDimens.IconMd)
                        )
                    }
                }
            }

            // Real Room metadata chips ONLY when actually present (never fabricate FREE or fare!)
            val opTime = routeMetadata?.operationTime?.trim().orEmpty()
            val tickets = routeMetadata?.tickets?.trim().orEmpty()
            if (opTime.isNotBlank() || tickets.isNotBlank()) {
                Spacer(modifier = Modifier.height(TransitDimens.SpacingSm))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingMd),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (opTime.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingXs)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Schedule,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(TransitDimens.IconXs)
                            )
                            Text(
                                text = opTime,
                                style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                    if (tickets.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingXs),
                            modifier = Modifier.weight(1f, fill = false)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ConfirmationNumber,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(TransitDimens.IconXs)
                            )
                            Text(
                                text = tickets,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(TransitDimens.SpacingMd))

            // Tinted "next bus" summary strip
            if (leadVehicle != null) {
                Surface(
                    shape = RoundedCornerShape(TransitDimens.RadiusSm),
                    color = if (leadIsFresh) {
                        MaterialTheme.colorScheme.liveContainer.copy(alpha = 0.45f)
                    } else {
                        MaterialTheme.colorScheme.neutralContainer
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(
                            horizontal = TransitDimens.SpacingMd,
                            vertical = TransitDimens.SpacingSm
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(TransitDimens.SpacingSm)
                                .clip(CircleShape)
                                .background(
                                    if (leadIsFresh) MaterialTheme.colorScheme.liveAccent
                                    else MaterialTheme.colorScheme.warningAccent
                                )
                        )
                        Text(
                            text = if (leadIsFresh) {
                                val etaText = leadVehicle.formattedEta
                                if (etaText.startsWith("Sắp đến", ignoreCase = true)) {
                                    "Xe sắp đến (< 1 phút)"
                                } else {
                                    "Xe đến trong $etaText"
                                }
                            } else {
                                "Dự báo cũ: ${leadVehicle.formattedEta} (GPS trễ)"
                            },
                            style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(TransitDimens.SpacingSm))
            }

            // Dense scannable tabular vehicle rows (MultiGo style: max 4 visible by default + expand toggle)
            if (prediction.vehicles.isEmpty()) {
                Text(
                    text = "Hiện không có thông tin xe đang chạy trên hướng tuyến này",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                visibleVehicles.forEachIndexed { index, vehicle ->
                    VehicleRow(
                        label = if (index == 0) "Xe sắp đến" else "Xe kế tiếp",
                        vehicle = vehicle,
                        onVehicleMapClick = if (onViewVehicleOnMap != null) {
                            {
                                onViewVehicleOnMap(
                                    prediction.routeId,
                                    prediction.varId,
                                    prediction.stopId,
                                    vehicle.plateNumber,
                                    vehicle.distanceMeters,
                                    vehicle.speedKmH,
                                    vehicle.timestampIso,
                                    vehicle.etaSeconds
                                )
                            }
                        } else null,
                        onTrackVehicle = {
                            ActiveArrivalWatchCoordinator.replaceOldestOrAddWatch(
                                ArrivalWatchState(
                                    watchId = "stop_${prediction.stopId}_${prediction.routeId}_${vehicle.plateNumber}",
                                    mode = WatchTargetMode.SINGLE_VEHICLE,
                                    stopId = prediction.stopId,
                                    stopName = prediction.stopName.ifBlank { "Trạm dừng" },
                                    routeId = prediction.routeId,
                                    routeNo = prediction.routeNo,
                                    varId = prediction.varId,
                                    targetPlate = vehicle.plateNumber
                                )
                            )
                            SmartTransitWatchService.startOrSync(context)
                            Toast.makeText(
                                context,
                                "Đã bật canh xe ${vehicle.formattedPlate} đến trạm",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    )
                    if (index < visibleVehicles.lastIndex) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.borderSubtle,
                            modifier = Modifier.padding(vertical = TransitDimens.Spacing2xs)
                        )
                    }
                }

                if (hiddenVehicleCount > 0) {
                    Spacer(modifier = Modifier.height(TransitDimens.SpacingXs))
                    Surface(
                        onClick = { showAllVehicles = !showAllVehicles },
                        shape = PillShape,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(TransitDimens.CardBorderWidth, MaterialTheme.colorScheme.borderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = TransitDimens.SpacingSm),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (showAllVehicles) {
                                    "Thu gọn danh sách xe"
                                } else {
                                    "Xem thêm $hiddenVehicleCount xe đang chạy (${prediction.vehicles.size} xe)"
                                },
                                style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(TransitDimens.SpacingXs))
                            Icon(
                                imageVector = if (showAllVehicles) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(TransitDimens.IconSm)
                            )
                        }
                    }
                }
            }

            // Expand / Collapse Next Stops Action
            if (prediction.vehicles.isNotEmpty()) {
                Spacer(modifier = Modifier.height(TransitDimens.SpacingSm))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(TransitDimens.RadiusSm))
                        .clickable(onClick = onToggleNextStops)
                        .padding(vertical = TransitDimens.SpacingXs),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (nextStops != null) "Thu gọn trạm tiếp theo ▲" else "Xem dự kiến trạm tiếp theo ▼",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // Expanded Next Stops Section
            AnimatedVisibility(visible = nextStops != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = TransitDimens.SpacingSm)
                        .background(
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            RoundedCornerShape(TransitDimens.RadiusMd)
                        )
                        .padding(TransitDimens.SpacingMd)
                ) {
                    Text(
                        text = "Dự kiến các trạm tiếp theo của xe này:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(TransitDimens.SpacingXs))
                    nextStops?.forEachIndexed { index, nextStop ->
                        val vehicleAtNextStop = nextStop.vehicles.firstOrNull()
                        val etaText = vehicleAtNextStop?.formattedEta ?: "--"
                        val distText = vehicleAtNextStop?.formattedDistance ?: ""

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${index + 1}. ${nextStop.stopName}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (distText.isNotBlank()) {
                                    Text(
                                        text = distText,
                                        style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.width(TransitDimens.SpacingSm))
                                }
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(TransitDimens.RadiusXs)
                                ) {
                                    Text(
                                        text = etaText,
                                        style = MaterialTheme.typography.labelSmall.tabularNumbers().copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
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

/**
 * Dense scannable tabular vehicle row inspired by modern transit apps:
 * [Plate Pill] [Speed] ........ [Distance] [ETA] [GPS Signal Arcs]
 * Tap row to expand timestamps and "Xem bản đồ" / "Theo dõi xe" actions.
 */
@Composable
fun VehicleRow(
    label: String,
    vehicle: ArrivalVehicle,
    onVehicleMapClick: (() -> Unit)? = null,
    onTrackVehicle: (() -> Unit)? = null
) {
    var expanded by remember(vehicle.plateNumber) { mutableStateOf(false) }
    val latency = vehicle.getGpsLatencyCategory()
    val signalTier = when (latency) {
        GpsLatencyCategory.FRESH -> GpsSignalTier.FRESH
        GpsLatencyCategory.SLIGHT_DELAY -> GpsSignalTier.SLIGHT_DELAY
        GpsLatencyCategory.DELAYED -> GpsSignalTier.DELAYED
        GpsLatencyCategory.STALE -> GpsSignalTier.STALE
        GpsLatencyCategory.UNKNOWN -> GpsSignalTier.UNKNOWN
    }
    val plateContainer = when (latency) {
        GpsLatencyCategory.FRESH -> MaterialTheme.colorScheme.liveAccent
        GpsLatencyCategory.SLIGHT_DELAY -> MaterialTheme.colorScheme.warningAccent
        GpsLatencyCategory.DELAYED -> MaterialTheme.colorScheme.warningContainer
        GpsLatencyCategory.STALE, GpsLatencyCategory.UNKNOWN -> MaterialTheme.colorScheme.neutralContainer
    }
    val plateContent = when (latency) {
        GpsLatencyCategory.FRESH -> Color.White
        GpsLatencyCategory.SLIGHT_DELAY -> Color.White
        GpsLatencyCategory.DELAYED -> MaterialTheme.colorScheme.warningText
        GpsLatencyCategory.STALE, GpsLatencyCategory.UNKNOWN -> MaterialTheme.colorScheme.neutralText
    }
    val compactEta = when {
        vehicle.etaSeconds <= 0 -> "--"
        vehicle.etaSeconds < 60 -> "< 1 phút"
        else -> "${vehicle.etaSeconds / 60} phút"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(TransitDimens.RadiusSm))
            .clickable { expanded = !expanded }
            .padding(vertical = TransitDimens.SpacingSm)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
        ) {
            // Plate pill (green ONLY when live GPS is fresh)
            Surface(
                color = plateContainer,
                shape = RoundedCornerShape(TransitDimens.RadiusSm)
            ) {
                Text(
                    text = vehicle.formattedPlate,
                    style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                    fontWeight = FontWeight.Bold,
                    color = plateContent,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            // Speed column
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Default.Speed,
                    contentDescription = null,
                    modifier = Modifier.size(TransitDimens.IconXs),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = vehicle.formattedSpeed,
                    style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
            }

            // Distance
            Text(
                text = vehicle.formattedDistance,
                style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                fontWeight = FontWeight.SemiBold,
                color = if (latency == GpsLatencyCategory.FRESH) {
                    MaterialTheme.colorScheme.liveAccentOnSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1
            )

            // ETA
            Text(
                text = compactEta,
                style = MaterialTheme.typography.titleSmall.tabularNumbers(),
                fontWeight = FontWeight.Bold,
                color = when {
                    vehicle.isApproaching && latency == GpsLatencyCategory.FRESH -> MaterialTheme.colorScheme.error
                    latency == GpsLatencyCategory.FRESH -> MaterialTheme.colorScheme.onSurface
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1
            )

            // Compact 3-arc GPS signal freshness indicator
            GpsSignalBarsIcon(tier = signalTier, size = 18.dp)
        }

        // Expanded details & action buttons (keeps all tracking/map actions cleanly reachable)
        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = TransitDimens.SpacingSm)
                    .background(
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        RoundedCornerShape(TransitDimens.RadiusMd)
                    )
                    .padding(TransitDimens.SpacingMd),
                verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "$label • GPS: ${vehicle.gpsTimeFormatted} • Nhận: ${vehicle.responseTimeFormatted}",
                        style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    if (vehicle.isGpsStale()) {
                        Surface(
                            color = MaterialTheme.colorScheme.warningContainer,
                            shape = RoundedCornerShape(TransitDimens.Radius2xs)
                        ) {
                            Text(
                                text = "GPS cũ",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.warningText,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                if (onVehicleMapClick != null || onTrackVehicle != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
                    ) {
                        if (onVehicleMapClick != null) {
                            Surface(
                                onClick = onVehicleMapClick,
                                shape = PillShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 10.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Map,
                                        contentDescription = null,
                                        modifier = Modifier.size(TransitDimens.IconXs),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Xem bản đồ",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }

                        if (onTrackVehicle != null) {
                            Surface(
                                onClick = onTrackVehicle,
                                shape = PillShape,
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 10.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Notifications,
                                        contentDescription = null,
                                        modifier = Modifier.size(TransitDimens.IconXs),
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Theo dõi xe",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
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

/**
 * Modal sheet showing truthful BusStop metadata from Room when tapping "Thông tin".
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun StopMetadataInfoSheet(
    stop: BusStop?,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = BottomSheetShape,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = TransitDimens.SpacingBase)
                .padding(bottom = TransitDimens.SpacingXl),
            verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingMd)
        ) {
            Text(
                text = stop?.name ?: "Thông tin trạm dừng",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (stop == null) {
                Text(
                    text = "Chưa tải được thông tin chi tiết trạm dừng.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                InfoRow(icon = Icons.Default.Place, label = "Địa chỉ", value = stop.fullAddress.ifBlank { "--" })
                InfoRow(icon = Icons.Default.Info, label = "Mã trạm", value = "${stop.code} (${stop.stopType})")
                InfoRow(
                    icon = Icons.Default.Accessible,
                    label = "Hỗ trợ người khuyết tật",
                    value = if (stop.supportDisability) "Có hỗ trợ" else "Không có thông tin hỗ trợ"
                )
                if (stop.routes.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.borderSubtle)
                    Text(
                        text = "Các tuyến đi qua (${stop.routes.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm),
                        verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
                    ) {
                        stop.routes.forEach { routeNo ->
                            RouteBadge(routeNo = routeNo)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingMd)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(TransitDimens.IconMd)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

/**
 * MultiGo-inspired Arrival Alert & License Plate Picker sheet:
 * lets riders choose a route serving this stop, either watch ANY arriving bus on the route
 * or pick a specific live license plate (e.g., 50E-216.01), and set the lead-time threshold.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StopWatchPickerSheet(
    stopName: String,
    predictions: List<Prediction>,
    initialRouteId: Int?,
    isLoading: Boolean,
    onDismiss: () -> Unit,
    onConfirmWatch: (prediction: Prediction, targetPlate: String?, leadMinutes: Int) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedRouteId by remember(predictions, initialRouteId) {
        mutableStateOf(initialRouteId ?: predictions.firstOrNull()?.routeId)
    }
    var selectedPlate by remember(selectedRouteId) { mutableStateOf<String?>(null) }
    var leadMinutes by rememberSaveable { mutableIntStateOf(5) }
    val selectedPrediction = predictions.firstOrNull { it.routeId == selectedRouteId } ?: predictions.firstOrNull()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = BottomSheetShape,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = TransitDimens.SpacingBase)
                .padding(bottom = TransitDimens.SpacingXl),
            verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingMd)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(TransitDimens.Spacing2xs)) {
                Text(
                    text = "Thông báo khi xe đến trạm",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stopName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            when {
                isLoading -> {
                    LoadingState(message = "Đang tải danh sách xe sắp đến trạm...")
                }
                selectedPrediction == null -> {
                    EmptyState(
                        title = "Chưa có xe trực tiếp",
                        message = "Chưa có tuyến hoặc biển số xe đang phát tín hiệu tới trạm này. Thử làm mới lại sau ít giây."
                    )
                }
                else -> {
                    if (predictions.size > 1) {
                        Text(
                            text = "Chọn tuyến",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
                        ) {
                            predictions.forEach { pred ->
                                TransitFilterChip(
                                    text = "Tuyến ${pred.routeNo}",
                                    selected = pred.routeId == selectedPrediction.routeId,
                                    onClick = { selectedRouteId = pred.routeId }
                                )
                            }
                        }
                    }

                    // Mode 1: Any bus on route
                    Surface(
                        onClick = { selectedPlate = null },
                        shape = RoundedCornerShape(TransitDimens.RadiusMd),
                        color = if (selectedPlate == null) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        border = BorderStroke(
                            TransitDimens.CardBorderWidth,
                            if (selectedPlate == null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.borderSubtle
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = TransitDimens.SpacingMd, vertical = TransitDimens.SpacingSm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selectedPlate == null,
                                onClick = { selectedPlate = null }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Tất cả xe tuyến ${selectedPrediction.routeNo}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Báo ngay khi xe gần nhất sắp đến trạm",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Mode 2: Pick specific license plate
                    if (selectedPrediction.vehicles.isNotEmpty()) {
                        Text(
                            text = "Hoặc chọn biển số xe muốn báo (${selectedPrediction.vehicles.size} xe)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height((selectedPrediction.vehicles.size.coerceAtMost(4) * 58).dp),
                            verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingXs)
                        ) {
                            items(selectedPrediction.vehicles, key = { it.plateNumber.ifBlank { it.hashCode().toString() } }) { vehicle ->
                                val isSelected = selectedPlate == vehicle.plateNumber && vehicle.plateNumber.isNotBlank()
                                val etaLabel = when {
                                    vehicle.etaSeconds <= 0 -> "--"
                                    vehicle.etaSeconds < 60 -> "< 1 phút"
                                    else -> "${vehicle.etaSeconds / 60} phút"
                                }
                                Surface(
                                    onClick = {
                                        if (vehicle.plateNumber.isNotBlank()) {
                                            selectedPlate = vehicle.plateNumber
                                        }
                                    },
                                    shape = RoundedCornerShape(TransitDimens.RadiusMd),
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerLow
                                    },
                                    border = BorderStroke(
                                        TransitDimens.CardBorderWidth,
                                        if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.borderSubtle
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = TransitDimens.SpacingSm, vertical = TransitDimens.SpacingXs),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(
                                            selected = isSelected,
                                            onClick = {
                                                if (vehicle.plateNumber.isNotBlank()) {
                                                    selectedPlate = vehicle.plateNumber
                                                }
                                            }
                                        )
                                        Text(
                                            text = vehicle.formattedPlate,
                                            style = MaterialTheme.typography.labelLarge.tabularNumbers(),
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = "${vehicle.formattedDistance} · $etaLabel",
                                            style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                                            color = if (vehicle.isGpsStale()) {
                                                MaterialTheme.colorScheme.warningText
                                            } else {
                                                MaterialTheme.colorScheme.liveAccentOnSurface
                                            },
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(end = TransitDimens.SpacingSm)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Lead-time selector
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
                    ) {
                        Text(
                            text = "Báo trước:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        listOf(2, 5, 10).forEach { min ->
                            TransitFilterChip(
                                text = "$min phút",
                                selected = leadMinutes == min,
                                onClick = { leadMinutes = min }
                            )
                        }
                    }

                    Button(
                        onClick = { onConfirmWatch(selectedPrediction, selectedPlate, leadMinutes) },
                        shape = PillShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(TransitDimens.ButtonHeightDefault)
                    ) {
                        Icon(
                            imageVector = Icons.Default.NotificationsActive,
                            contentDescription = null,
                            modifier = Modifier.size(TransitDimens.IconSm)
                        )
                        Spacer(modifier = Modifier.width(TransitDimens.SpacingSm))
                        Text(
                            text = if (!selectedPlate.isNullOrBlank()) {
                                "Bật thông báo xe $selectedPlate"
                            } else {
                                "Bật thông báo tuyến ${selectedPrediction.routeNo}"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
