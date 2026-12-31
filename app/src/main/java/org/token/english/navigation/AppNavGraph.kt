package org.token.english.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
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
import org.token.english.core.ads.AdBanner
import org.token.english.core.ads.AdConnectivity
import org.token.english.core.ads.AdHost
import org.token.english.core.ads.AdPolicy
import org.token.english.core.billing.CompanionStatus
import org.token.english.core.billing.EntitlementPolicy
import org.token.english.core.designsystem.AppMotion
import org.token.english.feature.conversation.ConversationPracticeScreen
import org.token.english.feature.home.HomeScreen
import org.token.english.feature.lesson.LessonScreen
import org.token.english.feature.onboarding.OnboardingScreen
import org.token.english.feature.onboarding.PlacementScreen
import org.token.english.feature.progress.ProgressScreen
import org.token.english.feature.review.ReviewScreen
import org.token.english.feature.settings.KittenVoiceScreen
import org.token.english.feature.settings.SettingsScreen
import org.token.english.feature.settings.SoundScreen
import org.token.english.feature.vocabulary.VocabularyDetailScreen
import org.token.english.feature.vocabulary.VocabularyScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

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
 * Screens that carry the dock banner below their content: the three browsing tabs
 * plus the word detail and Settings. Active learning — lesson, conversation, and the
 * review session itself — stays ad-free; the review tab shows a centered banner only
 * on its summary/done screens, never on a card being answered.
 */
internal val AD_BANNER_ROUTES = setOf(
    Routes.HOME,
    Routes.VOCABULARY,
    Routes.PROGRESS,
    Routes.VOCABULARY_DETAIL,
    Routes.SETTINGS,
)

