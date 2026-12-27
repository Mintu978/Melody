package com.example.data

import android.util.Log
import android.util.Xml
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

private const val TAG = "OpenMusicCatalog"
private const val AUDIUS_BASE = "https://api.audius.co/v1"
private const val AUDIUS_APP_NAME = "MelodyApp"
private const val JAMENDO_BASE = "https://api.jamendo.com/v3.0/tracks/"
private const val ARCHIVE_SEARCH_BASE = "https://archive.org/advancedsearch.php"
private const val ARCHIVE_META_BASE = "https://archive.org/metadata"
private const val COMMONS_API_BASE = "https://commons.wikimedia.org/w/api.php"
private const val ITUNES_SEARCH_BASE = "https://itunes.apple.com/search"
private const val YOUTUBE_PLAYLIST_FEED_BASE = "https://www.youtube.com/feeds/videos.xml?playlist_id="
private const val YOUTUBE_CHANNEL_FEED_BASE = "https://www.youtube.com/feeds/videos.xml?channel_id="
private const val USER_AGENT = "MelodyAndroid/1.1"

/** Full-length Internet Archive queries for authentic Ethiopian & Amharic songs/albums. */
private val ARCHIVE_AMHARIC_QUERIES = listOf(
    "Mulatu Astatke" to "Ethio-Jazz",
    "Mahmoud Ahmed" to "Tizita",
    "Tilahun Gessesse" to "Tizita",
    "Aster Aweke" to "Amharic",
    "Teddy Afro" to "Amharic",
    "Ephrem Tamiru" to "Tizita",
    "Ejigayehu Shibabaw" to "Ethio-Jazz",
    "Neway Debebe" to "Tizita",
    "Tsehaye Yohannes" to "Tizita",
    "Ethiopian music" to "Amharic",
)

/** Secondary Audius full-length queries. */
private val AUDIUS_AMHARIC_QUERIES = listOf(
    "amharic",
    "ethiopian",
    "ethio jazz",
    "tizita",
    "teddy afro",
    "rophnan",
    "kassmasse",
    "eskista",
)

/** Public Ethiopian/Amharic YouTube playlists (keyless Atom feeds). */
private val ETHIOPIAN_YOUTUBE_PLAYLIST_IDS = listOf(
    "PLy65qis52RcDM0Jl39060p5p_ZYdtq4ga", // Best Ethiopian Music Collection (Nahom Records)
    "PLOBXfxVnty-F2zyqvZNtgkAqwup2hkfVY", // Most Watched Ethiopian Musics
    "PLa7cTcDG0P9MQ8lWQsvNi1E93SUF4Yt5s", // Ethiopian Slow Music Collection
    "PLSna4b0O06TlYpysONY6_r6Wank2SMCUj", // ethio old music lyrics
    "PL0i2i6_lGHZ99Rnjpbjsr9eZLQXk6aEEh", // ye bale zefen music collection
    "PLyULz33jL07Ra7ZXG-ive5RqgVFPlU2HQ", // Ethiopia Holiday Music
    "PLKgZFhWbdcgwKBlakD_MenSaWv2XAKvh-", // New 90's Ethiopian Cover Music
)

/** Major Ethiopian YouTube music channels (keyless Atom feeds). */
private val ETHIOPIAN_YOUTUBE_CHANNEL_IDS = listOf(
    "UCIWrddtm3mFj24hPRvhxgmA", // Ethiopian Music
    "UC8iFawEstpy3_FMr-OUZDRQ", // Ethiopian Music official
    "UCOKsp8tI88-sp1kMX6kunLw", // Music Ethiopia
    "UCzojQBMzRiEIuZJXM7vYgpQ", // Ethiopian Music VEVO
    "UCTSWGHOSBbcLzjpZUAQzxrQ", // imajik music
)

