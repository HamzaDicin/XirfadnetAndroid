package com.xirfadnet.app.ui.messages

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.style.TextDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.xirfadnet.app.core.load.Loaded
import com.xirfadnet.app.core.result.ErrorKind
import com.xirfadnet.app.core.result.toError
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.model.Conversation
import com.xirfadnet.app.data.model.Inbox
import com.xirfadnet.app.data.model.JobRef
import com.xirfadnet.app.data.model.Party
import com.xirfadnet.app.testing.textDirection
import com.xirfadnet.app.ui.navigation.ChatRoute
import com.xirfadnet.app.ui.navigation.Navigator
import com.xirfadnet.app.ui.theme.XirfadNetTheme
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** What the list of conversations shows. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en-w412dp-h800dp")
class ConversationsScreenTest {
    @get:Rule val compose = createComposeRule()

    private val inbox = MutableStateFlow(Loaded<Inbox>())
    private val unsent = MutableStateFlow(emptySet<String>())
    private val nav = mockk<Navigator>(relaxed = true)
    private val viewModel = mockk<ConversationsViewModel>(relaxed = true) {
        every { inbox } returns this@ConversationsScreenTest.inbox
        every { unsent } returns this@ConversationsScreenTest.unsent
    }

    private fun show() {
        val user = AuthState.SignedIn("w1", "77 12 34 56", isPhoneAccount = true, profile = null, isAdmin = false)
        compose.setContent { XirfadNetTheme { ConversationsScreen(user, nav, viewModel) } }
    }

    private val conversations = listOf(
        Conversation("c1", "w1", "e1", lastMessage = "See you on Monday", employer = Party("e1", "ACME")),
        Conversation("c2", "w1", "e2", employer = Party("e2", "BTP Horizon"), job = JobRef("j2", "Mason in Balbala")),
        Conversation("c3", "w1", "e3"),
    )

    @Test fun `each conversation shows who it is with, the last message and how many are new`() {
        inbox.value = Loaded(Inbox(conversations, mapOf("c1" to 2)), loading = false)
        show()
        compose.onNodeWithText("See you on Monday", substring = true, useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("2", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Mason in Balbala", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Someone", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("No messages yet", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("ACME", substring = true).performClick()
        verify { viewModel.opened("c1") }
        verify { nav.open(ChatRoute("c1")) }
    }

    @Test fun `the last message is read in the direction of its own language`() {
        inbox.value = Loaded(Inbox(conversations, emptyMap()), loading = false)
        show()
        assertEquals(TextDirection.Content, compose.onNodeWithText("See you on Monday", useUnmergedTree = true).textDirection())
    }

    @Test fun `a message that could not be sent is not overlooked`() {
        inbox.value = Loaded(Inbox(conversations, emptyMap()), loading = false)
        unsent.value = setOf("c1")
        show()
        compose.onNodeWithText("Not sent", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("See you on Monday", useUnmergedTree = true).assertDoesNotExist()
        unsent.value = emptySet()
        compose.onNodeWithText("Not sent", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("See you on Monday", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test fun `no conversations and none that could be loaded are not the same`() {
        inbox.value = Loaded(Inbox(emptyList(), emptyMap()), loading = false)
        show()
        compose.onNodeWithText("No conversations yet").assertIsDisplayed()
        inbox.value = Loaded(null, loading = false, error = ErrorKind.Network.toError())
        compose.onNodeWithText("No conversations yet").assertDoesNotExist()
        compose.onNodeWithText("Try again").performClick()
        verify(exactly = 1) { viewModel.refresh() }
    }
}
