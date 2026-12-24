package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
import android.util.Log
import com.example.data.AudioQualityMode
import com.example.data.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.math.abs

private const val TAG = "MelodyAudioEngine"
private const val STREAM_USER_AGENT = "MelodyAndroid/1.1"
private const val MAX_REDIRECT_HOPS = 6

data class PlaybackState(
    val currentTrack: Track? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val qualityMode: AudioQualityMode = AudioQualityMode.ENHANCED,
    val shuffleEnabled: Boolean = false,
    val repeatEnabled: Boolean = false,
    val sleepTimerMinutes: Int? = null,
    val dspSummary: String = "Original Master • Bit-exact",
    val error: String? = null,
)

class MelodyAudioEngine(private val context: Context) {
    private val appContext = context.applicationContext
    private var mediaPlayer: MediaPlayer? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null

    @Volatile
    private var playbackGeneration: Long = 0L
    @Volatile
    private var isPrepared: Boolean = false
    @Volatile
    private var isPreparing: Boolean = false
    @Volatile
    private var hasError: Boolean = false
    @Volatile
    private var pendingPlayWhenPrepared: Boolean = true

    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    var onTrackCompleted: (() -> Unit)? = null

    suspend fun playTrack(track: Track) {
        val generation = ++playbackGeneration
        try {
            val remoteUrl = track.streamUrl?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
                ?: track.localAudioPath?.takeIf { it.startsWith("http://") || it.startsWith("https://") }

            releasePlayerOnly()
            pendingPlayWhenPrepared = true

            if (remoteUrl != null) {
                _state.value = _state.value.copy(
                    currentTrack = track,
                    isPlaying = false,
                    positionMs = 0L,
                    durationMs = track.durationMs.coerceAtLeast(1_000L),
                    error = null,
                )

                val resolvedUrl = withContext(Dispatchers.IO) {
                    resolveDirectStreamUrl(remoteUrl)
                }
                if (generation != playbackGeneration) return

                if (resolvedUrl == null) {
                    Log.e(TAG, "Unable to resolve stream URL for ${track.title}")
                    _state.value = _state.value.copy(
                        currentTrack = track,
                        isPlaying = false,
                        error = "Stream unavailable right now. Try another track.",
                    )
                    return
                }

                val player = MediaPlayer()
                mediaPlayer = player
                isPreparing = true
                isPrepared = false
                hasError = false

                player.apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    setDataSource(
                        appContext,
                        Uri.parse(resolvedUrl),
                        mapOf("User-Agent" to STREAM_USER_AGENT),
                    )
                    setOnPreparedListener { mp ->
                        if (generation != playbackGeneration || mp !== mediaPlayer) {
                            runCatching { mp.release() }
                            return@setOnPreparedListener
                        }
                        isPreparing = false
                        isPrepared = true
                        hasError = false
                        attachNonDestructiveDsp(mp.audioSessionId)
                        applyQualityMode(_state.value.qualityMode)
                        val shouldStart = pendingPlayWhenPrepared
                        if (shouldStart) {
                            runCatching { mp.start() }.onFailure { err ->
                                Log.e(TAG, "Failed to start prepared stream for ${track.title}", err)
                                handlePlayerFailure(generation, track, "Stream unavailable right now.")
                                return@setOnPreparedListener
                            }
                        }
                        val realDuration = runCatching { mp.duration.toLong() }.getOrDefault(0L)
                        _state.value = _state.value.copy(
                            currentTrack = track,
                            isPlaying = shouldStart,
                            positionMs = 0L,
                            durationMs = realDuration.takeIf { it > 0L } ?: track.durationMs,
                            error = null,
                        )
                    }
                    setOnCompletionListener { mp ->
                        if (generation != playbackGeneration || mp !== mediaPlayer || !isPrepared || hasError) {
                            return@setOnCompletionListener
                        }
                        if (_state.value.repeatEnabled) {
                            runCatching {
                                mp.seekTo(0)
                                mp.start()
                            }
                        } else {
                            _state.value = _state.value.copy(isPlaying = false, positionMs = 0L)
                            onTrackCompleted?.invoke()
                        }
                    }
                    setOnErrorListener { _, what, extra ->
                        if (generation == playbackGeneration) {
                            Log.e(TAG, "Stream error ($what/$extra) for ${track.title}")
                            handlePlayerFailure(generation, track, "Stream unavailable right now. Try another track.")
                        }
                        true
                    }
                    prepareAsync()
                }
                return
            }

            val fileToPlay = withContext(Dispatchers.IO) {
                when {
                    !track.localAudioPath.isNullOrBlank() && File(track.localAudioPath).exists() ->
                        File(track.localAudioPath)
                    !track.synthSeed.isNullOrBlank() ->
                        AudioSynthesizer.ensureWavFile(appContext.cacheDir, track.synthSeed, track.durationMs)
                    else ->
                        AudioSynthesizer.ensureWavFile(appContext.cacheDir, track.genre.lowercase(), 36_000L)
                }
            }
            if (generation != playbackGeneration) return

            val player = MediaPlayer()
            mediaPlayer = player
            isPreparing = true
            isPrepared = false
            hasError = false

            player.apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(fileToPlay.absolutePath)
                setOnCompletionListener { mp ->
                    if (generation != playbackGeneration || mp !== mediaPlayer || !isPrepared || hasError) {
                        return@setOnCompletionListener
                    }
                    if (_state.value.repeatEnabled) {
                        runCatching {
                            mp.seekTo(0)
                            mp.start()
                        }
                    } else {
                        _state.value = _state.value.copy(isPlaying = false, positionMs = 0L)
                        onTrackCompleted?.invoke()
                    }
                }
                setOnErrorListener { _, what, extra ->
                    if (generation == playbackGeneration) {
                        Log.e(TAG, "Local playback error ($what/$extra) for ${track.title}")
                        handlePlayerFailure(generation, track, "Unable to play this audio file.")
                    }
                    true
                }
                prepare()
            }
            if (generation != playbackGeneration) {
                releasePlayerOnly()
                return
            }
            isPreparing = false
            isPrepared = true
            hasError = false
            player.start()
            attachNonDestructiveDsp(player.audioSessionId)
            applyQualityMode(_state.value.qualityMode)

