package com.example.presentation

import com.example.domain.model.AspectFitMode
import com.example.domain.model.AspectRatioPreset
import com.example.domain.model.BuiltInMusicMood
import com.example.domain.model.ExportProgress
import com.example.domain.model.ExportQuality
import com.example.domain.model.ExportStage
import com.example.domain.model.GeneratedHindiScript
import com.example.domain.model.HindiDialect
import com.example.domain.model.NotificationType
import com.example.domain.model.RealtimeNotificationEvent
import com.example.domain.model.SlideItem
import com.example.domain.model.SynthesizedVoiceResult
import com.example.domain.model.TransitionType
import com.example.domain.model.VideoProject
import com.example.domain.model.VoiceGender
import com.example.domain.model.VoiceStyle
import com.example.domain.repository.AudioPreviewGateway
import com.example.domain.repository.HindiVoiceoverRepository
import com.example.domain.repository.NotificationGateway
import com.example.domain.repository.ProjectRepository
import com.example.domain.repository.VideoExportEngine
import com.example.domain.usecase.CalculateTimelineMetricsUseCase
import com.example.domain.usecase.ExportVideoUseCase
import com.example.domain.usecase.GenerateHindiScriptUseCase
import com.example.domain.usecase.ReorderSlidesUseCase
import com.example.domain.usecase.SynthesizeHindiVoiceUseCase
import com.example.domain.usecase.ValidateProjectForExportUseCase
import com.example.presentation.mvi.AsyncOperationState
import com.example.presentation.mvi.StudioEffect
import com.example.presentation.mvi.StudioIntent
import com.example.presentation.mvi.StudioTab
import com.example.presentation.mvi.StudioViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class StudioViewModelMviTest {

    private val testDispatcher = StandardTestDispatcher()

    private lateinit var projectRepo: FakeProjectRepository
    private lateinit var voiceRepo: FakeHindiVoiceRepository
    private lateinit var exportEngine: FakeVideoExportEngine
    private lateinit var audioGateway: FakeAudioPreviewGateway
    private lateinit var notificationGateway: FakeNotificationGateway
    private lateinit var viewModel: StudioViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        projectRepo = FakeProjectRepository()
        voiceRepo = FakeHindiVoiceRepository()
        exportEngine = FakeVideoExportEngine()
        audioGateway = FakeAudioPreviewGateway()
        notificationGateway = FakeNotificationGateway()

        val metrics = CalculateTimelineMetricsUseCase()
        val validator = ValidateProjectForExportUseCase(metrics)

        viewModel = StudioViewModel(
            projectRepository = projectRepo,
            audioPreviewGateway = audioGateway,
            notificationGateway = notificationGateway,
            reorderSlidesUseCase = ReorderSlidesUseCase(),
            calculateTimelineMetricsUseCase = metrics,
            validateProjectForExportUseCase = validator,
            generateHindiScriptUseCase = GenerateHindiScriptUseCase(
                voiceRepository = voiceRepo,
                metricsUseCase = metrics,
                notificationGateway = notificationGateway
            ),
            synthesizeHindiVoiceUseCase = SynthesizeHindiVoiceUseCase(
                voiceRepository = voiceRepo,
                notificationGateway = notificationGateway
            ),
            exportVideoUseCase = ExportVideoUseCase(
                validator = validator,
                exportEngine = exportEngine,
                projectRepository = projectRepo,
                notificationGateway = notificationGateway
            )
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `initial startup auto-seeds starter story project with 3 slides`() = runTest {
        advanceUntilIdle()
        val state = viewModel.state.value
        assertNotNull(state.activeProject)
        assertEquals(3, state.activeProject!!.slides.size)
        assertEquals(10_500L, state.timelineMetrics.totalDurationMs)
    }

    @Test
    fun `drag and drop reorder intent updates slide sequence and persists`() = runTest {
        advanceUntilIdle()
        val initialIds = viewModel.state.value.activeProject!!.slides.map { it.id }

        viewModel.processIntent(StudioIntent.ReorderSlides(fromIndex = 0, toIndex = 2))
        advanceUntilIdle()

        val reorderedIds = viewModel.state.value.activeProject!!.slides.map { it.id }
        assertEquals(listOf(initialIds[1], initialIds[2], initialIds[0]), reorderedIds)
    }

    @Test
    fun `adding photos, updating aspect ratio, transition, caption, and music updates MVI state`() = runTest {
        advanceUntilIdle()
        viewModel.processIntent(StudioIntent.AddPhotoUris(listOf("content://img/new1", "content://img/new2")))
        advanceUntilIdle()
        assertEquals(5, viewModel.state.value.activeProject!!.slides.size)

        viewModel.processIntent(StudioIntent.SelectAspectRatio(AspectRatioPreset.YOUTUBE_LANDSCAPE))
        viewModel.processIntent(StudioIntent.ApplyTransitionToAll(TransitionType.WIPE_REVEAL))
        viewModel.processIntent(StudioIntent.ApplyFitModeToAll(AspectFitMode.SMART_FILL))
        viewModel.processIntent(StudioIntent.SelectBuiltInMusic(BuiltInMusicMood.REEL_PULSE))
        viewModel.processIntent(StudioIntent.UpdateMusicVolume(0.42f))
        advanceUntilIdle()

        val project = viewModel.state.value.activeProject!!
        assertEquals(AspectRatioPreset.YOUTUBE_LANDSCAPE, project.aspectRatio)
        assertEquals(1280, viewModel.state.value.timelineMetrics.outputWidth)
        assertEquals(720, viewModel.state.value.timelineMetrics.outputHeight)
        assertTrue(project.slides.all { it.transition == TransitionType.WIPE_REVEAL })
        assertTrue(project.slides.all { it.aspectFitMode == AspectFitMode.SMART_FILL })
        assertEquals(BuiltInMusicMood.REEL_PULSE, project.musicTrack.builtInMood)
        assertEquals(0.42f, project.musicVolume, 0.001f)
    }

    @Test
    fun `AI Hindi script generation adapts dialect, updates slide captions, and emits real-time notification`() = runTest {
        advanceUntilIdle()
        viewModel.processIntent(StudioIntent.UpdateDialect(HindiDialect.BHOJPURI))
        viewModel.processIntent(StudioIntent.UpdateVoiceStyle(VoiceStyle.ENERGETIC_VLOG))
        viewModel.processIntent(StudioIntent.UpdateAiTopicHint("Travel adventure"))
        viewModel.processIntent(StudioIntent.GenerateHindiScriptWithAi)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(AsyncOperationState.Idle, state.scriptGenerationState)
        assertEquals("रउआ सबके स्वागत बा हमार नया वीडियो में!", state.activeProject!!.voiceover.scriptDevanagari)
        assertEquals("जयपुर के रंग", state.activeProject.slides.first().caption)
        assertTrue(state.notifications.any { it.type == NotificationType.SCRIPT_READY })
    }

    @Test
    fun `AI Hindi script error surfaces transparently in AsyncOperationState Error`() = runTest {
        advanceUntilIdle()
        voiceRepo.shouldFailScript = true

        viewModel.processIntent(StudioIntent.GenerateHindiScriptWithAi)
        advanceUntilIdle()

        val opState = viewModel.state.value.scriptGenerationState
        assertTrue(opState is AsyncOperationState.Error)
        assertTrue((opState as AsyncOperationState.Error).message.contains("Simulated Gemini network failure"))

        viewModel.processIntent(StudioIntent.DismissAiError)
        assertEquals(AsyncOperationState.Idle, viewModel.state.value.scriptGenerationState)
    }

    @Test
    fun `AI voiceover synthesis generates audio, waveform peaks, preview playback, and real-time alert`() = runTest {
        advanceUntilIdle()
        viewModel.processIntent(StudioIntent.UpdateDialect(HindiDialect.RAJASTHANI))
        viewModel.processIntent(StudioIntent.UpdateVoiceGender(VoiceGender.MALE))
        viewModel.processIntent(StudioIntent.UpdateSpeakingRate(1.1f))
        viewModel.processIntent(StudioIntent.SynthesizeHindiVoice)
        advanceUntilIdle()

        val voice = viewModel.state.value.activeProject!!.voiceover
        assertTrue(voice.hasSynthesizedAudio)
        assertEquals("/cache/hindi_raj.wav", voice.audioFilePath)
        assertEquals(5, voice.waveformPeaks.size)
        assertTrue(viewModel.state.value.notifications.any { it.type == NotificationType.VOICEOVER_READY })

        // Preview voice audio
        viewModel.processIntent(StudioIntent.ToggleVoicePreview)
        assertTrue(viewModel.state.value.isVoicePreviewPlaying)
        assertEquals("/cache/hindi_raj.wav", audioGateway.lastPlayedPath)

        viewModel.processIntent(StudioIntent.ToggleVoicePreview)
        assertFalse(viewModel.state.value.isVoicePreviewPlaying)
    }

    @Test
    fun `export video streams real-time progress, saves output path, notifies user, and emits share effect`() = runTest {
        advanceUntilIdle()
        viewModel.processIntent(StudioIntent.SelectExportQuality(ExportQuality.FULL_HD_1080P))
        viewModel.processIntent(StudioIntent.StartVideoExport)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.isExporting)
        assertEquals(ExportStage.COMPLETED, state.exportProgress?.stage)
        assertEquals("/exports/kathareel_demo.mp4", state.activeProject?.lastExportPath)
        assertTrue(state.notifications.any { it.type == NotificationType.EXPORT_COMPLETE })

        // Notification center marks unread notifications read on open
        assertTrue(state.unreadNotificationCount > 0)
        viewModel.processIntent(StudioIntent.SetNotificationSheetOpen(true))
        advanceUntilIdle()
        assertEquals(0, viewModel.state.value.unreadNotificationCount)

        // Share effect
        viewModel.processIntent(StudioIntent.ShareLastExport)
        val effect = viewModel.effects.first { it is StudioEffect.ShareVideoFile }
        assertEquals("/exports/kathareel_demo.mp4", (effect as StudioEffect.ShareVideoFile).filePath)
    }

    @Test
    fun `tab switching and theme toggle update UI state cleanly`() = runTest {
        advanceUntilIdle()
        viewModel.processIntent(StudioIntent.SelectTab(StudioTab.VOICE_AI))
        assertEquals(StudioTab.VOICE_AI, viewModel.state.value.activeTab)

        val initialDark = viewModel.state.value.useDarkTheme
        viewModel.processIntent(StudioIntent.ToggleTheme)
        assertEquals(!initialDark, viewModel.state.value.useDarkTheme)
    }
}

