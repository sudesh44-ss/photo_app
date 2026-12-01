package com.example.photo

import com.example.photo.engine.update.GitHubUpdateManager
import com.example.photo.engine.update.UpdateConfig
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress

class GitHubUpdateManagerTest {

    @Test
    fun testSemanticVersionComparison() {
        assertTrue(GitHubUpdateManager.compareSemanticVersions("v1.2.0", "1.0") > 0)
        assertTrue(GitHubUpdateManager.compareSemanticVersions("1.10.0", "1.2.0") > 0)
        assertTrue(GitHubUpdateManager.compareSemanticVersions("2.0.0", "1.9.9") > 0)
        assertEquals(0, GitHubUpdateManager.compareSemanticVersions("v1.0.0", "1.0"))
        assertTrue(GitHubUpdateManager.compareSemanticVersions("1.2.0", "1.2.0-beta.1") > 0)
        assertTrue(GitHubUpdateManager.compareSemanticVersions("1.0.0", "1.1.0") < 0)
    }

    @Test
    fun testParseReleaseJson_ExtractsApkAssetAndMetadata() {
        val sampleJson = """
            {
              "tag_name": "v1.3.2",
              "name": "Intelligence v1.3.2",
              "draft": false,
              "html_url": "https://github.com/sudesh44-ss/photo_app/releases/tag/v1.3.2",
              "published_at": "2026-12-01T10:00:00Z",
              "body": "- Added GitHub OTA auto-updates\n- Improved UPI search",
              "assets": [
                {
                  "name": "checksums.txt",
                  "size": 128,
                  "browser_download_url": "https://example.com/checksums.txt"
                },
                {
                  "name": "app-release.apk",
                  "size": 25165824,
                  "browser_download_url": "https://example.com/app-release.apk"
                }
              ]
            }
        """.trimIndent()

        val release = GitHubUpdateManager.parseReleaseJson(sampleJson)
        assertNotNull(release)
        assertEquals("v1.3.2", release!!.tagName)
        assertEquals("1.3.2", release.versionName)
        assertEquals("Intelligence v1.3.2", release.releaseName)
        assertTrue(release.releaseNotes.contains("Improved UPI search"))
        assertEquals("app-release.apk", release.apkAssetName)
        assertEquals(25165824L, release.apkSizeBytes)
        assertEquals("https://example.com/app-release.apk", release.apkDownloadUrl)
    }

    @Test
    fun testParseReleaseJson_IgnoresDraftRelease() {
        val draftJson = """
            {
              "tag_name": "v2.0.0",
              "draft": true,
              "assets": []
            }
        """.trimIndent()
        assertNull(GitHubUpdateManager.parseReleaseJson(draftJson))
    }

    @Test
    fun testCheckLatestRelease_DetectsHigherVersionViaHttp() = runBlocking {
        var receivedAcceptHeader: String? = null
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/repos/sudesh44-ss/photo_app/releases/latest") { exchange ->
            receivedAcceptHeader = exchange.requestHeaders.getFirst("Accept")
            val body = """
                {
                  "tag_name": "v1.5.0",
                  "name": "v1.5.0 Release",
                  "draft": false,
                  "body": "Faster indexing and search",
                  "assets": [
                    {
                      "name": "Intelligence-v1.5.0.apk",
                      "size": 10485760,
                      "browser_download_url": "http://127.0.0.1:${server.address.port}/download/app.apk"
                    }
                  ]
                }
            """.trimIndent().toByteArray()
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()

        try {
            val apiUrl = "http://127.0.0.1:${server.address.port}/repos/sudesh44-ss/photo_app/releases/latest"
            val resultHigher = GitHubUpdateManager.checkLatestRelease(
                currentVersion = "1.0",
                apiUrl = apiUrl
            )
            assertEquals("application/vnd.github+json", receivedAcceptHeader)
            assertTrue(resultHigher.hasUpdate)
            assertEquals("1.5.0", resultHigher.release?.versionName)

            val resultSame = GitHubUpdateManager.checkLatestRelease(
                currentVersion = "1.5.0",
                apiUrl = apiUrl
            )
            assertFalse(resultSame.hasUpdate)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun testUpdateConfigConstants() {
        assertEquals("sudesh44-ss", UpdateConfig.GITHUB_OWNER)
        assertTrue(UpdateConfig.LATEST_RELEASE_API_URL.startsWith("https://api.github.com/repos/sudesh44-ss/"))
        assertTrue(UpdateConfig.LATEST_RELEASE_API_URL.endsWith("/releases/latest"))
        assertEquals("app_updates", UpdateConfig.UPDATE_NOTIFICATION_CHANNEL_ID)
        assertEquals("OPEN_UPDATE_DIALOG", UpdateConfig.EXTRA_OPEN_UPDATE_DIALOG)
    }
}
