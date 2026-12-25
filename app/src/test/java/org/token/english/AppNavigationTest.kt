package org.token.english

import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.token.english.core.billing.CompanionStatus
import org.token.english.core.billing.TrialAndSubscription
import org.token.english.feature.paywall.PaywallScreen
import org.token.english.feature.paywall.PaywallViewModel
import org.token.english.navigation.AppNavigation
import org.token.english.navigation.Routes

/**
 * The shell's navigation shape on a real `NavHostController` (host JVM, Robolectric):
 * `LockGateTest` pins the gate's decision, and this pins what the decision does to the
 * back stack. Three faults came from the shell itself — Back looping on the paywall, every
 * tab piling on the stack, and the offer showing to a learner who already has access — so
 * each one is checked here against the controller the graph actually uses.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class AppNavigationTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var navController: NavHostController

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun paywallViewModel(
        companion: CompanionStatus = CompanionStatus.ABSENT,
        subscriptionUntil: Long = 0L,
    ) = PaywallViewModel(
        billing = FakeBillingGateway(),
        settingsRepository = FakeSettingsRepository(
            trial = TrialAndSubscription(0L, subscriptionUntil, 0L, 0L, 0L),
        ),
        companionStatus = MutableStateFlow(companion),
        refreshCompanion = { companion == CompanionStatus.TRUSTED },
        refreshEntitlements = {},
        accessTickMillis = 0,
    )

    /** The routes in the shell's graph; the wiring mirrors `AppNavGraph`'s paywall entry. */
    private fun setGraph(
        start: String = Routes.HOME,
        paywallVm: PaywallViewModel = paywallViewModel(),
    ) {
        compose.setContent {
            navController = rememberNavController()
            NavHost(navController, startDestination = start) {
                composable(Routes.HOME) { Text("home") }
                composable(Routes.REVIEW) { Text("review") }
                composable(Routes.VOCABULARY) { Text("vocabulary") }
                composable(Routes.PROGRESS) { Text("progress") }
                composable(Routes.SETTINGS) { Text("settings") }
                composable(Routes.PAYWALL) {
                    PaywallScreen(
                        onClose = { navController.popBackStack() },
                        onLockedExit = { AppNavigation.toHomeRoot(navController) },
                        onLockedSettings = { AppNavigation.toSettingsFromPaywall(navController) },
                        onPurchased = { AppNavigation.toHomeRoot(navController) },
                        vm = paywallVm,
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    /** The destination routes in the stack (the graph entry itself has no route). */
    private fun routes(): List<String> =
        navController.currentBackStack.value.mapNotNull { it.destination.route }

    private fun onMain(block: () -> Unit) = compose.runOnUiThread(block)

    @Test
    fun `four tab taps leave one screen above Home`() {
        setGraph()

        onMain { AppNavigation.openTab(navController, Routes.REVIEW) }
        compose.waitForIdle()
        assertEquals(listOf(Routes.HOME, Routes.REVIEW), routes())

        onMain { AppNavigation.openTab(navController, Routes.VOCABULARY) }
        compose.waitForIdle()
        assertEquals("the previous tab leaves instead of piling up", listOf(Routes.HOME, Routes.VOCABULARY), routes())

        onMain { AppNavigation.openTab(navController, Routes.PROGRESS) }
        compose.waitForIdle()
        assertEquals(listOf(Routes.HOME, Routes.PROGRESS), routes())

        onMain { AppNavigation.openTab(navController, Routes.HOME) }
        compose.waitForIdle()
        assertEquals("Home is the only entry left", listOf(Routes.HOME), routes())
    }

    @Test
    fun `back on a locked paywall leaves it for Home`() {
        setGraph()
        onMain { AppNavigation.openTab(navController, Routes.REVIEW) }
        compose.waitForIdle()

        // The gate redirects from the screen the learner tapped on: that screen leaves,
        // so Back on the paywall cannot land on it and be sent straight back.
        onMain { AppNavigation.redirectToPaywall(navController, Routes.REVIEW) }
        compose.waitForIdle()
        assertEquals("the locked tab is gone from the stack", listOf(Routes.HOME, Routes.PAYWALL), routes())

        // System Back while locked does what ✕ does: Home, not the loop.
        onMain { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertEquals(listOf(Routes.HOME), routes())

        // A redirect from Home itself leaves nothing beneath the paywall, and Back still
        // lands on Home instead of looping or closing the app.
        onMain { AppNavigation.redirectToPaywall(navController, Routes.HOME) }
        compose.waitForIdle()
        assertEquals("nothing sits beneath the paywall", listOf(Routes.PAYWALL), routes())
        onMain { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertEquals("Back exits to Home again", listOf(Routes.HOME), routes())
    }

    @Test
    fun `a known subscriber sees no companion offer on the paywall`() {
        // Access is known and premium before the screen draws: the offer is absent.
        setGraph(
            start = Routes.PAYWALL,
            paywallVm = paywallViewModel(subscriptionUntil = System.currentTimeMillis() + 86_400_000L),
        )

        compose.onNodeWithText("اشتراک شما فعال است", substring = true).assertIsDisplayed()
        compose.onNodeWithText("دریافت زریبار از کافه بازار").assertDoesNotExist()
    }
}
