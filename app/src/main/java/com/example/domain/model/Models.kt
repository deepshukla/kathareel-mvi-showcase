package com.example.domain.model

import kotlin.math.roundToInt

enum class AspectRatioPreset(
    val displayName: String,
    val platformTag: String,
    val ratioWidth: Int,
    val ratioHeight: Int,
    val baseWidth: Int,
    val baseHeight: Int
) {
    SHORTS_REELS(
        displayName = "9:16 Vertical",
        platformTag = "YouTube Shorts • Reels",
        ratioWidth = 9,
        ratioHeight = 16,
        baseWidth = 720,
        baseHeight = 1280
    ),
    YOUTUBE_LANDSCAPE(
        displayName = "16:9 Widescreen",
        platformTag = "YouTube • Landscape",
        ratioWidth = 16,
        ratioHeight = 9,
        baseWidth = 1280,
        baseHeight = 720
    ),
    INSTAGRAM_SQUARE(
        displayName = "1:1 Square",
        platformTag = "Instagram • Feed",
        ratioWidth = 1,
        ratioHeight = 1,
        baseWidth = 1080,
        baseHeight = 1080
    ),
    INSTAGRAM_PORTRAIT(
        displayName = "4:5 Portrait",
        platformTag = "Instagram • Post",
        ratioWidth = 4,
        ratioHeight = 5,
        baseWidth = 864,
        baseHeight = 1080
    ),
    CINEMATIC_WIDE(
        displayName = "21:9 Cinema",
        platformTag = "Widescreen Story",
        ratioWidth = 21,
        ratioHeight = 9,
        baseWidth = 1680,
        baseHeight = 720
    );

    val aspectRatioFloat: Float
        get() = ratioWidth.toFloat() / ratioHeight.toFloat()
}

enum class AspectFitMode(val label: String, val description: String) {
    SMART_FILL("Smart Fill", "Auto-crops to fill the target frame cleanly"),
    BLUR_PILLARBOX("Cinematic Blur", "Preserves entire photo over a softly blurred backdrop"),
    FIT_LETTERBOX("Studio Frame", "Fits entire photo inside dark cinema borders")
}

enum class TransitionType(val label: String, val durationMs: Long) {
    CROSSFADE("Crossfade", 600L),
    KEN_BURNS_ZOOM("Ken Burns Zoom", 700L),
    SLIDE_LEFT("Slide Pan", 550L),
    SLIDE_UP("Vertical Lift", 550L),
    WIPE_REVEAL("Cinema Wipe", 600L),
    IRIS_DISSOLVE("Soft Iris", 650L)
}

enum class HindiDialect(
    val nativeName: String,
    val englishName: String,
    val regionLabel: String,
    val promptGuidance: String,
    val ttsVoiceName: String,
    val defaultPitch: Float
) {
    KHADI_BOLI(
        nativeName = "खड़ी बोली",
        englishName = "Standard Hindi",
        regionLabel = "Delhi • National Broadcast",
        promptGuidance = "Write in crisp, polished, natural Standard Hindi (Khadi Boli) suitable for YouTube documentaries and creators.",
        ttsVoiceName = "Kore",
        defaultPitch = 1.0f
    ),
    BHOJPURI(
        nativeName = "भोजपुरी",
        englishName = "Bhojpuri",
        regionLabel = "Bihar • Eastern UP",
        promptGuidance = "Write in warm, expressive Bhojpuri-Hindi storytelling flavor using authentic Bhojpuri vocabulary and affectionate phrasing (like 'रउआ', 'बड़ा नीक', 'देखल जाव') written cleanly in Devanagari.",
        ttsVoiceName = "Puck",
        defaultPitch = 1.03f
    ),
    AWADHI(
        nativeName = "अवधी",
        englishName = "Awadhi",
        regionLabel = "Lucknow • Awadh",
        promptGuidance = "Write in graceful, poetic Awadhi-inflected Hindi with Lucknowi tehzeeb, gentle storytelling rhythm, and warmth in Devanagari.",
        ttsVoiceName = "Aoede",
        defaultPitch = 0.98f
    ),
    RAJASTHANI(
        nativeName = "राजस्थानी",
        englishName = "Rajasthani",
        regionLabel = "Jaipur • Marwar",
        promptGuidance = "Write in vibrant Rajasthani/Marwari-flavored Hindi with welcoming phrases like 'खम्मा घणी', 'पधारो', and rich cultural warmth in Devanagari.",
        ttsVoiceName = "Charon",
        defaultPitch = 1.01f
    ),
    HARYANVI(
        nativeName = "हरियाणवी",
        englishName = "Haryanvi",
        regionLabel = "Haryana • NCR",
        promptGuidance = "Write in lively, punchy, friendly Haryanvi-flavored Hindi with natural conversational energy (like 'राम-राम', 'कसूता', 'बढ़िया') in Devanagari.",
        ttsVoiceName = "Fenrir",
        defaultPitch = 0.97f
    ),
    PUNJABI_HINDI(
        nativeName = "पंजाबी हिंदी",
        englishName = "Punjabi Hindi",
        regionLabel = "Punjab • Chandigarh",
        promptGuidance = "Write in upbeat, celebratory Punjabi-inflected Hindi with warmth and joyful creator energy in Devanagari.",
        ttsVoiceName = "Zephyr",
        defaultPitch = 1.04f
    ),
    MUMBAIYA(
        nativeName = "मुंबईया",
        englishName = "Mumbaiya Vlog",
        regionLabel = "Mumbai • Creator Style",
        promptGuidance = "Write in engaging, breezy Mumbaiya Hindi creator style—friendly, cinematic, modern reel narration in Devanagari.",
        ttsVoiceName = "Leda",
        defaultPitch = 1.02f
    )
}

