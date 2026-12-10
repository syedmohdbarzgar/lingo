package org.token.english

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.token.english.core.audio.kitten.KittenSynthesis
import org.token.english.core.audio.kitten.KittenSynthesizer
import org.token.english.core.audio.kitten.VoiceRequest
import java.io.File
import java.nio.file.Files

/**
 * The rules that keep two sentences from speaking at once — newest wins, a stop cancels a synthesis
 * in flight, a cancelled sentence leaves no file and reports nothing. They used to live inside the
 * `MediaPlayer` adapter, where only a phone could see them; [VoiceRequest] takes its threading as
 * parameters, so every ordering is pinned here without a sleep.
 */
class VoiceRequestTest {

    private val dir: File = Files.createTempDirectory("voice-request").toFile()

    private class FakeSynthesizer(
        private val result: KittenSynthesis = KittenSynthesis(spoken = true, skipped = emptyList()),
        /** Runs while "synthesis" is in flight — how a test makes a second request overtake this one. */
        private val during: (File) -> Unit = {},
    ) : KittenSynthesizer {
        var closed = false
        var calls = 0

        override val isReady: Boolean get() = true

        override fun synthesize(text: String, voiceKey: String?, speed: Float, output: File): KittenSynthesis {
            calls++
            // A real file, because deletion is half of what these rules promise.
            output.writeText(text)
            during(output)
            return result
        }

        override fun close() {
            closed = true
        }
    }

    private class Harness(
        synthesizer: KittenSynthesizer,
        dir: File,
        /** Fired by the fake player instead of a real one; `true` when playback ends normally. */
        private val finishNormally: Boolean = true,
    ) {
        val played = mutableListOf<File>()
        /** Read at play time: the file is gone by the time playback reports, by design. */
        val playedText = mutableListOf<String>()
        val stops = mutableListOf<Unit>()
        val done = mutableListOf<String>()
        val errors = mutableListOf<String>()
        val skipped = mutableListOf<List<String>>()
        val unavailable = mutableListOf<String>()

        val request = VoiceRequest(
            synthesizer = synthesizer,
            cacheDir = dir,
            dispatch = { it.run() },
            play = { file, onDone, onError ->
                played += file
                playedText += file.readText()
                if (finishNormally) onDone() else onError()
            },
            stopPlayback = { stops += Unit },
            runAsync = { it.run() },
        )

        fun speak(text: String) = request.speak(
            text = text,
            rate = 1f,
            onDone = { done += text },
            onError = { errors += text },
            onSkipped = { skipped += it },
            onUnavailable = { unavailable += text },
        )
    }

    @Test
    fun `a sentence is played once and its file is deleted when playback ends`() {
        val harness = Harness(FakeSynthesizer(), dir)
        harness.speak("hello")

        assertEquals(1, harness.played.size)
        assertFalse("the WAV must not outlive the sentence", harness.played.single().exists())
        assertEquals(listOf("hello"), harness.done)
        assertTrue(harness.errors.isEmpty())
    }

    @Test
    fun `a newer request takes the speaker - the overtaken one plays nothing and leaves no file`() {
        lateinit var harness: Harness
        var overtaken = false
        var abandoned: File? = null
        val synthesizer = FakeSynthesizer(during = { file ->
            // A second tap while the first sentence is still being synthesised.
            if (!overtaken) {
                overtaken = true
                abandoned = file
                harness.speak("second")
            }
        })
        harness = Harness(synthesizer, dir)
        harness.speak("first")

        assertEquals(1, harness.played.size)
        assertEquals(listOf("second"), harness.playedText)
        assertEquals("only the sentence that was heard reports", listOf("second"), harness.done)
        assertFalse(
            "the abandoned synthesis must not leave its WAV in the cache",
            abandoned!!.exists(),
        )
        assertEquals("and nothing else is left behind either", 0, dir.listFiles()?.size)
    }

    @Test
    fun `a stop during synthesis plays nothing and leaves nothing behind`() {
        lateinit var harness: Harness
        val synthesizer = FakeSynthesizer(during = { harness.request.stop() })
        harness = Harness(synthesizer, dir)
        harness.speak("hello")

        assertTrue("a stopped sentence is never played", harness.played.isEmpty())
        assertTrue("and it reports nothing: the caller has already moved on", harness.done.isEmpty())
        assertEquals(0, dir.listFiles()?.size)
    }

    @Test
    fun `the missing-word report belongs to the sentence that is played`() {
        lateinit var harness: Harness
        var overtaken = false
        val synthesizer = FakeSynthesizer(
            result = KittenSynthesis(spoken = true, skipped = listOf("Obama")),
            during = {
                if (!overtaken) {
                    overtaken = true
                    harness.speak("second")
                }
            },
        )
        harness = Harness(synthesizer, dir)
        harness.speak("first")

        // One report, from the sentence that actually spoke; the cancelled one stays silent.
        assertEquals(1, harness.skipped.size)
        assertEquals(listOf("Obama"), harness.skipped.single())
    }

    @Test
    fun `a synthesis that produced no sound reports unavailable, never plays and never claims done`() {
        val harness = Harness(FakeSynthesizer(KittenSynthesis.Failed), dir)
        harness.speak("hello")

        assertTrue(harness.played.isEmpty())
        assertEquals(
            "the engine is the thing that failed, so the caller is told that — not 'done', which " +
                "would leave a play button over silence",
            listOf("hello"),
            harness.unavailable,
        )
        assertTrue(harness.done.isEmpty())
        assertTrue(harness.errors.isEmpty())
    }

    @Test
    fun `a playback error still deletes the file and reports the request once`() {
        val harness = Harness(FakeSynthesizer(), dir, finishNormally = false)
        harness.speak("hello")

        assertFalse(harness.played.single().exists())
        assertEquals(listOf("hello"), harness.done)
        assertEquals(listOf("hello"), harness.errors)
    }

    @Test
    fun `release closes the model and silences the speaker`() {
        val synthesizer = FakeSynthesizer()
        val harness = Harness(synthesizer, dir)
        harness.request.release()

        assertTrue("a released voice must not keep an ONNX session", synthesizer.closed)
        assertEquals(1, harness.stops.size)
    }
}
