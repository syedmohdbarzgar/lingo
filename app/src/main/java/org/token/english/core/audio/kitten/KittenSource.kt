package org.token.english.core.audio.kitten

import java.io.InputStream

/**
 * Where the Kitten voice's bytes come from.
 *
 * The download rules are the app's, not the transport's, so they live in [KittenFetcher] and
 * [KittenVoiceStore] and are checked on the host JVM with a fake source. This interface is the only
 * platform-shaped thing left: [HttpKittenSource] is the real one, and a test can hand over a source
 * that answers instantly, fails halfway, or claims one size and sends another.
 */
interface KittenSource {

    /** Reads a small text document (the datacenter's `manifest.json`). */
    fun text(url: String): String

    /** Opens the stream for one model file. Closing it must release the connection. */
    fun stream(url: String): InputStream
}
