package com.example.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.atomic.AtomicBoolean

private const val YT_API_BASE = "https://www.googleapis.com/youtube/v3"

data class ResolvedYouTubeChannel(
    val channelId: String,
    val channelTitle: String,
    val uploadsPlaylistId: String,
)

private data class RawYouTubeVideo(
    val youtubeId: String,
    val title: String,
    val artist: String,
    val thumbnail: String,
    val publishedAt: String,
    var duration: String = "",
    var durationMs: Long = 0L,
    var tags: List<String> = emptyList(),
    var categoryHint: String = "",
    var skip: Boolean = false,
)

/**
 * Built-in, zero-backend YouTube -> Firestore batch importer.
 * Uses ONLY `channels.list` (1 unit), `playlistItems.list` (1 unit / 50 videos),
 * and optional `videos.list` (1 unit / 50 videos) — NEVER `search.list` (100 units).
 */
class YouTubeImporterService(
    private val db: FirebaseFirestore,
) {
    private val paused = AtomicBoolean(false)
    private val cancelled = AtomicBoolean(false)

    fun setPaused(isPaused: Boolean) {
        paused.set(isPaused)
    }

    fun cancel() {
        cancelled.set(true)
        paused.set(false)
    }

    fun resetControls() {
        paused.set(false)
        cancelled.set(false)
    }

    private fun timestampNowIso(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date())
    }

    private fun httpGetJson(
        endpoint: String,
        params: Map<String, String>,
    ): Pair<Int, JSONObject?> {
        val query = params.entries.joinToString("&") { (k, v) ->
            "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
        }
        val url = URL("$YT_API_BASE$endpoint?$query")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "MelodyAndroidImporter/1.0")
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.use { BufferedReader(InputStreamReader(it)).readText() }.orEmpty()
            val json = runCatching { JSONObject(body) }.getOrNull()
            code to json
        } finally {
            conn.disconnect()
        }
    }

    private fun isQuotaExceeded(status: Int, json: JSONObject?): Boolean {
        if (status != 403 && status != 429) return false
        val errors = json?.optJSONObject("error")?.optJSONArray("errors") ?: return false
        for (i in 0 until errors.length()) {
            val reason = errors.optJSONObject(i)?.optString("reason").orEmpty()
            if (reason == "quotaExceeded" || reason == "dailyLimitExceeded") return true
        }
        return false
    }

    private suspend fun resolveChannel(
        identifier: String,
        apiKey: String,
        onQuotaUsed: (Int) -> Unit,
        onQuotaError: () -> Unit,
        onLog: (String) -> Unit,
    ): ResolvedYouTubeChannel? = withContext(Dispatchers.IO) {
        val clean = identifier.trim()
        if (clean.isEmpty()) return@withContext null

        if (clean.startsWith("PL") && clean.length >= 16) {
            return@withContext ResolvedYouTubeChannel(
                channelId = clean,
                channelTitle = "Ethiopian Playlist",
                uploadsPlaylistId = clean,
            )
        }

        val attempts: List<Map<String, String>> = when {
            clean.startsWith("UC") && clean.length >= 20 -> listOf(
                mapOf("part" to "contentDetails,snippet", "id" to clean, "key" to apiKey)
            )
            else -> {
                val withAt = if (clean.startsWith("@")) clean else "@$clean"
                listOf(
                    mapOf("part" to "contentDetails,snippet", "forHandle" to withAt, "key" to apiKey),
                    mapOf("part" to "contentDetails,snippet", "forUsername" to clean.removePrefix("@"), "key" to apiKey),
                )
            }
        }

        for (params in attempts) {
            val (code, json) = runCatching { httpGetJson("/channels", params) }.getOrElse { err ->
                onLog("[Channel Error] $clean: ${err.message}")
                return@withContext null
            }
            onQuotaUsed(1)
            if (isQuotaExceeded(code, json)) {
                onQuotaError()
                return@withContext null
            }
            val item = json?.optJSONArray("items")?.optJSONObject(0)
            if (item != null) {
                val uploadsId = item.optJSONObject("contentDetails")
                    ?.optJSONObject("relatedPlaylists")
                    ?.optString("uploads")
                    .orEmpty()
                val title = item.optJSONObject("snippet")?.optString("title").orEmpty().ifBlank { clean }
                if (uploadsId.isNotBlank()) {
                    return@withContext ResolvedYouTubeChannel(
                        channelId = item.optString("id"),
                        channelTitle = decodeBasicHtml(title),
                        uploadsPlaylistId = uploadsId,
                    )
                }
            }
        }
        null
    }

    /**
     * Runs the full quota-efficient channel uploads sync with pause/resume, cancellation,
     * 500-document Firestore writeBatch commits, and live state updates.
     */
    suspend fun syncChannelsToFirestore(
        apiKey: String,
        channels: List<String>,
        targetCount: Int = DEFAULT_YOUTUBE_TARGET_COUNT,
        enrichDurations: Boolean = true,
        onState: (YouTubeImportState) -> Unit,
    ) = withContext(Dispatchers.IO) {
        resetControls()
        val seenIds = HashSet<String>(targetCount.coerceAtMost(12_000))
        val buffer = ArrayList<RawYouTubeVideo>(FIRESTORE_BATCH_LIMIT)
        val logs = ArrayDeque<String>()

        var currentState = YouTubeImportState(
            status = ImportRunStatus.RUNNING,
            targetCount = targetCount,
            statusMessage = "Resolving Ethiopian & Amharic YouTube channels...",
        )

        fun pushLog(entry: String) {
            if (logs.size >= 50) logs.removeFirst()
            logs.addLast(entry)
            currentState = currentState.copy(logs = logs.toList())
            onState(currentState)
        }

        fun update(transform: (YouTubeImportState) -> YouTubeImportState) {
            currentState = transform(currentState).copy(logs = logs.toList())
            onState(currentState)
        }

        suspend fun waitIfPaused(): Boolean {
            while (paused.get() && !cancelled.get()) {
                if (currentState.status != ImportRunStatus.PAUSED) {
                    update { it.copy(status = ImportRunStatus.PAUSED, statusMessage = "Paused — tap Resume to continue.") }
                }
                delay(250L)
            }
            if (cancelled.get()) return false
            if (currentState.status == ImportRunStatus.PAUSED) {
                update { it.copy(status = ImportRunStatus.RUNNING, statusMessage = "Resuming sync...") }
            }
            return true
        }

        suspend fun flushBuffer(): Boolean {
            if (buffer.isEmpty()) return true
            val batchList = buffer.toList()
            buffer.clear()

            val toWrite = if (enrichDurations && currentState.status != ImportRunStatus.QUOTA_EXCEEDED) {
                enrichVideosBatch(batchList, apiKey, onQuotaUsed = { units ->
                    update { it.copy(estimatedQuotaUnits = it.estimatedQuotaUnits + units) }
                }, onQuotaError = {
                    update { it.copy(status = ImportRunStatus.QUOTA_EXCEEDED) }
                })
            } else {
                batchList
            }

            if (toWrite.isEmpty()) return true

            return try {
                val batch = db.batch()
                val songsCol = db.collection("songs")
                for (raw in toWrite) {
                    val docRef = songsCol.document(raw.youtubeId)
                    val category = inferSongCategory(raw.title, raw.artist, raw.tags, raw.categoryHint)
                    val payload = mapOf(
                        "youtubeId" to raw.youtubeId,
                        "title" to raw.title.take(180),
                        "artist" to raw.artist.take(140),
                        "thumbnail" to raw.thumbnail.take(500),
                        "duration" to raw.duration.take(32),
                        "durationMs" to raw.durationMs.coerceIn(0L, 86_400_000L),
                        "category" to category.take(60),
                        "tags" to normalizeTags(raw.tags, category),
                        "publishedAt" to raw.publishedAt.take(64),
                        "addedAt" to FieldValue.serverTimestamp(),
                        "source" to "youtube",
                        "visibility" to "public",
                    )
                    batch.set(docRef, payload, SetOptions.merge())
                }
                batch.commit().await()
                update {
                    it.copy(
                        batchesCommitted = it.batchesCommitted + 1,
                        docsSaved = it.docsSaved + toWrite.size,
                        statusMessage = "Saved batch #${it.batchesCommitted + 1} (${it.docsSaved + toWrite.size} / $targetCount)",
                    )
                }
                pushLog("Saved ${toWrite.size} songs in batch #${currentState.batchesCommitted}")
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.WRITE, "songs")
                pushLog("[Firestore Error] ${e.message ?: "Write denied — check admin login & rules."}")
                update {
                    it.copy(
                        status = ImportRunStatus.ERROR,
                        statusMessage = "Firestore write failed: ${e.message}",
                    )
                }
                false
            }
        }

        // Phase 1: Resolve uploads playlists via channels.list (1 unit per channel)
        val resolved = ArrayList<ResolvedYouTubeChannel>()
        val cleanChannels = channels.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        pushLog("Starting sync across ${cleanChannels.size} channels (target $targetCount)...")

        for (handle in cleanChannels) {
            if (!waitIfPaused()) {
                flushBuffer()
                update { it.copy(status = ImportRunStatus.IDLE, statusMessage = "Sync stopped. Saved ${it.docsSaved} songs.") }
                return@withContext
            }
            if (currentState.status == ImportRunStatus.QUOTA_EXCEEDED) break

            update { it.copy(currentChannel = handle, statusMessage = "Resolving $handle...") }
            val ch = resolveChannel(
                identifier = handle,
                apiKey = apiKey,
                onQuotaUsed = { units -> update { it.copy(estimatedQuotaUnits = it.estimatedQuotaUnits + units) } },
                onQuotaError = {
                    update { it.copy(status = ImportRunStatus.QUOTA_EXCEEDED, statusMessage = "Daily YouTube API quota reached.") }
                    pushLog("[Quota] Daily YouTube Data API limit reached.")
                },
                onLog = ::pushLog,
            )
            if (ch != null) {
                if (resolved.none { it.channelId == ch.channelId }) {
                    resolved.add(ch)
                    update { it.copy(channelsResolved = it.channelsResolved + 1) }
                    pushLog("Resolved ${ch.channelTitle} (${ch.uploadsPlaylistId})")
                }
            } else {
                update { it.copy(channelsSkipped = it.channelsSkipped + 1) }
                pushLog("[Skipped] Could not resolve $handle")
            }
            delay(100L)
        }

        if (resolved.isEmpty()) {
            val status = if (currentState.status == ImportRunStatus.QUOTA_EXCEEDED) {
                ImportRunStatus.QUOTA_EXCEEDED
            } else {
                ImportRunStatus.ERROR
            }
            update {
                it.copy(
                    status = status,
                    statusMessage = "No channels resolved. Check your YouTube Data API v3 key.",
                )
            }
            return@withContext
        }

        // Phase 2: Paginate playlistItems.list (1 quota unit per 50 videos)
        for (channel in resolved) {
            if (currentState.songsFetched >= targetCount || currentState.status == ImportRunStatus.QUOTA_EXCEEDED) break
            update { it.copy(currentChannel = channel.channelTitle, statusMessage = "Fetching ${channel.channelTitle}...") }
            var pageToken: String? = null

            while (currentState.songsFetched < targetCount && currentState.status != ImportRunStatus.QUOTA_EXCEEDED) {
                if (!waitIfPaused()) {
                    flushBuffer()
                    update { it.copy(status = ImportRunStatus.IDLE, statusMessage = "Sync stopped. Saved ${it.docsSaved} songs.") }
                    return@withContext
                }

                val params = mutableMapOf(
                    "part" to "snippet,contentDetails",
                    "playlistId" to channel.uploadsPlaylistId,
                    "maxResults" to "50",
                    "key" to apiKey,
                )
                if (!pageToken.isNullOrBlank()) params["pageToken"] = pageToken

                val (code, json) = runCatching { httpGetJson("/playlistItems", params) }.getOrElse { err ->
                    pushLog("[Fetch Error] ${channel.channelTitle}: ${err.message}")
                    break
                }
                update { it.copy(estimatedQuotaUnits = it.estimatedQuotaUnits + 1) }

                if (isQuotaExceeded(code, json)) {
                    pushLog("[Quota] YouTube API quota exceeded — flushing pending songs...")
                    update { it.copy(status = ImportRunStatus.QUOTA_EXCEEDED, statusMessage = "Quota reached — saving buffered batch...") }
                    break
                }
                if (code !in 200..299 || json == null) {
                    val msg = json?.optJSONObject("error")?.optString("message").orEmpty().ifBlank { "HTTP $code" }
                    pushLog("[HTTP $code] ${channel.channelTitle}: $msg")
                    break
                }

                val items = json.optJSONArray("items") ?: break
                if (items.length() == 0) break

                for (i in 0 until items.length()) {
                    val item = items.optJSONObject(i) ?: continue
                    val snippet = item.optJSONObject("snippet")
                    val contentDetails = item.optJSONObject("contentDetails")
                    val videoId = contentDetails?.optString("videoId").orEmpty()
                        .ifBlank { snippet?.optJSONObject("resourceId")?.optString("videoId").orEmpty() }
                        .trim()
                    val title = decodeBasicHtml(snippet?.optString("title").orEmpty())

                    if (!YOUTUBE_ID_REGEX.matches(videoId)) continue
                    if (title.isBlank() || title == "Deleted video" || title == "Private video") continue
                    if (!seenIds.add(videoId)) {
                        update { it.copy(duplicatesSkipped = it.duplicatesSkipped + 1) }
                        continue
                    }

                    val artist = decodeBasicHtml(
                        snippet?.optString("videoOwnerChannelTitle").orEmpty()
                            .ifBlank { snippet?.optString("channelTitle").orEmpty() }
                            .ifBlank { channel.channelTitle }
                    ).take(140)
                    val thumbnail = pickThumbnailUrl(snippet?.optJSONObject("thumbnails"), videoId)
                    val publishedAt = contentDetails?.optString("videoPublishedAt").orEmpty()
                        .ifBlank { snippet?.optString("publishedAt").orEmpty() }
                        .ifBlank { timestampNowIso() }

                    buffer.add(
                        RawYouTubeVideo(
                            youtubeId = videoId,
                            title = title,
                            artist = artist,
                            thumbnail = thumbnail,
                            publishedAt = publishedAt,
                        )
                    )
                    update { it.copy(songsFetched = it.songsFetched + 1) }

                    if (buffer.size >= FIRESTORE_BATCH_LIMIT) {
                        val ok = flushBuffer()
                        if (!ok) return@withContext
                    }
                    if (currentState.songsFetched >= targetCount) break
                }

                pageToken = json.optString("nextPageToken").takeIf { it.isNotBlank() } ?: break
                delay(120L)
            }
        }

        // Flush remaining < 500 docs
        if (buffer.isNotEmpty()) {
            flushBuffer()
        }

        if (currentState.status == ImportRunStatus.QUOTA_EXCEEDED) {
            update {
                it.copy(
                    statusMessage = "Quota reached after saving ${it.docsSaved} songs (~${it.estimatedQuotaUnits} units). Resume tomorrow — duplicates are skipped.",
                )
            }
        } else if (currentState.status != ImportRunStatus.ERROR) {
            pushLog("Sync complete: ${currentState.docsSaved} songs in ${currentState.batchesCommitted} batches (~${currentState.estimatedQuotaUnits} quota units).")
            update {
                it.copy(
                    status = ImportRunStatus.COMPLETED,
                    currentChannel = "Done",
                    statusMessage = "Completed! Saved ${it.docsSaved} Amharic songs (~${it.estimatedQuotaUnits} quota units).",
                )
            }
        }
    }

    private fun enrichVideosBatch(
        videos: List<RawYouTubeVideo>,
        apiKey: String,
        onQuotaUsed: (Int) -> Unit,
        onQuotaError: () -> Unit,
    ): List<RawYouTubeVideo> {
        val byId = videos.associateBy { it.youtubeId }
        for (chunk in videos.chunked(50)) {
            val ids = chunk.joinToString(",") { it.youtubeId }
            val (code, json) = runCatching {
                httpGetJson(
                    "/videos",
                    mapOf("part" to "contentDetails,snippet,status", "id" to ids, "key" to apiKey),
                )
            }.getOrNull() ?: continue
            onQuotaUsed(1)
            if (isQuotaExceeded(code, json)) {
                onQuotaError()
                break
            }
            val items = json?.optJSONArray("items") ?: continue
            for (i in 0 until items.length()) {
                val item = items.optJSONObject(i) ?: continue
                val target = byId[item.optString("id")] ?: continue
                val status = item.optJSONObject("status")
                if (status != null && !status.optBoolean("embeddable", true)) {
                    target.skip = true
                    continue
                }
                val iso = item.optJSONObject("contentDetails")?.optString("duration").orEmpty()
                val ms = parseIsoDurationMs(iso)
                target.durationMs = ms
                target.duration = if (ms > 0L) formatDuration(ms) else iso
                val tagsArr = item.optJSONObject("snippet")?.optJSONArray("tags")
                if (tagsArr != null) {
                    target.tags = buildList {
                        for (t in 0 until tagsArr.length().coerceAtMost(20)) {
                            val tag = tagsArr.optString(t).trim().take(60)
                            if (tag.length >= 2) add(tag)
                        }
                    }
                }
            }
        }
        return videos.filterNot { it.skip }
    }

    /**
     * One-click single YouTube URL/ID importer. Uses `videos.list` (1 unit) when API key is set,
     * or YouTube's public oEmbed endpoint if the user hasn't entered an API key yet.
     */
    suspend fun importSingleYouTubeLink(
        urlOrId: String,
        apiKey: String,
        categoryOverride: String,
    ): Result<YouTubeSong> = withContext(Dispatchers.IO) {
        try {
            val videoId = extractYoutubeVideoId(urlOrId)
                ?: return@withContext Result.failure(IllegalArgumentException("Enter a valid YouTube link or video ID."))

            var title = ""
            var artist = "Ethiopian Artist"
            var thumbnail = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
            var duration = ""
            var durationMs = 0L
            var publishedAt = timestampNowIso()
            var tags = emptyList<String>()

            if (apiKey.isNotBlank()) {
                val (code, json) = httpGetJson(
                    "/videos",
                    mapOf("part" to "snippet,contentDetails", "id" to videoId, "key" to apiKey.trim()),
                )
                val item = if (code in 200..299) json?.optJSONArray("items")?.optJSONObject(0) else null
                if (item != null) {
                    val snippet = item.optJSONObject("snippet")
                    title = decodeBasicHtml(snippet?.optString("title").orEmpty())
                    artist = decodeBasicHtml(snippet?.optString("channelTitle").orEmpty()).ifBlank { artist }
                    thumbnail = pickThumbnailUrl(snippet?.optJSONObject("thumbnails"), videoId)
                    publishedAt = snippet?.optString("publishedAt").orEmpty().ifBlank { publishedAt }
                    val iso = item.optJSONObject("contentDetails")?.optString("duration").orEmpty()
                    durationMs = parseIsoDurationMs(iso)
                    duration = if (durationMs > 0L) formatDuration(durationMs) else ""
                    val tagsArr = snippet?.optJSONArray("tags")
                    if (tagsArr != null) {
                        tags = buildList {
                            for (i in 0 until tagsArr.length().coerceAtMost(20)) {
                                val t = tagsArr.optString(i).trim().take(60)
                                if (t.length >= 2) add(t)
                            }
                        }
                    }
                }
            }

            if (title.isBlank()) {
                // Keyless fallback via YouTube oEmbed metadata endpoint
                val oembedUrl = URL("https://www.youtube.com/oembed?url=https://www.youtube.com/watch?v=$videoId&format=json")
                val conn = (oembedUrl.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8_000
                    readTimeout = 8_000
                }
                try {
                    if (conn.responseCode in 200..299) {
                        val body = conn.inputStream.use { BufferedReader(InputStreamReader(it)).readText() }
                        val json = JSONObject(body)
                        title = decodeBasicHtml(json.optString("title"))
                        artist = decodeBasicHtml(json.optString("author_name")).ifBlank { artist }
                        val thumb = json.optString("thumbnail_url")
                        if (thumb.startsWith("https://")) thumbnail = thumb
                    }
                } finally {
                    conn.disconnect()
                }
            }

            if (title.isBlank()) {
                return@withContext Result.failure(IllegalStateException("Could not fetch video metadata for ID: $videoId"))
            }

            val category = if (categoryOverride.isNotBlank() && categoryOverride != "All") {
                categoryOverride
            } else {
                inferSongCategory(title, artist, tags, "")
            }

            val cleanTags = normalizeTags(tags, category)
            val payload = mapOf(
                "youtubeId" to videoId,
                "title" to title.take(180),
                "artist" to artist.take(140),
                "thumbnail" to thumbnail.take(500),
                "duration" to duration.take(32),
                "durationMs" to durationMs.coerceIn(0L, 86_400_000L),
                "category" to category.take(60),
                "tags" to cleanTags,
                "publishedAt" to publishedAt.take(64),
                "addedAt" to FieldValue.serverTimestamp(),
                "source" to "youtube",
                "visibility" to "public",
            )
            db.collection("songs").document(videoId).set(payload, SetOptions.merge()).await()

            Result.success(
                YouTubeSong(
                    id = videoId,
                    youtubeId = videoId,
                    title = title.take(180),
                    artist = artist.take(140),
                    thumbnail = thumbnail.take(500),
                    duration = duration,
                    durationMs = durationMs,
                    category = category,
                    tags = cleanTags,
                    publishedAt = publishedAt,
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "songs")
            Result.failure(e)
        }
    }

    private fun pickThumbnailUrl(thumbs: JSONObject?, videoId: String): String {
        val candidate = thumbs?.optJSONObject("maxres")?.optString("url").orEmpty()
            .ifBlank { thumbs?.optJSONObject("standard")?.optString("url").orEmpty() }
            .ifBlank { thumbs?.optJSONObject("high")?.optString("url").orEmpty() }
            .ifBlank { thumbs?.optJSONObject("medium")?.optString("url").orEmpty() }
            .ifBlank { thumbs?.optJSONObject("default")?.optString("url").orEmpty() }
        return if (candidate.startsWith("https://") && candidate.length <= 500) {
            candidate
        } else {
            "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
        }
    }

    private fun decodeBasicHtml(input: String): String = input
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&#x27;", "'")
        .replace(Regex("\\s+"), " ")
        .trim()

    private fun parseIsoDurationMs(iso: String): Long {
        val match = Regex("""^PT(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?$""").matchEntire(iso) ?: return 0L
        val h = match.groupValues[1].toLongOrNull() ?: 0L
        val m = match.groupValues[2].toLongOrNull() ?: 0L
        val s = match.groupValues[3].toLongOrNull() ?: 0L
        return ((h * 3600L) + (m * 60L) + s) * 1000L
    }

    private fun inferSongCategory(
        title: String,
        artist: String,
        tags: List<String>,
        hint: String,
    ): String {
        val text = "$title $artist ${tags.joinToString(" ")} $hint".lowercase()
        return when {
            text.contains("mezmur") || text.contains("gospel") || text.contains("መዝሙር") -> "Gospel"
            text.contains("tizita") || text.contains("ትዝታ") -> "Tizita"
            text.contains("oldie") || text.contains("classic") || text.contains("የድሮ") ||
                text.contains("197") || text.contains("198") || text.contains("199") -> "Oldies"
            text.contains("eskista") || text.contains("እስክስታ") || text.contains("traditional") -> "Eskista"
            text.contains("jazz") -> "Ethio-Jazz"
            text.contains("pop") -> "Pop"
            else -> "New Releases"
        }
    }

    private fun normalizeTags(raw: List<String>, fallbackCategory: String): List<String> {
        val cleaned = raw.map { it.trim().take(60) }.filter { it.length >= 2 }.distinct().take(20)
        return cleaned.ifEmpty { listOf(fallbackCategory) }
    }
}
