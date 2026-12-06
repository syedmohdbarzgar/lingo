package org.token.english

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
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
            "the reported screen is the one the redirect is about to show",
            "paywall",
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
    fun `sitting on the paywall itself is reported as the paywall, never as content`() {
        assertFalse(
            "the paywall route is already there, so the gate must not navigate to itself",
            LockGate.redirects(locked = true, paywallOpen = true, lockExempt = false, restsOnHome = false),
        )
        assertEquals(
            "paywall",
            LockGate.describe(locked = true, paywallOpen = true, lockExempt = false, restsOnHome = false),
        )
    }
}
