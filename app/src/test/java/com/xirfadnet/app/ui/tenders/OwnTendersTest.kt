package com.xirfadnet.app.ui.tenders

import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.xirfadnet.app.R
import com.xirfadnet.app.core.load.Changes
import com.xirfadnet.app.core.load.Topic
import com.xirfadnet.app.core.result.ErrorKind
import com.xirfadnet.app.core.ui.Notices
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.data.auth.user
import com.xirfadnet.app.data.market.Seen
import com.xirfadnet.app.data.market.TendersRepository
import com.xirfadnet.app.data.model.ManagedTender
import com.xirfadnet.app.data.model.MyBid
import com.xirfadnet.app.data.model.MyTender
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.data.model.SavedTender
import com.xirfadnet.app.data.model.TenderDetail
import com.xirfadnet.app.data.model.TenderStatus
import com.xirfadnet.app.data.profile.ProfileRepository
import com.xirfadnet.app.data.tenders.TenderRepository
import com.xirfadnet.app.testing.FakeAuthRepository
import com.xirfadnet.app.testing.FakeServer
import com.xirfadnet.app.testing.MainDispatcherRule
import com.xirfadnet.app.testing.OpenPage
import com.xirfadnet.app.testing.id
import com.xirfadnet.app.testing.loaders
import com.xirfadnet.app.testing.look
import com.xirfadnet.app.testing.pageTools
import com.xirfadnet.app.testing.publicCache
import com.xirfadnet.app.testing.reference
import com.xirfadnet.app.testing.savedTenders
import com.xirfadnet.app.testing.sent
import com.xirfadnet.app.testing.session
import com.xirfadnet.app.testing.table
import com.xirfadnet.app.testing.userCache
import com.xirfadnet.app.ui.navigation.shows
import io.github.jan.supabase.SupabaseClient
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpStatusCode
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** The tenders somebody has posted: the private page of one and the list of them, on a pretend server that may be slow or refuse. */
@RunWith(AndroidJUnit4::class)
class OwnTendersTest {
    @get:Rule val main = MainDispatcherRule()

    private val auth = FakeAuthRepository()
    private val changes = Changes()
    private val notices = Notices()
    private val cache = userCache()
    private val links = savedTenders()
    private lateinit var server: FakeServer

    private fun asked(table: String) = server.requests.filter { it.table == table }

    private fun TestScope.tools() = pageTools(auth, cache, changes, notices)

    private suspend fun TestScope.client(answer: suspend FakeServer.(HttpRequestData) -> FakeServer.Reply): SupabaseClient {
        server = FakeServer(this, answer)
        return server.client(auth.state.value.user?.let { session("t", 50.minutes, it.userId) })
    }

    private fun FakeServer.refused() = json("""{"message":"invalid_status"}""", HttpStatusCode.BadRequest)

    // --- the private page

    private fun FakeServer.roof(status: String = "open", bids: String = "[]") =
        json("""{"tender":{"id":"t1","title":"Roof","status":"$status","is_approved":true,"created_at":"2026-12-09T10:00:00Z"},"bids":$bids}""")

    private suspend fun TestScope.manage(answer: suspend FakeServer.(HttpRequestData) -> FakeServer.Reply): OpenPage<TenderManageViewModel> {
        val page = TenderManageViewModel(SavedStateHandle(mapOf("token" to "key")), tools(), TenderRepository(client(answer)), links)
        return OpenPage(this, page, page.messages, page.tender, page.deleted)
    }

    @Test fun `the private link is kept on this phone when it opens`() = runTest {
        val page = manage { roof() }.model
        assertEquals("Roof", page.tender.value.value?.tender?.title)
        assertEquals(SavedTender("t1", "key", "Roof", "2026-12-09T10:00:00Z"), links.saved.first().single())
    }

    @Test fun `a link that does not lead anywhere is not kept`() = runTest {
        links.save(SavedTender("t1", "key", "Roof", ""))
        links.save(SavedTender("t2", "other", "Wall", ""))
        val page = manage { json("null") }.model
        assertEquals(ErrorKind.NotFound, page.tender.value.error?.kind)
        assertEquals(listOf("other"), links.saved.first().map { it.token })
    }

    @Test fun `without a network a link stays`() = runTest {
        links.save(SavedTender("t1", "key", "Roof", ""))
        val page = manage { json("{}", HttpStatusCode.BadGateway) }.model
        advanceTimeBy(30.seconds)
        assertNotNull(page.tender.value.error)
        assertEquals(1, links.saved.first().size)
    }

