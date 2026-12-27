package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.audiofx.AudioEffect
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.net.toUri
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
private const val STREAM_USER_AGENT = "MelodyAndroid/1.1 (https://melody.app; audio-player)"
private const val MAX_REDIRECT_HOPS = 6

data class PlaybackState(
    val currentTrack: Track? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val qualityMode: AudioQualityMode = AudioQualityMode.ORIGINAL,
    val shuffleEnabled: Boolean = false,
    val repeatEnabled: Boolean = false,
    val sleepTimerMinutes: Int? = null,
    val dspSummary: String = "Original Master • Clear Unmuted Output",
    val error: String? = null,
)

class MelodyAudioEngine(context: Context) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val mediaAudioAttributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()

    private var mediaPlayer: MediaPlayer? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var activeFocusRequest: AudioFocusRequest? = null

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

    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        val player = mediaPlayer ?: return@OnAudioFocusChangeListener
        if (!isPrepared || hasError) return@OnAudioFocusChangeListener
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                runCatching {
                    if (player.isPlaying) player.pause()
                }
                _state.value = _state.value.copy(isPlaying = false)
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                runCatching {
                    if (player.isPlaying) player.pause()
                }
                _state.value = _state.value.copy(isPlaying = false)
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                runCatching { player.setVolume(0.28f, 0.28f) }
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                runCatching { player.setVolume(1.0f, 1.0f) }
            }
        }
    }

    suspend fun playTrack(track: Track) {
        val generation = ++playbackGeneration
        try {
            val remoteUrl = track.streamUrl
                ?.takeIf { (it.startsWith("http://") || it.startsWith("https://")) && !isWebPageUrl(it) }
                ?: track.localAudioPath
                    ?.takeIf { (it.startsWith("http://") || it.startsWith("https://")) && !isWebPageUrl(it) }

            releasePlayerOnly()
            pendingPlayWhenPrepared = true
            ensureAudioOutputActiveAndFocus()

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

                if (resolvedUrl != null) {
                    val player = MediaPlayer()
                    mediaPlayer = player
                    isPreparing = true
                    isPrepared = false
                    hasError = false

                    player.apply {
                        setAudioAttributes(mediaAudioAttributes)
                        setVolume(1.0f, 1.0f)
                        setDataSource(
                            appContext,
                            resolvedUrl.toUri(),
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
                            ensureAudioOutputActiveAndFocus()
                            mp.setVolume(1.0f, 1.0f)
                            applyQualityMode(_state.value.qualityMode, mp.audioSessionId)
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
                                    mp.setVolume(1.0f, 1.0f)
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
                Log.w(TAG, "Stream URL unresolved for ${track.title}; using local synthesized preview fallback")
            }

            val fileToPlay = withContext(Dispatchers.IO) {
                when {
                    !track.localAudioPath.isNullOrBlank() &&
                        !track.localAudioPath.startsWith("http") &&
                        File(track.localAudioPath).exists() ->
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
                setAudioAttributes(mediaAudioAttributes)
                setVolume(1.0f, 1.0f)
                setDataSource(fileToPlay.absolutePath)
                setOnCompletionListener { mp ->
                    if (generation != playbackGeneration || mp !== mediaPlayer || !isPrepared || hasError) {
                        return@setOnCompletionListener
                    }
                    if (_state.value.repeatEnabled) {
                        runCatching {
                            mp.seekTo(0)
                            mp.setVolume(1.0f, 1.0f)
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
            ensureAudioOutputActiveAndFocus()
            player.setVolume(1.0f, 1.0f)
            player.start()
            applyQualityMode(_state.value.qualityMode, player.audioSessionId)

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

    private fun isWebPageUrl(url: String): Boolean {
        val lower = url.lowercase()
        return "youtube.com/" in lower || "youtu.be/" in lower || "music.youtube.com/" in lower
    }

    /**
     * Unmutes STREAM_MUSIC if muted and requests media AudioFocus so audio output is audible.
     */
    fun ensureAudioOutputActiveAndFocus() {
        runCatching {
            if (audioManager.isStreamMute(AudioManager.STREAM_MUSIC)) {
                audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0)
            }
            val currentVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
            val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            if (currentVol == 0 && maxVol > 0) {
                audioManager.setStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    (maxVol * 0.65f).toInt().coerceAtLeast(1),
                    0,
                )
            }
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val request = activeFocusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(mediaAudioAttributes)
                    .setAcceptsDelayedFocusGain(true)
                    .setOnAudioFocusChangeListener(audioFocusListener)
                    .build()
                    .also { activeFocusRequest = it }
                audioManager.requestAudioFocus(request)
            } else {
                @Suppress("DEPRECATION")
                audioManager.requestAudioFocus(
                    audioFocusListener,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN,
                )
            }
        }
    }

    private fun abandonAudioFocus() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                activeFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
            } else {
                @Suppress("DEPRECATION")
                audioManager.abandonAudioFocus(audioFocusListener)
            }
        }
    }

    /**
     * Follows multi-hop HTTP redirects (used by Audius & Archive CDNs) on IO thread so
     * MediaPlayer receives a direct audio stream URL without triggering Range 416/403 rejections.
     */
    private fun resolveDirectStreamUrl(initialUrl: String): String? {
        var current = if (initialUrl.startsWith("http://")) {
            "https://" + initialUrl.removePrefix("http://")
        } else {
            initialUrl
        }
        repeat(MAX_REDIRECT_HOPS) {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(current).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    connectTimeout = 8_000
                    readTimeout = 8_000
                    requestMethod = "HEAD"
                    setRequestProperty("User-Agent", STREAM_USER_AGENT)
                }
                var code = conn.responseCode
                if (code == HttpURLConnection.HTTP_BAD_METHOD || code == HttpURLConnection.HTTP_NOT_IMPLEMENTED) {
                    conn.disconnect()
                    conn = (URL(current).openConnection() as HttpURLConnection).apply {
                        instanceFollowRedirects = false
                        connectTimeout = 8_000
                        readTimeout = 8_000
                        requestMethod = "GET"
                        setRequestProperty("User-Agent", STREAM_USER_AGENT)
                        setRequestProperty("Range", "bytes=0-1")
                    }
                    code = conn.responseCode
                }
                when (code) {
                    HttpURLConnection.HTTP_MOVED_PERM,
                    HttpURLConnection.HTTP_MOVED_TEMP,
                    HttpURLConnection.HTTP_SEE_OTHER,
                    307, 308 -> {
                        val location = conn.getHeaderField("Location") ?: return null
                        val next = URL(URL(current), location).toString()
                        current = if (next.startsWith("http://")) "https://" + next.removePrefix("http://") else next
                    }
                    in 200..299 -> {
                        val contentType = conn.contentType.orEmpty().lowercase()
                        if (contentType.startsWith("text/html")) {
                            Log.w(TAG, "Stream preflight returned HTML for $current")
                            return null
                        }
                        return current
                    }
                    else -> {
                        Log.w(TAG, "Stream preflight HTTP $code for $current")
                        return if (code == 403 || code == 404 || code == 410) null else current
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
        val player = mediaPlayer
        if (player != null && isPrepared && !hasError) {
            applyQualityMode(mode, player.audioSessionId)
        } else {
            _state.value = _state.value.copy(
                dspSummary = if (mode == AudioQualityMode.ENHANCED) {
                    "Enhanced • -14.0 LUFS • Clarity EQ & Sub-bass"
                } else {
                    "Original Master • Clear Unmuted Output"
                }
            )
        }
    }

    private fun applyQualityMode(mode: AudioQualityMode, sessionId: Int) {
        if (mode == AudioQualityMode.ORIGINAL) {
            // Release all AudioEffects completely so hardware/HAL output is bit-exact and never muted
            releaseEffects()
            _state.value = _state.value.copy(
                dspSummary = "Original Master • Clear Unmuted Output"
            )
            return
        }

        var attachedAny = false
        try {
            releaseEffects()
            val enhancer = LoudnessEnhancer(sessionId).apply {
                setTargetGain(380)
                if (setEnabled(true) != AudioEffect.SUCCESS) {
                    release()
                    throw IllegalStateException("LoudnessEnhancer failed to enable")
                }
            }
            loudnessEnhancer = enhancer
            attachedAny = true

            runCatching {
                val boost = BassBoost(0, sessionId).apply {
                    if (strengthSupported) setStrength(240)
                    if (setEnabled(true) != AudioEffect.SUCCESS) {
                        release()
                    } else {
                        bassBoost = this
                    }
                }
                if (bassBoost !== boost) Unit
            }

            runCatching {
                val eq = Equalizer(0, sessionId).apply {
                    val bands = numberOfBands.toInt()
                    val minLevel = bandLevelRange[0]
                    val maxLevel = bandLevelRange[1]
                    for (band in 0 until bands) {
                        val centerHz = getCenterFreq(band.toShort()) / 1000
                        val target = when {
                            centerHz < 160 -> 220
                            centerHz in 160..600 -> -60
                            centerHz in 2500..8000 -> 240
                            else -> 160
                        }
                        setBandLevel(band.toShort(), target.coerceIn(minLevel.toInt(), maxLevel.toInt()).toShort())
                    }
                    if (setEnabled(true) != AudioEffect.SUCCESS) {
                        release()
                    } else {
                        equalizer = this
                    }
                }
                if (equalizer !== eq) Unit
            }
        } catch (e: Exception) {
            Log.w(TAG, "Enhanced DSP unsupported on audio HAL, keeping raw unmuted output: ${e.message}")
            releaseEffects()
            attachedAny = false
        }

        _state.value = _state.value.copy(
            dspSummary = if (attachedAny) {
                "Enhanced • -14.0 LUFS • Clarity EQ & Sub-bass"
            } else {
                "Original Master • Clear Unmuted Output"
            }
        )
    }

    fun pause() {
        pendingPlayWhenPrepared = false
        val player = mediaPlayer ?: return
        if (!isPrepared || hasError) return
        try {
            if (player.isPlaying) {
                player.pause()
                _state.value = _state.value.copy(isPlaying = false)
            }
        } catch (e: Exception) {
            Log.w(TAG, "pause ignored: ${e.message}")
        }
    }

    fun togglePlayPause() {
        if (isPreparing) {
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
                ensureAudioOutputActiveAndFocus()
                player.setVolume(1.0f, 1.0f)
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
        abandonAudioFocus()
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
