package com.xirfadnet.app.ui.navigation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** What pages do with their [Navigator]: a slow phone or an impatient thumb must not open things twice. */
@RunWith(AndroidJUnit4::class)
class NavigatorTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var controller: NavHostController
    private val navigators = mutableMapOf<String, Navigator>()

    @Before fun start() = compose.setContent {
        controller = rememberNavController()
        NavHost(controller, startDestination = HomeRoute) {
            composable<HomeRoute> { BasicText("home") }
            composable<JobsRoute> { entry ->
                val nav = AppNavigator(controller, entry) { _, _ -> }.also { navigators["jobs"] = it }
                BasicText("jobs", Modifier.clickable { nav.open(JobDetailRoute("j1")) })
            }
            composable<JobDetailRoute> { entry ->
                navigators["job"] = AppNavigator(controller, entry) { _, _ -> }
                BasicText("job")
            }
            composable<WorkersRoute> { BasicText("workers") }
            composable<ChatRoute> { BasicText("chat") }
        }
    }

    private fun go(step: NavHostController.() -> Unit) = compose.runOnIdle { controller.step() }

    private fun shows(page: String) = compose.onNodeWithText(page).assertIsDisplayed()

    @Test fun `a double tap opens a page once`() {
        go { navigate(JobsRoute()) }
        shows("jobs").performTouchInput { doubleClick() }
        shows("job")
        go { popBackStack() }
        shows("jobs")
    }

    @Test fun `tapping back twice leaves one page`() {
        go { navigate(JobsRoute()) }
        go { navigate(JobDetailRoute("j1")) }
        shows("job")
        compose.runOnIdle { repeat(2) { navigators.getValue("job").back() } }
        shows("jobs")
    }

    @Test fun `an answer that comes after the page was left opens nothing`() {
        go { navigate(JobsRoute()) }
        shows("jobs")
        go { navigate(WorkersRoute()) }
        compose.runOnIdle { navigators.getValue("jobs").open(ChatRoute("c1")) }
        shows("workers")
    }

    @Test fun `replacing a page takes it out of the way back`() {
        go { navigate(JobsRoute()) }
        go { navigate(JobDetailRoute("j1")) }
        shows("job")
        compose.runOnIdle { navigators.getValue("job").replace(ChatRoute("c1")) }
        shows("chat")
        go { popBackStack() }
        shows("jobs")
    }
}