/** Seed queries for iTunes preview fallback covering iconic classic & modern Ethiopian artists. */
private val ITUNES_AMHARIC_FALLBACK_SEEDS = listOf(
    "Teddy Afro" to "Amharic",
    "Aster Aweke" to "Tizita",
    "Tilahun Gessesse" to "Tizita",
    "Mahmoud Ahmed" to "Tizita",
    "Mulatu Astatke" to "Ethio-Jazz",
    "Rophnan" to "Amharic",
    "Dawit Tsige" to "Amharic",
    "Gossaye Tesfaye" to "Amharic",
    "Ephrem Tamiru" to "Tizita",
    "Ejigayehu Shibabaw" to "Ethio-Jazz",
    "Jano Band" to "Eskista",
    "Kassmasse" to "Amharic",
    "Yohana" to "Amharic",
    "Veronica Adane" to "Amharic",
    "Tsehaye Yohannes" to "Tizita",
    "Neway Debebe" to "Tizita",
    "Hamelmal Abate" to "Tizita",
    "Zeritu Kebede" to "Amharic",
    "Haile Roots" to "Reggae",
    "Sami Dan" to "Reggae",
    "Tamirat Desta" to "Tizita",
    "Lij Michael" to "Hip-Hop",
    "Kuku Sebsebe" to "Tizita",
    "Abush Zekele" to "Eskista",
    "Girma Tefera" to "Tizita",
    "Getish Mamo" to "Eskista",
)

/**
 * Multi-source open music catalog prioritizing **FULL-LENGTH** playable songs:
 * 1. **Internet Archive Audio API** (keyless, full-length MP3s & album art)
 * 2. **Audius Discovery API** (keyless, full-length 320 kbps MP3s & HD artwork)
 * 3. **Wikimedia Commons Audio API** (keyless, full-length open Ethiopian/Amharic audio)
 * 4. **YouTube Ethiopian Playlists & Channels (Atom Feeds)** (live curated catalog + automatic audio resolution)
 * 5. **Jamendo API v3.0** (`JonniTech/Spotify-Clone` / Tevify pattern, full-length CC MP3s when `clientId` supplied)
 * 6. **iTunes Search API** (secondary fallback, clearly labeled `Preview (30s)`)
 */
class OpenMusicCatalogService {

    /**
     * Fetches playable tracks across multiple independent sources, always ranking
     * **full-length** songs ahead of 30-second previews.
     */
    suspend fun fetchDiscoverTracks(
        query: String? = null,
        limit: Int = 120,
        jamendoClientId: String? = null,
    ): List<Track> = withContext(Dispatchers.IO) {
        val fullLength = LinkedHashMap<String, Track>()
        val previews = LinkedHashMap<String, Track>()

        if (!jamendoClientId.isNullOrBlank()) {
            fetchJamendoTracks(
                clientId = jamendoClientId.trim(),
                query = query,
                limit = 16,
            ).forEach { fullLength.putIfAbsent(it.id, it) }
        }

        if (query.isNullOrBlank()) {
            fetchAmharicTracks(limit = limit).forEach { track ->
                if (track.sourceName.orEmpty().contains("Preview", ignoreCase = true)) {
                    previews.putIfAbsent(track.id, track)
                } else {
                    fullLength.putIfAbsent(track.id, track)
                }
            }
        } else {
            val (archiveHits, audiusHits, commonsHits, itunesHits) = coroutineScope {
                val archiveJob = async { fetchArchiveTracks(query = query, maxItems = 4, maxTracksPerItem = 3) }
                val audiusJob = async { fetchAudiusTracks(query = query, limit = 16) }
                val commonsJob = async { fetchWikimediaAudioTracks(query = query, limit = 6) }
                val itunesJob = async { fetchItunesPreviewTracks(query = query, limit = 12, sourceLabel = "Preview (30s)") }
                listOf(archiveJob.await(), audiusJob.await(), commonsJob.await(), itunesJob.await())
            }
            interleaveLists(listOf(archiveHits, audiusHits, commonsHits)).forEach {
                fullLength.putIfAbsent(it.id, it)
            }
            itunesHits.forEach { previews.putIfAbsent(it.id, it) }
        }

        (fullLength.values.toList() + previews.values.toList()).take(limit)
    }

