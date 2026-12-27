package org.token.english.core.ads

import org.token.english.core.billing.AccessLevel

object AdPolicy {
    const val INTERSTITIAL_GAP_MS = 5 * 60 * 1000L

    fun showAds(access: AccessLevel?, companionKnown: Boolean) =
        companionKnown && access == AccessLevel.LOCKED

    fun interstitialDue(now: Long, last: Long?) =
        last == null || now - last >= INTERSTITIAL_GAP_MS
}
