package com.example.data

import android.util.Log
import com.google.firebase.firestore.AggregateSource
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

private const val AUTO_SEEDER_TAG = "AutoYouTubeSeeder"
private const val YT_V3_BASE = "https://www.googleapis.com/youtube/v3"

data class AutoSeederBadgeState(
    val isVisible: Boolean = false,
    val isSyncing: Boolean = false,
    val totalSynced: Int = 0,
    val targetCount: Int = DEFAULT_YOUTUBE_TARGET_COUNT,
    val currentChannel: String = "",
    val completed: Boolean = false,
    val quotaExhaustedToday: Boolean = false,
)

/**
 * 100% Zero-Click, Resumable Background YouTube -> Firestore Seeder.
 *
 * - Runs automatically on startup without blocking playback or requiring user clicks.
 * - Checks Firestore `songs` aggregate count and `system/seederState` checkpoint
 *   (falling back to local DataStore if offline or unauthenticated for writes).
 * - Uses ONLY `channels.list` (1 unit) and `playlistItems.list` (1 unit / 50 videos).
 *   NEVER uses `search.list`.
 * - Writes Firestore batches of up to 500 documents with `youtubeId` as doc ID.
 */
class AutoYouTubeSeeder(
    private val db: FirebaseFirestore,
    private val importerPrefs: ImporterPrefs?,
) {
    private val running = AtomicBoolean(false)
    private val cancelled = AtomicBoolean(false)

    fun cancel() {
        cancelled.set(true)
    }

    private fun todayUtc(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date())
    }

    private fun nowIsoUtc(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date())
    }

    private fun httpGetJson(endpoint: String, params: Map<String, String>): Pair<Int, JSONObject?> {
        val query = params.entries.joinToString("&") { (k, v) ->
            "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
        }
        val url = URL("$YT_V3_BASE$endpoint?$query")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 14_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "MelodyAutoSeeder/1.0")
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.use { BufferedReader(InputStreamReader(it)).readText() }.orEmpty()
            code to runCatching { JSONObject(text) }.getOrNull()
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

    private fun decodeHtml(input: String): String = input
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&#x27;", "'")
        .replace(Regex("\\s+"), " ")
        .trim()

    private fun inferCategory(title: String, artist: String): String {
        val t = "$title $artist".lowercase()
        return when {
            t.contains("mezmur") || t.contains("gospel") || t.contains("መዝሙር") -> "Gospel"
            t.contains("tizita") || t.contains("ትዝታ") -> "Tizita"
            t.contains("oldie") || t.contains("classic") || t.contains("የድሮ") -> "Oldies"
            t.contains("eskista") || t.contains("እስክስታ") || t.contains("traditional") -> "Eskista"
            t.contains("jazz") -> "Ethio-Jazz"
            t.contains("pop") -> "Pop"
            else -> "New Releases"
        }
    }

    private fun pickThumb(thumbs: JSONObject?, videoId: String): String {
        val url = thumbs?.optJSONObject("maxres")?.optString("url").orEmpty()
            .ifBlank { thumbs?.optJSONObject("standard")?.optString("url").orEmpty() }
            .ifBlank { thumbs?.optJSONObject("high")?.optString("url").orEmpty() }
            .ifBlank { thumbs?.optJSONObject("medium")?.optString("url").orEmpty() }
            .ifBlank { thumbs?.optJSONObject("default")?.optString("url").orEmpty() }
        return if (url.startsWith("https://") && url.length <= 500) url
        else "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
    }

    private suspend fun loadCheckpoint(): TupleCheckpoint {
        val remote = runCatching {
            db.collection("system").document("seederState").get().await()
        }.getOrNull()

        val countFromServer = runCatching {
            db.collection("songs").count().get(AggregateSource.SERVER).await().count.toInt()
        }.getOrNull() ?: 0

        val local = importerPrefs?.readSeederCheckpoint() ?: LocalSeederCheckpoint()

        val remoteIdx = remote?.getLong("currentChannelIndex")?.toInt()
        val remoteToken = remote?.getString("nextPageToken")?.takeIf { it.isNotBlank() }
        val remoteTotal = remote?.getLong("totalSynced")?.toInt() ?: 0
        val remoteQuotaDate = remote?.getString("quotaExhaustedDate")?.takeIf { it.isNotBlank() }
        val playlistCache = mutableMapOf<String, String>()
        val cacheMap = remote?.get("uploadsPlaylistCache") as? Map<*, *>
        cacheMap?.forEach { (k, v) ->
            if (k is String && v is String && v.isNotBlank()) {
                playlistCache[k] = v
            }
        }

        val exhaustedSources = mutableSetOf<String>()
        val remoteExhausted = remote?.get("exhaustedSources") as? List<*>
        remoteExhausted?.forEach { item ->
            if (item is String && item.isNotBlank()) exhaustedSources.add(item)
        }

        val bestTotal = if (countFromServer > 0) countFromServer else maxOf(remoteTotal, local.totalSynced)
        val channelIdx = if (remoteIdx != null && remoteIdx >= local.currentChannelIndex) remoteIdx else local.currentChannelIndex
        val pageToken = if (remoteIdx != null && remoteIdx >= local.currentChannelIndex) remoteToken else local.nextPageToken
        // Never stay permanently stuck on completed=true if Firestore still has fewer than targetCount songs
        val completed = bestTotal >= DEFAULT_YOUTUBE_TARGET_COUNT
        val quotaDate = remoteQuotaDate ?: local.quotaExhaustedDate

        return TupleCheckpoint(
            channelIndex = channelIdx,
            nextPageToken = pageToken,
            totalSynced = bestTotal,
            completed = completed,
            quotaExhaustedDate = quotaDate,
            uploadsCache = playlistCache,
            exhaustedSources = exhaustedSources,
        )
    }

    private suspend fun saveCheckpoint(
        checkpoint: TupleCheckpoint,
        currentChannel: String,
        canWriteRemote: Boolean,
    ) {
        importerPrefs?.saveSeederCheckpoint(
            LocalSeederCheckpoint(
                currentChannelIndex = checkpoint.channelIndex,
                nextPageToken = checkpoint.nextPageToken,
                totalSynced = checkpoint.totalSynced,
                completed = checkpoint.completed,
                quotaExhaustedDate = checkpoint.quotaExhaustedDate,
            )
        )
        if (!canWriteRemote) return
        val payload = hashMapOf<String, Any?>(
            "currentChannelIndex" to checkpoint.channelIndex.coerceIn(0, 500),
            "nextPageToken" to checkpoint.nextPageToken?.take(500),
            "totalSynced" to checkpoint.totalSynced.coerceIn(0, 100_000),
            "targetCount" to DEFAULT_YOUTUBE_TARGET_COUNT,
            "completed" to checkpoint.completed,
            "quotaExhaustedDate" to checkpoint.quotaExhaustedDate?.take(32),
            "currentChannel" to currentChannel.take(160),
            "uploadsPlaylistCache" to checkpoint.uploadsCache,
            "exhaustedSources" to checkpoint.exhaustedSources.take(200),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        runCatching {
            db.collection("system").document("seederState").set(payload, SetOptions.merge()).await()
        }.onFailure { err ->
            Log.w(AUTO_SEEDER_TAG, "Checkpoint write skipped: ${err.message}")
        }
    }

    private fun resolveUploadsPlaylistId(handle: String, apiKey: String): Pair<String, String>? {
        val clean = handle.trim()
        val withAt = if (clean.startsWith("@")) clean else "@$clean"
        val attempts = if (clean.startsWith("UC") && clean.length >= 20) {
            listOf(mapOf("part" to "contentDetails,snippet", "id" to clean, "key" to apiKey))
        } else {
            listOf(
                mapOf("part" to "contentDetails,snippet", "forHandle" to withAt, "key" to apiKey),
                mapOf("part" to "contentDetails,snippet", "forUsername" to clean.removePrefix("@"), "key" to apiKey),
            )
        }
        for (params in attempts) {
            val (code, json) = runCatching { httpGetJson("/channels", params) }.getOrNull() ?: return null
            if (isQuotaExceeded(code, json)) return null
            val item = json?.optJSONArray("items")?.optJSONObject(0) ?: continue
            val uploads = item.optJSONObject("contentDetails")
                ?.optJSONObject("relatedPlaylists")
                ?.optString("uploads")
                .orEmpty()
            val title = decodeHtml(item.optJSONObject("snippet")?.optString("title").orEmpty()).ifBlank { clean }
            if (uploads.isNotBlank()) return uploads to title
        }
        return null
    }

    /**
     * Launches automatic background seeding if conditions are met:
     * - API key is configured (BuildConfig.YOUTUBE_API_KEY or saved DataStore key)
     * - Signed-in user has admin write permission for Firestore `songs`
     * - Total synced songs < 10,000 and not already exhausted today
     */
    suspend fun runIfNeeded(
        apiKey: String,
        isAdminUser: Boolean,
        channels: List<String> = DEFAULT_ETHIOPIAN_SEED_SOURCES,
        targetCount: Int = DEFAULT_YOUTUBE_TARGET_COUNT,
        forceResetQuotaFlag: Boolean = false,
        onBadgeUpdate: (AutoSeederBadgeState) -> Unit,
        onBatchCommitted: () -> Unit,
    ) = withContext(Dispatchers.IO) {
        if (!running.compareAndSet(false, true)) return@withContext
        cancelled.set(false)

        try {
            val checkpoint = loadCheckpoint()
            if (checkpoint.completed || checkpoint.totalSynced >= targetCount) {
                onBadgeUpdate(
                    AutoSeederBadgeState(
                        isVisible = false,
                        isSyncing = false,
                        totalSynced = checkpoint.totalSynced,
                        targetCount = targetCount,
                        completed = true,
                    )
                )
                return@withContext
            }

            if (!forceResetQuotaFlag && checkpoint.quotaExhaustedDate == todayUtc()) {
                onBadgeUpdate(
                    AutoSeederBadgeState(
                        isVisible = true,
                        isSyncing = false,
                        totalSynced = checkpoint.totalSynced,
                        targetCount = targetCount,
                        quotaExhaustedToday = true,
                    )
                )
                return@withContext
            }

            val cleanKey = apiKey.trim()
            if (cleanKey.isEmpty() || !isAdminUser) {
                onBadgeUpdate(AutoSeederBadgeState(isVisible = false, isSyncing = false))
                return@withContext
            }

            val exhaustedSources = checkpoint.exhaustedSources.toMutableSet()
            // Find the first unexhausted source — ensures newly added playlists/channel IDs are fetched
            var currentIdx = checkpoint.channelIndex.coerceIn(0, channels.size)
            var nextPageToken = checkpoint.nextPageToken
            if (currentIdx >= channels.size || channels.getOrNull(currentIdx) in exhaustedSources) {
                val firstRemaining = channels.indexOfFirst { it !in exhaustedSources }
                if (firstRemaining >= 0) {
                    currentIdx = firstRemaining
                    nextPageToken = null
                }
            }
            var totalSynced = checkpoint.totalSynced
            val uploadsCache = checkpoint.uploadsCache.toMutableMap()
            val pendingBatch = ArrayList<Map<String, Any>>(FIRESTORE_BATCH_LIMIT)
            val seenIds = HashSet<String>(2048)

            onBadgeUpdate(
                AutoSeederBadgeState(
                    isVisible = true,
                    isSyncing = true,
                    totalSynced = totalSynced,
                    targetCount = targetCount,
                    currentChannel = channels.getOrNull(currentIdx).orEmpty(),
                )
            )

            suspend fun refreshServerCountFallback(added: Int): Int {
                val serverCount = runCatching {
                    db.collection("songs").count().get(AggregateSource.SERVER).await().count.toInt()
                }.getOrNull()
                return if (serverCount != null && serverCount > 0) serverCount else (totalSynced + added)
            }

            suspend fun flushPending(channelLabel: String, completedFlag: Boolean, quotaDate: String?): Boolean {
                if (pendingBatch.isEmpty()) {
                    saveCheckpoint(
                        TupleCheckpoint(currentIdx, nextPageToken, totalSynced, completedFlag, quotaDate, uploadsCache, exhaustedSources),
                        currentChannel = channelLabel,
                        canWriteRemote = true,
                    )
                    return true
                }
                val chunk = pendingBatch.toList()
                pendingBatch.clear()
                return try {
                    val batch = db.batch()
                    val songsCol = db.collection("songs")
                    for (doc in chunk) {
                        val id = doc["youtubeId"] as String
                        batch.set(songsCol.document(id), doc, SetOptions.merge())
                    }
                    batch.commit().await()
                    totalSynced = refreshServerCountFallback(chunk.size)
                    val reachedGoal = completedFlag || totalSynced >= targetCount
                    saveCheckpoint(
                        TupleCheckpoint(currentIdx, nextPageToken, totalSynced, reachedGoal, quotaDate, uploadsCache, exhaustedSources),
                        currentChannel = channelLabel,
                        canWriteRemote = true,
                    )
                    onBadgeUpdate(
                        AutoSeederBadgeState(
                            isVisible = !reachedGoal,
                            isSyncing = !reachedGoal && quotaDate == null,
                            totalSynced = totalSynced,
                            targetCount = targetCount,
                            currentChannel = channelLabel,
                            completed = reachedGoal,
                            quotaExhaustedToday = quotaDate != null,
                        )
                    )
                    onBatchCommitted()
                    true
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(AUTO_SEEDER_TAG, "Batch write stopped: ${e.message}")
                    false
                }
            }

            while (currentIdx < channels.size && totalSynced + pendingBatch.size < targetCount && !cancelled.get()) {
                val source = channels[currentIdx]
                if (source in exhaustedSources) {
                    currentIdx += 1
                    nextPageToken = null
                    continue
                }
                val isDirectPlaylist = source.startsWith("PL") && source.length >= 16
                val cachedPlaylist = uploadsCache[source]
                val playlistId: String
                val channelTitle: String

                if (isDirectPlaylist) {
                    playlistId = source
                    channelTitle = "Ethiopian Playlist"
                } else if (!cachedPlaylist.isNullOrBlank()) {
                    playlistId = cachedPlaylist
                    channelTitle = source
                } else {
                    val resolved = resolveUploadsPlaylistId(source, cleanKey)
                    if (resolved == null) {
                        exhaustedSources.add(source)
                        currentIdx += 1
                        nextPageToken = null
                        delay(150L)
                        continue
                    }
                    playlistId = resolved.first
                    channelTitle = resolved.second
                    uploadsCache[source] = playlistId
                }

                onBadgeUpdate(
                    AutoSeederBadgeState(
                        isVisible = true,
                        isSyncing = true,
                        totalSynced = totalSynced + pendingBatch.size,
                        targetCount = targetCount,
                        currentChannel = channelTitle,
                    )
                )

                var reachedChannelEnd = false
                while (!reachedChannelEnd && totalSynced + pendingBatch.size < targetCount && !cancelled.get()) {
                    val params = mutableMapOf(
                        "part" to "snippet,contentDetails",
                        "playlistId" to playlistId,
                        "maxResults" to "50",
                        "key" to cleanKey,
                    )
                    if (!nextPageToken.isNullOrBlank()) params["pageToken"] = nextPageToken

                    val (code, json) = runCatching { httpGetJson("/playlistItems", params) }.getOrNull() ?: run {
                        flushPending(channelTitle, completedFlag = false, quotaDate = null)
                        return@withContext
                    }
                    if (isQuotaExceeded(code, json)) {
                        val today = todayUtc()
                        flushPending(channelTitle, completedFlag = false, quotaDate = today)
                        return@withContext
                    }
                    if (code !in 200..299 || json == null) {
                        reachedChannelEnd = true
                        break
                    }

                    val items = json.optJSONArray("items")
                    if (items == null || items.length() == 0) {
                        reachedChannelEnd = true
                        break
                    }

                    for (i in 0 until items.length()) {
                        val item = items.optJSONObject(i) ?: continue
                        val snippet = item.optJSONObject("snippet")
                        val details = item.optJSONObject("contentDetails")
                        val vid = details?.optString("videoId").orEmpty()
                            .ifBlank { snippet?.optJSONObject("resourceId")?.optString("videoId").orEmpty() }
                            .trim()
                        val title = decodeHtml(snippet?.optString("title").orEmpty())
                        if (!YOUTUBE_ID_REGEX.matches(vid)) continue
                        if (title.isBlank() || title == "Deleted video" || title == "Private video") continue
                        if (!seenIds.add(vid)) continue

                        val artist = decodeHtml(
                            snippet?.optString("videoOwnerChannelTitle").orEmpty()
                                .ifBlank { snippet?.optString("channelTitle").orEmpty() }
                                .ifBlank { channelTitle }
                        ).take(140)
                        val category = inferCategory(title, artist)
                        val publishedAt = details?.optString("videoPublishedAt").orEmpty()
                            .ifBlank { snippet?.optString("publishedAt").orEmpty() }
                            .ifBlank { nowIsoUtc() }

                        pendingBatch.add(
                            hashMapOf(
                                "youtubeId" to vid,
                                "title" to title.take(180),
                                "artist" to artist,
                                "thumbnail" to pickThumb(snippet?.optJSONObject("thumbnails"), vid),
                                "duration" to "",
                                "durationMs" to 0L,
                                "category" to category,
                                "tags" to listOf(category),
                                "publishedAt" to publishedAt.take(64),
                                "addedAt" to FieldValue.serverTimestamp(),
                                "source" to "youtube",
                                "visibility" to "public",
                            )
                        )
                        if (totalSynced + pendingBatch.size >= targetCount) break
                    }

                    val newToken = json.optString("nextPageToken").takeIf { it.isNotBlank() }
                    nextPageToken = newToken
                    if (newToken == null) reachedChannelEnd = true

                    if (pendingBatch.size >= FIRESTORE_BATCH_LIMIT || reachedChannelEnd || totalSynced + pendingBatch.size >= targetCount) {
                        if (reachedChannelEnd) {
                            exhaustedSources.add(source)
                            currentIdx += 1
                            nextPageToken = null
                        }
                        val allSourcesExhausted = channels.all { it in exhaustedSources }
                        val ok = flushPending(
                            channelLabel = channelTitle,
                            completedFlag = (totalSynced + pendingBatch.size >= targetCount) || allSourcesExhausted,
                            quotaDate = null,
                        )
                        if (!ok) return@withContext
                    }

                    delay(180L)
                }

                if (reachedChannelEnd && source !in exhaustedSources) {
                    exhaustedSources.add(source)
                    currentIdx += 1
                    nextPageToken = null
                }
            }

            val done = totalSynced >= targetCount || channels.all { it in exhaustedSources }
            if (pendingBatch.isNotEmpty() || done) {
                flushPending(
                    channelLabel = if (done) "Complete" else channels.getOrNull(currentIdx).orEmpty(),
                    completedFlag = done,
                    quotaDate = null,
                )
            }
            if (done) {
                onBadgeUpdate(
                    AutoSeederBadgeState(
                        isVisible = false,
                        isSyncing = false,
                        totalSynced = totalSynced,
                        targetCount = targetCount,
                        completed = true,
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(AUTO_SEEDER_TAG, "Auto-seeder halted cleanly: ${e.message}")
        } finally {
            running.set(false)
        }
    }

    private data class TupleCheckpoint(
        val channelIndex: Int,
        val nextPageToken: String?,
        val totalSynced: Int,
        val completed: Boolean,
        val quotaExhaustedDate: String?,
        val uploadsCache: MutableMap<String, String>,
        val exhaustedSources: MutableSet<String> = mutableSetOf(),
    )
}
