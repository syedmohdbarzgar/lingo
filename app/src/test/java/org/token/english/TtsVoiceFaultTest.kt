package org.token.english

import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.token.english.core.audio.LocalVoice
import org.token.english.core.audio.TtsAudioPlayer
import org.token.english.core.audio.TtsEnginePlan

/**
 * A downloaded voice that says it is ready and then produces no sound is the failure a learner reads
 * as "the app is broken": the files are on disk, so Settings still says «آماده», and before this the
 * sentence simply never played. What must happen instead is a named, recoverable state.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class TtsVoiceFaultTest {

    private class FakeVoice(
        private val speaks: Boolean,
        private val skipped: List<String> = emptyList(),
    ) : LocalVoice {
        var released = false

        override val isReady: Boolean get() = true

        override fun speak(
            text: String,
            rate: Float,
            onDone: () -> Unit,
            onError: () -> Unit,
            onSkipped: (List<String>) -> Unit,
            onUnavailable: () -> Unit,
        ) {
            onSkipped(skipped)
            // A voice that produced no WAV is not "done": it has nothing to play and has to say so.
            if (speaks) onDone() else onUnavailable()
        }

        override fun stop() = Unit

        override fun release() {
            released = true
        }
    }

    private fun player(voice: LocalVoice, faults: MutableStateFlow<Boolean>): TtsAudioPlayer =
        TtsAudioPlayer(
            context = RuntimeEnvironment.getApplication(),
            initialEnginePackage = TtsEnginePlan.KITTEN_PACKAGE,
            localVoiceProvider = { voice },
            onVoiceFault = { faults.value = true },
        )

    @Test
    fun `a voice that produces no sound stops being offered and the request ends`() {
        val voice = FakeVoice(speaks = false)
        val faults = MutableStateFlow(false)
        val player = player(voice, faults)
        var done = 0
        var errors = 0

        player.speak("hello", onDone = { done++ }, onError = { errors++ })

        assertEquals("the contract is done exactly once", 1, done)
        assertEquals("and the failure is reported as an error", 1, errors)
        assertTrue("the model is released rather than asked again", voice.released)
        assertEquals(
            "the screen must switch to its transcript fallback, not keep a play button that is silent",
            false,
            player.isEnglishAvailable.value,
        )
        assertTrue("Settings is told the model is not speaking", faults.value)
        assertFalse("the player is no longer mid-sentence", player.isSpeaking)
        player.release()
    }

    @Test
    fun `a voice that speaks reports success and no fault`() {
        val voice = FakeVoice(speaks = true)
        val faults = MutableStateFlow(false)
        val player = player(voice, faults)
        var done = 0
        var errors = 0

        player.speak("hello", onDone = { done++ }, onError = { errors++ })

        assertEquals(1, done)
        assertEquals(0, errors)
        assertEquals(true, player.isEnglishAvailable.value)
        assertFalse("a working voice raises no fault", faults.value)
        assertFalse(voice.released)
        player.release()
    }

    @Test
    fun `the unavailable answer is immediate once the voice has failed`() {
        // After the fault, every later tap must answer at once instead of waiting for a voice that
        // will never speak: the screen has to unstick and show the transcript.
        val voice = FakeVoice(speaks = false)
        val player = player(voice, MutableStateFlow(false))
        player.speak("first")
        var doneAfterFault = 0

        player.speak("second", onDone = { doneAfterFault++ })

        assertEquals(1, doneAfterFault)
        player.release()
    }
}
