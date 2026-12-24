package com.example.data

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

private const val TAG = "OpenMusicCatalog"
private const val AUDIUS_BASE = "https://api.audius.co/v1"
private const val AUDIUS_APP_NAME = "MelodyApp"
private const val JAMENDO_BASE = "https://api.jamendo.com/v3.0/tracks/"
private const val ITUNES_SEARCH_BASE = "https://itunes.apple.com/search"

/** Curated seed queries for authentic Ethiopian & Amharic artists spanning classics to modern hits. */
private val AMHARIC_ARTIST_SEEDS = listOf(
    "Teddy Afro" to "Amharic",
    "Aster Aweke" to "Tizita",
    "Mulatu Astatke" to "Ethio-Jazz",
    "Rophnan" to "Amharic",
    "Tilahun Gessesse" to "Tizita",
    "Mahmoud Ahmed" to "Tizita",
    "Gigi Ethiopian" to "Amharic",
    "Dawit Tsige" to "Amharic",
    "Ephrem Tamiru" to "Tizita",
    "Gossaye Tesfaye" to "Amharic",
    "Lij Michael" to "Hip-Hop",
    "Jano Band" to "Eskista",
)

/**
 * Live music catalog service modeled after open-source Spotify clone repos:
 * 1. **Amharic & Ethiopian Live Feed** (concurrent keyless iTunes Search + Audius searches for authentic tracks)
 * 2. **Audius Discovery API** (open-source protocol, zero API key, full-length MP3 streams + HD artwork)
 * 3. **Jamendo API v3.0** (`JonniTech/Spotify-Clone` / Tevify pattern, Creative Commons full-length MP3 streams)
 * 4. **iTunes Search API** (zero API key global search & preview streams, HD 600x600 artwork)
 */
class OpenMusicCatalogService {

    /**
     * Fetches live playable tracks:
     * - When [query] is blank (Home discovery), loads a rich interleaved catalog of real Amharic tracks first.
     * - When [query] is provided, searches Audius and iTunes concurrently for both Amharic and Latin queries.
     */
    suspend fun fetchDiscoverTracks(
        query: String? = null,
        limit: Int = 32,
        jamendoClientId: String? = null,
    ): List<Track> = withContext(Dispatchers.IO) {
        val collected = LinkedHashMap<String, Track>()

        // 1. Optional Jamendo API (full Creative Commons MP3s when a client_id is supplied)
        if (!jamendoClientId.isNullOrBlank()) {
            fetchJamendoTracks(
                clientId = jamendoClientId.trim(),
                query = query,
                limit = limit,
            ).forEach { collected.putIfAbsent(it.id, it) }
        }

        if (query.isNullOrBlank()) {
            // Prioritize authentic Amharic & Ethiopian music on Home discovery
            fetchAmharicTracks(limit = limit).forEach {
                collected.putIfAbsent(it.id, it)
            }
            if (collected.size < limit) {
                fetchAudiusTracks(query = null, limit = (limit - collected.size).coerceAtLeast(8)).forEach {
                    collected.putIfAbsent(it.id, it)
                }
            }
        } else {
            // Concurrent live search across Audius (full streams) + iTunes (global/Amharic catalog)
            val (itunesHits, audiusHits) = coroutineScope {
                val itunesJob = async { fetchItunesPreviewTracks(query = query, limit = limit) }
                val audiusJob = async { fetchAudiusTracks(query = query, limit = limit) }
                itunesJob.await() to audiusJob.await()
            }
            // Surface iTunes exact matches alongside Audius full-length streams
            itunesHits.forEach { collected.putIfAbsent(it.id, it) }
            audiusHits.forEach { collected.putIfAbsent(it.id, it) }
        }

        collected.values.take(limit)
    }

    /**
     * Fetches real, playable Amharic & Ethiopian music concurrently from keyless public APIs:
     * iconic & modern Amharic artists on iTunes (direct HTTPS `.m4a` + HD cover art) plus
     * full-length Amharic/Ethiopian tracks from Audius. Results are interleaved round-robin
     * so Home displays a diverse variety of artists.
     */
    suspend fun fetchAmharicTracks(limit: Int = 36): List<Track> = withContext(Dispatchers.IO) {
        val buckets = coroutineScope {
            val artistJobs = AMHARIC_ARTIST_SEEDS.map { (artistQuery, defaultGenre) ->
                async {
                    fetchItunesPreviewTracks(
                        query = artistQuery,
                        limit = 4,
                        forceLanguage = "Amharic",
                        preferredGenre = defaultGenre,
                        sourceLabel = "Amharic • Preview",
                    )
                }
            }
            val audiusAmharicJob = async {
                fetchAudiusTracks(
                    query = "amharic",
                    limit = 10,
                    forceLanguage = "Amharic",
                    sourceLabel = "Audius • Amharic",
                )
            }
            val audiusEthioJob = async {
                fetchAudiusTracks(
                    query = "ethiopian",
                    limit = 8,
                    forceLanguage = "Amharic",
                    sourceLabel = "Audius • Ethiopian",
                )
            }
            val allLists = artistJobs.awaitAll() + listOf(
                audiusAmharicJob.await(),
                audiusEthioJob.await(),
            )
            allLists
        }

        // Round-robin interleave so listeners see Teddy Afro, Aster Aweke, Mulatu, Rophnan, etc. together
        val interleaved = LinkedHashMap<String, Track>()
        val maxBucket = buckets.maxOfOrNull { it.size } ?: 0
        for (i in 0 until maxBucket) {
            for (bucket in buckets) {
                if (i < bucket.size) {
                    val track = bucket[i]
                    interleaved.putIfAbsent(track.id, track)
                    if (interleaved.size >= limit) return@withContext interleaved.values.toList()
                }
            }
        }
        Log.i(TAG, "Loaded ${interleaved.size} live Amharic/Ethiopian tracks.")
        interleaved.values.toList()
    }