enum class VoiceStyle(val label: String, val directionPrompt: String) {
    STORYTELLER("Storyteller", "Warm, evocative, cinematic narration with natural dramatic pauses"),
    ENERGETIC_VLOG("Reel Creator", "Upbeat, crisp, social-media hook style with engaging pacing"),
    DOCUMENTARY("Documentary", "Authoritative, calm, richly descriptive broadcast voice"),
    POETIC_CALM("Poetic Calm", "Gentle, reflective, lyrical rhythm suited to travel and memories"),
    NEWS_ANCHOR("Crisp Anchor", "Clear, energetic, high-clarity presenter delivery")
}

enum class VoiceGender(val label: String) {
    FEMALE("Female"),
    MALE("Male")
}

enum class ExportQuality(
    val label: String,
    val badge: String,
    val scaleFactor: Float,
    val fps: Int,
    val videoBitrateBps: Int,
    val audioBitrateBps: Int,
    val description: String
) {
    MOBILE_DATA_SAVER_480P(
        label = "Mobile Fast 480p",
        badge = "480p",
        scaleFactor = 0.66f,
        fps = 24,
        videoBitrateBps = 1_800_000,
        audioBitrateBps = 96_000,
        description = "Lightweight file size for WhatsApp & fast mobile uploads"
    ),
    SOCIAL_HD_720P(
        label = "Social HD 720p",
        badge = "720p",
        scaleFactor = 1.0f,
        fps = 30,
        videoBitrateBps = 3_500_000,
        audioBitrateBps = 128_000,
        description = "Balanced crisp clarity for Instagram Reels & YouTube Shorts"
    ),
    FULL_HD_1080P(
        label = "YouTube Full HD",
        badge = "1080p",
        scaleFactor = 1.5f,
        fps = 30,
        videoBitrateBps = 6_500_000,
        audioBitrateBps = 192_000,
        description = "Studio-grade clarity for YouTube & big-screen playback"
    )
}

enum class BuiltInMusicMood(
    val id: String,
    val title: String,
    val subtitle: String,
    val bpm: Int,
    val baseFreqHz: Double
) {
    NONE("none", "No Music", "Voiceover or silent visuals only", 0, 0.0),
    SAFFRON_SUNRISE(
        "saffron_sunrise",
        "Saffron Sunrise",
        "Warm Bansuri-inspired pentatonic ambient",
        78,
        261.63
    ),
    CHAI_LOFI(
        "chai_lofi",
        "Chai House Lo-Fi",
        "Cozy mellow chords for travel reels",
        88,
        220.00
    ),
    GANGA_TWILIGHT(
        "ganga_twilight",
        "Ganga Twilight",
        "Peaceful atmospheric tanpura pad",
        64,
        196.00
    ),
    REEL_PULSE(
        "reel_pulse",
        "Mumbai Reel Pulse",
        "Upbeat modern groove for Shorts",
        112,
        293.66
    )
}

