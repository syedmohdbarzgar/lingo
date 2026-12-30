package org.token.english

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.token.english.core.ads.AdHost
import org.token.english.core.ads.AdPolicy
import org.token.english.core.billing.AccessLevel
import org.token.english.navigation.Routes
import org.token.english.navigation.isAdBannerRoute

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
    fun `ads need real internet and reachable Iran-domestic network`() {
        assertTrue(AdPolicy.canRequestAds(AccessLevel.LOCKED, companionKnown = true, hasInternet = true, domesticReachable = true))
        assertFalse(AdPolicy.canRequestAds(AccessLevel.LOCKED, companionKnown = true, hasInternet = false, domesticReachable = true))
        assertFalse(AdPolicy.canRequestAds(AccessLevel.LOCKED, companionKnown = true, hasInternet = true, domesticReachable = false))
        assertFalse(AdPolicy.canRequestAds(AccessLevel.LOCKED, companionKnown = false, hasInternet = true, domesticReachable = true))
    }

    @Test
    fun `the Iran-domestic reachability probe is cached for six minutes`() {
        val now = 10_000_000L
        assertEquals("the periodic ad check runs every six minutes", 6 * 60 * 1000L, AdPolicy.AD_GATE_RECHECK_MS)
        assertTrue("a first check always probes", AdPolicy.domesticProbeDue(now, lastProbeAtMs = null))
        assertFalse(
            "a recent probe is reused instead of hitting aparat/digikala again",
            AdPolicy.domesticProbeDue(now, lastProbeAtMs = now - AdPolicy.DOMESTIC_PROBE_TTL_MS + 1),
        )
        assertTrue(
            "the probe runs again once the six-minute cache is stale",
            AdPolicy.domesticProbeDue(now, lastProbeAtMs = now - AdPolicy.DOMESTIC_PROBE_TTL_MS),
        )
    }

    @Test
    fun `the Zaribar companion keeps ads off even when the network is ready`() {
        assertFalse(AdPolicy.canRequestAds(AccessLevel.PREMIUM, companionKnown = true, hasInternet = true, domesticReachable = true))
    }

    @Test
    fun `banners cover browsing screens and stay off learning and onboarding routes`() {
        listOf(
            Routes.HOME,
            Routes.VOCABULARY,
            Routes.PROGRESS,
            Routes.VOCABULARY_DETAIL,
            Routes.SETTINGS,
        ).forEach { route ->
            assertTrue("$route carries the dock banner", isAdBannerRoute(route))
        }
        listOf(
            Routes.REVIEW,
            Routes.LESSON,
            Routes.CONVERSATION,
            Routes.ONBOARDING,
            Routes.PLACEMENT,
            Routes.SOUND,
            Routes.KITTEN_VOICE,
            null,
        ).forEach { route ->
            assertFalse("$route stays ad-free", isAdBannerRoute(route))
        }
    }

    @Test
    fun `a first interstitial is due and a recent one is not`() {
        val now = 1_000_000L
        assertTrue(AdPolicy.interstitialDue(now, last = null))
        assertFalse(AdPolicy.interstitialDue(now, last = now - AdPolicy.INTERSTITIAL_GAP_MS + 1))
        assertTrue(AdPolicy.interstitialDue(now, last = now - AdPolicy.INTERSTITIAL_GAP_MS))
    }

    @Test
    fun `AdHost remembers the last full-screen show and enforces the gap`() {
        val now = 5_000_000L
        AdHost.resetInterstitialClock()
        assertTrue("the first show has no previous time", AdHost.interstitialDue(now))
        AdHost.noteInterstitialShown(now)
        assertFalse("a second show inside five minutes is skipped", AdHost.interstitialDue(now + AdPolicy.INTERSTITIAL_GAP_MS - 1))
        assertTrue("the show is due again after five minutes", AdHost.interstitialDue(now + AdPolicy.INTERSTITIAL_GAP_MS))
        AdHost.resetInterstitialClock()
    }
}
