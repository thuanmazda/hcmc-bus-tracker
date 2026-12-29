package com.hcmcbustracker.core.updater

import kotlinx.serialization.Serializable

/**
 * Signed release manifest attached as an asset (`release-manifest.json`) to GitHub Releases.
 */
@Serializable
data class ReleaseManifest(
    val versionCode: Int,
    val versionName: String,
    val publishedAt: String = "",
    val minSupportedVersionCode: Int = 1,
    val mandatory: Boolean = false,
    val apkFileName: String = "",
    val apkDownloadUrl: String,
    val apkSizeBytes: Long = 0L,
    val sha256: String,
    val signingCertSha256: String = "",
    val changelogVi: List<String> = emptyList(),
    val releaseNotesUrl: String = ""
)

sealed interface UpdateCheckResult {
    data class UpdateAvailable(
        val manifest: ReleaseManifest,
        val isMandatory: Boolean
    ) : UpdateCheckResult

    data object UpToDate : UpdateCheckResult
    data object NotModified : UpdateCheckResult
    data class RateLimited(val retryAfterSeconds: Long?) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

sealed interface ApkVerificationResult {
    data class Verified(
        val filePath: String,
        val sha256Hex: String,
        val versionCode: Long,
        val certSha256Hex: String
    ) : ApkVerificationResult

    data class Rejected(val reason: String) : ApkVerificationResult
}

sealed interface UpdateDownloadState {
    data object Idle : UpdateDownloadState
    data class Downloading(val bytesDownloaded: Long, val totalBytes: Long) : UpdateDownloadState {
        val progress: Float
            get() = if (totalBytes > 0L) (bytesDownloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
    }
    data class Verifying(val filePath: String) : UpdateDownloadState
    data class ReadyToInstall(val filePath: String, val manifest: ReleaseManifest) : UpdateDownloadState
    data class Failed(val message: String) : UpdateDownloadState
}
