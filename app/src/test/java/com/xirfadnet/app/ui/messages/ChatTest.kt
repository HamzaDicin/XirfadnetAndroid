package com.xirfadnet.app.ui.messages

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.xirfadnet.app.core.load.Changes
import com.xirfadnet.app.core.load.Topic
import com.xirfadnet.app.core.result.ErrorKind
import com.xirfadnet.app.core.ui.Notices
import com.xirfadnet.app.data.messaging.LiveConnection
import com.xirfadnet.app.data.messaging.LiveUpdates
import com.xirfadnet.app.data.messaging.MessagingRepository
import com.xirfadnet.app.data.messaging.NotificationsRepository
import com.xirfadnet.app.data.messaging.Outbox
import com.xirfadnet.app.data.model.Conversation
import com.xirfadnet.app.data.model.Inbox
import com.xirfadnet.app.data.model.JobRef
import com.xirfadnet.app.data.model.Message
import com.xirfadnet.app.data.model.Party
import com.xirfadnet.app.testing.FakeAuthRepository
import com.xirfadnet.app.testing.FakeServer
import com.xirfadnet.app.testing.MainDispatcherRule
import com.xirfadnet.app.testing.look
import com.xirfadnet.app.testing.pageTools
import com.xirfadnet.app.testing.sent
import com.xirfadnet.app.testing.session
import com.xirfadnet.app.testing.table
import com.xirfadnet.app.testing.userCache
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** A conversation between the worker w1, who has the page open, and the company e1. */
@RunWith(AndroidJUnit4::class)
class ChatTest {
    @get:Rule val main = MainDispatcherRule()

    private val auth = FakeAuthRepository().apply { user("w1") }
    private val changes = Changes()
    private val notices = Notices()
    private val cache = userCache()
    private lateinit var server: FakeServer
    private lateinit var live: LiveUpdates

    /** The messages on the server. */
    private val stored = mutableListOf<Message>()
    private val conversation = Conversation("c1", "w1", "e1", "j1", worker = Party("w1", "Ali"), employer = Party("e1", "ACME"), job = JobRef("j1", "Maçon"))

    /** The [n]th message; the odd ones are from the company. */
    private fun message(n: Int, read: Boolean = true) = Message(
        "m$n", "c1", if (n % 2 == 1) "e1" else "w1", "text $n",
        readAt = if (read) "2026-12-20T12:00:00Z" else null,
        createdAt = "2026-12-20T08:%02d:%02dZ".format(n / 60, n % 60),
    )

    private fun FakeServer.reply(request: HttpRequestData): FakeServer.Reply = when (request.table) {
        "conversations" -> json(Json.encodeToString(listOf(conversation)))
        "messages" -> if (request.method == HttpMethod.Post) store(request) else json(Json.encodeToString(asked(request)))
        "mark_conversation_read" -> json("").also { stored.replaceAll { if (it.senderId == "e1") it.copy(readAt = "2026-12-20T12:00:00Z") else it } }
        else -> json("[]")
    }

    private fun asked(request: HttpRequestData): List<Message> {
        val before = request.url.parameters["created_at"]?.removePrefix("lt.")
        return stored.filter { before == null || it.createdAt < before }.sortedByDescending { it.createdAt }.take(request.url.parameters["limit"]!!.toInt())
    }

    private fun FakeServer.store(request: HttpRequestData): FakeServer.Reply {
        val row = Json.parseToJsonElement(request.sent).jsonArray.single().jsonObject
        fun sent(name: String) = row.getValue(name).jsonPrimitive.content
        val message = Message(sent("id"), "c1", "w1", sent("body"), createdAt = "2026-12-20T09:00:0${stored.size}Z")
        stored += message
        return json(Json.encodeToString(listOf(message)))
    }

    private fun FakeServer.refused() = json("""{"message":"new row violates row-level security policy","code":"42501"}""", HttpStatusCode.Forbidden)

    private suspend fun TestScope.page(
        handle: SavedStateHandle = SavedStateHandle(mapOf("id" to "c1")),
        answer: suspend FakeServer.(HttpRequestData) -> FakeServer.Reply = { reply(it) },
    ): ChatViewModel {
        server = FakeServer(this, answer)
        val client = server.client(session("t", 50.minutes, "w1"))
        val messaging = MessagingRepository(client)
        val connection = LiveConnection(client, backgroundScope)
        live = LiveUpdates(connection, auth, messaging, NotificationsRepository(client), server.keeper, changes, backgroundScope)
        val outbox = Outbox(auth, messaging, live, cache, changes, notices, backgroundScope)
        return ChatViewModel(handle, pageTools(auth, cache, changes, notices), messaging, outbox, live).also { look(it.conversation, it.thread, it.older) }
    }

