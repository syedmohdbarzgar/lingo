package org.token.english.feature.paywall

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import org.token.english.R
import org.token.english.core.common.persianMeasure
import org.token.english.core.billing.AccessLevel
import org.token.english.core.billing.AccessReason
import org.token.english.core.billing.CompanionApp
import org.token.english.core.billing.CompanionOffer
import org.token.english.core.billing.CompanionStatus
import org.token.english.core.billing.Storefront
import org.token.english.core.billing.SubscriptionPlan
import org.token.english.core.designsystem.AppSpacing
import org.token.english.core.designsystem.LocalAppExtendedColors
import org.token.english.core.designsystem.component.AppCard
import org.token.english.core.designsystem.component.EnglishText
import org.token.english.core.designsystem.component.PrimaryButton
import org.token.english.core.designsystem.component.SecondaryButton
import org.token.english.core.designsystem.component.SectionHeader
import org.token.english.di.paywallViewModelFactory

/**
 * Subscription paywall: monthly/yearly plans, sold through the
 * hosting marketplace's own billing (bazaar / myket / googlePlay flavor).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaywallScreen(
    onClose: () -> Unit,
    onLockedExit: () -> Unit,
    /** Locked state: the "تنظیمات" button — a deliberate trip to settings, not a dismissal. */
    onLockedSettings: () -> Unit,
    onPurchased: () -> Unit,
    /**
     * Screen-level seam (checklist v15 B-6): the smoke tests inject a ViewModel
     * built from fakes; production omits this and gets the container-wired one.
     */
    vm: PaywallViewModel = viewModel(factory = paywallViewModelFactory()),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    val context = LocalContext.current
    // A recreated Activity cannot receive the store's answer for a checkout that started in
    // the old one; unlock the button instead of leaving it spinning (docs/debt.md).
    LaunchedEffect(activity) { vm.onHostActivityChanged() }
    // Until the stored record and the companion lookup have answered, the state's
    // defaults (LOCKED / ABSENT) are not facts: the offer and the close action wait.
    val locked = state.accessKnown && state.access == AccessLevel.LOCKED

    // Purchase/restore succeeded → hand back to the app.
    LaunchedEffect(state.purchased) {
        if (state.purchased) {
            vm.consumePurchased()
            onPurchased()
        }
    }

    // The companion app was installed (or the subscription was restored) while the paywall
    // was open — the gate is open now, so the paywall closes itself instead of asking the
    // learner to press ✕ after they return from the store.
    var wasLocked by remember { mutableStateOf(false) }
    LaunchedEffect(state.accessKnown, state.access) {
        if (!state.accessKnown) return@LaunchedEffect
        if (state.access == AccessLevel.LOCKED) {
            wasLocked = true
        } else if (wasLocked) {
            onClose()
        }
    }

    // System Back while locked does what ✕ does: a locked paywall is not dismissed onto a
    // screen the gate would redirect again.
    BackHandler(enabled = locked) { onLockedExit() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("اشتراک") },
                navigationIcon = {
                    IconButton(onClick = { if (locked) onLockedExit() else onClose() }) {
                        Icon(Icons.Outlined.Close, contentDescription = "بستن")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
        ) {
            Hero(state)

            // The free route first: a learner who does not want to pay should not have to
            // scroll past the price to find it. Hidden until the access record is known, so
            // a subscriber or a granted install never sees the offer flash for a frame.
            if (state.accessKnown && CompanionOffer.isOffered(
                    state.companionStatus,
                    state.access,
                    state.accessReason,
                    storeLinkAllowed = org.token.english.BuildConfig.EXTERNAL_COMPANION_OFFER,
                )
            ) {
                FreeAccessOffer(
                    untrusted = state.companionStatus == CompanionStatus.UNTRUSTED,
                    onDownload = { CompanionApp.openDownloadPage(context) },
                )
            }

            when {
                state.isLoading -> LoadingBlock()

                // Free access from the companion app (org.token.zaribar): selling a
                // subscription here would be dishonest, so the plans are replaced by
                // the free state plus the Bazaar link that keeps the grant alive.
                state.accessReason == AccessReason.COMPANION_APP -> CompanionFreeBlock(
                    onClose = { if (locked) onLockedExit() else onClose() },
                )

                state.plans.isNotEmpty() -> {
                    state.plans.forEach { plan ->
                        PlanCard(
                            plan = plan,
                            selected = plan.productId == state.selectedPlanId,
                            onClick = { vm.selectPlan(plan.productId) },
                        )
                    }

                    state.errorMessage?.let { ErrorText(it) }

                    PrimaryButton(
                        // Myket sells fixed-length access, not a recurring
                        // subscription, so "بخرید اشتراک" would be the wrong promise.
                        text = if (state.storefront == Storefront.MYKET) "خرید دسترسی" else "خرید اشتراک",
                        onClick = { activity?.let { vm.purchase(it) } },
                        loading = state.isPurchasing,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    SecondaryButton(
                        text = "بازیابی خرید قبلی",
                        onClick = vm::restore,
                        enabled = !state.isPurchasing,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                locked -> {
                    // No plans yet and nothing is active: explain + offer retry and a
                    // way out (settings) instead of a dead end.
                    state.errorMessage?.let { ErrorText(it) }
                    PrimaryButton(
                        text = "تلاش مجدد",
                        onClick = vm::retry,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    SecondaryButton(
                        text = "تنظیمات",
                        onClick = onLockedSettings,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                else -> {
                    state.errorMessage?.let { ErrorText(it) }
                    PrimaryButton(
                        text = "تلاش مجدد",
                        onClick = vm::retry,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            Benefits()

            Text(
                text = paymentFootnote(state),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            // A clear way out besides the small ✕ in the top bar (design audit, item 10).
            // The free-grant card already brings its own «بستن» button, so it is skipped there.
            if (state.plans.isNotEmpty() || locked) {
                SecondaryButton(
                    text = "بازگشت به برنامه",
                    onClick = { if (locked) onLockedExit() else onClose() },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.height(AppSpacing.sm))
        }
    }
}

/**
 * The small print under the plans has to match the marketplace's own rules
 * (AGENTS.md §4a). Myket has **no subscription products**: a purchase is a
 * fixed-length consumable (30/365 days of local access), with no auto-renewal
 * to announce and nothing to cancel — so it must not parrot the subscription
 * wording used for Bazaar and Google Play.
 */
private fun paymentFootnote(state: PaywallUiState): String =
    if (state.storefront == Storefront.MYKET) {
        "پرداخت از طریق ${state.storeName} انجام می‌شود. مایکت اشتراک تمدیدخودکار ندارد؛ " +
            "هر خرید یک دورهٔ کامل را فعال می‌کند (ماهانه ${persianMeasure(30, "روز")}، " +
            "سالانه ${persianMeasure(365, "روز")}) و پس از پایان " +
            "دوره می‌توانید دوباره خرید کنید."
    } else {
        "پرداخت از طریق ${state.storeName} انجام می‌شود. اشتراک تمدید خودکار دارد و هر زمان قابل لغو است."
    }

@Composable
private fun Hero(state: PaywallUiState) {
    val extended = LocalAppExtendedColors.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = extended.artworkVeil),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Box(Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(R.drawable.premium_gift_banner),
                // Decorative: the headline underneath states the same promise, so a
                // screen reader has nothing to gain from describing the artwork.
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
            // A light veil rather than a dark scrim. It used to be 62% near-white,
            // which hid the artwork almost completely and wasted the hero's space
            // (design audit, item 10); at 32% the pastel and the crown/gift shapes
            // show through while the dark ink still sits on a readable field.
            Box(
                Modifier
                    .matchParentSize()
                    .background(extended.artworkVeil.copy(alpha = 0.32f)),
            )
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(AppSpacing.lg),
            ) {
                Icon(
                    imageVector = Icons.Outlined.WorkspacePremium,
                    contentDescription = null,
                    modifier = Modifier.size(56.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "دسترسی کامل به همه درس‌ها",
                    style = MaterialTheme.typography.headlineSmall,
                    color = extended.onArtwork,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = when {
                        state.accessReason == AccessReason.COMPANION_APP ->
                            "اشتراک شما رایگان است: برنامهٔ «زریبار» روی این دستگاه نصب است."

                        else -> when (state.access) {
                            org.token.english.core.billing.AccessLevel.PREMIUM ->
                                "اشتراک شما فعال است. ممنونیم!"

                            org.token.english.core.billing.AccessLevel.LOCKED ->
                                "برای ادامه یادگیری، اشتراک فعال کنید. برای اعضا: خرید یا «بازیابی خرید قبلی» از همین صفحه انجام می‌شود."
                        }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = extended.onArtworkMuted,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/**
 * The free route, offered only where it can actually be taken: the learner does not
 * have the companion, so the Bazaar link is exactly what turns the paid tier free.
 */
@Composable
private fun FreeAccessOffer(untrusted: Boolean, onDownload: () -> Unit) {
    AppCard(
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
            // Installed-but-untrusted (N-3) is an update, not an install.
            SectionHeader(if (untrusted) "به‌روزرسانی «زریبار»" else "راه رایگان: «زریبار»")
            Text(
                text = if (untrusted) {
                    "«زریبار» روی این دستگاه نصب است، اما نسخه‌اش با کلیدی امضا شده که " +
                        "تأیید نمی‌شود. آن را از کافه بازار به‌روزرسانی کنید تا اشتراک رایگان " +
                        "فعال شود."
                } else {
                    "اگر برنامهٔ «زریبار» را از کافه بازار نصب کنید، اشتراک این برنامه روی همین " +
                        "دستگاه رایگان می‌شود — بدون هیچ پرداختی."
                },
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = "این دسترسی رایگان تا وقتی «زریبار» نصب بماند ادامه دارد.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SecondaryButton(
                text = if (untrusted) {
                    "به‌روزرسانی زریبار از کافه بازار"
                } else {
                    "دریافت زریبار از کافه بازار"
                },
                onClick = onDownload,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * Free state granted by the companion app: no purchase, and no store link either —
 * the companion is already installed on this device, so a download button here
 * would only offer what the learner already has. Removing it ends the free access.
 */
@Composable
private fun CompanionFreeBlock(onClose: () -> Unit) {
    AppCard(
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
            SectionHeader("اشتراک رایگان زریبار")
            Text(
                text = "برنامهٔ «زریبار» روی این دستگاه نصب است، بنابراین نیازی به خرید اشتراک نیست و همهٔ درس‌ها باز است.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = "اگر «زریبار» را حذف کنید، این دسترسی رایگان پایان می‌یابد. با نصب دوباره از کافه بازار باز می‌گردد.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SecondaryButton(
                text = "بستن",
                onClick = onClose,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun LoadingBlock() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(AppSpacing.lg),
        horizontalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator()
    }
}

@Composable
private fun PlanCard(
    plan: SubscriptionPlan,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val borderColor =
        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(width = if (selected) 2.dp else 1.dp, color = borderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.padding(AppSpacing.md)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                Text(
                    text = plan.titleFa,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                )
                Text(
                    text = plan.periodFa,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            ) {
                if (plan.priceText.isNotEmpty()) {
                    EnglishText(
                        text = plan.priceText,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Icon(
                    imageVector = Icons.Outlined.CheckCircle,
                    contentDescription = null,
                    tint = if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
        }
    }
}

@Composable
private fun Benefits() {
    AppCard(Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.compact),
        ) {
            SectionHeader("با اشتراک چه می‌گیرید")
            listOf(
                "همه درس‌های A1 تا C2 بدون محدودیت",
                "مرور هوشمند واژگان با فاصله‌گذاری منظم",
                "آمار پیشرفت و مسیر یادگیری شخصی‌سازی‌شده",
                "به‌روزرسانی محتوای جدید، بدون پرداخت اضافه",
            ).forEach { benefit ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = benefit,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun ErrorText(message: String) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(AppSpacing.compact),
        )
    }
}
