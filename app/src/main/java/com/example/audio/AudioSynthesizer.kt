package com.example.audio

import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Generates real playable PCM WAV audio previews in cacheDir for Melody's curated tracks,
 * using authentic Ethiopian pentatonic (Tizita / Bati) and contemporary groove voicings.
 */
object AudioSynthesizer {
    private const val SAMPLE_RATE = 22_050

    fun ensureWavFile(cacheDir: File, seed: String, durationMs: Long): File {
        val dir = File(cacheDir, "melody_synth").apply { mkdirs() }
        val target = File(dir, "track_${seed}.wav")
        if (target.exists() && target.length() > 44L) return target

        val durationSec = (durationMs / 1000.0).coerceIn(18.0, 48.0)
        val totalSamples = (SAMPLE_RATE * durationSec).toInt()
        val pcm = ShortArray(totalSamples)

        when (seed.lowercase()) {
            "tizita", "ethio-jazz", "amharic" -> synthTizita(pcm)
            "eskista" -> synthEskista(pcm)
            "mezmur" -> synthMezmur(pcm)
            "hiphop", "hip-hop" -> synthHipHop(pcm)
            "reggae" -> synthReggae(pcm)
            else -> synthPop(pcm)
        }

        writeWav(target, pcm)
        return target
    }

    // Ethiopian Tizita Major pentatonic (C - D - E - G - A) over warm Rhodes-like chords
    private fun synthTizita(pcm: ShortArray) {
        val melody = doubleArrayOf(261.63, 293.66, 329.63, 392.00, 440.00, 392.00, 329.63, 293.66)
        val bass = doubleArrayOf(130.81, 130.81, 110.00, 98.00)
        val beatSec = 60.0 / 82.0
        for (i in pcm.indices) {
            val t = i.toDouble() / SAMPLE_RATE
            val noteIdx = ((t / (beatSec * 2.0)).toInt()) % melody.size
            val localT = t % (beatSec * 2.0)
            val env = (1.0 - exp(-localT * 18.0)) * exp(-localT * 1.9)
            val f = melody[noteIdx]
            val lead = (sin(2.0 * PI * f * t) + 0.35 * sin(2.0 * PI * f * 2.0 * t)) * env * 0.40

            val bassIdx = ((t / (beatSec * 4.0)).toInt()) % bass.size
            val bf = bass[bassIdx]
            val pad = (sin(2.0 * PI * bf * t) + 0.25 * sin(2.0 * PI * bf * 1.5 * t)) * 0.22
            pcm[i] = ((lead + pad) * 18_000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    // Energetic 118 BPM Eskista rhythmic groove with kebero-inspired kick + pentatonic synth
    private fun synthEskista(pcm: ShortArray) {
        val riff = doubleArrayOf(293.66, 329.63, 440.00, 392.00, 523.25, 440.00, 329.63, 293.66)
        val beatSec = 60.0 / 118.0
        for (i in pcm.indices) {
            val t = i.toDouble() / SAMPLE_RATE
            val beatT = t % beatSec
            val kickFreq = 52.0 + 90.0 * exp(-beatT * 28.0)
            val kick = sin(2.0 * PI * kickFreq * beatT) * exp(-beatT * 11.0) * 0.48

            val stepT = t % (beatSec / 2.0)
            val noteIdx = ((t / (beatSec / 2.0)).toInt()) % riff.size
            val f = riff[noteIdx]
            val synth = (sin(2.0 * PI * f * t) + 0.3 * sin(2.0 * PI * f * 3.0 * t)) * exp(-stepT * 8.0) * 0.30
            pcm[i] = ((kick + synth) * 20_000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    // Warm atmospheric sanctuary chords for Mezmur
    private fun synthMezmur(pcm: ShortArray) {
        val chords = arrayOf(
            doubleArrayOf(220.00, 277.18, 329.63),
            doubleArrayOf(174.61, 220.00, 261.63),
            doubleArrayOf(261.63, 329.63, 392.00),
            doubleArrayOf(196.00, 246.94, 293.66),
        )
        val barSec = 4.0
        for (i in pcm.indices) {
            val t = i.toDouble() / SAMPLE_RATE
            val chordIdx = (t / barSec).toInt() % chords.size
            val localT = t % barSec
            val swell = (sin(PI * (localT / barSec)).coerceAtLeast(0.0))
            var sum = 0.0
            for (f in chords[chordIdx]) {
                sum += sin(2.0 * PI * f * t) * 0.16 + sin(2.0 * PI * f * 2.0 * t) * 0.05
            }
            pcm[i] = (sum * swell * 22_000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun synthHipHop(pcm: ShortArray) {
        val beatSec = 60.0 / 96.0
        val bassNotes = doubleArrayOf(82.41, 82.41, 98.00, 73.42)
        for (i in pcm.indices) {
            val t = i.toDouble() / SAMPLE_RATE
            val beatT = t % beatSec
            val kick = sin(2.0 * PI * (48.0 + 70.0 * exp(-beatT * 24.0)) * beatT) * exp(-beatT * 9.0) * 0.55
            val subIdx = (t / (beatSec * 4.0)).toInt() % bassNotes.size
            val sub = sin(2.0 * PI * bassNotes[subIdx] * t) * 0.25
            val bell = sin(2.0 * PI * 493.88 * t) * exp(-((t % (beatSec * 2.0)) * 5.0)) * 0.18
            pcm[i] = ((kick + sub + bell) * 20_000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun synthReggae(pcm: ShortArray) {
        val beatSec = 60.0 / 78.0
        val roots = doubleArrayOf(110.00, 146.83, 130.81, 98.00)
        for (i in pcm.indices) {
            val t = i.toDouble() / SAMPLE_RATE
            val root = roots[(t / (beatSec * 4.0)).toInt() % roots.size]
            val bass = sin(2.0 * PI * root * t) * 0.35
            val offbeat = (t + beatSec * 0.5) % beatSec
            val skank = (sin(2.0 * PI * root * 3.0 * t) + sin(2.0 * PI * root * 4.0 * t)) *
                exp(-offbeat * 18.0) * 0.25
            pcm[i] = ((bass + skank) * 20_000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun synthPop(pcm: ShortArray) {
        val notes = doubleArrayOf(349.23, 440.00, 523.25, 440.00, 392.00, 493.88, 587.33, 523.25)
        val beatSec = 60.0 / 108.0
        for (i in pcm.indices) {
            val t = i.toDouble() / SAMPLE_RATE
            val stepT = t % beatSec
            val f = notes[(t / beatSec).toInt() % notes.size]
            val arp = sin(2.0 * PI * f * t) * exp(-stepT * 5.0) * 0.34
            val pulse = sin(2.0 * PI * 65.0 * stepT) * exp(-stepT * 14.0) * 0.36
            pcm[i] = ((arp + pulse) * 20_000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun writeWav(file: File, pcm: ShortArray) {
        val dataSize = pcm.size * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray())
            putInt(36 + dataSize)
            put("WAVE".toByteArray())
            put("fmt ".toByteArray())
            putInt(16)
            putShort(1) // PCM
            putShort(1) // mono
            putInt(SAMPLE_RATE)
            putInt(SAMPLE_RATE * 2)
            putShort(2) // block align
            putShort(16) // bits per sample
            put("data".toByteArray())
            putInt(dataSize)
        }
        val body = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN)
        for (sample in pcm) body.putShort(sample)
        FileOutputStream(file).use { out ->
            out.write(header.array())
            out.write(body.array())
        }
    }
}
