package com.example.data.media

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import com.example.domain.model.BuiltInMusicMood
import com.example.domain.model.ExportProgress
import com.example.domain.model.ExportStage
import com.example.domain.model.VideoProject
import com.example.domain.repository.VideoExportEngine
import com.example.domain.usecase.CalculateTimelineMetricsUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.min

private const val TAG = "AndroidVideoExport"
private const val AUDIO_SAMPLE_RATE = 24_000

/**
 * Real Android MediaCodec (H.264 + AAC) + MediaMuxer slideshow video encoder.
 * Renders custom transitions, auto-fitted social aspect ratios, Hindi captions,
 * and mixed Hindi voiceover + background music into a shareable MP4 file.
 */
class AndroidVideoExportEngine(
    private val context: Context,
    private val metricsUseCase: CalculateTimelineMetricsUseCase = CalculateTimelineMetricsUseCase(),
    private val frameRenderer: SlideFrameRenderer = SlideFrameRenderer()
) : VideoExportEngine {

    private data class LoadedSlide(
        val bitmap: Bitmap,
        val blurBitmap: Bitmap?,
        val durationMs: Long,
        val startMs: Long
    )

    override fun exportProject(project: VideoProject): Flow<ExportProgress> = flow {
        val metrics = metricsUseCase(project)
        val width = metrics.outputWidth
        val height = metrics.outputHeight
        val fps = metrics.fps
        val totalDurationMs = metrics.totalDurationMs.coerceAtLeast(1000L)
        val totalFrames = max(1, ((totalDurationMs / 1000.0) * fps).toInt())

        emit(ExportProgress(ExportStage.PREPARING, percent = 4, totalFrames = totalFrames))

        val loadedSlides = mutableListOf<LoadedSlide>()
        var videoEncoder: MediaCodec? = null
        var audioEncoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false

        val exportsDir = File(context.filesDir, "exports").apply { mkdirs() }
        val safeTitle = project.name.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(28).ifBlank { "reel" }
        val outFile = File(exportsDir, "KathaReel_${safeTitle}_${System.currentTimeMillis()}.mp4")

        try {
            // 1. Decode slide bitmaps cleanly scaled for output resolution
            var offsetCursor = 0L
            project.slides.forEachIndexed { idx, slide ->
                currentCoroutineContext().ensureActive()
                val bmp = decodeScaledBitmap(slide.imageUri, max(width, height))
                    ?: throw IllegalStateException("Could not load image for slide ${idx + 1}.")
                val blur = frameRenderer.createBlurredBackdrop(bmp)
                loadedSlides.add(
                    LoadedSlide(
                        bitmap = bmp,
                        blurBitmap = blur,
                        durationMs = slide.durationMs,
                        startMs = offsetCursor
                    )
                )
                offsetCursor += slide.durationMs
            }

            // 2. Prepare mixed PCM audio track (Hindi voiceover + Background Music)
            emit(ExportProgress(ExportStage.MIXING_AUDIO, percent = 14, totalFrames = totalFrames))
            val mixedPcm = buildMixedAudioPcm(project, totalDurationMs)
            val includeAudio = mixedPcm != null && mixedPcm.isNotEmpty()

            // 3. Configure H.264 video encoder with Surface input
            val videoFormat = MediaFormat.createVideoFormat(
                MediaFormat.MIMETYPE_VIDEO_AVC,
                width,
                height
            ).apply {
                setInteger(
                    MediaFormat.KEY_COLOR_FORMAT,
                    MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface
                )
                setInteger(MediaFormat.KEY_BIT_RATE, project.exportQuality.videoBitrateBps)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }

            val activeVideoEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC).apply {
                configure(videoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            }
            videoEncoder = activeVideoEncoder
            val inputSurface = activeVideoEncoder.createInputSurface()
            activeVideoEncoder.start()

            // 4. Optional AAC audio encoder
            if (includeAudio) {
                val audioFormat = MediaFormat.createAudioFormat(
                    MediaFormat.MIMETYPE_AUDIO_AAC,
                    AUDIO_SAMPLE_RATE,
                    1
                ).apply {
                    setInteger(
                        MediaFormat.KEY_AAC_PROFILE,
                        MediaCodecInfo.CodecProfileLevel.AACObjectLC
                    )
                    setInteger(MediaFormat.KEY_BIT_RATE, project.exportQuality.audioBitrateBps)
                    setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16_384)
                }
                audioEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
                    configure(audioFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                    start()
                }
            }

            val activeMuxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = activeMuxer

            var videoTrackIndex = -1
            var audioTrackIndex = -1
            val pendingVideoSamples = mutableListOf<Pair<ByteArray, MediaCodec.BufferInfo>>()
            val pendingAudioSamples = mutableListOf<Pair<ByteArray, MediaCodec.BufferInfo>>()

            fun tryStartMuxer() {
                if (muxerStarted) return
                val ready = videoTrackIndex >= 0 && (!includeAudio || audioTrackIndex >= 0)
                if (ready) {
                    activeMuxer.start()
                    muxerStarted = true
                    pendingVideoSamples.forEach { (bytes, info) ->
                        activeMuxer.writeSampleData(videoTrackIndex, ByteBuffer.wrap(bytes), info)
                    }
                    pendingVideoSamples.clear()
                    pendingAudioSamples.forEach { (bytes, info) ->
                        activeMuxer.writeSampleData(audioTrackIndex, ByteBuffer.wrap(bytes), info)
                    }
                    pendingAudioSamples.clear()
                }
            }

            val videoBufferInfo = MediaCodec.BufferInfo()
            val audioBufferInfo = MediaCodec.BufferInfo()

            fun drainVideo(endOfStream: Boolean) {
                if (endOfStream) {
                    activeVideoEncoder.signalEndOfInputStream()
                }
                while (true) {
                    val outputIndex = activeVideoEncoder.dequeueOutputBuffer(videoBufferInfo, 10_000L)
                    when {
                        outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!endOfStream) break
                        }

                        outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            videoTrackIndex = activeMuxer.addTrack(activeVideoEncoder.outputFormat)
                            tryStartMuxer()
                        }

                        outputIndex >= 0 -> {
                            val encoded = activeVideoEncoder.getOutputBuffer(outputIndex)
                            if (encoded != null && videoBufferInfo.size > 0 &&
                                (videoBufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0
                            ) {
                                encoded.position(videoBufferInfo.offset)
                                encoded.limit(videoBufferInfo.offset + videoBufferInfo.size)
                                if (muxerStarted) {
                                    activeMuxer.writeSampleData(videoTrackIndex, encoded, videoBufferInfo)
                                } else {
                                    val copy = ByteArray(videoBufferInfo.size)
                                    encoded.get(copy)
                                    val infoCopy = MediaCodec.BufferInfo().apply {
                                        set(0, copy.size, videoBufferInfo.presentationTimeUs, videoBufferInfo.flags)
                                    }
                                    pendingVideoSamples.add(copy to infoCopy)
                                }
                            }
                            activeVideoEncoder.releaseOutputBuffer(outputIndex, false)
                            if ((videoBufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                break
                            }
                        }
                    }
                }
            }

            fun drainAudio(endOfStream: Boolean) {
                val enc = audioEncoder ?: return
                while (true) {
                    val outputIndex = enc.dequeueOutputBuffer(audioBufferInfo, 10_000L)
                    when {
                        outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!endOfStream) break
                        }

                        outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            audioTrackIndex = activeMuxer.addTrack(enc.outputFormat)
                            tryStartMuxer()
                        }

                        outputIndex >= 0 -> {
                            val encoded = enc.getOutputBuffer(outputIndex)
                            if (encoded != null && audioBufferInfo.size > 0 &&
                                (audioBufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0
                            ) {
                                encoded.position(audioBufferInfo.offset)
                                encoded.limit(audioBufferInfo.offset + audioBufferInfo.size)
                                if (muxerStarted) {
                                    activeMuxer.writeSampleData(audioTrackIndex, encoded, audioBufferInfo)
                                } else {
                                    val copy = ByteArray(audioBufferInfo.size)
                                    encoded.get(copy)
                                    val infoCopy = MediaCodec.BufferInfo().apply {
                                        set(0, copy.size, audioBufferInfo.presentationTimeUs, audioBufferInfo.flags)
                                    }
                                    pendingAudioSamples.add(copy to infoCopy)
                                }
                            }
                            enc.releaseOutputBuffer(outputIndex, false)
                            if ((audioBufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                break
                            }
                        }
                    }
                }
            }

            // 5. Encode AAC audio samples upfront if audio exists so muxer can start immediately
            if (includeAudio && mixedPcm != null && audioEncoder != null) {
                val pcmBytes = shortsToLittleEndianBytes(mixedPcm)
                val chunkSize = 2048
                var offset = 0
                var sampleCursor = 0L
                while (offset < pcmBytes.size) {
                    currentCoroutineContext().ensureActive()
                    val inputIndex = audioEncoder.dequeueInputBuffer(10_000L)
                    if (inputIndex >= 0) {
                        val buf = audioEncoder.getInputBuffer(inputIndex) ?: continue
                        buf.clear()
                        val toWrite = min(chunkSize, min(buf.capacity(), pcmBytes.size - offset))
                        buf.put(pcmBytes, offset, toWrite)
                        val ptsUs = (sampleCursor * 1_000_000L) / AUDIO_SAMPLE_RATE
                        audioEncoder.queueInputBuffer(inputIndex, 0, toWrite, ptsUs, 0)
                        offset += toWrite
                        sampleCursor += (toWrite / 2)
                    }
                    drainAudio(endOfStream = false)
                }
                // Signal audio EOS
                val eosIndex = audioEncoder.dequeueInputBuffer(10_000L)
                if (eosIndex >= 0) {
                    val ptsUs = (sampleCursor * 1_000_000L) / AUDIO_SAMPLE_RATE
                    audioEncoder.queueInputBuffer(
                        eosIndex,
                        0,
                        0,
                        ptsUs,
                        MediaCodec.BUFFER_FLAG_END_OF_STREAM
                    )
                }
                drainAudio(endOfStream = true)
            }

            // 6. Render & encode video frames with transitions
            val progressStep = max(1, totalFrames / 24)
            for (frameIndex in 0 until totalFrames) {
                currentCoroutineContext().ensureActive()
                val timeMs = (frameIndex * 1000L) / fps
                val slideIdx = findSlideIndexAt(loadedSlides, timeMs)
                val activeLoaded = loadedSlides[slideIdx]
                val activeSlideModel = project.slides[slideIdx]
                val localMs = (timeMs - activeLoaded.startMs).coerceAtLeast(0L)
                val slideProgress = (localMs.toFloat() / activeLoaded.durationMs.coerceAtLeast(1L)).coerceIn(0f, 1f)

                val transDuration = activeSlideModel.transition.durationMs
                    .coerceAtMost(activeLoaded.durationMs / 2L)
                val inTransition = slideIdx > 0 && localMs < transDuration && transDuration > 0L
                val prevLoaded = if (inTransition) loadedSlides[slideIdx - 1] else null
                val prevFitMode = if (inTransition) project.slides[slideIdx - 1].aspectFitMode else null
                val transProgress = if (inTransition) {
                    localMs.toFloat() / transDuration.toFloat()
                } else {
                    1f
                }

                val canvas = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    inputSurface.lockHardwareCanvas()
                } else {
                    inputSurface.lockCanvas(null)
                }
                try {
                    frameRenderer.renderFrame(
                        canvas = canvas,
                        width = width,
                        height = height,
                        currentBitmap = activeLoaded.bitmap,
                        currentBlur = activeLoaded.blurBitmap,
                        currentFitMode = activeSlideModel.aspectFitMode,
                        slideProgress = slideProgress,
                        previousBitmap = prevLoaded?.bitmap,
                        previousBlur = prevLoaded?.blurBitmap,
                        previousFitMode = prevFitMode,
                        transitionType = activeSlideModel.transition,
                        transitionProgress = transProgress,
                        caption = activeSlideModel.caption,
                        showCaption = project.showCaptionsInVideo
                    )
                } finally {
                    inputSurface.unlockCanvasAndPost(canvas)
                }

                drainVideo(endOfStream = false)

                if (frameIndex % progressStep == 0 || frameIndex == totalFrames - 1) {
                    val pct = 18 + ((frameIndex + 1) * 74 / totalFrames)
                    emit(
                        ExportProgress(
                            stage = ExportStage.RENDERING_FRAMES,
                            percent = pct.coerceIn(18, 92),
                            currentFrame = frameIndex + 1,
                            totalFrames = totalFrames
                        )
                    )
                }
            }

            emit(
                ExportProgress(
                    stage = ExportStage.FINALIZING,
                    percent = 95,
                    currentFrame = totalFrames,
                    totalFrames = totalFrames
                )
            )
            drainVideo(endOfStream = true)

            if (muxerStarted) {
                muxer.stop()
            }
            muxer.release()
            muxer = null

            videoEncoder.stop()
            videoEncoder.release()
            videoEncoder = null

            audioEncoder?.stop()
            audioEncoder?.release()
            audioEncoder = null

            // Publish copy into Android MediaStore Movies/KathaReel on API 29+ (zero permissions needed)
            publishToMediaStoreGallery(outFile, project.name)

            emit(
                ExportProgress(
                    stage = ExportStage.COMPLETED,
                    percent = 100,
                    currentFrame = totalFrames,
                    totalFrames = totalFrames,
                    outputPath = outFile.absolutePath,
                    fileSizeBytes = outFile.length()
                )
            )
        } catch (e: CancellationException) {
            outFile.delete()
            emit(ExportProgress(ExportStage.CANCELLED, percent = 0))
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Video export failed", e)
            outFile.delete()
            emit(
                ExportProgress(
                    stage = ExportStage.FAILED,
                    percent = 0,
                    errorMessage = e.localizedMessage ?: "Hardware encoder failed on this device."
                )
            )
        } finally {
            try {
                videoEncoder?.release()
            } catch (_: Exception) {
            }
            try {
                audioEncoder?.release()
            } catch (_: Exception) {
            }
            try {
                muxer?.release()
            } catch (_: Exception) {
            }
            loadedSlides.forEach {
                if (!it.bitmap.isRecycled) it.bitmap.recycle()
                if (it.blurBitmap != null && !it.blurBitmap.isRecycled) it.blurBitmap.recycle()
            }
        }
    }.flowOn(Dispatchers.IO)

    private fun findSlideIndexAt(slides: List<LoadedSlide>, timeMs: Long): Int {
        for (i in slides.indices.reversed()) {
            if (timeMs >= slides[i].startMs) return i
        }
        return 0
    }

    private fun decodeScaledBitmap(uriString: String, maxTargetDim: Int): Bitmap? {
        return try {
            val uri = Uri.parse(uriString)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sampleSize = 1
            while (bounds.outWidth / sampleSize > maxTargetDim * 2 ||
                bounds.outHeight / sampleSize > maxTargetDim * 2
            ) {
                sampleSize *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to decode slide bitmap: $uriString", e)
            null
        }
    }

    private fun buildMixedAudioPcm(project: VideoProject, totalDurationMs: Long): ShortArray? {
        val totalSamples = ((totalDurationMs / 1000.0) * AUDIO_SAMPLE_RATE).toInt().coerceAtLeast(1)
        val hasVoice = !project.voiceover.audioFilePath.isNullOrBlank() &&
            File(project.voiceover.audioFilePath).exists()
        val hasMusic = project.musicTrack.isEnabled

        if (!hasVoice && !hasMusic) return null

        val mix = FloatArray(totalSamples)

        if (hasVoice) {
            val voicePcm = readWavToPcm24k(File(project.voiceover.audioFilePath!!))
            val gain = project.voiceoverVolume.coerceIn(0f, 1.2f)
            val limit = min(totalSamples, voicePcm.size)
            for (i in 0 until limit) {
                mix[i] += (voicePcm[i].toFloat() / 32768f) * gain
            }
        }

        if (hasMusic) {
            val musicPcm = when {
                project.musicTrack.customUri != null -> {
                    decodeAudioUriToPcm24k(Uri.parse(project.musicTrack.customUri), totalDurationMs)
                }

                project.musicTrack.builtInMood != null &&
                    project.musicTrack.builtInMood != BuiltInMusicMood.NONE -> {
                    ProceduralMusicGenerator.generatePcmSamples(
                        mood = project.musicTrack.builtInMood,
                        durationMs = totalDurationMs,
                        sampleRate = AUDIO_SAMPLE_RATE
                    )
                }

                else -> ShortArray(0)
            }
            // Gently duck background music when Hindi voiceover is active
            val duckFactor = if (hasVoice) 0.55f else 1.0f
            val gain = project.musicVolume.coerceIn(0f, 1f) * duckFactor
            if (musicPcm.isNotEmpty()) {
                for (i in 0 until totalSamples) {
                    val sample = musicPcm[i % musicPcm.size]
                    mix[i] += (sample.toFloat() / 32768f) * gain
                }
            }
        }

        return ShortArray(totalSamples) { i ->
            (mix[i].coerceIn(-0.96f, 0.96f) * 32767f).toInt().toShort()
        }
    }

    private fun readWavToPcm24k(file: File): ShortArray {
        return try {
            val bytes = file.readBytes()
            if (bytes.size <= 44) return ShortArray(0)
            val srcRate = ByteBuffer.wrap(bytes, 24, 4).order(ByteOrder.LITTLE_ENDIAN).int
                .takeIf { it in 8000..96000 } ?: AUDIO_SAMPLE_RATE
            val channels = ByteBuffer.wrap(bytes, 22, 2).order(ByteOrder.LITTLE_ENDIAN).short
                .toInt().coerceIn(1, 2)
            val pcmStart = findWavDataOffset(bytes)
            val pcmLen = (bytes.size - pcmStart).coerceAtLeast(0)
            val rawShorts = ShortArray(pcmLen / 2)
            ByteBuffer.wrap(bytes, pcmStart, pcmLen).order(ByteOrder.LITTLE_ENDIAN)
                .asShortBuffer()
                .get(rawShorts)

            val mono = if (channels == 2) {
                ShortArray(rawShorts.size / 2) { i ->
                    ((rawShorts[i * 2].toInt() + rawShorts[i * 2 + 1].toInt()) / 2).toShort()
                }
            } else {
                rawShorts
            }
            resamplePcm(mono, srcRate, AUDIO_SAMPLE_RATE)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read WAV voiceover PCM", e)
            ShortArray(0)
        }
    }

    private fun findWavDataOffset(bytes: ByteArray): Int {
        var idx = 12
        while (idx + 8 < bytes.size) {
            val tag = String(bytes, idx, 4, Charsets.US_ASCII)
            val chunkSize = ByteBuffer.wrap(bytes, idx + 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
            if (tag == "data") return idx + 8
            idx += 8 + chunkSize.coerceAtLeast(0)
        }
        return 44
    }

    private fun decodeAudioUriToPcm24k(uri: Uri, maxDurationMs: Long): ShortArray {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        return try {
            extractor.setDataSource(context, uri, null)
            var audioTrack = -1
            var trackFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrack = i
                    trackFormat = fmt
                    break
                }
            }
            if (audioTrack < 0 || trackFormat == null) return ShortArray(0)
            extractor.selectTrack(audioTrack)

            val mime = trackFormat.getString(MediaFormat.KEY_MIME)!!
            val srcRate = trackFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val channels = trackFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)

            decoder = MediaCodec.createDecoderByType(mime).apply {
                configure(trackFormat, null, null, 0)
                start()
            }

            val pcmOut = ByteArrayOutputStream()
            val info = MediaCodec.BufferInfo()
            val maxBytes = ((maxDurationMs / 1000.0) * srcRate * channels * 2).toInt()
            var inputDone = false
            var outputDone = false

            while (!outputDone && pcmOut.size() < maxBytes) {
                if (!inputDone) {
                    val inIdx = decoder.dequeueInputBuffer(5_000L)
                    if (inIdx >= 0) {
                        val buf = decoder.getInputBuffer(inIdx)!!
                        val sampleSize = extractor.readSampleData(buf, 0)
                        if (sampleSize < 0) {
                            decoder.queueInputBuffer(
                                inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            inputDone = true
                        } else {
                            decoder.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIdx = decoder.dequeueOutputBuffer(info, 5_000L)
                if (outIdx >= 0) {
                    val outBuf = decoder.getOutputBuffer(outIdx)
                    if (outBuf != null && info.size > 0) {
                        val chunk = ByteArray(info.size)
                        outBuf.position(info.offset)
                        outBuf.get(chunk)
                        pcmOut.write(chunk)
                    }
                    decoder.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true
                    }
                }
            }

            val bytes = pcmOut.toByteArray()
            val rawShorts = ShortArray(bytes.size / 2)
            ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(rawShorts)
            val mono = if (channels == 2) {
                ShortArray(rawShorts.size / 2) { i ->
                    ((rawShorts[i * 2].toInt() + rawShorts[i * 2 + 1].toInt()) / 2).toShort()
                }
            } else {
                rawShorts
            }
            resamplePcm(mono, srcRate, AUDIO_SAMPLE_RATE)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to decode custom music URI; proceeding without custom track", e)
            ShortArray(0)
        } finally {
            try {
                decoder?.stop()
                decoder?.release()
            } catch (_: Exception) {
            }
            try {
                extractor.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun resamplePcm(input: ShortArray, srcRate: Int, dstRate: Int): ShortArray {
        if (input.isEmpty() || srcRate == dstRate || srcRate <= 0) return input
        val ratio = srcRate.toDouble() / dstRate.toDouble()
        val outLen = max(1, (input.size / ratio).toInt())
        return ShortArray(outLen) { i ->
            val srcPos = min(input.lastIndex, (i * ratio).toInt())
            input[srcPos]
        }
    }

    private fun shortsToLittleEndianBytes(samples: ShortArray): ByteArray {
        val buf = ByteBuffer.allocate(samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        samples.forEach { buf.putShort(it) }
        return buf.array()
    }

    private fun publishToMediaStoreGallery(sourceFile: File, projectName: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        try {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, sourceFile.name)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(
                    MediaStore.Video.Media.RELATIVE_PATH,
                    "${Environment.DIRECTORY_MOVIES}/KathaReel"
                )
                put(MediaStore.Video.Media.TITLE, projectName)
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val uri = context.contentResolver.insert(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                values
            ) ?: return

            context.contentResolver.openOutputStream(uri)?.use { out ->
                FileInputStream(sourceFile).use { input ->
                    input.copyTo(out)
                }
            }

            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            context.contentResolver.update(uri, values, null, null)
        } catch (e: Exception) {
            Log.w(TAG, "MediaStore gallery publish skipped (app-scoped export still succeeded)", e)
        }
    }
}
