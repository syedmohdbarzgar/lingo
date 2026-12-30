package org.token.english.core.ads

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * Real reachability gate for ad requests (v119): an enabled Wi-Fi/cellular
 * toggle is not enough. The device must hold an internet-capable network AND
 * an actual HTTP round-trip to an Iran-domestic host must succeed — a captive
 * portal, a dead link, or a foreign-only route (no domestic access) keeps ads
 * off instead of failing inside the SDK. Learning content never waits on this.
 *
 * A probe result is cached for [AdPolicy.DOMESTIC_PROBE_TTL_MS] (six minutes) and
 * invalidated whenever the active network disconnects or reconnects, so every
 * network change re-checks immediately and the gate does not call aparat/digikala
 * every 30 seconds while the app is foreground (battery/data fix).
 */
object AdConnectivity {
    /**
     * Iranian hosts used only as a reachability probe. Any HTTP response proves
     * a working path to Iran's domestic network; the list tries the next host
     * when one is temporarily down.
     */
    val DOMESTIC_PROBES: List<String> = listOf(
        "https://www.aparat.com/",
        "https://www.digikala.com/",
    )

    @Volatile
    private var lastProbeAtMs: Long? = null

    @Volatile
    private var lastProbeReady: Boolean = false

    suspend fun ready(context: Context): Boolean {
        val app = context.applicationContext
        if (!hasInternetNetwork(app)) return false
        val now = System.currentTimeMillis()
        val cachedAt = lastProbeAtMs
        if (cachedAt != null && !AdPolicy.domesticProbeDue(now, cachedAt)) {
            return lastProbeReady
        }
        val result = withContext(Dispatchers.IO) { DOMESTIC_PROBES.any { probe(it) } }
        lastProbeAtMs = now
        lastProbeReady = result
        return result
    }

    /** Drops the cached reachability result (network changed or app resumed). */
    fun invalidateCache() {
        lastProbeAtMs = null
        lastProbeReady = false
    }

    /**
     * Checks the network on every disconnect and reconnect: calls [onChange]
     * whenever the default network appears or disappears (a validated-internet
     * state flip included) and drops the probe cache first, so the next gate
     * pass probes immediately. Returns an unregister function; callers should
     * invoke it on dispose.
     */
    fun watchNetwork(context: Context, onChange: () -> Unit): () -> Unit {
        val cm = context.applicationContext
            .getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return {}
        var lastValidated = false
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                invalidateCache()
                onChange()
            }

            override fun onLost(network: Network) {
                invalidateCache()
                onChange()
            }

            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                val validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                if (validated != lastValidated) {
                    lastValidated = validated
                    invalidateCache()
                    onChange()
                }
            }
        }
        return try {
            cm.registerDefaultNetworkCallback(callback)
            val unregister: () -> Unit = {
                try {
                    cm.unregisterNetworkCallback(callback)
                } catch (_: Exception) {
                    // Already unregistered by the platform.
                }
            }
            unregister
        } catch (_: Exception) {
            val noop: () -> Unit = {}
            noop
        }
    }

    fun hasInternetNetwork(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun probe(url: String): Boolean = try {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.requestMethod = "HEAD"
        connection.connectTimeout = 3_000
        connection.readTimeout = 3_000
        connection.instanceFollowRedirects = false
        connection.useCaches = false
        try {
            connection.connect()
            connection.responseCode in 100..599
        } finally {
            connection.disconnect()
        }
    } catch (_: Exception) {
        false
    }
}
