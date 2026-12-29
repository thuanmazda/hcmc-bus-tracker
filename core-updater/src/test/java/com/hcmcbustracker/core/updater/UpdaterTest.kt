package com.hcmcbustracker.core.updater

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

class UpdaterTest {

    private lateinit var server: MockWebServer
    private val json = Json { ignoreUnknownKeys = true }

    @Before
    fun setup() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun apkSecurityContractAcceptsValidAndRejectsTamperedOrWrongCert() {
        val validCert = "0e295cd1c24b69ddb5ef1d7cdee25622675ba0f087d495613009c91620cfa8c5"
        val validSha = "abcdef123456"

        val ok = ApkIntegrityVerifier.evaluateSecurityContract(
            actualFileSha256 = validSha,
            expectedFileSha256 = "AB:CD:EF:12:34:56",
            actualPackageName = "com.hcmcbustracker.app",
            expectedPackageName = "com.hcmcbustracker.app",
            actualVersionCode = 6L,
            currentVersionCode = 5L,
            actualCertSha256 = validCert,
            expectedCertSha256 = validCert
        )
        assertTrue(ok is ApkVerificationResult.Verified)

        val badSha = ApkIntegrityVerifier.evaluateSecurityContract(
            "deadbeef", validSha, "com.hcmcbustracker.app", "com.hcmcbustracker.app", 6L, 5L, validCert, validCert
        )
        assertTrue(badSha is ApkVerificationResult.Rejected)

        val downgrade = ApkIntegrityVerifier.evaluateSecurityContract(
            validSha, validSha, "com.hcmcbustracker.app", "com.hcmcbustracker.app", 4L, 5L, validCert, validCert
        )
        assertTrue(downgrade is ApkVerificationResult.Rejected)

        val badCert = ApkIntegrityVerifier.evaluateSecurityContract(
            validSha, validSha, "com.hcmcbustracker.app", "com.hcmcbustracker.app", 6L, 5L, "11112222", validCert
        )
        assertTrue(badCert is ApkVerificationResult.Rejected)

        val badPkg = ApkIntegrityVerifier.evaluateSecurityContract(
            validSha, validSha, "evil.app", "com.hcmcbustracker.app", 6L, 5L, validCert, validCert
        )
        assertTrue(badPkg is ApkVerificationResult.Rejected)
    }

    @Test
    fun urlAllowlistBlocksUntrustedOrPlaintextHttpHosts() {
        assertTrue(GitHubReleaseUpdateClient.isAllowedDownloadUrl("https://github.com/thuanmazda/hcmc-bus-tracker/releases/download/v1.2.1/app.apk"))
        assertTrue(GitHubReleaseUpdateClient.isAllowedDownloadUrl("https://objects.githubusercontent.com/file.apk"))
        assertFalse(GitHubReleaseUpdateClient.isAllowedDownloadUrl("http://github.com/thuanmazda/hcmc-bus-tracker/app.apk"))
        assertFalse(GitHubReleaseUpdateClient.isAllowedDownloadUrl("https://evil.example.com/app.apk"))
    }

    @Test
    fun releaseClientHandlesUpdateAvailable304AndRateLimit() = runTest {
        val client = GitHubReleaseUpdateClient(OkHttpClient(), json)
        val baseUrl = server.url("/").toString()
        val manifestUrl = "${baseUrl}release-manifest.json"

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .addHeader("ETag", "\"etag-v1\"")
                .setBody(
                    """
                    {
                      "tag_name": "v1.2.2",
                      "html_url": "${baseUrl}notes",
                      "assets": [
                        { "name": "release-manifest.json", "browser_download_url": "$manifestUrl", "size": 512 }
                      ]
                    }
                    """.trimIndent()
                )
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "versionCode": 6,
                      "versionName": "1.2.2",
                      "apkFileName": "HCMC-Bus-Tracker-v1.2.2-release.apk",
                      "apkDownloadUrl": "${baseUrl}app.apk",
                      "sha256": "abc123",
                      "changelogVi": ["Sửa lỗi"]
                    }
                    """.trimIndent()
                )
        )

        val (res1, etag1) = client.checkForUpdate(5, baseApiUrl = baseUrl)
        assertTrue(res1 is UpdateCheckResult.UpdateAvailable)
        assertEquals("\"etag-v1\"", etag1)
        assertEquals(6, (res1 as UpdateCheckResult.UpdateAvailable).manifest.versionCode)

        // 304 Not Modified
        server.enqueue(MockResponse().setResponseCode(304))
        val (res2, _) = client.checkForUpdate(5, previousEtag = etag1, baseApiUrl = baseUrl)
        assertTrue(res2 is UpdateCheckResult.NotModified)

        // 429 Rate Limit
        server.enqueue(MockResponse().setResponseCode(429).addHeader("Retry-After", "120"))
        val (res3, _) = client.checkForUpdate(5, baseApiUrl = baseUrl)
        assertTrue(res3 is UpdateCheckResult.RateLimited)
        assertEquals(120L, (res3 as UpdateCheckResult.RateLimited).retryAfterSeconds)
    }

    @Test
    fun fileSha256ComputesDeterministicDigest() {
        val temp = File.createTempFile("hcmc_sha_test", ".bin")
        try {
            temp.writeText("hcmc-bus-tracker-1.2.1")
            val sha = ApkIntegrityVerifier.computeFileSha256(temp)
            assertEquals(64, sha.length)
            assertEquals(sha, ApkIntegrityVerifier.computeFileSha256(temp))
        } finally {
            temp.delete()
        }
    }
}
