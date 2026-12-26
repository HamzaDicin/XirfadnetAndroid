package com.xirfadnet.app.data.messaging

import androidx.compose.runtime.getValue
import com.xirfadnet.app.R
import com.xirfadnet.app.core.load.Changes
import com.xirfadnet.app.core.load.Topic
import com.xirfadnet.app.core.result.ErrorKind
import com.xirfadnet.app.core.ui.Notices
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.data.auth.user
import com.xirfadnet.app.data.model.Message
import com.xirfadnet.app.testing.FakeAuthRepository
import com.xirfadnet.app.testing.FakeServer
import com.xirfadnet.app.testing.FakeUserCacheDao
import com.xirfadnet.app.testing.sent
import com.xirfadnet.app.testing.session
import com.xirfadnet.app.testing.table
import com.xirfadnet.app.testing.userCache
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private const val SERVER_TIME = "2026-12-20T08:00:00Z"

/** What the user writes reaches the server in this order and once, whatever the connection does meanwhile. */
class OutboxTest {
    private val auth = FakeAuthRepository().apply { user("w1") }
    private val changes = Changes()
    private val notices = Notices()
    private val dao = FakeUserCacheDao()
    private val cache = userCache(dao)
    private lateinit var server: FakeServer
    private lateinit var live: LiveUpdates

    private suspend fun TestScope.outbox(answer: suspend FakeServer.(HttpRequestData) -> FakeServer.Reply = { stored(it) }): Outbox {
        server = FakeServer(this) { if (it.table == "messages") answer(it) else json("[]") }
        val client = server.client(session("t", 50.minutes, "w1"))
        val messaging = MessagingRepository(client)
        val connection = LiveConnection(client, backgroundScope)
        live = LiveUpdates(connection, auth, messaging, NotificationsRepository(client), server.keeper, changes, backgroundScope)
        return Outbox(auth, messaging, live, cache, changes, notices, backgroundScope).also { runCurrent() }
    }

    /** The live connection cannot come about here, and is tried again and again. */
    private val posts get() = server.requests.filter { it.table == "messages" }

    private val HttpRequestData.message get() = Json.parseToJsonElement(sent).run { if (this is JsonArray) jsonArray.single() else this }.jsonObject
    private val HttpRequestData.text get() = message.getValue("body").jsonPrimitive.content
    private val HttpRequestData.messageId get() = message.getValue("id").jsonPrimitive.content

    /** The message as the database keeps it, with its own time. */
    private fun FakeServer.stored(request: HttpRequestData) = json("[${JsonObject(request.message + ("created_at" to JsonPrimitive(SERVER_TIME)))}]")

    private fun FakeServer.refused() = json("""{"message":"new row violates row-level security policy","code":"42501"}""", HttpStatusCode.Forbidden)

    private val Outbox.texts get() = unsent.value.map { it.message.body }
    private val Outbox.problems get() = unsent.value.map { it.problem }

    private fun TestScope.arrived() = mutableListOf<Message>().also { list ->
        backgroundScope.launch { live.messages.collect { list += it } }
        runCurrent()
    }

    private fun TestScope.said() = mutableListOf<UiText>().also { list ->
        backgroundScope.launch { notices.messages.collect { list += it.text } }
        runCurrent()
    }

    @Test fun `a message is there at once, and handed over when the server has it`() = runTest(timeout = 30.seconds) {
        val outbox = outbox {
            delay(5.seconds)
            stored(it)
        }
        val arrived = arrived()
        outbox.send("c1", "  Bonjour \n")
        assertEquals(listOf("Bonjour"), outbox.texts)
        assertEquals("w1", outbox.unsent.value.single().message.senderId)
        advanceTimeBy(4.seconds)
        assertEquals(listOf(null), outbox.problems)
        assertEquals(emptyList<Message>(), arrived)
        advanceTimeBy(2.seconds)
        assertEquals(emptyList<Unsent>(), outbox.unsent.value)
        assertEquals("the server's time counts", listOf("Bonjour" to SERVER_TIME), arrived.map { it.body to it.createdAt })
        assertEquals("the message keeps its id", posts.single().messageId, arrived.single().id)
    }

