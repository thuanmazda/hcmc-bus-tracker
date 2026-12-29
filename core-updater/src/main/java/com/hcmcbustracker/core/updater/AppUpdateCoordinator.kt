package com.hcmcbustracker.core.updater

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Coordinates update checks (with 24h silent throttle & ETag persistence), download progress,
 * and verification across Home badge and Settings screen.
 */
@Singleton
class AppUpdateCoordinator @Inject constructor(
    @ApplicationContext private val context: Context,
    private val client: GitHubReleaseUpdateClient,
    private val installer: ApkDownloadInstaller
) {
    private val prefs = context.getSharedPreferences("hcmc_updater_prefs", Context.MODE_PRIVATE)

    private val _availableUpdate = MutableStateFlow<UpdateCheckResult.UpdateAvailable?>(null)
    val availableUpdate: StateFlow<UpdateCheckResult.UpdateAvailable?> = _availableUpdate.asStateFlow()

    private val _lastCheckTimestamp = MutableStateFlow(prefs.getLong(KEY_LAST_CHECK_MS, 0L))
    val lastCheckTimestamp: StateFlow<Long> = _lastCheckTimestamp.asStateFlow()

    private val _isChecking = MutableStateFlow(false)
    val isChecking: StateFlow<Boolean> = _isChecking.asStateFlow()

    suspend fun checkIfDue(
        currentVersionCode: Int,
        autoCheckEnabled: Boolean,
        skippedVersionCode: Int
    ): UpdateCheckResult? {
        if (!autoCheckEnabled) return null
        val elapsed = System.currentTimeMillis() - prefs.getLong(KEY_LAST_CHECK_MS, 0L)
        if (elapsed in 0L..CHECK_INTERVAL_MS) return null
        val res = checkNow(currentVersionCode)
        if (res is UpdateCheckResult.UpdateAvailable && res.manifest.versionCode == skippedVersionCode && !res.isMandatory) {
            _availableUpdate.value = null
            return UpdateCheckResult.UpToDate
        }
        return res
    }

    suspend fun checkNow(currentVersionCode: Int): UpdateCheckResult {
        _isChecking.value = true
        return try {
            val prevEtag = prefs.getString(KEY_ETAG, null)
            val (result, newEtag) = client.checkForUpdate(
                currentVersionCode = currentVersionCode,
                previousEtag = prevEtag
            )
            val now = System.currentTimeMillis()
            prefs.edit()
                .putLong(KEY_LAST_CHECK_MS, now)
                .putString(KEY_ETAG, newEtag)
                .apply()
            _lastCheckTimestamp.value = now
            when (result) {
                is UpdateCheckResult.UpdateAvailable -> _availableUpdate.value = result
                is UpdateCheckResult.UpToDate -> _availableUpdate.value = null
                else -> Unit
            }
            result
        } finally {
            _isChecking.value = false
        }
    }

    fun startDownloadAndVerify(
        manifest: ReleaseManifest,
        currentVersionCode: Long
    ): Flow<UpdateDownloadState> = installer.downloadAndVerify(manifest, currentVersionCode)

    fun canRequestPackageInstalls(): Boolean = installer.canRequestPackageInstalls()
    fun openInstallPermissionSettings() = installer.openInstallPermissionSettings()
    fun launchInstaller(filePath: String): Boolean = installer.launchInstaller(filePath)
    fun clearCachedApks() = installer.cleanStaleApks()

    companion object {
        private const val KEY_LAST_CHECK_MS = "last_check_ms"
        private const val KEY_ETAG = "last_etag"
        private const val CHECK_INTERVAL_MS = 24L * 60 * 60 * 1000L
    }
}
