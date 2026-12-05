package org.token.english.core.audio

import java.util.concurrent.atomic.AtomicBoolean

/**
 * Who ends the speech model's last session when a service dies mid-take — and who must not.
 *
 * `stopRecording()` interrupts the capture thread but deliberately does not join it (joining on the
 * main thread would freeze the screen), so `onDestroy` runs while a `Recognizer` may still be inside
 * the model. Ending the session there is a native crash; never ending it leaks the model for the life
 * of the process. The two callers race, and their rule is the whole point:
 *
 *  - `onDestroy` may end the session **only** if it saw the capture thread already gone (bounded wait).
 *  - The capture thread ends it, in `finishCapture`, only if the service is dying.
 *  - Whoever gets there first ends it. Exactly one of them does — [endClaimed] makes the second answer
 *    `false`, so a late thread cannot end a session that is already gone (harmless in the model's own
 *    accounting, but two owners is how this ordering stays comprehensible).
 *
 * Extracted from the service because this is ordering that is invisible in review and impossible to
 * watch on a device: a plain `join` here, a missing `isAlive` there, and it shows up as "sometimes
 * closes" on one phone out of ten. The service keeps only what needs a microphone: starting a capture
 * thread and handing it here.
 */
class CaptureTeardown {

    @Volatile
    private var destroying = false

    private val endClaimed = AtomicBoolean(false)

    /** True once [serviceDestroyed] has run: no capture may start after that. */
    val isDestroying: Boolean get() = destroying

    /**
     * The service's own `onDestroy`: stop accepting takes, wait (bounded) for the capture thread.
     *
     * @return true when the last session may be ended now — nothing is inside the model and this call
     *   claimed the end. False means the capture thread is still alive (or is the caller), so
     *   `finishCapture` must end it instead.
     */
    fun serviceDestroyed(capture: Thread?, timeoutMs: Long = JOIN_TIMEOUT_MS): Boolean {
        destroying = true
        val safe = awaitStopped(capture, timeoutMs)
        return safe && endClaimed.compareAndSet(false, true)
    }

    /**
     * The capture thread is about to exit.
     *
     * @return true when this thread must end the model's last session: the service is dying and nobody
     *   has ended it yet. False for an ordinary take (the service is alive) and for a second call.
     */
    fun captureFinished(): Boolean = destroying && endClaimed.compareAndSet(false, true)

    /**
     * Waits (bounded) for [thread] to leave the recogniser.
     *
     * @return true when nothing is inside the model any more. False means the thread is still alive
     *   after the timeout — or that it is the caller itself, which cannot answer "now".
     */
    private fun awaitStopped(thread: Thread?, timeoutMs: Long): Boolean {
        if (thread == null) return true
        if (thread === Thread.currentThread()) return false
        if (!thread.isAlive) return true
        try {
            thread.join(timeoutMs)
        } catch (interrupted: InterruptedException) {
            // The service is dying anyway: answering honestly is better than retrying the wait.
            Thread.currentThread().interrupt()
        }
        return !thread.isAlive
    }

    companion object {
        /** How long a dying service waits for the capture thread. The loop exits in milliseconds. */
        const val JOIN_TIMEOUT_MS = 400L
    }
}
