package com.hcmcbustracker.feature.prediction

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Brightness4
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hcmcbustracker.core.designsystem.component.BackgroundQuotaCard
import com.hcmcbustracker.core.designsystem.component.StudioNoticeBanner
import com.hcmcbustracker.core.designsystem.component.StudioScreenHeader
import com.hcmcbustracker.core.designsystem.theme.CardShape
import com.hcmcbustracker.core.designsystem.theme.PillShape
import com.hcmcbustracker.core.designsystem.theme.TransitDimens
import com.hcmcbustracker.core.designsystem.theme.borderSubtle
import com.hcmcbustracker.core.designsystem.theme.liveAccentOnSurface
import com.hcmcbustracker.core.designsystem.theme.tabularNumbers
import com.hcmcbustracker.core.model.AppThemeMode
import com.hcmcbustracker.core.updater.UpdateDownloadState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Settings Screen 2.0 (v1.2.1):
 * - Theme selector including new AMOLED True Black Dark mode.
 * - Arrival alert thresholds, sound/vibration, quiet hours, watch max duration.
 * - Background optimization toggles + transparent [BackgroundQuotaCard] + wipe button.
 * - Offline EBMS static dataset sync.
 * - In-App Update Checker backed by `:core-updater` (3-layer SHA-256 + package + signing cert guard).
 * - Privacy & open-source honesty notice (no login/account backend exists).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    appVersionName: String = "1.3.1",
    appVersionCode: Int = 7,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showWatchCenter by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            StudioScreenHeader(
                title = "Cài đặt",
                subtitle = "Giao diện, cảnh báo, dữ liệu nền & cập nhật",
                onBackClick = onBackClick
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(TransitDimens.SpacingBase),
            verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingMd)
        ) {
            // 1. App Identity Header
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = CardShape,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(TransitDimens.SpacingBase),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(TransitDimens.Spacing4xl)
                        ) {
                            Icon(
                                imageVector = Icons.Default.DirectionsBus,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(TransitDimens.SpacingMd)
                            )
                        }
                        Spacer(modifier = Modifier.width(TransitDimens.SpacingMd))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "HCMC Bus Tracker",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Phiên bản v$appVersionName (build $appVersionCode)",
                                style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // 2. In-App Updater Card (:core-updater)
            item {
                StudioSettingsCard(
                    title = "Cập nhật ứng dụng",
                    icon = Icons.Default.SystemUpdate
                ) {
                    val lastCheckStr = if (state.lastUpdateCheckMs > 0L) {
                        SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date(state.lastUpdateCheckMs))
                    } else "Chưa kiểm tra"
                    Text(
                        text = "Kiểm tra gần nhất: $lastCheckStr",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Tự động kiểm tra (24h/lần)", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = state.userPreferences.autoCheckUpdates,
                            onCheckedChange = viewModel::setAutoCheckUpdates
                        )
                    }
                    state.updateStatusMessage?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    val available = state.availableUpdate
                    if (available != null) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = CardShape,
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Column(
                                modifier = Modifier.padding(TransitDimens.SpacingMd),
                                verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingXs)
                            ) {
                                Text(
                                    text = "Có bản mới v${available.manifest.versionName} (build ${available.manifest.versionCode})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                available.manifest.changelogVi.take(3).forEach { note ->
                                    Text(
                                        text = "• $note",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                when (val dl = state.downloadState) {
                                    is UpdateDownloadState.Downloading -> {
                                        LinearProgressIndicator(
                                            progress = { dl.progress },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Text(
                                            text = "Đang tải ${(dl.progress * 100).toInt()}%...",
                                            style = MaterialTheme.typography.labelSmall.tabularNumbers()
                                        )
                                    }
                                    is UpdateDownloadState.Verifying -> {
                                        Text(
                                            text = "Đang xác thực SHA-256 & chữ ký số...",
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                    is UpdateDownloadState.ReadyToInstall -> {
                                        Button(
                                            onClick = {
                                                if (!viewModel.canRequestPackageInstalls()) {
                                                    viewModel.openInstallPermissionSettings()
                                                } else {
                                                    viewModel.launchInstaller(dl.filePath)
                                                }
                                            },
                                            shape = PillShape
                                        ) {
                                            Text("Cài đặt ngay (đã xác thực)")
                                        }
                                    }
                                    is UpdateDownloadState.Failed -> {
                                        Text(dl.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                    }
                                    UpdateDownloadState.Idle -> {
                                        Row(horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)) {
                                            Button(
                                                onClick = {
                                                    viewModel.downloadAndVerifyUpdate(
                                                        available.manifest,
                                                        appVersionCode.toLong()
                                                    )
                                                },
                                                shape = PillShape
                                            ) {
                                                Text("Tải & xác thực")
                                            }
                                            if (!available.isMandatory) {
                                                TextButton(onClick = { viewModel.skipUpdate(available.manifest.versionCode) }) {
                                                    Text("Bỏ qua")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)) {
                        Button(
                            onClick = { viewModel.checkForAppUpdate(appVersionCode) },
                            enabled = !state.isCheckingUpdate,
                            shape = PillShape
                        ) {
                            if (state.isCheckingUpdate) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(TransitDimens.IconSm),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(modifier = Modifier.width(TransitDimens.SpacingSm))
                            }
                            Text("Kiểm tra cập nhật")
                        }
                        OutlinedButton(
                            onClick = {
                                val intent = Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse("https://github.com/thuanmazda/hcmc-bus-tracker/releases")
                                )
                                context.startActivity(intent)
                            },
                            shape = PillShape
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(TransitDimens.IconXs))
                            Spacer(modifier = Modifier.width(TransitDimens.SpacingXs))
                            Text("GitHub")
                        }
                    }
                }
            }

            // 3. Appearance (Light / Dark / AMOLED / System)
            item {
                StudioSettingsCard(
                    title = "Giao diện hiển thị",
                    icon = Icons.Default.Brightness4
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm),
                        verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingXs)
                    ) {
                        AppThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = state.userPreferences.themeMode == mode,
                                onClick = { viewModel.setThemeMode(mode) },
                                label = { Text(mode.displayName, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
            }

            // 4. Arrival Alerts & Watch Center
            item {
                StudioSettingsCard(
                    title = "Thông báo & Cảnh báo xe đến",
                    icon = Icons.Default.Notifications
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Bật cảnh báo xe sắp đến trạm", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = state.userPreferences.notificationsEnabled,
                            onCheckedChange = viewModel::setNotificationsEnabled
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Âm báo trong app", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = state.userPreferences.alertSoundEnabled,
                            onCheckedChange = {
                                viewModel.setAlertSoundVibration(it, state.userPreferences.alertVibrationEnabled)
                            }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Rung nhẹ khi xe vào trạm", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = state.userPreferences.alertVibrationEnabled,
                            onCheckedChange = {
                                viewModel.setAlertSoundVibration(state.userPreferences.alertSoundEnabled, it)
                            }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Giờ yên lặng (${state.userPreferences.quietHoursStartHour}h–${state.userPreferences.quietHoursEndHour}h)",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Switch(
                            checked = state.userPreferences.quietHoursEnabled,
                            onCheckedChange = {
                                viewModel.setQuietHours(
                                    it,
                                    state.userPreferences.quietHoursStartHour,
                                    state.userPreferences.quietHoursEndHour
                                )
                            }
                        )
                    }
                    Text("Ngưỡng báo trước (phút):", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)) {
                        listOf(2, 3, 5, 10).forEach { mins ->
                            FilterChip(
                                selected = state.userPreferences.alertTimeMinutes == mins,
                                onClick = {
                                    viewModel.setArrivalAlertThresholds(mins, state.userPreferences.alertDistanceMeters)
                                },
                                label = { Text("${mins} phút", style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    Text("Thời lượng canh nền tối đa:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)) {
                        listOf(30, 45, 60, 90).forEach { mins ->
                            FilterChip(
                                selected = state.userPreferences.watchMaxDurationMinutes == mins,
                                onClick = { viewModel.setWatchMaxDurationMinutes(mins) },
                                label = { Text("${mins}p", style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)) {
                        OutlinedButton(onClick = { showWatchCenter = true }, shape = PillShape) {
                            Text("Phiên canh (${state.activeWatchCount})")
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            TextButton(onClick = {
                                val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                }
                                context.startActivity(intent)
                            }) {
                                Text("Quyền hệ thống")
                            }
                        }
                    }
                }
            }

            // 5. Background Optimization & Transparency
            item {
                StudioSettingsCard(
                    title = "Chạy ngầm & Tối ưu dữ liệu",
                    icon = Icons.Default.CloudSync
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Tối ưu dữ liệu tuyến cục bộ", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = state.userPreferences.backgroundOptimizationEnabled,
                            onCheckedChange = {
                                viewModel.setBackgroundOptimization(it, state.userPreferences.wifiOnlyStaticSync)
                            }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Chỉ đồng bộ lịch trình qua Wi-Fi", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = state.userPreferences.wifiOnlyStaticSync,
                            onCheckedChange = {
                                viewModel.setBackgroundOptimization(state.userPreferences.backgroundOptimizationEnabled, it)
                            }
                        )
                    }
                    Text("Chu kỳ cập nhật trực tiếp:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)) {
                        listOf(10, 15, 20, 30, 60).forEach { sec ->
                            FilterChip(
                                selected = state.userPreferences.pollingIntervalSeconds == sec,
                                onClick = { viewModel.setPollingIntervalSeconds(sec) },
                                label = { Text("${sec}s", style = MaterialTheme.typography.labelSmall.tabularNumbers()) }
                            )
                        }
                    }
                }
            }

            item {
                BackgroundQuotaCard(
                    requestsLast24h = state.backgroundSummary.requestsLast24h,
                    hourlyBudgetLimit = state.backgroundSummary.hourlyBudgetLimit,
                    corridorSamples = state.backgroundSummary.corridorSampleRows,
                    headwaySamples = state.backgroundSummary.headwaySampleRows,
                    lastSeenVehicles = state.backgroundSummary.lastSeenVehicleRows,
                    onClearAnalytics = viewModel::clearLocalAnalyticsData
                )
            }

            // 6. Offline Static Dataset & Cache
            item {
                StudioSettingsCard(
                    title = "Dữ liệu tuyến xe offline",
                    icon = Icons.Default.Delete
                ) {
                    val meta = state.staticDatasetMetadata
                    Text(
                        text = if (meta != null) {
                            "${meta.totalRoutes} tuyến • ${meta.totalStops} trạm • ${meta.totalPolylines} lộ trình"
                        } else "Chưa tải thông tin bộ dữ liệu tĩnh.",
                        style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    state.statusMessage?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.liveAccentOnSurface)
                    }
                    state.errorMessage?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                    if (state.isSyncing) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)) {
                        Button(
                            onClick = viewModel::updateFullStaticDataset,
                            enabled = !state.isSyncing,
                            shape = PillShape
                        ) {
                            Text("Đồng bộ EBMS")
                        }
                        OutlinedButton(
                            onClick = viewModel::clearCache,
                            enabled = !state.isClearingCache,
                            shape = PillShape
                        ) {
                            Text("Xóa cache tạm")
                        }
                    }
                }
            }

            // 7. Privacy & Honesty Notice
            item {
                StudioSettingsCard(
                    title = "Quyền riêng tư & Nguồn dữ liệu",
                    icon = Icons.Default.Security
                ) {
                    StudioNoticeBanner(
                        text = "Ứng dụng không có hệ thống tài khoản/đăng nhập, không chứa SDK quảng cáo hoặc theo dõi. " +
                            "Vị trí GPS chỉ xử lý trong RAM và không được gửi lên máy chủ EBMS. " +
                            "Mọi thời gian đến đều là ước lượng từ dữ liệu công cộng EBMS."
                    )
                    Spacer(modifier = Modifier.height(TransitDimens.SpacingXs))
                }
            }
        }
    }

    if (showWatchCenter) {
        ArrivalWatchCenterSheet(
            onDismiss = { showWatchCenter = false },
            onOpenStop = { _ -> showWatchCenter = false }
        )
    }
}

@Composable
private fun StudioSettingsCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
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
            verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(TransitDimens.IconMd)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            content()
        }
    }
}
