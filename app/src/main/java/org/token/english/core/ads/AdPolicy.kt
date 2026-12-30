package org.token.english.core.ads

import org.token.english.core.billing.AccessLevel

object AdPolicy {
    const val INTERSTITIAL_GAP_MS = 5 * 60 * 1000L

    /**
     * How long a successful/failed Iran-domestic reachability probe stays cached.
     * The old loop hit aparat/digikala every 30 seconds; a six-minute cache plus
     * network-change/resume invalidation keeps the gate fresh without the battery
     * and data cost of constant probing. Every network disconnect/reconnect
     * invalidates the cache and re-checks immediately.
     */
    const val DOMESTIC_PROBE_TTL_MS = 6 * 60 * 1000L

    /** Local (no-network) gate re-check cadence while the screen is resumed. */
    const val AD_GATE_RECHECK_MS = 6 * 60 * 1000L

    fun showAds(access: AccessLevel?, companionKnown: Boolean) =
        companionKnown && access == AccessLevel.LOCKED

    /**
     * Ads are requested only when the free tier is known AND the device has real
     * internet access to Iran's domestic network (see [AdConnectivity]). With the
     * trusted Zaribar app installed ads stay off regardless of connectivity.
     */
    fun canRequestAds(
        access: AccessLevel?,
        companionKnown: Boolean,
        hasInternet: Boolean,
        domesticReachable: Boolean,
    ): Boolean = showAds(access, companionKnown) && hasInternet && domesticReachable

    fun domesticProbeDue(now: Long, lastProbeAtMs: Long?) =
        lastProbeAtMs == null || now - lastProbeAtMs >= DOMESTIC_PROBE_TTL_MS

    fun interstitialDue(now: Long, last: Long?) =
        last == null || now - last >= INTERSTITIAL_GAP_MS
}
