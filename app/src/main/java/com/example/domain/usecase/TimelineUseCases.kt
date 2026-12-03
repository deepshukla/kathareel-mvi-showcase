package com.example.domain.usecase

import com.example.domain.model.AspectFitMode
import com.example.domain.model.AspectTransformResult
import com.example.domain.model.SlideItem
import com.example.domain.model.TimelineMetrics
import com.example.domain.model.VideoProject
import com.example.domain.model.roundToEven
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Single Responsibility: Pure drag-and-drop slide reordering and index normalization.
 */
class ReorderSlidesUseCase {
    operator fun invoke(
        slides: List<SlideItem>,
        fromIndex: Int,
        toIndex: Int
    ): List<SlideItem> {
        if (slides.size <= 1) return slides.mapIndexed { index, item -> item.copy(orderIndex = index) }
        val safeFrom = fromIndex.coerceIn(0, slides.lastIndex)
        val safeTo = toIndex.coerceIn(0, slides.lastIndex)
        if (safeFrom == safeTo) {
            return slides.mapIndexed { index, item -> item.copy(orderIndex = index) }
        }
        val mutable = slides.toMutableList()
        val moved = mutable.removeAt(safeFrom)
        mutable.add(safeTo, moved)
        return mutable.mapIndexed { index, item -> item.copy(orderIndex = index) }
    }
}

/**
 * Single Responsibility: Computes timeline durations, output dimensions, file size estimate,
 * and recommended Hindi narration word count for natural pacing (~2.2 Hindi words/sec).
 */
class CalculateTimelineMetricsUseCase {
    operator fun invoke(project: VideoProject): TimelineMetrics {
        var cursor = 0L
        val offsets = mutableListOf<Long>()
        project.slides.forEach { slide ->
            offsets.add(cursor)
            cursor += slide.durationMs.coerceIn(MIN_SLIDE_DURATION_MS, MAX_SLIDE_DURATION_MS)
        }
        val totalDurationMs = cursor
        val scale = project.exportQuality.scaleFactor
        val outputWidth = roundToEven(project.aspectRatio.baseWidth * scale)
        val outputHeight = roundToEven(project.aspectRatio.baseHeight * scale)
        val fps = project.exportQuality.fps

        val durationSeconds = totalDurationMs / 1000.0
        val totalBitrateBps = project.exportQuality.videoBitrateBps +
            if (project.musicTrack.isEnabled || project.voiceover.hasSynthesizedAudio) {
                project.exportQuality.audioBitrateBps
            } else {
                0
            }
        val estimatedBytes = (totalBitrateBps / 8.0) * durationSeconds
        val estimatedMb = ((estimatedBytes / (1024.0 * 1024.0)) * 100.0).roundToInt() / 100.0
        val recommendedWords = max(8, (durationSeconds * 2.2).roundToInt())

        return TimelineMetrics(
            totalDurationMs = totalDurationMs,
            slideStartOffsetsMs = offsets,
            outputWidth = outputWidth,
            outputHeight = outputHeight,
            fps = fps,
            estimatedFileSizeMb = estimatedMb,
            recommendedHindiWordCount = recommendedWords
        )
    }

    companion object {
        const val MIN_SLIDE_DURATION_MS = 1000L
        const val MAX_SLIDE_DURATION_MS = 15_000L
    }
}

/**
 * Single Responsibility: Automatic aspect-ratio adjustment geometry calculator.
 * Works purely on dimensions so it can be shared between live Compose previews,
 * the Android Canvas VideoExportEngine, and fast JVM unit tests.
 */
