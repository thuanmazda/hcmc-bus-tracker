package com.hcmcbustracker.core.designsystem.component

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Snooze
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hcmcbustracker.core.designsystem.theme.CardShape
import com.hcmcbustracker.core.designsystem.theme.Indigo600
import com.hcmcbustracker.core.designsystem.theme.Indigo700
import com.hcmcbustracker.core.designsystem.theme.Indigo950
import com.hcmcbustracker.core.designsystem.theme.PillShape
import com.hcmcbustracker.core.designsystem.theme.RedApproaching
import com.hcmcbustracker.core.designsystem.theme.SmallCardShape
import com.hcmcbustracker.core.designsystem.theme.TransitDimens
import com.hcmcbustracker.core.designsystem.theme.borderSubtle
import com.hcmcbustracker.core.designsystem.theme.compareSideA
import com.hcmcbustracker.core.designsystem.theme.compareSideB
import com.hcmcbustracker.core.designsystem.theme.liveAccent
import com.hcmcbustracker.core.designsystem.theme.liveAccentOnSurface
import com.hcmcbustracker.core.designsystem.theme.liveContainer
import com.hcmcbustracker.core.designsystem.theme.neutralContainer
import com.hcmcbustracker.core.designsystem.theme.neutralText
import com.hcmcbustracker.core.designsystem.theme.tabularNumbers
import com.hcmcbustracker.core.designsystem.theme.warningAccent
import com.hcmcbustracker.core.designsystem.theme.warningContainer
import com.hcmcbustracker.core.designsystem.theme.warningText
import com.hcmcbustracker.core.model.ArrivalWatchState
import com.hcmcbustracker.core.model.InAppArrivalAlert
import com.hcmcbustracker.core.model.WatchAlertSeverity

/**
 * Animated breathing dot reserved EXCLUSIVELY for genuine LIVE / ACTIVE states.
 */
@Composable
fun LivePulseDot(
    modifier: Modifier = Modifier,
    size: Dp = TransitDimens.SpacingSm,
    isLive: Boolean = true
) {
    val dotColor = if (isLive) MaterialTheme.colorScheme.liveAccent else MaterialTheme.colorScheme.onSurfaceVariant
    if (!isLive) {
        Box(
            modifier = modifier
                .size(size)
                .clip(CircleShape)
                .background(dotColor.copy(alpha = 0.5f))
        )
        return
    }
    val transition = rememberInfiniteTransition(label = "live_pulse")
    val pulseScale by transition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.9f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_scale"
    )
    val pulseAlpha by transition.animateFloat(
        initialValue = 0.55f,
        targetValue = 0.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_alpha"
    )
    Box(modifier = modifier.size(size * 2), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(size)
                .scale(pulseScale)
                .alpha(pulseAlpha)
                .clip(CircleShape)
                .background(dotColor)
        )
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(dotColor)
        )
    }
}

/**
 * Saigon Transit Studio 2.0 hero search & commute shortcut card (replaces heavy embedded MapView on Home).
 */
