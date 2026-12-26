package com.xirfadnet.app.ui.tenders

import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.xirfadnet.app.R
import com.xirfadnet.app.core.load.Changes
import com.xirfadnet.app.core.load.Topic
import com.xirfadnet.app.core.result.ErrorKind
import com.xirfadnet.app.core.ui.Notices
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.auth.user
import com.xirfadnet.app.data.market.Seen
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.data.model.Tender
import com.xirfadnet.app.data.profile.ProfileRepository
import com.xirfadnet.app.data.supabase.SupabaseConfig
import com.xirfadnet.app.data.tenders.TenderRepository
import com.xirfadnet.app.testing.FakeAuthRepository
import com.xirfadnet.app.testing.FakeServer
import com.xirfadnet.app.testing.MainDispatcherRule
import com.xirfadnet.app.testing.OpenPage
import com.xirfadnet.app.testing.id
import com.xirfadnet.app.testing.look
import com.xirfadnet.app.testing.pageTools
import com.xirfadnet.app.testing.reopened
import com.xirfadnet.app.testing.sent
import com.xirfadnet.app.testing.session
import com.xirfadnet.app.testing.table
import com.xirfadnet.app.ui.admin.errors
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.mockk.mockk
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** The page of one tender and the reader's quote on it, on a pretend server that may be slow or refuse. */
@RunWith(AndroidJUnit4::class)
class TenderDetailTest {
    @get:Rule val main = MainDispatcherRule()

    private val auth = FakeAuthRepository()
    private val seen = Seen()
    private val changes = Changes()
    private val notices = Notices()
    private lateinit var server: FakeServer

    private val handle = SavedStateHandle(mapOf("id" to "t1"))
    private val quote = """{"id":"b1","tender_id":"t1","bidder_id":"w1","amount":5000,"duration_days":3,"message":"Hello"}"""

    private suspend fun TestScope.open(
        handle: SavedStateHandle = this@TenderDetailTest.handle,
        answer: suspend FakeServer.(HttpRequestData) -> FakeServer.Reply = { usual(it) },
    ): OpenPage<TenderDetailViewModel> {
        server = FakeServer(this, answer)
        val client = server.client(session("t", 50.minutes, auth.state.value.user?.userId ?: "u1"))
        val page = TenderDetailViewModel(
            handle, TenderRepository(client), ProfileRepository(client, mockk()), pageTools(auth, changes = changes, notices = notices), seen,
            SupabaseConfig("https://example.supabase.co", "anon", "https://example.com"),
        )
        return OpenPage(this, page, page.messages, page.tender, page.count, page.bidder, page.draft)
    }

    private fun FakeServer.usual(request: HttpRequestData, quotes: String = "[]") = when (request.table) {
        "tenders" -> json("""[{"id":"t1","title":"Roof","status":"open","created_by":"e9","contact_name":"Hodan","contact_phone":"77 11 22 33"}]""")
        "tender_bid_count" -> json("4")
        "tender_bids" -> json(quotes)
        else -> json("[]")
    }

    private fun FakeServer.refused() = json("""{"message":"new row violates row-level security policy","code":"42501"}""", HttpStatusCode.Forbidden)

    private fun asked(table: String, method: HttpMethod = HttpMethod.Get) = server.requests.filter { it.table == table && it.method == method }

    private fun TenderDetailViewModel.type(amount: String, days: String = "") = edit { it.copy(amount = amount, days = days) }

    // --- the tender

    @Test fun `the tender is there although the rest of the page is still on its way`() = runTest {
        auth.user("w1")
        val page = open {
            if (it.table != "tenders") delay(20.seconds)
            usual(it)
        }.model
        assertEquals("Roof", page.tender.value.value?.title)
        assertNull("not zero", page.count.value.value)
        assertNull(page.bidder.value.value)
        advanceTimeBy(21.seconds)
        assertEquals(4, page.count.value.value)
        assertEquals(Bidder(allowed = true), page.bidder.value.value)
    }

    @Test fun `a tender opened from a list is there at once`() = runTest {
        seen.tenders.add(listOf(Tender("t1", "Roof", contactName = "Hodan")))
        val page = open {
            delay(20.seconds)
            usual(it)
        }.model
        assertEquals("Roof", page.tender.value.value?.title)
        assertEquals("Hodan", page.tender.value.value?.contactName)
        assertTrue(page.tender.value.loading)
    }

    @Test fun `a tender that is gone is not found`() = runTest {
        val page = open { json("[]") }.model
        assertNull(page.tender.value.value)
        assertEquals(ErrorKind.NotFound, page.tender.value.error?.kind)
    }