    private val ChatViewModel.texts get() = thread.value.value?.map { it.message.body }
    private val ChatViewModel.ids get() = thread.value.value?.map { it.message.id }
    private val ChatViewModel.deliveries get() = thread.value.value?.map { it.delivery }
    private fun requests(table: String, method: HttpMethod = HttpMethod.Get) = server.requests.filter { it.table == table && it.method == method }

    private fun ChatViewModel.write(text: String) {
        type(text)
        send()
    }

    @Test fun `the conversation and its messages are asked for at the same time`() = runTest(timeout = 30.seconds) {
        stored += listOf(message(1), message(2), message(3, read = false))
        val page = page {
            delay(3.seconds)
            reply(it)
        }
        advanceTimeBy(4.seconds)
        assertEquals("ACME", page.conversation.value.value?.employer?.fullName)
        assertEquals(listOf("text 1", "text 2", "text 3"), page.texts)
        assertEquals("only the user's own messages say how far they have come", listOf(null, Delivery.Read, null), page.deliveries)
        assertTrue("there is nothing before them", page.older.value.end)
    }

    @Test fun `the conversation is there from the last time while the connection is slow`() = runTest(timeout = 30.seconds) {
        cache.of("w1").inbox.write(Inbox(listOf(conversation), emptyMap()))
        cache.of("w1").messages("c1").write(listOf(message(1), message(2)))
        val page = page { awaitCancellation() }
        assertEquals("ACME", page.conversation.value.value?.employer?.fullName)
        assertEquals(listOf("text 1", "text 2"), page.texts)
        assertTrue(page.thread.value.loading)
    }

    @Test fun `messages that could not be loaded are not an empty conversation`() = runTest(timeout = 30.seconds) {
        var network = false
        stored += message(1)
        val page = page { if (network) reply(it) else throw IOException("no network") }
        advanceTimeBy(30.seconds)
        assertNull(page.texts)
        assertEquals(ErrorKind.Network, page.thread.value.error?.kind)
        network = true
        page.refresh()
        advanceTimeBy(1.seconds)
        assertEquals(listOf("text 1"), page.texts)
        assertNull(page.thread.value.error)
        assertEquals("the head of the page too", "ACME", page.conversation.value.value?.employer?.fullName)
    }

    @Test fun `a conversation that is not there is not found`() = runTest(timeout = 30.seconds) {
        val page = page { json("[]") }
        assertEquals(ErrorKind.NotFound, page.conversation.value.error?.kind)
    }

    @Test fun `a message shows at once and the next one can be written while it is on its way`() = runTest(timeout = 30.seconds) {
        stored += message(1)
        val page = page {
            if (it.method == HttpMethod.Post && it.table == "messages") delay(5.seconds)
            reply(it)
        }
        page.write("  Je suis libre ")
        runCurrent()
        assertEquals("", page.draft.value)
        assertEquals(listOf("text 1", "Je suis libre"), page.texts)
        assertEquals(Delivery.Sending, page.deliveries?.last())
        page.write("demain matin")
        runCurrent()
        assertEquals(listOf("text 1", "Je suis libre", "demain matin"), page.texts)
        val before = page.ids
        advanceTimeBy(11.seconds)
        assertEquals("the messages stay where they are", before, page.ids)
        assertEquals(listOf(null, Delivery.Sent, Delivery.Sent), page.deliveries)
    }

    @Test fun `nothing is sent when nothing is written`() = runTest(timeout = 30.seconds) {
        val page = page()
        page.write("  \n")
        advanceTimeBy(1.seconds)
        assertEquals(emptyList<HttpRequestData>(), requests("messages", HttpMethod.Post))
        page.type("é".repeat(3_000))
        assertEquals("the database takes no more", MessagingRepository.BODY_MAX, page.draft.value.length)
    }

