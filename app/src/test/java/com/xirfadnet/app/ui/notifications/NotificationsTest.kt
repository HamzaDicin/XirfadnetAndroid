package com.xirfadnet.app.ui.notifications

import com.xirfadnet.app.R
import com.xirfadnet.app.core.load.Changes
import com.xirfadnet.app.core.load.Topic
import com.xirfadnet.app.core.ui.Notices
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.data.messaging.LiveConnection
import com.xirfadnet.app.data.messaging.LiveUpdates
import com.xirfadnet.app.data.messaging.MessagingRepository
import com.xirfadnet.app.data.messaging.NotificationsRepository
import com.xirfadnet.app.data.model.AppNotification
import com.xirfadnet.app.testing.FakeAuthRepository
import com.xirfadnet.app.testing.FakeServer
import com.xirfadnet.app.testing.MainDispatcherRule
import com.xirfadnet.app.testing.look
import com.xirfadnet.app.testing.pageTools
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
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** The notifications of a user who has more of them than fit on one page. */
class NotificationsTest {
    @get:Rule val main = MainDispatcherRule()

    private val auth = FakeAuthRepository().apply { user("w1") }
    private val changes = Changes()
    private val notices = Notices()
    private val cache = userCache()
    private lateinit var server: FakeServer
    private lateinit var live: LiveUpdates

    /** What the server has, the newest first; the first [unread] of them are new. */
    private val rows = (1..70).map { notification(it, unread = it <= 2) }.toMutableList()

    private fun notification(n: Int, unread: Boolean) = AppNotification(
        "n$n", "w1", "message_new", readAt = if (unread) null else "2026-12-20T12:00:00Z", createdAt = "2026-12-20T08:00:00Z",
    )

    private fun FakeServer.reply(request: HttpRequestData): FakeServer.Reply {
        if (request.table != "notifications") return json("0")
        val id = request.url.parameters["id"]?.removePrefix("eq.")
        when (request.method) {
            HttpMethod.Delete -> rows.removeAll { it.id == id }
            HttpMethod.Patch -> rows.replaceAll { if (id == null || it.id == id) it.copy(readAt = "2026-12-20T12:00:00Z") else it }
            else -> {
                val new = request.url.parameters["read_at"] != null
                val all = if (new) rows.filter { it.readAt == null } else rows
                val page = all.drop(request.url.parameters["offset"]?.toInt() ?: 0).take(request.url.parameters["limit"]!!.toInt())
                return json(Json.encodeToString(page), range = "*/${all.size}")
            }
        }
        return json("")
    }

    private fun FakeServer.refused() = json("""{"message":"new row violates row-level security policy","code":"42501"}""", HttpStatusCode.Forbidden)

    private suspend fun TestScope.page(answer: suspend FakeServer.(HttpRequestData) -> FakeServer.Reply = { reply(it) }): NotificationsViewModel {
        server = FakeServer(this, answer)
        val client = server.client(session("t", 50.minutes, "w1"))
        val repository = NotificationsRepository(client)
        val connection = LiveConnection(client, backgroundScope)
        live = LiveUpdates(connection, auth, MessagingRepository(client), repository, server.keeper, changes, backgroundScope).also { it.start() }
        return NotificationsViewModel(pageTools(auth, cache, changes, notices), repository, live).also { look(it.notifications, it.unread) }
    }

    private val NotificationsViewModel.items get() = notifications.value.items
    private fun NotificationsViewModel.item(n: Int) = items.first { it.id == "n$n" }

    private fun TestScope.said(page: NotificationsViewModel) = mutableListOf<UiText>().also { list ->
        backgroundScope.launch { page.messages.collect { list += it.text } }
        runCurrent()
    }

    @Test fun `the list is there from the last time while the connection is slow`() = runTest(timeout = 30.seconds) {
        cache.of("w1").notifications.write(listOf(notification(9, unread = true)))
        val page = page { awaitCancellation() }
        assertEquals(listOf("n9"), page.items.map { it.id })
        assertTrue(page.notifications.value.loading)
    }

