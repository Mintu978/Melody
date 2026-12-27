package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

const val YOUTUBE_STREAM_PREFIX = "yt://"
const val DEFAULT_YOUTUBE_TARGET_COUNT = 10_000
const val FIRESTORE_SONG_PAGE_SIZE = 20L
const val FIRESTORE_BATCH_LIMIT = 500
const val MELODY_ADMIN_EMAIL = "randomuse978@gmail.com"

val YOUTUBE_ID_REGEX = Regex("^[a-zA-Z0-9_\\-]{6,20}$")

val AMHARIC_SONG_CATEGORIES = listOf(
    "All",
    "New Releases",
    "Tizita",
    "Oldies",
    "Gospel",
    "Eskista",
    "Ethio-Jazz",
    "Pop",
)

val DEFAULT_ETHIOPIAN_PLAYLISTS = listOf(
    "PLy65qis52RcDM0Jl39060p5p_ZYdtq4ga", // Best Ethiopian Music Collection (Nahom Records)
    "PLOBXfxVnty-F2zyqvZNtgkAqwup2hkfVY", // Most Watched Ethiopian Musics
    "PLa7cTcDG0P9MQ8lWQsvNi1E93SUF4Yt5s", // Ethiopian Slow Music Collection
    "PLSna4b0O06TlYpysONY6_r6Wank2SMCUj", // ethio old music lyrics
    "PL0i2i6_lGHZ99Rnjpbjsr9eZLQXk6aEEh", // ye bale zefen music collection
    "PLyULz33jL07Ra7ZXG-ive5RqgVFPlU2HQ", // Ethiopia Holiday Music
    "PLKgZFhWbdcgwKBlakD_MenSaWv2XAKvh-", // New 90's Ethiopian Cover Music
)

val DEFAULT_ETHIOPIAN_CHANNELS = listOf(
    // Verified exact Ethiopian Music channel IDs (channels.list by id = 1 unit each)
    "UCIWrddtm3mFj24hPRvhxgmA", // Ethiopian Music
    "UC8iFawEstpy3_FMr-OUZDRQ", // Ethiopian Music official
    "UCOKsp8tI88-sp1kMX6kunLw", // Music Ethiopia
    "UCzojQBMzRiEIuZJXM7vYgpQ", // Ethiopian Music VEVO
    "UCTSWGHOSBbcLzjpZUAQzxrQ", // imajik music
    // Major Ethiopian & Amharic music labels & channels
    "@HopeMusicEthiopia",
    "@NahomRecordsInc",
    "@MinewShewaTube",
    "@DireTube",
    "@AdmasMusic",
    "@MusicEthiopia",
    "@EthiopianMusic",
    "@KanaMusicEthiopia",
    "@BilenMusic",
    "@Yegna",
    "@ZemaTube",
    "@YaredMusic",
    "@AbolTVMusic",
    "@MulugetaMezmur",
    "@DerejeMusic",
    "@AddisZema",
    "@EthioGospel",
    "@MezmurTube",
    "@SodereMusic",
    "@EthioJazzClub",
    "@AmharicOldies",
)

/** Combined quota-efficient seed source list (playlists first, then channels). */
val DEFAULT_ETHIOPIAN_SEED_SOURCES: List<String> =
    DEFAULT_ETHIOPIAN_PLAYLISTS + DEFAULT_ETHIOPIAN_CHANNELS

/**
 * Firestore `songs/{youtubeId}` document model aligned 1:1 with `firestore.rules`.
 */
