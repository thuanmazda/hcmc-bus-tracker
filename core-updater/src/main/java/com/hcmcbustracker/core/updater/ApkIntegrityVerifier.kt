package com.hcmcbustracker.core.updater

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 3-layer zero-trust sideload guard validating every downloaded APK before Android installer launch:
 * 1. Stream SHA-256 hash matches `manifest.sha256` byte-for-byte.
 * 2. `packageName` matches installed app and `longVersionCode > currentVersionCode` (anti-downgrade).
 * 3. Archive signing certificate SHA-256 matches the currently installed app's signing certificate.
 *
 * On ANY mismatch, the APK file is deleted immediately.
 */
@Singleton
class ApkIntegrityVerifier @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun verifyAndDeleteOnFailure(
        apkFile: File,
        expectedSha256: String,
        expectedPackageName: String,
        currentVersionCode: Long,
        expectedCertSha256Override: String? = null
    ): ApkVerificationResult {
        if (!apkFile.exists() || apkFile.length() == 0L) {
            return ApkVerificationResult.Rejected("Tệp APK tải về bị thiếu hoặc rỗng.")
        }

        // Layer 1: File SHA-256 integrity
        val actualSha256 = computeFileSha256(apkFile)
        val normalizedExpectedSha = normalizeHex(expectedSha256)
        if (normalizedExpectedSha.isBlank() || !actualSha256.equals(normalizedExpectedSha, ignoreCase = true)) {
            apkFile.delete()
            return ApkVerificationResult.Rejected("Mã kiểm tra SHA-256 không khớp. Tệp đã bị xóa để bảo vệ thiết bị.")
        }

        val pm = context.packageManager

        // Layer 2: Package ID & anti-downgrade version check
        val archiveInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES)
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.GET_SIGNATURES)
        }
        if (archiveInfo == null) {
            apkFile.delete()
            return ApkVerificationResult.Rejected("Không thể đọc metadata gói APK.")
        }
        if (archiveInfo.packageName != expectedPackageName) {
            apkFile.delete()
            return ApkVerificationResult.Rejected("Package ID không hợp lệ (${archiveInfo.packageName}).")
        }
        val archiveVersionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            archiveInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            archiveInfo.versionCode.toLong()
        }
        if (archiveVersionCode <= currentVersionCode) {
            apkFile.delete()
            return ApkVerificationResult.Rejected("Phiên bản tải về ($archiveVersionCode) không mới hơn bản hiện tại ($currentVersionCode).")
        }

        // Layer 3: Signing certificate SHA-256 parity with installed app (or manifest fallback check)
        val archiveCertSha = extractArchiveCertSha256(archiveInfo)
        val installedCertSha = expectedCertSha256Override?.let(::normalizeHex)
            ?.takeIf { it.isNotBlank() }
            ?: getInstalledAppCertSha256(pm, expectedPackageName)

        if (archiveCertSha.isNullOrBlank() || installedCertSha.isNullOrBlank() ||
            !archiveCertSha.equals(installedCertSha, ignoreCase = true)
        ) {
            apkFile.delete()
            return ApkVerificationResult.Rejected("Chữ ký số của tệp APK không khớp với ứng dụng gốc. Đã hủy cài đặt.")
        }

        return ApkVerificationResult.Verified(
            filePath = apkFile.absolutePath,
            sha256Hex = actualSha256,
            versionCode = archiveVersionCode,
            certSha256Hex = archiveCertSha
        )
    }

    private fun extractArchiveCertSha256(info: android.content.pm.PackageInfo): String? {
        val bytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.let { si ->
                val signers = if (si.hasMultipleSigners()) si.apkContentsSigners else si.signingCertificateHistory
                signers?.firstOrNull()?.toByteArray()
            }
        } else {
            @Suppress("DEPRECATION")
            info.signatures?.firstOrNull()?.toByteArray()
        } ?: return null
        return sha256Hex(bytes)
    }

    private fun getInstalledAppCertSha256(pm: PackageManager, packageName: String): String? {
        return try {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES)
            }
            extractArchiveCertSha256(info)
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        fun computeFileSha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            FileInputStream(file).use { stream ->
                val buffer = ByteArray(16 * 1024)
                var read = stream.read(buffer)
                while (read != -1) {
                    digest.update(buffer, 0, read)
                    read = stream.read(buffer)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }

        fun sha256Hex(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

        fun normalizeHex(raw: String): String =
            raw.trim().replace(":", "").lowercase()

        /** Pure-JVM helper for unit testing verification logic without Android PackageManager. */
        fun evaluateSecurityContract(
            actualFileSha256: String,
            expectedFileSha256: String,
            actualPackageName: String,
            expectedPackageName: String,
            actualVersionCode: Long,
            currentVersionCode: Long,
            actualCertSha256: String,
            expectedCertSha256: String
        ): ApkVerificationResult {
            val normActualSha = normalizeHex(actualFileSha256)
            val normExpectedSha = normalizeHex(expectedFileSha256)
            if (normExpectedSha.isBlank() || normActualSha != normExpectedSha) {
                return ApkVerificationResult.Rejected("SHA-256 mismatch")
            }
            if (actualPackageName != expectedPackageName) {
                return ApkVerificationResult.Rejected("Package ID mismatch")
            }
            if (actualVersionCode <= currentVersionCode) {
                return ApkVerificationResult.Rejected("Version downgrade blocked")
            }
            val normActualCert = normalizeHex(actualCertSha256)
            val normExpectedCert = normalizeHex(expectedCertSha256)
            if (normExpectedCert.isBlank() || normActualCert != normExpectedCert) {
                return ApkVerificationResult.Rejected("Signing certificate mismatch")
            }
            return ApkVerificationResult.Verified(
                filePath = "",
                sha256Hex = normActualSha,
                versionCode = actualVersionCode,
                certSha256Hex = normActualCert
            )
        }
    }
}