class ComputeAutoAspectTransformUseCase {
    operator fun invoke(
        sourceWidth: Int,
        sourceHeight: Int,
        targetWidth: Int,
        targetHeight: Int,
        fitMode: AspectFitMode
    ): AspectTransformResult {
        require(sourceWidth > 0 && sourceHeight > 0) { "Source dimensions must be positive" }
        require(targetWidth > 0 && targetHeight > 0) { "Target dimensions must be positive" }

        val srcRatio = sourceWidth.toFloat() / sourceHeight.toFloat()
        val dstRatio = targetWidth.toFloat() / targetHeight.toFloat()

        return when (fitMode) {
            AspectFitMode.SMART_FILL -> {
                if (srcRatio > dstRatio) {
                    val cropW = sourceHeight * dstRatio
                    val left = (sourceWidth - cropW) / 2f
                    AspectTransformResult(
                        sourceCropLeft = left,
                        sourceCropTop = 0f,
                        sourceCropRight = left + cropW,
                        sourceCropBottom = sourceHeight.toFloat(),
                        destLeft = 0f,
                        destTop = 0f,
                        destRight = targetWidth.toFloat(),
                        destBottom = targetHeight.toFloat(),
                        requiresBlurredBackdrop = false
                    )
                } else {
                    val cropH = sourceWidth / dstRatio
                    val top = (sourceHeight - cropH) / 2f
                    AspectTransformResult(
                        sourceCropLeft = 0f,
                        sourceCropTop = top,
                        sourceCropRight = sourceWidth.toFloat(),
                        sourceCropBottom = top + cropH,
                        destLeft = 0f,
                        destTop = 0f,
                        destRight = targetWidth.toFloat(),
                        destBottom = targetHeight.toFloat(),
                        requiresBlurredBackdrop = false
                    )
                }
            }

            AspectFitMode.BLUR_PILLARBOX,
            AspectFitMode.FIT_LETTERBOX -> {
                val scale = min(
                    targetWidth.toFloat() / sourceWidth.toFloat(),
                    targetHeight.toFloat() / sourceHeight.toFloat()
                )
                val drawW = sourceWidth * scale
                val drawH = sourceHeight * scale
                val left = (targetWidth - drawW) / 2f
                val top = (targetHeight - drawH) / 2f
                val ratioDiff = kotlin.math.abs(srcRatio - dstRatio)
                AspectTransformResult(
                    sourceCropLeft = 0f,
                    sourceCropTop = 0f,
                    sourceCropRight = sourceWidth.toFloat(),
                    sourceCropBottom = sourceHeight.toFloat(),
                    destLeft = left,
                    destTop = top,
                    destRight = left + drawW,
                    destBottom = top + drawH,
                    requiresBlurredBackdrop = fitMode == AspectFitMode.BLUR_PILLARBOX && ratioDiff > 0.02f
                )
            }
        }
    }
}

sealed interface ExportValidationResult {
    data class Valid(val warnings: List<String> = emptyList()) : ExportValidationResult
    data class Invalid(val errors: List<String>) : ExportValidationResult
}

/**
 * Single Responsibility: Validates a VideoProject before launching hardware video encoding.
 */
class ValidateProjectForExportUseCase(
    private val calculateTimelineMetrics: CalculateTimelineMetricsUseCase = CalculateTimelineMetricsUseCase()
) {
    operator fun invoke(project: VideoProject): ExportValidationResult {
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        if (project.name.isBlank()) {
            errors.add("Project title cannot be empty.")
        }
        if (project.slides.isEmpty()) {
            errors.add("Add at least one image to your storyboard before exporting.")
        }
        if (project.slides.any { it.durationMs < CalculateTimelineMetricsUseCase.MIN_SLIDE_DURATION_MS }) {
            errors.add("Every slide must be at least 1.0 second long.")
        }

        val metrics = calculateTimelineMetrics(project)
        if (metrics.totalDurationMs > MAX_PROJECT_DURATION_MS) {
            errors.add("Total video length exceeds the 5-minute mobile export limit.")
        }

        if (project.voiceover.scriptDevanagari.isNotBlank() && !project.voiceover.hasSynthesizedAudio) {
            warnings.add("You wrote a Hindi script that has not been synthesized into voice audio yet.")
        }
        if (project.voiceover.hasSynthesizedAudio && project.musicTrack.isEnabled && project.musicVolume > 0.7f) {
            warnings.add("Background music is loud (>70%) and may overpower your Hindi narration.")
        }

        return if (errors.isEmpty()) {
            ExportValidationResult.Valid(warnings)
        } else {
            ExportValidationResult.Invalid(errors)
        }
    }

    companion object {
        const val MAX_PROJECT_DURATION_MS = 300_000L
    }
}
