package com.hcmcbustracker.feature.map

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hcmcbustracker.core.designsystem.component.EmptyState
import com.hcmcbustracker.core.designsystem.component.RouteBadge
import com.hcmcbustracker.core.designsystem.component.StatusTag
import com.hcmcbustracker.core.designsystem.component.parseRouteColor
import com.hcmcbustracker.core.designsystem.theme.BottomSheetShape
import com.hcmcbustracker.core.designsystem.theme.BusSlot1Color
import com.hcmcbustracker.core.designsystem.theme.BusSlot2Color
import com.hcmcbustracker.core.designsystem.theme.CardShape
import com.hcmcbustracker.core.designsystem.theme.OrangeAccent
import com.hcmcbustracker.core.designsystem.theme.RedApproaching
import com.hcmcbustracker.core.designsystem.theme.StatusFresh
import com.hcmcbustracker.core.designsystem.theme.StatusStale
import com.hcmcbustracker.core.designsystem.theme.TransitDimens
import com.hcmcbustracker.core.designsystem.theme.borderSubtle
import com.hcmcbustracker.core.designsystem.theme.tabularNumbers
import com.hcmcbustracker.core.model.ActiveVehicleSummary
import com.hcmcbustracker.core.model.GpsLatencyCategory
import com.hcmcbustracker.core.model.LicensePlateNormalizer
import com.hcmcbustracker.core.model.Route
import kotlin.math.roundToInt

/**
 * Compact collapsible comparison panel for Dual Vehicle Tracking (Feature C, v1.2.0).
 * Strictly shows real telemetry (speed, GPS age, next stop, ETA or "--" when unknown).
 */
@Composable
fun DualVehicleComparisonSheet(
    dualState: DualVehicleTrackingState,
    onFocusSlot: (Int) -> Unit,
    onFocusBoth: () -> Unit,
    onPickForSlot: (Int) -> Unit,
    onRemoveSlot: (Int) -> Unit,
    onSwapSlots: () -> Unit,
    onToggleExpanded: () -> Unit,
    onCloseAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = CardShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(TransitDimens.CardBorderWidth, MaterialTheme.colorScheme.borderSubtle),
        elevation = CardDefaults.cardElevation(defaultElevation = TransitDimens.ElevationFloating)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = TransitDimens.SpacingMd, vertical = TransitDimens.SpacingSm),
            verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
        ) {
            // Top Controls Row: Title + Camera Focus Chips + Swap/Expand/Close
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingXs)
                ) {
                    Text(
                        text = "Theo dõi 2 xe (${dualState.trackedCount}/2)",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (dualState.isDualActive) {
                        IconButton(
                            onClick = onSwapSlots,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.SwapHoriz,
                                contentDescription = "Đổi vị trí Xe 1 và Xe 2",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = onToggleExpanded,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = if (dualState.isComparisonExpanded) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
                            contentDescription = if (dualState.isComparisonExpanded) "Thu gọn bảng so sánh" else "Mở rộng bảng so sánh",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onCloseAll,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Tắt theo dõi 2 xe",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Camera Focus Quick Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingXs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DualFocusChip(
                    label = "Xem Xe 1",
                    selected = dualState.cameraFocusMode == DualCameraFocusMode.FOCUS_SLOT_1,
                    enabled = dualState.slot1 != null,
                    accent = BusSlot1Color,
                    onClick = { onFocusSlot(1) }
                )
                DualFocusChip(
                    label = "Xem Xe 2",
                    selected = dualState.cameraFocusMode == DualCameraFocusMode.FOCUS_SLOT_2,
                    enabled = dualState.slot2 != null,
                    accent = BusSlot2Color,
                    onClick = { onFocusSlot(2) }
                )
                DualFocusChip(
                    label = "Hiện cả 2",
                    selected = dualState.cameraFocusMode == DualCameraFocusMode.SHOW_BOTH,
                    enabled = dualState.isDualActive,
                    accent = MaterialTheme.colorScheme.primary,
                    onClick = onFocusBoth
                )
            }

            // Side-by-Side Real Data Comparison Grid
            if (dualState.isComparisonExpanded) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
                ) {
                    DualSlotColumn(
                        slotIndex = 1,
                        tracked = dualState.slot1,
                        accent = BusSlot1Color,
                        onPick = { onPickForSlot(1) },
                        onFocus = { onFocusSlot(1) },
                        onRemove = { onRemoveSlot(1) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )

                    DualSlotColumn(
                        slotIndex = 2,
                        tracked = dualState.slot2,
                        accent = BusSlot2Color,
                        onPick = { onPickForSlot(2) },
                        onFocus = { onFocusSlot(2) },
                        onRemove = { onRemoveSlot(2) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            }
        }
    }
}

@Composable
private fun DualFocusChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        leadingIcon = {
            Icon(
                imageVector = Icons.Default.CenterFocusStrong,
                contentDescription = null,
                modifier = Modifier.size(14.dp)
            )
        },
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1
            )
        },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = accent.copy(alpha = 0.14f),
            selectedLabelColor = accent,
            selectedLeadingIconColor = accent
        ),
        shape = RoundedCornerShape(TransitDimens.RadiusPill)
    )
}