private class FakeProjectRepository : ProjectRepository {
    private val store = MutableStateFlow<List<VideoProject>>(emptyList())

    override fun observeProjects(): Flow<List<VideoProject>> = store.asStateFlow()

    override suspend fun getProjectById(id: String): VideoProject? =
        store.value.firstOrNull { it.id == id }

    override suspend fun saveProject(project: VideoProject) {
        store.update { current ->
            val without = current.filterNot { it.id == project.id }
            listOf(project) + without
        }
    }

    override suspend fun deleteProject(projectId: String) {
        store.update { current -> current.filterNot { it.id == projectId } }
    }

    override suspend fun createStarterProject(): VideoProject {
        val project = VideoProject(
            id = UUID.randomUUID().toString(),
            name = "Starter India Reel",
            slides = listOf(
                SlideItem("s1", "res://1", "Jaipur", durationMs = 3500L, orderIndex = 0),
                SlideItem("s2", "res://2", "Varanasi", durationMs = 3500L, orderIndex = 1),
                SlideItem("s3", "res://3", "Himalayas", durationMs = 3500L, orderIndex = 2)
            ),
            voiceover = com.example.domain.model.VoiceoverTrack(
                scriptDevanagari = "नमस्ते दोस्तों"
            )
        )
        saveProject(project)
        return project
    }
}

