package com.example.data

import androidx.annotation.Keep
import com.example.R
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String? = null,
    val bio: String? = null,
    val photoUrl: String? = null,
    val dataSaverMode: Boolean = true,
    val networkPolicy: String = "metered_patch_ok",
    val installedCommitSha: String = CURRENT_COMMIT_SHA,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Track(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val artist: String = "",
    val featuredArtists: String? = null,
    val releaseType: String = "Single",
    val genre: String = "Tizita",
    val language: String = "Bilingual",
    val visibility: String = "public",
    val status: String = "live",
    val explicit: Boolean = false,
    val durationMs: Long = 0L,
    val bpm: Long? = null,
    val lufsTarget: Double? = -14.0,
    val coverKey: String? = "tizita",
    val localAudioPath: String? = null,
    val sha256Hash: String? = null,
    val lyricsGeez: String? = null,
    val lyricsRomanized: String? = null,
    val lyricsEnglish: String? = null,
    val lyricsLrc: String? = null,
    val lyricsOffsetMs: Long? = 0L,
    val playCount: Long = 0L,
    val likesCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    // Non-persisted helper metadata for curated built-in audio synth & open-catalog streaming tracks
    val synthSeed: String? = null,
    val bundled: Boolean = false,
    val streamUrl: String? = null,
    val albumName: String? = null,
    val sourceName: String? = null,
)