@Composable
fun HeroCommuteCard(
    onSearchJourneyClick: () -> Unit,
    onQuickSearchClick: () -> Unit,
    homeLabel: String?,
    workLabel: String?,
    onHomeClick: () -> Unit,
    onWorkClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val gradient = Brush.linearGradient(
        colors = listOf(Indigo950, Indigo700)
    )
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = CardShape,
        elevation = CardDefaults.cardElevation(defaultElevation = TransitDimens.ElevationMedium),
        colors = CardDefaults.cardColors(containerColor = Indigo950)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(gradient)
                .padding(TransitDimens.SpacingBase),
            verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingMd)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Bạn muốn đi đâu?",
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(TransitDimens.Spacing2xs))
                    Text(
                        text = "Tìm theo địa chỉ Google Maps hoặc trạm xe buýt",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.78f)
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.14f),
                    modifier = Modifier.size(TransitDimens.Spacing3xl)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.DirectionsBus,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(TransitDimens.IconMd)
                        )
                    }
                }
            }

            // Primary action search bar surface
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(TransitDimens.SearchBarHeight)
                    .clickable(onClick = onSearchJourneyClick),
                shape = RoundedCornerShape(TransitDimens.RadiusMd),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = TransitDimens.ElevationLow
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = TransitDimens.SpacingMd),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(TransitDimens.IconMd)
                    )
                    Text(
                        text = "Nhập điểm đến, tòa nhà, hẻm...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(TransitDimens.IconSm)
                    )
                }
            }

            // Quick shortcut pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
            ) {
                HeroShortcutPill(
                    icon = Icons.Default.Home,
                    label = homeLabel?.takeIf { it.isNotBlank() } ?: "Nhà",
                    onClick = onHomeClick,
                    modifier = Modifier.weight(1f)
                )
                HeroShortcutPill(
                    icon = Icons.Default.Work,
                    label = workLabel?.takeIf { it.isNotBlank() } ?: "Cơ quan",
                    onClick = onWorkClick,
                    modifier = Modifier.weight(1f)
                )
                HeroShortcutPill(
                    icon = Icons.Default.Search,
                    label = "Tuyến/Biển số",
                    onClick = onQuickSearchClick,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun HeroShortcutPill(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = PillShape,
        color = Color.White.copy(alpha = 0.14f),
        border = BorderStroke(TransitDimens.CardBorderWidth, Color.White.copy(alpha = 0.22f))
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = TransitDimens.SpacingSm,
                vertical = TransitDimens.SpacingSm
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(TransitDimens.IconXs)
            )
            Spacer(modifier = Modifier.width(TransitDimens.SpacingXs))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Clean quick-action tile inspired by shadcn Card + Indigo Studio accents.
 */
@Composable
fun QuickActionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeText: String? = null
) {
    Card(
        modifier = modifier.clickable(onClick = onClick),
        shape = SmallCardShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(TransitDimens.CardBorderWidth, MaterialTheme.colorScheme.borderSubtle),
        elevation = CardDefaults.cardElevation(defaultElevation = TransitDimens.ElevationLow)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(TransitDimens.SpacingMd),
            verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(TransitDimens.RadiusSm),
                    color = accentColor.copy(alpha = 0.12f),
                    modifier = Modifier.size(TransitDimens.Spacing2xl)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(TransitDimens.IconSm)
                        )
                    }
                }
                if (!badgeText.isNullOrBlank()) {
                    Surface(
                        shape = PillShape,
                        color = accentColor.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = accentColor,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = TransitDimens.SpacingSm, vertical = TransitDimens.Spacing2xs)
                        )
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(TransitDimens.Spacing2xs)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Layer 1 of in-app arrival notification UI: persistent floating pill inside TransitNavigationShell.
 */
@Composable
fun GlobalLiveWatchPill(
    watch: ArrivalWatchState,
    totalActiveCount: Int,
    onClick: () -> Unit,
    onStopClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = TransitDimens.SpacingBase, vertical = TransitDimens.SpacingXs)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(TransitDimens.RadiusLg),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (watch.isLiveFresh) MaterialTheme.colorScheme.liveAccent.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.borderSubtle
        ),
        shadowElevation = TransitDimens.ElevationHigh
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = TransitDimens.SpacingMd, vertical = TransitDimens.SpacingSm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
            ) {
                LivePulseDot(isLive = watch.isLiveFresh, size = TransitDimens.SpacingSm)
                Column(modifier = Modifier.weight(1f)) {
                    val routeLabel = if (!watch.secondaryRouteNo.isNullOrBlank()) {
                        "Tuyến ${watch.routeNo} & ${watch.secondaryRouteNo}"
                    } else {
                        "Tuyến ${watch.currentRouteNo ?: watch.routeNo}"
                    }
                    val countSuffix = if (totalActiveCount > 1) " (+${totalActiveCount - 1})" else ""
                    Text(
                        text = "$routeLabel → ${watch.stopName}$countSuffix",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = watch.statusText,
                        style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                        color = if (watch.isLiveFresh) MaterialTheme.colorScheme.liveAccentOnSurface
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onStopClick,
                    modifier = Modifier.size(TransitDimens.Spacing2xl)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Dừng theo dõi trạm",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(TransitDimens.IconSm)
                    )
                }
            }
            LinearProgressIndicator(
                progress = { watch.progressFraction.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp),
                color = if (watch.isLiveFresh) MaterialTheme.colorScheme.liveAccent else MaterialTheme.colorScheme.outline,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
        }
    }
}

