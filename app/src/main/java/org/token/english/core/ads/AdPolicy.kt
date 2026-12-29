package org.token.english.core.ads

import org.token.english.core.billing.AccessLevel

object AdPolicy {
    const val INTERSTITIAL_GAP_MS = 5 * 60 * 1000L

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

    fun interstitialDue(now: Long, last: Long?) =
        last == null || now - last >= INTERSTITIAL_GAP_MS
}
