package org.token.english.billing

import android.app.Activity
import android.content.Context
import ir.myket.billingclient.IabHelper
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.token.english.BuildConfig
import org.token.english.core.billing.BillingGateway
import org.token.english.core.billing.ProductIds
import org.token.english.core.billing.PurchaseOutcome
import org.token.english.core.billing.STORE_CALL_TIMEOUT_MS
import org.token.english.core.billing.Storefront
import org.token.english.core.billing.SubscriptionMath
import org.token.english.core.billing.SubscriptionPlan
import org.token.english.domain.repository.SettingsRepository
import kotlin.coroutines.resume

/**
 * Myket billing (myket flavor only).
 *
 * Myket officially does NOT support subscription products
 * (myket.ir knowledge base: «مایکت از اشتراک پشتیبانی نمی‌کند»), so the two plans are
 * sold as CONSUMABLE products in the Myket panel:
 *   sub_monthly → 30 days of access, sub_yearly → 365 days.
 *
 * Reinstall/restore (checklist P3): a purchase is deliberately NOT consumed the
 * moment it is bought. While it is owned, [checkSubscription] re-derives expiry
 * from `purchaseTime + period`, which restores entitlement after a reinstall
 * (local DataStore is lost there). Only an **expired** purchase is consumed, and
 * only after a successful new purchase (or by [checkSubscription]) — the old
 * pre-checkout consume deleted the receipt of a running period even when the
 * learner cancelled checkout, losing the days left on a reinstall.
 *
 * SDK facts checked against myket-billing-client 1.19 (javap): IabHelper has no
 * `handleActivityResult` in this version. Checkout runs through the SDK's own
 * ProxyBillingActivity, whose onActivityResult delivers the result through the
 * IABReceiver/ResultReceiver, so the app needs no override in MainActivity.
 *
 * Every store call except checkout itself is bounded by [STORE_CALL_TIMEOUT_MS].
 * Known limit: expiry itself is local (AGENTS.md) — support can re-prove a
 * purchase through the Myket panel.
 */
