package org.token.english

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.token.english.core.audio.CaptureTeardown

/**
 * P0: "prevent endSession from running before the recording has really ended".
 *
 * `onDestroy` and the capture thread both race to end the model's last session, and the rule between
 * them is the whole point: the session may be ended by whoever is last to leave the recogniser, never
 * by a caller that only *interrupted* the thread. These cases pin the three answers that rule can give
 * — nothing to wait for, already gone, still inside — and that the third one is bounded in time, since
 * it runs on the main thread.
 */
class CaptureTeardownTest {

    @Test
    fun `with no capture thread the model may be freed at once`() {
        assertTrue("a service that never recorded is safe to tear down", CaptureTeardown.awaitStopped(null))
    }

    @Test
    fun `a capture thread that has already left is not waited for`() {
        val left = Thread { }.apply { start() }
        // A finished thread is the common case on a quick Home press: the loop unwinds while the
        // activity is still being stopped.
        left.join()

        assertTrue(CaptureTeardown.awaitStopped(left))
    }

    @Test
    fun `a thread still inside the recogniser blocks the free, and the wait is bounded`() {
        // Stands for a capture loop that has not reached its `finally` yet: interrupting it is not
        // the same as it being out, and closing the model underneath is a native crash.
        val inside = Thread {
            try {
                Thread.sleep(10_000)
            } catch (ignored: InterruptedException) {
                // Deliberately swallows it, like a loop blocked in a native call would.
            }
        }.apply { start() }
        val startedAt = System.nanoTime()

        val safe = CaptureTeardown.awaitStopped(inside, timeoutMs = 80)

        val elapsedMs = (System.nanoTime() - startedAt) / 1_000_000
        assertFalse("the session must not be ended by the caller", safe)
        assertTrue("the main thread is not held for the whole unwind (waited ${elapsedMs}ms)", elapsedMs < 2_000)

        inside.interrupt()
        inside.join(2_000)
    }

    @Test
    fun `a thread cannot wait for itself`() {
        // The capture thread's own path must never call this with itself: it would answer "safe" by
        // finishing the wait instantly, and free the model it is standing in.
        val self = Thread.currentThread()

        assertFalse(CaptureTeardown.awaitStopped(self))
    }
}
