package org.token.english.core.audio

/**
 * The one question a speech service asks while it dies: **may the model be freed yet?**
 *
 * `stopRecording()` interrupts the capture thread but deliberately does not join it — joining on the
 * main thread would freeze the screen for as long as the recogniser takes to unwind. `onDestroy` then
 * has a choice it must not get wrong: ending the model's last session immediately is a native crash
 * (a `Recognizer` is still reading that model), while never ending it leaks the model for the life of
 * the process. So the teardown waits a bounded time, and only the thread that actually left may free
 * the thing it was inside.
 *
 * Extracted because it is the kind of ordering that is invisible in review and impossible to watch on
 * a device: a plain `join` here, a missing `isAlive` there, and the crash appears as "sometimes closes"
 * on one phone out of ten.
 */
object CaptureTeardown {

    /** How long a dying service waits for the capture thread. The loop exits in milliseconds. */
    const val JOIN_TIMEOUT_MS = 400L

    /**
     * Waits (bounded) for [thread] to leave the recogniser.
     *
     * @return true when nothing is inside the model any more, so the session may be ended now. False
     *   means the thread is still alive after the timeout — or that it is the caller itself — and the
     *   session must be ended by that thread, never here.
     */
    fun awaitStopped(thread: Thread?, timeoutMs: Long = JOIN_TIMEOUT_MS): Boolean {
        if (thread == null) return true
        // A thread cannot wait for itself; the caller is the capture thread, so "now" is wrong.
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
}
