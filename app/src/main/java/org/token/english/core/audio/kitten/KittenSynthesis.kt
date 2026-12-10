package org.token.english.core.audio.kitten

import java.io.File

/**
 * The one question the playback policy asks of a voice: turn this sentence into a WAV, and tell me
 * which words you could not say.
 *
 * It is an interface so the policy (which sentence owns the speaker, whose file to delete, which
 * callbacks still matter) can be tested on the JVM: the ONNX session behind it cannot run there, and
 * every rule worth pinning lives on this side of the line.
 */
interface KittenSynthesizer {

    /** True when the model on disk can be read. A voice that is not ready must never be asked. */
    val isReady: Boolean

    /** Synthesises [text] into [output]. `spoken = false` leaves nothing to play. */
    fun synthesize(text: String, voiceKey: String?, speed: Float, output: File): KittenSynthesis

    /** Releases the native session; the voice is not used after this. */
    fun close()
}

/** One sentence's outcome: whether a WAV was written, and the words the dictionary could not say. */
data class KittenSynthesis(val spoken: Boolean, val skipped: List<String>) {
    companion object {
        val Failed = KittenSynthesis(spoken = false, skipped = emptyList())
    }
}
