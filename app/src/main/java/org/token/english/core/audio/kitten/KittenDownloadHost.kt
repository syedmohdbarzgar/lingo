package org.token.english.core.audio.kitten

/**
 * Which hosts the voice's download page may reach.
 *
 * The page is a third-party drive: its own JavaScript, its own session cookie, and links it can
 * point anywhere. Without a list, one bad redirect or one changed page hands the WebView any host on
 * the internet inside an app that promises to be offline — so navigation is held to the hosts the
 * downloads are served from, and everything else is refused rather than followed.
 *
 * Deliberately narrow: `https` only (a plain-text page could be rewritten in flight, and the model's
 * integrity pin only protects the file, not the page that chooses it), a real host name rather than
 * a substring (`my.files.ir@evil.example` is a userinfo trick, not a host), and a subdomain is
 * allowed only as a suffix after a dot.
 */
object KittenDownloadHost {

    /** The hosts [KittenCatalog.DOWNLOADS] pages and files live on, as suffixes matched after a dot. */
    private val ALLOWED = listOf("my.files.ir")

    /**
     * True when [url] may be loaded in the WebView.
     *
     * Parsed by hand instead of with `java.net.URI`: a malformed URL must be refused, not thrown, and
     * the WebView hands over strings like `blob:https://…` that no strict parser accepts.
     */
    fun allows(url: String?): Boolean {
        val text = url?.trim().orEmpty()
        val lower = text.lowercase()
        if (!lower.startsWith("https://")) return false
        val rest = lower.removePrefix("https://")
        val hostPort = rest.substringBefore('/').substringBefore('?').substringBefore('#')
        // `user:pass@host` is a different host wearing the allowed one as a label.
        if (hostPort.contains('@')) return false
        val host = hostPort.substringBefore(':')
        if (host.isEmpty()) return false
        return ALLOWED.any { allowed -> host == allowed || host.endsWith(".$allowed") }
    }
}
