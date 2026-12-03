package org.token.english

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.token.english.core.audio.VoskLifecycle

/**
 * The model is ~105 MB of native heap (measured: 29.5 MB → 135.0 MB with `dumpsys meminfo`) and was
 * never freed, because `VoskManager.release()` had no caller. The policy that decides when to free it
 * has three inputs and one outcome, so each input gets a case that would fail if it stopped mattering.
 */
class VoskLifecycleTest {

    @Test
    fun `leaving the app with a loaded model frees it`() {
        assertTrue(VoskLifecycle.shouldRelease(inForeground = false, takeLive = false, loaded = true))
    }

    @Test
    fun `nothing is freed while a take owns the model`() {
        // Closing the model under a live recording or recognition is the crash the take passes exist to
        // prevent: the screen may be gone, the service may not be.
        assertFalse(VoskLifecycle.shouldRelease(inForeground = false, takeLive = true, loaded = true))
    }

    @Test
    fun `a visible screen keeps the model, because the next tap would pay the reload`() {
        assertFalse(VoskLifecycle.shouldRelease(inForeground = true, takeLive = false, loaded = true))
    }

    @Test
    fun `an unloaded model is not a release`() {
        assertFalse(VoskLifecycle.shouldRelease(inForeground = false, takeLive = false, loaded = false))
    }

    /**
     * The device found the gap the policy alone could not close: on Home the log read
     * `stop: fg=false live=true loaded=true release=false` — the take was still live when the activity
     * stopped, the release was refused, and nothing asked again once the take ended. So the same
     * predicate is re-evaluated on every speech-bus emission.
     */
    @Test
    fun `a take that ends after the app went to the background still frees the model`() {
        var released = 0
        val beforeEnd = VoskLifecycle.maybeRelease(false, takeLive = true, loaded = true) { released++ }
        assertFalse("a live take must refuse", beforeEnd)
        assertEquals(0, released)

        val afterEnd = VoskLifecycle.maybeRelease(false, takeLive = false, loaded = true) { released++ }
        assertTrue("the take ended in the background, so the model is free to go", afterEnd)
        assertEquals(1, released)
    }

    @Test
    fun `a visible screen never frees the model even with no take`() {
        var released = 0
        assertFalse(VoskLifecycle.maybeRelease(true, takeLive = false, loaded = true) { released++ })
        assertEquals(0, released)
    }
}