    @Test fun `new quotes are asked for every minute, but only while the page is shown`() = runTest {
        var bids = "[]"
        val open = manage { roof(bids = bids) }
        bids = """[{"id":"b1","amount":5000,"bidder_id":"w1","full_name":"Ali"}]"""
        advanceTimeBy(61.seconds)
        assertEquals("Ali", open.model.tender.value.value?.bids?.single()?.fullName)
        open.hide()
        advanceTimeBy(6.seconds)
        val before = asked("get_tender_by_token").size
        advanceTimeBy(10.minutes)
        assertEquals(before, asked("get_tender_by_token").size)
    }

    @Test fun `quotes stay on the page when they could not be loaded again`() = runTest {
        var broken = false
        val page = manage { if (broken) refused() else roof(bids = """[{"id":"b1","bidder_id":"w1"}]""") }.model
        broken = true
        advanceTimeBy(61.seconds)
        assertEquals(1, page.tender.value.value?.bids?.size)
        assertNotNull(page.tender.value.error)
    }

    @Test fun `quotes are there from the last time when their owner is logged in`() = runTest {
        auth.user("e1", Role.Employer)
        manage { roof(bids = """[{"id":"b1","bidder_id":"w1","phone":"77 11 22 33"}]""") }.leave()
        val page = manage {
            delay(20.seconds)
            roof()
        }.model
        assertEquals("77 11 22 33", page.tender.value.value?.bids?.single()?.phone)
        assertTrue(page.tender.value.loading)
    }

    @Test fun `a new status shows at once and is taken back when the server refuses it`() = runTest {
        var refuse = false
        var status = "open"
        val open = manage {
            if (it.table != "update_tender_by_token") return@manage roof(status)
            delay(5.seconds)
            if (refuse) refused() else json("").also { status = "awarded" }
        }
        val page = open.model
        page.setStatus(TenderStatus.Awarded)
        runCurrent()
        assertEquals(TenderStatus.Awarded, page.tender.value.value?.tender?.status)
        assertEquals("not before it is done", emptyList<UiText>(), open.said)
        advanceTimeBy(6.seconds)
        assertEquals(listOf(R.string.tenders_statusChanged), open.said.map(UiText::id))
        refuse = true
        page.setStatus(TenderStatus.Closed)
        runCurrent()
        assertEquals(TenderStatus.Closed, page.tender.value.value?.tender?.status)
        advanceTimeBy(6.seconds)
        assertEquals(TenderStatus.Awarded, page.tender.value.value?.tender?.status)
        assertEquals(R.string.errors_generic, open.said.last().id())
    }

    @Test fun `the link of a deleted tender does not come back`() = runTest {
        var there = true
        val open = manage {
            if (it.table == "delete_tender_by_token") {
                there = false
                return@manage json("")
            }
            val answer = if (there) roof() else json("null")
            delay(1.seconds) // on its way while the tender is deleted
            answer
        }
        advanceTimeBy(2.seconds)
        assertEquals(1, links.saved.first().size)
        open.model.refresh()
        runCurrent()
        open.model.delete()
        runCurrent()
        assertTrue(open.model.deleted.value)
        assertEquals(emptyList<SavedTender>(), links.saved.first())
        advanceTimeBy(5.seconds)
        assertEquals(emptyList<SavedTender>(), links.saved.first())
        assertEquals(listOf(R.string.tenders_deleted), open.said.map(UiText::id))
    }

    @Test fun `the link does not come back either when the tender was shown from the last time`() = runTest {
        auth.user("u9")
        cache.of("u9").managedTender("key").write(ManagedTender(TenderDetail("t1", "Roof")))
        val open = manage {
            if (it.table == "get_tender_by_token") delay(1.seconds) // on its way while the tender is deleted
            if (it.table == "delete_tender_by_token") json("") else roof()
        }
        assertEquals("Roof", open.model.tender.value.value?.tender?.title)
        open.model.delete()
        advanceTimeBy(5.seconds)
        assertTrue(open.model.deleted.value)
        assertEquals(emptyList<SavedTender>(), links.saved.first())
    }

    @Test fun `a tender is deleted once, also when the user leaves`() = runTest {
        val open = manage {
            if (it.table == "delete_tender_by_token") delay(5.seconds)
            roof()
        }
        val elsewhere = mutableListOf<UiText>().also { list -> backgroundScope.launch { notices.messages.collect { list += it.text } } }
        repeat(3) { open.model.delete() }
        runCurrent()
        assertTrue(open.model.deleting.value)
        open.leave()
        advanceTimeBy(6.seconds)
        assertEquals(1, asked("delete_tender_by_token").size)
        assertEquals(emptyList<SavedTender>(), links.saved.first())
        assertEquals(listOf(R.string.tenders_deleted), elsewhere.map(UiText::id))
    }

