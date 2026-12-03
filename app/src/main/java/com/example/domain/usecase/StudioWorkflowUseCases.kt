package com.example.domain.usecase

import com.example.domain.model.ExportProgress
import com.example.domain.model.ExportStage
import com.example.domain.model.GeneratedHindiScript
import com.example.domain.model.HindiDialect
import com.example.domain.model.NotificationType
import com.example.domain.model.SynthesizedVoiceResult
import com.example.domain.model.VideoProject
import com.example.domain.model.VoiceGender
import com.example.domain.model.VoiceStyle
import com.example.domain.repository.HindiVoiceoverRepository
import com.example.domain.repository.NotificationGateway
import com.example.domain.repository.ProjectRepository
import com.example.domain.repository.VideoExportEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Single Responsibility: Generates an authentic regional-dialect Hindi narration script
 * matched to the slideshow duration and slides, emitting a real-time notification on completion.
 */
class GenerateHindiScriptUseCase(
    private val voiceRepository: HindiVoiceoverRepository,
    private val metricsUseCase: CalculateTimelineMetricsUseCase,
    private val notificationGateway: NotificationGateway
) {
    suspend operator fun invoke(
        project: VideoProject,
        topicHint: String
    ): GeneratedHindiScript {
        val metrics = metricsUseCase(project)
        val targetDurationSec = max(6, (metrics.totalDurationMs / 1000.0).roundToInt())
        val generated = voiceRepository.generateHindiScript(
            projectName = project.name,
            slides = project.slides,
            dialect = project.voiceover.dialect,
            style = project.voiceover.style,
            targetDurationSec = targetDurationSec,
            topicHint = topicHint
        )
        notificationGateway.postRealtimeNotification(
            title = "Hindi Script Ready (${project.voiceover.dialect.nativeName})",
            message = "AI wrote a ${project.voiceover.dialect.englishName} narration for \"${project.name}\".",
            type = NotificationType.SCRIPT_READY
        )
        return generated
    }
}

/**
 * Single Responsibility: Synthesizes professional Hindi AI voiceover audio in the chosen
 * regional dialect and dispatches a real-time notification when audio is ready.
 */
class SynthesizeHindiVoiceUseCase(
    private val voiceRepository: HindiVoiceoverRepository,
    private val notificationGateway: NotificationGateway
) {
    suspend operator fun invoke(
        projectId: String,
        scriptDevanagari: String,
        dialect: HindiDialect,
        style: VoiceStyle,
        gender: VoiceGender,
        speakingRate: Float,
        pitch: Float
    ): SynthesizedVoiceResult {
        require(scriptDevanagari.isNotBlank()) { "Please enter or generate a Hindi narration script first." }
        val result = voiceRepository.synthesizeHindiVoice(
            projectId = projectId,
            scriptDevanagari = scriptDevanagari,
            dialect = dialect,
            style = style,
            gender = gender,
            speakingRate = speakingRate.coerceIn(0.75f, 1.35f),
            pitch = pitch.coerceIn(0.8f, 1.25f)
        )
        notificationGateway.postRealtimeNotification(
            title = "AI Voiceover Synthesized",
            message = "${dialect.nativeName} (${style.label}) narration ready • ${(result.durationMs / 1000.0).roundToInt()}s audio.",
            type = NotificationType.VOICEOVER_READY
        )
        return result
    }
}

/**
 * Single Responsibility: Orchestrates export validation, real-time rendering progress notifications,
 * and persists the completed export record into the project repository.
 */
class ExportVideoUseCase(
    private val validator: ValidateProjectForExportUseCase,
    private val exportEngine: VideoExportEngine,
    private val projectRepository: ProjectRepository,
    private val notificationGateway: NotificationGateway
) {
    operator fun invoke(project: VideoProject): Flow<ExportProgress> = flow {
        when (val validation = validator(project)) {
            is ExportValidationResult.Invalid -> {
                val message = validation.errors.first()
                notificationGateway.postRealtimeNotification(
                    title = "Export Blocked",
                    message = message,
                    type = NotificationType.EXPORT_ERROR
                )
                emit(
                    ExportProgress(
                        stage = ExportStage.FAILED,
                        percent = 0,
                        errorMessage = message
                    )
                )
                return@flow
            }

            is ExportValidationResult.Valid -> Unit
        }

        notificationGateway.postRealtimeNotification(
            title = "Rendering \"${project.name}\"",
            message = "Starting ${project.aspectRatio.displayName} (${project.exportQuality.badge}) export...",
            type = NotificationType.EXPORT_PROGRESS,
            progressPercent = 0
        )

        var lastNotifiedBucket = -1
        exportEngine.exportProject(project).collect { progress ->
            emit(progress)
            when (progress.stage) {
                ExportStage.PREPARING,
                ExportStage.MIXING_AUDIO,
                ExportStage.RENDERING_FRAMES,
                ExportStage.FINALIZING -> {
                    val bucket = progress.percent / 20
                    if (bucket > lastNotifiedBucket && progress.percent < 100) {
                        lastNotifiedBucket = bucket
                        notificationGateway.postRealtimeNotification(
                            title = "Rendering \"${project.name}\" (${progress.percent}%)",
                            message = progress.stage.label,
                            type = NotificationType.EXPORT_PROGRESS,
                            progressPercent = progress.percent
                        )
                    }
                }

                ExportStage.COMPLETED -> {
                    val updatedProject = project.copy(
                        lastExportPath = progress.outputPath,
                        lastExportSizeBytes = progress.fileSizeBytes,
                        updatedAtMillis = System.currentTimeMillis()
                    )
                    projectRepository.saveProject(updatedProject)
                    val mbText = String.format(
                        java.util.Locale.US,
                        "%.1f MB",
                        progress.fileSizeBytes / (1024.0 * 1024.0)
                    )
                    notificationGateway.postRealtimeNotification(
                        title = "Video Exported & Ready!",
                        message = "\"${project.name}\" (${project.aspectRatio.displayName}, $mbText) is ready to share.",
                        type = NotificationType.EXPORT_COMPLETE,
                        progressPercent = 100
                    )
                }

                ExportStage.FAILED -> {
                    notificationGateway.postRealtimeNotification(
                        title = "Export Failed",
                        message = progress.errorMessage ?: "An error occurred while encoding your video.",
                        type = NotificationType.EXPORT_ERROR
                    )
                }

                ExportStage.CANCELLED -> {
                    notificationGateway.postRealtimeNotification(
                        title = "Export Cancelled",
                        message = "Rendering for \"${project.name}\" was stopped.",
                        type = NotificationType.STUDIO_INFO
                    )
                }
            }
        }
    }
}
