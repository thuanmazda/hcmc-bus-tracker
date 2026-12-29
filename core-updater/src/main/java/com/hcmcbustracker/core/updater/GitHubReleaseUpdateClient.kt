package com.hcmcbustracker.core.updater

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
private data class GitHubLatestReleaseDto(
    val tag_name: String = "",
    val html_url: String = "",
    val assets: List<GitHubReleaseAssetDto> = emptyList()
)

@Serializable
private data class GitHubReleaseAssetDto(
    val name: String = "",
    val browser_download_url: String = "",
    val size: Long = 0L
)

/**
 * Queries GitHub Releases API for the latest `release-manifest.json` using ETag (`If-None-Match`)
 * so `304 Not Modified` responses do not consume the unauthenticated 60 req/hr GitHub quota.
 */
@Singleton
class GitHubReleaseUpdateClient @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val json: Json
) {
    suspend fun checkForUpdate(
        currentVersionCode: Int,
        repo: String = BuildConfig.GITHUB_REPO,
        previousEtag: String? = null,
        baseApiUrl: String = GITHUB_API_BASE_URL
    ): Pair<UpdateCheckResult, String?> = withContext(Dispatchers.IO) {
        try {
            val url = "${baseApiUrl.trimEnd('/')}/repos/$repo/releases/latest"
            val reqBuilder = Request.Builder()
                .url(url)
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
            if (!previousEtag.isNullOrBlank()) {
                reqBuilder.header("If-None-Match", previousEtag)
            }

            okHttpClient.newCall(reqBuilder.build()).execute().use { response ->
                val newEtag = response.header("ETag") ?: previousEtag
                when (response.code) {
                    304 -> return@withContext UpdateCheckResult.NotModified to newEtag
                    403, 429 -> {
                        val retryAfter = response.header("Retry-After")?.toLongOrNull()
                        return@withContext UpdateCheckResult.RateLimited(retryAfter) to newEtag
                    }
                    in 200..299 -> {
                        val body = response.body?.string().orEmpty()
                        val release = json.decodeFromString<GitHubLatestReleaseDto>(body)
                        val manifestAsset = release.assets.firstOrNull {
                            it.name.equals(MANIFEST_ASSET_NAME, ignoreCase = true)
                        } ?: return@withContext UpdateCheckResult.UpToDate to newEtag

                        if (!isAllowedDownloadUrl(manifestAsset.browser_download_url, allowHttpForTest = baseApiUrl.startsWith("http://127.0.0.1") || baseApiUrl.startsWith("http://localhost"))) {
                            return@withContext UpdateCheckResult.Error("Nguồn tệp manifest không nằm trong danh sách tin cậy.") to newEtag
                        }

                        val manifestReq = Request.Builder().url(manifestAsset.browser_download_url).build()
                        okHttpClient.newCall(manifestReq).execute().use { mResp ->
                            if (!mResp.isSuccessful) {
                                return@withContext UpdateCheckResult.Error("Không thể tải thông tin bản cập nhật (HTTP ${mResp.code}).") to newEtag
                            }
                            val manifest = json.decodeFromString<ReleaseManifest>(mResp.body?.string().orEmpty())
                                .copy(releaseNotesUrl = release.html_url)

                            if (!isAllowedDownloadUrl(manifest.apkDownloadUrl, allowHttpForTest = baseApiUrl.startsWith("http://127.0.0.1") || baseApiUrl.startsWith("http://localhost"))) {
                                return@withContext UpdateCheckResult.Error("URL tải APK không hợp lệ hoặc không thuộc GitHub chính thức.") to newEtag
                            }

                            return@withContext if (manifest.versionCode > currentVersionCode) {
                                UpdateCheckResult.UpdateAvailable(
                                    manifest = manifest,
                                    isMandatory = manifest.mandatory || currentVersionCode < manifest.minSupportedVersionCode
                                ) to newEtag
                            } else {
                                UpdateCheckResult.UpToDate to newEtag
                            }
                        }
                    }
                    404 -> return@withContext UpdateCheckResult.UpToDate to newEtag
                    else -> return@withContext UpdateCheckResult.Error("Máy chủ phát hành phản hồi HTTP ${response.code}.") to newEtag
                }
            }
        } catch (e: Exception) {
            UpdateCheckResult.Error(e.localizedMessage ?: "Không thể kiểm tra cập nhật lúc này.") to previousEtag
        }
    }

    companion object {
        const val GITHUB_API_BASE_URL = "https://api.github.com"
        const val MANIFEST_ASSET_NAME = "release-manifest.json"
        val ALLOWED_HOSTS = setOf(
            "github.com",
            "api.github.com",
            "objects.githubusercontent.com",
            "release-assets.githubusercontent.com",
            "github-releases.githubusercontent.com"
        )

        fun isAllowedDownloadUrl(url: String, allowHttpForTest: Boolean = false): Boolean {
            val parsed = url.toHttpUrlOrNull() ?: return false
            if (allowHttpForTest && (parsed.host == "127.0.0.1" || parsed.host == "localhost")) {
                return true
            }
            if (!parsed.isHttps) return false
            return parsed.host.lowercase() in ALLOWED_HOSTS
        }
    }
}
