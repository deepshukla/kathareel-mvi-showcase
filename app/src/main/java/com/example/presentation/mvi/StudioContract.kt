package com.example.presentation.mvi

import com.example.domain.model.AspectFitMode
import com.example.domain.model.AspectRatioPreset
import com.example.domain.model.BuiltInMusicMood
import com.example.domain.model.ExportProgress
import com.example.domain.model.ExportQuality
import com.example.domain.model.HindiDialect
import com.example.domain.model.RealtimeNotificationEvent
import com.example.domain.model.TimelineMetrics
import com.example.domain.model.TransitionType
import com.example.domain.model.VideoProject
import com.example.domain.model.VoiceGender
import com.example.domain.model.VoiceStyle
import com.example.domain.usecase.ExportValidationResult

enum class StudioTab(val routeId: String, val label: String) {
    DASHBOARD("dashboard", "Board"),
    STUDIO("studio", "Studio"),
    VOICE_AI("voice_ai", "Hindi AI"),
    EXPORT("export", "Export")
}

sealed interface AsyncOperationState {
    data object Idle : AsyncOperationState
    data class Running(val statusMessage: String) : AsyncOperationState
    data class Error(val message: String) : AsyncOperationState
}

/**
 * Single immutable MVI State representing the entire KathaReel video studio.
 */
data class StudioState(
    val activeTab: StudioTab = StudioTab.DASHBOARD,
    val projects: List<VideoProject> = emptyList(),
    val activeProject: VideoProject? = null,
    val selectedSlideId: String? = null,
    val timelineMetrics: TimelineMetrics = TimelineMetrics(
        totalDurationMs = 0L,
        slideStartOffsetsMs = emptyList(),
        outputWidth = 720,
        outputHeight = 1280,
        fps = 30,
        estimatedFileSizeMb = 0.0,
        recommendedHindiWordCount = 12
    ),
    val validationResult: ExportValidationResult = ExportValidationResult.Invalid(
        listOf("Add at least one image to your storyboard before exporting.")
    ),
    val isPreviewPlaying: Boolean = false,
    val previewPositionMs: Long = 0L,
    val aiTopicHint: String = "",
    val lastDialectNotes: String = "",
    val scriptGenerationState: AsyncOperationState = AsyncOperationState.Idle,
    val voiceSynthesisState: AsyncOperationState = AsyncOperationState.Idle,
    val isVoicePreviewPlaying: Boolean = false,
    val isMusicPreviewPlaying: Boolean = false,
    val exportProgress: ExportProgress? = null,
    val isExporting: Boolean = false,
    val notifications: List<RealtimeNotificationEvent> = emptyList(),
    val isNotificationSheetOpen: Boolean = false,
    val hasNotificationPermission: Boolean = true,
    val useDarkTheme: Boolean = true
) {
    val unreadNotificationCount: Int
        get() = notifications.count { !it.isRead }

    val selectedSlideIndex: Int
        get() = activeProject?.slides?.indexOfFirst { it.id == selectedSlideId }?.takeIf { it >= 0 } ?: 0
}

/**
 * Every user interaction enters StudioViewModel exclusively as a typed MVI StudioIntent.
 */
sealed interface StudioIntent {
    data class SelectTab(val tab: StudioTab) : StudioIntent
    data object ToggleTheme : StudioIntent
    data class CreateNewProject(val name: String) : StudioIntent
    data class RenameActiveProject(val name: String) : StudioIntent
    data class SelectProject(val projectId: String) : StudioIntent
    data class DeleteProject(val projectId: String) : StudioIntent
    data object LoadStarterStory : StudioIntent

    // Storyboard & Drag-and-Drop intents
    data class AddPhotoUris(val uris: List<String>) : StudioIntent
    data class SelectSlide(val slideId: String) : StudioIntent
    data class RemoveSlide(val slideId: String) : StudioIntent
    data class ReorderSlides(val fromIndex: Int, val toIndex: Int) : StudioIntent
    data class UpdateSlideDuration(val slideId: String, val durationMs: Long) : StudioIntent
    data class UpdateSlideTransition(val slideId: String, val transition: TransitionType) : StudioIntent
    data class ApplyTransitionToAll(val transition: TransitionType) : StudioIntent
    data class UpdateSlideCaption(val slideId: String, val caption: String) : StudioIntent
    data class UpdateSlideFitMode(val slideId: String, val fitMode: AspectFitMode) : StudioIntent
    data class ApplyFitModeToAll(val fitMode: AspectFitMode) : StudioIntent
    data class ToggleShowCaptions(val enabled: Boolean) : StudioIntent

    // Aspect Ratio & Audio Studio intents
    data class SelectAspectRatio(val preset: AspectRatioPreset) : StudioIntent
    data class SelectBuiltInMusic(val mood: BuiltInMusicMood) : StudioIntent
    data class SetCustomMusic(val uriString: String, val displayName: String) : StudioIntent
    data class UpdateMusicVolume(val volume: Float) : StudioIntent
    data class UpdateVoiceoverVolume(val volume: Float) : StudioIntent
    data object ToggleMusicPreview : StudioIntent

    // Hindi AI Voiceover intents
    data class UpdateDialect(val dialect: HindiDialect) : StudioIntent
    data class UpdateVoiceStyle(val style: VoiceStyle) : StudioIntent
    data class UpdateVoiceGender(val gender: VoiceGender) : StudioIntent
    data class UpdateSpeakingRate(val rate: Float) : StudioIntent
    data class UpdateAiTopicHint(val hint: String) : StudioIntent
    data class UpdateVoiceScript(val scriptDevanagari: String) : StudioIntent
    data object GenerateHindiScriptWithAi : StudioIntent
    data object SynthesizeHindiVoice : StudioIntent
    data object ToggleVoicePreview : StudioIntent
    data object DismissAiError : StudioIntent

    // Preview & Export intents
    data object ToggleTimelinePreview : StudioIntent
    data class SeekPreview(val positionMs: Long) : StudioIntent
    data class SelectExportQuality(val quality: ExportQuality) : StudioIntent
    data object StartVideoExport : StudioIntent
    data object CancelVideoExport : StudioIntent
    data object ShareLastExport : StudioIntent
    data object OpenLastExport : StudioIntent

    // Real-time Notification intents
    data class SetNotificationSheetOpen(val open: Boolean) : StudioIntent
    data object MarkAllNotificationsRead : StudioIntent
    data class DismissNotification(val id: String) : StudioIntent
    data class UpdateNotificationPermission(val granted: Boolean) : StudioIntent
}

/**
 * One-shot MVI side effects consumed by the Activity/UI layer.
 */
sealed interface StudioEffect {
    data class ShowSnackbar(val message: String) : StudioEffect
    data class ShareVideoFile(val filePath: String, val projectName: String) : StudioEffect
    data class OpenVideoFile(val filePath: String) : StudioEffect
    data object RequestNotificationPermission : StudioEffect
}
