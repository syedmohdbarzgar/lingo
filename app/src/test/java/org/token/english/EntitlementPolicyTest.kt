package org.token.english

import org.junit.Assert.assertEquals
import org.junit.Test
import org.token.english.core.billing.AccessLevel
import org.token.english.core.billing.AccessReason
import org.token.english.core.billing.EntitlementPolicy

/**
 * The entitlement rule: only the trusted Zaribar companion grants PREMIUM (no ads);
 * every other install is LOCKED (free tier with ads).
 */
class EntitlementPolicyTest {

    @Test
    fun `a fresh install with no companion is locked`() {
        val entitlement = EntitlementPolicy.entitlement(companionAppInstalled = false)
        assertEquals(AccessLevel.LOCKED, entitlement.level)
        assertEquals(AccessReason.NONE, entitlement.reason)
    }

    @Test
    fun `an installed companion turns ads off`() {
        val entitlement = EntitlementPolicy.entitlement(companionAppInstalled = true)
        assertEquals(AccessLevel.PREMIUM, entitlement.level)
        assertEquals(AccessReason.COMPANION_APP, entitlement.reason)
    }

    @Test
    fun `removing the companion app brings the ads back`() {
        assertEquals(AccessLevel.PREMIUM, EntitlementPolicy.level(companionAppInstalled = true))
        assertEquals(AccessLevel.LOCKED, EntitlementPolicy.level(companionAppInstalled = false))
    }

    @Test
    fun `the default is the free tier with ads`() {
        assertEquals(AccessLevel.LOCKED, EntitlementPolicy.level())
    }
}