    @Test fun `a refused message stays and can be sent again or given up`() = runTest(timeout = 30.seconds) {
        var allowed = false
        val page = page { if (allowed || it.method != HttpMethod.Post || it.table != "messages") reply(it) else refused() }
        page.write("1")
        page.write("2")
        advanceTimeBy(1.seconds)
        assertEquals(listOf("1", "2"), page.texts)
        assertEquals(listOf(Delivery.Failed, Delivery.Failed), page.deliveries)
        page.discard(page.thread.value.value!!.first().message)
        runCurrent()
        assertEquals(listOf("2"), page.texts)
        allowed = true
        page.sendAgain()
        advanceTimeBy(1.seconds)
        assertEquals(listOf(Delivery.Sent), page.deliveries)
    }

    @Test fun `a message is sent although the page was left`() = runTest(timeout = 30.seconds) {
        val page = page {
            if (it.method == HttpMethod.Post && it.table == "messages") delay(5.seconds)
            reply(it)
        }
        val store = ViewModelStore().apply { put("page", page) }
        page.write("Bonjour")
        runCurrent()
        store.clear()
        advanceTimeBy(6.seconds)
        assertEquals(listOf("Bonjour"), stored.map { it.body })
        val again = page { awaitCancellation() }
        assertEquals("it is there when the page is opened again", listOf("Bonjour"), again.texts)
    }

    @Test fun `what is sent while the messages are still loading does not disappear`() = runTest(timeout = 30.seconds) {
        stored += message(1)
        val page = page {
            if (it.method == HttpMethod.Get && it.table == "messages") {
                val answer = reply(it)
                delay(20.seconds)
                answer
            } else {
                reply(it)
            }
        }
        page.write("Bonjour")
        runCurrent()
        assertEquals(listOf("Bonjour"), page.texts)
        advanceTimeBy(1.seconds)
        assertEquals("sent, but the others are not there yet", listOf("Bonjour"), page.texts)
        assertEquals(listOf(Delivery.Sent), page.deliveries)
        assertTrue("and the page says so", page.older.value.loading)
        advanceTimeBy(20.seconds)
        assertEquals(listOf("text 1", "Bonjour"), page.texts)
        assertEquals(Older(end = true), page.older.value)
    }

    @Test fun `what is typed is still there when Android closed the app in the background`() = runTest(timeout = 30.seconds) {
        val handle = SavedStateHandle(mapOf("id" to "c1"))
        page(handle).type("Je peux commencer lundi")
        val again = page(SavedStateHandle.createHandle(handle.savedStateProvider().saveState(), null))
        assertEquals("Je peux commencer lundi", again.draft.value)
    }

    @Test fun `messages count as read only while the page is on the screen`() = runTest(timeout = 30.seconds) {
        stored += listOf(message(1, read = false), message(2, read = false))
        val page = page()
        advanceTimeBy(1.seconds)
        assertEquals("behind another page or in the background", 0, requests("mark_conversation_read", HttpMethod.Post).size)
        val before = changes.version(setOf(Topic.Inbox)) to changes.version(setOf(Topic.Notifications))
        page.onScreen(true)
        advanceTimeBy(1.seconds)
        assertEquals(1, requests("mark_conversation_read", HttpMethod.Post).size)
        val after = changes.version(setOf(Topic.Inbox)) to changes.version(setOf(Topic.Notifications))
        assertEquals("the numbers follow", before.first + 1 to before.second + 1, after)
        page.onScreen(false)
        live.arrived(message(3, read = false).also { stored += it })
        advanceTimeBy(1.seconds)
        assertEquals(listOf("text 1", "text 2", "text 3"), page.texts)
        assertEquals(1, requests("mark_conversation_read", HttpMethod.Post).size)
        page.onScreen(true)
        advanceTimeBy(1.seconds)
        assertEquals(2, requests("mark_conversation_read", HttpMethod.Post).size)
        page.onScreen(false)
        page.onScreen(true)
        advanceTimeBy(1.seconds)
        assertEquals("there is nothing new", 2, requests("mark_conversation_read", HttpMethod.Post).size)
    }

    @Test fun `a message that comes while the last one is being marked as read is marked too`() = runTest(timeout = 30.seconds) {
        stored += message(1, read = false)
        val page = page {
            if (it.table == "mark_conversation_read") delay(5.seconds)
            reply(it)
        }
        page.onScreen(true)
        advanceTimeBy(1.seconds)
        live.arrived(message(3, read = false))
        advanceTimeBy(20.seconds)
        assertEquals(2, requests("mark_conversation_read", HttpMethod.Post).size)
    }

