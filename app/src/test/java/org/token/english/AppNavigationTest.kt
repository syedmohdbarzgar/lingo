package org.token.english

import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import org.token.english.navigation.AppNavigation
import org.token.english.navigation.Routes

/**
 * The shell's navigation shape on a real `NavHostController` (host JVM, Robolectric):
 * bottom-tab taps replace each other instead of piling up, and the back moves land
 * where the graph expects.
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

    private fun setGraph(start: String = Routes.HOME) {
        compose.setContent {
            navController = rememberNavController()
            NavHost(navController, startDestination = start) {
                composable(Routes.HOME) { Text("home") }
                composable(Routes.REVIEW) { Text("review") }
                composable(Routes.VOCABULARY) { Text("vocabulary") }
                composable(Routes.PROGRESS) { Text("progress") }
                composable(Routes.SETTINGS) { Text("settings") }
                composable(Routes.SOUND) { Text("sound") }
            }
        }
        compose.waitForIdle()
    }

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
    fun `pushing the same route twice keeps one copy`() {
        setGraph()
        onMain { AppNavigation.push(navController, Routes.SOUND) }
        onMain { AppNavigation.push(navController, Routes.SOUND) }
        compose.waitForIdle()
        assertEquals(listOf(Routes.HOME, Routes.SOUND), routes())
    }

    @Test
    fun `back to home pops the detail screen the tab opened`() {
        setGraph()
        onMain { AppNavigation.openTab(navController, Routes.REVIEW) }
        compose.waitForIdle()
        onMain { AppNavigation.backToHome(navController) }
        compose.waitForIdle()
        assertEquals(listOf(Routes.HOME), routes())
    }
}