    @Test fun `messages are sent one after the other, in the order they were written`() = runTest(timeout = 30.seconds) {
        val outbox = outbox {
            delay(2.seconds)
            stored(it)
        }
        listOf("1", "2", "3").forEach { outbox.send("c1", it) }
        advanceTimeBy(1.seconds)
        assertEquals(listOf("1"), posts.map { it.text })
        advanceTimeBy(10.seconds)
        assertEquals(listOf("1", "2", "3"), posts.map { it.text })
        assertEquals(emptyList<String>(), outbox.texts)
    }

    @Test fun `what cannot be sent without a network is told once and sent when the network is back`() = runTest(timeout = 30.seconds) {
        var network = false
        val outbox = outbox { if (network) stored(it) else throw IOException("no network") }
        val said = said()
        outbox.send("c1", "1")
        outbox.send("c1", "2")
        advanceTimeBy(1.seconds)
        assertEquals(listOf(ErrorKind.Network, ErrorKind.Network), outbox.problems)
        assertEquals("the second one would not arrive either", listOf("1"), posts.map { it.text })
        assertEquals(listOf(R.string.app_messageNotSent), said.map { (it as UiText.Res).id })
        network = true
        outbox.retry()
        advanceTimeBy(1.seconds)
        assertEquals(emptyList<String>(), outbox.texts)
        assertEquals(listOf("1", "1", "2"), posts.map { it.text })
        assertEquals("it is the same message", 1, posts.take(2).map { it.messageId }.toSet().size)
    }

    @Test fun `a bad connection is tried again by itself, less and less often`() = runTest(timeout = 30.seconds) {
        var network = false
        val outbox = outbox { if (network) stored(it) else throw IOException("no network") }
        val said = said()
        outbox.send("c1", "1")
        advanceTimeBy(1.minutes)
        assertTrue("tried ${posts.size} times", posts.size in 3..6)
        advanceTimeBy(10.hours)
        assertTrue("tried ${posts.size} times", posts.size < 20)
        assertEquals("the user has been told already", 1, said.size)
        network = true
        outbox.send("c1", "2")
        advanceTimeBy(1.seconds)
        assertEquals("the first one goes first", listOf("1", "2"), posts.takeLast(2).map { it.text })
        assertEquals(emptyList<String>(), outbox.texts)
    }

    @Test fun `a server that cannot answer at the moment is tried again by itself`() = runTest(timeout = 30.seconds) {
        val answers = mutableListOf(503 to """{"message":"Service unavailable"}""", 502 to "<html>Bad gateway</html>", 504 to "", 520 to "", 408 to "")
        val outbox = outbox { answers.removeFirstOrNull()?.let { (status, body) -> json(body, HttpStatusCode.fromValue(status)) } ?: stored(it) }
        val said = said()
        outbox.send("c1", "1")
        outbox.send("c1", "2")
        advanceTimeBy(1.seconds)
        assertEquals("the second one would not be taken either", listOf("1"), posts.map { it.text })
        advanceTimeBy(5.minutes)
        assertEquals(List(6) { "1" } + "2", posts.map { it.text })
        assertEquals(emptyList<String>(), outbox.texts)
        val notice = UiText.Res(R.string.app_messageNotSent, listOf(UiText.Res(R.string.errors_generic)))
        assertEquals("the internet of the phone is not to blame", listOf(notice), said)
    }

    @Test fun `what could not be sent leaves as soon as the live connection is back`() = runTest(timeout = 30.seconds) {
        var network = false
        val outbox = outbox { if (network) stored(it) else throw IOException("no network") }
        outbox.send("c1", "1")
        advanceTimeBy(10.hours)
        val before = posts.size
        network = true
        live.connected()
        advanceTimeBy(1.seconds)
        assertEquals(before + 1, posts.size)
        assertEquals(emptyList<String>(), outbox.texts)
    }

    @Test fun `a message that makes the server fail is not sent again by itself`() = runTest(timeout = 30.seconds) {
        val outbox = outbox { json("""{"message":"internal error","code":"XX000"}""", HttpStatusCode.InternalServerError) }
        outbox.send("c1", "1")
        advanceTimeBy(10.minutes)
        assertEquals(1, posts.size)
        assertEquals(listOf(ErrorKind.Generic), outbox.problems)
    }

