package org.token.english.core.audio

/**
 * Who owns the on-device recogniser's model, and when it may be closed.
 *
 * Three facts make this a state machine rather than a boolean:
 *
 *  - **A load can outlive the request for it.** `ensureModelLoaded` copies assets and constructs a
 *    ~105 MB native model on `Dispatchers.IO`; a learner can press Home (or leave the screen) in that
 *    second. Closing "the model" at that moment closes nothing, and the load then assigns a fresh model
 *    that nobody asked for — the leak that survived the first fix. So every load records the epoch it
 *    started in, and a load that finishes after a close request is **closed on the spot**.
 *  - **A recogniser holds the model.** `Model.close()` under a live `Recognizer` is a native crash, and
 *    the service creates its recogniser after the load completes. While the speech service exists it
 *    owns a session, and a close request during a session is remembered, not executed.
 *  - **The request and the execution are different moments.** The app going to the background is when
 *    the model is worth freeing; the take it interrupts ends a fraction of a second later. So
 *    [requestRelease] may answer "deferred", and the close then happens from [endSession] — the last
 *    owner leaving is the only safe instant.
 *
 * The class is deliberately pure (no Android, no Vosk) so this ordering is testable on the host JVM:
 * `ModelOwnershipTest` covers a close requested mid-load, mid-session, twice, and after the session
 * ended.
 */
class ModelOwnership {

    private var loaded = false
    private var loading = false
    private var sessions = 0
    private var pendingRelease = false

    /** Bumped by every close, so a load that started earlier can tell it lost the race. */
    private var epoch = 0

    /** True while a model is present (loading or ready) — what [requestRelease] would have to close. */
    val isLoaded: Boolean
        @Synchronized get() = loaded

    /** True while someone (the speech service) may be holding a recogniser built from the model. */
    val isHeld: Boolean
        @Synchronized get() = sessions > 0

    /** A load is starting: remember the epoch it must match to survive. */
    @Synchronized
    fun loadStarted(): Int {
        loading = true
        return epoch
    }

    /**
     * A load finished. `true` — the model is current and must be kept; `false` — a close happened while
     * it was loading, so the caller closes what it just built instead of assigning it.
     */
    @Synchronized
    fun loadFinished(startedIn: Int): Boolean {
        loading = false
        if (startedIn != epoch) return false
        loaded = true
        // A release asked for during the load is honoured now, not forgotten.
        if (pendingRelease && sessions == 0) {
            pendingRelease = false
            loaded = false
            epoch += 1
            return false
        }
        return true
    }

    /** The load threw: nothing is held, and a release asked for during it has nothing to close. */
    @Synchronized
    fun loadFailed(startedIn: Int) {
        loading = false
        if (startedIn == epoch) pendingRelease = false
    }

    @Synchronized
    fun beginSession() {
        sessions += 1
    }

    /**
     * A session ended (the speech service is being destroyed). `true` means the caller must close the
     * model now: it was the last owner and a release had been waiting for it.
     */
    @Synchronized
    fun endSession(): Boolean {
        sessions = (sessions - 1).coerceAtLeast(0)
        if (sessions > 0 || !pendingRelease) return false
        pendingRelease = false
        if (!loaded) return false
        loaded = false
        epoch += 1
        return true
    }

    /**
     * Ask for the model's memory back. `true` — close it now; `false` — nothing to close, or the close
     * has been deferred until the last session (or the in-flight load) finishes.
     */
    @Synchronized
    fun requestRelease(): Boolean {
        if (!loaded && !loading && sessions == 0) return false
        if (sessions > 0 || loading) {
            // A recogniser holds it, or the model is still being built: remember the request so
            // `loadFinished`/`endSession` closes it at the only safe moment.
            pendingRelease = true
            return false
        }
        loaded = false
        epoch += 1
        return true
    }
}
