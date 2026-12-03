package com.example.data.media

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.util.Log
import com.example.domain.model.BuiltInMusicMood
import com.example.domain.repository.AudioPreviewGateway
import java.io.File

private const val TAG = "AudioPreviewPlayer"

/**
 * Clean MediaPlayer wrapper for auditioning Hindi AI voiceovers, built-in music moods,
 * and user-selected audio files inside KathaReel.
 */
class AudioPreviewPlayer(
    private val context: Context
) : AudioPreviewGateway {

    private var mediaPlayer: MediaPlayer? = null

    override fun playAudioFile(
        filePath: String,
        onCompletion: () -> Unit,
        onError: (String) -> Unit
    ) {
        stop()
        val file = File(filePath)
        if (!file.exists()) {
            onError("Audio file not found.")
            return
        }
        try {
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
                )
                setDataSource(file.absolutePath)
                setOnCompletionListener {
                    stop()
                    onCompletion()
                }
                setOnErrorListener { _, what, extra ->
                    Log.e(TAG, "MediaPlayer error what=$what extra=$extra")
                    stop()
                    onError("Unable to play audio preview.")
                    true
                }
                prepare()
                start()
            }
            mediaPlayer = player
        } catch (e: Exception) {
            Log.e(TAG, "Failed to play audio file: $filePath", e)
            stop()
            onError(e.localizedMessage ?: "Audio preview failed.")
        }
    }

    override fun playAudioUri(
        uriString: String,
        onCompletion: () -> Unit,
        onError: (String) -> Unit
    ) {
        stop()
        try {
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
                )
                setDataSource(context, Uri.parse(uriString))
                setOnCompletionListener {
                    stop()
                    onCompletion()
                }
                setOnErrorListener { _, what, extra ->
                    Log.e(TAG, "MediaPlayer URI error what=$what extra=$extra")
                    stop()
                    onError("Unable to play selected audio track.")
                    true
                }
                prepare()
                start()
            }
            mediaPlayer = player
        } catch (e: Exception) {
            Log.e(TAG, "Failed to play audio URI: $uriString", e)
            stop()
            onError(e.localizedMessage ?: "Unable to play audio track.")
        }
    }

    override fun playBuiltInMusicMood(
        moodId: String,
        onCompletion: () -> Unit,
        onError: (String) -> Unit
    ) {
        val mood = BuiltInMusicMood.entries.firstOrNull { it.id == moodId }
            ?: BuiltInMusicMood.SAFFRON_SUNRISE
        if (mood == BuiltInMusicMood.NONE) {
            onCompletion()
            return
        }
        try {
            val previewDir = File(context.cacheDir, "music_previews").apply { mkdirs() }
            val wavFile = File(previewDir, "mood_${mood.id}.wav")
            if (!wavFile.exists()) {
                val pcm = ProceduralMusicGenerator.generatePcmSamples(mood, durationMs = 8000L)
                ProceduralMusicGenerator.writeWavFile(wavFile, pcm)
            }
            playAudioFile(wavFile.absolutePath, onCompletion, onError)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to synthesize built-in music preview", e)
            onError(e.localizedMessage ?: "Music preview failed.")
        }
    }

    override fun stop() {
        try {
            mediaPlayer?.apply {
                if (isPlaying) stop()
                reset()
                release()
            }
        } catch (_: Exception) {
        } finally {
            mediaPlayer = null
        }
    }
}
