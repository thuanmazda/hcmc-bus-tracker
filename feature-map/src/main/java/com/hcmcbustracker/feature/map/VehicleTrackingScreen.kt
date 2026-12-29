package com.hcmcbustracker.feature.map

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.LocationOff
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hcmcbustracker.core.designsystem.component.LivePulseDot
import com.hcmcbustracker.core.designsystem.component.MetricStatTile
import com.hcmcbustracker.core.designsystem.component.StudioNoticeBanner
import com.hcmcbustracker.core.designsystem.component.StudioScreenHeader
import com.hcmcbustracker.core.designsystem.theme.CardShape
import com.hcmcbustracker.core.designsystem.theme.PillShape
import com.hcmcbustracker.core.designsystem.theme.TransitDimens
import com.hcmcbustracker.core.designsystem.theme.borderSubtle
import com.hcmcbustracker.core.designsystem.theme.liveAccentOnSurface
import com.hcmcbustracker.core.designsystem.theme.liveContainer
import com.hcmcbustracker.core.designsystem.theme.tabularNumbers
import com.hcmcbustracker.core.designsystem.theme.warningAccent
import com.hcmcbustracker.core.designsystem.theme.warningContainer
import com.hcmcbustracker.core.designsystem.theme.warningText
import com.hcmcbustracker.core.model.ActiveArrivalWatchCoordinator
import com.hcmcbustracker.core.model.ActiveFleetRegistry
import com.hcmcbustracker.core.model.ArrivalWatchState
import com.hcmcbustracker.core.model.GpsLatencyCategory
import com.hcmcbustracker.core.model.LicensePlateNormalizer
import com.hcmcbustracker.core.model.WatchTargetMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Vehicle Tracking Screen 3.0 (v1.3.0 — MultiGo-inspired).
 * Strictly distinguishes LIVE, LAST KNOWN (real Room v5 sighting, never fabricated), and NO LIVE DATA.
 */
