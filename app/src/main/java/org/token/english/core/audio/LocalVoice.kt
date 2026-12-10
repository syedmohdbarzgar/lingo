package org.token.english.core.audio

/**
 * A voice the app speaks with itself, rather than through a TTS service the phone already runs.
 *
 * The Kitten model is synthesised in-process (`core/audio/kitten`), so it cannot be named by a
 * package name and cannot be handed to `TextToSpeech`: it produces a WAV and plays it. This is the
 * one seam `TtsAudioPlayer` needs for that — a spoken string, a completion signal, and a stop — which
 * is exactly what the engine path already promises its callers.
 *
 * The contract is the player's own (checklist B-3): [onDone] fires exactly once, [onError] additionally
 * when no sound was produced. A voice that is not [isReady] must never be asked to speak.
 */
interface LocalVoice {

    /** True when the model on disk can actually be read and run. */
    val isReady: Boolean

    /**
     * Speaks [text] at [rate] (1.0 = the model's natural speed, the learner's stored pace otherwise).
     *
     * Implementations do their work off the calling thread and report back on it.
     */
    /**
     * [onSkipped] names the words the voice could not pronounce (a name the dictionary lacks). It is
     * the one thing a synthetic voice does silently for a learner who cannot hear the difference, so
     * the report is part of the contract rather than a log line.
     */
    fun speak(
        text: String,
        rate: Float,
        onDone: () -> Unit,
        onError: () -> Unit,
        onSkipped: (List<String>) -> Unit = {},
        /**
         * The voice could not produce this sentence at all.
         *
         * Distinct from [onError] on purpose: a failure that still played is one the caller ends,
         * while this one means the *engine* is not speaking and must stop being offered. Before it
         * existed, a model that answered silence was reported as "done" and the screen kept its play
         * button — the learner saw a working player and heard nothing.
         */
        onUnavailable: () -> Unit = {},
    )

    /** Ends whatever is being said; a stopped request reports through its own callbacks. */
    fun stop()

    /** Releases the runtime. The player is not resumed after this. */
    fun release()
}
