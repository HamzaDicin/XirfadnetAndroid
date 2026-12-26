package com.xirfadnet.app.data.messaging

import com.xirfadnet.app.core.load.Changes
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.testing.FakeAuthRepository
import com.xirfadnet.app.testing.FakeLive
import com.xirfadnet.app.testing.FakeServer
import com.xirfadnet.app.testing.accessToken
import com.xirfadnet.app.testing.session
import io.github.jan.supabase.auth.auth
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** New messages and notifications reach the app without asking, and go on doing so whatever happens to the connection. */
class LiveConnectionTest {
    private val auth = FakeAuthRepository().apply { user("u1") }
    private val changes = Changes()
    private lateinit var requests: FakeServer
    private lateinit var server: FakeLive
    private lateinit var live: LiveUpdates
    private val told = mutableListOf<String>()
    private var sent = 0

    private suspend fun TestScope.start(listensAfter: Duration = Duration.ZERO, onConnect: suspend () -> Unit = {}) {
        requests = FakeServer(this) { json("0") }
        server = FakeLive(requests.keeper, backgroundScope)
        server.listensAfter = listensAfter
        server.onConnect = onConnect
        val client = requests.client(session(accessToken(), 50.minutes), server)
        live = LiveUpdates(
            LiveConnection(client, backgroundScope), auth, MessagingRepository(client), NotificationsRepository(client),
            requests.keeper, changes, backgroundScope,
        )
        backgroundScope.launch { live.messages.collect { told += it.id } }
        live.start()
        advanceTimeBy(2.seconds)
    }

    private suspend fun logOut() {
        auth.state.value = AuthState.SignedOut
        requests.supabase.auth.clearSession()
    }

    private suspend fun logIn(userId: String) {
        requests.supabase.auth.importSession(session(accessToken(), 50.minutes, userId), autoRefresh = false)
        auth.user(userId)
    }

    /** Somebody writes to the user: does the app hear of it? */
    private fun TestScope.hears(): Boolean {
        val id = "m${++sent}"
        server.added("messages", "id" to id, "conversation_id" to "c1", "sender_id" to "e1", "body" to "Bonjour", "created_at" to "2026-12-20T08:00:00Z")
        advanceTimeBy(1.seconds)
        return id in told
    }

    @Test fun `a new message is told by the server`() = runTest(timeout = 30.seconds) {
        start()
        assertTrue(hears())
        assertEquals("one connection, joined once", listOf(1), server.connections.map { it.joins })
    }

    @Test fun `what happened until the server listened is asked for`() = runTest(timeout = 30.seconds) {
        start(listensAfter = 5.seconds)
        assertFalse("the channel is joined, but the server does not listen yet", hears())
        val before = changes.returns.value
        advanceTimeBy(5.seconds)
        assertEquals("the pages and the counts ask for what they have missed", before + 1, changes.returns.value)
        assertTrue(hears())
    }

    @Test fun `a lost connection is opened again`() = runTest(timeout = 30.seconds) {
        start()
        server.connections.last().lose()
        advanceTimeBy(15.seconds)
        assertTrue(hears())
        assertEquals(listOf(1, 1), server.connections.map { it.joins })
    }

    @Test fun `a short pause while the connection is opened again does not join twice`() = runTest(timeout = 30.seconds) {
        start()
        server.connections.last().lose()
        advanceTimeBy(2.seconds)
        live.stop() // the photo picker, a permission, a link from another app
        advanceTimeBy(1.seconds)
        live.start()
        advanceTimeBy(15.seconds)
        assertEquals(listOf(1, 1), server.connections.map { it.joins })
        assertTrue(hears())
    }

    @Test fun `without a network at the start it is joined once as soon as there is one`() = runTest(timeout = 30.seconds) {
        start { throw IOException("no network") }
        advanceTimeBy(1.minutes)
        assertEquals(0, server.connections.size)
        server.onConnect = {}
        advanceTimeBy(15.seconds)
        assertEquals(listOf(1), server.connections.map { it.joins })
        assertTrue(hears())
    }

