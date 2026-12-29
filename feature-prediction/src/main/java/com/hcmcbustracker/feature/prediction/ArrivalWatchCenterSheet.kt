package com.hcmcbustracker.feature.prediction

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Snooze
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hcmcbustracker.core.designsystem.component.EmptyState
import com.hcmcbustracker.core.designsystem.component.LivePulseDot
import com.hcmcbustracker.core.designsystem.theme.BottomSheetShape
import com.hcmcbustracker.core.designsystem.theme.CardShape
import com.hcmcbustracker.core.designsystem.theme.TransitDimens
import com.hcmcbustracker.core.designsystem.theme.borderSubtle
import com.hcmcbustracker.core.designsystem.theme.liveAccent
import com.hcmcbustracker.core.designsystem.theme.liveAccentOnSurface
import com.hcmcbustracker.core.designsystem.theme.tabularNumbers
import com.hcmcbustracker.core.model.ActiveArrivalWatchCoordinator
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Layer 3 of in-app arrival notification UI: Watch Center modal sheet displaying all active
 * watches (up to 3), threshold controls, snooze/stop actions, and recent alert history.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArrivalWatchCenterSheet(
    onDismiss: () -> Unit,
    onOpenStop: (Int) -> Unit
) {
    val watches by ActiveArrivalWatchCoordinator.activeWatches.collectAsStateWithLifecycle()
    val history by ActiveArrivalWatchCoordinator.alertHistory.collectAsStateWithLifecycle()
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.NotificationsActive,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(TransitDimens.SpacingSm))
                    Text(
                        text = "Trung tâm canh xe (${watches.size}/${ActiveArrivalWatchCoordinator.MAX_CONCURRENT_WATCHES})",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (watches.isNotEmpty()) {
                    TextButton(onClick = { ActiveArrivalWatchCoordinator.stopAllWatches() }) {
                        Text("Dừng tất cả", color = MaterialTheme.colorScheme.error)
                    }
                }
            }

            if (watches.isEmpty()) {
                EmptyState(
                    title = "Chưa có phiên canh xe nào",
                    message = "Nhấn biểu tượng chuông tại trang Trạm dừng hoặc So sánh 2 tuyến để nhận cảnh báo ngay trong ứng dụng."
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
                ) {
                    items(watches, key = { it.watchId }) { watch ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = CardShape,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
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
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        LivePulseDot(isLive = watch.isLiveFresh)
                                        Spacer(modifier = Modifier.width(TransitDimens.SpacingSm))
                                        Text(
                                            text = if (!watch.secondaryRouteNo.isNullOrBlank()) {
                                                "Tuyến ${watch.routeNo} & ${watch.secondaryRouteNo} → ${watch.stopName}"
                                            } else {
                                                "Tuyến ${watch.routeNo} → ${watch.stopName}"
                                            },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    IconButton(
                                        onClick = { ActiveArrivalWatchCoordinator.stopWatch(watch.watchId) },
                                        modifier = Modifier.size(TransitDimens.SpacingXl)
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = "Xóa phiên canh")
                                    }
                                }
                                Text(
                                    text = watch.statusText,
                                    style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                                    color = if (watch.isLiveFresh) MaterialTheme.colorScheme.liveAccentOnSurface
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                LinearProgressIndicator(
                                    progress = { watch.progressFraction.coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp),
                                    color = if (watch.isLiveFresh) MaterialTheme.colorScheme.liveAccent else MaterialTheme.colorScheme.outline
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    listOf(2, 5, 10).forEach { min ->
                                        FilterChip(
                                            selected = watch.timeThresholdMinutes == min,
                                            onClick = {
                                                ActiveArrivalWatchCoordinator.updateWatchThresholds(
                                                    watch.watchId,
                                                    min,
                                                    watch.distanceThresholdMeters
                                                )
                                            },
                                            label = { Text("${min}p", style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                    Spacer(modifier = Modifier.weight(1f))
                                    OutlinedButton(onClick = {
                                        ActiveArrivalWatchCoordinator.snoozeWatch(watch.watchId, 2)
                                    }) {
                                        Icon(Icons.Default.Snooze, contentDescription = null, modifier = Modifier.size(TransitDimens.IconXs))
                                        Spacer(modifier = Modifier.width(TransitDimens.SpacingXs))
                                        Text("2p", style = MaterialTheme.typography.labelSmall)
                                    }
                                    TextButton(onClick = {
                                        onDismiss()
                                        onOpenStop(watch.stopId)
                                    }) {
                                        Text("Trạm", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (history.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.borderSubtle)
                Text(
                    text = "Cảnh báo gần đây",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                history.take(5).forEach { rec ->
                    val timeLabel = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(rec.timestampMillis))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Tuyến ${rec.routeNo} (${rec.plateNumber}) → ${rec.stopName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = timeLabel,
                            style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
