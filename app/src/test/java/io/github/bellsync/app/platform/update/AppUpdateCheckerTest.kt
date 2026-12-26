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
        assertTrue(AppUpdateChecker.isNewerVersion("v1.1.1", "1.1.0"))
        assertTrue(AppUpdateChecker.isNewerVersion("v1.2.0", "1.1.0"))
        assertTrue(AppUpdateChecker.isNewerVersion("v2.0.0", "1.9.9"))
        assertFalse(AppUpdateChecker.isNewerVersion("v1.1.0", "1.1.0"))
        assertFalse(AppUpdateChecker.isNewerVersion("v1.0.14", "1.1.0"))
        assertFalse(AppUpdateChecker.isNewerVersion("v0.9.9", "1.0.0"))
        assertFalse(AppUpdateChecker.isNewerVersion("invalid", "1.0.0"))
    }

    @Test
    fun picksMatchingAbiAndRejectsUntrustedAssetUrls() {
        val rawJson = """
            {
              "tag_name": "v1.1.1",
              "name": "ClassPing v1.1.1",
              "body": "Bug fixes and improvements",
              "html_url": "https://github.com/sandeep0431/classping/releases/tag/v1.1.1",
              "draft": false,
              "prerelease": false,
              "assets": [
                {
                  "name": "ClassPing-1.1.1-arm64-v8a-release.apk",
                  "browser_download_url": "https://evil.example.com/fake.apk"
                },
                {
                  "name": "ClassPing-1.1.1-armeabi-v7a-release.apk",
                  "browser_download_url": "https://github.com/sandeep0431/classping/releases/download/v1.1.1/ClassPing-1.1.1-armeabi-v7a-release.apk"
                }
              ]
            }
        """.trimIndent()

        val update = AppUpdateChecker.parseUpdateIfNewer(rawJson, "1.1.0", listOf("arm64-v8a", "armeabi-v7a"))
        assertNotNull(update)
        assertEquals("1.1.1", update!!.latestVersion)
        assertEquals(
            "https://github.com/sandeep0431/classping/releases/download/v1.1.1/ClassPing-1.1.1-armeabi-v7a-release.apk",
            update.downloadUrl
        )

        assertNull(AppUpdateChecker.parseUpdateIfNewer(rawJson, "1.1.1", listOf("arm64-v8a")))
    }
}
