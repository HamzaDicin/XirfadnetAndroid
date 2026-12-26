package com.xirfadnet.app.ui.messages

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.imePadding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.xirfadnet.app.core.load.Loaded
import com.xirfadnet.app.core.result.ErrorKind
import com.xirfadnet.app.core.result.toError
import com.xirfadnet.app.core.ui.Toasts
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.model.Conversation
import com.xirfadnet.app.data.model.JobRef
import com.xirfadnet.app.data.model.Message
import com.xirfadnet.app.data.model.Party
import com.xirfadnet.app.data.model.Profile
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.testing.keyboard
import com.xirfadnet.app.testing.textDirection
import com.xirfadnet.app.ui.navigation.JobDetailRoute
import com.xirfadnet.app.ui.navigation.Navigator
import com.xirfadnet.app.ui.navigation.WorkerDetailRoute
import com.xirfadnet.app.ui.theme.XirfadNetTheme
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** What a conversation shows, and lets users do. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en-w412dp-h800dp")
class ChatScreenTest {
    @get:Rule val compose = createComposeRule()

    private val conversation = MutableStateFlow(
        Loaded(
            Conversation("c1", "w1", "e1", "j1", worker = Party("w1", "Ali Hassan"), employer = Party("e1", "ACME"), job = JobRef("j1", "Mason")),
            loading = false,
        ),
    )
    private val thread = MutableStateFlow(Loaded<List<ChatMessage>>())
    private val older = MutableStateFlow(Older(end = true))
    private val draft = MutableStateFlow("")
    private val nav = mockk<Navigator>(relaxed = true)
    private val viewModel = mockk<ChatViewModel>(relaxed = true) {
        every { conversation } returns this@ChatScreenTest.conversation
        every { thread } returns this@ChatScreenTest.thread
        every { older } returns this@ChatScreenTest.older
        every { draft } returns this@ChatScreenTest.draft
        every { messages } returns Toasts()
    }

    private fun show(role: Role = Role.Worker, suspended: Boolean = false) {
        val id = if (role == Role.Worker) "w1" else "e1"
        val user = AuthState.SignedIn(id, "77 12 34 56", isPhoneAccount = true, Profile(id, role, isSuspended = suspended), isAdmin = false)
        compose.setContent { XirfadNetTheme { Box(Modifier.imePadding()) { ChatScreen(user, nav, viewModel) } } }
    }

    private fun message(n: Int, delivery: Delivery? = null, day: Int = 20) =
        ChatMessage(Message("m$n", "c1", if (delivery == null) "e1" else "w1", "text $n", createdAt = "2026-12-${day}T08:%02d:00Z".format(n)), delivery)

    private fun shown(vararg messages: ChatMessage) {
        thread.value = Loaded(messages.toList(), loading = false)
    }

    @Test fun `messages stand under their day, and the user's own ones say how far they have come`() {
        shown(message(1), message(2, Delivery.Read), message(3, Delivery.Sent, day = 21), message(4, Delivery.Sending, day = 21))
        show()
        compose.onAllNodesWithText("20 Dec 2026").assertCountEquals(1)
        compose.onAllNodesWithText("21 Dec 2026").assertCountEquals(1)
        for (delivery in listOf("Read", "Sent", "Sending")) compose.onNodeWithContentDescription(delivery, useUnmergedTree = true).assertIsDisplayed()
    }

    @Test fun `messages are read in the direction of their own language`() {
        shown(message(1))
        show()
        assertEquals(TextDirection.Content, compose.onNodeWithText("text 1", useUnmergedTree = true).textDirection())
    }

    @Test fun `a message that was not sent can be sent again or deleted`() {
        val failed = message(1, Delivery.Failed)
        shown(failed)
        show()
        compose.onNodeWithText("Not sent").assertIsDisplayed()
        compose.onNodeWithText("Try again").performClick()
        verify(exactly = 1) { viewModel.sendAgain() }
        compose.onNodeWithText("Delete").performClick()
        verify(exactly = 1) { viewModel.discard(failed.message) }
    }