    /** Extracts full-length playable tracks & HD covers from the open-source Audius API (no key needed). */
    suspend fun fetchAudiusTracks(
        query: String? = null,
        limit: Int = 20,
        forceLanguage: String? = null,
        sourceLabel: String = "Audius",
    ): List<Track> = withContext(Dispatchers.IO) {
        val url = if (query.isNullOrBlank()) {
            "$AUDIUS_BASE/tracks/trending?app_name=$AUDIUS_APP_NAME&limit=${limit.coerceIn(1, 50)}"
        } else {
            val q = URLEncoder.encode(query.trim(), "UTF-8")
            "$AUDIUS_BASE/tracks/search?query=$q&app_name=$AUDIUS_APP_NAME&limit=${limit.coerceIn(1, 50)}"
        }
        try {
            val body = httpGetJson(url) ?: return@withContext emptyList()
            val data = JSONObject(body).optJSONArray("data") ?: return@withContext emptyList()
            val list = ArrayList<Track>(data.length())
            for (i in 0 until data.length()) {
                val obj = data.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                val title = obj.optString("title").trim()
                if (id.isEmpty() || title.isEmpty()) continue
                val userObj = obj.optJSONObject("user")
                val artist = userObj?.optString("name")?.takeIf { it.isNotBlank() } ?: "Independent Artist"
                val artworkObj = obj.optJSONObject("artwork")
                val coverUrl = artworkObj?.optString("480x480")?.takeIf { it.startsWith("http") }
                    ?: artworkObj?.optString("1000x1000")?.takeIf { it.startsWith("http") }
                    ?: artworkObj?.optString("150x150")?.takeIf { it.startsWith("http") }
                val durationSec = obj.optLong("duration", 180L).coerceAtLeast(10L)
                val genre = obj.optString("genre").ifBlank {
                    if (forceLanguage == "Amharic") "Amharic" else "Pop"
                }.take(40)
                val playCount = obj.optLong("play_count", 0L).coerceAtLeast(0L)
                val likesCount = obj.optLong("favorite_count", 0L).coerceAtLeast(0L)
                val streamUrl = "$AUDIUS_BASE/tracks/$id/stream?app_name=$AUDIUS_APP_NAME"
                val isExplicit = obj.optString("mood").equals("Aggressive", ignoreCase = true)

                list.add(
                    Track(
                        id = "aud_${id.replace(Regex("[^a-zA-Z0-9_\\-]"), "").take(90)}",
                        userId = "open_catalog_audius",
                        title = title.take(120),
                        artist = artist.take(120),
                        releaseType = "Single",
                        genre = genre,
                        language = forceLanguage ?: detectLanguageFromText("$title $artist"),
                        visibility = "public",
                        status = "live",
                        explicit = isExplicit,
                        durationMs = durationSec * 1000L,
                        coverKey = coverUrl ?: "tizita",
                        streamUrl = streamUrl,
                        localAudioPath = streamUrl.take(500),
                        albumName = if (forceLanguage == "Amharic") "Ethiopian Mix" else "Audius Trending",
                        sourceName = sourceLabel,
                        playCount = playCount,
                        likesCount = likesCount,
                        bundled = true,
                    )
                )
            }
            Log.i(TAG, "Fetched ${list.size} playable tracks from Audius API (query=$query).")
            list
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Audius fetch skipped: ${e.message}")
            emptyList()
        }
    }

