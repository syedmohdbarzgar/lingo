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

    /** Home as the one entry: clears the graph so no earlier screen can come back under it. */
    fun toHomeRoot(navController: NavHostController) {
        navController.navigate(Routes.HOME) {
            popUpTo(navController.graph.id) { inclusive = true }
        }
    }

    /** Review's "go home": pop back to the Home on the stack instead of pushing a second. */
    fun backToHome(navController: NavHostController) {
        navController.popBackStack(Routes.HOME, false)
    }
}

