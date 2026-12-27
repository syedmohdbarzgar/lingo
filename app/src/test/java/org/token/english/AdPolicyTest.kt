package org.token.english

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.token.english.core.ads.AdPolicy
import org.token.english.core.billing.AccessLevel

/**
 * When ads are allowed: only on the free tier (LOCKED) once the companion lookup
 * has answered, and never before that.
 */
class AdPolicyTest {

    @Test
    fun `a known free-tier learner sees ads`() {
        assertTrue(AdPolicy.showAds(AccessLevel.LOCKED, companionKnown = true))
    }

    @Test
    fun `the trusted companion turns ads off`() {
        assertFalse(AdPolicy.showAds(AccessLevel.PREMIUM, companionKnown = true))
    }

    @Test
    fun `nothing shows before the companion answer or access`() {
        assertFalse(AdPolicy.showAds(AccessLevel.LOCKED, companionKnown = false))
        assertFalse(AdPolicy.showAds(null, companionKnown = true))
    }

    @Test
    fun `a first interstitial is due and a recent one is not`() {
        val now = 1_000_000L
        assertTrue(AdPolicy.interstitialDue(now, last = null))
        assertFalse(AdPolicy.interstitialDue(now, last = now - AdPolicy.INTERSTITIAL_GAP_MS + 1))
        assertTrue(AdPolicy.interstitialDue(now, last = now - AdPolicy.INTERSTITIAL_GAP_MS))
    }
}
