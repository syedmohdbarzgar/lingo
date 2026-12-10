package org.token.english.core.audio.kitten

import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import org.token.english.core.audio.LocalVoice
import java.io.File

/**
 * The downloaded voice as the player sees it: text in, sound out.
 *
 * This class is the `MediaPlayer` half of the voice and nothing else — the `Handler` that owns it and
 * the adapter that starts and releases a track. **Which sentence may speak** is [VoiceRequest]'s
 * decision, because those rules (newest wins, a stop cancels a synthesis in flight, a cancelled
 * sentence leaves no file and reports nothing) are policy, and policy pinned only by a phone is
 * policy that regresses silently. The two halves meet on the main thread, which is the one
 * `MediaPlayer` may be touched from.
 */
class KittenVoiceSpeaker(
    private val voice: KittenSynthesizer,
    cacheDir: File,
    voiceKey: String? = null,
) : LocalVoice {

    private val main = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null

    private val request = VoiceRequest(
        synthesizer = voice,
        cacheDir = cacheDir,
        voiceKey = voiceKey,
        dispatch = { work -> main.post(work) },
        play = { file, onDone, onError -> play(file, onDone, onError) },
        stopPlayback = { releasePlayer() },
    )

    override val isReady: Boolean get() = voice.isReady

    override fun speak(
        text: String,
        rate: Float,
        onDone: () -> Unit,
        onError: () -> Unit,
        onSkipped: (List<String>) -> Unit,
        onUnavailable: () -> Unit,
    ) {
        request.speak(text, rate, onDone, onError, onSkipped, onUnavailable)
    }

    override fun stop() {
        request.stop()
        releasePlayer()
    }

    override fun release() {
        request.release()
        releasePlayer()
    }

    private fun play(file: File, onDone: () -> Unit, onError: () -> Unit) {
        releasePlayer()
        val media = MediaPlayer()
        player = media
        // The file's life is the request's, not the player's: `VoiceRequest` deletes it in the
        // callbacks below, so an error and a normal ending both leave the cache clean.
        return try {
            media.setDataSource(file.absolutePath)
            media.setOnCompletionListener {
                releasePlayer()
                onDone()
            }
            media.setOnErrorListener { _, _, _ ->
                releasePlayer()
                onError()
                true
            }
            media.prepare()
            media.start()
            Unit
        } catch (broken: Exception) {
            releasePlayer()
            onError()
        }
    }

    private fun releasePlayer() {
        val media = player ?: return
        player = null
        try {
            if (media.isPlaying) media.stop()
        } catch (broken: IllegalStateException) {
            // Already stopped or never started; releasing is all that is left to do.
        }
        media.release()
    }
}
