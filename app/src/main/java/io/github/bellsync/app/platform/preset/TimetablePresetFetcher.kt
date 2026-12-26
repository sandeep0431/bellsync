package io.github.bellsync.app.platform.preset

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

@Serializable
data class TimetablePreset(
    val id: String,
    val name: String,
    val description: String = "",
    val url: String
)

@Serializable
data class TimetablePresetIndex(
    val presets: List<TimetablePreset> = emptyList()
)

/**
 * Fetches optional shared timetable presets hosted on GitHub (zero backend required).
 * Enforces HTTPS, strict host/path allowlist, disabled redirects, and a 2 MB size cap.
 */
object TimetablePresetFetcher {

    const val DEFAULT_INDEX_URL =
        "https://raw.githubusercontent.com/sandeep0431/classping/main/timetables/index.json"

    private const val ALLOWED_HOST = "raw.githubusercontent.com"
    private const val ALLOWED_PATH_PREFIX = "/sandeep0431/classping/"
    private const val MAX_RESPONSE_BYTES = 2 * 1024 * 1024 // 2 MB

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun isAllowedPresetUrl(urlString: String): Boolean {
        val url = runCatching { URL(urlString.trim()) }.getOrNull() ?: return false
        if (!url.protocol.equals("https", ignoreCase = true)) return false
        if (!url.host.equals(ALLOWED_HOST, ignoreCase = true)) return false
        if (url.userInfo != null) return false
        val path = url.path ?: return false
        if (path.contains("..")) return false
        return path.startsWith(ALLOWED_PATH_PREFIX)
    }

    fun fetchPresetIndex(indexUrl: String = DEFAULT_INDEX_URL): Result<List<TimetablePreset>> = runCatching {
        val body = httpGet(indexUrl)
        json.decodeFromString<TimetablePresetIndex>(body).presets
            .filter { isAllowedPresetUrl(it.url) }
            .take(100)
    }

    fun fetchPresetContent(url: String): Result<String> = runCatching {
        httpGet(url)
    }

    private fun httpGet(urlString: String): String {
        if (!isAllowedPresetUrl(urlString)) {
            error("Blocked untrusted preset URL")
        }
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = false
            connectTimeout = 10_000
            readTimeout = 10_000
            setRequestProperty("Accept", "application/json, text/csv, text/plain")
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) {
                error("HTTP $code while fetching preset")
            }
            val declaredLength = conn.contentLengthLong
            if (declaredLength > MAX_RESPONSE_BYTES) {
                error("Preset file exceeds 2 MB limit")
            }
            conn.inputStream.use { readBoundedUtf8(it, MAX_RESPONSE_BYTES) }
        } finally {
            conn.disconnect()
        }
    }

    internal fun readBoundedUtf8(stream: InputStream, maxBytes: Int): String {
        val buffer = ByteArray(8192)
        val out = ByteArrayOutputStream()
        var total = 0
        while (true) {
            val read = stream.read(buffer)
            if (read == -1) break
            total += read
            if (total > maxBytes) {
                error("File exceeds ${maxBytes / (1024 * 1024)} MB safety limit")
            }
            out.write(buffer, 0, read)
        }
        return out.toString(Charsets.UTF_8.name())
    }
}