    /**
     * Automatically loads **Ethiopian & Amharic** songs concurrently across Internet Archive,
     * Audius, Wikimedia Commons, curated Ethiopian YouTube Playlist/Channel Atom feeds, and iTunes seeds.
     */
    suspend fun fetchAmharicTracks(limit: Int = 120): List<Track> = withContext(Dispatchers.IO) {
        val (archiveBuckets, audiusBuckets, commonsTracks, ytTracks, itunesFallback) = coroutineScope {
            val archiveJob = async {
                ARCHIVE_AMHARIC_QUERIES.map { (q, genre) ->
                    async {
                        fetchArchiveTracks(
                            query = q,
                            maxItems = 2,
                            maxTracksPerItem = 2,
                            forceLanguage = "Amharic",
                            preferredGenre = genre,
                        )
                    }
                }.awaitAll()
            }
            val audiusJob = async {
                AUDIUS_AMHARIC_QUERIES.map { q ->
                    async {
                        fetchAudiusTracks(
                            query = q,
                            limit = 8,
                            forceLanguage = "Amharic",
                            sourceLabel = "Audius • Full",
                        )
                    }
                }.awaitAll()
            }
            val commonsJob = async {
                fetchWikimediaAudioTracks(query = "Ethiopia music", limit = 6, forceLanguage = "Amharic")
            }
            val ytFeedJob = async {
                fetchEthiopianYoutubeFeeds()
            }
            val itunesJob = async {
                ITUNES_AMHARIC_FALLBACK_SEEDS.map { (artist, genre) ->
                    async {
                        fetchItunesPreviewTracks(
                            query = artist,
                            limit = 2,
                            forceLanguage = "Amharic",
                            preferredGenre = genre,
                            sourceLabel = "Preview (30s)",
                        )
                    }
                }.awaitAll().flatten()
            }
            Quint(archiveJob.await(), audiusJob.await(), commonsJob.await(), ytFeedJob.await(), itunesJob.await())
        }

        val archiveInterleaved = interleaveLists(archiveBuckets)
        val audiusInterleaved = interleaveLists(audiusBuckets)

        val primaryFull = interleaveLists(
            listOf(archiveInterleaved, audiusInterleaved, commonsTracks)
        ).distinctBy { it.id }

        val result = LinkedHashMap<String, Track>()
        primaryFull.forEach { result.putIfAbsent(it.id, it) }
        ytTracks.forEach {
            if (result.size < limit) result.putIfAbsent(it.id, it)
        }
        itunesFallback.forEach {
            if (result.size < limit) result.putIfAbsent(it.id, it)
        }
        Log.i(
            TAG,
            "Auto-fetched Amharic catalog: archive=${archiveInterleaved.size}, audius=${audiusInterleaved.size}, commons=${commonsTracks.size}, ytFeeds=${ytTracks.size}, previews=${itunesFallback.size}",
        )
        result.values.take(limit)
    }

    /**
     * Resolves a direct playable audio URL for catalog items (such as curated YouTube playlist/channel entries)
     * by checking Internet Archive, Audius, and iTunes concurrently.
     */
    suspend fun findPlayableStreamFor(title: String, artist: String): String? = withContext(Dispatchers.IO) {
        val cleanedTitle = cleanSearchTitle(title).replace(" - ", " ").replace(Regex("\\s+"), " ").trim()
        val isGenericChannel = Regex("""\b(tube|records|official|vevo|entertainment|music|channel)\b""", RegexOption.IGNORE_CASE)
            .containsMatchIn(artist)
        val query = if (title.contains(" - ") || isGenericChannel) {
            cleanedTitle
        } else {
            listOf(cleanedTitle, artist).filter { it.isNotBlank() }.joinToString(" ")
        }.take(80)
        if (query.isBlank()) return@withContext null

        val (archive, audius, itunes) = coroutineScope {
            val a = async { fetchArchiveTracks(query = query, maxItems = 1, maxTracksPerItem = 2) }
            val b = async { fetchAudiusTracks(query = query, limit = 3) }
            val c = async { fetchItunesPreviewTracks(query = query, limit = 3) }
            Triple(a.await(), b.await(), c.await())
        }
        archive.firstOrNull { !it.streamUrl.isNullOrBlank() }?.streamUrl
            ?: audius.firstOrNull { !it.streamUrl.isNullOrBlank() }?.streamUrl
            ?: itunes.firstOrNull { !it.streamUrl.isNullOrBlank() }?.streamUrl
    }