/**
 * Layer 2 of in-app arrival notification UI: MultiGo-inspired alert banner with curved accent
 * header, bus-to-stop progress track, honest telemetry metadata, and mute-while-tracking state.
 */
@Composable
fun InAppArrivalAlertBanner(
    alert: InAppArrivalAlert,
    onViewMapClick: () -> Unit,
    onSnoozeClick: () -> Unit,
    onBoardedDismissClick: () -> Unit,
    modifier: Modifier = Modifier,
    onDismissBannerClick: (() -> Unit)? = null,
    triggerRuleText: String? = null
) {
    val isUrgent = alert.severity == WatchAlertSeverity.AT_STOP || alert.severity == WatchAlertSeverity.ARRIVING
    val isLiveFresh = alert.gpsAgeSeconds in 0..180
    val headerBrush = if (isUrgent) {
        Brush.horizontalGradient(
            listOf(MaterialTheme.colorScheme.error, MaterialTheme.colorScheme.error.copy(alpha = 0.85f))
        )
    } else {
        Brush.horizontalGradient(listOf(Indigo950, Indigo700))
    }
    val accentColor = when {
        isUrgent -> MaterialTheme.colorScheme.error
        isLiveFresh -> MaterialTheme.colorScheme.liveAccentOnSurface
        else -> MaterialTheme.colorScheme.warningText
    }
    val trackAccent = when {
        isUrgent -> MaterialTheme.colorScheme.error
        isLiveFresh -> MaterialTheme.colorScheme.liveAccent
        else -> MaterialTheme.colorScheme.warningAccent
    }
    val etaLabel = when {
        alert.etaSeconds <= 15 -> "Đang tới"
        alert.etaSeconds < 60 -> "< 1 phút"
        else -> "${(alert.etaSeconds + 30) / 60} phút"
    }
    val distLabel = if (alert.distanceMeters >= 1000.0) {
        String.format("%.1f km", alert.distanceMeters / 1000.0)
    } else {
        "${alert.distanceMeters.toInt()} m"
    }
    // Honest progress over a 1500m approach window
    val approachProgress = if (alert.distanceMeters <= 0.0) {
        0.94f
    } else {
        (1f - (alert.distanceMeters / 1500.0).toFloat()).coerceIn(0.08f, 0.94f)
    }
    var isMuted by remember(alert.alertId) { mutableStateOf(!alert.playSound) }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = TransitDimens.SpacingBase, vertical = TransitDimens.SpacingSm),
        shape = CardShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.55f)),
        elevation = CardDefaults.cardElevation(defaultElevation = TransitDimens.ElevationFloating)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Top curved accent banner strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        brush = headerBrush,
                        shape = RoundedCornerShape(
                            bottomStart = TransitDimens.RadiusLg,
                            bottomEnd = TransitDimens.RadiusLg
                        )
                    )
                    .padding(horizontal = TransitDimens.SpacingBase, vertical = TransitDimens.SpacingMd),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingMd)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.White,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isMuted) Icons.Default.NotificationsOff else Icons.Default.NotificationsActive,
                                contentDescription = null,
                                tint = if (isUrgent) MaterialTheme.colorScheme.error else Indigo700,
                                modifier = Modifier.size(TransitDimens.IconMd)
                            )
                        }
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when (alert.severity) {
                            WatchAlertSeverity.AT_STOP -> "Xe ${alert.routeNo} đang tại trạm!"
                            WatchAlertSeverity.ARRIVING -> "Xe ${alert.routeNo} đang vào trạm!"
                            WatchAlertSeverity.APPROACHING -> "Xe ${alert.routeNo} sắp đến!"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = if (isLiveFresh) "Chuẩn bị đón xe • GPS ${alert.gpsAgeSeconds}s trước" else "Chuẩn bị đón xe",
                        style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                        color = Color.White.copy(alpha = 0.9f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(TransitDimens.SpacingBase),
                verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
                ) {
                    RouteBadge(routeNo = alert.routeNo)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Xe đến trong ",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = etaLabel,
                            style = MaterialTheme.typography.titleSmall.tabularNumbers(),
                            fontWeight = FontWeight.Bold,
                            color = accentColor
                        )
                    }
                }

                Text(
                    text = alert.stopName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                // Visual bus-to-stop progress track (solid behind bus, dashed ahead, bullseye stop)
                BusToStopProgressTrack(
                    progress = approachProgress,
                    accentColor = trackAccent
                )

                // Honest compact telemetry line (never fabricates user-to-stop distance)
                val gpsFreshText = if (isLiveFresh) "LIVE" else "GPS ${alert.gpsAgeSeconds}s"
                Text(
                    text = "$distLabel · ${alert.plateNumber} · $gpsFreshText",
                    style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (!triggerRuleText.isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingXs)
                    ) {
                        Icon(
                            imageVector = Icons.Default.NotificationsActive,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(TransitDimens.IconXs)
                        )
                        Text(
                            text = triggerRuleText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Action controls: view map, mute-while-tracking / snooze 2p, dismiss/boarded
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = {
                            isMuted = true
                            onSnoozeClick()
                        },
                        shape = PillShape,
                        color = if (isMuted) {
                            MaterialTheme.colorScheme.liveContainer
                        } else {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                        },
                        modifier = Modifier.weight(1.3f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = TransitDimens.SpacingMd, vertical = TransitDimens.SpacingSm),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = if (isMuted) Icons.Default.Check else Icons.Default.Snooze,
                                contentDescription = null,
                                tint = if (isMuted) MaterialTheme.colorScheme.liveAccentOnSurface else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(TransitDimens.IconXs)
                            )
                            Spacer(modifier = Modifier.width(TransitDimens.SpacingXs))
                            Text(
                                text = if (isMuted) "Đã tắt chuông, đang theo dõi" else "Tắt chuông (2p)",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isMuted) MaterialTheme.colorScheme.liveAccentOnSurface else MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onDismissBannerClick ?: onBoardedDismissClick,
                        shape = PillShape,
                        modifier = Modifier.weight(0.75f)
                    ) {
                        Text(
                            text = if (onDismissBannerClick != null) "Đóng" else "Đã lên",
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = onViewMapClick,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        shape = PillShape,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Xem bản đồ", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                    if (onDismissBannerClick != null) {
                        TextButton(onClick = onBoardedDismissClick) {
                            Text("Đã lên xe", style = MaterialTheme.typography.labelMedium, color = accentColor)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Dual-route color badge strip for Compare Routes & Dual-Route Live mode.
 */
@Composable
fun DualRouteBadgeStrip(
    routeANo: String,
    routeBNo: String,
    liveCountA: Int? = null,
    liveCountB: Int? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
    ) {
        Surface(shape = PillShape, color = MaterialTheme.colorScheme.compareSideA.copy(alpha = 0.14f)) {
            Text(
                text = if (liveCountA != null) "Tuyến $routeANo • $liveCountA xe" else "Tuyến $routeANo",
                style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                color = MaterialTheme.colorScheme.compareSideA,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = TransitDimens.SpacingSm, vertical = TransitDimens.SpacingXs)
            )
        }
        Text("vs", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Surface(shape = PillShape, color = MaterialTheme.colorScheme.compareSideB.copy(alpha = 0.14f)) {
            Text(
                text = if (liveCountB != null) "Tuyến $routeBNo • $liveCountB xe" else "Tuyến $routeBNo",
                style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                color = MaterialTheme.colorScheme.compareSideB,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = TransitDimens.SpacingSm, vertical = TransitDimens.SpacingXs)
            )
        }
    }
}

/**
 * Transparent resource-usage summary card shown inside Settings 2.0.
 */
@Composable
fun BackgroundQuotaCard(
    requestsLast24h: Int,
    hourlyBudgetLimit: Int,
    corridorSamples: Int,
    headwaySamples: Int,
    lastSeenVehicles: Int,
    onClearAnalytics: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = CardShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(TransitDimens.CardBorderWidth, MaterialTheme.colorScheme.borderSubtle)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(TransitDimens.SpacingBase),
            verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
        ) {
            Text(
                text = "Minh bạch dữ liệu tối ưu cục bộ",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Chỉ thu thập số liệu vận hành xe buýt công cộng EBMS (0 byte GPS người dùng).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MetricMiniColumn("Request nền 24h", "$requestsLast24h")
                MetricMiniColumn("Giới hạn/giờ", "≤ $hourlyBudgetLimit")
                MetricMiniColumn("Mẫu tốc độ", "$corridorSamples")
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MetricMiniColumn("Mẫu giãn cách", "$headwaySamples")
                MetricMiniColumn("Xe gần nhất", "$lastSeenVehicles")
                TextButton(onClick = onClearAnalytics) {
                    Text(
                        text = "Xóa dữ liệu học",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricMiniColumn(label: String, value: String) {
    Column {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.tabularNumbers(),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * Subtle amber caveat strip using semantic warning tokens (never green).
 */
@Composable
fun StudioNoticeBanner(
    text: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(TransitDimens.RadiusMd),
        color = MaterialTheme.colorScheme.warningContainer,
        border = BorderStroke(TransitDimens.CardBorderWidth, MaterialTheme.colorScheme.warningAccent.copy(alpha = 0.4f))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.warningText,
            modifier = Modifier.padding(TransitDimens.SpacingMd)
        )
    }
}

// =============================================================================================
// SAIGON TRANSIT 3.0 — MULTIGO-INSPIRED OUTDOOR-FIRST MOBILITY PRIMITIVES
// =============================================================================================

/**
 * Full-bleed curved Indigo gradient hero banner with decorative transit route arcs and an
 * overlapping floating capsule slot anchored across the bottom curve.
 */
@Composable
fun CurvedHeroHeader(
    headline: String,
    subtitle: String,
    topBarContent: @Composable RowScope.() -> Unit,
    floatingCapsule: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    applyStatusBarPadding: Boolean = false,
    chipsRow: (@Composable () -> Unit)? = null
) {
    val gradient = Brush.verticalGradient(
        colors = listOf(Indigo950, Indigo700, Indigo600)
    )
    Column(modifier = modifier.fillMaxWidth()) {
        Box(modifier = Modifier.fillMaxWidth()) {
            // Curved Indigo Hero Background
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 26.dp)
                    .clip(
                        RoundedCornerShape(
                            bottomStart = TransitDimens.Radius2xl,
                            bottomEnd = TransitDimens.Radius2xl
                        )
                    )
                    .background(gradient)
            ) {
                // Subtle decorative transit arc pattern (pure structural Indigo/White opacity — zero green)
                Canvas(modifier = Modifier.matchParentSize()) {
                    val w = size.width
                    val h = size.height
                    val linePaintColor = Color.White.copy(alpha = 0.08f)
                    val nodeColor = Color.White.copy(alpha = 0.14f)

                    val arc1 = Path().apply {
                        moveTo(-w * 0.05f, h * 0.85f)
                        cubicTo(w * 0.25f, h * 0.1f, w * 0.65f, h * 0.95f, w * 1.05f, h * 0.22f)
                    }
                    drawPath(arc1, color = linePaintColor, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))

                    val arc2 = Path().apply {
                        moveTo(w * 0.15f, -h * 0.1f)
                        cubicTo(w * 0.48f, h * 0.45f, w * 0.72f, h * 0.05f, w * 1.08f, h * 0.68f)
                    }
                    drawPath(arc2, color = Color.White.copy(alpha = 0.055f), style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))

                    drawCircle(color = nodeColor, radius = 5.dp.toPx(), center = Offset(w * 0.78f, h * 0.44f))
                    drawCircle(color = Color.White.copy(alpha = 0.07f), radius = 14.dp.toPx(), center = Offset(w * 0.78f, h * 0.44f))
                    drawCircle(color = nodeColor, radius = 3.5.dp.toPx(), center = Offset(w * 0.91f, h * 0.30f))
                    drawCircle(color = nodeColor, radius = 3.dp.toPx(), center = Offset(w * 0.14f, h * 0.52f))
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (applyStatusBarPadding) Modifier.statusBarsPadding() else Modifier)
                        .padding(
                            start = TransitDimens.SpacingBase,
                            end = TransitDimens.SpacingBase,
                            top = TransitDimens.SpacingBase,
                            bottom = TransitDimens.Spacing2xl + 10.dp
                        ),
                    verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingMd)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        content = topBarContent
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(TransitDimens.Spacing2xs)) {
                        Text(
                            text = headline,
                            style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.80f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (chipsRow != null) {
                        chipsRow()
                    }
                }
            }

            // Floating route-finder capsule straddling the curved bottom edge
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = TransitDimens.SpacingBase)
            ) {
                floatingCapsule()
            }
        }
    }
}