    @Test fun `a tender that could not be deleted stays`() = runTest {
        val open = manage { if (it.table == "delete_tender_by_token") refused() else roof() }
        open.model.delete()
        runCurrent()
        assertFalse(open.model.deleted.value)
        assertFalse(open.model.deleting.value)
        assertEquals(1, links.saved.first().size)
        assertEquals(listOf(R.string.errors_generic), open.said.map(UiText::id))
    }

    // --- the list

    private val mine = """[{"id":"t1","title":"Roof","manage_token":"key","bid_count":2}]"""

    private suspend fun TestScope.list(answer: suspend FakeServer.(HttpRequestData) -> FakeServer.Reply): OpenPage<MyTendersViewModel> {
        val client = client(answer)
        val page = MyTendersViewModel(tools(), TenderRepository(client), ProfileRepository(client, mockk()), links)
        return OpenPage(this, page, page.messages, page.tenders, page.quotes)
    }

    @Test fun `my tenders and quotes are there from the last time while the connection is slow`() = runTest {
        auth.user("w1")
        cache.of("w1").myTenders.write(listOf(MyTender("t1", "Roof", manageToken = "key")))
        cache.of("w1").myQuotes.write(listOf(MyBid("b1", 5000)))
        val page = list {
            delay(20.seconds)
            json("[]")
        }.model
        assertEquals(listOf("Roof"), page.tenders.value.value?.own?.map { it.title })
        assertEquals(listOf(5000L), page.quotes.value?.value?.map { it.amount })
    }

    @Test fun `my tenders are loaded again when one was changed or a quote came`() = runTest {
        auth.user("w1")
        val open = list { json(if (it.table == "my_tenders") mine else "[]") }
        assertEquals(1, asked("my_tenders").size)
        changes.announce(Topic.Tenders)
        runCurrent()
        assertEquals(2, asked("my_tenders").size)
        assertEquals(2, open.model.tenders.value.value?.own?.single()?.bidCount)
    }

    @Test fun `links kept on this phone are listed until their tender is deleted`() = runTest {
        auth.user("w1")
        links.save(SavedTender("t1", "key", "Roof", ""))
        links.save(SavedTender("t2", "other", "Wall", ""))
        val page = list { json(if (it.table == "my_tenders") mine else "[]") }.model
        assertEquals("not twice", listOf("Wall"), page.tenders.value.value?.saved?.map { it.title })
        links.forget("other")
        runCurrent()
        assertEquals(emptyList<SavedTender>(), page.tenders.value.value?.saved)
    }

    @Test fun `my tenders are there although my quotes cannot be loaded`() = runTest {
        auth.user("w1")
        val page = list { if (it.table == "my_tenders") json(mine) else refused() }.model
        assertEquals(1, page.tenders.value.value?.own?.size)
        assertNull(page.tenders.value.error)
        assertNotNull(page.quotes.value?.error)
    }

    @Test fun `companies see their quotes and other employers do not`() = runTest {
        auth.user("e1", Role.Employer)
        var type = "company"
        val page = list {
            delay(5.seconds)
            json(if (it.table == "employer_profiles") """[{"id":"e1","employer_type":"$type"}]""" else "[]")
        }.model
        assertNull("not known yet", page.quotes.value)
        assertEquals("both are asked for at once", 1, asked("tender_bids").size)
        advanceTimeBy(6.seconds)
        assertEquals(emptyList<MyBid>(), page.quotes.value?.value)
        type = "individual"
        changes.announce(Topic.Profile)
        advanceTimeBy(6.seconds)
        assertNull(page.quotes.value)
    }

    @Test fun `suspended people still see the quotes they have sent`() = runTest {
        auth.user("w1")
        auth.profileChanged { it.copy(isSuspended = true) }
        assertNotNull(list { json("[]") }.model.quotes.value)
    }

    // --- without an account

    @Test fun `someone without an account finds the tenders posted from this phone`() = runTest {
        links.save(SavedTender("t1", "key", "Roof", ""))
        val page = TendersViewModel(
            SavedStateHandle(), TendersRepository(client { json("[]") }, Seen()), reference(), loaders(), publicCache(), auth, links,
        )
        look(page.saved)
        assertEquals(listOf("Roof"), page.saved.value.map { it.title })
        auth.user("w1")
        runCurrent()
        assertEquals("they are under my tenders", emptyList<SavedTender>(), page.saved.value)
        assertFalse(server.requests.any { it.sent.contains("key") })
    }
}
