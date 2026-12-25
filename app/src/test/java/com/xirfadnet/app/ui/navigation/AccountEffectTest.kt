package com.xirfadnet.app.ui.navigation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.BasicText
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
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.testing.FakeAuthRepository
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Which pages are open when somebody logs in or out. */
@RunWith(AndroidJUnit4::class)
class AccountEffectTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var nav: NavHostController
    private val auth = FakeAuthRepository().apply { state.value = AuthState.Loading }
    private var byItself = true

    @Composable
    private fun Page(name: String) {
        var changed by rememberSaveable { mutableIntStateOf(0) }
        BasicText("$name $changed", Modifier.clickable { changed++ })
    }

    @Before fun start() = compose.setContent {
        nav = rememberNavController()
        AccountEffect(auth.state, nav, { byItself }) {}
        NavHost(nav, startDestination = HomeRoute) {
            composable<HomeRoute> { Page("home") }
            composable<JobsRoute> { Page("jobs") }
            composable<JobDetailRoute> { Page("job") }
            composable<LoginRoute> { Page("login") }
            composable<SignupRoute> { Page("signup") }
            composable<DashboardRoute> { Page("dashboard") }
            composable<ProfileEditRoute> { Page("profile") }
            composable<AccountRoute> { Page("account") }
            composable<MessagesRoute> { Page("messages") }
        }
    }

    private fun go(step: NavHostController.() -> Unit) = compose.runOnIdle { nav.step() }

    private fun shows(page: String) = compose.onNodeWithText(page).assertIsDisplayed()

    private fun login(id: String) = compose.runOnIdle { auth.user(id) }

    private fun signedOut() = compose.runOnIdle { auth.state.value = AuthState.SignedOut }

    @Test fun `logging out leads home and leaves nothing of the account`() {
        login("u1")
        go { openTab(MessagesRoute) }
        shows("messages 0").performClick()
        go { openTab(DashboardRoute) }
        go { navigate(AccountRoute) }
        byItself = false
        signedOut()
        shows("home 0")
        login("u2")
        go { openTab(MessagesRoute) }
        shows("messages 0")
    }

    @Test fun `a session that ends by itself asks to log in again`() {
        login("u1")
        go { openTab(DashboardRoute) }
        signedOut()
        shows("login 0")
        go { popBackStack() }
        shows("home 0")
    }

    @Test fun `whoever was never logged in stays where they are`() {
        signedOut()
        go { openTab(JobsRoute()) }
        login("u1")
        shows("jobs 0")
    }

    @Test fun `logging in on a job comes back to that page as it was left`() {
        signedOut()
        go { openTab(JobsRoute()) }
        go { navigate(JobDetailRoute("j1")) }
        shows("job 0").performClick()
        go { navigate(LoginRoute(next = "/jobs/j1")) }
        login("u1")
        go { afterLogin(JobDetailRoute("j1")) }
        shows("job 1")
        go { popBackStack() }
        shows("jobs 0")
    }

    @Test fun `after logging in, back does not lead to the login page`() {
        signedOut()
        go { openTab(LoginRoute()) }
        go { navigate(SignupRoute()) }
        login("u1")
        go { afterLogin(DashboardRoute) }
        shows("dashboard 0")
        go { popBackStack() }
        shows("home 0")
    }

    @Test fun `after signing up the profile opens, with the dashboard behind it`() {
        signedOut()
        go { navigate(SignupRoute()) }
        login("u1")
        go { afterLogin(ProfileEditRoute) }
        shows("profile 0")
        go { popBackStack() }
        shows("dashboard 0")
    }
}
