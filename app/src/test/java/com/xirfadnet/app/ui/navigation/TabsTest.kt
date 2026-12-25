package com.xirfadnet.app.ui.navigation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The bottom bar on the app's own routes, with plain pages. */
@RunWith(AndroidJUnit4::class)
class TabsTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var nav: NavHostController

    /** A page with something the user changed on it: filters, the place in the list. */
    @Composable
    private fun Page(name: String) {
        var changed by rememberSaveable { mutableIntStateOf(0) }
        Column { BasicText("$name $changed", Modifier.clickable { changed++ }) }
    }

    @Before fun start() = compose.setContent {
        nav = rememberNavController()
        NavHost(nav, startDestination = HomeRoute) {
            composable<HomeRoute> { Page("home") }
            composable<JobsRoute> { Page("jobs" + (it.toRoute<JobsRoute>().trade ?: "")) }
            composable<JobDetailRoute> { Page("job") }
            composable<WorkersRoute> { Page("workers") }
            composable<MessagesRoute> { Page("messages") }
            composable<DashboardRoute> { Page("dashboard") }
            composable<AccountRoute> { Page("account") }
            composable<LoginRoute> { Page("login") }
        }
    }

    private fun go(step: NavHostController.() -> Unit) = compose.runOnIdle { nav.step() }

    private fun shows(page: String) = compose.onNodeWithText(page).assertIsDisplayed()

    @Test fun `Home opens the home page, also from a page opened out of a list`() {
        go { openTab(JobsRoute()) }
        go { navigate(JobDetailRoute("j1")) }
        go { openTab(HomeRoute) }
        shows("home 0")
    }

    @Test fun `Home opens the home page from a page that was opened there`() {
        go { navigate(JobDetailRoute("j1")) }
        go { openTab(HomeRoute) }
        shows("home 0")
    }

    @Test fun `a tab opens its list, not the page that was open in it`() {
        go { openTab(JobsRoute()) }
        go { navigate(JobDetailRoute("j1")) }
        go { openTab(JobsRoute()) }
        shows("jobs 0")
        go { navigate(JobDetailRoute("j1")) }
        go { openTab(WorkersRoute()) }
        shows("workers 0")
        go { openTab(JobsRoute()) }
        shows("jobs 0")
    }

    @Test fun `a list is found again as it was left`() {
        go { openTab(JobsRoute()) }
        shows("jobs 0").performClick()
        go { navigate(JobDetailRoute("j1")) }
        go { openTab(HomeRoute) }
        go { openTab(WorkersRoute()) }
        go { openTab(JobsRoute()) }
        shows("jobs 1")
    }

    @Test fun `back from a tab leads home`() {
        go { openTab(JobsRoute()) }
        go { openTab(WorkersRoute()) }
        go { popBackStack() }
        shows("home 0")
    }

    @Test fun `a new search does not bring back the old list`() {
        go { openTab(JobsRoute()) }
        shows("jobs 0").performClick()
        go { openTab(HomeRoute) }
        go { openTab(JobsRoute(trade = 3), fresh = true) }
        shows("jobs3 0")
        go { openTab(HomeRoute) }
        go { openTab(JobsRoute()) }
        shows("jobs3 0")
    }

    @Test fun `after signing out nothing of the account comes back`() {
        go { openTab(MessagesRoute) }
        shows("messages 0").performClick()
        go { openTab(DashboardRoute) }
        shows("dashboard 0").performClick()
        go { navigate(AccountRoute) }
        go { leaveAccount() }
        shows("home 0")
        go { check(!popBackStack() || currentDestination == null) { "something is behind the home page" } }
    }

    @Test fun `the next user starts with new pages`() {
        go { openTab(MessagesRoute) }
        shows("messages 0").performClick()
        go { openTab(DashboardRoute) }
        shows("dashboard 0").performClick()
        go { leaveAccount() }
        go { openTab(DashboardRoute) }
        shows("dashboard 0")
        go { openTab(MessagesRoute) }
        shows("messages 0")
    }
}