@Composable
private fun DualSlotColumn(
    slotIndex: Int,
    tracked: DualTrackedBus?,
    accent: Color,
    onPick: () -> Unit,
    onFocus: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(TransitDimens.RadiusMd),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, if (tracked != null) accent.copy(alpha = 0.45f) else MaterialTheme.colorScheme.borderSubtle)
    ) {
        if (tracked == null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .clickable(onClick = onPick)
                    .padding(TransitDimens.SpacingMd),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingXs)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Thêm Xe $slotIndex",
                            tint = accent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = if (slotIndex == 1) "Chọn Xe 1" else "Thêm Xe 2",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = accent
                    )
                }
            }
        } else {
            val v = tracked.vehicle
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onFocus)
                    .padding(TransitDimens.SpacingSm),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Header: Number pill + RouteBadge + Clear
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(accent),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = slotIndex.toString(),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                        }
                        if (v.routeNo.isNotBlank()) {
                            RouteBadge(
                                routeNo = v.routeNo,
                                backgroundColor = accent
                            )
                        }
                    }

                    IconButton(
                        onClick = onRemove,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Bỏ theo dõi Xe $slotIndex",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }

                Text(
                    text = v.plateNumber,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                val statusText = when (tracked.status) {
                    DualSlotStatus.LIVE -> "Trực tuyến"
                    DualSlotStatus.STALE -> "Trễ GPS"
                    DualSlotStatus.SIGNAL_LOST -> "Mất tín hiệu"
                    DualSlotStatus.LOADING -> "Đang cập nhật"
                }
                val statusColor = when (tracked.status) {
                    DualSlotStatus.LIVE -> StatusFresh
                    DualSlotStatus.STALE -> OrangeAccent
                    DualSlotStatus.SIGNAL_LOST -> RedApproaching
                    DualSlotStatus.LOADING -> StatusStale
                }
                val gpsAgeLabel = if (v.gpsAgeSeconds in 0..3600) "${v.gpsAgeSeconds}s" else "--"
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    StatusTag(text = statusText, color = statusColor)
                    Text(
                        text = gpsAgeLabel,
                        style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Speed & ETA
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Speed,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "${v.speedKmH.roundToInt()} km/h",
                            style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = formatMetricEta(v.etaToNextStopSeconds ?: v.etaSeconds),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold).tabularNumbers(),
                        color = accent
                    )
                }

                // Next Stop (strictly from real vehicle state, "--" if empty)
                val nextStopLabel = (v.nextStopName ?: v.stopName).ifBlank { "--" }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Place,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = nextStopLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                TextButton(
                    onClick = onPick,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text(
                        text = "Đổi xe",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = accent
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DualVehiclePickerSheet(
    targetSlot: Int,
    observedFleet: List<ActiveVehicleSummary>,
    allRoutes: List<Route>,
    pickerDiscovery: PickerRouteDiscoveryState?,
    otherSlotPlate: String?,
    onDiscoverRouteVehicles: (Route) -> Unit,
    onClearDiscovery: () -> Unit,
    onVehiclePicked: (ActiveVehicleSummary) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    val normalizedOther = remember(otherSlotPlate) {
        otherSlotPlate?.let { LicensePlateNormalizer.normalize(it) }.orEmpty()
    }

    val filteredFleet = remember(observedFleet, pickerDiscovery, query) {
        val merged = LinkedHashMap<String, ActiveVehicleSummary>()
        pickerDiscovery?.discoveredVehicles.orEmpty().forEach { merged[it.normalizedPlate] = it }
        observedFleet.forEach { merged.putIfAbsent(it.normalizedPlate, it) }

        val q = query.trim()
        val list = merged.values.toList()
        if (q.isBlank()) list.take(30)
        else list.filter {
            LicensePlateNormalizer.matches(it.plateNumber, q) ||
                it.routeNo.contains(q, ignoreCase = true) ||
                it.checkpointStopName.contains(q, ignoreCase = true)
        }
    }

    val matchingRoutes = remember(allRoutes, query) {
        val q = query.trim()
        if (q.isBlank()) allRoutes.take(12)
        else allRoutes.filter {
            it.routeNo.contains(q, ignoreCase = true) ||
                it.name.contains(q, ignoreCase = true)
        }.take(15)
    }

    ModalBottomSheet(
        onDismissRequest = {
            onClearDiscovery()
            onDismiss()
        },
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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
            ) {
                val badgeColor = if (targetSlot == 1) BusSlot1Color else BusSlot2Color
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(badgeColor),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = targetSlot.toString(),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White
                    )
                }
                Column {
                    Text(
                        text = "Chọn Xe $targetSlot để theo dõi",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Chọn xe đã ghi nhận hoặc tải xe trực tiếp từ tuyến bất kỳ",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(TransitDimens.RadiusMd),
                placeholder = { Text("Tìm biển số (51B...) hoặc số tuyến (01, 150)...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Default.Clear, contentDescription = "Xóa")
                        }
                    }
                }
            )

            if (pickerDiscovery?.isLoading == true) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            pickerDiscovery?.message?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(380.dp),
                verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingXs)
            ) {
                if (filteredFleet.isNotEmpty()) {
                    item {
                        Text(
                            text = "Xe đang hoạt động (${filteredFleet.size})",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    items(
                        items = filteredFleet,
                        key = { "fleet_${it.normalizedPlate}" }
                    ) { vehicle ->
                        val isAlreadyOtherSlot = normalizedOther.isNotBlank() &&
                            vehicle.normalizedPlate == normalizedOther
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !isAlreadyOtherSlot) {
                                    onClearDiscovery()
                                    onVehiclePicked(vehicle)
                                },
                            shape = RoundedCornerShape(TransitDimens.RadiusMd),
                            color = if (isAlreadyOtherSlot) {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(TransitDimens.SpacingMd),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    RouteBadge(routeNo = vehicle.routeNo.ifBlank { "?" })
                                    Column {
                                        Text(
                                            text = if (isAlreadyOtherSlot) {
                                                "${vehicle.formattedPlate} (Đang ở xe kia)"
                                            } else {
                                                vehicle.formattedPlate
                                            },
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "${vehicle.speedKmH.roundToInt()} km/h • ${vehicle.checkpointStopName}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                val freshness = when (vehicle.latencyCategory) {
                                    GpsLatencyCategory.FRESH -> "Mới"
                                    GpsLatencyCategory.SLIGHT_DELAY -> "Trễ nhẹ"
                                    GpsLatencyCategory.DELAYED -> "Trễ GPS"
                                    else -> "Cũ"
                                }
                                Text(
                                    text = freshness,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                if (matchingRoutes.isNotEmpty()) {
                    item {
                        HorizontalDivider(modifier = Modifier.padding(vertical = TransitDimens.SpacingXs))
                        Text(
                            text = "Tải danh sách xe trực tiếp theo tuyến",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    items(
                        items = matchingRoutes,
                        key = { "route_picker_${it.id}" }
                    ) { route ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onDiscoverRouteVehicles(route) },
                            shape = RoundedCornerShape(TransitDimens.RadiusMd),
                            color = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(TransitDimens.SpacingMd),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    RouteBadge(
                                        routeNo = route.routeNo,
                                        backgroundColor = parseRouteColor(route.color)
                                    )
                                    Text(
                                        text = route.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Default.DirectionsBus,
                                    contentDescription = "Tải xe tuyến ${route.routeNo}",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(TransitDimens.IconMd)
                                )
                            }
                        }
                    }
                }

                if (filteredFleet.isEmpty() && matchingRoutes.isEmpty()) {
                    item {
                        EmptyState(
                            title = "Không tìm thấy xe hoặc tuyến",
                            message = "Thử nhập số tuyến (vd: 01, 56, 150) để tải các xe đang chạy trực tiếp."
                        )
                    }
                }
            }
        }
    }
}