/**
 * Compact quick-mode squircle tile for the horizontal Transit Mode Strip on Home.
 */
@Composable
fun TransitModeTile(
    label: String,
    icon: ImageVector,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeDot: Boolean = false
) {
    Column(
        modifier = modifier
            .width(72.dp)
            .clip(RoundedCornerShape(TransitDimens.RadiusMd))
            .clickable(onClick = onClick)
            .padding(vertical = TransitDimens.SpacingXs),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingXs + 2.dp)
    ) {
        Box {
            Surface(
                shape = RoundedCornerShape(TransitDimens.RadiusLg),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(TransitDimens.CardBorderWidth, MaterialTheme.colorScheme.borderSubtle),
                shadowElevation = TransitDimens.ElevationLow,
                modifier = Modifier.size(52.dp)
            ) {
                Box(
                    modifier = Modifier.background(accentColor.copy(alpha = 0.08f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = accentColor,
                        modifier = Modifier.size(TransitDimens.IconLg - 2.dp)
                    )
                }
            }
            if (badgeDot) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .align(Alignment.TopEnd)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(1.5.dp)
                        .clip(CircleShape)
                        .background(RedApproaching)
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Signature outdoor-first bold tabular ETA countdown tile (Saigon Transit 3.0).
 * Strict semantic palette:
 * - Red error container: arriving now (< 1 min)
 * - Green liveContainer/liveAccentOnSurface: ONLY when [isLiveFresh] is true
 * - Amber warningContainer/warningText: stale or delayed GPS fix
 * - Neutral container: fallback / unavailable
 */
@Composable
fun MetroEtaTile(
    etaMinutes: Int,
    isApproaching: Boolean,
    modifier: Modifier = Modifier,
    isLiveFresh: Boolean = true,
    isStale: Boolean = false
) {
    val bgColor = when {
        isApproaching -> RedApproaching.copy(alpha = 0.14f)
        isStale -> MaterialTheme.colorScheme.warningContainer
        isLiveFresh -> MaterialTheme.colorScheme.liveContainer
        else -> MaterialTheme.colorScheme.neutralContainer
    }
    val fgColor = when {
        isApproaching -> RedApproaching
        isStale -> MaterialTheme.colorScheme.warningText
        isLiveFresh -> MaterialTheme.colorScheme.liveAccentOnSurface
        else -> MaterialTheme.colorScheme.neutralText
    }
    val borderColor = when {
        isApproaching -> RedApproaching.copy(alpha = 0.35f)
        isStale -> MaterialTheme.colorScheme.warningAccent.copy(alpha = 0.3f)
        isLiveFresh -> MaterialTheme.colorScheme.liveAccent.copy(alpha = 0.3f)
        else -> MaterialTheme.colorScheme.borderSubtle
    }

    Surface(
        modifier = modifier.defaultMinSize(minWidth = 64.dp),
        shape = RoundedCornerShape(TransitDimens.RadiusMd),
        color = bgColor,
        border = BorderStroke(TransitDimens.CardBorderWidth, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(
                horizontal = TransitDimens.SpacingSm + 2.dp,
                vertical = TransitDimens.SpacingXs + 2.dp
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (isApproaching) {
                Text(
                    text = "< 1",
                    style = MaterialTheme.typography.titleMedium.tabularNumbers(),
                    fontWeight = FontWeight.ExtraBold,
                    color = fgColor,
                    maxLines = 1
                )
                Text(
                    text = "Sắp tới",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = fgColor,
                    maxLines = 1
                )
            } else {
                Text(
                    text = "$etaMinutes",
                    style = MaterialTheme.typography.titleLarge.tabularNumbers(),
                    fontWeight = FontWeight.ExtraBold,
                    color = fgColor,
                    maxLines = 1
                )
                Text(
                    text = "phút",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = fgColor,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Cohesive rounded screen header shared across Saigon Transit 3.0 destinations.
 */
@Composable
fun StudioScreenHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    applyStatusBarPadding: Boolean = false,
    onBackClick: (() -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = TransitDimens.ElevationNone
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (applyStatusBarPadding) Modifier.statusBarsPadding() else Modifier)
                .padding(
                    horizontal = TransitDimens.SpacingBase,
                    vertical = TransitDimens.SpacingMd
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm + 2.dp)
        ) {
            if (onBackClick != null) {
                FloatingCircleIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Quay lại",
                    onClick = onBackClick,
                    size = 40.dp
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (trailing != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingXs),
                    content = trailing
                )
            }
        }
    }
}

/**
 * Crisp circular elevated icon button for Map overlays and rounded headers.
 */
@Composable
fun FloatingCircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    elevation: Dp = TransitDimens.ElevationLow
) {
    Surface(
        modifier = modifier
            .size(size)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = containerColor,
        border = BorderStroke(TransitDimens.CardBorderWidth, MaterialTheme.colorScheme.borderSubtle),
        shadowElevation = elevation
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(TransitDimens.IconMd)
            )
        }
    }
}

/**
 * Sleek pill segmented control replacing flat Material `TabRow`.
 */
@Composable
fun StudioSegmentedTabs(
    tabs: List<String>,
    selectedIndex: Int,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = PillShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(TransitDimens.CardBorderWidth, MaterialTheme.colorScheme.borderSubtle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            tabs.forEachIndexed { index, title ->
                val selected = index == selectedIndex
                val alpha by animateFloatAsState(
                    targetValue = if (selected) 1f else 0.78f,
                    label = "seg_tab_alpha"
                )
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onTabSelected(index) },
                    shape = PillShape,
                    color = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
                    shadowElevation = if (selected) TransitDimens.ElevationLow else TransitDimens.ElevationNone
                ) {
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 40.dp)
                            .padding(horizontal = TransitDimens.SpacingSm, vertical = TransitDimens.SpacingSm),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * Compact tonal metric tile for 2x2 stat grids (Vehicle Tracking, Route Detail, Live Compare).
 */
@Composable
fun MetricStatTile(
    label: String,
    value: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.primary
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(TransitDimens.RadiusMd),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(TransitDimens.CardBorderWidth, MaterialTheme.colorScheme.borderSubtle)
    ) {
        Row(
            modifier = Modifier.padding(TransitDimens.SpacingMd),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
        ) {
            Surface(
                shape = RoundedCornerShape(TransitDimens.RadiusSm),
                color = accentColor.copy(alpha = 0.12f),
                modifier = Modifier.size(34.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(TransitDimens.IconSm)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleSmall.tabularNumbers(),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
