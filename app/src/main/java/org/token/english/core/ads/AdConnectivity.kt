package org.token.english.core.ads

import android.content.Context
import android.net.ConnectivityManager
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

    suspend fun ready(context: Context): Boolean = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        if (!hasInternetNetwork(app)) return@withContext false
        DOMESTIC_PROBES.any { probe(it) }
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
