package com.xirfadnet.app.data.messaging

import com.xirfadnet.app.core.load.Changes
import com.xirfadnet.app.core.load.Topic
import com.xirfadnet.app.testing.FakeAuthRepository
import com.xirfadnet.app.testing.FakeServer
import com.xirfadnet.app.testing.session
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** The unread counts and the live connection. The test server has no live connection: it never comes about. */
class LiveUpdatesTest {
    private val auth = FakeAuthRepository().apply { user("u1") }
    private val changes = Changes()
    private lateinit var server: FakeServer

    private suspend fun TestScope.live(answer: suspend FakeServer.(count: String) -> FakeServer.Reply): LiveUpdates {
        server = FakeServer(this) { request -> answer(request.url.encodedPath.substringAfterLast('/')) }
        val client = server.client(session("t", 50.minutes))
        return LiveUpdates(client, auth, MessagingRepository(client), NotificationsRepository(client), server.keeper, changes, backgroundScope)
    }

    private fun FakeServer.count(name: String, messages: Int = 3, notifications: Int = 5) =
        if (name == "unread_message_count") json("$messages") else json("[]", range = "*/$notifications")

    @Test fun `both counts are asked for at the same time`() = runTest(timeout = 5.seconds) {
        val live = live { name ->
            delay(2.seconds)
            count(name)
        }
        live.start()
        advanceTimeBy(2.5.seconds)
        assertEquals(UnreadCounts(messages = 3, notifications = 5), live.unread.value)
    }

    @Test fun `a slow count does not hold back the other one`() = runTest(timeout = 5.seconds) {
        val live = live { name ->
            if (name == "unread_message_count") delay(20.seconds)
            count(name)
        }
        live.start()
        advanceTimeBy(1.seconds)
        assertEquals("not known yet is not the same as none", UnreadCounts(messages = null, notifications = 5), live.unread.value)
    }

    @Test fun `several changes in a row are counted once more, not once each`() = runTest(timeout = 5.seconds) {
        val live = live { name ->
            delay(2.seconds)
            count(name)
        }
        live.start()
        advanceTimeBy(3.seconds)
        val before = server.requests.size
        repeat(8) { live.refresh() }
        advanceTimeBy(10.seconds)
        val added = server.requests.size - before
        assertTrue("one count and at most one after it, each of 2 requests; not $added requests", added <= 4)
    }

    @Test fun `after reading something elsewhere the counts follow`() = runTest(timeout = 5.seconds) {
        var unread = 3
        val live = live { name -> count(name, messages = unread) }
        live.start()
        advanceTimeBy(1.seconds)
        unread = 0
        changes.announce(Topic.Inbox)
        advanceTimeBy(1.seconds)
        assertEquals(0L, live.unread.value.messages)
    }

    @Test fun `signing out empties the counts`() = runTest(timeout = 5.seconds) {
        val live = live { name -> count(name) }
        live.start()
        advanceTimeBy(1.seconds)
        auth.signOut()
        advanceTimeBy(1.seconds)
        assertEquals(UnreadCounts(), live.unread.value)
    }
}