data class BackgroundMusicTrack(
    val id: String = BuiltInMusicMood.SAFFRON_SUNRISE.id,
    val title: String = BuiltInMusicMood.SAFFRON_SUNRISE.title,
    val subtitle: String = BuiltInMusicMood.SAFFRON_SUNRISE.subtitle,
    val builtInMood: BuiltInMusicMood? = BuiltInMusicMood.SAFFRON_SUNRISE,
    val customUri: String? = null
) {
    val isEnabled: Boolean
        get() = customUri != null || (builtInMood != null && builtInMood != BuiltInMusicMood.NONE)
}

data class SlideItem(
    val id: String,
    val imageUri: String,
    val title: String,
    val caption: String = "",
    val durationMs: Long = 3500L,
    val transition: TransitionType = TransitionType.CROSSFADE,
    val aspectFitMode: AspectFitMode = AspectFitMode.BLUR_PILLARBOX,
    val orderIndex: Int = 0
)

data class VoiceoverTrack(
    val scriptDevanagari: String = "",
    val scriptTransliteration: String = "",
    val dialect: HindiDialect = HindiDialect.KHADI_BOLI,
    val style: VoiceStyle = VoiceStyle.STORYTELLER,
    val gender: VoiceGender = VoiceGender.FEMALE,
    val speakingRate: Float = 1.0f,
    val pitch: Float = 1.0f,
    val audioFilePath: String? = null,
    val durationMs: Long = 0L,
    val waveformPeaks: List<Float> = emptyList(),
    val synthesisEngineLabel: String = ""
) {
    val hasSynthesizedAudio: Boolean
        get() = !audioFilePath.isNullOrBlank()
}

data class VideoProject(
    val id: String,
    val name: String,
    val aspectRatio: AspectRatioPreset = AspectRatioPreset.SHORTS_REELS,
    val slides: List<SlideItem> = emptyList(),
    val musicTrack: BackgroundMusicTrack = BackgroundMusicTrack(),
    val musicVolume: Float = 0.35f,
    val voiceover: VoiceoverTrack = VoiceoverTrack(),
    val voiceoverVolume: Float = 0.92f,
    val showCaptionsInVideo: Boolean = true,
    val exportQuality: ExportQuality = ExportQuality.SOCIAL_HD_720P,
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val lastExportPath: String? = null,
    val lastExportSizeBytes: Long = 0L
)

data class TimelineMetrics(
    val totalDurationMs: Long,
    val slideStartOffsetsMs: List<Long>,
    val outputWidth: Int,
    val outputHeight: Int,
    val fps: Int,
    val estimatedFileSizeMb: Double,
    val recommendedHindiWordCount: Int
)

data class AspectTransformResult(
    val sourceCropLeft: Float,
    val sourceCropTop: Float,
    val sourceCropRight: Float,
    val sourceCropBottom: Float,
    val destLeft: Float,
    val destTop: Float,
    val destRight: Float,
    val destBottom: Float,
    val requiresBlurredBackdrop: Boolean
)

data class GeneratedHindiScript(
    val devanagariScript: String,
    val transliteration: String,
    val slideCaptions: List<String>,
    val dialectNotes: String
)

data class SynthesizedVoiceResult(
    val audioFilePath: String,
    val durationMs: Long,
    val waveformPeaks: List<Float>,
    val engineLabel: String
)

enum class ExportStage(val label: String) {
    PREPARING("Preparing storyboard & audio"),
    MIXING_AUDIO("Mixing Hindi voiceover & music"),
    RENDERING_FRAMES("Rendering frames & transitions"),
    FINALIZING("Finalizing MP4 container"),
    COMPLETED("Video ready for mobile & social"),
    FAILED("Export failed"),
    CANCELLED("Export cancelled")
}

data class ExportProgress(
    val stage: ExportStage,
    val percent: Int,
    val currentFrame: Int = 0,
    val totalFrames: Int = 0,
    val outputPath: String? = null,
    val fileSizeBytes: Long = 0L,
    val errorMessage: String? = null
)

enum class NotificationType {
    VOICEOVER_READY,
    SCRIPT_READY,
    EXPORT_PROGRESS,
    EXPORT_COMPLETE,
    EXPORT_ERROR,
    STUDIO_INFO
}

data class RealtimeNotificationEvent(
    val id: String,
    val title: String,
    val message: String,
    val type: NotificationType,
    val progressPercent: Int? = null,
    val timestampMillis: Long = System.currentTimeMillis(),
    val isRead: Boolean = false
)

fun roundToEven(value: Float): Int {
    val rounded = value.roundToInt().coerceAtLeast(16)
    return if (rounded % 2 == 0) rounded else rounded + 1
}
