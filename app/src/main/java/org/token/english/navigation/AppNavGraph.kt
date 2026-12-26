package org.token.english.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.NavBackStackEntry
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.navArgument
import org.token.english.EnglishApp
import org.token.english.core.designsystem.AppMotion
import org.token.english.feature.conversation.ConversationPracticeScreen
import org.token.english.feature.home.HomeScreen
import org.token.english.feature.lesson.LessonScreen
import org.token.english.feature.onboarding.OnboardingScreen
import org.token.english.feature.onboarding.PlacementScreen
import org.token.english.feature.paywall.PaywallScreen
import org.token.english.feature.progress.ProgressScreen
import org.token.english.feature.review.ReviewScreen
import org.token.english.feature.settings.KittenVoiceScreen
import org.token.english.feature.settings.SettingsScreen
import org.token.english.feature.settings.SoundScreen
import org.token.english.feature.vocabulary.VocabularyDetailScreen
import org.token.english.feature.vocabulary.VocabularyScreen

/**
 * The moves this app makes, and what each one looks like.
 *
 * - **Forward / back** (a tab → its detail, a lesson → Home): the screen being left
 *   slides a little in the direction of travel and the one arriving comes in from
 *   the opposite edge, so "I went deeper" and "I came back" read differently.
 * - **Sibling** (Home → Review → Vocabulary → Progress): a **cross-fade only**. The
 *   four bottom-bar tabs sit at the same level, so sliding them sideways was the
 *   app telling the learner they had gone somewhere deeper. It also animated two
 *   full screens horizontally for a move that has no depth — the heaviest of all the
 *   route changes, spent on the most frequent one.
 *
 * The slide offsets are fractions of the width, and the root layout is RTL: forward
 * arrives from the left, which is where a Persian reader's eye starts. The full
 * distance is never used — a fifth of the screen keeps the bottom bar steady and
 * stops the motion from feeling like a page-turn.
 */
private val TAB_ROUTES = setOf(Routes.HOME, Routes.REVIEW, Routes.VOCABULARY, Routes.PROGRESS)

/**
 * True when both ends of a route change are bottom-bar tabs — the one case with no
 * depth, so it fades instead of sliding. Pure and route-string based, so the rule is
 * testable without a `NavController` (see `AppMotionTest`).
 */
internal fun isSiblingMove(from: String?, to: String?): Boolean =
    from != null && to != null && from in TAB_ROUTES && to in TAB_ROUTES

private fun forwardEnter(): EnterTransition =
    slideInHorizontally(tween(AppMotion.SCREEN_MS)) { -it / 5 } +
        fadeIn(tween(AppMotion.SCREEN_MS / 2))

private fun forwardExit(): ExitTransition =
    slideOutHorizontally(tween(AppMotion.SCREEN_MS)) { it / 12 } +
        fadeOut(tween(AppMotion.SCREEN_MS / 2))

private fun backEnter(): EnterTransition =
    slideInHorizontally(tween(AppMotion.SCREEN_MS)) { it / 5 } +
        fadeIn(tween(AppMotion.SCREEN_MS / 2))

private fun backExit(): ExitTransition =
    slideOutHorizontally(tween(AppMotion.SCREEN_MS)) { -it / 12 } +
        fadeOut(tween(AppMotion.SCREEN_MS / 2))

/** A sibling swap: no direction to show, so only opacity changes. */
private fun siblingEnter(): EnterTransition = fadeIn(tween(AppMotion.SCREEN_MS / 2))

private fun siblingExit(): ExitTransition = fadeOut(tween(AppMotion.SCREEN_MS / 2))

/** The route a back-stack entry belongs to (its pattern, so `lesson/7` reads as `lesson/{lessonId}`). */
private fun NavBackStackEntry.routeOrPattern(): String? = destination.route

object Routes {
    const val ONBOARDING = "onboarding"
    const val PLACEMENT = "placement"
    const val HOME = "home"
    /** `focusItemId` turns the lesson into a focused practice block (checklist B-1). */
    const val LESSON = "lesson/{lessonId}?focusItemId={focusItemId}"
    const val REVIEW = "review"
    const val VOCABULARY = "vocabulary"
    /** A lesson's dialogue; `lessonId` focuses one lesson, absent means the current one. */
    const val CONVERSATION = "conversation?lessonId={lessonId}"
    const val VOCABULARY_DETAIL = "vocabulary/{vocabId}"
    const val PROGRESS = "progress"
    const val SETTINGS = "settings"
    /** Sound and speech settings (design audit, item 7): one level below Settings. */
    const val SOUND = "sound"
    /** The Kitten voice's download screen (the model is served by the datacenter, not shipped). */
    const val KITTEN_VOICE = "kitten-voice"
    const val PAYWALL = "paywall"

