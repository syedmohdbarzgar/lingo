package org.token.english

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.token.english.core.billing.AccessLevel
import org.token.english.navigation.LockGate
import org.token.english.navigation.Routes

/**
 * `LockGate`: the shell's locked-install decision, pinned where it can be (the host JVM — a
 * navigation graph needs Android and this project has no instrumented suite).
 *
 * What it proves: the redirect is unchanged from the inline expression it replaced, and the words a
 * device run reports cannot contradict it. The contradiction was real — a Redmi run on 2026-12-05
 * reported "reached MainActivity with no network" for a fresh install whose first screen was the
 * paywall, because MainActivity is the activity behind every screen.
 */
class LockGateTest {

    @Test
    fun `a locked learner on Home is sent to the paywall, and the run reports paywall`() {
        val locked = true
        val paywallOpen = false
        val lockExempt = false
        val restsOnHome = false

        assertTrue(LockGate.redirects(locked, paywallOpen, lockExempt, restsOnHome))
        assertEquals(
            "the reported screen is the one the redirect is about to show, and it names the redirect",
            "paywall (redirected)",
            LockGate.describe(locked, paywallOpen, lockExempt, restsOnHome),
        )
    }

    @Test
    fun `a locked learner who closed the paywall rests on Home, and the run says home`() {
        assertFalse(
            "Home is where they deliberately went; bouncing them back is what this exception forbids",
            LockGate.redirects(locked = true, paywallOpen = false, lockExempt = false, restsOnHome = true),
        )
        assertEquals(
            "home",
            LockGate.describe(locked = true, paywallOpen = false, lockExempt = false, restsOnHome = true),
        )
    }

    @Test
    fun `settings stay reachable while locked, and are reported as exempt rather than as the paywall`() {
        assertFalse(LockGate.redirects(locked = true, paywallOpen = false, lockExempt = true, restsOnHome = false))
        assertEquals(
            "a run should be able to say the gate did not govern this screen, not that the app is unlocked",
            "exempt",
            LockGate.describe(locked = true, paywallOpen = false, lockExempt = true, restsOnHome = false),
        )
    }

    @Test
    fun `the exempt list is the intro, the placement and settings, and nothing else`() {
        // Dropping onboarding from this list would bounce a cleared install into the paywall before
        // its own first screen — the screen a device run actually saw (2026-12-05 — `LingoGate:
        // content`). It was a private set in the navigation graph until this test existed.
        assertTrue(LockGate.exempts(Routes.ONBOARDING))
        assertTrue(LockGate.exempts(Routes.PLACEMENT))
        assertTrue(LockGate.exempts(Routes.SETTINGS))
        assertTrue("the graph has not resolved a route yet", LockGate.exempts(null))

        assertFalse("Home is the route the gate redirects from", LockGate.exempts(Routes.HOME))
        assertFalse(LockGate.exempts(Routes.REVIEW))
        assertFalse(LockGate.exempts(Routes.LESSON))
        assertFalse(LockGate.exempts(Routes.CONVERSATION))
        assertFalse(LockGate.exempts(Routes.VOCABULARY))
        assertFalse(LockGate.exempts(Routes.PROGRESS))
    }

    @Test
    fun `an unlocked app on an exempt route still reports the route, not content`() {
        // The cleared install this was found on: the intro is shown, the companion grant makes the
        // app unlocked, and calling that "content" told a run the gate had been passed while the
        // screenshot showed the intro.
        assertEquals(
            "exempt",
            LockGate.describe(locked = false, paywallOpen = false, lockExempt = true, restsOnHome = false),
        )
    }

    @Test
    fun `a locked learner on an exempt route is not also reported as the paywall`() {
        val exempt = LockGate.describe(locked = true, paywallOpen = false, lockExempt = true, restsOnHome = false)
        assertFalse("an exempt route never reads as the paywall", exempt == "paywall")
        assertFalse("and it is not the unlocked state either", exempt == "content")
    }

    @Test
    fun `an unlocked app never redirects and never reports the paywall`() {
        assertFalse(LockGate.redirects(locked = false, paywallOpen = false, lockExempt = false, restsOnHome = false))
        assertEquals(
            "content",
            LockGate.describe(locked = false, paywallOpen = false, lockExempt = false, restsOnHome = false),
        )
    }

    @Test
    fun `a companion install is not locked while the companion answer is pending`() {
        // The device, 2026-12-09: `LingoGate: exempt` and then `LingoGate: paywall` 186 ms later on
        // every launch, on an install whose own paywall said «اشتراک رایگان زریبار روی این دستگاه نصب
        // است». The companion flow starts at `false`; deciding on that half-answer is what locked it.
        assertFalse(
            "a pending companion answer is not a lock — the grant may be about to arrive",
            LockGate.locked(AccessLevel.LOCKED, companionKnown = false),
        )
    }

    @Test
    fun `once the companion answer lands, the lock is the policy's own answer`() {
        assertTrue(
            "no subscription and no trusted companion is locked, exactly as EntitlementPolicy said",
            LockGate.locked(AccessLevel.LOCKED, companionKnown = true),
        )
        assertFalse(LockGate.locked(AccessLevel.PREMIUM, companionKnown = true))
        assertFalse(
            "the subscription answer alone is not a lock either — nothing has been decided",
            LockGate.locked(null, companionKnown = true),
        )
    }

    @Test
    fun `a pending companion answer redirects nobody and is not reported as the paywall`() {
        val locked = LockGate.locked(AccessLevel.LOCKED, companionKnown = false)
        assertFalse(
            "redirecting here is the paywall over a paid-for or granted install",
            LockGate.redirects(locked, paywallOpen = false, lockExempt = false, restsOnHome = false),
        )
        assertEquals(
            "content",
            LockGate.describe(locked, paywallOpen = false, lockExempt = false, restsOnHome = false),
        )
    }

    @Test
    fun `sitting on the paywall itself is reported as the paywall, never as content`() {
        assertFalse(
            "the paywall route is already there, so the gate must not navigate to itself",
            LockGate.redirects(locked = true, paywallOpen = true, lockExempt = false, restsOnHome = false),
        )
        assertEquals(
            "paywall",
            LockGate.describe(locked = true, paywallOpen = true, lockExempt = false, restsOnHome = false),
        )
        assertFalse(
            "a learner who is merely on the paywall was not sent there — the device log could not tell",
            LockGate.describe(locked = true, paywallOpen = true, lockExempt = false, restsOnHome = false)
                .contains("redirected"),
        )
    }
}
