package com.hcmcbustracker.core.updater

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Downloads verified release APKs exclusively into `cacheDir/apk_updates/`, runs 3-layer
 * [ApkIntegrityVerifier], and launches the Android system package installer via [FileProvider].
 */
@Singleton
class ApkDownloadInstaller @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val verifier: ApkIntegrityVerifier
) {
    private val updatesDir: File
        get() = File(context.cacheDir, "apk_updates").apply { mkdirs() }

    fun cleanStaleApks() {
        try {
            updatesDir.listFiles()?.forEach { file ->
                if (file.extension.equals("apk", ignoreCase = true) || file.extension.equals("part", ignoreCase = true)) {
                    file.delete()
                }
            }
        } catch (_: Exception) {
            // Best-effort cache hygiene
        }
    }

    fun downloadAndVerify(
        manifest: ReleaseManifest,
        currentVersionCode: Long
    ): Flow<UpdateDownloadState> = flow {
        if (!GitHubReleaseUpdateClient.isAllowedDownloadUrl(manifest.apkDownloadUrl)) {
            emit(UpdateDownloadState.Failed("Nguồn tải APK không nằm trong danh sách tin cậy."))
            return@flow
        }

        cleanStaleApks()
        val safeFileName = manifest.apkFileName
            .ifBlank { "hcmc-bus-tracker-${manifest.versionName}.apk" }
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
        val tempFile = File(updatesDir, "$safeFileName.part")
        val targetFile = File(updatesDir, safeFileName)

        try {
            val request = Request.Builder().url(manifest.apkDownloadUrl).build()
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    emit(UpdateDownloadState.Failed("Tải xuống thất bại (HTTP ${response.code})."))
                    return@flow
                }
                val body = response.body ?: run {
                    emit(UpdateDownloadState.Failed("Phản hồi tải xuống rỗng."))
                    return@flow
                }
                val totalBytes = if (body.contentLength() > 0L) body.contentLength() else manifest.apkSizeBytes
                var downloaded = 0L
                var lastEmitBytes = 0L

                emit(UpdateDownloadState.Downloading(0L, totalBytes))
                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        var read = input.read(buffer)
                        while (read != -1) {
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (downloaded - lastEmitBytes >= 128 * 1024 || downloaded == totalBytes) {
                                lastEmitBytes = downloaded
                                emit(UpdateDownloadState.Downloading(downloaded, totalBytes))
                            }
                            read = input.read(buffer)
                        }
                        output.flush()
                    }
                }
            }

            if (targetFile.exists()) targetFile.delete()
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }

            emit(UpdateDownloadState.Verifying(targetFile.absolutePath))
            when (val verdict = verifier.verifyAndDeleteOnFailure(
                apkFile = targetFile,
                expectedSha256 = manifest.sha256,
                expectedPackageName = context.packageName,
                currentVersionCode = currentVersionCode,
                expectedCertSha256Override = null
            )) {
                is ApkVerificationResult.Verified -> {
                    emit(UpdateDownloadState.ReadyToInstall(verdict.filePath, manifest))
                }
                is ApkVerificationResult.Rejected -> {
                    emit(UpdateDownloadState.Failed(verdict.reason))
                }
            }
        } catch (e: Exception) {
            tempFile.delete()
            targetFile.delete()
            emit(UpdateDownloadState.Failed(e.localizedMessage ?: "Lỗi trong quá trình tải bản cập nhật."))
        }
    }.flowOn(Dispatchers.IO)

    fun canRequestPackageInstalls(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }

    fun openInstallPermissionSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    fun launchInstaller(apkFilePath: String): Boolean {
        val file = File(apkFilePath)
        if (!file.exists()) return false
        return try {
            val apkUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }
}
