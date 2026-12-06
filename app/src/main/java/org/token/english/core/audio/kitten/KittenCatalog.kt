package org.token.english.core.audio.kitten

/**
 * Where the Kitten voice lives — **the one place to change it when the datacenter moves.**
 *
 * The model is deliberately not in the APK: the smallest usable Kitten TTS 2 voice is ~17 MB and the
 * larger ones are tens of megabytes, and none of that should be paid for by a learner who never
 * turns it on. It also could not be: the weights are published under a licence with attribution and
 * commercial limits, so the app points at a page the app's owner controls and the learner downloads
 * from there.
 *
 * [pageUrl] is opened in an in-app `WebView` (there is no direct file link — the page has its own
 * steps), and [manifestUrl] is the small JSON the download is checked against. Both are expected to
 * be served from the same host, over https.
 */
object KittenCatalog {

    /**
     * The page the learner downloads from. **Set this to the datacenter's URL before shipping**;
     * until it is set the screen says so instead of opening a dead page.
     */
    const val PAGE_URL: String = ""

    /** The manifest that names the model's files, their sizes and their SHA-256 digests. */
    const val MANIFEST_URL: String = ""

    /**
     * Whether anything in the app can actually **speak** with the model yet.
     *
     * Downloading a verified model is built and tested; synthesis is not. Until an inference engine
     * ships (see `docs/debt.md` for the runtime and licence decision), a learner who downloaded the
     * voice would still hear the device's own TTS — so the card and the screen stay hidden rather
     * than offering a download that buys nothing. Flip this together with the engine, never alone.
     */
    const val ENGINE_AVAILABLE: Boolean = false

    /** True when the owner has pointed the app at a real page. */
    val isConfigured: Boolean get() = PAGE_URL.startsWith("https://") && MANIFEST_URL.startsWith("https://")

    /**
     * Whether Settings should show the voice at all: a page to download from **and** an engine to
     * speak with. Both halves are required, so the entry cannot reappear through either one alone.
     */
    val isReady: Boolean get() = isConfigured && ENGINE_AVAILABLE
}
