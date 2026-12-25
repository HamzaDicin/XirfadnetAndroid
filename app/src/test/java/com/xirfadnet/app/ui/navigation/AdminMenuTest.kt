package com.xirfadnet.app.ui.navigation

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.DrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import androidx.core.view.WindowCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.data.prefs.ThemeMode
import com.xirfadnet.app.testing.FakeAuthRepository
import com.xirfadnet.app.ui.admin.AdminBadges
import com.xirfadnet.app.ui.theme.SystemBars
import com.xirfadnet.app.ui.theme.XirfadNetTheme
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The header and the menu of the admin area. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en-w412dp-h915dp")
class AdminMenuTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val nav = mockk<Navigator>(relaxed = true)
    private val page = mutableStateOf<AdminPage?>(AdminPage.Verification)
    private lateinit var menu: DrawerState
    private var backs = 0
    private var signedOut = 0

    private fun start(theme: ThemeMode = ThemeMode.Light) = compose.setContent {
        menu = rememberDrawerState(DrawerValue.Closed)
        val scope = rememberCoroutineScope()
        XirfadNetTheme(theme) {
            SystemBars()
            AdminMenu(menu, page.value, AdminBadges(verification = 3, inbox = 12), nav) {
                BackHandler { backs++ }
                Column(Modifier.fillMaxSize()) {
                    AdminHeader(AppLanguage.EN, {}, {}, { signedOut++ }, { scope.launch { menu.open() } }, nav)
                }
            }
        }
    }

    private fun open() {
        compose.onNodeWithContentDescription("Admin menu").performClick()
        compose.waitForIdle()
        assertTrue("the menu is open", menu.isOpen)
    }

    private fun back() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    private fun isClosed() {
        compose.waitForIdle()
        assertTrue("the menu is closed", menu.isClosed)
    }

    private fun entry(name: String) = compose.onNodeWithText(name)

    @Test fun `the menu shows the pages, the one that is open and how much waits`() {
        start()
        entry("Users").assertIsNotDisplayed()
        open()
        for (name in listOf("Overview", "Users", "Reviews", "Trades", "Locations", "Site settings")) {
            entry(name).performScrollTo().assertIsDisplayed().assertIsNotSelected()
        }
        entry("Verification").assertTextEquals("Verification", "3").assertIsSelected()
        entry("Contact inbox").assertTextEquals("Contact inbox", "12")
        entry("Jobs").assertTextEquals("Jobs") // no "0"
    }

    @Test fun `a page of the menu opens, and the menu goes away`() {
        start()
        open()
        entry("Reports").performClick()
        verify(exactly = 1) { nav.openTab(AdminReportsRoute) }
        isClosed()
        entry("Reports").assertIsNotDisplayed()
    }

    @Test fun `trades and places are told apart`() {
        page.value = AdminPage.Places
        start()
        open()
        entry("Locations").assertIsSelected()
        entry("Trades").assertIsNotSelected().performClick()
        verify(exactly = 1) { nav.openTab(AdminPage.Trades.route) }
    }

    @Test fun `back closes the menu before it leaves the page`() {
        start()
        open()
        back()
        isClosed()
        assertEquals(0, backs)
        back()
        assertEquals(1, backs)
    }

    @Test fun `the menu is closed with its button, and next to it`() {
        start()
        open()
        compose.onNodeWithContentDescription("Close").performClick()
        isClosed()
        open()
        compose.onRoot().performTouchInput { down(centerRight.copy(x = right - 20f)); up() }
        isClosed()
    }

    @Test fun `the site is one tap away`() {
        start()
        open()
        entry("View site").performScrollTo().performClick()
        verify(exactly = 1) { nav.openTab(HomeRoute) }
        isClosed()
    }

    @Test fun `there is no menu outside the admin area`() {
        page.value = null
        start()
        entry("Users").assertDoesNotExist()
        compose.onRoot().performTouchInput { swipeRight(startX = 1f, endX = right - 40f) }
        isClosed()
        // … and it does not open by itself when the admin area does
        page.value = AdminPage.Overview
        isClosed()
        entry("Users").assertIsNotDisplayed()
    }

    @Test fun `the menu does not stay open over another page`() {
        start()
        open()
        page.value = null
        isClosed()
    }

    @Test fun `the clock can be read on the dark menu`() {
        start()
        val bars = WindowCompat.getInsetsController(compose.activity.window, compose.activity.window.decorView)
        compose.runOnIdle { assertEquals("dark on the page", true, bars.isAppearanceLightStatusBars) }
        open()
        compose.runOnIdle { assertEquals("light on the menu", false, bars.isAppearanceLightStatusBars) }
        back()
        compose.runOnIdle { assertEquals("dark again", true, bars.isAppearanceLightStatusBars) }
    }

    @Test fun `the header leads to the overview and out of the account`() {
        start()
        compose.onAllNodesWithContentDescription("XirfadNet").onFirst().performClick()
        verify(exactly = 1) { nav.openTab(AdminRoute) }
        compose.onNodeWithContentDescription("Log out").performClick()
        assertEquals(1, signedOut)
    }

    @Test
    @Config(qualifiers = "en-w320dp-h568dp")
    fun `on the smallest phones all buttons of the admin header are there`() {
        start(ThemeMode.Dark)
        isWhole("Admin menu", "Language", "Switch to light mode", "Log out")
    }

    @Test
    @Config(qualifiers = "en-w320dp-h568dp")
    fun `on the smallest phones all buttons of the site's header are there`() {
        val auth = FakeAuthRepository().apply { user("w1") }.state.value
        compose.setContent { XirfadNetTheme(ThemeMode.Dark) { SiteHeader(auth, 3, AppLanguage.EN, {}, {}, {}, nav) } }
        isWhole("Language", "Switch to light mode", "Notifications (3)", "Account menu")
    }

    /** The buttons are not squeezed together, and none is cut off at the edge. */
    private fun isWhole(vararg buttons: String) = buttons.forEach {
        val place = compose.onNodeWithContentDescription(it).getBoundsInRoot()
        assertTrue("$it is $place", place.width >= 36.dp && place.left >= 0.dp && place.right <= 320.dp)
    }
}
