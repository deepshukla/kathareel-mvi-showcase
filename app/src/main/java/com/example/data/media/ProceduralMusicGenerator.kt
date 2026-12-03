package com.example.data.media

import com.example.domain.model.BuiltInMusicMood
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

/**
 * Generates clean, warm, royalty-free ambient background music tracks in 16-bit PCM mono
 * for both in-app auditioning and MP4 audio mixing.
 */
object ProceduralMusicGenerator {

    const val DEFAULT_SAMPLE_RATE = 24_000

    fun generatePcmSamples(
        mood: BuiltInMusicMood,
        durationMs: Long,
        sampleRate: Int = DEFAULT_SAMPLE_RATE
    ): ShortArray {
        val totalSamples = ((durationMs.coerceAtLeast(1000L) / 1000.0) * sampleRate).toInt()
        if (mood == BuiltInMusicMood.NONE || mood.baseFreqHz <= 0.0) {
            return ShortArray(totalSamples)
        }

        val samples = ShortArray(totalSamples)
        val root = mood.baseFreqHz
        // Indian Yaman / Bhupali inspired pentatonic intervals
        val scaleRatios = when (mood) {
            BuiltInMusicMood.SAFFRON_SUNRISE -> doubleArrayOf(1.0, 1.125, 1.25, 1.5, 1.667, 2.0)
            BuiltInMusicMood.CHAI_LOFI -> doubleArrayOf(1.0, 1.189, 1.335, 1.498, 1.782, 2.0)
            BuiltInMusicMood.GANGA_TWILIGHT -> doubleArrayOf(1.0, 1.5, 1.333, 1.125, 1.5, 1.0)
            BuiltInMusicMood.REEL_PULSE -> doubleArrayOf(1.0, 1.25, 1.5, 1.75, 2.0, 1.5)
            BuiltInMusicMood.NONE -> doubleArrayOf(1.0)
        }

        val beatSeconds = 60.0 / mood.bpm.coerceAtLeast(50)
        val fadeSamples = min(totalSamples / 6, (sampleRate * 0.6).toInt()).coerceAtLeast(1)

        for (i in 0 until totalSamples) {
            val t = i.toDouble() / sampleRate
            val beatPos = t / beatSeconds
            val stepIndex = beatPos.toInt() % scaleRatios.size
            val beatFrac = beatPos - beatPos.toInt()

            val melodyFreq = root * scaleRatios[stepIndex]
            val droneFreq = root * 0.5
            val fifthFreq = root * 0.75

            val noteEnv = exp(-beatFrac * when (mood) {
                BuiltInMusicMood.REEL_PULSE -> 4.2
                BuiltInMusicMood.CHAI_LOFI -> 2.8
                else -> 1.8
            }) * min(1.0, beatFrac * 24.0)

            val padWave = 0.24 * sin(2.0 * PI * droneFreq * t) +
                0.15 * sin(2.0 * PI * fifthFreq * t + 0.4)

            val leadWave = (0.34 * sin(2.0 * PI * melodyFreq * t) +
                0.10 * sin(2.0 * PI * melodyFreq * 2.0 * t)) * noteEnv

            val pulse = if (mood == BuiltInMusicMood.REEL_PULSE || mood == BuiltInMusicMood.CHAI_LOFI) {
                val kickEnv = exp(-beatFrac * 18.0)
                0.22 * sin(2.0 * PI * (68.0 - 25.0 * beatFrac) * t) * kickEnv
            } else {
                0.0
            }

            val fadeIn = if (i < fadeSamples) i.toDouble() / fadeSamples else 1.0
            val fadeOut = if (i > totalSamples - fadeSamples) {
                (totalSamples - i).toDouble() / fadeSamples
            } else {
                1.0
            }

            val mixed = ((padWave + leadWave + pulse) * fadeIn * fadeOut).coerceIn(-0.92, 0.92)
            samples[i] = (mixed * 26_000.0).toInt().toShort()
        }
        return samples
    }

    fun writeWavFile(
        outputFile: File,
        pcmSamples: ShortArray,
        sampleRate: Int = DEFAULT_SAMPLE_RATE
    ) {
        val dataSize = pcmSamples.size * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + dataSize)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16)
            putShort(1)
            putShort(1)
            putInt(sampleRate)
            putInt(sampleRate * 2)
            putShort(2)
            putShort(16)
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataSize)
        }.array()

        val pcmBuffer = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN)
        pcmSamples.forEach { pcmBuffer.putShort(it) }

        FileOutputStream(outputFile).use { fos ->
            fos.write(header)
            fos.write(pcmBuffer.array())
        }
    }
}