    @Test fun `a new notification does not send the user back to the first page`() = runTest(timeout = 30.seconds) {
        val page = page()
        assertEquals(30, page.items.size)
        page.more()
        runCurrent()
        assertEquals(60, page.items.size)
        rows.add(0, notification(0, unread = true))
        live.notified("message_new")
        advanceTimeBy(1.seconds)
        assertEquals("n0", page.items.first().id)
        assertEquals("what was loaded stays", 60, page.items.size)
        page.more()
        runCurrent()
        assertEquals((0..70).map { "n$it" }, page.items.map { it.id })
        assertTrue(page.notifications.value.end)
    }

    @Test fun `a notification counts as read at once`() = runTest(timeout = 30.seconds) {
        val page = page {
            if (it.method == HttpMethod.Patch) delay(5.seconds)
            reply(it)
        }
        page.read(page.item(1))
        runCurrent()
        assertTrue(page.item(1).readAt != null)
        assertEquals(1L, live.unread.value.notifications)
        page.read(page.item(3))
        runCurrent()
        assertEquals("it was read already", 1L, live.unread.value.notifications)
        advanceTimeBy(6.seconds)
        assertEquals(1, server.requests.count { it.method == HttpMethod.Patch })
        assertEquals("the server agrees", listOf("n2"), rows.filter { it.readAt == null }.map { it.id })
    }

    @Test fun `all of them are read at once, also those further down`() = runTest(timeout = 30.seconds) {
        rows.replaceAll { if (it.id == "n65") it.copy(readAt = null) else it.copy(readAt = "2026-12-20T12:00:00Z") }
        val page = page {
            if (it.method == HttpMethod.Patch) delay(5.seconds)
            reply(it)
        }
        assertTrue("none of those shown is new", page.items.all { it.readAt != null })
        assertTrue("but one that is not loaded yet", page.unread.value)
        page.readAll()
        runCurrent()
        assertFalse(page.unread.value)
        assertEquals(0L, live.unread.value.notifications)
        advanceTimeBy(6.seconds)
        assertTrue(rows.all { it.readAt != null })
    }

    @Test fun `what the server refuses is taken back`() = runTest(timeout = 30.seconds) {
        val page = page { if (it.method == HttpMethod.Get || it.table != "notifications") reply(it) else refused() }
        val said = said(page)
        page.readAll()
        advanceTimeBy(1.seconds)
        assertTrue(page.unread.value)
        assertEquals(null, page.item(1).readAt)
        assertEquals(2L, live.unread.value.notifications)
        assertEquals(listOf(R.string.errors_forbidden), said.map { (it as UiText.Res).id })
        page.delete(page.item(1))
        runCurrent()
        advanceTimeBy(1.seconds)
        assertEquals("n1", page.items.first().id)
        assertEquals(2L, live.unread.value.notifications)
        assertEquals(2, said.size)
        page.read(page.item(1))
        advanceTimeBy(1.seconds)
        assertEquals(null, page.item(1).readAt)
        assertEquals("the user only wanted to open it", 2, said.size)
    }

    @Test fun `a deleted notification is gone at once and stays away`() = runTest(timeout = 30.seconds) {
        val page = page {
            if (it.method == HttpMethod.Delete) delay(5.seconds)
            reply(it)
        }
        page.delete(page.item(1))
        runCurrent()
        assertEquals("n2", page.items.first().id)
        assertEquals("it was new", 1L, live.unread.value.notifications)
        page.delete(page.item(3))
        runCurrent()
        assertEquals("it was not", 1L, live.unread.value.notifications)
        changes.announce(Topic.Notifications)
        advanceTimeBy(20.seconds)
        assertEquals(listOf("n2", "n4"), page.items.take(2).map { it.id })
        assertEquals(68, rows.size)
    }
}
