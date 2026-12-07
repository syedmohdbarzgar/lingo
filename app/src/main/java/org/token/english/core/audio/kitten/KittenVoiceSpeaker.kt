package org.token.english.core.audio.kitten

import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import org.token.english.core.audio.LocalVoice
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

/**
 * The downloaded voice as the player sees it: text in, sound out.
 *
 * Synthesis is a CPU job of a few hundred milliseconds on a phone, so it never runs on the thread that
 * asked — the screen would freeze while the learner waits to hear a sentence. Playback is a
 * `MediaPlayer`, which must be touched on the main thread; the two halves meet there.
 *
 * Two rules the tests cannot pin and a device must:
 *  - a **newer** [speak] cancels the one in flight, including a synthesis that has not finished (its
 *    WAV is deleted rather than played over the new sentence);
 *  - a **stopped** voice reports nothing — the player has already ended the request, and a late
 *    callback would advance a screen that has moved on.
 */
class KittenVoiceSpeaker(
    private val voice: OnnxKittenVoice,
    private val cacheDir: File,
    private val voiceKey: String? = null,
) : LocalVoice {

    private val main = Handler(Looper.getMainLooper())

    /** Bumped by every new request and every stop; a callback from an older one is ignored. */
    private val generation = AtomicInteger(0)
    private var player: MediaPlayer? = null

    override val isReady: Boolean get() = voice.isReady

    override fun speak(
        text: String,
        rate: Float,
        onDone: () -> Unit,
        onError: () -> Unit,
        onSkipped: (List<String>) -> Unit,
    ) {
        val mine = generation.incrementAndGet()
        val output = File(cacheDir, "kitten-${System.currentTimeMillis()}.wav")
        Thread {
            val result = try {
                voice.synthesize(text, voiceKey, rate, output)
            } catch (broken: Exception) {
                OnnxKittenVoice.KittenSynthesis.Failed
            }
            val spoken = result.spoken
            // Reported before the sound is played: a learner reading along needs the missing words
            // while the sentence is still the one on screen, not after it ended.
            onSkipped(result.skipped)
            if (generation.get() != mine) {
                output.delete()
                return@Thread
            }
            main.post {
                if (generation.get() != mine) {
                    output.delete()
                    return@post
                }
                if (!spoken) {
                    // No file, no sound: the player's contract is done + error.
                    onDone()
                    onError()
                    return@post
                }
                play(output, onDone, onError)
            }
        }.apply { name = "kitten-synthesis"; priority = Thread.MIN_PRIORITY }.start()
    }

    private fun play(file: File, onDone: () -> Unit, onError: () -> Unit) {
        releasePlayer()
        val media = MediaPlayer()
        player = media
        return try {
            media.setDataSource(file.absolutePath)
            media.setOnCompletionListener {
                releasePlayer()
                file.delete()
                onDone()
            }
            media.setOnErrorListener { _, _, _ ->
                releasePlayer()
                file.delete()
                onDone()
                onError()
                true
            }
            media.prepare()
            media.start()
            Unit
        } catch (broken: Exception) {
            releasePlayer()
            file.delete()
            onDone()
            onError()
        }
    }

    override fun stop() {
        generation.incrementAndGet()
        releasePlayer()
    }

    override fun release() {
        generation.incrementAndGet()
        releasePlayer()
        voice.close()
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
