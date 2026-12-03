package com.example.presentation

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.example.domain.model.AspectRatioPreset
import com.example.domain.model.BuiltInMusicMood
import com.example.domain.model.ExportProgress
import com.example.domain.model.ExportQuality
import com.example.domain.model.ExportStage
import com.example.domain.model.HindiDialect
import com.example.domain.model.NotificationType
import com.example.domain.model.RealtimeNotificationEvent
import com.example.domain.model.SlideItem
import com.example.domain.model.TimelineMetrics
import com.example.domain.model.TransitionType
import com.example.domain.model.VideoProject
import com.example.domain.model.VoiceoverTrack
import com.example.domain.usecase.ExportValidationResult
import com.example.presentation.mvi.StudioIntent
import com.example.presentation.mvi.StudioState
import com.example.presentation.mvi.StudioTab
import com.example.presentation.ui.KathaReelStudioScaffold
import com.example.ui.theme.KathaReelTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class KathaReelUiRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun sampleState(
        tab: StudioTab = StudioTab.DASHBOARD,
        isExporting: Boolean = false,
        exportProgress: ExportProgress? = null,
        notificationSheetOpen: Boolean = false
    ): StudioState {
        val project = VideoProject(
            id = "p1",
            name = "Jaipur Story Reel",
            aspectRatio = AspectRatioPreset.SHORTS_REELS,
            slides = listOf(
                SlideItem("s1", "content://photo/1", "Jaipur Sunset", "जयपुर की शाम", 3500L, orderIndex = 0),
                SlideItem("s2", "content://photo/2", "Kashi Aarti", "काशी की आरती", 3500L, orderIndex = 1)
            ),
            voiceover = VoiceoverTrack(
                scriptDevanagari = "नमस्ते दोस्तों, यह हमारी यात्रा है।",
                dialect = HindiDialect.KHADI_BOLI,
                audioFilePath = "/cache/voice.wav",
                durationMs = 5400L,
                waveformPeaks = listOf(0.3f, 0.8f, 0.6f, 0.9f),
                synthesisEngineLabel = "Gemini AI Studio TTS"
            )
        )
        return StudioState(
            activeTab = tab,
            projects = listOf(project),
            activeProject = project,
            selectedSlideId = "s1",
            timelineMetrics = TimelineMetrics(
                totalDurationMs = 7000L,
                slideStartOffsetsMs = listOf(0L, 3500L),
                outputWidth = 720,
                outputHeight = 1280,
                fps = 30,
                estimatedFileSizeMb = 3.2,
                recommendedHindiWordCount = 15
            ),
            validationResult = ExportValidationResult.Valid(),
            isExporting = isExporting,
            exportProgress = exportProgress,
            isNotificationSheetOpen = notificationSheetOpen,
            notifications = listOf(
                RealtimeNotificationEvent(
                    id = "n1",
                    title = "AI Voiceover Synthesized",
                    message = "खड़ी बोली narration ready.",
                    type = NotificationType.VOICEOVER_READY,
                    isRead = false
                )
            )
        )
    }

    @Test
    fun `dashboard displays storyboard slides, notification badge, and dispatches reorder and tab intents`() {
        val capturedIntents = mutableListOf<StudioIntent>()
        val uiState = mutableStateOf(sampleState(StudioTab.DASHBOARD))

        composeTestRule.setContent {
            KathaReelTheme(darkTheme = true) {
                KathaReelStudioScaffold(
                    state = uiState.value,
                    snackbarHostState = SnackbarHostState(),
                    onIntent = { intent ->
                        capturedIntents.add(intent)
                        if (intent is StudioIntent.SelectTab) {
                            uiState.value = uiState.value.copy(activeTab = intent.tab)
                        }
                    },
                    onPickPhotos = {},
                    onPickMusicFile = {},
                    onRequestNotificationPermission = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("dashboard_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("notification_badge", useUnmergedTree = true).assertIsDisplayed()

        // Scroll storyboard to slide card and trigger reorder down
        composeTestRule.onNodeWithTag("dashboard_screen")
            .performScrollToNode(hasTestTag("slide_card_0"))
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("slide_move_down_0").performClick()
        composeTestRule.waitForIdle()
        assertTrue(capturedIntents.contains(StudioIntent.ReorderSlides(0, 1)))

        // Navigate across all 4 studio tabs
        composeTestRule.onNodeWithTag("nav_tab_studio").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("studio_editor_screen").assertIsDisplayed()

        composeTestRule.onNodeWithTag("nav_tab_voice_ai").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("hindi_voice_screen").assertIsDisplayed()

        composeTestRule.onNodeWithTag("nav_tab_export").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("export_screen").assertIsDisplayed()
    }

    @Test
    fun `studio editor dispatches aspect ratio, transition, and built-in music intents`() {
        val capturedIntents = mutableListOf<StudioIntent>()
        composeTestRule.setContent {
            KathaReelTheme(darkTheme = true) {
                KathaReelStudioScaffold(
                    state = sampleState(StudioTab.STUDIO),
                    snackbarHostState = SnackbarHostState(),
                    onIntent = { capturedIntents.add(it) },
                    onPickPhotos = {},
                    onPickMusicFile = {},
                    onRequestNotificationPermission = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("aspect_ratio_YOUTUBE_LANDSCAPE").performClick()
        composeTestRule.onNodeWithTag("studio_editor_screen")
            .performScrollToNode(hasTestTag("transition_chip_KEN_BURNS_ZOOM"))
        composeTestRule.onNodeWithTag("transition_chip_KEN_BURNS_ZOOM").performClick()

        composeTestRule.onNodeWithTag("studio_editor_screen")
            .performScrollToNode(hasTestTag("music_mood_saffron_sunrise"))
        composeTestRule.onNodeWithTag("music_mood_saffron_sunrise").performClick()
        composeTestRule.waitForIdle()

        assertTrue(capturedIntents.contains(StudioIntent.SelectAspectRatio(AspectRatioPreset.YOUTUBE_LANDSCAPE)))
        assertTrue(capturedIntents.contains(StudioIntent.UpdateSlideTransition("s1", TransitionType.KEN_BURNS_ZOOM)))
        assertTrue(capturedIntents.contains(StudioIntent.SelectBuiltInMusic(BuiltInMusicMood.SAFFRON_SUNRISE)))
    }

    @Test
    fun `hindi voice screen dispatches dialect selection, AI script, and synthesis intents`() {
        val capturedIntents = mutableListOf<StudioIntent>()
        composeTestRule.setContent {
            KathaReelTheme(darkTheme = true) {
                KathaReelStudioScaffold(
                    state = sampleState(StudioTab.VOICE_AI),
                    snackbarHostState = SnackbarHostState(),
                    onIntent = { capturedIntents.add(it) },
                    onPickPhotos = {},
                    onPickMusicFile = {},
                    onRequestNotificationPermission = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("dialect_card_BHOJPURI").performClick()
        composeTestRule.onNodeWithTag("hindi_voice_screen")
            .performScrollToNode(hasTestTag("generate_hindi_script_button"))
        composeTestRule.onNodeWithTag("generate_hindi_script_button").performClick()

        composeTestRule.onNodeWithTag("hindi_voice_screen")
            .performScrollToNode(hasTestTag("synthesize_voice_button"))
        composeTestRule.onNodeWithTag("synthesize_voice_button").performClick()
        composeTestRule.waitForIdle()

        assertTrue(capturedIntents.contains(StudioIntent.UpdateDialect(HindiDialect.BHOJPURI)))
        assertTrue(capturedIntents.contains(StudioIntent.GenerateHindiScriptWithAi))
        assertTrue(capturedIntents.contains(StudioIntent.SynthesizeHindiVoice))
    }

    @Test
    fun `export screen displays progress bar during render, quality selection, and notification sheet`() {
        val capturedIntents = mutableListOf<StudioIntent>()
        val renderingState = sampleState(
            tab = StudioTab.EXPORT,
            isExporting = true,
            exportProgress = ExportProgress(
                stage = ExportStage.RENDERING_FRAMES,
                percent = 64,
                currentFrame = 134,
                totalFrames = 210
            )
        )

        composeTestRule.setContent {
            KathaReelTheme(darkTheme = true) {
                KathaReelStudioScaffold(
                    state = renderingState,
                    snackbarHostState = SnackbarHostState(),
                    onIntent = { capturedIntents.add(it) },
                    onPickPhotos = {},
                    onPickMusicFile = {},
                    onRequestNotificationPermission = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("export_quality_FULL_HD_1080P").performClick()
        composeTestRule.onNodeWithTag("export_screen")
            .performScrollToNode(hasTestTag("export_progress_bar"))
        composeTestRule.onNodeWithTag("export_progress_bar").assertIsDisplayed()
        composeTestRule.onNodeWithTag("notifications_bell_button").performClick()
        composeTestRule.waitForIdle()

        assertTrue(capturedIntents.contains(StudioIntent.SelectExportQuality(ExportQuality.FULL_HD_1080P)))
        assertTrue(capturedIntents.contains(StudioIntent.SetNotificationSheetOpen(true)))
    }
}
