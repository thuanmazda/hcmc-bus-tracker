package com.hcmcbustracker.feature.journey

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.hcmcbustracker.core.designsystem.component.ConfidenceBadge
import com.hcmcbustracker.core.designsystem.component.EmptyState
import com.hcmcbustracker.core.designsystem.component.FloatingCircleIconButton
import com.hcmcbustracker.core.designsystem.component.LivePulseDot
import com.hcmcbustracker.core.designsystem.component.RouteBadge
import com.hcmcbustracker.core.designsystem.component.StatusTag
import com.hcmcbustracker.core.designsystem.component.StudioScreenHeader
import com.hcmcbustracker.core.designsystem.component.TimelineStepNode
import com.hcmcbustracker.core.designsystem.component.TransitGhostButton
import com.hcmcbustracker.core.designsystem.component.TransitPrimaryButton
import com.hcmcbustracker.core.designsystem.component.parseRouteColor
import com.hcmcbustracker.core.designsystem.theme.BlueSecondary
import com.hcmcbustracker.core.designsystem.theme.CardShape
import com.hcmcbustracker.core.designsystem.theme.IndigoPrimary
import com.hcmcbustracker.core.designsystem.theme.OrangeAccent
import com.hcmcbustracker.core.designsystem.theme.PillShape
import com.hcmcbustracker.core.designsystem.theme.RedApproaching
import com.hcmcbustracker.core.designsystem.theme.TextSecondaryLight
import com.hcmcbustracker.core.designsystem.theme.TransferComfortable
import com.hcmcbustracker.core.designsystem.theme.TransferMissed
import com.hcmcbustracker.core.designsystem.theme.TransferTight
import com.hcmcbustracker.core.designsystem.theme.TransitDimens
import com.hcmcbustracker.core.designsystem.theme.borderSubtle
import com.hcmcbustracker.core.designsystem.theme.liveAccentOnSurface
import com.hcmcbustracker.core.designsystem.theme.liveContainer
import com.hcmcbustracker.core.designsystem.theme.tabularNumbers
import com.hcmcbustracker.core.routing.eta.DynamicRecalculationAlert
import com.hcmcbustracker.core.routing.model.EtaConfidence
import com.hcmcbustracker.core.routing.model.JourneyItinerary
import com.hcmcbustracker.core.routing.model.JourneyLeg
import com.hcmcbustracker.core.routing.model.JourneyLocation
import com.hcmcbustracker.core.routing.model.TransferRisk
import com.hcmcbustracker.core.routing.model.UpcomingBusDeparture
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JourneyDetailScreen(
    viewModel: JourneyDetailViewModel,
    onBackClick: () -> Unit,
    onViewJourneyOnMap: () -> Unit,
    onStopClick: (Int) -> Unit,
    onRouteClick: (Int) -> Unit,
    onWatchStopClick: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsState()
    val session = state.session
    val lifecycleOwner = LocalLifecycleOwner.current

    // Lifecycle-gated periodic live refresh while user inspects this journey
    LaunchedEffect(lifecycleOwner, session?.selectedItinerary?.id) {
        if (session == null) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                viewModel.refreshLiveEta()
                delay(20_000L)
            }
        }
    }

    Scaffold(
        topBar = {
            val headerTitle = session?.selectedItinerary?.busRouteNos?.joinToString(" → ")
                ?.takeIf { it.isNotBlank() }
                ?.let { "Chi tiết lộ trình $it" } ?: "Chi tiết hành trình"
            val headerSubtitle = session?.let { "${it.origin.displayName} → ${it.destination.displayName}" }
            StudioScreenHeader(
                title = headerTitle,
                subtitle = headerSubtitle,
                onBackClick = onBackClick,
                trailing = {
                    if (session != null) {
                        if (state.isRefreshingLive) {
                            CircularProgressIndicator(
                                modifier = Modifier
                                    .padding(horizontal = TransitDimens.SpacingSm)
                                    .size(20.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            FloatingCircleIconButton(
                                icon = Icons.Default.Refresh,
                                contentDescription = "Cập nhật thời gian thực",
                                onClick = { viewModel.refreshLiveEta() },
                                size = 40.dp
                            )
                        }
                        FloatingCircleIconButton(
                            icon = Icons.Default.Map,
                            contentDescription = "Xem trên bản đồ",
                            onClick = onViewJourneyOnMap,
                            tint = MaterialTheme.colorScheme.primary,
                            size = 40.dp
                        )
                    }
                }
            )
        },
        bottomBar = {
            if (session != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(TransitDimens.CardBorderWidth, MaterialTheme.colorScheme.borderSubtle),
                    shadowElevation = TransitDimens.ElevationMedium
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(TransitDimens.SpacingBase)
                    ) {
                        TransitPrimaryButton(
                            text = "Xem chỉ đường chi tiết trên bản đồ",
                            icon = Icons.Default.Map,
                            onClick = onViewJourneyOnMap,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        },
        modifier = modifier
    ) { padding ->
        if (session == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                EmptyState(
                    title = "Chưa có hành trình đang chọn",
                    message = "Hãy chọn điểm đi và điểm đến để lập kế hoạch lộ trình xe buýt.",
                    actionLabel = "Quay lại",
                    onActionClick = onBackClick
                )
            }
            return@Scaffold
        }

        val itinerary = session.selectedItinerary
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(TransitDimens.SpacingBase),
            verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingMd)
        ) {
            // 1. Summary Breakdown Card (Google Maps-style departure cue + breakdown)
            item {
                JourneyBreakdownHeaderCard(
                    itinerary = itinerary,
                    origin = session.origin,
                    destination = session.destination,
                    lastEnrichedAtMillis = session.lastEnrichedAtMillis
                )
            }

            // 2. Alternative Itinerary Switcher
            if (session.alternatives.size > 1) {
                item {
                    AlternativeItinerariesStrip(
                        alternatives = session.alternatives,
                        selectedId = itinerary.id,
                        onSelect = viewModel::switchToAlternative
                    )
                }
            }

            // 3. Dynamic Delay / Missed Transfer Alert Card
            session.dynamicAlert?.let { alert ->
                item {
                    DynamicRecalculationBanner(
                        alert = alert,
                        onAcceptAlternative = viewModel::acceptSuggestedAlternative,
                        onDismiss = viewModel::dismissDynamicAlert
                    )
                }
            }

            // 4. Origin start marker node (Door-to-door start point)
            item {
                val originAddress = (session.origin as? JourneyLocation.AddressPoint)
                    ?.address
                    ?.takeIf { it.isNotBlank() && it != session.origin.displayName }
                TimelineStepNode(
                    dotColor = IndigoPrimary,
                    lineColor = TextSecondaryLight.copy(alpha = 0.55f),
                    isDashedLine = itinerary.legs.firstOrNull() is JourneyLeg.WalkLeg,
                    showTopLine = false,
                    showBottomLine = true,
                    icon = Icons.Default.MyLocation
                ) {
                    Text(
                        text = "Xuất phát: ${session.origin.displayName}",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (originAddress != null) {
                        Text(
                            text = originAddress,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "Khởi hành lúc ${formatClockTime(itinerary.departureTimeMillis)}",
                        style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // 5. Chronological Leg Timeline
            itemsIndexed(
                items = itinerary.legs,
                key = { idx, _ -> "${itinerary.id}_leg_$idx" }
            ) { index, leg ->
                val isHighlighted = index == session.highlightedLegIndex

                when (leg) {
                    is JourneyLeg.WalkLeg -> {
                        TimelineStepNode(
                            dotColor = TextSecondaryLight,
                            lineColor = TextSecondaryLight.copy(alpha = 0.6f),
                            isDashedLine = true,
                            showTopLine = true,
                            showBottomLine = true,
                            icon = Icons.AutoMirrored.Filled.DirectionsWalk
                        ) {
                            WalkLegTimelineCard(
                                leg = leg,
                                legIndex = index,
                                lastLegIndex = itinerary.legs.lastIndex,
                                isHighlighted = isHighlighted,
                                onClick = { viewModel.selectLeg(index) }
                            )
                        }
                    }

                    is JourneyLeg.WaitLeg -> {
                        val waitColor = when (leg.transferRisk) {
                            TransferRisk.MISSED_CONNECTION -> TransferMissed
                            TransferRisk.TIGHT -> TransferTight
                            else -> OrangeAccent
                        }
                        TimelineStepNode(
                            dotColor = waitColor,
                            lineColor = MaterialTheme.colorScheme.outlineVariant,
                            isDashedLine = false,
                            showTopLine = true,
                            showBottomLine = true,
                            icon = Icons.Default.Schedule
                        ) {
                            WaitLegTimelineCard(
                                leg = leg,
                                isHighlighted = isHighlighted,
                                onClick = { viewModel.selectLeg(index) },
                                onStopClick = { onStopClick(leg.atStopId) },
                                onWatchStopClick = { (onWatchStopClick ?: onStopClick).invoke(leg.atStopId) }
                            )
                        }
                    }

                    is JourneyLeg.BusLeg -> {
                        val routeColor = parseRouteColor(leg.routeColorHex)
                        TimelineStepNode(
                            dotColor = routeColor,
                            lineColor = routeColor,
                            isDashedLine = false,
                            showTopLine = true,
                            showBottomLine = true,
                            icon = Icons.Default.DirectionsBus
                        ) {
                            BusLegTimelineCard(
                                leg = leg,
                                routeColor = routeColor,
                                isHighlighted = isHighlighted,
                                isStopsExpanded = index in state.expandedBusLegIndices,
                                onClick = { viewModel.selectLeg(index) },
                                onToggleStops = { viewModel.toggleIntermediateStops(index) },
                                onRouteClick = { onRouteClick(leg.routeId) },
                                onStopClick = onStopClick
                            )
                        }
                    }
                }
            }

            // 6. Destination terminal marker row (Door-to-door exact address)
            item {
                val destAddress = (session.destination as? JourneyLocation.AddressPoint)
                    ?.address
                    ?.takeIf { it.isNotBlank() && it != session.destination.displayName }
                TimelineStepNode(
                    dotColor = BlueSecondary,
                    lineColor = TextSecondaryLight.copy(alpha = 0.5f),
                    isDashedLine = itinerary.legs.lastOrNull() is JourneyLeg.WalkLeg,
                    showTopLine = true,
                    showBottomLine = false,
                    icon = Icons.Default.LocationOn
                ) {
                    Text(
                        text = "Đến nơi: ${session.destination.displayName}",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (destAddress != null) {
                        Text(
                            text = destAddress,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "Dự kiến đến lúc ${formatClockTime(itinerary.arrivalTimeMillis)}",
                        style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun JourneyBreakdownHeaderCard(
    itinerary: JourneyItinerary,
    origin: JourneyLocation,
    destination: JourneyLocation,
    lastEnrichedAtMillis: Long
) {
    val walkTotalSec = itinerary.accessWalkSeconds + itinerary.totalTransferWalkSeconds + itinerary.egressWalkSeconds
    val waitTotalSec = itinerary.initialWaitSeconds + itinerary.totalTransferWaitSeconds
    val rideTotalSec = itinerary.totalBusRideSeconds
    val firstWait = itinerary.legs.filterIsInstance<JourneyLeg.WaitLeg>().firstOrNull()
    val firstBus = itinerary.legs.filterIsInstance<JourneyLeg.BusLeg>().firstOrNull()
    val isFirstBoardingLive = firstWait?.confidence == EtaConfidence.LIVE_VEHICLE ||
        firstBus?.confidence == EtaConfidence.LIVE_VEHICLE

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
            verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = formatDurationVi(itinerary.totalDurationSeconds),
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold).tabularNumbers(),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "${formatClockTime(itinerary.departureTimeMillis)} → ${formatClockTime(itinerary.arrivalTimeMillis)} • Cập nhật ${formatClockTime(lastEnrichedAtMillis)}",
                        style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                ConfidenceBadge(
                    label = itinerary.overallConfidence.labelVi,
                    level = itinerary.overallConfidence.toBadgeLevel()
                )
            }

            // Origin -> Destination exact address strip
            Text(
                text = "${origin.displayName} → ${destination.displayName}",
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            // Google Maps-style live departure cue banner
            if (firstBus != null) {
                val boardTimeText = formatClockTime(firstBus.departureTimeMillis)
                val waitCountdown = firstWait?.waitSeconds?.let { " (${formatMinutesCountdownVi(it)})" }.orEmpty()
                val cueText = "Khởi hành lúc ${formatClockTime(itinerary.departureTimeMillis)} để kịp tuyến ${firstBus.routeNo} lúc $boardTimeText$waitCountdown"
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(TransitDimens.RadiusSm),
                    color = if (isFirstBoardingLive) {
                        MaterialTheme.colorScheme.liveContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = TransitDimens.SpacingSm, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
                    ) {
                        if (isFirstBoardingLive) {
                            LivePulseDot()
                        } else {
                            Icon(
                                imageVector = Icons.Default.Schedule,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = cueText,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold).tabularNumbers(),
                            color = if (isFirstBoardingLive) {
                                MaterialTheme.colorScheme.liveAccentOnSurface
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
            ) {
                BreakdownStatPill(
                    label = "Đi bộ",
                    value = "${formatDurationShortVi(walkTotalSec)} (${formatDistanceVi(itinerary.totalWalkDistanceMeters)})",
                    modifier = Modifier.weight(1f)
                )
                BreakdownStatPill(
                    label = "Chờ xe",
                    value = formatDurationShortVi(waitTotalSec),
                    modifier = Modifier.weight(1f)
                )
                BreakdownStatPill(
                    label = "Trên xe",
                    value = formatDurationShortVi(rideTotalSec),
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun BreakdownStatPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(TransitDimens.RadiusSm),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(horizontal = TransitDimens.SpacingSm, vertical = 6.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold).tabularNumbers(),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AlternativeItinerariesStrip(
    alternatives: List<JourneyItinerary>,
    selectedId: String,
    onSelect: (JourneyItinerary) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
    ) {
        alternatives.forEach { alt ->
            val routeChain = alt.busRouteNos.joinToString(" → ")
            FilterChip(
                selected = alt.id == selectedId,
                onClick = { onSelect(alt) },
                label = {
                    Text(
                        text = "$routeChain • ${formatDurationShortVi(alt.totalDurationSeconds)}",
                        style = MaterialTheme.typography.labelMedium.tabularNumbers()
                    )
                }
            )
        }
    }
}

@Composable
private fun DynamicRecalculationBanner(
    alert: DynamicRecalculationAlert,
    onAcceptAlternative: () -> Unit,
    onDismiss: () -> Unit
) {
    val accent = if (alert.hasMissedOrTightTransfer) RedApproaching else OrangeAccent
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = CardShape,
        colors = CardDefaults.cardColors(containerColor = accent.copy(alpha = 0.08f)),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(TransitDimens.SpacingMd),
            verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingXs)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(TransitDimens.IconMd)
                )
                Spacer(modifier = Modifier.width(TransitDimens.SpacingSm))
                Text(
                    text = alert.reasonVi,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TransitGhostButton(
                    text = "Giữ nguyên",
                    onClick = onDismiss
                )
                alert.suggestedAlternative?.let { alt ->
                    Spacer(modifier = Modifier.width(TransitDimens.SpacingXs))
                    TransitPrimaryButton(
                        text = "Đổi sang ${alt.busRouteNos.joinToString("→")} (${formatDurationShortVi(alt.totalDurationSeconds)})",
                        onClick = onAcceptAlternative,
                        height = TransitDimens.ButtonHeightSmall
                    )
                }
            }
        }
    }
}

@Composable
private fun WalkLegTimelineCard(
    leg: JourneyLeg.WalkLeg,
    legIndex: Int,
    lastLegIndex: Int,
    isHighlighted: Boolean,
    onClick: () -> Unit
) {
    val walkRoleTitle = when {
        leg.isTransferWalk -> "Đi bộ chuyển tuyến"
        legIndex == 0 -> "Đi bộ ra trạm đón xe"
        legIndex == lastLegIndex -> "Đi bộ đến điểm đến"
        else -> "Đi bộ"
    }
    val directionHint = formatWalkingDirectionVi(leg.fromPoint, leg.toPoint)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = CardShape,
        colors = CardDefaults.cardColors(
            containerColor = if (isHighlighted) {
                MaterialTheme.colorScheme.surfaceContainerHigh
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(TransitDimens.CardBorderWidth, MaterialTheme.colorScheme.borderSubtle)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(TransitDimens.SpacingMd),
            verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingXs)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = walkRoleTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${formatDurationVi(leg.durationSeconds)} • ${formatDistanceVi(leg.distanceMeters)}",
                    style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = if (directionHint.isNotBlank()) {
                    "Đi bộ về $directionHint đến ${leg.toName}"
                } else {
                    "Đi bộ đến ${leg.toName}"
                },
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Từ: ${leg.fromName}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${formatClockTime(leg.startTimeMillis)} – ${formatClockTime(leg.endTimeMillis)} • Ước tính đường đi bộ",
                style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun WaitLegTimelineCard(
    leg: JourneyLeg.WaitLeg,
    isHighlighted: Boolean,
    onClick: () -> Unit,
    onStopClick: () -> Unit,
    onWatchStopClick: () -> Unit
) {
    val isLive = leg.confidence == EtaConfidence.LIVE_VEHICLE
    val boardingTimeMillis = leg.endTimeMillis ?: leg.waitSeconds?.let { leg.startTimeMillis + it * 1000L }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = CardShape,
        colors = CardDefaults.cardColors(
            containerColor = if (isHighlighted) {
                MaterialTheme.colorScheme.surfaceContainerHigh
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(TransitDimens.CardBorderWidth, MaterialTheme.colorScheme.borderSubtle)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(TransitDimens.SpacingMd),
            verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingXs)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm),
                    modifier = Modifier.weight(1f)
                ) {
                    RouteBadge(routeNo = leg.nextRouteNo)
                    Text(
                        text = if (boardingTimeMillis != null) {
                            if (leg.isInitialWait) {
                                "Đón xe lúc ${formatClockTime(boardingTimeMillis)}"
                            } else {
                                "Chuyển tuyến lúc ${formatClockTime(boardingTimeMillis)}"
                            }
                        } else {
                            if (leg.isInitialWait) "Chờ lên xe" else "Chờ chuyến tiếp"
                        },
                        style = MaterialTheme.typography.titleSmall.tabularNumbers(),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val waitLabel = leg.waitSeconds?.let { formatMinutesCountdownVi(it) } ?: "Chưa rõ"
                Text(
                    text = waitLabel,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold).tabularNumbers(),
                    color = if (isLive) {
                        MaterialTheme.colorScheme.liveAccentOnSurface
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Tại trạm: ${leg.atStopName}",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onStopClick)
                )
                Spacer(modifier = Modifier.width(TransitDimens.SpacingSm))
                Surface(
                    shape = PillShape,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.clickable(onClick = onWatchStopClick)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.NotificationsActive,
                            contentDescription = "Báo xe đến",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Báo xe đến",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingXs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ConfidenceBadge(
                    label = leg.confidence.labelVi,
                    level = leg.confidence.toBadgeLevel()
                )

                if (!leg.isInitialWait) {
                    val riskColor = when (leg.transferRisk) {
                        TransferRisk.COMFORTABLE -> TransferComfortable
                        TransferRisk.TIGHT -> TransferTight
                        TransferRisk.MISSED_CONNECTION -> TransferMissed
                        TransferRisk.UNKNOWN -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    StatusTag(text = leg.transferRisk.labelVi, color = riskColor)
                }
            }

            // Google Maps-style live upcoming departures at this boarding stop
            if (leg.upcomingDepartures.isNotEmpty()) {
                UpcomingDeparturesStrip(departures = leg.upcomingDepartures)
            }

            Text(
                text = leg.confidenceReason,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (!leg.matchedVehiclePlate.isNullOrBlank()) {
                val freshness = formatGpsFreshnessVi(leg.gpsAgeSeconds)
                Text(
                    text = buildString {
                        append("Xe đón dự kiến: ${leg.matchedVehiclePlate}")
                        if (!freshness.isNullOrBlank()) append(" • $freshness")
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = IndigoPrimary
                )
            }
        }
    }
}

@Composable
private fun UpcomingDeparturesStrip(
    departures: List<UpcomingBusDeparture>
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "Giờ xe sắp tới trạm:",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
        ) {
            departures.forEach { dep ->
                val depLive = dep.confidence == EtaConfidence.LIVE_VEHICLE
                Surface(
                    shape = RoundedCornerShape(TransitDimens.RadiusSm),
                    color = if (depLive) {
                        MaterialTheme.colorScheme.liveContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    border = BorderStroke(
                        TransitDimens.CardBorderWidth,
                        if (depLive) {
                            MaterialTheme.colorScheme.liveAccentOnSurface.copy(alpha = 0.35f)
                        } else {
                            MaterialTheme.colorScheme.borderSubtle
                        }
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (depLive) {
                                LivePulseDot()
                            }
                            Text(
                                text = formatClockTime(dep.departureTimeMillis),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold).tabularNumbers(),
                                color = if (depLive) {
                                    MaterialTheme.colorScheme.liveAccentOnSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                            Text(
                                text = formatMinutesCountdownVi(dep.waitSeconds),
                                style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        val subInfo = listOfNotNull(
                            dep.plateNumber?.takeIf { it.isNotBlank() },
                            dep.distanceMeters?.takeIf { it > 0.0 }?.let { formatDistanceVi(it) }
                        ).joinToString(" · ")
                        if (subInfo.isNotBlank()) {
                            Text(
                                text = subInfo,
                                style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BusLegTimelineCard(
    leg: JourneyLeg.BusLeg,
    routeColor: Color,
    isHighlighted: Boolean,
    isStopsExpanded: Boolean,
    onClick: () -> Unit,
    onToggleStops: () -> Unit,
    onRouteClick: () -> Unit,
    onStopClick: (Int) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = CardShape,
        colors = CardDefaults.cardColors(
            containerColor = if (isHighlighted) {
                MaterialTheme.colorScheme.surfaceContainerHigh
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(
            width = if (isHighlighted) 1.5.dp else TransitDimens.CardBorderWidth,
            color = if (isHighlighted) routeColor else MaterialTheme.colorScheme.borderSubtle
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
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm),
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onRouteClick)
                ) {
                    RouteBadge(routeNo = leg.routeNo, backgroundColor = routeColor)
                    Column {
                        Text(
                            text = leg.routeName,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (leg.variantShortName.isNotBlank()) {
                            Text(
                                text = leg.variantShortName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = formatDurationVi(leg.rideDurationSeconds),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold).tabularNumbers(),
                        color = routeColor
                    )
                    Text(
                        text = formatDistanceVi(leg.rideDistanceMeters),
                        style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                text = "Lên xe (${formatClockTime(leg.departureTimeMillis)}): ${leg.boardingStopName}",
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.clickable { onStopClick(leg.boardingStopId) }
            )

            Text(
                text = "Xuống xe (${formatClockTime(leg.arrivalTimeMillis)}): ${leg.alightingStopName}",
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.clickable { onStopClick(leg.alightingStopId) }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ConfidenceBadge(
                    label = leg.confidence.labelVi,
                    level = leg.confidence.toBadgeLevel()
                )
                if (!leg.matchedVehiclePlate.isNullOrBlank()) {
                    val freshness = formatGpsFreshnessVi(leg.gpsAgeSeconds)
                    Text(
                        text = listOfNotNull(leg.matchedVehiclePlate, freshness).joinToString(" • "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (leg.upcomingDepartures.size > 1) {
                val nextTimes = leg.upcomingDepartures.drop(1)
                    .joinToString(" · ") { formatClockTime(it.departureTimeMillis) }
                Text(
                    text = "Các chuyến kế tiếp: $nextTimes",
                    style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (leg.intermediateStops.isNotEmpty()) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onToggleStops)
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Đi qua ${leg.stopCount} trạm (${leg.intermediateStops.size} trạm chi tiết)",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Icon(
                        imageVector = if (isStopsExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }

                if (isStopsExpanded) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        leg.intermediateStops.forEach { stopEst ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onStopClick(stopEst.stopId) }
                                    .padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "• ${stopEst.stopName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(TransitDimens.SpacingSm))
                                Text(
                                    text = formatClockTime(stopEst.estimatedArrivalMillis),
                                    style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