@Keep
@IgnoreExtraProperties
data class YouTubeSong(
    @DocumentId val id: String = "",
    val youtubeId: String = "",
    val title: String = "",
    val artist: String = "",
    val thumbnail: String = "",
    val duration: String = "",
    val durationMs: Long = 0L,
    val category: String = "New Releases",
    val tags: List<String> = emptyList(),
    val publishedAt: String = "",
    @ServerTimestamp val addedAt: Timestamp? = null,
    val source: String = "youtube",
    val visibility: String = "public",
) {
    val resolvedYoutubeId: String
        get() = youtubeId.ifBlank { id }

    fun toTrack(): Track {
        val vid = resolvedYoutubeId
        val safeThumb = thumbnail.takeIf { it.startsWith("https://") }
            ?: "https://i.ytimg.com/vi/$vid/hqdefault.jpg"
        return Track(
            id = "yt_$vid",
            userId = "youtube_catalog",
            title = title.ifBlank { "Untitled Track" },
            artist = artist.ifBlank { "Ethiopian Artist" },
            releaseType = "Single",
            genre = category.ifBlank { "New Releases" },
            language = "Amharic",
            visibility = visibility.ifBlank { "public" },
            status = "live",
            durationMs = durationMs.coerceAtLeast(0L),
            coverKey = safeThumb,
            streamUrl = "$YOUTUBE_STREAM_PREFIX$vid",
            albumName = category.ifBlank { "YouTube Amharic" },
            sourceName = "YouTube",
            createdAt = addedAt,
            updatedAt = addedAt,
        )
    }
}

fun Track.isYouTubeTrack(): Boolean = streamUrl?.startsWith(YOUTUBE_STREAM_PREFIX) == true

fun Track.extractTrackYouTubeId(): String? =
    streamUrl?.removePrefix(YOUTUBE_STREAM_PREFIX)?.takeIf { YOUTUBE_ID_REGEX.matches(it) }

/**
 * Extracts a validated YouTube video ID from standard URLs, shorts, embed URLs, or a raw ID.
 */
fun extractYoutubeVideoId(input: String): String? {
    val trimmed = input.trim()
    if (trimmed.isEmpty()) return null

    if (YOUTUBE_ID_REGEX.matches(trimmed) && !trimmed.contains("/") && !trimmed.contains(".")) {
        return trimmed
    }

    val patterns = listOf(
        Regex("""(?:youtube\.com/watch\?.*?[?&]?v=|youtube\.com/watch\?v=)([a-zA-Z0-9_\-]{6,20})"""),
        Regex("""youtu\.be/([a-zA-Z0-9_\-]{6,20})"""),
        Regex("""youtube\.com/(?:shorts|embed|live)/([a-zA-Z0-9_\-]{6,20})"""),
        Regex("""music\.youtube\.com/watch\?.*?v=([a-zA-Z0-9_\-]{6,20})"""),
    )
    for (pattern in patterns) {
        val candidate = pattern.find(trimmed)?.groupValues?.getOrNull(1)
        if (!candidate.isNullOrBlank() && YOUTUBE_ID_REGEX.matches(candidate)) {
            return candidate
        }
    }
    return null
}

enum class ImportRunStatus {
    IDLE,
    RUNNING,
    PAUSED,
    COMPLETED,
    QUOTA_EXCEEDED,
    ERROR,
}

data class YouTubeImportState(
    val status: ImportRunStatus = ImportRunStatus.IDLE,
    val targetCount: Int = DEFAULT_YOUTUBE_TARGET_COUNT,
    val currentChannel: String = "",
    val channelsResolved: Int = 0,
    val channelsSkipped: Int = 0,
    val songsFetched: Int = 0,
    val batchesCommitted: Int = 0,
    val docsSaved: Int = 0,
    val duplicatesSkipped: Int = 0,
    val estimatedQuotaUnits: Int = 0,
    val singleAddBusy: Boolean = false,
    val statusMessage: String = "Ready to sync Ethiopian & Amharic channels.",
    val logs: List<String> = emptyList(),
) {
    val progressFraction: Float
        get() = if (targetCount <= 0) 0f else (docsSaved.toFloat() / targetCount.toFloat()).coerceIn(0f, 1f)
}

data class YouTubePlayerState(
    val activeVideoId: String? = null,
    val isReady: Boolean = false,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val showVideoStage: Boolean = false,
    val error: String? = null,
)
