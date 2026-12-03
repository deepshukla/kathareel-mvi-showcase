package com.example.presentation.mvi

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.domain.model.AspectFitMode
import com.example.domain.model.AspectRatioPreset
import com.example.domain.model.BackgroundMusicTrack
import com.example.domain.model.BuiltInMusicMood
import com.example.domain.model.ExportProgress
import com.example.domain.model.ExportStage
import com.example.domain.model.NotificationType
import com.example.domain.model.SlideItem
import com.example.domain.model.TransitionType
import com.example.domain.model.VideoProject
import com.example.domain.repository.AudioPreviewGateway
import com.example.domain.repository.NotificationGateway
import com.example.domain.repository.ProjectRepository
import com.example.domain.usecase.CalculateTimelineMetricsUseCase
import com.example.domain.usecase.ExportVideoUseCase
import com.example.domain.usecase.GenerateHindiScriptUseCase
import com.example.domain.usecase.ReorderSlidesUseCase
import com.example.domain.usecase.SynthesizeHindiVoiceUseCase
import com.example.domain.usecase.ValidateProjectForExportUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * MVI ViewModel managing KathaReel's unidirectional state flow.
 * Every mutation passes through processIntent(StudioIntent) and persists cleanly to Room.
 */
class StudioViewModel(
    private val projectRepository: ProjectRepository,
    private val audioPreviewGateway: AudioPreviewGateway,
    private val notificationGateway: NotificationGateway,
    private val reorderSlidesUseCase: ReorderSlidesUseCase,
    private val calculateTimelineMetricsUseCase: CalculateTimelineMetricsUseCase,
    private val validateProjectForExportUseCase: ValidateProjectForExportUseCase,
    private val generateHindiScriptUseCase: GenerateHindiScriptUseCase,
    private val synthesizeHindiVoiceUseCase: SynthesizeHindiVoiceUseCase,
    private val exportVideoUseCase: ExportVideoUseCase
) : ViewModel() {

    private val _state = MutableStateFlow(StudioState())
    val state: StateFlow<StudioState> = _state.asStateFlow()

    private val _effects = Channel<StudioEffect>(Channel.BUFFERED)
    val effects: Flow<StudioEffect> = _effects.receiveAsFlow()

    private var previewTickerJob: Job? = null
    private var exportJob: Job? = null
    private var seededInitialProject = false

    init {
        observeProjectsStream()
        observeNotificationsStream()
    }

    private fun observeProjectsStream() {
        viewModelScope.launch {
            projectRepository.observeProjects().collect { projects ->
                if (projects.isEmpty() && !seededInitialProject) {
                    seededInitialProject = true
                    projectRepository.createStarterProject()
                    return@collect
                }
                _state.update { current ->
                    val activeId = current.activeProject?.id
                    val resolvedActive = projects.firstOrNull { it.id == activeId }
                        ?: projects.firstOrNull()
                    applyActiveProjectToState(
                        state = current.copy(projects = projects),
                        project = resolvedActive
                    )
                }
            }
        }
    }

    private fun observeNotificationsStream() {
        viewModelScope.launch {
            notificationGateway.notifications.collect { events ->
                _state.update { it.copy(notifications = events) }
            }
        }
    }

    fun processIntent(intent: StudioIntent) {
        when (intent) {
            is StudioIntent.SelectTab -> {
                if (intent.tab != StudioTab.DASHBOARD) stopTimelinePreview()
                _state.update { it.copy(activeTab = intent.tab) }
            }

            StudioIntent.ToggleTheme -> {
                _state.update { it.copy(useDarkTheme = !it.useDarkTheme) }
            }

            is StudioIntent.CreateNewProject -> createNewProject(intent.name)
            is StudioIntent.RenameActiveProject -> updateActiveProject { it.copy(name = intent.name.trim().ifBlank { it.name }) }
            is StudioIntent.SelectProject -> selectProject(intent.projectId)
            is StudioIntent.DeleteProject -> deleteProject(intent.projectId)
            StudioIntent.LoadStarterStory -> loadStarterStory()

            is StudioIntent.AddPhotoUris -> addPhotoUris(intent.uris)
            is StudioIntent.SelectSlide -> _state.update { it.copy(selectedSlideId = intent.slideId) }
            is StudioIntent.RemoveSlide -> removeSlide(intent.slideId)
            is StudioIntent.ReorderSlides -> reorderSlides(intent.fromIndex, intent.toIndex)
            is StudioIntent.UpdateSlideDuration -> updateSlide(intent.slideId) {
                it.copy(
                    durationMs = intent.durationMs.coerceIn(
                        CalculateTimelineMetricsUseCase.MIN_SLIDE_DURATION_MS,
                        CalculateTimelineMetricsUseCase.MAX_SLIDE_DURATION_MS
                    )
                )
            }

            is StudioIntent.UpdateSlideTransition -> updateSlide(intent.slideId) {
                it.copy(transition = intent.transition)
            }

            is StudioIntent.ApplyTransitionToAll -> updateActiveProject { project ->
                project.copy(slides = project.slides.map { it.copy(transition = intent.transition) })
            }

            is StudioIntent.UpdateSlideCaption -> updateSlide(intent.slideId) {
                it.copy(caption = intent.caption)
            }

            is StudioIntent.UpdateSlideFitMode -> updateSlide(intent.slideId) {
                it.copy(aspectFitMode = intent.fitMode)
            }

            is StudioIntent.ApplyFitModeToAll -> updateActiveProject { project ->
                project.copy(slides = project.slides.map { it.copy(aspectFitMode = intent.fitMode) })
            }

            is StudioIntent.ToggleShowCaptions -> updateActiveProject {
                it.copy(showCaptionsInVideo = intent.enabled)
            }

            is StudioIntent.SelectAspectRatio -> updateActiveProject {
                it.copy(aspectRatio = intent.preset)
            }

            is StudioIntent.SelectBuiltInMusic -> selectBuiltInMusic(intent.mood)
            is StudioIntent.SetCustomMusic -> setCustomMusic(intent.uriString, intent.displayName)
            is StudioIntent.UpdateMusicVolume -> updateActiveProject {
                it.copy(musicVolume = intent.volume.coerceIn(0f, 1f))
            }

            is StudioIntent.UpdateVoiceoverVolume -> updateActiveProject {
                it.copy(voiceoverVolume = intent.volume.coerceIn(0f, 1f))
            }

            StudioIntent.ToggleMusicPreview -> toggleMusicPreview()

            is StudioIntent.UpdateDialect -> updateActiveProject { project ->
                project.copy(
                    voiceover = project.voiceover.copy(
                        dialect = intent.dialect,
                        pitch = intent.dialect.defaultPitch
                    )
                )
            }

            is StudioIntent.UpdateVoiceStyle -> updateActiveProject { project ->
                project.copy(voiceover = project.voiceover.copy(style = intent.style))
            }

            is StudioIntent.UpdateVoiceGender -> updateActiveProject { project ->
                project.copy(voiceover = project.voiceover.copy(gender = intent.gender))
            }

            is StudioIntent.UpdateSpeakingRate -> updateActiveProject { project ->
                project.copy(
                    voiceover = project.voiceover.copy(
                        speakingRate = intent.rate.coerceIn(0.75f, 1.35f)
                    )
                )
            }

            is StudioIntent.UpdateAiTopicHint -> _state.update { it.copy(aiTopicHint = intent.hint) }
            is StudioIntent.UpdateVoiceScript -> updateActiveProject { project ->
                project.copy(
                    voiceover = project.voiceover.copy(scriptDevanagari = intent.scriptDevanagari)
                )
            }

            StudioIntent.GenerateHindiScriptWithAi -> generateHindiScriptWithAi()
            StudioIntent.SynthesizeHindiVoice -> synthesizeHindiVoice()
            StudioIntent.ToggleVoicePreview -> toggleVoicePreview()
            StudioIntent.DismissAiError -> _state.update {
                it.copy(
                    scriptGenerationState = AsyncOperationState.Idle,
                    voiceSynthesisState = AsyncOperationState.Idle
                )
            }

            StudioIntent.ToggleTimelinePreview -> toggleTimelinePreview()
            is StudioIntent.SeekPreview -> _state.update {
                it.copy(previewPositionMs = intent.positionMs.coerceIn(0L, it.timelineMetrics.totalDurationMs))
            }

            is StudioIntent.SelectExportQuality -> updateActiveProject {
                it.copy(exportQuality = intent.quality)
            }

            StudioIntent.StartVideoExport -> startVideoExport()
            StudioIntent.CancelVideoExport -> cancelVideoExport()
            StudioIntent.ShareLastExport -> emitExportFileAction(share = true)
            StudioIntent.OpenLastExport -> emitExportFileAction(share = false)

            is StudioIntent.SetNotificationSheetOpen -> {
                _state.update { it.copy(isNotificationSheetOpen = intent.open) }
                if (intent.open) {
                    notificationGateway.markAllRead()
                }
            }

            StudioIntent.MarkAllNotificationsRead -> notificationGateway.markAllRead()
            is StudioIntent.DismissNotification -> notificationGateway.dismissNotification(intent.id)
            is StudioIntent.UpdateNotificationPermission -> _state.update {
                it.copy(hasNotificationPermission = intent.granted)
            }
        }
    }

    private fun applyActiveProjectToState(state: StudioState, project: VideoProject?): StudioState {
        if (project == null) {
            return state.copy(activeProject = null, selectedSlideId = null)
        }
        val metrics = calculateTimelineMetricsUseCase(project)
        val validation = validateProjectForExportUseCase(project)
        val selectedId = if (project.slides.any { it.id == state.selectedSlideId }) {
            state.selectedSlideId
        } else {
            project.slides.firstOrNull()?.id
        }
        return state.copy(
            activeProject = project,
            selectedSlideId = selectedId,
            timelineMetrics = metrics,
            validationResult = validation,
            previewPositionMs = state.previewPositionMs.coerceIn(0L, metrics.totalDurationMs)
        )
    }

    private fun updateActiveProject(transform: (VideoProject) -> VideoProject) {
        val current = _state.value.activeProject ?: return
        val updated = transform(current).copy(updatedAtMillis = System.currentTimeMillis())
        _state.update { applyActiveProjectToState(it, updated) }
        viewModelScope.launch {
            projectRepository.saveProject(updated)
        }
    }

    private fun updateSlide(slideId: String, transform: (SlideItem) -> SlideItem) {
        updateActiveProject { project ->
            project.copy(
                slides = project.slides.map { slide ->
                    if (slide.id == slideId) transform(slide) else slide
                }
            )
        }
    }

    private fun createNewProject(rawName: String) {
        val name = rawName.trim().ifBlank { "Untitled Reel ${_state.value.projects.size + 1}" }
        val newProject = VideoProject(
            id = UUID.randomUUID().toString(),
            name = name,
            aspectRatio = AspectRatioPreset.SHORTS_REELS,
            updatedAtMillis = System.currentTimeMillis()
        )
        _state.update { applyActiveProjectToState(it, newProject) }
        viewModelScope.launch {
            projectRepository.saveProject(newProject)
            _effects.send(StudioEffect.ShowSnackbar("Created \"$name\". Pick photos to begin!"))
        }
    }

    private fun selectProject(projectId: String) {
        stopTimelinePreview()
        stopAudioPreviews()
        val found = _state.value.projects.firstOrNull { it.id == projectId } ?: return
        _state.update { applyActiveProjectToState(it, found).copy(previewPositionMs = 0L) }
    }

    private fun deleteProject(projectId: String) {
        viewModelScope.launch {
            projectRepository.deleteProject(projectId)
            _effects.send(StudioEffect.ShowSnackbar("Project removed."))
        }
    }

    private fun loadStarterStory() {
        viewModelScope.launch {
            val starter = projectRepository.createStarterProject()
            _state.update { applyActiveProjectToState(it, starter).copy(previewPositionMs = 0L) }
            notificationGateway.postRealtimeNotification(
                title = "Starter Reel Loaded",
                message = "Loaded 3 editorial India travel slides ready to edit, narrate in Hindi, and export.",
                type = NotificationType.STUDIO_INFO
            )
            _effects.send(StudioEffect.ShowSnackbar("Loaded starter story with 3 slides!"))
        }
    }

    private fun addPhotoUris(uris: List<String>) {
        if (uris.isEmpty()) return
        val active = _state.value.activeProject ?: return
        val baseIndex = active.slides.size
        val newSlides = uris.mapIndexed { idx, uri ->
            SlideItem(
                id = UUID.randomUUID().toString(),
                imageUri = uri,
                title = "Scene ${baseIndex + idx + 1}",
                caption = "",
                durationMs = 3500L,
                transition = TransitionType.CROSSFADE,
                aspectFitMode = AspectFitMode.BLUR_PILLARBOX,
                orderIndex = baseIndex + idx
            )
        }
        updateActiveProject { project ->
            project.copy(slides = project.slides + newSlides)
        }
        _state.update { it.copy(selectedSlideId = newSlides.first().id) }
        viewModelScope.launch {
            _effects.send(StudioEffect.ShowSnackbar("Added ${newSlides.size} photo(s) to storyboard."))
        }
    }

    private fun removeSlide(slideId: String) {
        updateActiveProject { project ->
            val remaining = project.slides
                .filterNot { it.id == slideId }
                .mapIndexed { index, slide -> slide.copy(orderIndex = index) }
            project.copy(slides = remaining)
        }
    }

    private fun reorderSlides(fromIndex: Int, toIndex: Int) {
        updateActiveProject { project ->
            project.copy(slides = reorderSlidesUseCase(project.slides, fromIndex, toIndex))
        }
    }

    private fun selectBuiltInMusic(mood: BuiltInMusicMood) {
        stopAudioPreviews()
        updateActiveProject { project ->
            project.copy(
                musicTrack = BackgroundMusicTrack(
                    id = mood.id,
                    title = mood.title,
                    subtitle = mood.subtitle,
                    builtInMood = mood,
                    customUri = null
                )
            )
        }
    }

    private fun setCustomMusic(uriString: String, displayName: String) {
        stopAudioPreviews()
        updateActiveProject { project ->
            project.copy(
                musicTrack = BackgroundMusicTrack(
                    id = "custom_${System.currentTimeMillis()}",
                    title = displayName.ifBlank { "Custom Audio Track" },
                    subtitle = "Device Audio File",
                    builtInMood = null,
                    customUri = uriString
                )
            )
        }
        viewModelScope.launch {
            _effects.send(StudioEffect.ShowSnackbar("Attached background track: $displayName"))
        }
    }

    private fun generateHindiScriptWithAi() {
        val project = _state.value.activeProject ?: return
        if (_state.value.scriptGenerationState is AsyncOperationState.Running) return
        viewModelScope.launch {
            _state.update {
                it.copy(
                    scriptGenerationState = AsyncOperationState.Running(
                        "Crafting ${project.voiceover.dialect.nativeName} narration with Gemini AI..."
                    )
                )
            }
            try {
                val result = generateHindiScriptUseCase(project, _state.value.aiTopicHint)
                updateActiveProject { current ->
                    val updatedSlides = current.slides.mapIndexed { idx, slide ->
                        val aiCaption = result.slideCaptions.getOrNull(idx)
                        if (!aiCaption.isNullOrBlank()) slide.copy(caption = aiCaption) else slide
                    }
                    current.copy(
                        slides = updatedSlides,
                        voiceover = current.voiceover.copy(
                            scriptDevanagari = result.devanagariScript,
                            scriptTransliteration = result.transliteration
                        )
                    )
                }
                _state.update {
                    it.copy(
                        lastDialectNotes = result.dialectNotes,
                        scriptGenerationState = AsyncOperationState.Idle
                    )
                }
                _effects.send(
                    StudioEffect.ShowSnackbar("Generated ${project.voiceover.dialect.nativeName} script!")
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        scriptGenerationState = AsyncOperationState.Error(
                            e.localizedMessage ?: "Failed to generate Hindi script."
                        )
                    )
                }
            }
        }
    }

    private fun synthesizeHindiVoice() {
        val project = _state.value.activeProject ?: return
        if (_state.value.voiceSynthesisState is AsyncOperationState.Running) return
        val script = project.voiceover.scriptDevanagari.trim()
        if (script.isBlank()) {
            _state.update {
                it.copy(
                    voiceSynthesisState = AsyncOperationState.Error(
                        "Enter or auto-generate a Hindi script before synthesizing audio."
                    )
                )
            }
            return
        }

        stopAudioPreviews()
        viewModelScope.launch {
            _state.update {
                it.copy(
                    voiceSynthesisState = AsyncOperationState.Running(
                        "Synthesizing ${project.voiceover.dialect.nativeName} studio voice..."
                    )
                )
            }
            try {
                val synthesized = synthesizeHindiVoiceUseCase(
                    projectId = project.id,
                    scriptDevanagari = script,
                    dialect = project.voiceover.dialect,
                    style = project.voiceover.style,
                    gender = project.voiceover.gender,
                    speakingRate = project.voiceover.speakingRate,
                    pitch = project.voiceover.pitch
                )
                updateActiveProject { current ->
                    current.copy(
                        voiceover = current.voiceover.copy(
                            audioFilePath = synthesized.audioFilePath,
                            durationMs = synthesized.durationMs,
                            waveformPeaks = synthesized.waveformPeaks,
                            synthesisEngineLabel = synthesized.engineLabel
                        )
                    )
                }
                _state.update { it.copy(voiceSynthesisState = AsyncOperationState.Idle) }
                _effects.send(StudioEffect.ShowSnackbar("Hindi AI voiceover is ready to preview!"))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        voiceSynthesisState = AsyncOperationState.Error(
                            e.localizedMessage ?: "AI voice synthesis failed."
                        )
                    )
                }
            }
        }
    }

    private fun toggleVoicePreview() {
        if (_state.value.isVoicePreviewPlaying) {
            stopAudioPreviews()
            return
        }
        val path = _state.value.activeProject?.voiceover?.audioFilePath
        if (path.isNullOrBlank()) {
            viewModelScope.launch {
                _effects.send(StudioEffect.ShowSnackbar("Synthesize a Hindi voiceover first."))
            }
            return
        }
        stopAudioPreviews()
        _state.update { it.copy(isVoicePreviewPlaying = true) }
        audioPreviewGateway.playAudioFile(
            filePath = path,
            onCompletion = { _state.update { it.copy(isVoicePreviewPlaying = false) } },
            onError = { msg ->
                _state.update { it.copy(isVoicePreviewPlaying = false) }
                viewModelScope.launch { _effects.send(StudioEffect.ShowSnackbar(msg)) }
            }
        )
    }

    private fun toggleMusicPreview() {
        if (_state.value.isMusicPreviewPlaying) {
            stopAudioPreviews()
            return
        }
        val track = _state.value.activeProject?.musicTrack ?: return
        if (!track.isEnabled) {
            viewModelScope.launch {
                _effects.send(StudioEffect.ShowSnackbar("Choose a music track to preview."))
            }
            return
        }
        stopAudioPreviews()
        _state.update { it.copy(isMusicPreviewPlaying = true) }
        val onDone = { _state.update { it.copy(isMusicPreviewPlaying = false) } }
        val onErr: (String) -> Unit = { msg ->
            _state.update { it.copy(isMusicPreviewPlaying = false) }
            viewModelScope.launch { _effects.send(StudioEffect.ShowSnackbar(msg)) }
        }

        if (track.customUri != null) {
            audioPreviewGateway.playAudioUri(track.customUri, onDone, onErr)
        } else {
            audioPreviewGateway.playBuiltInMusicMood(
                track.builtInMood?.id ?: BuiltInMusicMood.SAFFRON_SUNRISE.id,
                onDone,
                onErr
            )
        }
    }

    private fun stopAudioPreviews() {
        audioPreviewGateway.stop()
        _state.update { it.copy(isVoicePreviewPlaying = false, isMusicPreviewPlaying = false) }
    }

    private fun toggleTimelinePreview() {
        if (_state.value.isPreviewPlaying) {
            stopTimelinePreview()
            return
        }
        val totalMs = _state.value.timelineMetrics.totalDurationMs
        if (totalMs <= 0L) return

        val startAt = if (_state.value.previewPositionMs >= totalMs - 80L) 0L else _state.value.previewPositionMs
        _state.update { it.copy(isPreviewPlaying = true, previewPositionMs = startAt) }

        // If a synthesized voiceover exists, play it synced alongside the visual storyboard preview
        val voicePath = _state.value.activeProject?.voiceover?.audioFilePath
        if (!voicePath.isNullOrBlank() && startAt < 500L) {
            audioPreviewGateway.playAudioFile(voicePath, onCompletion = {}, onError = {})
        }

        previewTickerJob?.cancel()
        previewTickerJob = viewModelScope.launch {
            val tickMs = 40L
            while (isActive && _state.value.isPreviewPlaying) {
                delay(tickMs)
                val next = _state.value.previewPositionMs + tickMs
                val limit = _state.value.timelineMetrics.totalDurationMs
                if (next >= limit) {
                    _state.update { it.copy(isPreviewPlaying = false, previewPositionMs = 0L) }
                    audioPreviewGateway.stop()
                    break
                } else {
                    _state.update { it.copy(previewPositionMs = next) }
                }
            }
        }
    }

    private fun stopTimelinePreview() {
        previewTickerJob?.cancel()
        previewTickerJob = null
        audioPreviewGateway.stop()
        _state.update { it.copy(isPreviewPlaying = false) }
    }

    private fun startVideoExport() {
        val project = _state.value.activeProject ?: return
        if (_state.value.isExporting) return

        stopTimelinePreview()
        stopAudioPreviews()

        exportJob?.cancel()
        exportJob = viewModelScope.launch {
            _state.update {
                it.copy(
                    isExporting = true,
                    exportProgress = ExportProgress(ExportStage.PREPARING, percent = 2)
                )
            }
            try {
                exportVideoUseCase(project).collect { progress ->
                    val terminal = progress.stage == ExportStage.COMPLETED ||
                        progress.stage == ExportStage.FAILED ||
                        progress.stage == ExportStage.CANCELLED
                    _state.update { current ->
                        current.copy(
                            isExporting = !terminal,
                            exportProgress = progress
                        )
                    }
                    if (progress.stage == ExportStage.COMPLETED) {
                        _effects.send(
                            StudioEffect.ShowSnackbar("Video exported! Ready to watch or share.")
                        )
                    } else if (progress.stage == ExportStage.FAILED && !progress.errorMessage.isNullOrBlank()) {
                        _effects.send(StudioEffect.ShowSnackbar(progress.errorMessage))
                    }
                }
            } catch (e: CancellationException) {
                _state.update {
                    it.copy(
                        isExporting = false,
                        exportProgress = ExportProgress(ExportStage.CANCELLED, percent = 0)
                    )
                }
                throw e
            }
        }
    }

    private fun cancelVideoExport() {
        exportJob?.cancel()
        exportJob = null
        _state.update {
            it.copy(
                isExporting = false,
                exportProgress = ExportProgress(ExportStage.CANCELLED, percent = 0)
            )
        }
    }

    private fun emitExportFileAction(share: Boolean) {
        val project = _state.value.activeProject ?: return
        val path = _state.value.exportProgress?.outputPath ?: project.lastExportPath
        if (path.isNullOrBlank()) {
            viewModelScope.launch {
                _effects.send(StudioEffect.ShowSnackbar("Export a video first."))
            }
            return
        }
        viewModelScope.launch {
            if (share) {
                _effects.send(StudioEffect.ShareVideoFile(path, project.name))
            } else {
                _effects.send(StudioEffect.OpenVideoFile(path))
            }
        }
    }

    override fun onCleared() {
        stopTimelinePreview()
        stopAudioPreviews()
        exportJob?.cancel()
        super.onCleared()
    }
}

