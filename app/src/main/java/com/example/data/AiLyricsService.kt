package com.example.data

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AiLyricsService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val MAX_INLINE_AUDIO_BYTES = 19 * 1024 * 1024

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

private const val MELODY_SYSTEM_INSTRUCTION = """
You are Melody's automatic music analyzer, bilingual songwriter, and synced-lyrics engine.
Always AUTO-DETECT the primary spoken/sung language of the audio or lyrics: return "Amharic", "English", or "Bilingual".
Specialize in accurate Amharic (Ge'ez script / Fidel), readable Latin Romanization, and poetic English translations.
CRITICAL SYNC RULE: Provide exact 1:1 aligned lines across lyricsLrc, geez, romanized, and english arrays/fields so switching display language never misaligns the timestamped playback.
Format LRC lines strictly as [mm:ss.xx] text. Follow the JSON schema precisely.
"""

class AiLyricsService {

    private val lyricsSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Detected or evocative song title"),
            "detectedLanguage" to Schema.enumeration(
                values = listOf("Amharic", "English", "Bilingual"),
                description = "Automatically detected primary language of the music"
            ),
            "suggestedGenre" to Schema.string(description = "Best matching genre such as Tizita, Eskista, Pop, Hip-Hop, Mezmur, or Reggae"),
            "bpm" to Schema.integer(description = "Estimated tempo in BPM between 60 and 180"),
            "lyricsLrc" to Schema.string(description = "Timestamped LRC lines matching the audio duration ([mm:ss.xx] lyric)"),
            "sections" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "heading" to Schema.string(description = "Section heading such as [Intro], [Verse 1], [Chorus], [Bridge], [Outro]"),
                        "geez" to Schema.string(description = "Amharic Ge'ez script lines aligned 1:1 with timestamps"),
                        "romanized" to Schema.string(description = "Latin transliteration lines aligned 1:1"),
                        "english" to Schema.string(description = "English lyrics or translation lines aligned 1:1"),
                    )
                ),
                description = "Structured song sections in playback order"
            )
        )
    )

    private val sectionSchema = Schema.obj(
        properties = mapOf(
            "heading" to Schema.string(description = "Section heading"),
            "geez" to Schema.string(description = "Amharic Ge'ez script"),
            "romanized" to Schema.string(description = "Romanized Amharic"),
            "english" to Schema.string(description = "English translation or lyric"),
        )
    )

    private fun buildJsonModel(modelName: String, level: ThinkingLevel, schema: Schema): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = content { text(MELODY_SYSTEM_INSTRUCTION) },
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = schema
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryLyricsModel by lazy {
        buildJsonModel("gemini-4-hydrogen", ThinkingLevel.LOW, lyricsSchema)
    }

    private val fallbackLyricsModel by lazy {
        buildJsonModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, lyricsSchema)
    }

    private val primarySectionModel by lazy {
        buildJsonModel("gemini-4-hydrogen", ThinkingLevel.LOW, sectionSchema)
    }

    private val fallbackSectionModel by lazy {
        buildJsonModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, sectionSchema)
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary model transient error; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun generateLyrics(
        language: String,
        genre: String,
        mood: String,
        bpm: Int,
        topic: String,
        durationMs: Long = 38_000L,
    ): GeneratedLyricsResult {
        val durationSec = (durationMs / 1000L).coerceAtLeast(24L)
        val prompt = """
            Write an original song with these details:
            - Language mode: $language (if "Auto-detect", infer the best language from the topic!)
            - Genre / Vibe: $genre
            - Mood: $mood
            - Tempo: $bpm BPM
            - Target duration: approximately $durationSec seconds
            - Topic / Story: $topic

            Keep the lines aligned 1:1 across geez, romanized, english, and lyricsLrc (same number of non-empty lines!).
            Pace lyricsLrc timestamps strictly between [00:00.00] and [%02d:%02d.00].
        """.trimIndent().format(durationSec / 60L, durationSec % 60L)

        val jsonText = runWithFallback(primaryLyricsModel, fallbackLyricsModel) { model ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buf.append(chunk.text.orEmpty())
            }
            buf.toString()
        }
        return parseLyricsJson(jsonText, language, genre, mood, bpm, topic, durationMs)
    }

    /** Automatically detects language from uploaded audio and generates synced LRC + translations. */
    suspend fun autoAnalyzeAndTranscribeAudio(
        audioBytes: ByteArray,
        mimeType: String,
        durationMs: Long,
        fallbackTitle: String = "",
    ): GeneratedLyricsResult {
        if (audioBytes.isEmpty()) throw IllegalArgumentException("Audio file is empty.")
        if (audioBytes.size > MAX_INLINE_AUDIO_BYTES) {
            throw IllegalArgumentException("Audio exceeds the 19 MB limit for automatic AI transcription.")
        }
        val durationSec = (durationMs / 1000L).coerceAtLeast(15L)
        val requestContent = content {
            inlineData(audioBytes, mimeType)
            text(
                """
                Listen to this audio track carefully and prepare it for instant synced playback:
                1. AUTO-DETECT the language ("Amharic", "English", or "Bilingual").
                2. Detect the best matching genre (Tizita, Eskista, Pop, Hip-Hop, Mezmur, or Reggae) and estimate BPM.
                3. Transcribe every sung or spoken line with exact audio timing into lyricsLrc ([mm:ss.xx] line) spanning 00:00 to %02d:%02d.
                4. Provide 1:1 line-aligned geez, romanized, and english versions for every section so switching language stays perfectly synced.
                5. If the audio is instrumental with no vocals, write tasteful mood-matched poetic caption lines timed gently across the track.
                Hint title (optional): "$fallbackTitle"
                """.trimIndent().format(durationSec / 60L, durationSec % 60L)
            )
        }

        val jsonText = runWithFallback(primaryLyricsModel, fallbackLyricsModel) { model ->
            val buf = StringBuilder()
            model.generateContentStream(requestContent).collect { chunk ->
                buf.append(chunk.text.orEmpty())
            }
            buf.toString()
        }
        return parseLyricsJson(
            jsonText = jsonText,
            language = "Auto-detect",
            genre = "Tizita",
            mood = "Auto-synced",
            bpm = 92,
            topic = "Automatically analyzed from uploaded audio",
            durationMs = durationMs,
        )
    }

    /** Automatically detects language and aligns plain lyrics or generates lyrics if empty. */
    suspend fun autoPrepareLyricsForTrack(
        title: String,
        artist: String,
        genre: String,
        durationMs: Long,
        existingLyrics: String,
    ): GeneratedLyricsResult {
        val durationSec = (durationMs / 1000L).coerceAtLeast(24L)
        val prompt = if (existingLyrics.isNotBlank()) {
            """
            Auto-detect the language of these lyrics and prepare exact 1:1 synced lyrics for "$title" by "$artist" ($genre, ${durationSec}s):
            $existingLyrics
            Provide geez, romanized, english, and timestamped lyricsLrc spanning 00:00 to %02d:%02d.
            """.trimIndent().format(durationSec / 60L, durationSec % 60L)
        } else {
            """
            Create tasteful synced lyrics for "$title" by "$artist" ($genre, ${durationSec}s), auto-detecting whether Amharic, English, or Bilingual fits best.
            Provide exact 1:1 line-aligned geez, romanized, english, and lyricsLrc spanning 00:00 to %02d:%02d.
            """.trimIndent().format(durationSec / 60L, durationSec % 60L)
        }

        val jsonText = runWithFallback(primaryLyricsModel, fallbackLyricsModel) { model ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buf.append(chunk.text.orEmpty())
            }
            buf.toString()
        }
        return parseLyricsJson(jsonText, "Auto-detect", genre, "Auto-synced", 92, title, durationMs)
    }

    suspend fun regenerateSection(
        heading: String,
        language: String,
        genre: String,
        mood: String,
        topic: String,
        currentLyrics: String,
    ): LyricSection {
        val prompt = """
            Rewrite ONLY "$heading" with fresher poetic phrasing and tight rhythm.
            Language: $language | Genre: $genre | Mood: $mood | Topic: $topic
            Previous version:
            $currentLyrics
        """.trimIndent()

        val jsonText = runWithFallback(primarySectionModel, fallbackSectionModel) { model ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buf.append(chunk.text.orEmpty())
            }
            buf.toString()
        }
        if (jsonText.isBlank()) throw IllegalStateException("AI returned an empty section response.")
        val json = JSONObject(jsonText)
        return LyricSection(
            heading = json.optString("heading", heading),
            geez = json.optString("geez", ""),
            romanized = json.optString("romanized", ""),
            english = json.optString("english", ""),
        )
    }

    private fun parseLyricsJson(
        jsonText: String,
        language: String,
        genre: String,
        mood: String,
        bpm: Int,
        topic: String,
        durationMs: Long,
    ): GeneratedLyricsResult {
        if (jsonText.isBlank()) throw IllegalStateException("AI returned an empty response.")
        val json = JSONObject(jsonText)
        val title = json.optString("title", "Untitled Melody").ifBlank { "Untitled Melody" }
        val detectedLang = json.optString("detectedLanguage", "Bilingual")
            .takeIf { it in setOf("Amharic", "English", "Bilingual") } ?: "Bilingual"
        val suggestedGenre = json.optString("suggestedGenre", genre)
            .takeIf { it in MelodyCatalog.genres } ?: genre
        val detectedBpm = json.optInt("bpm", bpm).coerceIn(60, 180)
        val rawLrc = json.optString("lyricsLrc", "")
        val sectionsArray = json.getJSONArray("sections")
        val sections = (0 until sectionsArray.length()).map { idx ->
            val item = sectionsArray.getJSONObject(idx)
            LyricSection(
                heading = item.optString("heading", "[Section ${idx + 1}]"),
                geez = item.optString("geez", ""),
                romanized = item.optString("romanized", ""),
                english = item.optString("english", ""),
            )
        }
        // Strip headings when building line-aligned flat lyrics so LRC switching stays 1:1
        val geezLines = sections.flatMap { it.geez.lines() }.map { it.trim() }.filter { it.isNotBlank() }
        val romanLines = sections.flatMap { it.romanized.lines() }.map { it.trim() }.filter { it.isNotBlank() }
        val englishLines = sections.flatMap { it.english.lines() }.map { it.trim() }.filter { it.isNotBlank() }
        val geezFull = geezLines.joinToString("\n")
        val romanFull = romanLines.joinToString("\n")
        val englishFull = englishLines.joinToString("\n")
        val finalLrc = if (parseLrcCues(rawLrc).isNotEmpty()) {
            rawLrc
        } else {
            val primary = when (detectedLang) {
                "Amharic" -> geezFull
                "English" -> englishFull
                else -> geezFull.ifBlank { englishFull }
            }
            buildEvenLrcFromText(primary, durationMs)
        }

        return GeneratedLyricsResult(
            title = title,
            language = if (language == "Auto-detect") detectedLang else language,
            detectedLanguage = detectedLang,
            genre = suggestedGenre,
            mood = mood,
            bpm = detectedBpm,
            topic = topic,
            lyricsGeez = geezFull,
            lyricsRomanized = romanFull,
            lyricsEnglish = englishFull,
            lyricsLrc = finalLrc,
            sections = sections,
        )
    }
}