class PlatformBillingGateway(
    context: Context,
    private val settings: SettingsRepository,
) : BillingGateway {

    override val storefront = Storefront.MYKET

    private val appContext = context.applicationContext
    private var helper: IabHelper? = null
    private var setupDone = false
    private var priceById: Map<String, String> = emptyMap()

    private fun ensureHelper(): IabHelper = helper ?: IabHelper(appContext, BuildConfig.MYKET_PUBLIC_KEY).also {
        helper = it
    }

    override suspend fun initialize(): Boolean {
        if (setupDone) return true
        val h = ensureHelper()
        return withTimeoutOrNull(STORE_CALL_TIMEOUT_MS) {
            suspendCancellableCoroutine { cont ->
                h.startSetup { result ->
                    setupDone = result.isSuccess
                    if (cont.isActive) cont.resume(result.isSuccess)
                }
            }
        } ?: false
    }

    override suspend fun fetchPlans(): List<SubscriptionPlan> {
        if (!setupDone) initialize()
        val h = helper ?: return defaultPlans(emptyMap())
        val prices = withTimeoutOrNull(STORE_CALL_TIMEOUT_MS) {
            suspendCancellableCoroutine<Map<String, String>> { cont ->
                h.queryInventoryAsync(true, listOf(ProductIds.MONTHLY, ProductIds.YEARLY)) { _, inventory ->
                    val result = buildMap {
                        listOf(ProductIds.MONTHLY, ProductIds.YEARLY).forEach { id ->
                            inventory?.getSkuDetails(id)?.let { put(id, it.price) }
                        }
                    }
                    if (cont.isActive) cont.resume(result)
                }
            }
        } ?: throw IllegalStateException("فروشگاه به موقع پاسخ نداد")
        priceById = prices
        return defaultPlans(prices)
    }

    private fun defaultPlans(prices: Map<String, String>): List<SubscriptionPlan> =
        listOf(ProductIds.MONTHLY, ProductIds.YEARLY).mapNotNull { id ->
            ProductIds.planFor(id, prices[id].orEmpty())
        }

    override suspend fun purchase(activity: Activity, plan: SubscriptionPlan): PurchaseOutcome {
        if (!setupDone) initialize()
        val h = helper ?: return PurchaseOutcome.Failure("billing unavailable")
        val outcome = suspendCancellableCoroutine<PurchaseOutcome> { cont ->
            h.launchPurchaseFlow(activity, plan.productId, { result, purchase ->
                when {
                    result.isFailure || purchase == null -> {
                        if (result.response == IabHelper.BILLING_RESPONSE_RESULT_USER_CANCELED) {
                            cont.resume(PurchaseOutcome.Cancelled)
                        } else {
                            cont.resume(PurchaseOutcome.Failure(result.message))
                        }
                    }

                    else -> cont.resume(PurchaseOutcome.Success)
                }
            }, "")
        }
        if (outcome == PurchaseOutcome.Success) {
            extendExpiry(plan)
            // Deliberately NOT consumed here when its period is still running: the
            // owned purchase is the only reinstall-proof receipt (see class docs).
            // Only an expired receipt is freed, and only after a successful buy.
            consumeExpiredPurchases(h)
        }
        return outcome
    }

    /** Owned plan purchases, or null when the store did not answer in time. */
    private suspend fun ownedPurchases(h: IabHelper): List<ir.myket.billingclient.util.Purchase>? =
        withTimeoutOrNull(STORE_CALL_TIMEOUT_MS) {
            suspendCancellableCoroutine<List<ir.myket.billingclient.util.Purchase>> { cont ->
                h.queryInventoryAsync(false, null) { _, inventory ->
                    if (cont.isActive) {
                        cont.resume(
                            listOf(ProductIds.MONTHLY, ProductIds.YEARLY).mapNotNull { id ->
                                inventory?.getPurchase(id)
                            },
                        )
                    }
                }
            }
        }

    /** Consumes one purchase (best effort, bounded like every other store call). */
    private suspend fun consume(h: IabHelper, purchase: ir.myket.billingclient.util.Purchase) {
        withTimeoutOrNull(STORE_CALL_TIMEOUT_MS) {
            suspendCancellableCoroutine<Unit> { cont ->
                h.consumeAsync(purchase) { _, _ -> if (cont.isActive) cont.resume(Unit) }
            }
        }
    }

    /** Consumes owned purchases whose flat period has already ended. */
    private suspend fun consumeExpiredPurchases(h: IabHelper) {
        val owned = ownedPurchases(h) ?: return
        val now = System.currentTimeMillis()
        owned.forEach { purchase ->
            val restored = SubscriptionMath.flatPeriodExpiry(
                purchaseTimeMs = purchase.purchaseTime,
                monthly = SubscriptionMath.isMonthly(purchase.sku),
            )
            if (restored <= now) consume(h, purchase)
        }
    }

    private suspend fun extendExpiry(plan: SubscriptionPlan) {
        val now = System.currentTimeMillis()
        val current = settings.observeTrialAndSubscription().first().subscriptionUntil
        // A fresh buy after expiry starts from now, so paid days are never lost
        // and time is never double-counted (the shared rule, not a local copy).
        val base = maxOf(current, now)
        settings.setSubscriptionUntil(base + SubscriptionMath.periodMillis(plan.monthly))
    }

    override suspend fun checkSubscription(): Boolean = syncEntitlement() > System.currentTimeMillis()

    /**
     * Reconciles the local expiry with the store's owned purchases:
     * restores lost state after a reinstall (purchaseTime + period) and consumes
     * purchases whose period already ended. A unreachable store keeps the local
     * value untouched.
     */
    private suspend fun syncEntitlement(): Long {
        val local = subscriptionUntil()
        if (!setupDone && !initialize()) return local
        val h = helper ?: return local
        val now = System.currentTimeMillis()
        // A store that does not answer keeps the local value untouched (P3).
        val owned = ownedPurchases(h) ?: return local
        var best = local
        owned.forEach { purchase ->
            // Reinstall proof: with local DataStore gone, the owned purchase's time
            // plus its flat period is the only evidence of paid access left.
            val restored = SubscriptionMath.flatPeriodExpiry(
                purchaseTimeMs = purchase.purchaseTime,
                monthly = SubscriptionMath.isMonthly(purchase.sku),
            )
            if (restored > best) best = restored
            // Period over: free the slot so the plan can be bought again.
            if (restored <= now) consume(h, purchase)
        }
        if (best != local) settings.setSubscriptionUntil(best)
        return best
    }

    override suspend fun subscriptionUntil(): Long =
        settings.observeTrialAndSubscription().first().subscriptionUntil
}
