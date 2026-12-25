package com.xirfadnet.app.ui.admin

import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.xirfadnet.app.R
import com.xirfadnet.app.core.load.Topic
import com.xirfadnet.app.data.model.NamedTable
import com.xirfadnet.app.testing.AdminPageTest
import com.xirfadnet.app.testing.FakeServer
import com.xirfadnet.app.testing.OpenPage
import com.xirfadnet.app.testing.id
import com.xirfadnet.app.testing.look
import com.xirfadnet.app.testing.reopened
import com.xirfadnet.app.testing.sent
import com.xirfadnet.app.testing.table
import com.xirfadnet.app.ui.PageTools
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpMethod
import io.mockk.coVerify
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** The trades and places, the settings of the site and the figures, on a pretend server. */
@RunWith(AndroidJUnit4::class)
class AdminSiteTest : AdminPageTest() {
    // --- trades and places

    private fun trade(id: Int, active: Boolean = true) =
        """{"id":$id,"slug":"mason","name_fr":"Maçon","name_en":"Mason","name_ar":"بناء","name_so":"Wastaad","icon":"brick-wall",
            "is_active":$active,"sort_order":$id}"""

    private suspend fun TestScope.trades(
        tools: PageTools = tools(), handle: SavedStateHandle = SavedStateHandle(mapOf("table" to NamedTable.Trades)),
        answer: suspend FakeServer.(HttpRequestData) -> FakeServer.Reply,
    ): OpenPage<AdminNamedViewModel> {
        val page = AdminNamedViewModel(handle, tools, repository(answer))
        return OpenPage(this, page, page.messages, page.rows)
    }

    @Test fun `a switch moves at once, is sent once, and goes back when the server refuses`() = runTest {
        val open = trades { if (it.changes) refused().also { delay(5.seconds) } else rows(trade(1), trade(2)) }
        val page = open.model
        val row = page.rows.value.value!!.first()
        page.toggle(row)
        page.toggle(row)
        runCurrent()
        assertEquals(listOf(false, true), page.rows.value.value?.map { it.isActive })
        advanceTimeBy(6.seconds)
        assertEquals(listOf(true, true), page.rows.value.value?.map { it.isActive })
        assertEquals(listOf("""{"is_active":false}"""), changed("trades"))
        assertEquals(listOf(R.string.errors_forbidden), open.said.map { it.id() })
    }

    @Test fun `the select boxes of the app follow a change`() = runTest {
        val tools = tools()
        val page = trades(tools) { if (it.changes) done() else rows(trade(1)) }.model
        page.toggle(page.rows.value.value!!.single())
        runCurrent()
        coVerify(exactly = 1) { tools.reference.refresh() }
        assertEquals("the list is loaded again", 2, asked("trades").size)
    }

    @Test fun `a new trade is last, needs its names, and is added once`() = runTest {
        val handle = SavedStateHandle(mapOf("table" to NamedTable.Trades))
        val tools = tools()
        val open = trades(tools, handle) { if (it.method == HttpMethod.Post) done().also { delay(3.seconds) } else rows(trade(1), trade(2)) }
        val page = open.model
        page.add()
        assertEquals("3", page.editing.state.value.form?.sortOrder)
        page.editing.edit { it.copy(nameFr = "Peintre", nameEn = "Painter") }
        page.save()
        runCurrent()
        assertEquals(R.string.app_adminNamesRequired, page.editing.state.value.error?.id())
        val asked = server.requests // the page opened again below has a server of its own
        fun added() = asked.filter { it.method == HttpMethod.Post }.map { it.sent }
        assertEquals(0, added().size)
        page.editing.edit { it.copy(nameAr = "دهان") }
        assertEquals("Peintre", handle.reopened().let { AdminNamedViewModel(it, tools, repository { rows() }) }.editing.state.value.form?.nameFr)
        page.save()
        page.save()
        advanceTimeBy(4.seconds)
        assertTrue(added().single(), "\"sort_order\":3" in added().single() && "\"slug\":\"painter\"" in added().single())
        assertNull(page.editing.state.value.form)
        assertEquals(listOf(R.string.common_saved), open.said.map { it.id() })
    }

    @Test fun `a trade is saved once, and the page says so`() = runTest {
        val tools = tools()
        val open = trades(tools) { if (it.changes) done().also { delay(3.seconds) } else rows(trade(1), trade(2)) }
        val page = open.model
        page.edit(page.rows.value.value!!.first())
        page.editing.edit { it.copy(nameFr = "Maçonnerie") }
        page.save()
        page.save()
        advanceTimeBy(4.seconds)
        assertEquals(1, changed("trades").size)
        assertFalse("Somali stays as it is", "name_so" in changed("trades").single())
        assertNull(page.editing.state.value.form)
        assertEquals(listOf(R.string.common_saved), open.said.map { it.id() })
        coVerify(exactly = 1) { tools.reference.refresh() }
    }