internal fun isAdBannerRoute(route: String?): Boolean = route in AD_BANNER_ROUTES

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

    // Free tier shows ads; the trusted Zaribar companion turns them off.
    val app = LocalContext.current.applicationContext as EnglishApp
    val companionStatus by remember { app.container.companionStatus }
        .collectAsStateWithLifecycle(initialValue = CompanionStatus.ABSENT)
    val companionKnown by remember { app.container.companionResolved }
        .collectAsStateWithLifecycle(initialValue = false)
    val accessLevel = EntitlementPolicy.level(
        companionAppInstalled = companionStatus == CompanionStatus.TRUSTED,
    )
    // Free tier needs real internet + a reachable Iran-domestic host before an ad
    // request runs (a connected Wi-Fi without internet or without domestic access
    // stays ad-free instead of failing inside the SDK). The domestic probe is
    // cached for six minutes and re-checked immediately on every network
    // disconnect/reconnect (plus resume), so it no longer hits aparat/digikala
    // every 30 seconds while the app sits open.
    val lifecycleOwner = LocalLifecycleOwner.current
    var resumed by remember { mutableStateOf(false) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> resumed = true
                Lifecycle.Event.ON_PAUSE -> resumed = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        resumed = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    // Kept as a State object (not a local Boolean) so destination lambdas and click
    // handlers read the current gate at the moment they run; the NavHost graph is
    // built once and would otherwise keep a stale `false` or a stale `true`.
    val adNetworkReady = remember { mutableStateOf(false) }
    val networkEpoch = remember { mutableIntStateOf(0) }
    DisposableEffect(app) {
        val stop = AdConnectivity.watchNetwork(app) {
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                networkEpoch.intValue = networkEpoch.intValue + 1
            }
        }
        onDispose { stop() }
    }
    val showAds = AdPolicy.showAds(accessLevel, companionKnown)
    LaunchedEffect(showAds, resumed, networkEpoch.intValue) {
        if (!showAds || !resumed) {
            adNetworkReady.value = false
            return@LaunchedEffect
        }
        while (isActive) {
            val hasInternet = AdConnectivity.hasInternetNetwork(app)
            val domestic = if (hasInternet) AdConnectivity.ready(app) else false
            val allowed = AdPolicy.canRequestAds(accessLevel, companionKnown, hasInternet, domestic)
            adNetworkReady.value = allowed
            if (allowed) {
                AdHost.configure(app)
                if (!AdHost.interstitialLoaded(app)) AdHost.prepareInterstitial(app)
            }
            // Local re-check every six minutes (or immediately when
            // networkEpoch changes): AdConnectivity.ready() returns its cached
            // probe until the six-minute TTL ends.
            delay(AdPolicy.AD_GATE_RECHECK_MS)
        }
    }

    Scaffold(
        // The shell only reserves space for the bottom bar; each screen's own
        // Scaffold consumes the system insets (its TopAppBar pads the status bar).
        // Leaving the default insets here double-counts the status bar and leaves
        // an unusual gap above every toolbar.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            val showBottomBar = tabs.any { it.route == currentRoute }
            val showBanner = adNetworkReady.value && isAdBannerRoute(currentRoute)
            if (showBottomBar) {
                Column {
                    // The centered banner sits above the bar on browsing tabs; the
                    // Review tab keeps its cards clean and shows its banner only at
                    // the summary/done break inside the screen.
                    if (showBanner) AdBanner()
                    NavigationBar {
                        tabs.forEach { tab ->
                            val selected = tab.route == currentRoute
                            NavigationBarItem(
                                selected = selected,
                                onClick = { AppNavigation.openTab(navController, tab.route) },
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
            } else if (showBanner) {
                // Detail and Settings have no bottom bar; keep the same centered banner
                // above the system navigation area so it never sits under the buttons.
                AdBanner(Modifier.navigationBarsPadding())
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
            home(navController, adNetworkReady)
            lesson(navController, adNetworkReady, app)
            review(navController, adNetworkReady)
            vocabulary(navController)
            conversation(navController)
            progress(navController)
            settings(navController)
        }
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

private fun NavGraphBuilder.home(navController: NavHostController, adsAllowed: State<Boolean>) {
    composable(Routes.HOME) {
        HomeScreen(
            onOpenLesson = { AppNavigation.push(navController, Routes.lesson(it)) },
            onOpenSettings = { AppNavigation.push(navController, Routes.SETTINGS) },
            onOpenReview = { AppNavigation.openTab(navController, Routes.REVIEW) },
            onOpenConversation = { lessonId ->
                AppNavigation.push(navController, Routes.conversation(lessonId))
            },
            onOpenFocus = { lessonId, itemId ->
                AppNavigation.push(navController, Routes.focusLesson(lessonId, itemId))
            },
            // A second, inline touchpoint after today's plan; read inside composition
            // so it follows the live connectivity/companion gate.
            inlineAd = if (adsAllowed.value) {
                { AdBanner() }
            } else {
                null
            },
        )
    }
}

private fun NavGraphBuilder.lesson(
    navController: NavHostController,
    adsAllowed: State<Boolean>,
    context: android.content.Context,
) {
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
            onCompletedExit = {
                navController.popBackStack()
                // Evaluated at the tap: a stale graph-time Boolean must never show
                // an ad after the companion is installed or the network drops.
                if (adsAllowed.value) AdHost.showInterstitial(context)
            },
            focusItemId = entry.arguments?.getString("focusItemId"),
        )
    }
}

private fun NavGraphBuilder.review(navController: NavHostController, adsAllowed: State<Boolean>) {
    composable(Routes.REVIEW) {
        ReviewScreen(
            onBrowseVocabulary = { AppNavigation.openTab(navController, Routes.VOCABULARY) },
            onGoHome = { AppNavigation.backToHome(navController) },
            onOpenSettings = { AppNavigation.push(navController, Routes.SETTINGS) },
            // A due node opens the focused drill of its own exercises — the same
            // destination Home's weak-spot card uses.
            onOpenFocus = { lessonId, itemId ->
                AppNavigation.push(navController, Routes.focusLesson(lessonId, itemId))
            },
            adSlot = if (adsAllowed.value) {
                { AdBanner() }
            } else {
                null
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

private fun NavGraphBuilder.progress(navController: NavHostController) {
    composable(Routes.PROGRESS) {
        // A recent miss opens the lesson it came from: the row already says what was
        // wrong, and the drill on Progress' own card is where it gets fixed.
        ProgressScreen(
            onOpenLesson = { lessonId -> AppNavigation.push(navController, Routes.lesson(lessonId)) },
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
