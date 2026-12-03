package com.example.domain.repository

import com.example.domain.model.ExportProgress
import com.example.domain.model.GeneratedHindiScript
import com.example.domain.model.HindiDialect
import com.example.domain.model.NotificationType
import com.example.domain.model.RealtimeNotificationEvent
import com.example.domain.model.SlideItem
import com.example.domain.model.SynthesizedVoiceResult
import com.example.domain.model.VideoProject
import com.example.domain.model.VoiceGender
import com.example.domain.model.VoiceStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Dependency Inversion interfaces for KathaReel Clean Architecture.
 */
interface ProjectRepository {
    fun observeProjects(): Flow<List<VideoProject>>
    suspend fun getProjectById(id: String): VideoProject?
    suspend fun saveProject(project: VideoProject)
    suspend fun deleteProject(projectId: String)
    suspend fun createStarterProject(): VideoProject
}

interface HindiVoiceoverRepository {
    suspend fun generateHindiScript(
        projectName: String,
        slides: List<SlideItem>,
        dialect: HindiDialect,
        style: VoiceStyle,
        targetDurationSec: Int,
        topicHint: String
    ): GeneratedHindiScript

    suspend fun synthesizeHindiVoice(
        projectId: String,
        scriptDevanagari: String,
        dialect: HindiDialect,
        style: VoiceStyle,
        gender: VoiceGender,
        speakingRate: Float,
        pitch: Float
    ): SynthesizedVoiceResult
}

interface VideoExportEngine {
    fun exportProject(project: VideoProject): Flow<ExportProgress>
}

interface AudioPreviewGateway {
    fun playAudioFile(filePath: String, onCompletion: () -> Unit, onError: (String) -> Unit)
    fun playAudioUri(uriString: String, onCompletion: () -> Unit, onError: (String) -> Unit)
    fun playBuiltInMusicMood(moodId: String, onCompletion: () -> Unit, onError: (String) -> Unit)
    fun stop()
}

interface NotificationGateway {
    val notifications: StateFlow<List<RealtimeNotificationEvent>>
    fun postRealtimeNotification(
        title: String,
        message: String,
        type: NotificationType,
        progressPercent: Int? = null
    )
    fun markAllRead()
    fun dismissNotification(id: String)
}
