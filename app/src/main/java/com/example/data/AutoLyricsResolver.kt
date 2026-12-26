package com.example.data

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

private const val TAG = "AutoLyricsResolver"
private const val LRCLIB_BASE = "https://lrclib.net/api"
private const val LYRICS_USER_AGENT = "MelodyAndroid/1.1 (https://github.com/Mintu978/Melody)"

data class ResolvedLyricsResult(
    val language: String,
    val lyricsLrc: String,
    val lyricsGeez: String?,
    val lyricsRomanized: String?,
    val lyricsEnglish: String?,
    val source: String,
)

/**
 * Automatic synced-lyrics pipeline for tracks without embedded lyrics:
 * 1. Queries the free, keyless open-source **LRCLIB** database for exact synced `.lrc` lyrics.
 * 2. When no synced lyrics exist (common for Ethiopian/Amharic classics & indie tracks),
 *    automatically invokes **Firebase AI Logic** ([AiLyricsService]) to auto-detect the
 *    language and generate aligned Ge'ez / Romanized / English timestamped LRC lyrics.
 */
class AutoLyricsResolver(
    private val aiService: AiLyricsService,
) {
    private val cache = ConcurrentHashMap<String, ResolvedLyricsResult>()

    fun getCached(trackId: String): ResolvedLyricsResult? = cache[trackId]

    suspend fun resolveForTrack(track: Track, durationMs: Long): ResolvedLyricsResult {
        cache[track.id]?.let { return it }

        val effectiveDuration = durationMs.coerceAtLeast(track.durationMs).coerceAtLeast(30_000L)

        // Step 1: Check free keyless LRCLIB synced lyrics database
        val lrcLibHit = runCatching {
            fetchFromLrcLib(
                title = track.title,
                artist = track.artist,
                durationSec = (effectiveDuration / 1000L).toInt(),
                durationMs = effectiveDuration,
            )
        }.onFailure { err ->
            if (err is CancellationException) throw err
            Log.w(TAG, "LRCLIB lookup skipped for ${track.title}: ${err.message}")
        }.getOrNull()

        if (lrcLibHit != null) {
            cache[track.id] = lrcLibHit
            return lrcLibHit
        }

        // Step 2: Automatically analyze & generate synced lyrics using Firebase AI Logic
        Log.i(TAG, "Generating auto-synced lyrics via Firebase AI Logic for ${track.artist} - ${track.title}")
        val aiResult = aiService.autoPrepareLyricsForTrack(
            title = track.title,
            artist = track.artist,
            genre = track.genre,
            durationMs = effectiveDuration,
            existingLyrics = buildString {
                if (!track.lyricsGeez.isNullOrBlank()) appendLine(track.lyricsGeez)
                if (!track.lyricsEnglish.isNullOrBlank()) appendLine(track.lyricsEnglish)
            }.trim(),
        )
        val resolved = ResolvedLyricsResult(
            language = aiResult.detectedLanguage,
            lyricsLrc = aiResult.lyricsLrc,
            lyricsGeez = aiResult.lyricsGeez.ifBlank { null },
            lyricsRomanized = aiResult.lyricsRomanized.ifBlank { null },
            lyricsEnglish = aiResult.lyricsEnglish.ifBlank { null },
            source = "AI Synced",
        )
        cache[track.id] = resolved
        return resolved
    }

    private suspend fun fetchFromLrcLib(
        title: String,
        artist: String,
        durationSec: Int,
        durationMs: Long,
    ): ResolvedLyricsResult? = withContext(Dispatchers.IO) {
        val cleanTitle = cleanTrackTitle(title)
        val cleanArtist = artist.substringBefore(",").substringBefore("&").trim()
        if (cleanTitle.length < 2) return@withContext null

        // Exact match endpoint first
        val exactUrl = buildString {
            append("$LRCLIB_BASE/get?track_name=")
            append(URLEncoder.encode(cleanTitle, "UTF-8"))
            append("&artist_name=")
            append(URLEncoder.encode(cleanArtist, "UTF-8"))
            if (durationSec > 0) append("&duration=$durationSec")
        }
        val exactBody = httpGetJson(exactUrl)
        if (exactBody != null) {
            parseLrcLibObject(JSONObject(exactBody), durationMs)?.let { return@withContext it }
        }

        // Fallback fuzzy search endpoint
        val searchQuery = "$cleanArtist $cleanTitle".trim()
        val searchUrl = "$LRCLIB_BASE/search?q=${URLEncoder.encode(searchQuery, "UTF-8")}"
        val searchBody = httpGetJson(searchUrl) ?: return@withContext null
        val arr = JSONArray(searchBody)
        for (i in 0 until minOf(arr.length(), 5)) {
            val obj = arr.optJSONObject(i) ?: continue
            parseLrcLibObject(obj, durationMs)?.let { return@withContext it }
        }
        null
    }

    private fun parseLrcLibObject(obj: JSONObject, durationMs: Long): ResolvedLyricsResult? {
        val synced = obj.optString("syncedLyrics").takeIf { it.isNotBlank() && it != "null" }
        val plain = obj.optString("plainLyrics").takeIf { it.isNotBlank() && it != "null" }
        val raw = synced ?: plain ?: return null
        val lrc = if (synced != null && parseLrcCues(synced).isNotEmpty()) {
            synced
        } else {
            buildEvenLrcFromText(raw, durationMs)
        }
        if (parseLrcCues(lrc).isEmpty()) return null

        val plainLines = plain ?: raw.lines()
            .joinToString("\n") { it.replace(Regex("""^\[\d{1,2}:\d{2}(?:\.\d{1,3})?]\s*"""), "").trim() }
        val lang = detectLanguageFromText(plainLines)
        val hasGeez = plainLines.any { it.code in 0x1200..0x137F }

        return ResolvedLyricsResult(
            language = lang,
            lyricsLrc = lrc,
            lyricsGeez = if (hasGeez) plainLines else null,
            lyricsRomanized = null,
            lyricsEnglish = if (!hasGeez) plainLines else null,
            source = "LRCLIB Synced",
        )
    }

    private fun cleanTrackTitle(raw: String): String =
        raw.replace(Regex("""\s*[\(\[].*?[\)\]]"""), "")
            .replace(Regex("""\s*-\s*(remaster|live|audio|official|video|lyrics).*""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""^\d+[\.\-\s]+"""), "")
            .trim()

    private fun httpGetJson(urlString: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 7_000
                readTimeout = 8_000
                requestMethod = "GET"
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", LYRICS_USER_AGENT)
            }
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else null
        } finally {
            conn?.disconnect()
        }
    }
}