private class FakeHindiVoiceRepository : HindiVoiceoverRepository {
    var shouldFailScript = false
    var shouldFailVoice = false

    override suspend fun generateHindiScript(
        projectName: String,
        slides: List<SlideItem>,
        dialect: HindiDialect,
        style: VoiceStyle,
        targetDurationSec: Int,
        topicHint: String
    ): GeneratedHindiScript {
        if (shouldFailScript) throw IllegalStateException("Simulated Gemini network failure")
        return GeneratedHindiScript(
            devanagariScript = "रउआ सबके स्वागत बा हमार नया वीडियो में!",
            transliteration = "Raua sabke swagat ba hamar naya video mein!",
            slideCaptions = listOf("जयपुर के रंग", "काशी के घाट", "हिमालय की सुबह"),
            dialectNotes = "Uses authentic ${dialect.englishName} expressions."
        )
    }

    override suspend fun synthesizeHindiVoice(
        projectId: String,
        scriptDevanagari: String,
        dialect: HindiDialect,
        style: VoiceStyle,
        gender: VoiceGender,
        speakingRate: Float,
        pitch: Float
    ): SynthesizedVoiceResult {
        if (shouldFailVoice) throw IllegalStateException("Simulated TTS error")
        return SynthesizedVoiceResult(
            audioFilePath = "/cache/hindi_raj.wav",
            durationMs = 6200L,
            waveformPeaks = listOf(0.3f, 0.7f, 0.9f, 0.5f, 0.4f),
            engineLabel = "Gemini AI Studio TTS • ${dialect.nativeName}"
        )
    }
}

