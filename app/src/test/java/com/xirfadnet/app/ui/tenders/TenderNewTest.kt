package com.xirfadnet.app.ui.tenders

import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.xirfadnet.app.R
import com.xirfadnet.app.core.load.Changes
import com.xirfadnet.app.core.load.Topic
import com.xirfadnet.app.core.ui.Notices
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.auth.user
import com.xirfadnet.app.data.supabase.SupabaseConfig
import com.xirfadnet.app.data.tenders.TenderRepository
import com.xirfadnet.app.testing.FakeAuthRepository
import com.xirfadnet.app.testing.FakeServer
import com.xirfadnet.app.testing.FullPhone
import com.xirfadnet.app.testing.MainDispatcherRule
import com.xirfadnet.app.testing.OpenPage
import com.xirfadnet.app.testing.id
import com.xirfadnet.app.testing.pageTools
import com.xirfadnet.app.testing.reopened
import com.xirfadnet.app.testing.savedTenders
import com.xirfadnet.app.testing.sent
import com.xirfadnet.app.testing.table
import com.xirfadnet.app.ui.admin.errors
import com.xirfadnet.app.ui.navigation.shows
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** Posting a tender, with or without an account: the private link that comes back must never be lost. */
@RunWith(AndroidJUnit4::class)
class TenderNewTest {
    @get:Rule val main = MainDispatcherRule()

    private val auth = FakeAuthRepository()
    private val changes = Changes()
    private val notices = Notices()
    private var links = savedTenders()
    private val handle = SavedStateHandle()
    private lateinit var server: FakeServer

    /** How long the server takes to post a tender, and why it refuses. */
    private var wait = Duration.ZERO
    private var refusal: String? = null

    private val posted get() = server.requests.filter { it.table == "create_tender" }

    private suspend fun TestScope.open(handle: SavedStateHandle = this@TenderNewTest.handle): OpenPage<TenderNewViewModel> {
        server = FakeServer(this) {
            delay(wait)
            refusal?.let { json("""{"message":"$it"}""", HttpStatusCode.BadRequest) } ?: json("""{"id":"t1","manage_token":"key","is_approved":false}""")
        }
        val page = TenderNewViewModel(
            handle, pageTools(auth, changes = changes, notices = notices), TenderRepository(server.client(stored = null)), links,
            SupabaseConfig("https://example.supabase.co", "anon", "https://example.com"),
        )
        return OpenPage(this, page, page.messages, page.state)
    }

    private fun TenderNewViewModel.fill() = edit {
        it.copy(
            title = "Roof repair", description = "Replace twenty metres of roof sheets", locationId = 1,
            contactName = "Hodan", contactPhone = "77 11 22 33",
        )
    }

    @Test fun `the form is filled in from the profile, but never over what was typed`() = runTest {
        auth.state.value = AuthState.Loading
        val page = open().model
        page.edit { it.copy(contactName = "Hodan", title = "Roof") }
        auth.user("w1")
        auth.profileChanged { it.copy(locationId = 2) }
        runCurrent()
        val form = page.state.value.form
        assertEquals("Roof", form.title)
        assertEquals("Hodan", form.contactName)
        assertEquals("77123456", form.contactPhone)
        assertEquals(2, form.locationId)
        page.edit { it.copy(contactPhone = "") }
        auth.profileChanged { it.copy(whatsapp = "77998877") }
        runCurrent()
        assertEquals("what was emptied stays empty", "", page.state.value.form.contactPhone)
        assertEquals("77998877", page.state.value.form.contactWhatsapp)
    }

    @Test fun `what is typed survives Android closing the app`() = runTest {
        open().model.fill()
        assertEquals("Roof repair", open(handle.reopened()).model.state.value.form.title)
    }

    @Test fun `a posted tender shows its private link, also when Android has closed the app`() = runTest {
        val page = open().model
        page.fill()
        page.publish()
        runCurrent()
        assertEquals(PostedTender("t1", "key", approved = false), page.state.value.posted)
        assertEquals("https://example.com/tenders/manage/key", page.manageLink("key"))
        assertEquals(listOf("Roof repair"), links.saved.first().map { it.title })
        val again = open(handle.reopened()).model
        assertEquals("key", again.state.value.posted?.token)
        again.publish()
        runCurrent()
        assertEquals("nothing is posted twice", 0, posted.size)
    }

    @Test fun `the private link is shown although the phone has no room left to keep it`() = runTest {
        links = savedTenders(FullPhone())
        val page = open().model
        page.fill()
        page.publish()
        runCurrent()
        assertEquals("key", page.state.value.posted?.token)
        assertFalse(page.state.value.saving)
    }

    @Test fun `the private link is kept when the user leaves while the tender is being posted`() = runTest {
        wait = 8.seconds
        val open = open()
        val elsewhere = mutableListOf<UiText>().also { list -> backgroundScope.launch { notices.messages.collect { list += it.text } } }
        val news = changes.version(setOf(Topic.Tenders))
        open.model.fill()
        open.model.publish()
        runCurrent()
        open.leave()
        advanceTimeBy(9.seconds)
        assertEquals("key", links.saved.first().single().token)
        assertEquals(listOf(R.string.tenders_postedTitle), elsewhere.map(UiText::id))
        assertNotEquals("the lists are loaded again", news, changes.version(setOf(Topic.Tenders)))
    }

    @Test fun `a tender is posted once however often the button is tapped`() = runTest {
        wait = 8.seconds
        val open = open()
        open.model.fill()
        repeat(3) { open.model.publish() }
        runCurrent()
        assertTrue(open.model.state.value.saving)
        advanceTimeBy(9.seconds)
        assertEquals(1, posted.size)
        assertFalse(open.model.state.value.saving)
        assertEquals("the page itself says it", emptyList<UiText>(), open.said)
    }

    @Test fun `a refused tender stays in the form`() = runTest {
        refusal = "tender_rate_limited"
        val open = open()
        open.model.fill()
        open.model.publish()
        runCurrent()
        assertEquals(listOf(R.string.errors_tenderRateLimited), open.said.map(UiText::id))
        assertEquals("Roof repair", open.model.state.value.form.title)
        assertNull(open.model.state.value.posted)
        assertFalse(open.model.state.value.saving)
    }

    @Test fun `an incomplete tender is not sent`() = runTest {
        val page = open().model
        page.publish()
        runCurrent()
        assertEquals(0, posted.size)
        assertEquals(setOf("title", "description", "location", "name", "phone"), page.state.value.errors.keys)
        page.fill()
        assertEquals("the red fields follow what is typed", emptyMap<String, Int>(), page.state.value.errors)
    }
}
