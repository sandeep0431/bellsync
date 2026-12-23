package io.github.bellsync.app.platform.preset

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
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
 * Strictly user-initiated; never runs automatically in the background.
 */
object TimetablePresetFetcher {

    const val DEFAULT_INDEX_URL =
        "https://raw.githubusercontent.com/sandeep0431/bellsync/main/timetables/index.json"

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun fetchPresetIndex(indexUrl: String = DEFAULT_INDEX_URL): Result<List<TimetablePreset>> = runCatching {
        val body = httpGet(indexUrl)
        json.decodeFromString<TimetablePresetIndex>(body).presets
    }

    fun fetchPresetContent(url: String): Result<String> = runCatching {
        httpGet(url)
    }

    private fun httpGet(urlString: String): String {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 10_000
            setRequestProperty("Accept", "application/json, text/csv, text/plain")
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) {
                error("HTTP $code while fetching preset")
            }
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
