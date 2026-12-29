package com.hcmcbustracker.feature.prediction

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hcmcbustracker.core.database.repository.BusRepository
import com.hcmcbustracker.core.model.ActiveArrivalWatchCoordinator
import com.hcmcbustracker.core.model.AppThemeMode
import com.hcmcbustracker.core.model.BackgroundSyncSummary
import com.hcmcbustracker.core.model.DatasetSyncProgress
import com.hcmcbustracker.core.model.DatasetUpdateOutcome
import com.hcmcbustracker.core.model.StaticDatasetMetadata
import com.hcmcbustracker.core.model.UserPreferences
import com.hcmcbustracker.core.updater.AppUpdateCoordinator
import com.hcmcbustracker.core.updater.ReleaseManifest
import com.hcmcbustracker.core.updater.UpdateCheckResult
import com.hcmcbustracker.core.updater.UpdateDownloadState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val userPreferences: UserPreferences = UserPreferences(),
    val staticDatasetMetadata: StaticDatasetMetadata? = null,
    val syncProgress: DatasetSyncProgress? = null,
    val backgroundSummary: BackgroundSyncSummary = BackgroundSyncSummary(),
    val activeWatchCount: Int = 0,
    val isSyncing: Boolean = false,
    val isClearingCache: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    // In-app updater
    val isCheckingUpdate: Boolean = false,
    val lastUpdateCheckMs: Long = 0L,
    val availableUpdate: UpdateCheckResult.UpdateAvailable? = null,
    val updateStatusMessage: String? = null,
    val downloadState: UpdateDownloadState = UpdateDownloadState.Idle
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: BusRepository,
    private val updateCoordinator: AppUpdateCoordinator
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    private var datasetJob: Job? = null
    private var downloadJob: Job? = null

    init {
        viewModelScope.launch {
            combine(
                repository.getUserPreferences(),
                repository.observeStaticDatasetMetadata().onStart { emit(null) },
                repository.observeDatasetSyncProgress().onStart { emit(null) },
                ActiveArrivalWatchCoordinator.activeWatches,
                updateCoordinator.availableUpdate
            ) { prefs, meta, progress, watches, available ->
                _uiState.value.copy(
                    userPreferences = prefs,
                    staticDatasetMetadata = meta,
                    syncProgress = progress,
                    isSyncing = datasetJob?.isActive == true || progress != null,
                    activeWatchCount = watches.size,
                    availableUpdate = available
                )
            }.collect { next ->
                _uiState.value = next
            }
        }
        viewModelScope.launch {
            updateCoordinator.lastCheckTimestamp.collect { ts ->
                _uiState.update { it.copy(lastUpdateCheckMs = ts) }
            }
        }
        refreshBackgroundSummary()
    }

    fun refreshBackgroundSummary() {
        viewModelScope.launch {
            val summary = repository.getBackgroundSyncSummary()
            _uiState.update { it.copy(backgroundSummary = summary) }
        }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { repository.setThemeMode(mode) }
    }

    fun setPollingIntervalSeconds(seconds: Int) {
        viewModelScope.launch { repository.setPollingIntervalSeconds(seconds) }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setNotificationsEnabled(enabled) }
    }

    fun setArrivalAlertThresholds(timeMinutes: Int, distanceMeters: Double) {
        viewModelScope.launch { repository.setArrivalAlertThresholds(timeMinutes, distanceMeters) }
    }

    fun setAlertSoundVibration(soundEnabled: Boolean, vibrationEnabled: Boolean) {
        viewModelScope.launch { repository.setAlertSoundVibration(soundEnabled, vibrationEnabled) }
    }

    fun setQuietHours(enabled: Boolean, startHour: Int, endHour: Int) {
        viewModelScope.launch { repository.setQuietHours(enabled, startHour, endHour) }
    }

    fun setWatchMaxDurationMinutes(minutes: Int) {
        viewModelScope.launch { repository.setWatchMaxDurationMinutes(minutes) }
    }

    fun setBackgroundOptimization(enabled: Boolean, wifiOnlyStaticSync: Boolean) {
        viewModelScope.launch {
            repository.setBackgroundOptimization(enabled, wifiOnlyStaticSync)
            refreshBackgroundSummary()
        }
    }

    fun setAutoCheckUpdates(enabled: Boolean) {
        viewModelScope.launch { repository.setAutoCheckUpdates(enabled) }
    }

    fun skipUpdate(versionCode: Int) {
        viewModelScope.launch {
            repository.setSkippedUpdateVersionCode(versionCode)
            _uiState.update { it.copy(availableUpdate = null, updateStatusMessage = "Đã bỏ qua bản cập nhật này.") }
        }
    }

    fun clearLocalAnalyticsData() {
        viewModelScope.launch {
            repository.clearLocalAnalyticsData()
            refreshBackgroundSummary()
            _uiState.update { it.copy(statusMessage = "Đã xóa toàn bộ dữ liệu tối ưu cục bộ.") }
        }
    }

    fun clearCache() {
        viewModelScope.launch {
            _uiState.update { it.copy(isClearingCache = true, errorMessage = null) }
            repository.clearCache()
            updateCoordinator.clearCachedApks()
            _uiState.update {
                it.copy(
                    isClearingCache = false,
                    statusMessage = "Đã dọn bộ nhớ đệm lộ trình và tệp APK tạm."
                )
            }
        }
    }

    fun updateFullStaticDataset() {
        if (datasetJob?.isActive == true) return
        datasetJob = viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true, statusMessage = null, errorMessage = null) }
            try {
                when (val outcome = repository.updateFullStaticDatasetFromEbms()) {
                    is DatasetUpdateOutcome.Updated -> {
                        val m = outcome.metadata
                        _uiState.update {
                            it.copy(
                                statusMessage = "Đã cập nhật ${m.totalRoutes} tuyến, ${m.totalStops} trạm, ${m.totalPolylines} lộ trình."
                            )
                        }
                    }
                    is DatasetUpdateOutcome.AlreadyUpToDate -> {
                        _uiState.update { it.copy(statusMessage = "Dữ liệu tuyến xe đã ở bản mới nhất.") }
                    }
                    is DatasetUpdateOutcome.Failed -> {
                        _uiState.update { it.copy(errorMessage = outcome.message) }
                    }
                }
            } catch (_: CancellationException) {
                _uiState.update { it.copy(errorMessage = "Đã hủy cập nhật. Dữ liệu offline hiện tại vẫn an toàn.") }
            } finally {
                _uiState.update { it.copy(isSyncing = false) }
            }
        }
    }

    fun cancelDatasetUpdate() {
        datasetJob?.cancel()
    }

    fun checkForAppUpdate(currentVersionCode: Int) {
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingUpdate = true, updateStatusMessage = null) }
            when (val res = updateCoordinator.checkNow(currentVersionCode)) {
                is UpdateCheckResult.UpdateAvailable -> {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            availableUpdate = res,
                            updateStatusMessage = "Có phiên bản mới: v${res.manifest.versionName} (build ${res.manifest.versionCode})."
                        )
                    }
                }
                is UpdateCheckResult.UpToDate, is UpdateCheckResult.NotModified -> {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            updateStatusMessage = "Bạn đang dùng phiên bản mới nhất."
                        )
                    }
                }
                is UpdateCheckResult.RateLimited -> {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            updateStatusMessage = "Đang tạm giới hạn kiểm tra từ GitHub. Vui lòng thử lại sau."
                        )
                    }
                }
                is UpdateCheckResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            updateStatusMessage = res.message
                        )
                    }
                }
            }
        }
    }

    fun downloadAndVerifyUpdate(manifest: ReleaseManifest, currentVersionCode: Long) {
        downloadJob?.cancel()
        downloadJob = viewModelScope.launch {
            updateCoordinator.startDownloadAndVerify(manifest, currentVersionCode).collect { dl ->
                _uiState.update { it.copy(downloadState = dl) }
            }
        }
    }

    fun canRequestPackageInstalls(): Boolean = updateCoordinator.canRequestPackageInstalls()
    fun openInstallPermissionSettings() = updateCoordinator.openInstallPermissionSettings()
    fun launchInstaller(filePath: String): Boolean = updateCoordinator.launchInstaller(filePath)
}
