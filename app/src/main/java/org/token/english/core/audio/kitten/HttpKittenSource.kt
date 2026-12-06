package org.token.english.core.audio.kitten

import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.MalformedURLException
import java.net.URL
import java.util.zip.GZIPInputStream

/**
 * The real transport: `HttpURLConnection`, no third-party client, and no Android API.
 *
 * Written against the JDK on purpose — the app has no HTTP library and does not need one for two
 * GETs, and keeping `android.*` out means the *rules* above it (`KittenFetcher`) are testable on the
 * host while only this thin layer is device-only.
 *
 * **Redirects are followed by this class, not by the platform.** The platform's own rule is not one
 * to rely on: `HttpURLConnection` declines to *follow* a redirect that changes protocol, but that is
 * an implementation detail of a JDK/OkHttp version, it silently stops at the `3xx` (which surfaces as
 * a failed download for no stated reason), and `instanceFollowRedirects` says nothing about the
 * scheme of the destination. Here automatic redirects are off and every hop is resolved and checked,
 * so an `https` request cannot end up reading over plain http — a datacenter that moves its files
 * behind a CDN still works, and one that would downgrade the scheme is refused instead.
 *
 * The scheme is also checked before the first connection exists, in `KittenFetcher`; this class keeps
 * its own guard because a redirect is exactly the place where a checked URL becomes an unchecked one.
 */
class HttpKittenSource(
    private val connectTimeoutMs: Int = 20_000,
    private val readTimeoutMs: Int = 30_000,
) : KittenSource {

    override fun text(url: String): String {
        val connection = connect(url)
        return try {
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    override fun stream(url: String): InputStream {
        val connection = connect(url)
        val raw = if (connection.contentEncoding?.contains("gzip", ignoreCase = true) == true) {
            GZIPInputStream(connection.inputStream)
        } else {
            connection.inputStream
        }
        // Closing the stream has to release the connection: a model file is tens of megabytes and a
        // leaked connection would hold the socket until the process dies.
        return object : FilterInputStream(raw) {
            override fun close() {
                try {
                    super.close()
                } finally {
                    connection.disconnect()
                }
            }
        }
    }

    /**
     * Opens [url], following at most [MAX_REDIRECTS] redirects, each one required to stay on https.
     *
     * @throws IOException when the chain ends anywhere but a `2xx`, when a hop would leave https, or
     *   when the chain does not end.
     */
    private fun connect(url: String): HttpURLConnection {
        var current = url
        var hops = 0
        while (true) {
            val connection = open(current)
            val code = connection.responseCode
            if (code in 200..299) return connection
            // The header is read before disconnecting: the connection is what carries it.
            val location = connection.getHeaderField("Location")
            connection.disconnect()
            if (code !in REDIRECT_CODES) throw IOException("the server answered $code")
            if (hops == MAX_REDIRECTS) throw IOException("too many redirects (more than $MAX_REDIRECTS)")
            hops++
            current = redirectTarget(current, location)
                ?: throw IOException("refused a redirect that does not stay on https")
        }
    }

    private fun open(url: String): HttpURLConnection {
        if (!KittenFetcher.isSecure(url)) throw IOException("the voice is fetched over https only")
        return (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            // `connect` follows redirects itself so every hop can be checked.
            instanceFollowRedirects = false
            requestMethod = "GET"
            setRequestProperty("Accept", "application/octet-stream")
            setRequestProperty("Cache-Control", "no-store")
        }
    }

    companion object {
        private const val MAX_REDIRECTS = 3

        /** The codes that carry a `Location`: permanent, temporary, see-other and the two "keep the method" ones. */
        private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)

        /**
         * Absolute target of [location] relative to [base], or null when it would leave https.
         *
         * Pure and separate so the rule is checked without a socket: an absolute http URL, a
         * `file:` URL and a scheme-relative host that resolves to http are all refused, while a
         * relative path and a scheme-relative host on an https base keep the scheme.
         */
        fun redirectTarget(base: String, location: String?): String? {
            if (location.isNullOrBlank()) return null
            val target = try {
                URL(URL(base), location).toString()
            } catch (broken: MalformedURLException) {
                return null
            }
            return target.takeIf { it.startsWith("https://") }
        }
    }
}
