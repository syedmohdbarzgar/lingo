package org.token.english.core.audio.kitten

import java.io.File
import java.util.concurrent.atomic.AtomicInteger

/**
 * Which sentence owns the speaker, and what happens to the ones that lost it.
 *
 * Synthesis is a few hundred milliseconds of CPU; a learner can tap a second word, open a new card,
 * or leave the screen while the first one is still being built. The rules that keep that from turning
 * into two voices at once are policy, not Android, so they live here rather than inside the
 * `MediaPlayer` adapter:
 *
 *  - **the newest request wins**: a request that was overtaken never plays, never reports and never
 *    leaves a WAV behind — its file is deleted instead (a sentence nobody asked for any more);
 *  - **a stop is a cancellation**, including for a synthesis already in flight;
 *  - **the missing-word report belongs to the sentence that is played**, not to one that was dropped
 *    before its turn: a report that arrives for a cancelled request would name words from a sentence
 *    the learner never heard;
 *  - **[release] closes the model**, because a released voice must not keep an ONNX session alive.
 *
 * Threading is injected: [runAsync] for synthesis, [dispatch] for playback. On a phone those are a
 * background thread and the main looper; a test runs both inline, so every ordering above is pinned
 * without a sleep or a Robolectric shadow.
 */
class VoiceRequest(
    private val synthesizer: KittenSynthesizer,
    private val cacheDir: File,
    private val voiceKey: String? = null,
    /** Runs playback work on the thread that owns the player. */
    private val dispatch: (Runnable) -> Unit,
    /** Starts a finished WAV; both callbacks end this request. */
    private val play: (file: File, onDone: () -> Unit, onError: () -> Unit) -> Unit,
    /** Silences whatever is currently playing. */
    private val stopPlayback: () -> Unit = {},
    /** Runs synthesis off the caller's thread. */
    private val runAsync: (Runnable) -> Unit = { work ->
        Thread(work, "kitten-synthesis").apply { priority = Thread.MIN_PRIORITY }.start()
    },
) {

    /** Bumped by every request and every stop; an older value can never speak again. */
    private val generation = AtomicInteger(0)

    fun speak(
        text: String,
        rate: Float,
        onDone: () -> Unit,
        onError: () -> Unit,
        onSkipped: (List<String>) -> Unit = {},
        onUnavailable: () -> Unit = {},
    ) {
        val mine = generation.incrementAndGet()
        // The token in the name keeps two requests in one millisecond from sharing a file.
        val output = File(cacheDir, "kitten-${System.currentTimeMillis()}-$mine.wav")
        runAsync {
            val result = try {
                synthesizer.synthesize(text, voiceKey, rate, output)
            } catch (broken: Exception) {
                KittenSynthesis.Failed
            }
            if (!owns(mine)) {
                output.delete()
                return@runAsync
            }
            // Before the sound, because the sentence on screen is the one these words belong to.
            onSkipped(result.skipped)
            dispatch {
                if (!owns(mine)) {
                    output.delete()
                    return@dispatch
                }
                if (!result.spoken) {
                    // No file, no sound, and no "done": the caller has to end the request *and* stop
                    // offering a voice that answers silence (see `LocalVoice.speak`).
                    onUnavailable()
                    return@dispatch
                }
                // A sentence that is already retiring is silenced before the next one starts.
                stopPlayback()
                play(
                    output,
                    {
                        output.delete()
                        onDone()
                    },
                    {
                        output.delete()
                        onDone()
                        onError()
                    },
                )
            }
        }
    }

    /** Ends whatever is being said, including a synthesis that has not finished. */
    fun stop() {
        generation.incrementAndGet()
        stopPlayback()
    }

    /** Stops and releases the model; the voice is not resumed after this. */
    fun release() {
        stop()
        synthesizer.close()
    }

    private fun owns(token: Int): Boolean = generation.get() == token
}