    fun lesson(lessonId: String) = "lesson/$lessonId"

    fun focusLesson(lessonId: String, itemId: String) =
        "lesson/$lessonId?focusItemId=$itemId"
    fun vocabularyDetail(vocabId: String) = "vocabulary/$vocabId"

    fun conversation(lessonId: String?) =
        if (lessonId.isNullOrBlank()) "conversation" else "conversation?lessonId=$lessonId"
}

private data class Tab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
)

private val tabs = listOf(
    Tab(Routes.HOME, "خانه", Icons.Filled.Home, Icons.Outlined.Home),
    Tab(Routes.REVIEW, "مرور", Icons.Filled.Replay, Icons.Outlined.Replay),
    Tab(
        Routes.VOCABULARY,
        "واژگان",
        Icons.AutoMirrored.Filled.MenuBook,
        Icons.AutoMirrored.Outlined.MenuBook,
    ),
    Tab(Routes.PROGRESS, "پیشرفت", Icons.Filled.BarChart, Icons.Outlined.BarChart),
)

@Composable
fun AppNavGraph(startDestination: String) {
    val navController: NavHostController = androidx.navigation.compose.rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    // Subscription gating: with no active subscription (and no companion grant)
    // every learning screen redirects to the paywall; settings stay open so the
    // learner can always manage the app.
    val app = LocalContext.current.applicationContext as EnglishApp
    val access by remember { app.container.settingsRepository.observeTrialAndSubscription() }
        .collectAsStateWithLifecycle(initialValue = null)
    // Free-access companion (org.token.zaribar): while it is installed the app is
    // unlocked without a purchase, so gating must consider it too.
    //
    // The status is read here, not `container.companionInstalled`: that one is a
    // `stateIn(WhileSubscribed)` wrapper whose value starts `false` and whose mapper only runs once a
    // collector arrives, so on the first frame of a launch it says "no companion" even after the
    // lookup has answered — which is the redirect the device kept showing (`paywall (redirected)` at
    // 166 ms, then the paywall's own «اشتراک رایگان زریبار» block). The raw status has no such lag.
    val companionStatus by remember { app.container.companionStatus }
        .collectAsStateWithLifecycle(initialValue = org.token.english.core.billing.CompanionStatus.ABSENT)
    val companionInstalled = companionStatus == org.token.english.core.billing.CompanionStatus.TRUSTED
    // Entitlement depends on wall-clock time, but the flow only emits when the
    // stored values change — tick `now` so a subscription that lapses mid-session
    // locks the app without waiting for a restart.
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(60_000L)
            nowMillis = System.currentTimeMillis()
        }
    }
    val accessLevel = access?.let {
        org.token.english.core.billing.EntitlementPolicy.level(
            now = nowMillis,
            subscriptionUntil = it.subscriptionUntil,
            companionAppInstalled = companionInstalled,
        )
    }
    // Not before the companion lookup has answered: its flow starts at `false`, and treating that as
    // "no companion" opened the paywall over a granted install on every launch (`LockGate.locked`).
    val companionKnown by remember { app.container.companionResolved }
        .collectAsStateWithLifecycle(initialValue = false)
    val locked = LockGate.locked(accessLevel, companionKnown)
    val paywallOpen = currentRoute == Routes.PAYWALL
    val lockExempt = LockGate.exempts(currentRoute)
    // A locked learner who deliberately closed the paywall rests on Home instead
    // of being bounced straight back into it. The app-start redirect still fires
    // (the flag starts false and dies with the process), and only Home is quieted
    // by it — every learning route still redirects, so the gate stays honest.
    // Before this, "خروج" rooted Settings on the stack (popUpTo(0)) and the next
    // back gesture closed the app instead of reaching Home.
    var paywallDismissed by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(locked, currentRoute, paywallDismissed) {
        val restsOnHome = paywallDismissed && currentRoute == Routes.HOME
        // The redirect and the line `verify_device.sh` reports are one decision (`LockGate`), so a
        // device run cannot say "MainActivity reached" while the learner is on the paywall.
        android.util.Log.i(
            LockGate.TAG,
            LockGate.describe(locked, paywallOpen, lockExempt, restsOnHome),
        )
        if (LockGate.redirects(locked, paywallOpen, lockExempt, restsOnHome)) {
            // The locked screen leaves the stack: a paywall sitting on top of it was a
            // loop, because Back closed the paywall onto the screen the gate then
            // redirected again.
            AppNavigation.redirectToPaywall(navController, currentRoute)
        }
    }

    // The shell's moves with the lock check built in: a locked tap goes straight to the
    // paywall, before the screen it asked for loads and fades in.
    val shell = ShellNavigation(navController, locked)

    Scaffold(
        // The shell only reserves space for the bottom bar; each screen's own
        // Scaffold consumes the system insets (its TopAppBar pads the status bar).
        // Leaving the default insets here double-counts the status bar and leaves
        // an unusual gap above every toolbar.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            val showBottomBar = tabs.any { it.route == currentRoute }
            if (showBottomBar) {
                NavigationBar {
                    tabs.forEach { tab ->
                        val selected = tab.route == currentRoute
                        NavigationBarItem(
                            selected = selected,
                            onClick = { shell.openTab(tab.route) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.label,
                                )
                            },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.padding(padding),
            // Declared once for the whole graph. They used to be repeated on all ten
            // destinations, which is how the four tabs ended up sliding like pushes:
            // a per-route default cannot see *both* ends of a move.
            enterTransition = {
                if (isSiblingMove(initialState.routeOrPattern(), targetState.routeOrPattern())) {
                    siblingEnter()
                } else {
                    forwardEnter()
                }
            },
            exitTransition = {
                if (isSiblingMove(initialState.routeOrPattern(), targetState.routeOrPattern())) {
                    siblingExit()
                } else {
                    forwardExit()
                }
            },
            popEnterTransition = {
                if (isSiblingMove(initialState.routeOrPattern(), targetState.routeOrPattern())) {
                    siblingEnter()
                } else {
                    backEnter()
                }
            },
            popExitTransition = {
                if (isSiblingMove(initialState.routeOrPattern(), targetState.routeOrPattern())) {
                    siblingExit()
                } else {
                    backExit()
                }
            },
        ) {
            onboarding(navController)
            placement(navController)
            // The dismissal flag lives in AppNavGraph's scope (the gate reads it);
            // the route extension only receives the setter it needs.
            paywall(navController) { paywallDismissed = true }
            home(navController, shell)
            lesson(navController)
            review(navController, shell)
            vocabulary(navController)
            conversation(navController)
            progress(navController, shell)
            settings(navController)
        }
    }
}

/** Routes reachable even when the subscription is locked: [`LockGate.exemptRoutes`]. */

private fun NavGraphBuilder.paywall(
    navController: NavHostController,
    onDismissLocked: () -> Unit,
) {
    composable(Routes.PAYWALL) {
        PaywallScreen(
            // If nothing is beneath the paywall (it was the only entry), close to Home
            // instead of popping the last screen and leaving a blank window.
            onClose = {
                if (!navController.popBackStack()) AppNavigation.toHomeRoot(navController)
            },
            onLockedExit = {
                // Closing the paywall while locked lands on Home — never on
                // Settings as the root, whose back gesture then killed the app.
                onDismissLocked()
                AppNavigation.toHomeRoot(navController)
            },
            onLockedSettings = {
                // A deliberate trip to settings (restore purchases, account);
                // back from there returns to Home, not out of the app.
                onDismissLocked()
                AppNavigation.toSettingsFromPaywall(navController)
            },
            onPurchased = { AppNavigation.toHomeRoot(navController) },
        )
    }
}

private fun NavGraphBuilder.onboarding(navController: NavHostController) {
    composable(Routes.ONBOARDING) {
        OnboardingScreen(
            onPlacement = { navController.navigate(Routes.PLACEMENT) },
            onSkip = {
                navController.navigate(Routes.HOME) {
                    popUpTo(Routes.ONBOARDING) { inclusive = true }
                }
            },
        )
    }
}

private fun NavGraphBuilder.placement(navController: NavHostController) {
    composable(Routes.PLACEMENT) {
        PlacementScreen(
            onFinished = {
                navController.navigate(Routes.HOME) {
                    popUpTo(0) { inclusive = true }
                }
            },
            onBack = { navController.popBackStack() },
        )
    }
}

private fun NavGraphBuilder.home(navController: NavHostController, shell: ShellNavigation) {
    composable(Routes.HOME) {
        HomeScreen(
            onOpenLesson = { shell.push(Routes.lesson(it)) },
            // Settings is exempt from the gate, so it is reachable while locked.
            onOpenSettings = { AppNavigation.push(navController, Routes.SETTINGS) },
            onOpenReview = { shell.openTab(Routes.REVIEW) },
            onOpenPaywall = { AppNavigation.push(navController, Routes.PAYWALL) },
            onOpenConversation = { lessonId ->
                shell.push(Routes.conversation(lessonId))
            },
            onOpenFocus = { lessonId, itemId ->
                shell.push(Routes.focusLesson(lessonId, itemId))
            },
        )
    }
}

private fun NavGraphBuilder.lesson(navController: NavHostController) {
    composable(
        route = Routes.LESSON,
        arguments = listOf(
            navArgument("lessonId") { type = NavType.StringType },
            navArgument("focusItemId") {
                type = NavType.StringType
                nullable = true
                defaultValue = null
            },
        ),
    ) { entry ->
        val lessonId = entry.arguments?.getString("lessonId").orEmpty()
        LessonScreen(
            lessonId = lessonId,
            onExit = { navController.popBackStack() },
            focusItemId = entry.arguments?.getString("focusItemId"),
        )
    }
}

private fun NavGraphBuilder.review(navController: NavHostController, shell: ShellNavigation) {
    composable(Routes.REVIEW) {
        ReviewScreen(
            onBrowseVocabulary = { shell.openTab(Routes.VOCABULARY) },
            onGoHome = { AppNavigation.backToHome(navController) },
            onOpenSettings = { AppNavigation.push(navController, Routes.SETTINGS) },
            // A due node opens the focused drill of its own exercises — the same
            // destination Home's weak-spot card uses.
            onOpenFocus = { lessonId, itemId ->
                shell.push(Routes.focusLesson(lessonId, itemId))
            },
        )
    }
}

private fun NavGraphBuilder.vocabulary(navController: NavHostController) {
    composable(Routes.VOCABULARY) {
        VocabularyScreen(
            onOpenDetail = { navController.navigate(Routes.vocabularyDetail(it)) },
            onOpenSettings = { AppNavigation.push(navController, Routes.SETTINGS) },
        )
    }
    composable(
        route = Routes.VOCABULARY_DETAIL,
        arguments = listOf(navArgument("vocabId") { type = NavType.StringType }),
    ) { entry ->
        val vocabId = entry.arguments?.getString("vocabId").orEmpty()
        VocabularyDetailScreen(
            vocabId = vocabId,
            onBack = { navController.popBackStack() },
        )
    }
}

private fun NavGraphBuilder.conversation(navController: NavHostController) {
    composable(
        route = Routes.CONVERSATION,
        arguments = listOf(
            navArgument("lessonId") {
                type = NavType.StringType
                nullable = true
                defaultValue = null
            },
        ),
    ) { entry ->
        ConversationPracticeScreen(
            lessonId = entry.arguments?.getString("lessonId"),
            onBack = { navController.popBackStack() },
        )
    }
}

private fun NavGraphBuilder.progress(navController: NavHostController, shell: ShellNavigation) {
    composable(Routes.PROGRESS) {
        // A recent miss opens the lesson it came from: the row already says what was
        // wrong, and the drill on Progress' own card is where it gets fixed.
        ProgressScreen(
            onOpenLesson = { lessonId -> shell.push(Routes.lesson(lessonId)) },
            onOpenSettings = { AppNavigation.push(navController, Routes.SETTINGS) },
        )
    }
}

private fun NavGraphBuilder.settings(navController: NavHostController) {
    composable(Routes.SETTINGS) {
        // Whether the downloaded voice can speak is a fact about the app's own storage, not about the
        // phone: the container owns it, and Settings asks again each time it is entered.
        val container = (LocalContext.current.applicationContext as EnglishApp).container
        SettingsScreen(
            onBack = { navController.popBackStack() },
            onReTakePlacement = { navController.navigate(Routes.PLACEMENT) },
            onOpenPaywall = { AppNavigation.push(navController, Routes.PAYWALL) },
            onOpenSound = { navController.navigate(Routes.SOUND) },
        )
    }
    // Sound and speech live on their own page (design audit, item 7): the engine list and the
    // voice download are advanced settings, not peers of «ظاهر» and «هدف روزانه».
    composable(Routes.SOUND) {
        val container = (LocalContext.current.applicationContext as EnglishApp).container
        SoundScreen(
            onBack = { navController.popBackStack() },
            onOpenKittenVoice = { navController.navigate(Routes.KITTEN_VOICE) },
            kittenInstalled = { container.kittenVoiceReady() },
            kittenUnsaid = container.kittenUnsaid,
            kittenFault = container.kittenFault,
            onClearKittenFault = { container.kittenFault.value = false },
        )
    }
    // The Kitten voice is not in the APK: the learner downloads it from the datacenter's own page
    // through an in-app WebView, and the files land in this app's internal storage (see
    // `KittenVoiceScreen`). The container owns the store so two visits cannot disagree.
    composable(Routes.KITTEN_VOICE) {
        val container = (LocalContext.current.applicationContext as EnglishApp).container
        KittenVoiceScreen(
            store = container.kittenVoiceStore,
            fetcher = container.kittenFetcher,
            onBack = { navController.popBackStack() },
        )
    }
}
