package com.xirfadnet.app.ui.notifications

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.xirfadnet.app.core.load.Pages
import com.xirfadnet.app.core.ui.Toasts
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.model.AppNotification
import com.xirfadnet.app.ui.navigation.ChatRoute
import com.xirfadnet.app.ui.navigation.Navigator
import com.xirfadnet.app.ui.theme.XirfadNetTheme
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** What the page of notifications shows, and lets users do. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en-w412dp-h800dp")
class NotificationsScreenTest {
    @get:Rule val compose = createComposeRule()

    private val message = AppNotification(
        "n1", "w1", "message_new",
        buildJsonObject {
            put("conversation_id", "c1")
            put("sender_name", "ACME")
        },
        createdAt = "2026-12-20T08:00:00Z",
    )
    private val pages = MutableStateFlow(Pages(listOf(message), loading = false, end = true))
    private val unread = MutableStateFlow(true)
    private val nav = mockk<Navigator>(relaxed = true)
    private val viewModel = mockk<NotificationsViewModel>(relaxed = true) {
        every { notifications } returns pages
        every { unread } returns this@NotificationsScreenTest.unread
        every { messages } returns Toasts()
    }

    private fun show() {
        val user = AuthState.SignedIn("w1", "77 12 34 56", isPhoneAccount = true, profile = null, isAdmin = false)
        compose.setContent { XirfadNetTheme { NotificationsScreen(user, nav, viewModel) } }
    }

    @Test fun `a tap opens what it is about and marks it as read`() {
        show()
        compose.onNodeWithText("New message from ACME").performClick()
        verify(exactly = 1) { viewModel.read(message) }
        verify(exactly = 1) { nav.open(ChatRoute("c1")) }
    }

    @Test fun `the button for all of them is there as long as one is unread`() {
        show()
        compose.onNodeWithText("Mark all as read").assertIsDisplayed().performClick()
        verify(exactly = 1) { viewModel.readAll() }
        unread.value = false
        compose.onNodeWithText("Mark all as read").assertDoesNotExist()
    }

    @Test fun `a notification can be deleted without opening it`() {
        show()
        compose.onNodeWithContentDescription("Delete").performClick()
        verify(exactly = 1) { viewModel.delete(message) }
        verify(exactly = 0) { nav.open(any()) }
    }

    @Test fun `nothing has happened yet`() {
        pages.value = Pages(emptyList(), loading = false, end = true)
        unread.value = false
        show()
        compose.onNodeWithText("No notifications").assertIsDisplayed()
    }
}
