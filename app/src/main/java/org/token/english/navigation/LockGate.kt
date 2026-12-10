package org.token.english.navigation

/**
 * The shell's one question while the learner has no access: **does this route redirect to the
 * paywall, and what is the learner actually looking at?**
 *
 * It was two expressions inline in [AppNavGraph] until the device check needed the second half:
 * `verify_device.sh` reported "reached MainActivity with no network" for a cleared install whose
 * first screen was the onboarding intro, because MainActivity is the activity behind every screen.
 * The redirect and the sentence a run reports are the same decision, so they are one function here —
 * a run cannot claim Home while the learner is on the paywall.
 *
 * The exempt routes live here for the same reason: "which screens a locked learner may still see"
 * used to be a private set in the navigation graph, where no host-JVM test could reach it. Dropping
 * onboarding from that list would bounce a locked fresh install into the paywall before its own
 * first screen, and nothing would have failed.
 *
 * Pure on purpose: `LockGateTest` pins every case on the host JVM, where a navigation graph cannot
 * run at all (there is no instrumented suite, AGENTS §8).
 */
object LockGate {

    /** The logcat tag the device check reads. */
    const val TAG = "LingoGate"

    /**
     * Routes a locked learner may still reach: the intro that explains the app, the placement that
     * decides where they start, and Settings (so a purchase or a restore is never a dead end).
     */
    val exemptRoutes: Set<String> = setOf(Routes.ONBOARDING, Routes.PLACEMENT, Routes.SETTINGS)

    /** True while the route is unknown (the graph has not resolved one yet) or it is exempt. */
    fun exempts(route: String?): Boolean = route == null || route in exemptRoutes

    /**
     * Whether the app is locked, asked only once both entitlement inputs have answered.
     *
     * The subscription comes from the stored record and arrives first; the companion grant needs a
     * `PackageManager` lookup, so it arrives after — and its flow starts at `false`, which reads as
     * "no companion". Deciding on that half-answer locked every companion install for the window in
     * between and opened the paywall over it: on the Redmi (2026-12-09) the gate logged `exempt` and
     * then `paywall` 186 ms later on every launch of an install whose own paywall said «اشتراک رایگان
     * زریبار روی این دستگاه نصب است», and nothing closed it once the grant did resolve.
     *
     * So a pending companion answer is *not* a lock. It is not the whole fix either: the answer also
     * has to be the *current* one, which is why the graph reads `container.companionStatus` and not
     * the `stateIn(WhileSubscribed)` wrapper it used to — that wrapper starts at `false` and maps only
     * once a collector arrives, so it still said "no companion" after the lookup had answered. Both
     * halves were needed: with only this one, the phone still logged `paywall (redirected)`.
     *
     * The cost is the other way round: a genuinely locked install reaches its paywall a few tens of
     * milliseconds later than it used to, instead of a granted one being asked to buy what it has.
     */
    fun locked(accessLevel: org.token.english.core.billing.AccessLevel?, companionKnown: Boolean): Boolean =
        companionKnown && accessLevel == org.token.english.core.billing.AccessLevel.LOCKED

    /**
     * True when the shell must send this route to the paywall.
     *
     * [restsOnHome] is the one exception: a locked learner who closed the paywall on purpose stays
     * on Home instead of being bounced straight back into it. Every learning route still redirects.
     */
    fun redirects(
        locked: Boolean,
        paywallOpen: Boolean,
        lockExempt: Boolean,
        restsOnHome: Boolean,
    ): Boolean = locked && !paywallOpen && !lockExempt && !restsOnHome

    /**
     * What the learner sees once the gate has run, in words a device run can report: `"paywall"`
     * (on it, or about to be sent there), `"home"` (locked, and the paywall was closed
     * deliberately), `"exempt"` (on a route the gate does not govern — onboarding, placement,
     * Settings) or `"content"` (unlocked, on a route the gate does govern).
     *
     * An exempt route reads `exempt` whether or not the app is locked, and that is the point: on a
     * cleared install the first screen *is* the intro, and naming it `content` made a run say the
     * app was past its gate while the screenshot showed the intro (Redmi, 2026-12-05).
     */
    fun describe(
        locked: Boolean,
        paywallOpen: Boolean,
        lockExempt: Boolean,
        restsOnHome: Boolean,
    ): String = when {
        // `paywall (redirected)` is the gate's own doing; plain `paywall` only says the learner is
        // on that route. The device could not tell the two apart (Redmi, 2026-12-09: `exempt` then
        // `paywall` on every launch, which reads as a redirect and is also exactly what a deliberate
        // visit logs), so the line now names its cause.
        redirects(locked, paywallOpen, lockExempt, restsOnHome) -> "paywall (redirected)"
        paywallOpen -> "paywall"
        locked && restsOnHome -> "home"
        lockExempt -> "exempt"
        locked -> "paywall"
        else -> "content"
    }
}