    @Test fun `a short pause while an attempt fails is not the end of all attempts`() = runTest(timeout = 30.seconds) {
        start()
        server.onConnect = {
            delay(10.seconds)
            throw IOException("timeout")
        }
        server.connections.last().lose()
        advanceTimeBy(12.seconds) // in the middle of the attempt
        live.stop()
        advanceTimeBy(1.seconds)
        live.start()
        server.onConnect = {}
        advanceTimeBy(1.minutes)
        assertTrue(hears())
        server.connections.last().lose()
        advanceTimeBy(1.minutes)
        assertTrue("lost once more", hears())
    }

    @Test fun `whoever is back at once goes on hearing`() = runTest(timeout = 30.seconds) {
        start()
        server.sending = 1.seconds
        live.stop()
        live.start()
        advanceTimeBy(5.seconds)
        assertTrue(hears())
        assertEquals(listOf(2), server.connections.map { it.joins })
    }

    @Test fun `a connection that comes about after the app was left is closed again`() = runTest(timeout = 30.seconds) {
        start { delay(1.minutes) } // a very slow network
        live.stop()
        advanceTimeBy(5.minutes)
        assertEquals(listOf(false), server.connections.map { it.open })
        server.onConnect = {}
        live.start()
        advanceTimeBy(5.seconds)
        assertTrue(hears())
    }

    @Test fun `a short pause keeps the connection, a long one closes it`() = runTest(timeout = 30.seconds) {
        start()
        live.stop()
        advanceTimeBy(5.seconds)
        live.start()
        advanceTimeBy(1.minutes)
        assertTrue(hears())
        assertEquals("the same connection", 1, server.connections.size)
        live.stop()
        advanceTimeBy(5.minutes)
        assertEquals("nobody listens", listOf(false), server.connections.map { it.open })
        live.start()
        advanceTimeBy(5.seconds)
        assertTrue(hears())
        assertEquals(1, server.connections.last().joins)
    }

    @Test fun `whoever logs in next hears of their own`() = runTest(timeout = 30.seconds) {
        start()
        logOut()
        advanceTimeBy(1.seconds)
        assertFalse(hears())
        logIn("u2")
        advanceTimeBy(5.seconds)
        assertTrue(hears())
    }

    @Test fun `nothing is sent any more to somebody who has logged out`() = runTest(timeout = 30.seconds) {
        start()
        assertEquals(setOf("realtime:user-u1"), server.connections.last().channels)
        logOut()
        advanceTimeBy(1.seconds)
        assertEquals(emptySet<String>(), server.connections.last().channels)
        server.onJoin = { FakeLive.UNANSWERED }
        logIn("u2")
        advanceTimeBy(1.seconds)
        assertEquals("not answered yet", setOf("realtime:user-u2"), server.connections.last().channels)
        logOut()
        advanceTimeBy(1.seconds)
        assertEquals(emptySet<String>(), server.connections.last().channels)
    }

    @Test fun `a channel the server has closed is joined again`() = runTest(timeout = 30.seconds) {
        start()
        server.connections.last().close()
        advanceTimeBy(1.minutes)
        assertTrue(hears())
    }

    @Test fun `after many refusals it is tried again later`() = runTest(timeout = 30.seconds) {
        start()
        server.onJoin = { FakeLive.REFUSED }
        server.connections.last().lose()
        advanceTimeBy(5.minutes)
        val joins = server.connections.sumOf { it.joins }
        assertTrue("not all the time: $joins joins in 5 minutes", joins < 60)
        server.onJoin = { FakeLive.OK }
        advanceTimeBy(1.minutes)
        assertTrue(hears())
    }

    @Test fun `a join that is never answered is not the end`() = runTest(timeout = 30.seconds) {
        start()
        server.onJoin = { FakeLive.LOST }
        server.connections.last().lose()
        advanceTimeBy(15.seconds)
        assertFalse(hears())
        server.onJoin = { FakeLive.OK }
        advanceTimeBy(1.minutes)
        assertTrue(hears())
    }
}
