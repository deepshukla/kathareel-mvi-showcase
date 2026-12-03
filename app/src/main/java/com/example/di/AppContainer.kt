package com.example.di

import android.content.Context
import com.example.data.ai.FirebaseHindiVoiceRepository
import com.example.data.local.KathaReelDatabase
import com.example.data.local.RoomProjectRepository
import com.example.data.media.AndroidVideoExportEngine
import com.example.data.media.AudioPreviewPlayer
import com.example.data.notification.AndroidNotificationGateway
import com.example.domain.repository.AudioPreviewGateway
import com.example.domain.repository.HindiVoiceoverRepository
import com.example.domain.repository.NotificationGateway
import com.example.domain.repository.ProjectRepository
import com.example.domain.repository.VideoExportEngine
import com.example.domain.usecase.CalculateTimelineMetricsUseCase
import com.example.domain.usecase.ComputeAutoAspectTransformUseCase
import com.example.domain.usecase.ExportVideoUseCase
import com.example.domain.usecase.GenerateHindiScriptUseCase
import com.example.domain.usecase.ReorderSlidesUseCase
import com.example.domain.usecase.SynthesizeHindiVoiceUseCase
import com.example.domain.usecase.ValidateProjectForExportUseCase
import com.example.presentation.mvi.StudioViewModelFactory

/**
 * Lightweight constructor-injection container adhering to SOLID Dependency Inversion.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    private val database: KathaReelDatabase by lazy {
        KathaReelDatabase.getInstance(appContext)
    }

    val projectRepository: ProjectRepository by lazy {
        RoomProjectRepository(appContext, database.projectDao())
    }

    val hindiVoiceRepository: HindiVoiceoverRepository by lazy {
        FirebaseHindiVoiceRepository(appContext)
    }

    val notificationGateway: NotificationGateway by lazy {
        AndroidNotificationGateway(appContext)
    }

    val audioPreviewGateway: AudioPreviewGateway by lazy {
        AudioPreviewPlayer(appContext)
    }

    val calculateTimelineMetricsUseCase = CalculateTimelineMetricsUseCase()
    val reorderSlidesUseCase = ReorderSlidesUseCase()
    val computeAutoAspectTransformUseCase = ComputeAutoAspectTransformUseCase()
    val validateProjectForExportUseCase = ValidateProjectForExportUseCase(calculateTimelineMetricsUseCase)

    val videoExportEngine: VideoExportEngine by lazy {
        AndroidVideoExportEngine(
            context = appContext,
            metricsUseCase = calculateTimelineMetricsUseCase
        )
    }

    val generateHindiScriptUseCase: GenerateHindiScriptUseCase by lazy {
        GenerateHindiScriptUseCase(
            voiceRepository = hindiVoiceRepository,
            metricsUseCase = calculateTimelineMetricsUseCase,
            notificationGateway = notificationGateway
        )
    }

    val synthesizeHindiVoiceUseCase: SynthesizeHindiVoiceUseCase by lazy {
        SynthesizeHindiVoiceUseCase(
            voiceRepository = hindiVoiceRepository,
            notificationGateway = notificationGateway
        )
    }

    val exportVideoUseCase: ExportVideoUseCase by lazy {
        ExportVideoUseCase(
            validator = validateProjectForExportUseCase,
            exportEngine = videoExportEngine,
            projectRepository = projectRepository,
            notificationGateway = notificationGateway
        )
    }

    fun provideStudioViewModelFactory(): StudioViewModelFactory =
        StudioViewModelFactory(
            projectRepository = projectRepository,
            audioPreviewGateway = audioPreviewGateway,
            notificationGateway = notificationGateway,
            reorderSlidesUseCase = reorderSlidesUseCase,
            calculateTimelineMetricsUseCase = calculateTimelineMetricsUseCase,
            validateProjectForExportUseCase = validateProjectForExportUseCase,
            generateHindiScriptUseCase = generateHindiScriptUseCase,
            synthesizeHindiVoiceUseCase = synthesizeHindiVoiceUseCase,
            exportVideoUseCase = exportVideoUseCase
        )
}
