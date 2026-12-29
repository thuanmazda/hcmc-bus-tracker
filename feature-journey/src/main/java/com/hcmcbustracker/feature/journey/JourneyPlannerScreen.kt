package com.hcmcbustracker.feature.journey

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.automirrored.filled.Accessible
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.hcmcbustracker.core.designsystem.component.ConfidenceBadge
import com.hcmcbustracker.core.designsystem.component.EmptyState
import com.hcmcbustracker.core.designsystem.component.ErrorState
import com.hcmcbustracker.core.designsystem.component.JourneyRouteChipData
import com.hcmcbustracker.core.designsystem.component.JourneySummaryStrip
import com.hcmcbustracker.core.designsystem.component.LivePulseDot
import com.hcmcbustracker.core.designsystem.component.LoadingState
import com.hcmcbustracker.core.designsystem.component.RouteBadge
import com.hcmcbustracker.core.designsystem.component.StudioScreenHeader
import com.hcmcbustracker.core.designsystem.component.TransitFilterChip
import com.hcmcbustracker.core.designsystem.component.TransitOutlinedButton
import com.hcmcbustracker.core.designsystem.component.TransitPrimaryButton
import com.hcmcbustracker.core.designsystem.theme.BlueSecondary
import com.hcmcbustracker.core.designsystem.theme.BottomSheetShape
import com.hcmcbustracker.core.designsystem.theme.CardShape
import com.hcmcbustracker.core.designsystem.theme.IndigoPrimary
import com.hcmcbustracker.core.designsystem.theme.PillShape
import com.hcmcbustracker.core.designsystem.theme.TransitDimens
import com.hcmcbustracker.core.designsystem.theme.borderSubtle
import com.hcmcbustracker.core.designsystem.theme.liveAccentOnSurface
import com.hcmcbustracker.core.designsystem.theme.liveContainer
import com.hcmcbustracker.core.designsystem.theme.tabularNumbers
import com.hcmcbustracker.core.model.BusStop
import com.hcmcbustracker.core.routing.model.EtaConfidence
import com.hcmcbustracker.core.routing.model.JourneyItinerary
import com.hcmcbustracker.core.routing.model.JourneyLocation
import com.hcmcbustracker.core.routing.model.JourneySortOption
import com.hcmcbustracker.core.routing.session.JourneyLocationSlot

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JourneyPlannerScreen(
    viewModel: JourneyPlannerViewModel,
    onOpenJourneyDetail: () -> Unit,
    onPickLocationOnMap: (JourneyLocationSlot) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val fusedLocationClient = remember(context) {
        LocationServices.getFusedLocationProviderClient(context)
    }

    var pendingGpsSlot by remember { mutableStateOf<JourneyLocationSlot?>(null) }

    val requestGpsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val slot = pendingGpsSlot
        pendingGpsSlot = null
        val granted = (grants[Manifest.permission.ACCESS_FINE_LOCATION] == true) ||
            (grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true)
        if (granted && slot != null) {
            fetchCurrentDevicePoint(
                context = context,
                client = fusedLocationClient,
                onSuccess = { lat, lng -> viewModel.setCurrentGpsLocation(slot, lat, lng) },
                onFailure = { viewModel.setGpsUnavailableNotice() }
            )
        } else if (slot != null) {
            viewModel.setGpsUnavailableNotice()
        }
    }

    val triggerGpsForSlot: (JourneyLocationSlot) -> Unit = { slot ->
        val hasFine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (hasFine || hasCoarse) {
            fetchCurrentDevicePoint(
                context = context,
                client = fusedLocationClient,
                onSuccess = { lat, lng -> viewModel.setCurrentGpsLocation(slot, lat, lng) },
                onFailure = { viewModel.setGpsUnavailableNotice() }
            )
        } else {
            pendingGpsSlot = slot
            requestGpsLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    Scaffold(
        topBar = {
            StudioScreenHeader(
                title = "Tìm lộ trình A → B",
                subtitle = "Chỉ đường từ địa chỉ cụ thể kèm giờ xe buýt trực tiếp"
            )
        },
        modifier = modifier
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(TransitDimens.SpacingBase),
            verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingMd)
        ) {
            // 1. A -> B Input Card
            item {
                OriginDestinationCard(
                    origin = state.origin,
                    destination = state.destination,
                    isSearching = state.isSearching,
                    isGraphLoading = state.isGraphLoading,
                    onPickOrigin = { viewModel.openLocationPicker(JourneyLocationSlot.ORIGIN) },
                    onPickDestination = { viewModel.openLocationPicker(JourneyLocationSlot.DESTINATION) },
                    onUseGpsOrigin = { triggerGpsForSlot(JourneyLocationSlot.ORIGIN) },
                    onSwap = viewModel::swapLocations,
                    onClearOrigin = { viewModel.clearSlot(JourneyLocationSlot.ORIGIN) },
                    onClearDestination = { viewModel.clearSlot(JourneyLocationSlot.DESTINATION) },
                    onSearchClick = { viewModel.searchJourneys() }
                )
            }

            // Optional GPS / informational banner
            state.noticeBanner?.let { notice ->
                item {
                    Surface(
                        shape = CardShape,
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(TransitDimens.SpacingMd),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(TransitDimens.IconMd)
                            )
                            Spacer(modifier = Modifier.width(TransitDimens.SpacingSm))
                            Text(
                                text = notice,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = viewModel::dismissNoticeBanner,
                                modifier = Modifier.size(TransitDimens.MinTouchTargetSize)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Clear,
                                    contentDescription = "Đóng thông báo",
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                        }
                    }
                }
            }

            // 2. Sort & Transfer / Accessibility Filter Controls
            if (state.origin != null || state.destination != null) {
                item {
                    JourneyFilterControls(
                        sortBy = state.sortBy,
                        maxTransfers = state.maxTransfers,
                        requireAccessibleStops = state.requireAccessibleStops,
                        onSelectSort = viewModel::selectSortOption,
                        onSelectMaxTransfers = viewModel::selectMaxTransfers,
                        onToggleAccessible = viewModel::toggleAccessibleStopsOnly
                    )
                }
            }

            // 3. Body Content: Loading, Error, Onboarding, or Itineraries
            when {
                state.isSearching -> {
                    item {
                        LoadingState(message = "Đang tìm lộ trình tối ưu...")
                    }
                }

                state.errorMessage != null -> {
                    item {
                        ErrorState(
                            message = state.errorMessage.orEmpty(),
                            onRetry = { viewModel.searchJourneys() }
                        )
                    }
                }

                state.searchResult == null -> {
                    item {
                        PlannerOnboardingSection(
                            originMissing = state.origin == null,
                            quickLandmarks = state.quickLandmarkStops,
                            onUseGpsForOrigin = { triggerGpsForSlot(JourneyLocationSlot.ORIGIN) },
                            onLandmarkSelected = { stop ->
                                val loc = JourneyLocation.BusStopLocation(
                                    stopId = stop.id,
                                    stopName = stop.name,
                                    lat = stop.lat,
                                    lng = stop.lng
                                )
                                if (state.origin == null) {
                                    viewModel.setOrigin(loc)
                                } else {
                                    viewModel.setDestination(loc)
                                }
                            }
                        )
                    }
                }

                else -> {
                    val result = state.searchResult!!

                    // Honest Count & Live Enrichment Header
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingXs)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val countText = if (result.totalFeasibleFound > result.itineraries.size) {
                                    "Hiển thị ${result.itineraries.size} / ${result.totalFeasibleFound} lộ trình khả thi"
                                } else {
                                    "Tìm thấy ${result.itineraries.size} lộ trình khả thi"
                                }
                                Text(
                                    text = countText,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${result.searchDurationMs} ms",
                                    style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            if (state.isEnrichingLive) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
                                ) {
                                    LinearProgressIndicator(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(3.dp)
                                            .clip(RoundedCornerShape(2.dp)),
                                        color = IndigoPrimary
                                    )
                                    Text(
                                        text = "Đang kiểm tra xe trực tiếp...",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }

                            result.notices.forEach { notice ->
                                Text(
                                    text = notice,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (result.itineraries.isEmpty()) {
                        item {
                            EmptyState(
                                title = "Chưa tìm thấy lộ trình phù hợp",
                                message = "Thử nới lỏng giới hạn đổi tuyến hoặc chọn trạm gần điểm đi/điểm đến hơn.",
                                actionLabel = if (state.maxTransfers < 2 || state.requireAccessibleStops) {
                                    "Mở rộng tìm kiếm"
                                } else null,
                                onActionClick = if (state.maxTransfers < 2 || state.requireAccessibleStops) {
                                    { viewModel.resetFiltersAndSearch() }
                                } else null
                            )
                        }
                    } else {
                        items(
                            items = result.itineraries,
                            key = { it.id }
                        ) { itinerary ->
                            JourneyItineraryCard(
                                itinerary = itinerary,
                                onClick = {
                                    viewModel.selectItinerary(itinerary)
                                    onOpenJourneyDetail()
                                }
                            )
                        }

                        if (result.hasMoreAlternatives) {
                            item {
                                TransitOutlinedButton(
                                    text = "Xem thêm lộ trình thay thế",
                                    icon = Icons.AutoMirrored.Filled.AltRoute,
                                    onClick = viewModel::loadMoreResults,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Location Picker Sheet (Stop Search + Address Search + GPS + Map Picker)
    val pickerSlot = state.activePickerSlot
    if (pickerSlot != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = viewModel::closeLocationPicker,
            sheetState = sheetState,
            shape = BottomSheetShape,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            LocationPickerSheetContent(
                slot = pickerSlot,
                query = state.pickerQuery,
                isSearching = state.isSearchingSuggestions,
                stops = state.stopSuggestions,
                addresses = state.addressSuggestions,
                placePredictions = state.placePredictions,
                showPoweredByGoogle = state.showPoweredByGoogle,
                fallbackNotice = state.addressFallbackNotice,
                onQueryChange = viewModel::onPickerQueryChanged,
                onUseGps = { triggerGpsForSlot(pickerSlot) },
                onPickOnMap = {
                    viewModel.closeLocationPicker()
                    onPickLocationOnMap(pickerSlot)
                },
                onSelectStop = { stop ->
                    val loc = JourneyLocation.BusStopLocation(
                        stopId = stop.id,
                        stopName = stop.name,
                        lat = stop.lat,
                        lng = stop.lng
                    )
                    if (pickerSlot == JourneyLocationSlot.ORIGIN) {
                        viewModel.setOrigin(loc)
                    } else {
                        viewModel.setDestination(loc)
                    }
                },
                onSelectAddress = { addressPoint ->
                    if (pickerSlot == JourneyLocationSlot.ORIGIN) {
                        viewModel.setOrigin(addressPoint)
                    } else {
                        viewModel.setDestination(addressPoint)
                    }
                },
                onSelectPlacePrediction = viewModel::onPlacePredictionSelected
            )
        }
    }
}

@Composable
private fun OriginDestinationCard(
    origin: JourneyLocation?,
    destination: JourneyLocation?,
    isSearching: Boolean,
    isGraphLoading: Boolean,
    onPickOrigin: () -> Unit,
    onPickDestination: () -> Unit,
    onUseGpsOrigin: () -> Unit,
    onSwap: () -> Unit,
    onClearOrigin: () -> Unit,
    onClearDestination: () -> Unit,
    onSearchClick: () -> Unit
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
            verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingMd)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Visual Origin -> Destination Connector Dots
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.width(24.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(IndigoPrimary)
                    )
                    Canvas(
                        modifier = Modifier
                            .width(2.dp)
                            .height(34.dp)
                    ) {
                        drawLine(
                            color = Color.Gray.copy(alpha = 0.5f),
                            start = Offset(size.width / 2f, 2f),
                            end = Offset(size.width / 2f, size.height - 2f),
                            strokeWidth = 2.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.LocationOn,
                        contentDescription = null,
                        tint = BlueSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Spacer(modifier = Modifier.width(TransitDimens.SpacingSm))

                // Origin & Destination Fields
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
                ) {
                    LocationSlotField(
                        label = "Điểm đi (A)",
                        value = origin?.displayName,
                        subtitle = (origin as? JourneyLocation.AddressPoint)?.address?.takeIf {
                            it.isNotBlank() && !it.equals(origin.name, ignoreCase = true)
                        },
                        placeholder = "Nhập địa chỉ cụ thể, trạm hoặc GPS...",
                        onClick = onPickOrigin,
                        trailingAction = {
                            if (origin != null) {
                                IconButton(
                                    onClick = onClearOrigin,
                                    modifier = Modifier.size(TransitDimens.MinTouchTargetSize)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Clear,
                                        contentDescription = "Xóa điểm đi",
                                        modifier = Modifier.size(TransitDimens.IconSm)
                                    )
                                }
                            } else {
                                IconButton(
                                    onClick = onUseGpsOrigin,
                                    modifier = Modifier.size(TransitDimens.MinTouchTargetSize)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.MyLocation,
                                        contentDescription = "Dùng vị trí hiện tại",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(TransitDimens.IconMd)
                                    )
                                }
                            }
                        }
                    )

                    LocationSlotField(
                        label = "Điểm đến (B)",
                        value = destination?.displayName,
                        subtitle = (destination as? JourneyLocation.AddressPoint)?.address?.takeIf {
                            it.isNotBlank() && !it.equals(destination.name, ignoreCase = true)
                        },
                        placeholder = "Nhập số nhà, tên đường, địa điểm hoặc trạm...",
                        onClick = onPickDestination,
                        trailingAction = {
                            if (destination != null) {
                                IconButton(
                                    onClick = onClearDestination,
                                    modifier = Modifier.size(TransitDimens.MinTouchTargetSize)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Clear,
                                        contentDescription = "Xóa điểm đến",
                                        modifier = Modifier.size(TransitDimens.IconSm)
                                    )
                                }
                            }
                        }
                    )
                }

                // Swap A <-> B button
                IconButton(
                    onClick = onSwap,
                    enabled = origin != null || destination != null,
                    modifier = Modifier.size(TransitDimens.MinTouchTargetSize)
                ) {
                    Icon(
                        imageVector = Icons.Default.SwapVert,
                        contentDescription = "Đổi điểm đi và điểm đến",
                        tint = if (origin != null || destination != null) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                        }
                    )
                }
            }

            TransitPrimaryButton(
                text = when {
                    isGraphLoading -> "Đang chuẩn bị dữ liệu tuyến..."
                    isSearching -> "Đang tìm lộ trình..."
                    else -> "Tìm lộ trình xe buýt"
                },
                icon = Icons.Default.Search,
                onClick = onSearchClick,
                enabled = origin != null && destination != null && !isGraphLoading,
                isLoading = isSearching,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun LocationSlotField(
    label: String,
    value: String?,
    placeholder: String,
    onClick: () -> Unit,
    trailingAction: @Composable () -> Unit,
    subtitle: String? = null
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(TransitDimens.RadiusMd),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(TransitDimens.CardBorderWidth, MaterialTheme.colorScheme.borderSubtle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = TransitDimens.SpacingMd, end = TransitDimens.SpacingXs, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = value ?: placeholder,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = if (value != null) FontWeight.SemiBold else FontWeight.Normal
                    ),
                    color = if (value != null) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            trailingAction()
        }
    }
}

@Composable
private fun JourneyFilterControls(
    sortBy: JourneySortOption,
    maxTransfers: Int,
    requireAccessibleStops: Boolean,
    onSelectSort: (JourneySortOption) -> Unit,
    onSelectMaxTransfers: (Int) -> Unit,
    onToggleAccessible: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
        ) {
            JourneySortOption.entries.forEach { option ->
                TransitFilterChip(
                    text = option.labelVi,
                    selected = sortBy == option,
                    onClick = { onSelectSort(option) }
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = maxTransfers == 2,
                onClick = { onSelectMaxTransfers(2) },
                label = { Text("Tối đa 2 đổi tuyến") }
            )
            FilterChip(
                selected = maxTransfers == 0,
                onClick = { onSelectMaxTransfers(if (maxTransfers == 0) 2 else 0) },
                label = { Text("Chỉ đi thẳng") }
            )
            FilterChip(
                selected = maxTransfers == 1,
                onClick = { onSelectMaxTransfers(if (maxTransfers == 1) 2 else 1) },
                label = { Text("Tối đa 1 đổi tuyến") }
            )
            FilterChip(
                selected = requireAccessibleStops,
                onClick = onToggleAccessible,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Accessible,
                        contentDescription = null,
                        modifier = Modifier.size(TransitDimens.IconXs)
                    )
                },
                label = { Text("Trạm tiếp cận") }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlannerOnboardingSection(
    originMissing: Boolean,
    quickLandmarks: List<BusStop>,
    onUseGpsForOrigin: () -> Unit,
    onLandmarkSelected: (BusStop) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = CardShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(TransitDimens.CardBorderWidth, MaterialTheme.colorScheme.borderSubtle)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(TransitDimens.SpacingBase),
            verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingMd)
        ) {
            Text(
                text = "Bắt đầu hành trình thông minh",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Chọn điểm đi và điểm đến bằng tên trạm dừng, địa chỉ TP.HCM, GPS hiện tại hoặc chạm trực tiếp trên bản đồ.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (originMissing) {
                TransitOutlinedButton(
                    text = "Lấy vị trí hiện tại làm Điểm đi (A)",
                    icon = Icons.Default.MyLocation,
                    onClick = onUseGpsForOrigin,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (quickLandmarks.isNotEmpty()) {
                Text(
                    text = if (originMissing) "Hoặc chọn nhanh điểm đi:" else "Gợi ý điểm đến phổ biến:",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm),
                    verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingXs)
                ) {
                    quickLandmarks.forEach { stop ->
                        AssistChip(
                            onClick = { onLandmarkSelected(stop) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Place,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(TransitDimens.IconSm)
                                )
                            },
                            label = {
                                Text(
                                    text = stop.name,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun JourneyItineraryCard(
    itinerary: JourneyItinerary,
    onClick: () -> Unit
) {
    val busLegs = itinerary.busLegs
    val routeChips = busLegs.map { leg ->
        JourneyRouteChipData(
            routeNo = leg.routeNo,
            colorHex = leg.routeColorHex
        )
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = CardShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(TransitDimens.CardBorderWidth, MaterialTheme.colorScheme.borderSubtle),
        elevation = CardDefaults.cardElevation(
            defaultElevation = TransitDimens.ElevationLow,
            pressedElevation = TransitDimens.ElevationMedium
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(TransitDimens.SpacingBase),
            verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
        ) {
            // Top Row: Route Badges + Transfers + Walk vs Total Duration
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                JourneySummaryStrip(
                    routes = routeChips,
                    transferCount = itinerary.transferCount,
                    walkDistanceMeters = itinerary.totalWalkDistanceMeters,
                    modifier = Modifier.weight(1f)
                )

                Spacer(modifier = Modifier.width(TransitDimens.SpacingSm))

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = formatDurationVi(itinerary.totalDurationSeconds),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold).tabularNumbers(),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "${formatClockTime(itinerary.departureTimeMillis)} → ${formatClockTime(itinerary.arrivalTimeMillis)}",
                        style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            val firstBus = busLegs.firstOrNull()
            val firstWait = itinerary.waitLegs.firstOrNull()
            if (firstBus != null) {
                val isLiveBus = firstBus.confidence == EtaConfidence.LIVE_VEHICLE
                val waitSec = firstWait?.waitSeconds ?: itinerary.initialWaitSeconds
                Surface(
                    shape = RoundedCornerShape(TransitDimens.RadiusSm),
                    color = if (isLiveBus) {
                        MaterialTheme.colorScheme.liveContainer.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = TransitDimens.SpacingSm + 2.dp, vertical = TransitDimens.SpacingSm),
                        verticalArrangement = Arrangement.spacedBy(TransitDimens.Spacing2xs)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingXs)
                        ) {
                            if (isLiveBus) {
                                LivePulseDot(size = 6.dp, isLive = true)
                            } else {
                                Icon(
                                    imageVector = Icons.Default.DirectionsBus,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(TransitDimens.IconXs)
                                )
                            }
                            Text(
                                text = "Tuyến ${firstBus.routeNo} lúc ${formatClockTime(firstBus.departureTimeMillis)} (${formatMinutesCountdownVi(waitSec)}) · ${firstBus.boardingStopName}",
                                style = MaterialTheme.typography.labelMedium.tabularNumbers().copy(fontWeight = FontWeight.SemiBold),
                                color = if (isLiveBus) MaterialTheme.colorScheme.liveAccentOnSurface else MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        val nextTrips = firstBus.upcomingDepartures.drop(1)
                        if (nextTrips.isNotEmpty()) {
                            Text(
                                text = "Chuyến kế: " + nextTrips.joinToString(" · ") { dep ->
                                    formatClockTime(dep.departureTimeMillis)
                                },
                                style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Middle Row: Wait summary & Confidence Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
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
                    val waitSummary = if (itinerary.totalWaitSeconds > 0) {
                        "Chờ ${formatDurationVi(itinerary.totalWaitSeconds)} • Đi xe ${formatDurationVi(itinerary.totalBusRideSeconds)}"
                    } else {
                        "Đi xe ${formatDurationVi(itinerary.totalBusRideSeconds)}"
                    }
                    Text(
                        text = waitSummary,
                        style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                ConfidenceBadge(
                    label = itinerary.overallConfidence.labelVi,
                    level = itinerary.overallConfidence.toBadgeLevel()
                )
            }

            // Transfer Stops + Live Matched Plate (if observed)
            if (itinerary.transferStopNames.isNotEmpty()) {
                Text(
                    text = "Đổi tuyến tại: ${itinerary.transferStopNames.joinToString(" → ")}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            val firstMatchedBus = busLegs.firstOrNull { !it.matchedVehiclePlate.isNullOrBlank() }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (firstMatchedBus != null) {
                    val freshness = formatGpsFreshnessVi(firstMatchedBus.gpsAgeSeconds)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingXs),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.DirectionsBus,
                            contentDescription = null,
                            tint = IndigoPrimary,
                            modifier = Modifier.size(TransitDimens.IconXs)
                        )
                        Text(
                            text = buildString {
                                append("Xe ${firstMatchedBus.matchedVehiclePlate}")
                                if (!freshness.isNullOrBlank()) {
                                    append(" • $freshness")
                                }
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }
                Text(
                    text = "Chỉ đường từng bước →",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun LocationPickerSheetContent(
    slot: JourneyLocationSlot,
    query: String,
    isSearching: Boolean,
    stops: List<BusStop>,
    addresses: List<JourneyLocation.AddressPoint>,
    placePredictions: List<PlacePredictionItem>,
    showPoweredByGoogle: Boolean,
    fallbackNotice: String?,
    onQueryChange: (String) -> Unit,
    onUseGps: () -> Unit,
    onPickOnMap: () -> Unit,
    onSelectStop: (BusStop) -> Unit,
    onSelectAddress: (JourneyLocation.AddressPoint) -> Unit,
    onSelectPlacePrediction: (PlacePredictionItem) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = TransitDimens.SpacingBase)
            .padding(bottom = TransitDimens.SpacingXl),
        verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingMd)
    ) {
        Text(
            text = if (slot == JourneyLocationSlot.ORIGIN) "Chọn điểm đi (A)" else "Chọn điểm đến (B)",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface
        )

        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = RoundedCornerShape(TransitDimens.RadiusMd),
            placeholder = { Text("Số nhà, tên đường (vd: 268 Lý Thường Kiệt), tòa nhà, trạm...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Default.Clear, contentDescription = "Xóa từ khóa")
                    }
                }
            }
        )

        // Quick Actions: GPS + Map Picker
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
        ) {
            TransitOutlinedButton(
                text = "Vị trí hiện tại",
                icon = Icons.Default.MyLocation,
                onClick = onUseGps,
                modifier = Modifier.weight(1f)
            )
            TransitOutlinedButton(
                text = "Chọn bản đồ",
                icon = Icons.Default.Map,
                onClick = onPickOnMap,
                modifier = Modifier.weight(1f)
            )
        }

        if (isSearching) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .height(380.dp),
            verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingXs)
        ) {
            // Prioritize exact street addresses & POIs first when the user types an address query
            if (placePredictions.isNotEmpty()) {
                item {
                    Text(
                        text = if (showPoweredByGoogle) "Địa chỉ cụ thể (Google Maps)" else "Địa chỉ & Địa điểm cụ thể (${placePredictions.size})",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(vertical = TransitDimens.SpacingXs)
                    )
                }

                items(
                    items = placePredictions,
                    key = { "gp_${it.placeId}" }
                ) { prediction ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectPlacePrediction(prediction) },
                        shape = RoundedCornerShape(TransitDimens.RadiusMd),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(TransitDimens.CardBorderWidth, MaterialTheme.colorScheme.borderSubtle)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(TransitDimens.SpacingMd),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.LocationOn,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(TransitDimens.IconMd)
                            )
                            Spacer(modifier = Modifier.width(TransitDimens.SpacingSm))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = prediction.primaryText,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (prediction.secondaryText.isNotBlank()) {
                                    Text(
                                        text = prediction.secondaryText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(TransitDimens.SpacingXs))
                            Surface(
                                shape = PillShape,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                            ) {
                                Text(
                                    text = when (prediction.source) {
                                        PlaceSuggestionSource.GOOGLE_PLACES -> "Google"
                                        PlaceSuggestionSource.OSM_ADDRESS -> "Địa chỉ"
                                        PlaceSuggestionSource.ANDROID_GEOCODER -> "Thiết bị"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }

                if (showPoweredByGoogle) {
                    item {
                        Text(
                            text = "Powered by Google",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = TransitDimens.SpacingXs)
                        )
                    }
                }
            }

            if (addresses.isNotEmpty()) {
                item {
                    if (placePredictions.isNotEmpty()) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = TransitDimens.SpacingXs))
                    }
                    Text(
                        text = "Địa chỉ & Địa điểm cụ thể (${addresses.size})",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(vertical = TransitDimens.SpacingXs)
                    )
                }

                items(
                    items = addresses,
                    key = { "addr_${it.lat}_${it.lng}" }
                ) { addr ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectAddress(addr) },
                        shape = RoundedCornerShape(TransitDimens.RadiusMd),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(TransitDimens.CardBorderWidth, MaterialTheme.colorScheme.borderSubtle)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(TransitDimens.SpacingMd),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.LocationOn,
                                contentDescription = null,
                                tint = BlueSecondary,
                                modifier = Modifier.size(TransitDimens.IconMd)
                            )
                            Spacer(modifier = Modifier.width(TransitDimens.SpacingSm))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = addr.name,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = addr.address,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            if (!fallbackNotice.isNullOrBlank() && query.length >= 3 && placePredictions.isEmpty() && addresses.isEmpty()) {
                item {
                    Text(
                        text = fallbackNotice,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = TransitDimens.SpacingXs)
                    )
                }
            }

            if (stops.isNotEmpty()) {
                item {
                    if (placePredictions.isNotEmpty() || addresses.isNotEmpty()) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = TransitDimens.SpacingXs))
                    }
                    Text(
                        text = if (query.isBlank()) "Trạm trung chuyển gợi ý" else "Trạm xe buýt (${stops.size})",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = TransitDimens.SpacingXs)
                    )
                }

                items(
                    items = stops,
                    key = { "stop_${it.id}" }
                ) { stop ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectStop(stop) },
                        shape = RoundedCornerShape(TransitDimens.RadiusMd),
                        color = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(TransitDimens.SpacingMd),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Place,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(TransitDimens.IconMd)
                            )
                            Spacer(modifier = Modifier.width(TransitDimens.SpacingSm))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stop.name,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val subtitle = listOfNotNull(
                                    stop.code.takeIf { it.isNotBlank() },
                                    stop.fullAddress.takeIf { it.isNotBlank() }
                                ).joinToString(" • ")
                                if (subtitle.isNotBlank()) {
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (stop.routes.isNotEmpty()) {
                                Spacer(modifier = Modifier.width(TransitDimens.SpacingXs))
                                RouteBadge(routeNo = stop.routes.first())
                            }
                        }
                    }
                }
            }

            if (!isSearching && stops.isEmpty() && addresses.isEmpty() && placePredictions.isEmpty() && query.isNotBlank()) {
                item {
                    EmptyState(
                        title = "Không tìm thấy địa điểm",
                        message = "Thử nhập thêm tên đường hoặc quận (vd: \"268 Lý Thường Kiệt Q10\") hoặc bấm \"Chọn trên bản đồ\"."
                    )
                }
            }
        }
    }
}

@SuppressLint("MissingPermission")
private fun fetchCurrentDevicePoint(
    context: Context,
    client: FusedLocationProviderClient,
    onSuccess: (Double, Double) -> Unit,
    onFailure: () -> Unit
) {
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    val isEnabled = lm?.let {
        it.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
            it.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
    } ?: true
    if (!isEnabled) {
        onFailure()
        return
    }

    client.lastLocation
        .addOnSuccessListener { cached ->
            val nowMs = System.currentTimeMillis()
            if (cached != null && (nowMs - cached.time) in 0L..180_000L) {
                onSuccess(cached.latitude, cached.longitude)
            } else {
                client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
                    .addOnSuccessListener { fresh ->
                        if (fresh != null) onSuccess(fresh.latitude, fresh.longitude) else onFailure()
                    }
                    .addOnFailureListener { onFailure() }
            }
        }
        .addOnFailureListener { onFailure() }
}
