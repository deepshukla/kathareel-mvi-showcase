package com.example.data.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import com.example.domain.model.GeneratedHindiScript
import com.example.domain.model.HindiDialect
import com.example.domain.model.SlideItem
import com.example.domain.model.SynthesizedVoiceResult
import com.example.domain.model.VoiceGender
import com.example.domain.model.VoiceStyle
import com.example.domain.repository.HindiVoiceoverRepository
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

private const val TAG = "HindiVoiceAiRepo"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val TTS_TIMEOUT_MS = 45_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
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

/**
 * Firebase AI Logic implementation for:
 * 1. Multimodal Hindi slideshow narration script generation in 7 regional Indian dialects
 *    using gemini-4-hydrogen (ThinkingLevel.LOW) with automatic split-timeout failover
 *    to gemini-3.5-flash-lite (ThinkingLevel.MINIMAL).
 * 2. AI voiceover synthesis using gemini-3.1-flash-tts-preview with WAV wrapping and
 *    real audio waveform extraction.
 */
class FirebaseHindiVoiceRepository(
    private val context: Context
) : HindiVoiceoverRepository {

    private val scriptSchema = Schema.obj(
        properties = mapOf(
            "devanagariScript" to Schema.string(
                description = "Natural spoken Hindi narration script written in Devanagari adapted to the requested regional dialect."
            ),
            "transliteration" to Schema.string(
                description = "Easy-to-read Romanized Hinglish pronunciation guide of the narration."
            ),
            "slideCaptions" to Schema.array(
                items = Schema.string(),
                description = "Short punchy Devanagari on-screen subtitle caption for each slide in order."
            ),
            "dialectNotes" to Schema.string(
                description = "Brief 1-sentence note explaining the regional dialect expressions used."
            )
        )
    )

    private fun createScriptModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = scriptSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content {
                text(
                    "You are an expert Indian documentary and social-media reel scriptwriter. " +
                        "You craft vivid, emotionally resonant Hindi voiceovers tailored accurately " +
                        "to regional dialects (Khadi Boli, Bhojpuri, Awadhi, Rajasthani, Haryanvi, " +
                        "Punjabi-Hindi, Mumbaiya) while keeping narration effortless to speak aloud."
                )
            }
        )

    private val primaryScriptModel by lazy {
        createScriptModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackScriptModel by lazy {
        createScriptModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private val ttsModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.1-flash-tts-preview",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.AUDIO)
            }
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryScriptModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackScriptModel) }
    }

    override suspend fun generateHindiScript(
        projectName: String,
        slides: List<SlideItem>,
        dialect: HindiDialect,
        style: VoiceStyle,
        targetDurationSec: Int,
        topicHint: String
    ): GeneratedHindiScript = withContext(Dispatchers.IO) {
        val sampleBitmaps = slides.take(4).mapNotNull { loadDownscaledBitmap(it.imageUri, 384) }
        val targetWords = max(14, (targetDurationSec * 2.2).toInt())

        val slideDescriptions = if (slides.isEmpty()) {
            "No slides added yet; create a compelling opening story script for \"$projectName\"."
        } else {
            slides.mapIndexed { idx, s ->
                "Slide ${idx + 1}: title=\"${s.title}\", existingCaption=\"${s.caption}\", duration=${s.durationMs / 1000.0}s"
            }.joinToString("\n")
        }

        val promptContent = content {
            sampleBitmaps.forEach { bitmap ->
                image(bitmap)
            }
            text(
                buildString {
                    appendLine("Create a Hindi slideshow voiceover narration for project \"$projectName\".")
                    if (topicHint.isNotBlank()) {
                        appendLine("Creator's theme/context: $topicHint")
                    }
                    appendLine("Target Regional Dialect: ${dialect.englishName} (${dialect.nativeName} — ${dialect.regionLabel})")
                    appendLine("Dialect Instruction: ${dialect.promptGuidance}")
                    appendLine("Voice Delivery Style: ${style.label} — ${style.directionPrompt}")
                    appendLine("Target Video Duration: ~$targetDurationSec seconds (~$targetWords Hindi words total).")
                    appendLine("Slides in storyboard order:")
                    appendLine(slideDescriptions)
                    appendLine("Provide one short Devanagari subtitle caption per slide in slideCaptions (${max(1, slides.size)} items).")
                }
            )
        }

        try {
            val jsonString = runWithFallback { model ->
                val buffer = StringBuilder()
                model.generateContentStream(promptContent).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                    }
                }
                buffer.toString()
            }

            if (jsonString.isBlank()) {
                throw IllegalStateException("AI returned an empty Hindi script response.")
            }

            val json = JSONObject(jsonString)
            val script = json.optString("devanagariScript").trim()
            val transliteration = json.optString("transliteration").trim()
            val notes = json.optString("dialectNotes").trim()
            val captionsArray = json.optJSONArray("slideCaptions")
            val captions = buildList {
                if (captionsArray != null) {
                    for (i in 0 until captionsArray.length()) {
                        add(captionsArray.optString(i).trim())
                    }
                }
            }

            if (script.isBlank()) {
                throw IllegalStateException("AI script output did not contain Devanagari text.")
            }

            GeneratedHindiScript(
                devanagariScript = script,
                transliteration = transliteration,
                slideCaptions = captions,
                dialectNotes = notes
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Hindi script generation timed out", e)
            throw IllegalStateException("Hindi script generation timed out. Please try again.", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Hindi script generation failed", e)
            throw e
        } finally {
            sampleBitmaps.forEach { if (!it.isRecycled) it.recycle() }
        }
    }

    override suspend fun synthesizeHindiVoice(
        projectId: String,
        scriptDevanagari: String,
        dialect: HindiDialect,
        style: VoiceStyle,
        gender: VoiceGender,
        speakingRate: Float,
        pitch: Float
    ): SynthesizedVoiceResult = withContext(Dispatchers.IO) {
        val paceLabel = when {
            speakingRate < 0.9f -> "slow, measured"
            speakingRate > 1.12f -> "brisk, energetic"
            else -> "natural conversational"
        }
        val prompt = buildString {
            appendLine("Read aloud the following Hindi narration script in a professional studio voice.")
            appendLine("Speaker: ${gender.label} Indian voice artist.")
            appendLine("Regional accent & dialect inflection: ${dialect.englishName} (${dialect.regionLabel}).")
            appendLine("Delivery style: ${style.label} — ${style.directionPrompt}. Pace: $paceLabel.")
            appendLine("Speak ONLY the Hindi script below clearly with authentic Indian pronunciation:")
            appendLine()
            append(scriptDevanagari.trim())
        }

        try {
            val response = withTimeout(TTS_TIMEOUT_MS) {
                ttsModel.generateContent(prompt)
            }

            val audioParts = response.candidates
                .firstOrNull()
                ?.content
                ?.parts
                ?.filterIsInstance<InlineDataPart>()
                ?.filter { it.mimeType.startsWith("audio/", ignoreCase = true) }
                .orEmpty()

            if (audioParts.isEmpty()) {
                throw IllegalStateException(
                    "Voice synthesis model did not return audio data. Check your network and try again."
                )
            }

            val mimeType = audioParts.first().mimeType.lowercase()
            val combinedBytes = ByteArrayOutputStream().use { out ->
                audioParts.forEach { out.write(it.inlineData) }
                out.toByteArray()
            }

            val voiceDir = File(context.cacheDir, "voiceovers").apply { mkdirs() }
            val safeProjectId = projectId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val timestamp = System.currentTimeMillis()

            val (outputFile, durationMs, peaks) = when {
                mimeType.contains("wav") -> {
                    val file = File(voiceDir, "vo_${safeProjectId}_$timestamp.wav")
                    file.writeBytes(combinedBytes)
                    val pcmSlice = if (combinedBytes.size > 44) {
                        combinedBytes.copyOfRange(44, combinedBytes.size)
                    } else {
                        combinedBytes
                    }
                    val sampleRate = readWavSampleRate(combinedBytes) ?: 24_000
                    val durMs = computePcmDurationMs(pcmSlice.size, sampleRate, 1, 16)
                    Triple(file, durMs, extractWaveformPeaks(pcmSlice))
                }

                mimeType.contains("mpeg") || mimeType.contains("mp3") -> {
                    val file = File(voiceDir, "vo_${safeProjectId}_$timestamp.mp3")
                    file.writeBytes(combinedBytes)
                    val estimatedMs = max(2000L, (scriptDevanagari.split(Regex("\\s+")).size * 430L))
                    Triple(file, estimatedMs, extractByteEnvelopePeaks(combinedBytes))
                }

                else -> {
                    // Raw linear PCM (e.g., audio/L16;codec=pcm;rate=24000)
                    val sampleRate = parseSampleRateFromMime(mimeType) ?: 24_000
                    val isBigEndian = mimeType.contains("l16") && !mimeType.contains("pcm")
                    val littleEndianPcm = if (isBigEndian) swapEndian16(combinedBytes) else combinedBytes
                    val file = File(voiceDir, "vo_${safeProjectId}_$timestamp.wav")
                    writePcmAsWav(file, littleEndianPcm, sampleRate, channels = 1, bitsPerSample = 16)
                    val durMs = computePcmDurationMs(littleEndianPcm.size, sampleRate, 1, 16)
                    Triple(file, durMs, extractWaveformPeaks(littleEndianPcm))
                }
            }

            SynthesizedVoiceResult(
                audioFilePath = outputFile.absolutePath,
                durationMs = max(1000L, durationMs),
                waveformPeaks = peaks,
                engineLabel = "Gemini AI Studio TTS • ${dialect.nativeName}"
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Hindi voice synthesis timed out", e)
            throw IllegalStateException("AI voice synthesis timed out. Please try again.", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Hindi voice synthesis failed", e)
            throw e
        }
    }

    private fun loadDownscaledBitmap(uriString: String, maxDim: Int): Bitmap? {
        return try {
            val uri = Uri.parse(uriString)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sampleSize = 1
            while (bounds.outWidth / sampleSize > maxDim * 2 || bounds.outHeight / sampleSize > maxDim * 2) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val raw = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            } ?: return null

            val ratio = min(maxDim.toFloat() / raw.width, maxDim.toFloat() / raw.height)
            if (ratio >= 1f) {
                raw
            } else {
                val scaled = Bitmap.createScaledBitmap(
                    raw,
                    max(1, (raw.width * ratio).toInt()),
                    max(1, (raw.height * ratio).toInt()),
                    true
                )
                if (scaled != raw) raw.recycle()
                scaled
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not decode slide image for multimodal prompt: $uriString", e)
            null
        }
    }

    private fun parseSampleRateFromMime(mime: String): Int? {
        val match = Regex("rate=(\\d+)").find(mime)
        return match?.groupValues?.getOrNull(1)?.toIntOrNull()
    }

    private fun readWavSampleRate(wavBytes: ByteArray): Int? {
        if (wavBytes.size < 28) return null
        return ByteBuffer.wrap(wavBytes, 24, 4).order(ByteOrder.LITTLE_ENDIAN).int
            .takeIf { it in 8000..96000 }
    }

    private fun swapEndian16(bytes: ByteArray): ByteArray {
        val out = bytes.copyOf()
        var i = 0
        while (i + 1 < out.size) {
            val tmp = out[i]
            out[i] = out[i + 1]
            out[i + 1] = tmp
            i += 2
        }
        return out
    }

    private fun computePcmDurationMs(
        byteCount: Int,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int
    ): Long {
        val bytesPerSec = sampleRate * channels * (bitsPerSample / 8)
        if (bytesPerSec <= 0) return 1000L
        return (byteCount * 1000L) / bytesPerSec
    }

    private fun writePcmAsWav(
        targetFile: File,
        pcmBytes: ByteArray,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int
    ) {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = channels * bitsPerSample / 8
        val dataSize = pcmBytes.size
        val chunkSize = 36 + dataSize

        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(chunkSize)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16)
            putShort(1) // PCM
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort(blockAlign.toShort())
            putShort(bitsPerSample.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataSize)
        }.array()

        FileOutputStream(targetFile).use { fos ->
            fos.write(header)
            fos.write(pcmBytes)
        }
    }

    private fun extractWaveformPeaks(pcm16Le: ByteArray, bars: Int = 36): List<Float> {
        val totalSamples = pcm16Le.size / 2
        if (totalSamples < bars) {
            return List(bars) { 0.25f }
        }
        val samplesPerBar = max(1, totalSamples / bars)
        val rawPeaks = FloatArray(bars)
        var maxRms = 0.001f

        val buffer = ByteBuffer.wrap(pcm16Le).order(ByteOrder.LITTLE_ENDIAN)
        for (bar in 0 until bars) {
            var sumSq = 0.0
            val start = bar * samplesPerBar
            val end = min(totalSamples, start + samplesPerBar)
            for (s in start until end) {
                val sample = buffer.getShort(s * 2).toFloat() / 32768f
                sumSq += sample * sample
            }
            val rms = sqrt(sumSq / max(1, end - start)).toFloat()
            rawPeaks[bar] = rms
            if (rms > maxRms) maxRms = rms
        }

        return rawPeaks.map { (it / maxRms).coerceIn(0.14f, 1.0f) }
    }

    private fun extractByteEnvelopePeaks(bytes: ByteArray, bars: Int = 36): List<Float> {
        if (bytes.size < bars) return List(bars) { 0.35f }
        val chunk = max(1, bytes.size / bars)
        return List(bars) { idx ->
            var acc = 0
            val start = idx * chunk
            val end = min(bytes.size, start + chunk)
            for (i in start until end) {
                acc += abs(bytes[i].toInt())
            }
            ((acc.toFloat() / max(1, end - start)) / 128f).coerceIn(0.18f, 1.0f)
        }
    }
}