    @Test fun `messages come and are read while the page is open`() = runTest(timeout = 30.seconds) {
        stored += listOf(message(1), message(2, read = false))
        val page = page()
        assertEquals(listOf(null, Delivery.Sent), page.deliveries)
        live.arrived(message(2))
        live.arrived(message(3))
        live.arrived(message(4).copy(conversationId = "c2"))
        runCurrent()
        assertEquals("another conversation has its own page", listOf("m1", "m2", "m3"), page.ids)
        assertEquals("the company has read it", listOf(null, Delivery.Read, null), page.deliveries)
        assertEquals("nothing is loaded for it", 1, requests("messages").size)
        assertEquals("the next time they are there at once", listOf("m1", "m2", "m3"), cache.of("w1").messages("c1").read()?.map { it.id })
    }

    @Test fun `older messages follow until the first one`() = runTest(timeout = 30.seconds) {
        stored += (1..120).map { message(it) }
        val page = page()
        assertEquals((71..120).map { "m$it" }, page.ids)
        assertEquals(Older(), page.older.value)
        page.showOlder()
        page.showOlder()
        runCurrent()
        assertEquals("asking twice loads once", (21..120).map { "m$it" }, page.ids)
        assertEquals(Older(), page.older.value)
        page.showOlder()
        runCurrent()
        assertEquals(120, page.ids?.size)
        assertEquals(Older(end = true), page.older.value)
        page.showOlder()
        runCurrent()
        assertEquals(3, requests("messages").size)
        assertEquals("only the newest ones are kept on the phone", 50, cache.of("w1").messages("c1").read()?.size)
    }

    @Test fun `older messages that could not be loaded can be asked for again`() = runTest(timeout = 30.seconds) {
        var network = true
        stored += (1..60).map { message(it) }
        val page = page { if (network) reply(it) else throw IOException("no network") }
        network = false
        page.showOlder()
        runCurrent()
        assertTrue(page.older.value.loading)
        advanceTimeBy(30.seconds)
        assertEquals(ErrorKind.Network, page.older.value.error?.kind)
        assertEquals("the others stay", 50, page.ids?.size)
        network = true
        page.showOlder()
        runCurrent()
        assertEquals(60, page.ids?.size)
        assertNull(page.older.value.error)
    }

    @Test fun `loading again keeps the older messages`() = runTest(timeout = 30.seconds) {
        stored += (1..100).map { message(it) }
        val page = page()
        page.showOlder()
        runCurrent()
        stored += (101..110).map { message(it) }
        changes.announce(Topic.Messages)
        runCurrent()
        assertEquals("none is missing in between", (1..110).map { "m$it" }, page.ids)
    }

    @Test fun `after a long absence no message is missing without a word`() = runTest(timeout = 30.seconds) {
        stored += (1..20).map { message(it) }
        val page = page()
        assertTrue(page.older.value.end)
        stored += (21..100).map { message(it) }
        live.arrived(message(100)) // the first one after the connection is back
        changes.announce(Topic.Messages)
        runCurrent()
        assertEquals("the page starts again at the end", (51..100).map { "m$it" }, page.ids)
        assertFalse("those in between can be loaded", page.older.value.end)
        page.showOlder()
        runCurrent()
        assertEquals((1..100).map { "m$it" }, page.ids)
    }

    @Test fun `the messages of a page that is not shown are not loaded`() = runTest(timeout = 30.seconds) {
        val handle = SavedStateHandle(mapOf("id" to "c1"))
        server = FakeServer(this) { reply(it) }
        val client = server.client(session("t", 50.minutes, "w1"))
        val messaging = MessagingRepository(client)
        val connection = LiveConnection(client, backgroundScope)
        live = LiveUpdates(connection, auth, messaging, NotificationsRepository(client), server.keeper, changes, backgroundScope)
        val outbox = Outbox(auth, messaging, live, cache, changes, notices, backgroundScope)
        val page = ChatViewModel(handle, pageTools(auth, cache, changes), messaging, outbox, live)
        val watching = launch { page.thread.collect {} }
        advanceTimeBy(1.seconds)
        page.onScreen(true)
        advanceTimeBy(1.seconds)
        page.onScreen(false)
        watching.cancel()
        advanceTimeBy(1.minutes)
        val before = requests("messages").size
        changes.announce(Topic.Messages)
        advanceTimeBy(1.minutes)
        assertEquals(before, requests("messages").size)
    }
}
