package org.token.english.core.audio.kitten

import java.io.IOException

/**
 * The download rules, with no Android and no socket: https only, the manifest is the only thing
 * trusted, and the file that lands is checked before it is installed.
 *
 * Every rule here is checkable on the host JVM (`KittenFetcherTest`), which is the point of the
 * split: the transport can be wrong in ways a test cannot see (DNS, a captive portal, a proxy that
 * answers 200 with an HTML page), but *this* can be pinned — a plain-http URL is refused before any
 * connection is opened, a manifest that does not parse is not a download plan, and a server that
 * keeps sending past the promised size is stopped rather than trusted.
 *
 * The bytes never go anywhere but [KittenVoiceStore]'s own directory in **internal** storage, and the
 * learner starts the transfer — the app has no background download and no retry loop.
 */
class KittenFetcher(
    private val store: KittenVoiceStore,
    private val source: KittenSource,
    private val log: (String) -> Unit = {},
) {

    /**
     * Reads and validates the manifest.
     *
     * @return null when it cannot be fetched or is not a manifest this app can hold itself to; the
     *   screen says so instead of inventing a reason.
     */
    fun manifest(url: String): KittenManifest? {
        if (!isSecure(url)) {
            log("refused a manifest URL that is not https")
            return null
        }
        return try {
            KittenManifest.parse(source.text(url))
        } catch (broken: IOException) {
            log("manifest unreachable: ${broken.message}")
            null
        } catch (invalid: IllegalArgumentException) {
            log("manifest refused: ${invalid.message}")
            null
        }
    }

    /**
     * Downloads one manifest file into internal storage and installs it when size and digest match.
     *
     * @param onProgress called as bytes arrive, on the calling thread — the caller picks the
     *   dispatcher.
     */
    fun download(url: String, file: KittenFile, onProgress: (KittenTransfer) -> Unit = {}): Boolean {
        if (!isSecure(url)) {
            log("refused a download URL that is not https")
            return false
        }
        return try {
            source.stream(url).use { bytes ->
                // A manifest may name one `.zip` per model. The archive is verified first and then
                // unpacked in place of itself: keeping the zip would leave the voice directory with a
                // file no engine can open.
                if (KittenArchive.isArchive(file.name)) {
                    store.installArchive(file, bytes, onProgress)
                } else {
                    store.install(file, bytes, onProgress)
                }
            }
        } catch (broken: IOException) {
            log("download of ${file.name} failed: ${broken.message}")
            store.discard(file)
            false
        }
    }

    companion object {
        /**
         * https, always. A model fetched over plain http is a model anyone on the network can
         * replace, and the model is code the app runs — the digest in the manifest only helps if the
         * manifest itself could not have been rewritten.
         */
        fun isSecure(url: String): Boolean = url.startsWith("https://") && url.length > "https://".length
    }
}
