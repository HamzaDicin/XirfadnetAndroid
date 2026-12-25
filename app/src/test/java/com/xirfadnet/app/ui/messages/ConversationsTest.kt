package com.xirfadnet.app.ui.messages

import com.xirfadnet.app.core.load.Changes
import com.xirfadnet.app.core.load.Topic
import com.xirfadnet.app.core.result.ErrorKind
import com.xirfadnet.app.data.messaging.MessagingRepository
import com.xirfadnet.app.data.messaging.Outbox
import com.xirfadnet.app.data.messaging.Unsent
import com.xirfadnet.app.data.model.Conversation
import com.xirfadnet.app.data.model.Inbox
import com.xirfadnet.app.data.model.Message
import com.xirfadnet.app.testing.FakeAuthRepository
import com.xirfadnet.app.testing.FakeServer
import com.xirfadnet.app.testing.MainDispatcherRule
import com.xirfadnet.app.testing.look
import com.xirfadnet.app.testing.pageTools
import com.xirfadnet.app.testing.session
import com.xirfadnet.app.testing.table
import com.xirfadnet.app.testing.userCache
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** The list of conversations, with a number on those that have something unread. */
class ConversationsTest {
    @get:Rule val main = MainDispatcherRule()

    private val auth = FakeAuthRepository().apply { user("w1") }
    private val changes = Changes()
    private val cache = userCache()
    private val written = MutableStateFlow<List<Unsent>>(emptyList())
    private val outbox = mockk<Outbox> { every { unsent } returns written }
    private var unread = """[{"conversation_id":"c1"},{"conversation_id":"c1"}]"""

    private suspend fun TestScope.page(): ConversationsViewModel {
        val server = FakeServer(this) {
            delay(3.seconds)
            when (it.table) {
                "conversations" -> json(
                    """[{"id":"c1","worker_id":"w1","employer_id":"e1","last_message":"Bonjour"},{"id":"c2","worker_id":"w1","employer_id":"e2"}]""",
                )
                "messages" -> json(unread)
                else -> json("[]")
            }
        }
        val client = server.client(session("t", 50.minutes, "w1"))
        return ConversationsViewModel(pageTools(auth, cache, changes), MessagingRepository(client), outbox).also { look(it.inbox, it.unsent) }
    }

    @Test fun `the list is there from the last time and follows what happens`() = runTest(timeout = 30.seconds) {
        cache.of("w1").inbox.write(Inbox(listOf(Conversation("c9", "w1", "e9")), emptyMap()))
        val page = page()
        assertEquals(listOf("c9"), page.inbox.value.value?.conversations?.map { it.id })
        assertTrue(page.inbox.value.loading)
        advanceTimeBy(4.seconds)
        assertEquals(listOf("c1", "c2"), page.inbox.value.value?.conversations?.map { it.id })
        assertEquals(mapOf("c1" to 2), page.inbox.value.value?.unread)
        unread = "[]"
        changes.announce(Topic.Inbox)
        advanceTimeBy(4.seconds)
        assertEquals(emptyMap<String, Int>(), page.inbox.value.value?.unread)
    }

    @Test fun `a conversation that was opened has nothing unread any more`() = runTest(timeout = 30.seconds) {
        val page = page()
        advanceTimeBy(4.seconds)
        page.opened("c1")
        runCurrent()
        assertEquals("before the server knows of it", emptyMap<String, Int>(), page.inbox.value.value?.unread)
        assertEquals("also the next time", emptyMap<String, Int>(), cache.of("w1").inbox.read()?.unread)
    }

    @Test fun `a conversation with a message that could not be sent stands out`() = runTest(timeout = 30.seconds) {
        val page = page()
        fun message(conversation: String) = Message("m-$conversation", conversation, "w1", "Bonjour", createdAt = "2026-12-20T08:00:00Z")
        written.value = listOf(Unsent(message("c1"), ErrorKind.Network), Unsent(message("c2")))
        runCurrent()
        assertEquals(setOf("c1"), page.unsent.value)
    }
}
