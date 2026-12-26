package io.github.bellsync.app.platform.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateCheckerTest {

    @Test
    fun comparesSemanticVersionsCorrectly() {
        assertTrue(AppUpdateChecker.isNewerVersion("v1.0.15", "1.0.14"))
        assertTrue(AppUpdateChecker.isNewerVersion("v1.1.0", "1.0.14"))
        assertTrue(AppUpdateChecker.isNewerVersion("v2.0.0", "1.9.9"))
        assertFalse(AppUpdateChecker.isNewerVersion("v1.0.14", "1.0.14"))
        assertFalse(AppUpdateChecker.isNewerVersion("v1.0.9", "1.0.14"))
        assertFalse(AppUpdateChecker.isNewerVersion("v0.9.9", "1.0.0"))
        assertFalse(AppUpdateChecker.isNewerVersion("invalid", "1.0.0"))
    }

    @Test
    fun picksMatchingAbiAndRejectsUntrustedAssetUrls() {
        val rawJson = """
            {
              "tag_name": "v1.0.15",
              "name": "BellSync v1.0.15",
              "body": "Bug fixes and improvements",
              "html_url": "https://github.com/sandeep0431/bellsync/releases/tag/v1.0.15",
              "draft": false,
              "prerelease": false,
              "assets": [
                {
                  "name": "BellSync-1.0.15-arm64-v8a-release.apk",
                  "browser_download_url": "https://evil.example.com/fake.apk"
                },
                {
                  "name": "BellSync-1.0.15-armeabi-v7a-release.apk",
                  "browser_download_url": "https://github.com/sandeep0431/bellsync/releases/download/v1.0.15/BellSync-1.0.15-armeabi-v7a-release.apk"
                }
              ]
            }
        """.trimIndent()

        val update = AppUpdateChecker.parseUpdateIfNewer(rawJson, "1.0.14", listOf("arm64-v8a", "armeabi-v7a"))
        assertNotNull(update)
        assertEquals("1.0.15", update!!.latestVersion)
        // Evil arm64 URL must be ignored; safe armeabi-v7a URL is chosen
        assertEquals(
            "https://github.com/sandeep0431/bellsync/releases/download/v1.0.15/BellSync-1.0.15-armeabi-v7a-release.apk",
            update.downloadUrl
        )

        // Same version returns null
        assertNull(AppUpdateChecker.parseUpdateIfNewer(rawJson, "1.0.15", listOf("arm64-v8a")))
    }
}