    @Test fun `a refused message does not hold back the others and is not sent again by itself`() = runTest(timeout = 30.seconds) {
        var allowed = false
        val outbox = outbox { if (allowed || it.text != "1") stored(it) else refused() }
        val said = said()
        outbox.send("c1", "1")
        outbox.send("c1", "2")
        outbox.send("c2", "3")
        advanceTimeBy(1.minutes)
        outbox.retry()
        advanceTimeBy(1.minutes)
        assertEquals(listOf("1", "2", "3"), posts.map { it.text })
        assertEquals(listOf("1" to ErrorKind.Forbidden), outbox.unsent.value.map { it.message.body to it.problem })
        assertEquals(1, said.size)
        outbox.sendAgain("c2")
        advanceTimeBy(1.seconds)
        assertEquals("another conversation", 3, posts.size)
        outbox.sendAgain("c1")
        advanceTimeBy(1.seconds)
        assertEquals("the user asked again and gets an answer again", 2, said.size)
        allowed = true
        outbox.sendAgain("c1")
        advanceTimeBy(1.seconds)
        assertEquals(emptyList<String>(), outbox.texts)
    }

    @Test fun `the user can give up a message that was refused`() = runTest(timeout = 30.seconds) {
        val outbox = outbox { refused() }
        outbox.send("c1", "1")
        outbox.send("c1", "2")
        advanceTimeBy(1.seconds)
        outbox.discard(outbox.unsent.value.first().message.id)
        assertEquals(listOf("2"), outbox.texts)
    }

    @Test fun `a message that arrived although its answer was lost is not sent twice`() = runTest(timeout = 30.seconds) {
        val outbox = outbox { request ->
            if (requests.count { it.table == request.table } == 1) throw IOException("the answer was lost")
            json("""{"code":"23505","message":"duplicate key value violates unique constraint \"messages_pkey\""}""", HttpStatusCode.Conflict)
        }
        val before = changes.version(setOf(Topic.Messages))
        val arrived = arrived()
        outbox.send("c1", "1")
        advanceTimeBy(1.minutes)
        assertEquals(2, posts.size)
        assertEquals(emptyList<Unsent>(), outbox.unsent.value)
        assertEquals(listOf("1"), arrived.map { it.body })
        assertEquals("the page asks for the time it was sent at", before + 1, changes.version(setOf(Topic.Messages)))
    }

    @Test fun `what was written is sent after the app was closed and opened again`() = runTest(timeout = 30.seconds) {
        val first = outbox { throw IOException("no network") }
        first.send("c1", "1")
        first.send("c1", "2")
        advanceTimeBy(1.seconds)
        val said = said()
        val second = outbox()
        second.send("c1", "3")
        advanceTimeBy(1.seconds)
        assertEquals(listOf("1", "2", "3"), posts.map { it.text })
        assertEquals(emptyList<Unsent>(), second.unsent.value)
        assertEquals(emptyList<Unsent>(), cache.of("w1").unsent.read())
        assertEquals(emptyList<UiText>(), said)
    }

    @Test fun `nothing is sent in the name of somebody else`() = runTest(timeout = 30.seconds) {
        val outbox = outbox { throw IOException("no network") }
        outbox.send("c1", "1")
        advanceTimeBy(1.seconds)
        auth.user("e1")
        runCurrent()
        assertEquals(emptyList<Unsent>(), outbox.unsent.value)
        val before = posts.size
        outbox.retry()
        advanceTimeBy(1.hours)
        assertEquals(before, posts.size)
        outbox.send("c1", "2")
        assertEquals(listOf("e1"), outbox.unsent.value.map { it.message.senderId })
    }

    @Test fun `a conversation opens with what was sent after its page was left`() = runTest(timeout = 30.seconds) {
        val copy = cache.of("w1").messages("c1")
        copy.write(listOf(Message("m1", "c1", "e1", "Vous êtes libre ?", createdAt = "2026-12-20T07:00:00Z")))
        val outbox = outbox()
        outbox.send("c1", "Oui")
        advanceTimeBy(1.seconds)
        assertEquals(listOf("Vous êtes libre ?", "Oui"), copy.read()?.map { it.body })
    }
}
