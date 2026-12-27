package org.token.english.core.billing

import kotlinx.coroutines.flow.Flow

/**
 * What the learner may access right now: PREMIUM means no ads (the Zaribar
 * companion grant), LOCKED means the free tier with ads.
 */
enum class AccessLevel { PREMIUM, LOCKED }

/** *Why* the ad-free level is held — the companion app is the only route today. */
enum class AccessReason { COMPANION_APP, NONE }

/** Access level plus the reason it is held, so no surface has to guess. */
data class Entitlement(
    val level: AccessLevel,
    val reason: AccessReason,
)

/**
 * Pure entitlement rules — unit tested, no Android types.
 *
 * Only the trusted companion install grants PREMIUM (no ads); every other
 * install is LOCKED and shows ads.
 */
object EntitlementPolicy {
    fun entitlement(companionAppInstalled: Boolean = false): Entitlement = when {
        companionAppInstalled -> Entitlement(AccessLevel.PREMIUM, AccessReason.COMPANION_APP)
        else -> Entitlement(AccessLevel.LOCKED, AccessReason.NONE)
    }

    fun level(companionAppInstalled: Boolean = false): AccessLevel =
        entitlement(companionAppInstalled).level
}

/**
 * What the companion lookup found (checklist N-3). TRUSTED is the only state
 * that earns the ad-free grant; UNTRUSTED is a real device state — Zaribar is
 * installed under a key we do not recognize — and the learner needs the store
 * page to *update* it, never an "install it" message and never the grant.
 */
enum class CompanionStatus { ABSENT, UNTRUSTED, TRUSTED }

/**
 * Whether the *free* route may be advertised (the companion install that removes
 * ads). Pure and unit tested, so the rule cannot drift from the signal that
 * decides it: a device that already holds the grant is never offered a download,
 * and an UNTRUSTED install is still offered as an update.
 */
object CompanionOffer {
    fun isOffered(
        companionStatus: CompanionStatus,
        access: AccessLevel,
        reason: AccessReason = AccessReason.NONE,
        storeLinkAllowed: Boolean = true,
    ): Boolean = storeLinkAllowed &&
        companionStatus != CompanionStatus.TRUSTED &&
        reason != AccessReason.COMPANION_APP &&
        access != AccessLevel.PREMIUM
}

/** Reads/writes the persisted companion/subscription fields (DataStore-backed). */
interface SubscriptionStore {
    fun observeTrialAndSubscription(): Flow<TrialAndSubscription>

    suspend fun setSubscriptionUntil(epochMillis: Long)
}

/**
 * The persisted legacy record. The `trial*` and `subscriptionUntil` fields are
 * kept so an existing install's file is read as-is; nothing grants access from them.
 */
data class TrialAndSubscription(
    val trialStartedAt: Long,
    val subscriptionUntil: Long,
    val trialConsumedMs: Long,
    val trialLastWallMs: Long,
    val trialLastElapsedMs: Long,
)
