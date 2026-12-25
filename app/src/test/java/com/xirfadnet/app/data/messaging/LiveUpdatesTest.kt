package com.xirfadnet.app.data.messaging

import com.xirfadnet.app.core.load.Changes
import com.xirfadnet.app.core.load.Topic
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.model.Message
import com.xirfadnet.app.testing.FakeAuthRepository
import com.xirfadnet.app.testing.FakeServer
import com.xirfadnet.app.testing.accessToken
import com.xirfadnet.app.testing.loaders
import com.xirfadnet.app.testing.look
import com.xirfadnet.app.testing.session
import com.xirfadnet.app.testing.sessionJson
import com.xirfadnet.app.testing.table
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.user.UserSession
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** The unread counts and the live connection. The test server has no live connection: it never comes about. */
class LiveUpdatesTest {
    private val auth = FakeAuthRepository().apply { user("u1") }
    private val changes = Changes()
    private lateinit var server: FakeServer

    private suspend fun TestScope.live(
        stored: UserSession = session("t", 50.minutes),
        answer: suspend FakeServer.(count: String) -> FakeServer.Reply,
    ): LiveUpdates {
        server = FakeServer(this) { request -> answer(request.table) }
        val client = server.client(stored)
        return LiveUpdates(
            LiveConnection(client, backgroundScope), auth, MessagingRepository(client), NotificationsRepository(client),
            server.keeper, changes, backgroundScope,
        )
    }

    private fun FakeServer.count(name: String, messages: Int = 3, notifications: Int = 5) =
        if (name == "unread_message_count") json("$messages") else json("[]", range = "*/$notifications")

    /** How often the live connection was tried. */
    private val tries get() = server.requests.count { it.table == "websocket" }

    @Test fun `both counts are asked for at the same time`() = runTest(timeout = 30.seconds) {
        val live = live { name ->
            delay(2.seconds)
            count(name)
        }
        live.start()
        advanceTimeBy(2.5.seconds)
        assertEquals(UnreadCounts(messages = 3, notifications = 5), live.unread.value)
    }

    @Test fun `a slow count does not hold back the other one`() = runTest(timeout = 30.seconds) {
        val live = live { name ->
            if (name == "unread_message_count") delay(20.seconds)
            count(name)
        }
        live.start()
        advanceTimeBy(1.seconds)
        assertEquals("not known yet is not the same as none", UnreadCounts(messages = null, notifications = 5), live.unread.value)
    }

    @Test fun `several changes in a row are counted once more, not once each`() = runTest(timeout = 30.seconds) {
        val live = live { name ->
            delay(2.seconds)
            count(name)
        }
        live.start()
        advanceTimeBy(3.seconds)
        val before = server.requests.size
        repeat(8) { changes.announce(Topic.Inbox, Topic.Notifications) }
        advanceTimeBy(10.seconds)
        val added = server.requests.size - before
        assertTrue("one count and at most one after it, each of 2 requests; not $added requests", added <= 4)
    }

    @Test fun `nothing is counted any more for somebody who has logged out`() = runTest(timeout = 30.seconds) {
        val live = live { name -> count(name) }
        live.start()
        advanceTimeBy(1.seconds)
        auth.state.value = AuthState.SignedOut
        advanceTimeBy(1.seconds)
        var before = server.requests.size
        changes.announce(Topic.Inbox, Topic.Notifications)
        advanceTimeBy(1.seconds)
        assertEquals(0, server.requests.size - before)
        assertEquals(UnreadCounts(), live.unread.value)
        auth.user("u2")
        advanceTimeBy(1.seconds)
        before = server.requests.size
        changes.announce(Topic.Inbox, Topic.Notifications)
        advanceTimeBy(1.seconds)
        val asked = server.requests.drop(before)
        assertEquals("messages and notifications, once each", 2, asked.size)
        assertEquals(listOf("eq.u2"), asked.mapNotNull { it.url.parameters["user_id"] })
    }

    @Test fun `after reading something elsewhere the counts follow`() = runTest(timeout = 30.seconds) {
        var unread = 3
        val live = live { name -> count(name, messages = unread) }
        live.start()
        advanceTimeBy(1.seconds)
        unread = 0
        changes.announce(Topic.Inbox)
        advanceTimeBy(1.seconds)
        assertEquals(0L, live.unread.value.messages)
    }

    @Test fun `a new message is told at once, and the pages load once for everything around it`() = runTest(timeout = 30.seconds) {
        val live = live { name -> count(name) }
        live.start()
        advanceTimeBy(1.seconds)
        val told = mutableListOf<Message>()
        backgroundScope.launch { live.messages.collect { told += it } }
        runCurrent()
        val before = server.requests.size
        // One message is three changes on the server: the message, its conversation and the notification
        live.arrived(Message("m1", "c1", "e1", "Bonjour", createdAt = "2026-12-20T08:00:00Z"))
        runCurrent()
        assertEquals(listOf("m1"), told.map { it.id })
        advanceTimeBy(100.milliseconds)
        live.inboxChanged()
        advanceTimeBy(100.milliseconds)
        live.notified("message_new")
        advanceTimeBy(2.seconds)
        assertEquals("the messages and the notifications are counted once", 2, server.requests.size - before)
    }

