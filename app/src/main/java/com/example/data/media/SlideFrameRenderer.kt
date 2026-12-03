package com.example.data.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.example.domain.model.AspectFitMode
import com.example.domain.model.TransitionType
import com.example.domain.usecase.ComputeAutoAspectTransformUseCase
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Renders individual slideshow video frames onto an Android Canvas with automatic
 * aspect-ratio adjustment, smooth transitions, Ken Burns motion, and crisp Hindi subtitles.
 */
class SlideFrameRenderer(
    private val aspectTransformUseCase: ComputeAutoAspectTransformUseCase = ComputeAutoAspectTransformUseCase()
) {

    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val dimPaint = Paint().apply {
        color = Color.argb(128, 12, 14, 20)
    }
    private val subtitleBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(188, 17, 18, 24)
    }
    private val subtitleBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        color = Color.argb(140, 255, 122, 47)
    }
    private val subtitleTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }

    fun createBlurredBackdrop(source: Bitmap): Bitmap {
        val smallW = max(12, source.width / 18)
        val smallH = max(12, source.height / 18)
        val tiny = Bitmap.createScaledBitmap(source, smallW, smallH, true)
        val medium = Bitmap.createScaledBitmap(tiny, smallW * 3, smallH * 3, true)
        if (tiny != medium && tiny != source) tiny.recycle()
        return medium
    }

    fun renderFrame(
        canvas: Canvas,
        width: Int,
        height: Int,
        currentBitmap: Bitmap,
        currentBlur: Bitmap?,
        currentFitMode: AspectFitMode,
        slideProgress: Float,
        previousBitmap: Bitmap?,
        previousBlur: Bitmap?,
        previousFitMode: AspectFitMode?,
        transitionType: TransitionType,
        transitionProgress: Float, // 0f..1f during transition, 1f when settled
        caption: String,
        showCaption: Boolean
    ) {
        canvas.drawColor(Color.rgb(17, 18, 22))

        val settled = previousBitmap == null || transitionProgress >= 0.999f
        val easedT = smoothStep(transitionProgress.coerceIn(0f, 1f))

        if (settled) {
            val kenBurns = if (transitionType == TransitionType.KEN_BURNS_ZOOM) {
                1.0f + (0.10f * slideProgress.coerceIn(0f, 1f))
            } else {
                1.0f + (0.03f * slideProgress.coerceIn(0f, 1f))
            }
            drawSingleSlide(
                canvas = canvas,
                width = width,
                height = height,
                bitmap = currentBitmap,
                blurredBackdrop = currentBlur,
                fitMode = currentFitMode,
                alpha = 255,
                scaleBoost = kenBurns
            )
        } else {
            val prevBmp = previousBitmap!!
            val prevFit = previousFitMode ?: currentFitMode
            when (transitionType) {
                TransitionType.CROSSFADE,
                TransitionType.KEN_BURNS_ZOOM -> {
                    drawSingleSlide(canvas, width, height, prevBmp, previousBlur, prevFit, 255, 1.06f)
                    val scale = if (transitionType == TransitionType.KEN_BURNS_ZOOM) {
                        1.14f - (0.14f * easedT)
                    } else {
                        1.0f
                    }
                    drawSingleSlide(
                        canvas,
                        width,
                        height,
                        currentBitmap,
                        currentBlur,
                        currentFitMode,
                        (easedT * 255).toInt(),
                        scale
                    )
                }

                TransitionType.SLIDE_LEFT -> {
                    canvas.save()
                    canvas.translate(-width * easedT, 0f)
                    drawSingleSlide(canvas, width, height, prevBmp, previousBlur, prevFit, 255, 1.0f)
                    canvas.restore()

                    canvas.save()
                    canvas.translate(width * (1f - easedT), 0f)
                    drawSingleSlide(canvas, width, height, currentBitmap, currentBlur, currentFitMode, 255, 1.0f)
                    canvas.restore()
                }

                TransitionType.SLIDE_UP -> {
                    canvas.save()
                    canvas.translate(0f, -height * easedT * 0.4f)
                    drawSingleSlide(
                        canvas,
                        width,
                        height,
                        prevBmp,
                        previousBlur,
                        prevFit,
                        ((1f - easedT * 0.5f) * 255).toInt(),
                        1.0f
                    )
                    canvas.restore()

                    canvas.save()
                    canvas.translate(0f, height * (1f - easedT))
                    drawSingleSlide(canvas, width, height, currentBitmap, currentBlur, currentFitMode, 255, 1.0f)
                    canvas.restore()
                }

                TransitionType.WIPE_REVEAL -> {
                    drawSingleSlide(canvas, width, height, prevBmp, previousBlur, prevFit, 255, 1.0f)
                    canvas.save()
                    canvas.clipRect(0f, 0f, width * easedT, height.toFloat())
                    drawSingleSlide(canvas, width, height, currentBitmap, currentBlur, currentFitMode, 255, 1.0f)
                    canvas.restore()
                }

                TransitionType.IRIS_DISSOLVE -> {
                    drawSingleSlide(canvas, width, height, prevBmp, previousBlur, prevFit, 255, 1.0f)
                    val maxRadius = hypot(width / 2f, height / 2f)
                    val path = Path().apply {
                        addCircle(width / 2f, height / 2f, maxRadius * easedT, Path.Direction.CW)
                    }
                    canvas.save()
                    canvas.clipPath(path)
                    drawSingleSlide(canvas, width, height, currentBitmap, currentBlur, currentFitMode, 255, 1.0f)
                    canvas.restore()
                }
            }
        }

        // Subtle cinematic vignette at bottom for caption legibility
        if (showCaption && caption.isNotBlank()) {
            drawSubtitleOverlay(canvas, width, height, caption)
        }
    }

    private fun drawSingleSlide(
        canvas: Canvas,
        width: Int,
        height: Int,
        bitmap: Bitmap,
        blurredBackdrop: Bitmap?,
        fitMode: AspectFitMode,
        alpha: Int,
        scaleBoost: Float
    ) {
        val transform = aspectTransformUseCase(
            sourceWidth = bitmap.width,
            sourceHeight = bitmap.height,
            targetWidth = width,
            targetHeight = height,
            fitMode = fitMode
        )

        bitmapPaint.alpha = alpha.coerceIn(0, 255)

        if (transform.requiresBlurredBackdrop && blurredBackdrop != null) {
            val fillTransform = aspectTransformUseCase(
                sourceWidth = blurredBackdrop.width,
                sourceHeight = blurredBackdrop.height,
                targetWidth = width,
                targetHeight = height,
                fitMode = AspectFitMode.SMART_FILL
            )
            val blurSrc = Rect(
                fillTransform.sourceCropLeft.toInt(),
                fillTransform.sourceCropTop.toInt(),
                fillTransform.sourceCropRight.toInt(),
                fillTransform.sourceCropBottom.toInt()
            )
            val blurDst = RectF(0f, 0f, width.toFloat(), height.toFloat())
            canvas.drawBitmap(blurredBackdrop, blurSrc, blurDst, bitmapPaint)
            dimPaint.alpha = (alpha * 0.45f).toInt().coerceIn(0, 255)
            canvas.drawRect(blurDst, dimPaint)
        }

        val srcRect = Rect(
            transform.sourceCropLeft.toInt().coerceIn(0, bitmap.width - 1),
            transform.sourceCropTop.toInt().coerceIn(0, bitmap.height - 1),
            transform.sourceCropRight.toInt().coerceIn(1, bitmap.width),
            transform.sourceCropBottom.toInt().coerceIn(1, bitmap.height)
        )
        val dstRect = RectF(
            transform.destLeft,
            transform.destTop,
            transform.destRight,
            transform.destBottom
        )

        canvas.save()
        if (scaleBoost > 1.001f) {
            canvas.scale(scaleBoost, scaleBoost, dstRect.centerX(), dstRect.centerY())
        }
        canvas.drawBitmap(bitmap, srcRect, dstRect, bitmapPaint)
        canvas.restore()
    }

    private fun drawSubtitleOverlay(canvas: Canvas, width: Int, height: Int, caption: String) {
        val gradientPaint = Paint().apply {
            shader = LinearGradient(
                0f,
                height * 0.72f,
                0f,
                height.toFloat(),
                Color.TRANSPARENT,
                Color.argb(185, 10, 12, 18),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, height * 0.72f, width.toFloat(), height.toFloat(), gradientPaint)

        val textSizePx = max(24f, min(width, height) * 0.044f)
        subtitleTextPaint.textSize = textSizePx
        val maxLineWidth = width * 0.82f
        val lines = wrapText(caption.trim(), subtitleTextPaint, maxLineWidth).take(2)
        if (lines.isEmpty()) return

        val lineHeight = textSizePx * 1.35f
        val blockHeight = lines.size * lineHeight + textSizePx * 0.85f
        val widestLine = lines.maxOf { subtitleTextPaint.measureText(it) }
        val pillWidth = min(width * 0.9f, widestLine + textSizePx * 1.8f)

        val left = (width - pillWidth) / 2f
        val bottom = height - (height * 0.07f)
        val top = bottom - blockHeight
        val pillRect = RectF(left, top, left + pillWidth, bottom)
        val radius = textSizePx * 0.7f

        canvas.drawRoundRect(pillRect, radius, radius, subtitleBgPaint)
        canvas.drawRoundRect(pillRect, radius, radius, subtitleBorderPaint)

        var baselineY = top + textSizePx * 1.15f
        lines.forEach { line ->
            canvas.drawText(line, width / 2f, baselineY, subtitleTextPaint)
            baselineY += lineHeight
        }
    }

    private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        val words = text.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty()) return emptyList()
        val lines = mutableListOf<String>()
        var current = StringBuilder()
        for (word in words) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (paint.measureText(candidate) <= maxWidth) {
                current = StringBuilder(candidate)
            } else {
                if (current.isNotEmpty()) lines.add(current.toString())
                current = StringBuilder(word)
            }
        }
        if (current.isNotEmpty()) lines.add(current.toString())
        return lines
    }

    private fun smoothStep(t: Float): Float = t * t * (3f - 2f * t)
}