    @Test fun `contact details are asked for and shown only while somebody is logged in`() = runTest {
        var slow = false
        val page = open { request ->
            if (request.table == "tenders" && request.url.parameters["select"].orEmpty().contains("contact_phone")) {
                delay(5.seconds)
                usual(request)
            } else {
                if (slow) delay(5.seconds)
                json(if (request.table == "tenders") """[{"id":"t1","title":"Roof"}]""" else "[]")
            }
        }.model
        assertNull(page.tender.value.value?.contactPhone)
        assertEquals("nothing is asked about a visitor's quote", 0, asked("tender_bids").size)
        assertEquals(Bidder(allowed = false), page.bidder.value.value)
        auth.user("w1")
        runCurrent()
        assertEquals("the tender stays on the page", "Roof", page.tender.value.value?.title)
        advanceTimeBy(6.seconds)
        assertEquals("77 11 22 33", page.tender.value.value?.contactPhone)
        slow = true
        auth.state.value = AuthState.SignedOut
        runCurrent()
        assertEquals("Roof", page.tender.value.value?.title)
        assertNull("gone at once, whatever the connection is like", page.tender.value.value?.contactPhone)
    }

    // --- who may send a quote

    @Test fun `companies may send a quote and other employers may not`() = runTest {
        auth.user("e1", Role.Employer)
        var type = "company"
        val page = open {
            if (it.table == "employer_profiles") json("""[{"id":"e1","employer_type":"$type"}]""") else usual(it, "[$quote]")
        }.model
        assertEquals(true, page.bidder.value.value?.allowed)
        assertEquals("b1", page.bidder.value.value?.quote?.id)
        type = "individual"
        changes.announce(Topic.Profile)
        runCurrent()
        assertEquals(Bidder(allowed = false), page.bidder.value.value)
    }

    @Test fun `what an employer is and the quote they sent are asked for together`() = runTest {
        auth.user("e1", Role.Employer)
        open {
            delay(5.seconds)
            usual(it)
        }
        assertEquals(1, asked("employer_profiles").size)
        assertEquals(1, asked("tender_bids").size)
    }

    @Test fun `someone who is suspended may not send a quote`() = runTest {
        auth.user("w1")
        auth.profileChanged { it.copy(isSuspended = true) }
        val page = open().model
        assertEquals(Bidder(allowed = false), page.bidder.value.value)
    }

    @Test fun `a quote that could not be asked for does not count as none`() = runTest {
        auth.user("w1")
        var broken = true
        val open = open { if (it.table == "tender_bids" && broken) refused() else usual(it, "[$quote]") }
        val page = open.model
        assertNull(page.bidder.value.value)
        assertNotNull(page.bidder.value.error)
        page.type("4000")
        page.send()
        runCurrent()
        assertEquals("it would be a second one", 0, asked("tender_bids", HttpMethod.Post).size)
        broken = false
        page.refresh()
        runCurrent()
        assertEquals("b1", page.bidder.value.value?.quote?.id)
    }

    // --- writing one

    @Test fun `what is typed stays when the page is loaded again`() = runTest {
        auth.user("w1")
        val page = open { usual(it, "[$quote]") }.model
        assertEquals(QuoteForm("5000", "3", "Hello"), page.draft.value.shown(page.bidder.value.value?.quote))
        page.type("4000", "2")
        changes.announce(Topic.Tenders)
        auth.profileChanged { it.copy(fullName = "Ali Omar") }
        runCurrent()
        assertEquals("4000", page.draft.value.shown(page.bidder.value.value?.quote).amount)
    }

    @Test fun `what is typed survives Android closing the app`() = runTest {
        auth.user("w1")
        open().model.type("4000", "2")
        val again = open(handle.reopened()).model
        assertEquals(QuoteForm("4000", "2"), again.draft.value.form)
    }

    @Test fun `a quote is looked at before it is sent`() = runTest {
        auth.user("w1")
        val page = open().model
        page.send()
        assertEquals(mapOf("amount" to R.string.tenders_amountRequired), page.draft.value.errors(null))
        page.type("5000", days = "4000")
        assertEquals(mapOf("days" to R.string.validation_tooBig), page.draft.value.errors(null))
        page.type("3000000000")
        assertEquals(mapOf("amount" to R.string.validation_tooBig), page.draft.value.errors(null))
        page.send()
        runCurrent()
        assertEquals(0, asked("tender_bids", HttpMethod.Post).size)
        page.type("5000", days = "30")
        assertEquals(emptyMap<String, Int>(), page.draft.value.errors(null))
    }

    @Test fun `a sent quote is shown although the connection is lost right after it, and can be changed`() = runTest {
        auth.user("w1")
        var sent = false
        val open = open { request ->
            when {
                request.table != "tender_bids" -> usual(request)
                request.method == HttpMethod.Post -> json("[$quote]", HttpStatusCode.Created).also { sent = true }
                request.method == HttpMethod.Patch -> json("[${quote.replace("5000", "4500")}]")
                sent -> json("{}", HttpStatusCode.BadGateway)
                else -> json("[]")
            }
        }
        val page = open.model
        page.type("5000", "3")
        page.send()
        runCurrent()
        assertEquals(5000L, page.bidder.value.value?.quote?.amount)
        assertNull("nothing is typed any more", page.draft.value.form)
        page.type("4500")
        page.send()
        runCurrent()
        assertTrue(asked("tender_bids", HttpMethod.Patch).single().url.encodedQuery.contains("id=eq.b1"))
        assertEquals(4500L, page.bidder.value.value?.quote?.amount)
        assertEquals(listOf(R.string.tenders_quoteSent, R.string.tenders_quoteUpdated), open.said.map(UiText::id))
        assertNull(page.step.value)
    }