    @Test fun `a message of the user that was read elsewhere changes nothing in the list`() = runTest(timeout = 30.seconds) {
        val live = live { name -> count(name) }
        live.start()
        advanceTimeBy(1.seconds)
        val before = changes.version(setOf(Topic.Inbox))
        live.arrived(Message("m1", "c1", "u1", "Bonjour", readAt = "2026-12-20T08:01:00Z", createdAt = "2026-12-20T08:00:00Z"))
        advanceTimeBy(2.seconds)
        assertEquals(before, changes.version(setOf(Topic.Inbox)))
        live.arrived(Message("m2", "c1", "e1", "Bonjour", readAt = "2026-12-20T08:01:00Z", createdAt = "2026-12-20T08:00:00Z"))
        advanceTimeBy(2.seconds)
        assertEquals("the user has read it on the website", before + 1, changes.version(setOf(Topic.Inbox)))
    }

    @Test fun `a notification has the pages it is about load again`() = runTest(timeout = 30.seconds) {
        val live = live { name -> count(name) }
        live.start()
        advanceTimeBy(1.seconds)
        fun changed(type: String?) = Topic.entries.associateWith { changes.version(setOf(it)) }.let { before ->
            live.notified(type)
            advanceTimeBy(2.seconds)
            Topic.entries.filter { changes.version(setOf(it)) != before[it] }.toSet()
        }
        assertEquals(setOf(Topic.Notifications, Topic.Applicants, Topic.Jobs), changed("application_new"))
        assertEquals(setOf(Topic.Notifications, Topic.Applications), changed("application_status"))
        assertEquals(setOf(Topic.Notifications, Topic.Profile), changed("review_new"))
        assertEquals(setOf(Topic.Notifications, Topic.Documents, Topic.Profile), changed("verification_approved"))
        assertEquals(setOf(Topic.Notifications, Topic.Documents, Topic.Profile), changed("verification_rejected"))
        assertEquals(setOf(Topic.Notifications, Topic.Tenders), changed("tender_bid"))
        assertEquals(setOf(Topic.Notifications), changed("message_new"))
        assertEquals("one was read or deleted elsewhere", setOf(Topic.Notifications), changed(null))
    }

    @Test fun `what may have happened before the connection was there is asked for`() = runTest(timeout = 30.seconds) {
        val live = live { name -> count(name) }
        live.start()
        advanceTimeBy(1.seconds)
        val before = changes.version(setOf(Topic.Messages))
        val requests = server.requests.size
        val returns = changes.returns.value
        live.connected()
        advanceTimeBy(1.seconds)
        assertEquals("other pages ask for what they are missing", returns + 1, changes.returns.value)
        assertEquals(before + 1, changes.version(setOf(Topic.Messages)))
        assertEquals(2, server.requests.size - requests)
    }

    @Test fun `once the connection is there, an open page loads once`() = runTest(timeout = 30.seconds) {
        val live = live { name -> count(name) }
        live.start()
        var loads = 0
        val page = loaders(changes = changes).one(backgroundScope, Topic.Messages) { AppResult.Success(++loads) }
        look(page.state)
        assertEquals(1, loads)
        advanceTimeBy(40.seconds)
        live.connected()
        advanceTimeBy(5.seconds)
        assertEquals(2, loads)
    }

    @Test fun `the number on the bell follows what the user reads at once`() = runTest(timeout = 30.seconds) {
        val live = live { name -> count(name, notifications = 2) }
        live.start()
        advanceTimeBy(1.seconds)
        live.read(all = false)
        assertEquals(1L, live.unread.value.notifications)
        live.read(all = true)
        assertEquals(0L, live.unread.value.notifications)
        live.read(all = false)
        assertEquals(0L, live.unread.value.notifications)
        assertEquals("the messages are something else", 3L, live.unread.value.messages)
    }

    @Test fun `signing out empties the counts`() = runTest(timeout = 30.seconds) {
        val live = live { name -> count(name) }
        live.start()
        advanceTimeBy(1.seconds)
        auth.signOut()
        advanceTimeBy(1.seconds)
        assertEquals(UnreadCounts(), live.unread.value)
    }

    @Test fun `in the background nobody tries to open the live connection`() = runTest(timeout = 30.seconds) {
        val live = live(session(accessToken(), 50.minutes)) { name -> count(name) }
        live.start()
        advanceTimeBy(1.minutes)
        assertTrue("on the screen it is tried again and again: $tries times", tries > 2)
        live.stop()
        advanceTimeBy(1.seconds)
        val before = tries
        advanceTimeBy(10.minutes)
        assertEquals("nobody listens", before, tries)
        live.start()
        advanceTimeBy(30.seconds)
        assertTrue("back on the screen it is tried again", tries > before)
    }

    @Test fun `the live connection waits for a token that can be used`() = runTest(timeout = 30.seconds) {
        var network = false
        val live = live(session(accessToken(), 50.minutes)) { name ->
            when {
                name != "token" -> count(name)
                network -> json(sessionJson(accessToken()))
                else -> throw IOException("no network")
            }
        }
        live.start()
        advanceTimeBy(1.minutes)
        server.supabase.auth.importSession(session("ended", (-5).minutes), autoRefresh = false)
        advanceTimeBy(1.seconds)
        val before = tries
        advanceTimeBy(10.minutes)
        assertEquals("the server would refuse to tell this user anything", before, tries)
        network = true
        advanceTimeBy(1.minutes)
        assertTrue("the token was renewed", tries > before)
    }
}