    @Test fun `the button waits for something to send`() {
        shown()
        show()
        compose.onNodeWithText("Say hello and start the conversation", substring = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("Send").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Write a message…").performTextInput("Hello")
        verify { viewModel.type("Hello") }
        draft.value = "Hello"
        compose.onNodeWithContentDescription("Send").assertIsEnabled().performClick()
        verify(exactly = 1) { viewModel.send() }
    }

    @Test
    @Config(qualifiers = "w760dp-h360dp-land")
    fun `what is written can be seen on a phone that lies on its side`() {
        shown(message(1))
        show()
        compose.keyboard(200.dp)
        compose.onNodeWithContentDescription("Write a message…").run {
            assertHeightIsAtLeast(46.dp)
            assertTrue("above the keyboard", getBoundsInRoot().bottom <= 160.dp)
        }
        compose.onNodeWithText("ACME").assertDoesNotExist()
        compose.keyboard(0.dp)
        compose.onNodeWithText("ACME").assertIsDisplayed()
    }

    @Test fun `suspended users cannot write`() {
        draft.value = "Hello"
        show(suspended = true)
        compose.onNodeWithContentDescription("Send").assertIsNotEnabled()
    }

    @Test fun `companies can look at the worker, and both at the job`() {
        show(Role.Employer)
        compose.onNodeWithText("Ali Hassan").performClick()
        verify { nav.open(WorkerDetailRoute("w1")) }
        compose.onNodeWithText("Mason").performClick()
        verify { nav.open(JobDetailRoute("j1")) }
    }

    @Test fun `companies have no page of their own`() {
        show()
        compose.onNodeWithText("ACME").assertIsDisplayed().assertHasNoClickAction()
        compose.onNodeWithText("Mason").assertHasClickAction()
    }

    @Test fun `a conversation that does not exist`() {
        conversation.value = Loaded(null, loading = false, error = ErrorKind.NotFound.toError())
        show()
        compose.onNodeWithText("Conversation not found").assertIsDisplayed()
        compose.onNodeWithText("Back").performClick()
        verify { nav.back() }
    }

    @Test fun `messages that could not be loaded can be asked for again`() {
        thread.value = Loaded(null, loading = false, error = ErrorKind.Network.toError())
        show()
        compose.onNodeWithText("Try again").performClick()
        verify(exactly = 1) { viewModel.refresh() }
    }

    @Test fun `older messages that could not be loaded can be asked for again`() {
        shown(message(1), message(2))
        older.value = Older(error = ErrorKind.Network.toError())
        show()
        compose.onNodeWithText("Try again").performClick()
        verify(exactly = 1) { viewModel.showOlder() }
    }

    @Test fun `the page opens at the end and asks for older messages when the user gets near the first one`() {
        older.value = Older()
        shown(*(1..50).map { message(it) }.toTypedArray())
        show()
        compose.onNodeWithText("text 50").assertIsDisplayed()
        compose.waitForIdle()
        verify(exactly = 0) { viewModel.showOlder() }
        compose.onNodeWithTag("thread").performScrollToIndex(45)
        compose.waitForIdle()
        verify { viewModel.showOlder() }
    }

    @Test fun `new messages show at the end, but do not disturb who reads older ones`() {
        val messages = (1..50).map { message(it) }
        shown(*messages.toTypedArray())
        show()
        shown(*messages.toTypedArray(), message(51))
        compose.onNodeWithText("text 51").assertIsDisplayed()
        compose.onNodeWithTag("thread").performScrollToIndex(30)
        compose.onNodeWithText("text 21").assertIsDisplayed()
        shown(*messages.toTypedArray(), message(51), message(52))
        compose.onNodeWithText("text 21").assertIsDisplayed()
        shown(*messages.toTypedArray(), message(51), message(52), message(53, Delivery.Sending))
        compose.onNodeWithText("text 53").assertIsDisplayed() // whoever writes sees what they wrote
    }

    @Test fun `messages count as seen only while the page is on the screen`() {
        show()
        compose.waitForIdle()
        verify(exactly = 1) { viewModel.onScreen(true) }
        verify(exactly = 0) { viewModel.onScreen(false) }
    }
}
