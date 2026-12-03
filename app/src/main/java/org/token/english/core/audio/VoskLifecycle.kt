package org.token.english.core.audio

/**
 * When the process may hand the recogniser's memory back.
 *
 * The model is a ~40 MB asset that costs ~105 MB of native heap once loaded (measured on a Poco X3
 * NFC: `dumpsys meminfo` native heap 29.5 MB → 135.0 MB) and — until this policy existed — was never
 * released for the life of the process, because nothing called `VoskManager.release()`. The reload is
 * cheap enough to pay: the same logcat shows the model reading in **~840 ms** from internal storage.
 *
 * The rule is deliberately one line and three conditions, because every one of them is a real state:
 *
 *  - `loaded` — nothing to free otherwise;
 *  - `!takeLive` — a live take owns the model (a recording or a recognition in flight), and closing it
 *    under the service would crash the recogniser mid-word. This is the P0 rule the take passes pinned;
 *  - `!inForeground` — the learner is not looking at the app. Releasing while a screen is visible would
 *    make the *next* tap pay the 840 ms reload for no memory win, since the process is still alive and
 *    its graphics/PSS are the ones the learner is waiting on.
 *
 * Releasing on background means a returning learner pays the reload once, on the next take — which is
 * the right trade: the memory matters most exactly when the app is not on screen.
 */
object VoskLifecycle {

    fun shouldRelease(inForeground: Boolean, takeLive: Boolean, loaded: Boolean): Boolean =
        loaded && !takeLive && !inForeground

    /**
     * Runs [release] exactly when [shouldRelease] holds, and answers whether it did.
     *
     * The predicate has to be re-evaluated, not just read once: the first device attempt logged
     * `stop: fg=false live=true loaded=true release=false` — Home was pressed while the take was still
     * live, so the activity's stop refused the release, and no later moment asked again. Every speech-bus
     * emission is such a moment (a take that ends after the app is gone, a stuck take that finally
     * clears), which is why this is a function with a side effect instead of a second condition.
     */
    fun maybeRelease(
        inForeground: Boolean,
        takeLive: Boolean,
        loaded: Boolean,
        release: () -> Unit,
    ): Boolean {
        if (!shouldRelease(inForeground, takeLive, loaded)) return false
        release()
        return true
    }
}
