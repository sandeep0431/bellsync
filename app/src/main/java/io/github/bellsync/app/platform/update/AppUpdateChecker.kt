package io.github.bellsync.app.platform.update

import android.os.Build
import io.github.bellsync.app.platform.preset.TimetablePresetFetcher
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL

@Serializable
data class GitHubAssetDto(
    val name: String = "",
    @SerialName("browser_download_url")
    val browserDownloadUrl: String = ""
)

@Serializable
data class GitHubReleaseDto(
    @SerialName("tag_name")
    val tagName: String = "",
    val name: String = "",
    val body: String = "",
    @SerialName("html_url")
    val htmlUrl: String = "",
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val assets: List<GitHubAssetDto> = emptyList()
)

data class AvailableUpdate(
    val latestVersion: String,
    val title: String,
    val releaseNotes: String,
    val releasePageUrl: String,
    val downloadUrl: String
)

/**
 * Checks GitHub Releases API for newer ClassPing versions without any backend server.
 * Enforces HTTPS, strict host/path allowlists, disabled redirects, and a 512 KB cap.
 */
object AppUpdateChecker {

    private const val LATEST_RELEASE_API_URL =
        "https://api.github.com/repos/sandeep0431/classping/releases/latest"
    private const val ALLOWED_DOWNLOAD_PREFIX =
        "https://github.com/sandeep0431/classping/releases/download/"
    private const val ALLOWED_RELEASE_PAGE_PREFIX =
        "https://github.com/sandeep0431/classping/releases/"
    private const val MAX_RESPONSE_BYTES = 512 * 1024

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun checkForUpdate(
        currentVersion: String,
        supportedAbis: List<String> = Build.SUPPORTED_ABIS.toList()
    ): Result<AvailableUpdate?> = runCatching {
        val raw = fetchLatestReleaseJson()
        parseUpdateIfNewer(raw, currentVersion, supportedAbis)
    }

    internal fun parseUpdateIfNewer(
        rawJson: String,
        currentVersion: String,
        supportedAbis: List<String>
    ): AvailableUpdate? {
        val release = json.decodeFromString<GitHubReleaseDto>(rawJson)
        if (release.draft || release.prerelease) return null
        if (!isNewerVersion(release.tagName, currentVersion)) return null

        val releasePage = release.htmlUrl.takeIf { isAllowedReleasePageUrl(it) }
            ?: "https://github.com/sandeep0431/classping/releases/latest"

        val matchingAssetUrl = pickMatchingApkUrl(release.assets, supportedAbis)
            ?: releasePage

        return AvailableUpdate(
            latestVersion = normalizeVersionString(release.tagName),
            title = release.name.ifBlank { "ClassPing ${release.tagName}" },
            releaseNotes = release.body.trim().take(400),
            releasePageUrl = releasePage,
            downloadUrl = matchingAssetUrl
        )
    }

    fun isNewerVersion(remoteTag: String, currentVersion: String): Boolean {
        val remote = parseVersionParts(remoteTag) ?: return false
        val local = parseVersionParts(currentVersion) ?: return false
        val maxLen = maxOf(remote.size, local.size)
        for (i in 0 until maxLen) {
            val r = remote.getOrElse(i) { 0 }
            val l = local.getOrElse(i) { 0 }
            if (r > l) return true
            if (r < l) return false
        }
        return false
    }

    internal fun normalizeVersionString(raw: String): String =
        raw.trim().removePrefix("v").removePrefix("V")

    private fun parseVersionParts(raw: String): List<Int>? {
        val core = normalizeVersionString(raw).substringBefore('-')
        if (core.isBlank()) return null
        val parts = core.split('.').map { it.toIntOrNull() ?: return null }
        return if (parts.isEmpty()) null else parts
    }

    internal fun pickMatchingApkUrl(
        assets: List<GitHubAssetDto>,
        supportedAbis: List<String>
    ): String? {
        val safeApks = assets.filter {
            it.name.endsWith(".apk", ignoreCase = true) && isAllowedDownloadUrl(it.browserDownloadUrl)
        }
        if (safeApks.isEmpty()) return null
        for (abi in supportedAbis) {
            safeApks.firstOrNull { it.name.contains(abi, ignoreCase = true) }?.let {
                return it.browserDownloadUrl
            }
        }
        return safeApks.firstOrNull()?.browserDownloadUrl
    }

    fun isAllowedDownloadUrl(url: String): Boolean {
        val trimmed = url.trim()
        return trimmed.startsWith(ALLOWED_DOWNLOAD_PREFIX) && !trimmed.contains("..")
    }

    fun isAllowedReleasePageUrl(url: String): Boolean {
        val trimmed = url.trim()
        return trimmed.startsWith(ALLOWED_RELEASE_PAGE_PREFIX) && !trimmed.contains("..")
    }

    private fun fetchLatestReleaseJson(): String {
        val conn = (URL(LATEST_RELEASE_API_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = false
            connectTimeout = 8_000
            readTimeout = 8_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "ClassPing-Android")
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) {
                error("HTTP $code while checking updates")
            }
            val declaredLength = conn.contentLengthLong
            if (declaredLength > MAX_RESPONSE_BYTES) {
                error("Update metadata exceeds safety limit")
            }
            conn.inputStream.use {
                TimetablePresetFetcher.readBoundedUtf8(it, MAX_RESPONSE_BYTES)
            }
        } finally {
            conn.disconnect()
        }
    }
}
