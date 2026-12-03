package com.example.data.local

import android.content.Context
import com.example.R
import com.example.domain.model.AspectFitMode
import com.example.domain.model.AspectRatioPreset
import com.example.domain.model.BackgroundMusicTrack
import com.example.domain.model.BuiltInMusicMood
import com.example.domain.model.ExportQuality
import com.example.domain.model.HindiDialect
import com.example.domain.model.SlideItem
import com.example.domain.model.TransitionType
import com.example.domain.model.VideoProject
import com.example.domain.model.VoiceGender
import com.example.domain.model.VoiceStyle
import com.example.domain.model.VoiceoverTrack
import com.example.domain.repository.ProjectRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Room-backed implementation of ProjectRepository using clean org.json serialization
 * for embedded slides, music configuration, and Hindi voiceover metadata.
 */
class RoomProjectRepository(
    private val projectDao: ProjectDao,
    private val packageName: String
) : ProjectRepository {

    constructor(context: Context, projectDao: ProjectDao) : this(
        projectDao = projectDao,
        packageName = context.packageName
    )

    override fun observeProjects(): Flow<List<VideoProject>> =
        projectDao.observeAllProjects().map { entities ->
            entities.map { it.toDomain() }
        }

    override suspend fun getProjectById(id: String): VideoProject? =
        projectDao.getById(id)?.toDomain()

    override suspend fun saveProject(project: VideoProject) {
        projectDao.upsert(project.toEntity())
    }

    override suspend fun deleteProject(projectId: String) {
        projectDao.deleteById(projectId)
    }

    override suspend fun createStarterProject(): VideoProject {
        val jaipurUri = "android.resource://$packageName/${R.drawable.img_sample_jaipur_1796292359143}"
        val varanasiUri = "android.resource://$packageName/${R.drawable.img_sample_varanasi_1796292359560}"
        val himalayaUri = "android.resource://$packageName/${R.drawable.img_sample_himalayas_1796292852419}"

        val project = VideoProject(
            id = UUID.randomUUID().toString(),
            name = "Incredible India Travel Reel",
            aspectRatio = AspectRatioPreset.SHORTS_REELS,
            slides = listOf(
                SlideItem(
                    id = UUID.randomUUID().toString(),
                    imageUri = jaipurUri,
                    title = "Jaipur Golden Hour",
                    caption = "जयपुर की सुनहरी शाम और हवा महल की रौनक",
                    durationMs = 3500L,
                    transition = TransitionType.KEN_BURNS_ZOOM,
                    aspectFitMode = AspectFitMode.BLUR_PILLARBOX,
                    orderIndex = 0
                ),
                SlideItem(
                    id = UUID.randomUUID().toString(),
                    imageUri = varanasiUri,
                    title = "Varanasi Ganga Aarti",
                    caption = "काशी के घाटों पर दीपों की पावन झिलमिलाहट",
                    durationMs = 3500L,
                    transition = TransitionType.CROSSFADE,
                    aspectFitMode = AspectFitMode.BLUR_PILLARBOX,
                    orderIndex = 1
                ),
                SlideItem(
                    id = UUID.randomUUID().toString(),
                    imageUri = himalayaUri,
                    title = "Himalayan Sunrise",
                    caption = "हिमालय की बर्फीली चोटियों पर सूरज की पहली किरण",
                    durationMs = 3500L,
                    transition = TransitionType.SLIDE_LEFT,
                    aspectFitMode = AspectFitMode.SMART_FILL,
                    orderIndex = 2
                )
            ),
            musicTrack = BackgroundMusicTrack(
                id = BuiltInMusicMood.SAFFRON_SUNRISE.id,
                title = BuiltInMusicMood.SAFFRON_SUNRISE.title,
                subtitle = BuiltInMusicMood.SAFFRON_SUNRISE.subtitle,
                builtInMood = BuiltInMusicMood.SAFFRON_SUNRISE
            ),
            musicVolume = 0.35f,
            voiceover = VoiceoverTrack(
                scriptDevanagari = "नमस्ते दोस्तों! आज चलिए भारत के तीन सबसे खूबसूरत नज़ारों की सैर पर — जयपुर की सुनहरी शाम, काशी के पावन घाटों की आरती, और हिमालय की बर्फीली सुबह।",
                scriptTransliteration = "Namaste dosto! Aaj chaliye Bharat ke teen sabse khoobsurat nazaaron ki sair par — Jaipur ki sunahri shaam, Kashi ke paavan ghaaton ki aarti, aur Himalaya ki barfeeli subah.",
                dialect = HindiDialect.KHADI_BOLI,
                style = VoiceStyle.STORYTELLER,
                gender = VoiceGender.FEMALE,
                speakingRate = 1.0f,
                pitch = 1.0f
            ),
            voiceoverVolume = 0.92f,
            showCaptionsInVideo = true,
            exportQuality = ExportQuality.SOCIAL_HD_720P,
            updatedAtMillis = System.currentTimeMillis()
        )
        saveProject(project)
        return project
    }

    private fun VideoProject.toEntity(): ProjectEntity {
        val slidesArray = JSONArray().apply {
            slides.forEach { slide ->
                put(
                    JSONObject().apply {
                        put("id", slide.id)
                        put("imageUri", slide.imageUri)
                        put("title", slide.title)
                        put("caption", slide.caption)
                        put("durationMs", slide.durationMs)
                        put("transition", slide.transition.name)
                        put("aspectFitMode", slide.aspectFitMode.name)
                        put("orderIndex", slide.orderIndex)
                    }
                )
            }
        }

        val musicJson = JSONObject().apply {
            put("id", musicTrack.id)
            put("title", musicTrack.title)
            put("subtitle", musicTrack.subtitle)
            put("builtInMood", musicTrack.builtInMood?.name ?: "")
            put("customUri", musicTrack.customUri ?: "")
        }

        val peaksArray = JSONArray().apply {
            voiceover.waveformPeaks.forEach { put(it.toDouble()) }
        }
        val voiceJson = JSONObject().apply {
            put("scriptDevanagari", voiceover.scriptDevanagari)
            put("scriptTransliteration", voiceover.scriptTransliteration)
            put("dialect", voiceover.dialect.name)
            put("style", voiceover.style.name)
            put("gender", voiceover.gender.name)
            put("speakingRate", voiceover.speakingRate.toDouble())
            put("pitch", voiceover.pitch.toDouble())
            put("audioFilePath", voiceover.audioFilePath ?: "")
            put("durationMs", voiceover.durationMs)
            put("waveformPeaks", peaksArray)
            put("synthesisEngineLabel", voiceover.synthesisEngineLabel)
        }

        return ProjectEntity(
            id = id,
            name = name,
            aspectRatioName = aspectRatio.name,
            slidesJson = slidesArray.toString(),
            musicTrackJson = musicJson.toString(),
            musicVolume = musicVolume,
            voiceoverJson = voiceJson.toString(),
            voiceoverVolume = voiceoverVolume,
            showCaptionsInVideo = showCaptionsInVideo,
            exportQualityName = exportQuality.name,
            updatedAtMillis = updatedAtMillis,
            lastExportPath = lastExportPath,
            lastExportSizeBytes = lastExportSizeBytes
        )
    }

    private fun ProjectEntity.toDomain(): VideoProject {
        val slides = buildList {
            val arr = JSONArray(slidesJson)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                add(
                    SlideItem(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        imageUri = obj.optString("imageUri"),
                        title = obj.optString("title", "Slide ${i + 1}"),
                        caption = obj.optString("caption"),
                        durationMs = obj.optLong("durationMs", 3500L),
                        transition = enumValueOfOrDefault(
                            obj.optString("transition"),
                            TransitionType.CROSSFADE
                        ),
                        aspectFitMode = enumValueOfOrDefault(
                            obj.optString("aspectFitMode"),
                            AspectFitMode.BLUR_PILLARBOX
                        ),
                        orderIndex = obj.optInt("orderIndex", i)
                    )
                )
            }
        }.sortedBy { it.orderIndex }

        val musicObj = JSONObject(musicTrackJson)
        val builtInName = musicObj.optString("builtInMood")
        val customUri = musicObj.optString("customUri").ifBlank { null }
        val musicTrack = BackgroundMusicTrack(
            id = musicObj.optString("id", BuiltInMusicMood.SAFFRON_SUNRISE.id),
            title = musicObj.optString("title", BuiltInMusicMood.SAFFRON_SUNRISE.title),
            subtitle = musicObj.optString("subtitle", BuiltInMusicMood.SAFFRON_SUNRISE.subtitle),
            builtInMood = if (builtInName.isNotBlank()) {
                enumValueOfOrDefault(builtInName, BuiltInMusicMood.SAFFRON_SUNRISE)
            } else {
                null
            },
            customUri = customUri
        )

        val voiceObj = JSONObject(voiceoverJson)
        val peaksJson = voiceObj.optJSONArray("waveformPeaks")
        val peaks = buildList {
            if (peaksJson != null) {
                for (i in 0 until peaksJson.length()) {
                    add(peaksJson.optDouble(i, 0.2).toFloat())
                }
            }
        }
        val voiceover = VoiceoverTrack(
            scriptDevanagari = voiceObj.optString("scriptDevanagari"),
            scriptTransliteration = voiceObj.optString("scriptTransliteration"),
            dialect = enumValueOfOrDefault(voiceObj.optString("dialect"), HindiDialect.KHADI_BOLI),
            style = enumValueOfOrDefault(voiceObj.optString("style"), VoiceStyle.STORYTELLER),
            gender = enumValueOfOrDefault(voiceObj.optString("gender"), VoiceGender.FEMALE),
            speakingRate = voiceObj.optDouble("speakingRate", 1.0).toFloat(),
            pitch = voiceObj.optDouble("pitch", 1.0).toFloat(),
            audioFilePath = voiceObj.optString("audioFilePath").ifBlank { null },
            durationMs = voiceObj.optLong("durationMs", 0L),
            waveformPeaks = peaks,
            synthesisEngineLabel = voiceObj.optString("synthesisEngineLabel")
        )

        return VideoProject(
            id = id,
            name = name,
            aspectRatio = enumValueOfOrDefault(aspectRatioName, AspectRatioPreset.SHORTS_REELS),
            slides = slides,
            musicTrack = musicTrack,
            musicVolume = musicVolume,
            voiceover = voiceover,
            voiceoverVolume = voiceoverVolume,
            showCaptionsInVideo = showCaptionsInVideo,
            exportQuality = enumValueOfOrDefault(exportQualityName, ExportQuality.SOCIAL_HD_720P),
            updatedAtMillis = updatedAtMillis,
            lastExportPath = lastExportPath,
            lastExportSizeBytes = lastExportSizeBytes
        )
    }

    private inline fun <reified T : Enum<T>> enumValueOfOrDefault(name: String, default: T): T {
        return try {
            enumValueOf<T>(name)
        } catch (_: IllegalArgumentException) {
            default
        }
    }
}
