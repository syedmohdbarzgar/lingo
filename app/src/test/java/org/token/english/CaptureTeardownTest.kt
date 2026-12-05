package org.token.english

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.token.english.core.audio.CaptureTeardown
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * P0: the race between `onDestroy` and the capture thread over the model's last session.
 *
 * The service cannot be built on the JVM (AudioRecord, Recognizer, a foreground service), so what is
 * pinned here is exactly the part that was wrong and the part a device run cannot show reliably: who
 * is allowed to end the session, and that exactly one of the two ever is. The service keeps the half
 * only hardware can exercise.
 */
class CaptureTeardownTest {

    @Test
    fun `with no capture thread the service ends the session at once`() {
        val teardown = CaptureTeardown()

        assertTrue("a service that never recorded is safe to tear down", teardown.serviceDestroyed(null))
        assertTrue("and it knows no capture may start", teardown.isDestroying)
    }

    @Test
    fun `a capture thread that has already left is not waited for`() {
        val teardown = CaptureTeardown()
        val left = Thread { }.apply { start() }
        left.join()

        assertTrue(teardown.serviceDestroyed(left))
    }

    @Test
    fun `a thread still inside the recogniser blocks the service, and the wait is bounded`() {
        val teardown = CaptureTeardown()
        val inside = blockedThread()
        val startedAt = System.nanoTime()

        val endNow = teardown.serviceDestroyed(inside, timeoutMs = 80)

        val elapsedMs = (System.nanoTime() - startedAt) / 1_000_000
        assertFalse("the service must not end a session a recogniser is still reading", endNow)
        assertTrue("the main thread is not held for the whole unwind (waited ${elapsedMs}ms)", elapsedMs < 2_000)

        inside.interrupt()
        inside.join(2_000)
    }

    @Test
    fun `the thread ends the session when it leaves after the wait ran out`() {
        // The race the service actually hit: `onDestroy` timed out, the learner's take then finished.
        val teardown = CaptureTeardown()
        val inside = blockedThread()

        assertFalse(teardown.serviceDestroyed(inside, timeoutMs = 80))

        inside.interrupt()
        inside.join(2_000)

        assertTrue("the last one out frees the model", teardown.captureFinished())
        assertFalse("and only once", teardown.captureFinished())
    }

    @Test
    fun `a late thread cannot end a session the service already ended`() {
        // The mirror image: the thread finished first, so the service's wait saw it gone and claimed
        // the end. When the thread's own `finishCapture` runs a moment later it must do nothing.
        val teardown = CaptureTeardown()
        val finished = Thread { }.apply { start() }
        finished.join()

        assertTrue(teardown.serviceDestroyed(finished))
        assertFalse(teardown.captureFinished())
    }

    @Test
    fun `an ordinary take end does not touch the model's session`() {
        // A capture that ends while the service is alive is not a teardown: the model stays loaded for
        // the next take. This is the case a wrong flag would turn into a reload per sentence.
        val teardown = CaptureTeardown()

        assertFalse(teardown.captureFinished())
        assertFalse(teardown.captureFinished())
    }

    @Test
    fun `a thread cannot wait for itself`() {
        val teardown = CaptureTeardown()

        assertFalse(teardown.serviceDestroyed(Thread.currentThread()))
    }

    @Test
    fun `the two callers racing for real never end the session twice`() {
        // Both paths are entered at the same moment from two threads: the count of `true` answers is
        // what the model would be closed with, and two closers is the crash. Depending on the
        // interleaving the service may decline (the thread is alive) and the thread may decline (the
        // service is not dying yet), so the invariant is "never more than one" — the ordered cases
        // above pin "exactly one" for each order.
        repeat(50) {
            val teardown = CaptureTeardown()
            val capture = blockedThread()
            val ends = java.util.concurrent.atomic.AtomicInteger(0)
            val start = CountDownLatch(1)

            val service = Thread {
                start.await()
                if (teardown.serviceDestroyed(capture, timeoutMs = 1)) ends.incrementAndGet()
            }.apply { start() }
            val thread = Thread {
                start.await()
                // Let the service's zero-timeout wait decide first in some of the rounds.
                Thread.yield()
                if (teardown.captureFinished()) ends.incrementAndGet()
            }.apply { start() }

            start.countDown()
            service.join(2_000)
            thread.join(2_000)
            capture.interrupt()
            capture.join(2_000)

            assertTrue("the model is closed at most once, got ${ends.get()}", ends.get() <= 1)
        }
    }

    /** A thread standing in for a capture loop still inside the recogniser. */
    private fun blockedThread(): Thread = Thread {
        try {
            // Swallows the interrupt, like a loop blocked in a native call would.
            TimeUnit.SECONDS.sleep(10)
        } catch (ignored: InterruptedException) {
            // The test interrupts it to let it leave.
        }
    }.apply { start() }
}