    private suspend fun fetchEthiopianYoutubeFeeds(): List<Track> = coroutineScope {
        val playlistJobs = ETHIOPIAN_YOUTUBE_PLAYLIST_IDS.map { id ->
            async { fetchAtomFeedTracks("$YOUTUBE_PLAYLIST_FEED_BASE$id", sourceTag = "Ethiopian Playlist", maxItems = 5) }
        }
        val channelJobs = ETHIOPIAN_YOUTUBE_CHANNEL_IDS.map { id ->
            async { fetchAtomFeedTracks("$YOUTUBE_CHANNEL_FEED_BASE$id", sourceTag = "Ethiopian Channel", maxItems = 4) }
        }
        interleaveLists((playlistJobs + channelJobs).awaitAll())
    }

    private fun fetchAtomFeedTracks(feedUrl: String, sourceTag: String, maxItems: Int): List<Track> {
        val xmlText = httpGetText(feedUrl, accept = "application/atom+xml, application/xml, text/xml") ?: return emptyList()
        val tracks = ArrayList<Track>()
        try {
            val parser = Xml.newPullParser().apply {
                setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                setInput(StringReader(xmlText))
            }
            var inEntry = false
            var inAuthor = false
            var currentTag = ""
            var videoId = ""
            var rawTitle = ""
            var authorName = ""
            var thumbUrl = ""

            var eventType = parser.eventType
            while (eventType != XmlPullParser.END_DOCUMENT && tracks.size < maxItems) {
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        val name = parser.name.orEmpty()
                        currentTag = name
                        when (name) {
                            "entry" -> {
                                inEntry = true
                                videoId = ""
                                rawTitle = ""
                                authorName = ""
                                thumbUrl = ""
                            }
                            "author" -> if (inEntry) inAuthor = true
                            "media:thumbnail" -> if (inEntry && thumbUrl.isBlank()) {
                                thumbUrl = parser.getAttributeValue(null, "url").orEmpty()
                            }
                        }
                    }
                    XmlPullParser.TEXT -> if (inEntry) {
                        val text = parser.text.orEmpty().trim()
                        if (text.isNotEmpty()) {
                            when {
                                currentTag == "yt:videoId" -> videoId += text
                                currentTag == "title" -> rawTitle += text
                                currentTag == "name" && inAuthor -> authorName += text
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        when (parser.name.orEmpty()) {
                            "author" -> inAuthor = false
                            "entry" -> {
                                inEntry = false
                                if (videoId.isNotBlank() && rawTitle.isNotBlank()) {
                                    val (parsedArtist, parsedTitle) = splitArtistAndTitle(rawTitle, authorName)
                                    val cover = thumbUrl.takeIf { it.startsWith("http") }
                                        ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
                                    val inferredGenre = inferEthiopianGenre("$parsedTitle $parsedArtist")
                                    tracks.add(
                                        Track(
                                            id = "yt_${videoId.take(40)}",
                                            userId = "open_catalog_ethio_feed",
                                            title = parsedTitle.take(120),
                                            artist = parsedArtist.take(120),
                                            releaseType = "Single",
                                            genre = inferredGenre,
                                            language = "Amharic",
                                            visibility = "public",
                                            status = "live",
                                            durationMs = 215_000L,
                                            coverKey = cover,
                                            streamUrl = null,
                                            localAudioPath = null,
                                            synthSeed = inferredGenre.lowercase(),
                                            albumName = sourceTag,
                                            sourceName = sourceTag,
                                            bundled = true,
                                        )
                                    )
                                }
                            }
                        }
                        currentTag = ""
                    }
                }
                eventType = parser.next()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Atom feed parse skipped ($feedUrl): ${e.message}")
        }
        return tracks
    }

    private fun cleanSearchTitle(raw: String): String =
        raw.replace(Regex("""\s*[\(\[](?:official|audio|video|lyrics?|hd|4k|new\s+ethiopian).*?[\)\]]""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\|.*$"""), "")
            .trim()

    private fun splitArtistAndTitle(rawTitle: String, fallbackChannel: String): Pair<String, String> {
        val cleaned = cleanSearchTitle(rawTitle)
        val dashIdx = cleaned.indexOf(" - ")
        return if (dashIdx in 2..45) {
            val left = cleaned.substring(0, dashIdx).trim()
            val right = cleaned.substring(dashIdx + 3).trim().ifBlank { cleaned }
            left to right
        } else {
            fallbackChannel.ifBlank { "Ethiopian Artist" } to cleaned.ifBlank { rawTitle }
        }
    }

    private fun inferEthiopianGenre(text: String): String {
        val lower = text.lowercase()
        return when {
            "tizita" in lower || "tilahun" in lower || "mahmoud" in lower || "aster" in lower -> "Tizita"
            "eskista" in lower || "yohana" in lower || "jano" in lower || "abush" in lower -> "Eskista"
            "jazz" in lower || "mulatu" in lower || "gigi" in lower -> "Ethio-Jazz"
            "mezmur" in lower || "orthodox" in lower -> "Mezmur"
            "reggae" in lower || "haile roots" in lower || "sami dan" in lower -> "Reggae"
            "hip" in lower || "kassmasse" in lower || "lij michael" in lower || "rophnan" in lower -> "Hip-Hop"
            else -> "Amharic"
        }
    }

    /**
     * Source 1: **Internet Archive Audio API** — keyless, full-length MP3 recordings & album covers.
     */
    suspend fun fetchArchiveTracks(
        query: String,
        maxItems: Int = 3,
        maxTracksPerItem: Int = 3,
        forceLanguage: String? = null,
        preferredGenre: String? = null,
    ): List<Track> = withContext(Dispatchers.IO) {
        val lucene = "$query mediatype:audio format:MP3"
        val encodedQ = URLEncoder.encode(lucene, "UTF-8")
        val searchUrl = "$ARCHIVE_SEARCH_BASE?q=$encodedQ&fl[]=identifier&fl[]=title&fl[]=creator&rows=${(maxItems * 2).coerceIn(1, 16)}&page=1&output=json"
        try {
            val body = httpGetJson(searchUrl) ?: return@withContext emptyList()
            val docs = JSONObject(body).optJSONObject("response")?.optJSONArray("docs")
                ?: return@withContext emptyList()

            val identifiers = (0 until docs.length()).mapNotNull { i ->
                val d = docs.optJSONObject(i) ?: return@mapNotNull null
                val id = d.optString("identifier").trim()
                if (id.isEmpty()) null else Triple(
                    id,
                    d.optString("title").trim(),
                    d.optString("creator").trim(),
                )
            }.take(maxItems)

            coroutineScope {
                identifiers.map { (identifier, itemTitle, itemCreator) ->
                    async {
                        fetchArchiveItemTracks(
                            identifier = identifier,
                            itemTitle = itemTitle,
                            itemCreator = itemCreator,
                            maxTracks = maxTracksPerItem,
                            forceLanguage = forceLanguage,
                            preferredGenre = preferredGenre,
                        )
                    }
                }.awaitAll().flatten()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Archive search skipped ($query): ${e.message}")
            emptyList()
        }
    }

    private fun fetchArchiveItemTracks(
        identifier: String,
        itemTitle: String,
        itemCreator: String,
        maxTracks: Int,
        forceLanguage: String?,
        preferredGenre: String?,
    ): List<Track> {
        return try {
            val metaBody = httpGetJson("$ARCHIVE_META_BASE/$identifier") ?: return emptyList()
            val metaJson = JSONObject(metaBody)
            val files = metaJson.optJSONArray("files") ?: return emptyList()
            val coverUrl = "https://archive.org/services/img/$identifier"
            val artistFallback = itemCreator.ifBlank {
                metaJson.optJSONObject("metadata")?.optString("creator").orEmpty()
            }.ifBlank { "Ethiopian Archive Artist" }.take(120)

            val picked = ArrayList<Track>()
            for (i in 0 until files.length()) {
                if (picked.size >= maxTracks) break
                val f = files.optJSONObject(i) ?: continue
                val fileName = f.optString("name").trim()
                if (!fileName.lowercase().endsWith(".mp3")) continue
                val format = f.optString("format").lowercase()
                if (format.contains("64kbps") && picked.isNotEmpty()) continue

                val sizeBytes = f.optString("size").toLongOrNull() ?: 0L
                // Skip tiny clips (<300 KB) or massive full-album single files (>30 MB)
                if (sizeBytes in 1L..300_000L || sizeBytes > 30_000_000L) continue

                val durationMs = parseArchiveLengthMs(f.optString("length"))
                if (durationMs in 1L..35_000L) continue

                val rawTitle = f.optString("title").takeIf { it.isNotBlank() }
                    ?: fileName.substringAfterLast("/").removeSuffix(".mp3").removeSuffix(".MP3")
                        .replace("_", " ").replace(Regex("""^\d+[\.\-\s]+"""), "").trim()
                val title = rawTitle.ifBlank { itemTitle }.take(120)
                if (title.isBlank()) continue

                val trackArtist = f.optString("artist").ifBlank {
                    f.optString("creator").ifBlank { artistFallback }
                }.take(120)

                val encodedPath = fileName.split("/").joinToString("/") { segment ->
                    URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
                }
                val streamUrl = "https://archive.org/download/$identifier/$encodedPath"
                val safeId = "arc_${(identifier + "_" + fileName).hashCode().toUInt()}"

                picked.add(
                    Track(
                        id = safeId,
                        userId = "open_catalog_archive",
                        title = title,
                        artist = trackArtist,
                        releaseType = "Single",
                        genre = preferredGenre ?: if (forceLanguage == "Amharic") "Amharic" else "World",
                        language = forceLanguage ?: detectLanguageFromText("$title $trackArtist"),
                        visibility = "public",
                        status = "live",
                        durationMs = if (durationMs > 0L) durationMs else 210_000L,
                        coverKey = coverUrl,
                        streamUrl = streamUrl,
                        localAudioPath = streamUrl.take(500),
                        albumName = itemTitle.ifBlank { "Archive Collection" },
                        sourceName = "Archive • Full",
                        bundled = true,
                    )
                )
            }
            picked
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Source 2: **Audius Discovery API** — keyless, full-length 320 kbps MP3 streams & HD covers.
     */
    suspend fun fetchAudiusTracks(
        query: String? = null,
        limit: Int = 20,
        forceLanguage: String? = null,
        sourceLabel: String = "Audius • Full",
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
                val durationSec = obj.optLong("duration", 180L)
                // Only keep full-length songs (>= 45s)
                if (durationSec < 45L) continue
                val userObj = obj.optJSONObject("user")
                val artist = userObj?.optString("name")?.takeIf { it.isNotBlank() } ?: "Independent Artist"
                val artworkObj = obj.optJSONObject("artwork")
                val coverUrl = artworkObj?.optString("480x480")?.takeIf { it.startsWith("http") }
                    ?: artworkObj?.optString("1000x1000")?.takeIf { it.startsWith("http") }
                    ?: artworkObj?.optString("150x150")?.takeIf { it.startsWith("http") }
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
            list
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Audius fetch skipped: ${e.message}")
            emptyList()
        }
    }

    /**
     * Source 3: **Wikimedia Commons Audio API** — keyless full-length open-license `.ogg`/`.mp3` audio.
     */
    suspend fun fetchWikimediaAudioTracks(
        query: String,
        limit: Int = 6,
        forceLanguage: String? = null,
    ): List<Track> = withContext(Dispatchers.IO) {
        val q = URLEncoder.encode("$query filetype:audio", "UTF-8")
        val url = "$COMMONS_API_BASE?action=query&generator=search&gsrnamespace=6&gsrsearch=$q&gsrlimit=${limit.coerceIn(1, 12)}&prop=imageinfo&iiprop=url|size|mime|extmetadata&format=json"
        try {
            val body = httpGetJson(url) ?: return@withContext emptyList()
            val pages = JSONObject(body).optJSONObject("query")?.optJSONObject("pages")
                ?: return@withContext emptyList()
            val list = ArrayList<Track>()
            val keys = pages.keys()
            while (keys.hasNext()) {
                val page = pages.optJSONObject(keys.next()) ?: continue
                val infoArr = page.optJSONArray("imageinfo") ?: continue
                val info = infoArr.optJSONObject(0) ?: continue
                val audioUrl = info.optString("url").takeIf { it.startsWith("https://") } ?: continue
                val lower = audioUrl.lowercase()
                if (!lower.endsWith(".mp3") && !lower.endsWith(".ogg") && !lower.endsWith(".oga")) continue
                val sizeBytes = info.optLong("size", 0L)
                if (sizeBytes in 1L..200_000L || sizeBytes > 30_000_000L) continue

                val rawTitle = page.optString("title").removePrefix("File:")
                    .substringBeforeLast(".").replace("_", " ").trim()
                if (rawTitle.isBlank()) continue
                val extMeta = info.optJSONObject("extmetadata")
                val artist = extMeta?.optJSONObject("Artist")?.optString("value")
                    ?.replace(Regex("<[^>]*>"), "")?.trim()
                    ?.takeIf { it.isNotBlank() } ?: "Wikimedia Commons"

                list.add(
                    Track(
                        id = "wmc_${page.optLong("pageid", rawTitle.hashCode().toLong())}",
                        userId = "open_catalog_commons",
                        title = rawTitle.take(120),
                        artist = artist.take(80),
                        releaseType = "Single",
                        genre = if (forceLanguage == "Amharic") "Amharic" else "World",
                        language = forceLanguage ?: detectLanguageFromText(rawTitle),
                        visibility = "public",
                        status = "live",
                        durationMs = 180_000L,
                        coverKey = if (forceLanguage == "Amharic") "tizita" else "mezmur",
                        streamUrl = audioUrl,
                        localAudioPath = audioUrl.take(500),
                        albumName = "Open Audio Archive",
                        sourceName = "Commons • Full",
                        bundled = true,
                    )
                )
            }
            list
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Wikimedia audio fetch skipped: ${e.message}")
            emptyList()
        }
    }

    /**
     * Source 4: **Jamendo API v3.0** (`JonniTech/Spotify-Clone` / Tevify pattern) — full CC MP3s.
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
                        sourceName = "Jamendo • Full",
                        bundled = true,
                    )
                )
            }
            list
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Jamendo fetch skipped: ${e.message}")
            emptyList()
        }
    }

    /**
     * Source 5 (Secondary Fallback): **iTunes Search API** — 30-second AAC previews + HD 600x600 artwork.
     */
    suspend fun fetchItunesPreviewTracks(
        query: String,
        limit: Int = 12,
        forceLanguage: String? = null,
        preferredGenre: String? = null,
        sourceLabel: String = "Preview (30s)",
    ): List<Track> = withContext(Dispatchers.IO) {
        val q = URLEncoder.encode(query.trim().ifBlank { "amharic music" }, "UTF-8")
        val url = "$ITUNES_SEARCH_BASE?term=$q&media=music&entity=song&limit=${limit.coerceIn(1, 30)}"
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
                val genre = preferredGenre?.takeIf { it.isNotBlank() } ?: apiGenre.ifBlank { "Amharic" }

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
                        durationMs = 30_000L,
                        coverKey = hdArt ?: "tizita",
                        streamUrl = previewUrl,
                        localAudioPath = previewUrl.take(500),
                        albumName = album,
                        sourceName = sourceLabel,
                        bundled = true,
                    )
                )
            }
            list
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "iTunes fetch skipped: ${e.message}")
            emptyList()
        }
    }

    private fun parseArchiveLengthMs(raw: String): Long {
        if (raw.isBlank()) return 0L
        return if (raw.contains(":")) {
            val parts = raw.split(":").mapNotNull { it.toDoubleOrNull() }
            when (parts.size) {
                2 -> ((parts[0] * 60 + parts[1]) * 1000).toLong()
                3 -> ((parts[0] * 3600 + parts[1] * 60 + parts[2]) * 1000).toLong()
                else -> 0L
            }
        } else {
            ((raw.toDoubleOrNull() ?: 0.0) * 1000).toLong()
        }
    }

    private fun interleaveLists(lists: List<List<Track>>): List<Track> {
        val out = LinkedHashMap<String, Track>()
        val maxLen = lists.maxOfOrNull { it.size } ?: 0
        for (i in 0 until maxLen) {
            for (bucket in lists) {
                if (i < bucket.size) {
                    val t = bucket[i]
                    out.putIfAbsent(t.id, t)
                }
            }
        }
        return out.values.toList()
    }

    private fun httpGetJson(urlString: String): String? =
        httpGetText(urlString, accept = "application/json")

    private fun httpGetText(urlString: String, accept: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 9_000
                readTimeout = 13_000
                requestMethod = "GET"
                setRequestProperty("Accept", accept)
                setRequestProperty("User-Agent", USER_AGENT)
            }
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else {
                Log.w(TAG, "HTTP ${conn.responseCode} for $urlString")
                null
            }
        } catch (e: Exception) {
            Log.w(TAG, "HTTP request skipped ($urlString): ${e.message}")
            null
        } finally {
            conn?.disconnect()
        }
    }
}

private data class Quint<A, B, C, D, E>(val first: A, val second: B, val third: C, val fourth: D, val fifth: E)
