package org.token.english.navigation

import androidx.navigation.NavHostController

/**
 * The shell's navigation moves, taken out of the composable so the back-stack shape can be
 * pinned on the host JVM — there is no instrumented suite (AGENTS §8). `AppNavGraph` calls
 * these, and `AppNavigationTest` runs the same functions against a real `NavHostController`.
 */
object AppNavigation {

    /**
     * A bottom-bar tab. The stack keeps one Home at its root: `popUpTo(HOME)` with
     * `saveState` is what makes `restoreState` mean anything — without it each tab sat on
     * top of the last and Back walked through every tab the learner had touched.
     */
    fun openTab(navController: NavHostController, route: String) {
        navController.navigate(route) {
            popUpTo(Routes.HOME) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    /** A forward move that must never stack a second copy on a double tap. */
    fun push(navController: NavHostController, route: String) {
        navController.navigate(route) { launchSingleTop = true }
    }

    /**
     * The gate's redirect to the paywall. The locked screen the learner tapped leaves the
     * stack, so Back on the paywall does not land there and send them straight back in.
     */
    fun redirectToPaywall(navController: NavHostController, from: String?) {
        navController.navigate(Routes.PAYWALL) {
            launchSingleTop = true
            from?.let { popUpTo(it) { inclusive = true } }
        }
    }

    /**
     * Home as the one entry: exit from the paywall, or finish a purchase/restore. The graph
     * itself is cleared (`popUpTo(graph.id)`), so no earlier screen can come back under it.
     */
    fun toHomeRoot(navController: NavHostController) {
        navController.navigate(Routes.HOME) {
            popUpTo(navController.graph.id) { inclusive = true }
        }
    }

    /** Settings from the locked paywall: Home stays beneath it, so Back reaches Home. */
    fun toSettingsFromPaywall(navController: NavHostController) {
        toHomeRoot(navController)
        navController.navigate(Routes.SETTINGS) { launchSingleTop = true }
    }

    /** Review's "go home": pop back to the Home on the stack instead of pushing a second. */
    fun backToHome(navController: NavHostController) {
        navController.popBackStack(Routes.HOME, false)
    }
}

/**
 * The shell's moves bound to this graph's controller and its lock state: a locked learner
 * is sent to the paywall before the target screen's ViewModel loads, so the app does not
 * fade a tab in and slide it away to the paywall one frame later.
 */
internal class ShellNavigation(
    private val navController: NavHostController,
    private val locked: Boolean,
) {
    private fun currentRoute(): String? = navController.currentBackStackEntry?.destination?.route

    fun openTab(route: String) {
        if (locked) AppNavigation.redirectToPaywall(navController, currentRoute())
        else AppNavigation.openTab(navController, route)
    }

    fun push(route: String) {
        if (locked) AppNavigation.redirectToPaywall(navController, currentRoute())
        else AppNavigation.push(navController, route)
    }
}
