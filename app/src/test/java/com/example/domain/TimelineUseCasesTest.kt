package com.example.domain

import com.example.data.media.ProceduralMusicGenerator
import com.example.domain.model.AspectFitMode
import com.example.domain.model.AspectRatioPreset
import com.example.domain.model.BackgroundMusicTrack
import com.example.domain.model.BuiltInMusicMood
import com.example.domain.model.ExportQuality
import com.example.domain.model.SlideItem
import com.example.domain.model.TransitionType
import com.example.domain.model.VideoProject
import com.example.domain.model.VoiceoverTrack
import com.example.domain.usecase.CalculateTimelineMetricsUseCase
import com.example.domain.usecase.ComputeAutoAspectTransformUseCase
import com.example.domain.usecase.ExportValidationResult
import com.example.domain.usecase.ReorderSlidesUseCase
import com.example.domain.usecase.ValidateProjectForExportUseCase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class TimelineUseCasesTest {

    private val reorderUseCase = ReorderSlidesUseCase()
    private val metricsUseCase = CalculateTimelineMetricsUseCase()
    private val aspectTransformUseCase = ComputeAutoAspectTransformUseCase()
    private val validateUseCase = ValidateProjectForExportUseCase(metricsUseCase)

    private fun sampleSlides(count: Int = 3): List<SlideItem> =
        (0 until count).map { i ->
            SlideItem(
                id = "slide_$i",
                imageUri = "content://photo/$i",
                title = "Scene ${i + 1}",
                durationMs = 3000L,
                transition = TransitionType.CROSSFADE,
                orderIndex = i
            )
        }

    // --- ReorderSlidesUseCase ---

    @Test
    fun `reorder moves slide forward and normalizes order indices`() {
        val result = reorderUseCase(sampleSlides(4), fromIndex = 0, toIndex = 2)
        assertEquals(listOf("slide_1", "slide_2", "slide_0", "slide_3"), result.map { it.id })
        assertEquals(listOf(0, 1, 2, 3), result.map { it.orderIndex })
    }

    @Test
    fun `reorder moves slide backward cleanly`() {
        val result = reorderUseCase(sampleSlides(3), fromIndex = 2, toIndex = 0)
        assertEquals(listOf("slide_2", "slide_0", "slide_1"), result.map { it.id })
        assertEquals(listOf(0, 1, 2), result.map { it.orderIndex })
    }

    @Test
    fun `reorder clamps out of bounds indices without crashing`() {
        val result = reorderUseCase(sampleSlides(3), fromIndex = -5, toIndex = 99)
        assertEquals(listOf("slide_1", "slide_2", "slide_0"), result.map { it.id })
    }

    @Test
    fun `reorder same index or single slide keeps original order`() {
        val single = sampleSlides(1)
        assertEquals(single, reorderUseCase(single, 0, 0))
        val three = sampleSlides(3)
        assertEquals(three, reorderUseCase(three, 1, 1))
    }

    // --- CalculateTimelineMetricsUseCase ---

    @Test
    fun `timeline metrics computes offsets, even dimensions, bitrate size, and Hindi word count`() {
        val project = VideoProject(
            id = "p1",
            name = "Test Reel",
            aspectRatio = AspectRatioPreset.SHORTS_REELS,
            slides = listOf(
                SlideItem("s1", "u1", "One", durationMs = 2500L),
                SlideItem("s2", "u2", "Two", durationMs = 4000L),
                SlideItem("s3", "u3", "Three", durationMs = 3500L)
            ),
            exportQuality = ExportQuality.FULL_HD_1080P
        )

        val metrics = metricsUseCase(project)

        assertEquals(10_000L, metrics.totalDurationMs)
        assertEquals(listOf(0L, 2500L, 6500L), metrics.slideStartOffsetsMs)
        assertEquals(1080, metrics.outputWidth)
        assertEquals(1920, metrics.outputHeight)
        assertEquals(30, metrics.fps)
        assertTrue(metrics.estimatedFileSizeMb > 0.0)
        assertEquals(22, metrics.recommendedHindiWordCount)
    }

    @Test
    fun `all aspect ratios and export qualities always produce even H264 dimensions`() {
        for (ratio in AspectRatioPreset.entries) {
            for (quality in ExportQuality.entries) {
                val project = VideoProject(
                    id = "p",
                    name = "Dim Check",
                    aspectRatio = ratio,
                    slides = sampleSlides(1),
                    exportQuality = quality
                )
                val metrics = metricsUseCase(project)
                assertEquals("Width must be even for $ratio/$quality", 0, metrics.outputWidth % 2)
                assertEquals("Height must be even for $ratio/$quality", 0, metrics.outputHeight % 2)
                assertTrue(metrics.outputWidth >= 16 && metrics.outputHeight >= 16)
            }
        }
    }

    // --- ComputeAutoAspectTransformUseCase ---

    @Test
    fun `smart fill crops wide landscape image horizontally into 9x16 vertical frame`() {
        val transform = aspectTransformUseCase(
            sourceWidth = 1600,
            sourceHeight = 900,
            targetWidth = 720,
            targetHeight = 1280,
            fitMode = AspectFitMode.SMART_FILL
        )
        assertFalse(transform.requiresBlurredBackdrop)
        assertTrue(transform.sourceCropLeft > 0f)
        assertTrue(transform.sourceCropRight < 1600f)
        assertEquals(0f, transform.sourceCropTop, 0.01f)
        assertEquals(900f, transform.sourceCropBottom, 0.01f)
        assertEquals(720f, transform.destRight, 0.01f)
        assertEquals(1280f, transform.destBottom, 0.01f)
    }

    @Test
    fun `smart fill crops tall portrait image vertically into 16x9 YouTube frame`() {
        val transform = aspectTransformUseCase(
            sourceWidth = 900,
            sourceHeight = 1600,
            targetWidth = 1280,
            targetHeight = 720,
            fitMode = AspectFitMode.SMART_FILL
        )
        assertFalse(transform.requiresBlurredBackdrop)
        assertEquals(0f, transform.sourceCropLeft, 0.01f)
        assertEquals(900f, transform.sourceCropRight, 0.01f)
        assertTrue(transform.sourceCropTop > 0f)
        assertTrue(transform.sourceCropBottom < 1600f)
    }

    @Test
    fun `blur pillarbox preserves full image and requests blurred backdrop on mismatched ratios`() {
        val transform = aspectTransformUseCase(
            sourceWidth = 1600,
            sourceHeight = 1200,
            targetWidth = 720,
            targetHeight = 1280,
            fitMode = AspectFitMode.BLUR_PILLARBOX
        )
        assertTrue(transform.requiresBlurredBackdrop)
        assertEquals(0f, transform.sourceCropLeft, 0.01f)
        assertEquals(1600f, transform.sourceCropRight, 0.01f)
        assertTrue(transform.destTop > 0f)
        assertTrue(transform.destBottom < 1280f)
    }

    @Test
    fun `fit letterbox never requests blurred backdrop`() {
        val transform = aspectTransformUseCase(
            sourceWidth = 1600,
            sourceHeight = 900,
            targetWidth = 720,
            targetHeight = 1280,
            fitMode = AspectFitMode.FIT_LETTERBOX
        )
        assertFalse(transform.requiresBlurredBackdrop)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `auto aspect transform rejects non-positive source dimensions`() {
        aspectTransformUseCase(0, 100, 720, 1280, AspectFitMode.SMART_FILL)
    }

    // --- ValidateProjectForExportUseCase ---

    @Test
    fun `validation fails when title blank or slides empty`() {
        val invalid = VideoProject(id = "1", name = "   ", slides = emptyList())
        val result = validateUseCase(invalid)
        assertTrue(result is ExportValidationResult.Invalid)
        val errors = (result as ExportValidationResult.Invalid).errors
        assertEquals(2, errors.size)
    }

    @Test
    fun `validation fails when project exceeds 5 minute mobile limit`() {
        val longSlides = (1..25).map {
            SlideItem("s$it", "u$it", "Slide $it", durationMs = 15_000L)
        }
        val project = VideoProject(id = "1", name = "Long Video", slides = longSlides)
        val result = validateUseCase(project)
        assertTrue(result is ExportValidationResult.Invalid)
    }

    @Test
    fun `validation passes with warnings for unsynthesized Hindi script and loud music`() {
        val project = VideoProject(
            id = "1",
            name = "Jaipur Reel",
            slides = sampleSlides(2),
            musicTrack = BackgroundMusicTrack(builtInMood = BuiltInMusicMood.SAFFRON_SUNRISE),
            musicVolume = 0.85f,
            voiceover = VoiceoverTrack(
                scriptDevanagari = "नमस्ते दोस्तों",
                audioFilePath = "/tmp/voice.wav"
            )
        )
        val result = validateUseCase(project)
        assertTrue(result is ExportValidationResult.Valid)
        val warnings = (result as ExportValidationResult.Valid).warnings
        assertEquals(1, warnings.size)
        assertTrue(warnings.first().contains("overpower"))
    }

    // --- ProceduralMusicGenerator ---

    @Test
    fun `procedural music generator creates audible samples for active moods and valid WAV header`() {
        val silent = ProceduralMusicGenerator.generatePcmSamples(BuiltInMusicMood.NONE, 1000L)
        assertTrue(silent.all { it == 0.toShort() })

        val saffron = ProceduralMusicGenerator.generatePcmSamples(BuiltInMusicMood.SAFFRON_SUNRISE, 1500L)
        assertEquals(36_000, saffron.size)
        assertTrue(saffron.any { it != 0.toShort() })

        val tmpFile = File.createTempFile("kathareel_test_", ".wav")
        try {
            ProceduralMusicGenerator.writeWavFile(tmpFile, saffron)
            val bytes = tmpFile.readBytes()
            assertEquals(44 + saffron.size * 2, bytes.size)
            assertEquals("RIFF", String(bytes, 0, 4, Charsets.US_ASCII))
            assertEquals("WAVE", String(bytes, 8, 4, Charsets.US_ASCII))
        } finally {
            tmpFile.delete()
        }
    }
}