    @Test fun `a quote is sent once however often the button is tapped, also when the user leaves`() = runTest {
        auth.user("w1")
        val open = open {
            if (it.method == HttpMethod.Post && it.table == "tender_bids") {
                delay(5.seconds)
                json("[$quote]", HttpStatusCode.Created)
            } else {
                usual(it)
            }
        }
        val elsewhere = mutableListOf<UiText>().also { list -> backgroundScope.launch { notices.messages.collect { list += it.text } } }
        val news = changes.version(setOf(Topic.Tenders))
        open.model.type("5000")
        repeat(3) { open.model.send() }
        runCurrent()
        assertEquals(QuoteStep.Send, open.model.step.value)
        open.leave()
        advanceTimeBy(6.seconds)
        assertEquals(1, asked("tender_bids", HttpMethod.Post).size)
        assertEquals(listOf(R.string.tenders_quoteSent), elsewhere.map(UiText::id))
        assertNotEquals("my quotes are loaded again", news, changes.version(setOf(Topic.Tenders)))
    }

    @Test fun `what is typed while the quote is on its way is not thrown away`() = runTest {
        auth.user("w1")
        val page = open {
            if (it.method == HttpMethod.Post && it.table == "tender_bids") delay(5.seconds)
            usual(it, if (it.method == HttpMethod.Post) "[$quote]" else "[]")
        }.model
        page.type("5000")
        page.send()
        runCurrent()
        page.edit { it.copy(message = "I can start on Monday") }
        advanceTimeBy(6.seconds)
        assertEquals("I can start on Monday", page.draft.value.form?.message)
    }

    @Test fun `a refused quote stays in the form`() = runTest {
        auth.user("w1")
        val closed = """{"message":"tender_not_open"}"""
        val open = open { if (it.method == HttpMethod.Post && it.table == "tender_bids") json(closed, HttpStatusCode.BadRequest) else usual(it) }
        open.model.type("5000", "3")
        open.model.send()
        runCurrent()
        assertEquals(listOf(R.string.errors_tenderNotOpen), open.said.map(UiText::id))
        assertEquals(QuoteForm("5000", "3"), open.model.draft.value.form)
        assertNull(open.model.step.value)
    }

    @Test fun `a quote sent from another phone is found when the server refuses a second one`() = runTest {
        auth.user("w1")
        var elsewhere = false
        val open = open {
            when {
                it.table != "tender_bids" -> usual(it)
                it.method == HttpMethod.Post -> json("""{"message":"duplicate key value","code":"23505"}""", HttpStatusCode.Conflict)
                else -> usual(it, if (elsewhere) "[$quote]" else "[]")
            }
        }
        val page = open.model
        page.type("4000")
        elsewhere = true
        page.send()
        runCurrent()
        assertEquals(listOf(R.string.errors_duplicate), open.said.map(UiText::id))
        assertEquals("b1", page.bidder.value.value?.quote?.id)
        assertEquals("what was typed can be sent as a change", "4000", page.draft.value.form?.amount)
    }

    @Test fun `a quote that is gone meanwhile is sent as a new one`() = runTest {
        auth.user("w1")
        val open = open {
            when {
                it.table != "tender_bids" -> usual(it)
                it.method == HttpMethod.Patch -> json("[]")
                it.method == HttpMethod.Post -> json("[${quote.replace("b1", "b2")}]", HttpStatusCode.Created)
                else -> usual(it, "[$quote]")
            }
        }
        open.model.type("4000")
        open.model.send()
        runCurrent()
        assertTrue(asked("tender_bids", HttpMethod.Post).single().sent.contains("4000"))
        assertEquals(listOf(R.string.tenders_quoteUpdated), open.said.map(UiText::id))
    }

    @Test fun `a withdrawn quote is gone from the page, with what was typed`() = runTest {
        auth.user("w1")
        var there = true
        val open = open {
            if (it.method == HttpMethod.Delete) there = false
            usual(it, if (there) "[$quote]" else "[]")
        }
        val page = open.model
        page.type("4000")
        page.withdraw()
        runCurrent()
        assertTrue(asked("tender_bids", HttpMethod.Delete).single().url.encodedQuery.contains("id=eq.b1"))
        assertEquals(Bidder(allowed = true), page.bidder.value.value)
        assertEquals(QuoteForm(), page.draft.value.shown(null))
        assertEquals(listOf(R.string.tenders_quoteWithdrawn), open.said.map(UiText::id))
    }

    @Test fun `a page that nobody looks at asks for nothing`() = runTest {
        auth.user("w1")
        val open = open()
        open.hide()
        advanceTimeBy(6.seconds)
        val before = server.requests.size
        changes.announce(Topic.Tenders)
        runCurrent()
        assertEquals(before, server.requests.size)
        look(open.model.tender, open.model.count, open.model.bidder)
        assertFalse(before == server.requests.size)
    }
}