    /**
     * Exact Jamendo API v3.0 pattern extracted from `JonniTech/Spotify-Clone` (Tevify).
     * Requires a free client_id from https://developer.jamendo.com/.
     */
    suspend fun fetchJamendoTracks(
        clientId: String,
        query: String? = null,
        limit: Int = 25,
    ): List<Track> = withContext(Dispatchers.IO) {
        val searchParam = if (!query.isNullOrBlank()) {
            "&search=${URLEncoder.encode(query.trim(), "UTF-8")}"
        } else ""
        val url = "$JAMENDO_BASE?client_id=${URLEncoder.encode(clientId, "UTF-8")}&format=json&limit=${limit.coerceIn(1, 50)}&audioformat=mp32$searchParam"
        try {
            val body = httpGetJson(url) ?: return@withContext emptyList()
            val results = JSONObject(body).optJSONArray("results") ?: return@withContext emptyList()
            val list = ArrayList<Track>(results.length())
            for (i in 0 until results.length()) {
                val obj = results.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                val title = obj.optString("name").trim()
                val audioUrl = obj.optString("audio").trim()
                if (id.isEmpty() || title.isEmpty() || !audioUrl.startsWith("http")) continue
                val artist = obj.optString("artist_name").ifBlank { "Jamendo Artist" }
                val album = obj.optString("album_name").ifBlank { title }
                val coverUrl = obj.optString("album_image").takeIf { it.startsWith("http") }
                val durationSec = obj.optLong("duration", 180L).coerceAtLeast(10L)

                list.add(
                    Track(
                        id = "jam_${id.replace(Regex("[^a-zA-Z0-9_\\-]"), "").take(90)}",
                        userId = "open_catalog_jamendo",
                        title = title.take(120),
                        artist = artist.take(120),
                        releaseType = if (album.equals(title, true)) "Single" else "Album",
                        genre = "Indie",
                        language = detectLanguageFromText("$title $artist"),
                        visibility = "public",
                        status = "live",
                        durationMs = durationSec * 1000L,
                        coverKey = coverUrl ?: "eskista",
                        streamUrl = audioUrl,
                        localAudioPath = audioUrl.take(500),
                        albumName = album,
                        sourceName = "Jamendo",
                        playCount = 0L,
                        likesCount = 0L,
                        bundled = true,
                    )
                )
            }
            Log.i(TAG, "Fetched ${list.size} playable tracks from Jamendo API.")
            list
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Jamendo fetch skipped: ${e.message}")
            emptyList()
        }
    }

    /** Zero-key search & reliable direct HTTPS `.m4a` previews + HD 600x600 artwork via iTunes Search API. */
    suspend fun fetchItunesPreviewTracks(
        query: String,
        limit: Int = 20,
        forceLanguage: String? = null,
        preferredGenre: String? = null,
        sourceLabel: String = "Open Preview",
    ): List<Track> = withContext(Dispatchers.IO) {
        val q = URLEncoder.encode(query.trim().ifBlank { "amharic music" }, "UTF-8")
        val url = "$ITUNES_SEARCH_BASE?term=$q&media=music&entity=song&limit=${limit.coerceIn(1, 35)}"
        try {
            val body = httpGetJson(url) ?: return@withContext emptyList()
            val results = JSONObject(body).optJSONArray("results") ?: return@withContext emptyList()
            val list = ArrayList<Track>(results.length())
            for (i in 0 until results.length()) {
                val obj = results.optJSONObject(i) ?: continue
                val id = obj.optLong("trackId", 0L)
                val title = obj.optString("trackName").trim()
                val previewUrl = obj.optString("previewUrl").trim()
                if (id == 0L || title.isEmpty() || !previewUrl.startsWith("http")) continue
                val artist = obj.optString("artistName").ifBlank { "Artist" }
                val album = obj.optString("collectionName").ifBlank { title }
                val rawArt = obj.optString("artworkUrl100")
                val hdArt = rawArt.replace("100x100bb", "600x600bb").takeIf { it.startsWith("http") }
                val apiGenre = obj.optString("primaryGenreName").take(40)
                val genre = preferredGenre?.takeIf { it.isNotBlank() }
                    ?: apiGenre.ifBlank { "Amharic" }
                val durationMs = obj.optLong("trackTimeMillis", 30_000L).coerceIn(10_000L, 600_000L)

                list.add(
                    Track(
                        id = "itu_$id",
                        userId = "open_catalog_itunes",
                        title = title.take(120),
                        artist = artist.take(120),
                        releaseType = if (album.equals(title, true)) "Single" else "Album",
                        genre = genre,
                        language = forceLanguage ?: detectLanguageFromText("$title $artist"),
                        visibility = "public",
                        status = "live",
                        explicit = obj.optString("trackExplicitness").equals("explicit", true),
                        durationMs = 30_000L.coerceAtMost(durationMs),
                        coverKey = hdArt ?: "tizita",
                        streamUrl = previewUrl,
                        localAudioPath = previewUrl.take(500),
                        albumName = album,
                        sourceName = sourceLabel,
                        bundled = true,
                    )
                )
            }
            Log.i(TAG, "Fetched ${list.size} playable preview tracks from iTunes (query=$query).")
            list
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "iTunes fetch skipped: ${e.message}")
            emptyList()
        }
    }

    private fun httpGetJson(urlString: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 9_000
                readTimeout = 12_000
                requestMethod = "GET"
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "MelodyAndroid/1.1")
            }
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else {
                Log.w(TAG, "HTTP ${conn.responseCode} for $urlString")
                null
            }
        } finally {
            conn?.disconnect()
        }
    }
}