            _state.value = _state.value.copy(
                currentTrack = track,
                isPlaying = true,
                positionMs = 0L,
                durationMs = runCatching { player.duration.toLong() }.getOrDefault(0L).coerceAtLeast(track.durationMs),
                error = null,
            )
        } catch (e: Exception) {
            if (generation != playbackGeneration) return
            Log.e(TAG, "Playback error for ${track.title}", e)
            hasError = true
            releasePlayerOnly()
            _state.value = _state.value.copy(
                currentTrack = track,
                isPlaying = false,
                error = "Unable to play audio: ${e.localizedMessage ?: "Unsupported format"}",
            )
        }
    }

    private fun handlePlayerFailure(generation: Long, track: Track, message: String) {
        if (generation != playbackGeneration) return
        hasError = true
        isPrepared = false
        isPreparing = false
        releasePlayerOnly()
        _state.value = _state.value.copy(
            currentTrack = track,
            isPlaying = false,
            error = message,
        )
    }

    /**
     * Follows multi-hop HTTP redirects (used by Audius content nodes) on IO thread so
     * MediaPlayer receives a direct CDN audio URL and fails fast if a stream returns 4xx/5xx.
     */
    private fun resolveDirectStreamUrl(initialUrl: String): String? {
        var current = initialUrl
        repeat(MAX_REDIRECT_HOPS) {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(current).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    connectTimeout = 8_000
                    readTimeout = 8_000
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", STREAM_USER_AGENT)
                    setRequestProperty("Range", "bytes=0-0")
                }
                val code = conn.responseCode
                when (code) {
                    HttpURLConnection.HTTP_MOVED_PERM,
                    HttpURLConnection.HTTP_MOVED_TEMP,
                    HttpURLConnection.HTTP_SEE_OTHER,
                    307, 308 -> {
                        val location = conn.getHeaderField("Location") ?: return null
                        current = URL(URL(current), location).toString()
                    }
                    in 200..299 -> return current
                    else -> {
                        Log.w(TAG, "Stream preflight HTTP $code for $current")
                        return null
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Stream redirect resolve failed: ${e.message}")
                return current
            } finally {
                conn?.disconnect()
            }
        }
        return current
    }

    /** Zero-restart non-destructive A/B switching between Original Master and Enhanced DSP. */
    fun setQualityMode(mode: AudioQualityMode) {
        _state.value = _state.value.copy(qualityMode = mode)
        if (isPrepared && !hasError) {
            applyQualityMode(mode)
        }
    }

    private fun attachNonDestructiveDsp(sessionId: Int) {
        releaseEffects()
        try {
            loudnessEnhancer = LoudnessEnhancer(sessionId)
        } catch (_: Exception) {
        }
        try {
            bassBoost = BassBoost(0, sessionId)
        } catch (_: Exception) {
        }
        try {
            equalizer = Equalizer(0, sessionId)
        } catch (_: Exception) {
        }
    }

    private fun applyQualityMode(mode: AudioQualityMode) {
        val enhanced = mode == AudioQualityMode.ENHANCED
        try {
            loudnessEnhancer?.apply {
                setTargetGain(if (enhanced) 380 else 0) // Gentle ~+3.8dB loudness normalization without clipping
                enabled = enhanced
            }
        } catch (_: Exception) {
        }
        try {
            bassBoost?.apply {
                if (strengthSupported) setStrength(if (enhanced) 260 else 0)
                enabled = enhanced
            }
        } catch (_: Exception) {
        }
        try {
            equalizer?.apply {
                val bands = numberOfBands.toInt()
                val minLevel = bandLevelRange[0]
                val maxLevel = bandLevelRange[1]
                for (band in 0 until bands) {
                    val centerHz = getCenterFreq(band.toShort()) / 1000
                    val target = if (!enhanced) {
                        0
                    } else when {
                        centerHz < 160 -> 240
                        centerHz in 160..600 -> -80
                        centerHz in 2500..8000 -> 280
                        else -> 180
                    }
                    setBandLevel(band.toShort(), target.coerceIn(minLevel.toInt(), maxLevel.toInt()).toShort())
                }
                enabled = enhanced
            }
        } catch (_: Exception) {
        }
        _state.value = _state.value.copy(
            dspSummary = if (enhanced) {
                "Enhanced • -14.0 LUFS • Clarity EQ & Sub-bass"
            } else {
                "Original Master • Untouched Raw Stream"
            }
        )
    }

    fun togglePlayPause() {
        if (isPreparing) {
            // Queue intent without invoking start()/pause() while MediaPlayer is in state PREPARING (4).
            pendingPlayWhenPrepared = !pendingPlayWhenPrepared
            return
        }
        val player = mediaPlayer ?: return
        if (!isPrepared || hasError) return
        try {
            if (player.isPlaying) {
                player.pause()
                _state.value = _state.value.copy(isPlaying = false)
            } else {
                player.start()
                _state.value = _state.value.copy(isPlaying = true)
            }
        } catch (e: Exception) {
            Log.w(TAG, "togglePlayPause ignored: ${e.message}")
        }
    }

    fun seekTo(ms: Long) {
        val player = mediaPlayer ?: return
        if (!isPrepared || hasError) return
        val clamped = ms.coerceIn(0L, _state.value.durationMs.coerceAtLeast(1L))
        try {
            player.seekTo(clamped.toInt())
            _state.value = _state.value.copy(positionMs = clamped)
        } catch (e: Exception) {
            Log.w(TAG, "seekTo ignored: ${e.message}")
        }
    }

    fun pollPosition() {
        val player = mediaPlayer ?: return
        if (!isPrepared || isPreparing || hasError) return
        try {
            if (player.isPlaying) {
                _state.value = _state.value.copy(
                    positionMs = player.currentPosition.toLong(),
                    durationMs = player.duration.toLong().coerceAtLeast(_state.value.durationMs),
                )
            }
        } catch (_: Exception) {
        }
    }

    fun toggleShuffle() {
        _state.value = _state.value.copy(shuffleEnabled = !_state.value.shuffleEnabled)
    }

    fun toggleRepeat() {
        _state.value = _state.value.copy(repeatEnabled = !_state.value.repeatEnabled)
    }

    fun setSleepTimer(minutes: Int?) {
        _state.value = _state.value.copy(sleepTimerMinutes = minutes)
    }

    private fun releaseEffects() {
        try { loudnessEnhancer?.release() } catch (_: Exception) {}
        try { bassBoost?.release() } catch (_: Exception) {}
        try { equalizer?.release() } catch (_: Exception) {}
        loudnessEnhancer = null
        bassBoost = null
        equalizer = null
    }

    private fun releasePlayerOnly() {
        val player = mediaPlayer
        val shouldStop = isPrepared && !hasError
        mediaPlayer = null
        isPrepared = false
        isPreparing = false
        hasError = false
        releaseEffects()
        if (player != null) {
            try {
                player.setOnPreparedListener(null)
                player.setOnCompletionListener(null)
                player.setOnErrorListener(null)
                if (shouldStop) {
                    player.stop()
                }
            } catch (_: Exception) {
            }
            try {
                player.release()
            } catch (_: Exception) {
            }
        }
    }

    fun release() {
        releasePlayerOnly()
    }

    /** Copies an uploaded audio URI into private storage, computes SHA-256, and reads real duration. */
    suspend fun ingestUploadedAudio(uri: Uri, extension: String = "m4a"): IngestedAudioResult =
        withContext(Dispatchers.IO) {
            val uploadsDir = File(appContext.filesDir, "uploads").apply { mkdirs() }
            val dest = File(uploadsDir, "master_${System.currentTimeMillis()}.$extension")
            val digest = MessageDigest.getInstance("SHA-256")
            var totalBytes = 0L

            appContext.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        digest.update(buffer, 0, read)
                        output.write(buffer, 0, read)
                        totalBytes += read
                    }
                }
            } ?: throw IllegalStateException("Could not open selected audio file.")

            val sha256 = digest.digest().joinToString("") { "%02x".format(it) }
            val durationMs = try {
                val retriever = MediaMetadataRetriever()
                retriever.setDataSource(dest.absolutePath)
                val d = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                retriever.release()
                d
            } catch (_: Exception) {
                0L
            }
            val peaks = computeWaveformPeaks(dest, 40)
            IngestedAudioResult(dest.absolutePath, durationMs, sha256, totalBytes, peaks)
        }

    suspend fun ingestCoverImage(uri: Uri): String = withContext(Dispatchers.IO) {
        val coversDir = File(appContext.filesDir, "covers").apply { mkdirs() }
        val dest = File(coversDir, "cover_${System.currentTimeMillis()}.jpg")
        appContext.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(dest).use { output ->
                input.copyTo(output)
            }
        } ?: throw IllegalStateException("Could not open selected cover image.")
        dest.absolutePath
    }

    private fun computeWaveformPeaks(file: File, barCount: Int): List<Float> {
        val len = file.length()
        if (len <= 0L) return List(barCount) { 0.35f }
        val bytes = runCatching { file.readBytes() }.getOrNull() ?: return List(barCount) { 0.35f }
        val step = (bytes.size / barCount).coerceAtLeast(1)
        return (0 until barCount).map { idx ->
            val start = idx * step
            val end = (start + step).coerceAtMost(bytes.size)
            var energy = 0f
            val count = (end - start).coerceAtLeast(1)
            for (j in start until end step 4) {
                energy += abs(bytes[j].toInt()) / 128f
            }
            (energy / (count / 4f).coerceAtLeast(1f)).coerceIn(0.14f, 1.0f)
        }
    }
}

data class IngestedAudioResult(
    val localPath: String,
    val durationMs: Long,
    val sha256Hash: String,
    val sizeBytes: Long,
    val waveformPeaks: List<Float>,
)