    @Test fun `the trades are there from the last time`() = runTest {
        trades { rows(trade(1)) }.leave()
        assertEquals(1, trades { throw IOException("no network") }.model.rows.value.value?.size)
    }

    // --- settings

    private fun settings(address: String = "Djibouti", phone: String = "+253 77") =
        """[{"id":1,"contact_email":"a@b.dj","contact_phone":"$phone","address":"$address","announcement_so":"Soo dhawoow"}]"""

    private suspend fun TestScope.settingsPage(
        handle: SavedStateHandle = SavedStateHandle(), tools: PageTools = tools(), answer: suspend FakeServer.(HttpRequestData) -> FakeServer.Reply,
    ): OpenPage<AdminSettingsViewModel> {
        val page = AdminSettingsViewModel(handle, tools, repository(answer))
        return OpenPage(this, page, page.messages, page.state)
    }

    @Test fun `what is typed is not replaced when the settings are loaded again`() = runTest {
        var phone = "+253 77"
        val page = settingsPage { json(settings(phone = phone)) }.model
        page.edit { it.copy(address = "Balbala") }
        assertTrue(page.state.value.changed)
        phone = "+253 21"
        page.refresh()
        runCurrent()
        assertEquals("Balbala" to "+253 21", page.state.value.form?.let { it.address to it.contactPhone })
    }

    @Test fun `only what was changed is sent, once, and the app follows`() = runTest {
        val tools = tools()
        val open = settingsPage(tools = tools) { if (it.changes) done().also { delay(3.seconds) } else json(settings()) }
        val page = open.model
        page.edit { it.copy(address = "Balbala", requireJobApproval = true) }
        page.save()
        page.save()
        runCurrent()
        assertTrue(page.state.value.saving)
        advanceTimeBy(4.seconds)
        assertEquals(listOf("""{"address":"Balbala","require_job_approval":true}"""), changed("site_settings"))
        assertEquals(false to false, page.state.value.saving to page.state.value.changed)
        assertEquals(listOf(R.string.common_saved), open.said.map { it.id() })
        coVerify(exactly = 1) { tools.reference.refresh() }
    }

    @Test fun `settings that could not be saved stay typed, also when Android closes the app`() = runTest {
        val handle = SavedStateHandle()
        val open = settingsPage(handle) { if (it.changes) refused() else json(settings()) }
        open.model.edit { it.copy(address = "Balbala") }
        open.model.save()
        runCurrent()
        assertEquals("Balbala" to true, open.model.state.value.let { it.form?.address to it.changed })
        assertEquals(listOf(R.string.errors_forbidden), open.said.map { it.id() })
        val again = settingsPage(handle.reopened()) { throw IOException("no network") }.model
        assertEquals("Balbala" to true, again.state.value.let { it.form?.address to it.changed })
    }

    // --- the figures

    private fun figures(pending: Int) = """{"workers":12,"pending_verifications":$pending,"pending_jobs":3}"""

    @Test fun `the figures are there from the last time and follow what is handled`() = runTest {
        var pending = 5
        val answer: suspend FakeServer.(HttpRequestData) -> FakeServer.Reply = { request ->
            delay(2.seconds)
            json(if (request.table == "admin_stats") figures(pending) else "4")
        }
        val first = AdminFiguresViewModel(tools(), repository(answer))
        OpenPage(this, first, first.messages, first.stats, first.badges).also { advanceTimeBy(3.seconds) }.leave()
        val page = AdminFiguresViewModel(tools(), repository(answer))
        look(page.stats, page.badges)
        assertEquals("at once", 12L, page.stats.value.value?.workers)
        assertEquals(AdminBadges(verification = 5, jobs = 3, tenders = 4), page.badges.value)
        advanceTimeBy(3.seconds)
        pending = 4
        changes.announce(Topic.Documents)
        advanceTimeBy(3.seconds)
        assertEquals(4L, page.badges.value.verification)
    }

    @Test fun `the figures are only loaded while somebody looks at them`() = runTest {
        val page = AdminFiguresViewModel(tools(), repository { json(if (it.table == "admin_stats") figures(1) else "0") })
        advanceTimeBy(5.minutes)
        assertEquals(0, server.requests.size)
        val open = OpenPage(this, page, page.messages, page.stats, page.badges)
        assertEquals(listOf("admin_stats", "pending_tender_count"), server.requests.map { it.table }.sorted())
        open.hide()
        advanceTimeBy(6.seconds)
        changes.announce(Topic.Jobs)
        advanceTimeBy(5.minutes)
        assertEquals(2, server.requests.size)
        assertTrue(server.requests.first { it.table == "admin_stats" }.sent.contains("182"))
    }

    @Test fun `one figure that is missing does not hide the others`() = runTest {
        val page = AdminFiguresViewModel(tools(), repository { if (it.table == "admin_stats") json(figures(1)) else refused() })
        look(page.stats, page.badges)
        assertEquals(AdminBadges(verification = 1, jobs = 3), page.badges.value)
    }
}