private class FakeVideoExportEngine : VideoExportEngine {
    override fun exportProject(project: VideoProject): Flow<ExportProgress> = flow {
        emit(ExportProgress(ExportStage.PREPARING, percent = 10, currentFrame = 0, totalFrames = 90))
        emit(ExportProgress(ExportStage.RENDERING_FRAMES, percent = 55, currentFrame = 50, totalFrames = 90))
        emit(
            ExportProgress(
                stage = ExportStage.COMPLETED,
                percent = 100,
                currentFrame = 90,
                totalFrames = 90,
                outputPath = "/exports/kathareel_demo.mp4",
                fileSizeBytes = 4_200_000L
            )
        )
    }
}

private class FakeAudioPreviewGateway : AudioPreviewGateway {
    var lastPlayedPath: String? = null
    override fun playAudioFile(filePath: String, onCompletion: () -> Unit, onError: (String) -> Unit) {
        lastPlayedPath = filePath
    }
    override fun playAudioUri(uriString: String, onCompletion: () -> Unit, onError: (String) -> Unit) {
        lastPlayedPath = uriString
    }
    override fun playBuiltInMusicMood(moodId: String, onCompletion: () -> Unit, onError: (String) -> Unit) {
        lastPlayedPath = moodId
    }
    override fun stop() = Unit
}

private class FakeNotificationGateway : NotificationGateway {
    private val _notifications = MutableStateFlow<List<RealtimeNotificationEvent>>(emptyList())
    override val notifications: StateFlow<List<RealtimeNotificationEvent>> = _notifications.asStateFlow()

    override fun postRealtimeNotification(
        title: String,
        message: String,
        type: NotificationType,
        progressPercent: Int?
    ) {
        val event = RealtimeNotificationEvent(
            id = UUID.randomUUID().toString(),
            title = title,
            message = message,
            type = type,
            progressPercent = progressPercent
        )
        _notifications.update { listOf(event) + it }
    }

    override fun markAllRead() {
        _notifications.update { list -> list.map { it.copy(isRead = true) } }
    }

    override fun dismissNotification(id: String) {
        _notifications.update { list -> list.filterNot { it.id == id } }
    }
}