class StudioViewModelFactory(
    private val projectRepository: ProjectRepository,
    private val audioPreviewGateway: AudioPreviewGateway,
    private val notificationGateway: NotificationGateway,
    private val reorderSlidesUseCase: ReorderSlidesUseCase,
    private val calculateTimelineMetricsUseCase: CalculateTimelineMetricsUseCase,
    private val validateProjectForExportUseCase: ValidateProjectForExportUseCase,
    private val generateHindiScriptUseCase: GenerateHindiScriptUseCase,
    private val synthesizeHindiVoiceUseCase: SynthesizeHindiVoiceUseCase,
    private val exportVideoUseCase: ExportVideoUseCase
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(StudioViewModel::class.java)) {
            return StudioViewModel(
                projectRepository = projectRepository,
                audioPreviewGateway = audioPreviewGateway,
                notificationGateway = notificationGateway,
                reorderSlidesUseCase = reorderSlidesUseCase,
                calculateTimelineMetricsUseCase = calculateTimelineMetricsUseCase,
                validateProjectForExportUseCase = validateProjectForExportUseCase,
                generateHindiScriptUseCase = generateHindiScriptUseCase,
                synthesizeHindiVoiceUseCase = synthesizeHindiVoiceUseCase,
                exportVideoUseCase = exportVideoUseCase
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