@Composable
fun VehicleTrackingScreen(
    plate: String,
    onBackClick: () -> Unit,
    onStopClicked: (Int) -> Unit,
    onRouteClicked: (Int) -> Unit,
    onOpenOnMap: (Int, Int, Int, String, Double, Double, String?, Int?) -> Unit,
    modifier: Modifier = Modifier,
    mapViewModel: MapViewModel = hiltViewModel()
) {
    val fleet by mapViewModel.observedFleet.collectAsStateWithLifecycle()
    val lastSeen by remember(plate) { mapViewModel.observeLastSeenVehicle(plate) }
        .collectAsStateWithLifecycle(initialValue = null)
    val normalized = remember(plate) { LicensePlateNormalizer.normalize(plate) }
    val vehicle = remember(fleet, normalized) {
        fleet.firstOrNull { it.normalizedPlate == normalized }
            ?: ActiveFleetRegistry.getVehicle(plate)?.takeIf { it.normalizedPlate == normalized }
    }
    val isLive = vehicle != null && !vehicle.isStale &&
        (vehicle.gpsTimestampMillis ?: 0L) > 0L &&
        vehicle.latencyCategory != GpsLatencyCategory.STALE

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        StudioScreenHeader(
            title = "Theo dõi xe",
            subtitle = plate.trim().ifBlank { "Xe buýt" },
            onBackClick = onBackClick
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = TransitDimens.SpacingBase, vertical = TransitDimens.SpacingMd),
            verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingMd)
        ) {
            // Hero License Plate Card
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
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingMd)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(TransitDimens.RadiusMd),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.DirectionsBus,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(TransitDimens.IconLg)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(TransitDimens.Spacing2xs)) {
                            Surface(
                                shape = RoundedCornerShape(TransitDimens.RadiusSm),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(TransitDimens.CardBorderWidth, MaterialTheme.colorScheme.borderSubtle)
                            ) {
                                Text(
                                    text = plate.trim().ifBlank { "Xe buýt" },
                                    style = MaterialTheme.typography.titleLarge.tabularNumbers(),
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = TransitDimens.SpacingSm + 2.dp, vertical = TransitDimens.Spacing2xs)
                                )
                            }
                            when {
                                isLive -> LiveStatusBadge("LIVE • Dữ liệu trực tiếp", isLive = true, isLastKnown = false)
                                lastSeen != null -> LiveStatusBadge("LAST KNOWN • Ghi nhận cuối từ Room", isLive = false, isLastKnown = true)
                                else -> LiveStatusBadge("NO LIVE DATA • Không có tín hiệu", isLive = false, isLastKnown = false)
                            }
                        }
                    }

                    when {
                        isLive && vehicle != null -> {
                            Surface(
                                shape = RoundedCornerShape(TransitDimens.RadiusMd),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(TransitDimens.SpacingMd),
                                    verticalArrangement = Arrangement.spacedBy(TransitDimens.Spacing2xs)
                                ) {
                                    Text(
                                        text = "Tuyến ${vehicle.routeNo} · ${vehicle.routeName}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (vehicle.directionName.isNotBlank()) {
                                        Text(
                                            text = vehicle.directionName,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = "Trạm kiểm tra: ${vehicle.checkpointStopName.ifBlank { "Chưa có thông tin" }}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }

                            val gpsTime = vehicle.gpsTimestampMillis?.let {
                                SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(it))
                            } ?: "—"

                            // 2x2 Outdoor-First Telemetry Grid
                            Column(verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
                                ) {
                                    MetricStatTile(
                                        label = "Khoảng cách",
                                        value = vehicle.distanceMeters.takeIf { it.isFinite() && it >= 0 }?.let(::trackingDistanceLabel) ?: "—",
                                        icon = Icons.Default.Straighten,
                                        modifier = Modifier.weight(1f)
                                    )
                                    MetricStatTile(
                                        label = "Tốc độ",
                                        value = vehicle.speedKmH.takeIf { it.isFinite() && it >= 0 }?.let { "${it.toInt()} km/h" } ?: "—",
                                        icon = Icons.Default.Speed,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
                                ) {
                                    MetricStatTile(
                                        label = "ETA ước lượng",
                                        value = vehicle.etaSeconds.takeIf { it >= 0 }?.let(::trackingEtaLabel) ?: "—",
                                        icon = Icons.Default.Schedule,
                                        accentColor = MaterialTheme.colorScheme.liveAccentOnSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    MetricStatTile(
                                        label = "GPS · ${vehicle.latencyCategory.labelVi}",
                                        value = gpsTime,
                                        icon = Icons.Default.AccessTime,
                                        accentColor = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            // Primary Action Bar
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
                            ) {
                                Button(
                                    onClick = {
                                        onOpenOnMap(
                                            vehicle.routeId,
                                            vehicle.varId,
                                            vehicle.checkpointStopId,
                                            vehicle.plateNumber,
                                            vehicle.distanceMeters,
                                            vehicle.speedKmH,
                                            vehicle.gpsTimestampIso,
                                            vehicle.etaSeconds.takeIf { it >= 0 }
                                        )
                                    },
                                    shape = PillShape,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(TransitDimens.ButtonHeightDefault)
                                ) {
                                    Icon(Icons.Default.Map, contentDescription = null, modifier = Modifier.size(TransitDimens.IconSm))
                                    Spacer(modifier = Modifier.width(TransitDimens.SpacingXs))
                                    Text("Mở bản đồ", maxLines = 1, fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = {
                                        ActiveArrivalWatchCoordinator.replaceOldestOrAddWatch(
                                            ArrivalWatchState(
                                                watchId = "veh_${vehicle.normalizedPlate}_${vehicle.checkpointStopId}",
                                                mode = WatchTargetMode.SINGLE_VEHICLE,
                                                stopId = vehicle.checkpointStopId,
                                                stopName = vehicle.checkpointStopName.ifBlank { "Trạm ${vehicle.checkpointStopId}" },
                                                routeId = vehicle.routeId,
                                                routeNo = vehicle.routeNo,
                                                varId = vehicle.varId,
                                                targetPlate = vehicle.plateNumber
                                            )
                                        )
                                    },
                                    shape = PillShape,
                                    modifier = Modifier.height(TransitDimens.ButtonHeightDefault)
                                ) {
                                    Icon(Icons.Default.NotificationsActive, contentDescription = null, modifier = Modifier.size(TransitDimens.IconSm))
                                    Spacer(modifier = Modifier.width(TransitDimens.SpacingXs))
                                    Text("Canh xe", maxLines = 1, fontWeight = FontWeight.SemiBold)
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
                            ) {
                                OutlinedButton(
                                    onClick = { onRouteClicked(vehicle.routeId) },
                                    shape = PillShape,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Route, contentDescription = null, modifier = Modifier.size(TransitDimens.IconXs))
                                    Spacer(modifier = Modifier.width(TransitDimens.SpacingXs))
                                    Text("Tuyến ${vehicle.routeNo}", maxLines = 1)
                                }
                                if (vehicle.checkpointStopId > 0) {
                                    OutlinedButton(
                                        onClick = { onStopClicked(vehicle.checkpointStopId) },
                                        shape = PillShape,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Dự báo trạm", maxLines = 1)
                                    }
                                }
                            }
                        }

                        lastSeen != null -> {
                            val seen = lastSeen!!
                            Text(
                                text = "Xe hiện không còn trong luồng telemetry trực tiếp. Dưới đây là lần ghi nhận thực cuối cùng trên thiết bị (không nội suy vị trí hay tạo ETA giả).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val seenTime = SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault()).format(Date(seen.lastSeenAtMillis))
                            Column(verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
                                ) {
                                    MetricStatTile(
                                        label = "Tuyến gần nhất",
                                        value = if (seen.routeNo.isNotBlank()) "Tuyến ${seen.routeNo}" else "Route #${seen.routeId}",
                                        icon = Icons.Default.DirectionsBus,
                                        accentColor = MaterialTheme.colorScheme.warningAccent,
                                        modifier = Modifier.weight(1f)
                                    )
                                    MetricStatTile(
                                        label = "Ghi nhận lúc",
                                        value = seenTime,
                                        icon = Icons.Default.AccessTime,
                                        accentColor = MaterialTheme.colorScheme.warningAccent,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                DataRow("Trạm gần nhất", seen.lastStopName.ifBlank { "Trạm #${seen.lastStopId}" })
                                seen.gpsTimestampMillis?.let { gps ->
                                    DataRow("Mốc GPS cuối", SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault()).format(Date(gps)))
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
                            ) {
                                OutlinedButton(
                                    onClick = { onRouteClicked(seen.routeId) },
                                    shape = PillShape,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Xem tuyến ${seen.routeNo.ifBlank { "" }}")
                                }
                                if (seen.lastStopId > 0) {
                                    OutlinedButton(
                                        onClick = { onStopClicked(seen.lastStopId) },
                                        shape = PillShape,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Dự báo trạm")
                                    }
                                }
                            }
                        }

                        else -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = TransitDimens.SpacingMd),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.size(56.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.LocationOff,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(TransitDimens.IconLg)
                                        )
                                    }
                                }
                                Text(
                                    text = "Chưa có dữ liệu trực tiếp cho xe này",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Xe hiện không nằm trong đội xe đang quan sát và chưa có ghi nhận gần đây trong Room. Ứng dụng không hiển thị vị trí, tốc độ hay ETA giả định.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            if (isLive) {
                StudioNoticeBanner(
                    text = "Chỉ số lấy trực tiếp từ telemetry đã quan sát cho đúng biển số; không suy diễn vị trí từ dữ liệu cũ."
                )
            }
        }
    }
}

private fun trackingDistanceLabel(meters: Double): String =
    if (meters < 1_000.0) "${meters.toInt()}m" else String.format(Locale.US, "%.2f km", meters / 1_000.0)

private fun trackingEtaLabel(seconds: Int): String =
    if (seconds < 60) "< 1 phút" else "${seconds / 60} phút" + if (seconds % 60 == 0) "" else " ${seconds % 60} s"

@Composable
private fun LiveStatusBadge(text: String, isLive: Boolean, isLastKnown: Boolean) {
    val bg = when {
        isLive -> MaterialTheme.colorScheme.liveContainer
        isLastKnown -> MaterialTheme.colorScheme.warningContainer
        else -> MaterialTheme.colorScheme.surfaceContainer
    }
    val fg = when {
        isLive -> MaterialTheme.colorScheme.liveAccentOnSurface
        isLastKnown -> MaterialTheme.colorScheme.warningText
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(color = bg, shape = PillShape) {
        Row(
            modifier = Modifier.padding(horizontal = TransitDimens.SpacingSm + 2.dp, vertical = TransitDimens.SpacingXs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isLive) {
                LivePulseDot(size = TransitDimens.SpacingXs, isLive = true)
                Spacer(modifier = Modifier.width(TransitDimens.SpacingXs))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun DataRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = TransitDimens.Spacing2xs),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall.tabularNumbers(), fontWeight = FontWeight.SemiBold)
    }
}