@Keep
@IgnoreExtraProperties
data class TrackComment(
    @DocumentId val id: String = "",
    val userId: String = "",
    val authorName: String = "",
    val trackId: String = "",
    val trackVisibility: String = "public",
    val body: String = "",
    val timestampMs: Long? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Playlist(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val description: String? = null,
    val trackIds: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class LikedTrack(
    @DocumentId val id: String = "",
    val userId: String = "",
    val trackId: String = "",
    val title: String = "",
    val artist: String = "",
    val coverKey: String = "tizita",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class LyricsDraft(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val language: String = "Amharic Ge'ez",
    val genre: String = "Tizita",
    val mood: String = "Romantic",
    val bpm: Long = 90L,
    val topic: String = "",
    val lyricsGeez: String? = null,
    val lyricsRomanized: String? = null,
    val lyricsEnglish: String? = null,
    val lyricsLrc: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ListeningHistoryEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val trackId: String = "",
    val title: String = "",
    val artist: String = "",
    val coverKey: String = "tizita",
    val durationMs: Long = 0L,
    @ServerTimestamp val playedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AppRelease(
    @DocumentId val id: String = "",
    val commitSha: String = "",
    val versionName: String = "",
    val versionCode: Long = 1L,
    val channel: String = "stable",
    val buildStatus: String = "success",
    val patchType: String = "bsdiff",
    val patchSizeBytes: Long = 0L,
    val fullSizeBytes: Long = 0L,
    val sha256Hash: String = "",
    val releaseNotes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

data class LyricCue(
    val timestampMs: Long,
    val text: String,
)

enum class LyricsDisplayMode(val label: String) {
    GEEZ("አማርኛ"),
    ROMANIZED("Roman"),
    ENGLISH("English"),
}

enum class AudioQualityMode {
    ORIGINAL,
    ENHANCED,
}

sealed interface DataUiState<out T> {
    data object Loading : DataUiState<Nothing>
    data class Success<T>(val data: T) : DataUiState<T>
    data class Error(val message: String) : DataUiState<Nothing>
}

data class GeneratedLyricsResult(
    val title: String,
    val language: String,
    val detectedLanguage: String,
    val genre: String,
    val mood: String,
    val bpm: Int,
    val topic: String,
    val lyricsGeez: String,
    val lyricsRomanized: String,
    val lyricsEnglish: String,
    val lyricsLrc: String,
    val sections: List<LyricSection>,
)

data class LyricSection(
    val heading: String,
    val geez: String,
    val romanized: String,
    val english: String,
)

data class PendingUploadPrefill(
    val title: String = "",
    val genre: String = "Tizita",
    val language: String = "Bilingual",
    val bpm: Int = 92,
    val lyricsGeez: String = "",
    val lyricsRomanized: String = "",
    val lyricsEnglish: String = "",
    val lyricsLrc: String = "",
    val audioUriString: String? = null,
    val localAudioPath: String? = null,
    val durationMs: Long = 0L,
    val sha256Hash: String? = null,
)

const val CURRENT_COMMIT_SHA = "c8f42a9"
const val CURRENT_VERSION_NAME = "1.1.0"
const val CURRENT_VERSION_CODE = 110L
const val TRACK_DELETE_WINDOW_MS = 24L * 60L * 60L * 1000L

/** Returns true only when the signed-in user owns the track AND it is still within 24 hours of upload. */
fun Track.canOwnerDelete(currentUserId: String, nowMs: Long = System.currentTimeMillis()): Boolean {
    if (bundled || userId != currentUserId) return false
    val createdMs = createdAt?.toDate()?.time ?: return true
    return (nowMs - createdMs) < TRACK_DELETE_WINDOW_MS
}

/** Formats remaining delete time or returns "Locked after 24h" once the window has passed. */
fun Track.deleteWindowLabel(nowMs: Long = System.currentTimeMillis()): String {
    val createdMs = createdAt?.toDate()?.time ?: return "24h left"
    val remainingMs = TRACK_DELETE_WINDOW_MS - (nowMs - createdMs)
    if (remainingMs <= 0L) return "Locked after 24h"
    val hours = remainingMs / 3_600_000L
    val mins = (remainingMs % 3_600_000L) / 60_000L
    return if (hours >= 1L) "${hours}h left" else "${mins.coerceAtLeast(1L)}m left"
}

fun coverResForKey(coverKey: String?): Int = when (coverKey?.lowercase()) {
    "eskista", "pop", "afro-pop" -> R.drawable.img_cover_eskista_1798112306261
    "mezmur", "gospel", "hip-hop", "reggae" -> R.drawable.img_cover_mezmur_1798112304454
    "studio" -> R.drawable.img_hero_studio_1798112302841
    else -> R.drawable.img_cover_tizita_1798112361102
}

/** Auto-detects the default lyric display mode from a track's detected language or script. */
fun defaultLyricsModeForTrack(track: Track): LyricsDisplayMode {
    val lang = track.language.lowercase()
    return when {
        lang == "english" -> LyricsDisplayMode.ENGLISH
        lang == "amharic" -> LyricsDisplayMode.GEEZ
        // Inspect actual LRC/lyrics characters if bilingual or unspecified
        !track.lyricsLrc.isNullOrBlank() &&
            track.lyricsLrc.any { it.code in 0x1200..0x137F } -> LyricsDisplayMode.GEEZ
        !track.lyricsEnglish.isNullOrBlank() -> LyricsDisplayMode.ENGLISH
        else -> LyricsDisplayMode.GEEZ
    }
}

/** Detects language label from text lines automatically. */
fun detectLanguageFromText(text: String): String {
    if (text.isBlank()) return "English"
    val geezCount = text.count { it.code in 0x1200..0x137F }
    val latinCount = text.count { it in 'a'..'z' || it in 'A'..'Z' }
    return when {
        geezCount > 0 && latinCount > geezCount * 2 -> "Bilingual"
        geezCount > 0 -> "Amharic"
        else -> "English"
    }
}

fun parseLrcCues(lrc: String?): List<LyricCue> {
    if (lrc.isNullOrBlank()) return emptyList()
    val regex = Regex("""\[(\d{1,2}):(\d{2})(?:\.(\d{1,3}))?]\s*(.*)""")
    return lrc.lines().mapNotNull { raw ->
        val match = regex.matchEntire(raw.trim()) ?: return@mapNotNull null
        val mins = match.groupValues[1].toLongOrNull() ?: return@mapNotNull null
        val secs = match.groupValues[2].toLongOrNull() ?: return@mapNotNull null
        val fracRaw = match.groupValues[3]
        val fracMs = when (fracRaw.length) {
            0 -> 0L
            1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
            2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
            else -> fracRaw.take(3).toLongOrNull() ?: 0L
        }
        val text = match.groupValues[4].trim()
        if (text.isBlank()) null else LyricCue(mins * 60_000L + secs * 1000L + fracMs, text)
    }.sortedBy { it.timestampMs }
}

/** Generates evenly spaced LRC cues across a track duration when plain lyrics have no timestamps. */
fun buildEvenLrcFromText(text: String, durationMs: Long): String {
    val lines = text.lines()
        .map { it.trim() }
        .filter { it.isNotBlank() && !it.startsWith("[") }
    if (lines.isEmpty()) return ""
    val safeDuration = durationMs.coerceAtLeast(lines.size * 3_500L)
    val stepMs = (safeDuration / lines.size).coerceAtLeast(1_500L)
    return lines.mapIndexed { idx, line ->
        val ts = idx * stepMs
        val min = (ts / 60_000L)
        val sec = (ts % 60_000L) / 1000L
        val cs = (ts % 1000L) / 10L
        "[%02d:%02d.%02d] %s".format(min, sec, cs, line)
    }.joinToString("\n")
}

fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "%d:%02d".format(min, sec)
}

fun formatBytes(bytes: Long): String = when {
    bytes >= 1_048_576L -> "%.1f MB".format(bytes / 1_048_576.0)
    bytes >= 1024L -> "%d KB".format(bytes / 1024L)
    else -> "$bytes B"
}

/** Curated playable starter catalog with exact 1:1 synced Amharic, Romanized, English & LRC cues. */
object MelodyCatalog {
    val genres = listOf("Amharic", "Tizita", "Eskista", "Ethio-Jazz", "Mezmur", "Pop", "Hip-Hop", "Reggae")

    val sampleTracks: List<Track> = listOf(
        Track(
            id = "melody_tizita_midnight",
            userId = "melody_curated",
            title = "Addis Midnight Tizita",
            artist = "Selamawit Bekele",
            genre = "Tizita",
            language = "Amharic",
            visibility = "public",
            status = "live",
            durationMs = 42_000L,
            bpm = 82L,
            lufsTarget = -14.0,
            coverKey = "tizita",
            synthSeed = "tizita",
            bundled = true,
            playCount = 18420L,
            likesCount = 2490L,
            lyricsGeez = listOf(
                "በሌሊት ብርሃን ውስጥ ናፍቆት ይዘምራል",
                "የአዲስ አበባ ዝናብ ቀስ ብሎ ይወርዳል",
                "ትዝታዬ አንተ ነህ፣ የልቤ መዝሙር",
                "በሩቅም ብትሆን ፍቅርህ አይርቅም ፍጹም",
                "የድሮ ትዝታችን በንፋስ ይመለሳል",
                "የሙዚቃው ድምፅ ነፍሴን ያረጋጋታል",
            ).joinToString("\n"),
            lyricsRomanized = listOf(
                "Belelit birhan wist nafkot yizemral",
                "YeAddis Abeba zinab kes bilo yiwerdal",
                "Tizitaye ante neh, yelibie mezmur",
                "Berukm bitihon fikrih ayirkm fitsum",
                "Yediro tizitachin benifas yimelesal",
                "Yemuzikaw dimts nefsien yaregagatal",
            ).joinToString("\n"),
            lyricsEnglish = listOf(
                "Inside the midnight glow nostalgia softly sings",
                "The Addis Ababa rain drifts down on quiet streets",
                "You are my Tizita, the anthem of my heart",
                "Though distance lies between us, your love never fades",
                "Our memories return upon the evening breeze",
                "And every gentle note brings peace back to my soul",
            ).joinToString("\n"),
            lyricsLrc = listOf(
                "[00:00.00] በሌሊት ብርሃን ውስጥ ናፍቆት ይዘምራል",
                "[00:07.00] የአዲስ አበባ ዝናብ ቀስ ብሎ ይወርዳል",
                "[00:14.00] ትዝታዬ አንተ ነህ፣ የልቤ መዝሙር",
                "[00:21.00] በሩቅም ብትሆን ፍቅርህ አይርቅም ፍጹም",
                "[00:28.00] የድሮ ትዝታችን በንፋስ ይመለሳል",
                "[00:35.00] የሙዚቃው ድምፅ ነፍሴን ያረጋጋታል",
            ).joinToString("\n"),
        ),
        Track(
            id = "melody_eskista_pulse",
            userId = "melody_curated",
            title = "Bole Neon Pulse",
            artist = "Dawit Girma",
            featuredArtists = "Lidiya K.",
            genre = "Eskista",
            language = "Amharic",
            visibility = "public",
            status = "live",
            durationMs = 38_000L,
            bpm = 118L,
            lufsTarget = -13.5,
            coverKey = "eskista",
            synthSeed = "eskista",
            bundled = true,
            playCount = 31940L,
            likesCount = 4812L,
            lyricsGeez = listOf(
                "ሌሊቱ ጀመረ፣ ከበሮው ይመታል",
                "እስክስታ በመብራት፣ ልባችን ይደንሳል",
                "ከቦሌ እስከ ፒያሳ ድምፃችን ይሰማል",
                "ብርሃኑ ይበራል በሰማይ ላይ እንደ ኮከብ",
                "አብረን እንዘፍናለን ዛሬ በፍቅርና በደስታ",
            ).joinToString("\n"),
            lyricsRomanized = listOf(
                "Lelitu jemere, kebero yimetal",
                "Eskista bemebrat, libachin yidensal",
                "KeBole eske Piassa dimtsachin yisemal",
                "Birhanu yiberal besemay lay ende kokeb",
                "Abren enzefnalen zare befikirna bedesta",
            ).joinToString("\n"),
            lyricsEnglish = listOf(
                "The night has come alive, the kebero drum kicks in",
                "Eskista beneath the neon lights, our hearts are racing",
                "From Bole down to Piassa our voices fill the air",
                "The skyline glows above us like a crown of stars",
                "Together we are singing in joy and fearless rhythm",
            ).joinToString("\n"),
            lyricsLrc = listOf(
                "[00:00.00] ሌሊቱ ጀመረ፣ ከበሮው ይመታል",
                "[00:07.60] እስክስታ በመብራት፣ ልባችን ይደንሳል",
                "[00:15.20] ከቦሌ እስከ ፒያሳ ድምፃችን ይሰማል",
                "[00:22.80] ብርሃኑ ይበራል በሰማይ ላይ እንደ ኮከብ",
                "[00:30.40] አብረን እንዘፍናለን ዛሬ በፍቅርና በደስታ",
            ).joinToString("\n"),
        ),
        Track(
            id = "melody_entoto_dawn",
            userId = "melody_curated",
            title = "Dawn Over Entoto",
            artist = "Hanna Tadesse",
            genre = "Mezmur",
            language = "Amharic",
            visibility = "public",
            status = "live",
            durationMs = 44_000L,
            bpm = 74L,
            lufsTarget = -14.0,
            coverKey = "mezmur",
            synthSeed = "mezmur",
            bundled = true,
            playCount = 24610L,
            likesCount = 5104L,
            lyricsGeez = listOf(
                "በማለዳ ብርሃን ሰላምህን አገኘሁ",
                "በእንጦጦ ተራራ ላይ ተስፋዬ ተወለደ",
                "ጸጋህ በዘመኔ ሁሉ አብሮኝ ይኖራል",
                "ጭጋጉ ሲገለጥ ፀሐይዋ ትወጣለች",
                "ልቤም በምስጋና አዲስ ዜማ ትዘምራለች",
            ).joinToString("\n"),
            lyricsRomanized = listOf(
                "Bemaleda birhan selamihin agenyehu",
                "BeEntoto terara lay tesfaye tewelede",
                "Tsegah bezemenie hulu abrogn yinoral",
                "Chigagu sigelit tsehaywa tiwetalech",
                "Libiem bemisgana adis zema tizemiralech",
            ).joinToString("\n"),
            lyricsEnglish = listOf(
                "In the quiet morning light I found your gentle peace",
                "High on Entoto hills my hope is born again",
                "Your grace walks beside me through every season",
                "When the valley mist lifts away the golden sun arrives",
                "And my grateful heart sings out a brand new melody",
            ).joinToString("\n"),
            lyricsLrc = listOf(
                "[00:00.00] በማለዳ ብርሃን ሰላምህን አገኘሁ",
                "[00:08.80] በእንጦጦ ተራራ ላይ ተስፋዬ ተወለደ",
                "[00:17.60] ጸጋህ በዘመኔ ሁሉ አብሮኝ ይኖራል",
                "[00:26.40] ጭጋጉ ሲገለጥ ፀሐይዋ ትወጣለች",
                "[00:35.20] ልቤም በምስጋና አዲስ ዜማ ትዘምራለች",
            ).joinToString("\n"),
        ),
        Track(
            id = "melody_skyline_flow",
            userId = "melody_curated",
            title = "Skyline Frequencies",
            artist = "Yonas & Kaleb",
            genre = "Hip-Hop",
            language = "English",
            visibility = "public",
            status = "live",
            durationMs = 36_000L,
            bpm = 96L,
            lufsTarget = -13.0,
            coverKey = "studio",
            synthSeed = "hiphop",
            bundled = true,
            playCount = 15280L,
            likesCount = 1930L,
            lyricsGeez = listOf(
                "የሌሊት ስቱዲዮው መብራት በከተማው ጭጋግ ውስጥ ያበራል",
                "እያንዳንዱ ዜማ በንጹህ ድምፅ ተቀድቷል",
                "ዋናውን ድምፅ ሳትቀይር ስምምነቱን ስማው",
                "ከሹክሹክታ እስከ መዝሙር ሁሉንም ምት እናምናለን",
            ).joinToString("\n"),
            lyricsRomanized = listOf(
                "Yelelit studiyow mebrat beketemaw chigag wist yaberal",
                "Eyandandu zema benitsuh dimts tekedtwal",
                "Wanawn dimts satkeyir simimnetun simaw",
                "Keshukshukta eske mezmur hulunm mit enaminlen",
            ).joinToString("\n"),
            lyricsEnglish = listOf(
                "Late night console glowing green beneath the city haze",
                "Every bar recorded clean across these analog waves",
                "Keep the master untouched, let the harmony breathe",
                "From a whisper to an anthem, every beat we believe",
            ).joinToString("\n"),
            lyricsLrc = listOf(
                "[00:00.00] Late night console glowing green beneath the city haze",
                "[00:09.00] Every bar recorded clean across these analog waves",
                "[00:18.00] Keep the master untouched, let the harmony breathe",
                "[00:27.00] From a whisper to an anthem, every beat we believe",
            ).joinToString("\n"),
        ),
        Track(
            id = "melody_rift_valley_breeze",
            userId = "melody_curated",
            title = "Rift Valley Horizon",
            artist = "Meron Hailu",
            genre = "Reggae",
            language = "English",
            visibility = "public",
            status = "live",
            durationMs = 40_000L,
            bpm = 78L,
            lufsTarget = -14.0,
            coverKey = "mezmur",
            synthSeed = "reggae",
            bundled = true,
            playCount = 11040L,
            likesCount = 1480L,
            lyricsGeez = listOf(
                "ሞቃታማ የሐይቅ ንፋስ በግራር ጥላ ስር ይነፍሳል",
                "የአኮስቲክ ገመዶችና የተረጋጋ ባስ እስከ ምሽት",
                "የደሴቱ ልብ ምት በከፍተኛ ሰማይ ያስተጋባል",
                "አንድ ፍቅር አንድ ዜማ ነፍሳችንን ከፍ ያደርጋል",
            ).joinToString("\n"),
            lyricsRomanized = listOf(
                "Mokatama yehayk nifas begirar tila sir yinefsal",
                "Yeakostik gemedochna yeteregaga bas eske mishit",
                "Yedesetu lib mit bekefitegna semay yastegabal",
                "And fikir and zema nefsachinin kef yadergal",
            ).joinToString("\n"),
            lyricsEnglish = listOf(
                "Warm lake breezes drifting slow past acacia shade",
                "Acoustic chords and steady bass until the colors fade",
                "Feel the island heartbeat echo through the highland sky",
                "One love, one melody, lifting every spirit high",
            ).joinToString("\n"),
            lyricsLrc = listOf(
                "[00:00.00] Warm lake breezes drifting slow past acacia shade",
                "[00:10.00] Acoustic chords and steady bass until the colors fade",
                "[00:20.00] Feel the island heartbeat echo through the highland sky",
                "[00:30.00] One love, one melody, lifting every spirit high",
            ).joinToString("\n"),
        ),
        Track(
            id = "melody_velvet_echo",
            userId = "melody_curated",
            title = "Velvet Echo",
            artist = "Natan Alemu",
            genre = "Pop",
            language = "Bilingual",
            visibility = "public",
            status = "live",
            durationMs = 38_000L,
            bpm = 108L,
            lufsTarget = -14.0,
            coverKey = "eskista",
            synthSeed = "pop",
            bundled = true,
            playCount = 21750L,
            likesCount = 3220L,
            lyricsGeez = listOf(
                "ድምፅሽ በልቤ ውስጥ ያስተጋባል",
                "እንደ ኮከብ ብርሃን መንገዴን ያበራል",
                "Your voice keeps echoing deep inside my chest",
                "Lighting every quiet road like silver starlight",
            ).joinToString("\n"),
            lyricsRomanized = listOf(
                "Dimtsish belibie wist yastegabal",
                "Ende kokeb birhan mengedien yaberal",
                "Your voice keeps echoing deep inside my chest",
                "Lighting every quiet road like silver starlight",
            ).joinToString("\n"),
            lyricsEnglish = listOf(
                "Your voice keeps echoing inside my heart",
                "Like starlight shining bright across my path",
                "Your voice keeps echoing deep inside my chest",
                "Lighting every quiet road like silver starlight",
            ).joinToString("\n"),
            lyricsLrc = listOf(
                "[00:00.00] ድምፅሽ በልቤ ውስጥ ያስተጋባል",
                "[00:09.50] እንደ ኮከብ ብርሃን መንገዴን ያበራል",
                "[00:19.00] Your voice keeps echoing deep inside my chest",
                "[00:28.50] Lighting every quiet road like silver starlight",
            ).joinToString("\n"),
        ),
    )

    val baselineRelease = AppRelease(
        id = "release_baseline_110",
        commitSha = CURRENT_COMMIT_SHA,
        versionName = CURRENT_VERSION_NAME,
        versionCode = CURRENT_VERSION_CODE,
        channel = "stable",
        buildStatus = "success",
        patchType = "bsdiff",
        patchSizeBytes = 348_160L,
        fullSizeBytes = 24_117_248L,
        sha256Hash = "9f86d081884c7d659a2feaa0c55ad015a3bf4f1b2b0b822cd15d6c15b0f00a08",
        releaseNotes = "New frosted glass UI, artist pages & Spotify CSV import.",
    )
}
