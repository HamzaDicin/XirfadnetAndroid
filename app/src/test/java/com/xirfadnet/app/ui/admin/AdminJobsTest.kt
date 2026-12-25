package com.xirfadnet.app.ui.admin

import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.data.model.AdminJobEdit
import com.xirfadnet.app.data.model.JobStatus
import com.xirfadnet.app.data.model.TenderStatus
import com.xirfadnet.app.data.model.TenderTab
import com.xirfadnet.app.testing.AdminPageTest
import com.xirfadnet.app.testing.FakeServer
import com.xirfadnet.app.testing.OpenPage
import com.xirfadnet.app.testing.id
import com.xirfadnet.app.testing.reopened
import com.xirfadnet.app.testing.sent
import io.ktor.client.request.HttpRequestData
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.time.Duration.Companion.seconds

/** The lists of all jobs and tenders, on a pretend server. */
@RunWith(AndroidJUnit4::class)
class AdminJobsTest : AdminPageTest() {
    private fun job(id: String, approved: Boolean = false, status: String = "open") =
        """{"id":"$id","employer_id":"e1","title":"Job $id","description":"Paint it","trade_id":1,"location_id":2,"pay_amount":5000,"workers_needed":2,
            "is_approved":$approved,"status":"$status","employer":{"id":"e1","full_name":"Boss"}}"""

    private suspend fun TestScope.jobs(
        handle: SavedStateHandle = SavedStateHandle(), answer: suspend FakeServer.(HttpRequestData) -> FakeServer.Reply,
    ): OpenPage<AdminJobsViewModel> {
        val page = AdminJobsViewModel(handle, tools(), repository(answer))
        return OpenPage(this, page, page.messages, page.jobs, page.reference)
    }

    private val AdminJobsViewModel.ids get() = jobs.value.items.map { it.id }

    @Test fun `an approved job says so at once, and leaves the list of those that wait for it`() = runTest {
        val open = jobs { request ->
            if (request.changes) return@jobs done().also { delay(5.seconds) }
            if (asked("jobs").size > 2) delay(20.seconds)
            rows(job("j1"), job("j2"))
        }
        val page = open.model
        page.approval(false)
        runCurrent()
        page.setApproved(page.jobs.value.items.first(), true)
        runCurrent()
        assertTrue(page.jobs.value.items.first().isApproved)
        assertEquals("no tap hits the next one", listOf("j1", "j2"), page.ids)
        page.setApproved(page.jobs.value.items.first(), false)
        advanceTimeBy(6.seconds)
        assertEquals(listOf("""{"is_approved":true}"""), changed("jobs"))
        assertEquals(listOf("j2"), page.ids)
        assertEquals(listOf(R.string.admin_jobs_approvedToast), open.said.map { it.id() })
    }

    @Test fun `a closed job stays in the list of all jobs`() = runTest {
        var closed = false
        val open = jobs { if (it.changes) done().also { closed = true } else rows(job("j1", status = if (closed) "closed" else "open")) }
        open.model.close(open.model.jobs.value.items.single())
        runCurrent()
        assertEquals(listOf("""{"status":"closed"}"""), changed("jobs"))
        assertEquals(JobStatus.Closed, open.model.jobs.value.items.single().status)
        assertEquals(UiText.Res(R.string.myJobs_statusChanged, listOf(UiText.Res(R.string.jobStatus_closed))), open.said.single())
    }

    @Test fun `jobs are looked for by title, status and approval, and the choice is kept`() = runTest {
        val handle = SavedStateHandle()
        val page = jobs(handle) { rows(job("j1")) }.model
        page.query("paint")
        page.search()
        page.status(JobStatus.Open)
        page.approval(true)
        runCurrent()
        val last = asked("jobs").last().url.parameters
        assertEquals(listOf("ilike.%paint%", "eq.open", "eq.true"), listOf(last["title"], last["status"], last["is_approved"]))
        val again = jobs(handle.reopened()) { rows(job("j1")) }.model
        assertEquals("paint", again.query.value)
        assertEquals(page.filter.value, again.filter.value)
    }

    @Test fun `a deleted job goes at once`() = runTest {
        var deleted = 0
        val open = jobs {
            if (!it.changes) return@jobs rows(job("j1"), job("j2"), total = 2)
            delay(5.seconds)
            deleted++
            done()
        }
        open.model.delete(open.model.jobs.value.items.first())
        runCurrent()
        assertEquals(listOf("j2") to 0, open.model.ids to deleted)
        open.leave()
        advanceTimeBy(6.seconds)
        assertEquals("also when the page is left", 1, deleted)
    }

    @Test fun `the first jobs are there from the last time`() = runTest {
        jobs { rows(job("j1")) }.leave()
        assertEquals(listOf("j1"), jobs { throw IOException("no network") }.model.ids)
    }

    // --- the sheet of a job

    private fun edit(title: String = "Paint", pay: String = "5000", workers: String = "2", description: String = "") =
        AdminJobEdit(title, description, 1, 2, pay, workers, JobStatus.Open)

    @Test fun `a job is checked as the database does it`() {
        assertEquals(emptyMap<String, Int>(), edit().errors())
        assertEquals(setOf("title"), edit(title = " ab ").errors().keys)
        assertEquals(setOf("title"), edit(title = "x".repeat(121)).errors().keys)
        assertEquals(setOf("workers"), edit(workers = "0").errors().keys)
        assertEquals(setOf("workers"), edit(workers = "501").errors().keys)
        assertEquals(setOf("pay"), edit(pay = "-1").errors().keys)
        assertEquals(setOf("pay"), edit(pay = "3000000000").errors().keys)
        assertEquals(setOf("description"), edit(description = "x".repeat(4001)).errors().keys)
    }

    @Test fun `a job with a mistake is not sent, a right one once`() = runTest {
        val open = jobs { request ->
            if (request.changes) return@jobs done().also { delay(3.seconds) }
            if (asked("jobs").size > 1) delay(20.seconds)
            rows(job("j1"))
        }
        val page = open.model
        page.edit(page.jobs.value.items.single())
        page.editing.edit { it.copy(edit = it.edit.copy(workersNeeded = "")) }
        assertEquals("not before it is sent", emptyMap<String, Int>(), page.editing.state.value.errors)
        page.save()
        assertEquals(mapOf("workers" to R.string.validation_required), page.editing.state.value.errors)
        page.editing.edit { it.copy(edit = it.edit.copy(workersNeeded = "3", title = "Two rooms")) }
        assertEquals("the mistake goes as it is corrected", emptyMap<String, Int>(), page.editing.state.value.errors)
        page.save()
        page.save()
        advanceTimeBy(4.seconds)
        assertEquals(1, changed("jobs").size)
        assertTrue(changed("jobs").single(), "\"workers_needed\":3" in changed("jobs").single())
        assertNull(page.editing.state.value.form)
        assertEquals("Two rooms" to 3, page.jobs.value.items.single().let { it.title to it.workersNeeded })
        assertEquals(listOf(R.string.common_saved), open.said.map { it.id() })
    }

    @Test fun `an export has the names of trades and places`() = runTest {
        val page = jobs { rows(job("j1")) }.model
        page.export(AppLanguage.FR)
        runCurrent()
        val row = page.csv.ready.value!!.rows.single()
        assertEquals(listOf("j1", "Job j1", "Maçon", "Tadjourah", "Boss", 2), row.take(6))
    }

    // --- tenders

    private fun tender(id: String, approved: Boolean = false) =
        """{"id":"$id","title":"Tender $id","is_approved":$approved,"status":"open","tender_bids":[{"count":3}]}"""

    private suspend fun TestScope.tenders(answer: suspend FakeServer.(HttpRequestData) -> FakeServer.Reply): OpenPage<AdminTendersViewModel> {
        val page = AdminTendersViewModel(SavedStateHandle(), tools(), repository(answer))
        return OpenPage(this, page, page.messages, page.tenders, page.reference)
    }

    @Test fun `an approved tender leaves the tab of those that wait when the server has it`() = runTest {
        val open = tenders { request ->
            when {
                request.changes -> done().also { delay(5.seconds) }
                asked("tenders").size > 1 -> rows(tender("t2")).also { delay(20.seconds) }
                else -> rows(tender("t1"), tender("t2"))
            }
        }
        val page = open.model
        page.setApproved(page.tenders.value.items.first(), true)
        runCurrent()
        assertEquals(listOf(true, false), page.tenders.value.items.map { it.isApproved })
        advanceTimeBy(6.seconds)
        assertEquals(listOf("t2"), page.tenders.value.items.map { it.id })
        assertEquals(listOf(R.string.admin_tenders_approvedToast), open.said.map { it.id() })
    }

    @Test fun `a tender stays in the list of all tenders, whatever is done with it`() = runTest {
        val open = tenders { if (it.changes) done() else rows(tender("t1", approved = true)).also { delay(5.seconds) } }
        val page = open.model
        page.select(TenderTab.All)
        advanceTimeBy(6.seconds)
        page.setApproved(page.tenders.value.items.single(), false)
        page.close(page.tenders.value.items.single())
        runCurrent()
        assertEquals("one thing at a time", listOf("""{"is_approved":false}"""), changed("tenders"))
        page.close(page.tenders.value.items.single())
        runCurrent()
        val tender = page.tenders.value.items.single()
        assertEquals(false to TenderStatus.Closed, tender.isApproved to tender.status)
        assertEquals(UiText.Res(R.string.tenders_statusChanged, listOf(UiText.Res(R.string.tenderStatus_closed))), open.said.last())
    }

    @Test fun `the tab is kept, and each has its list from the last time`() = runTest {
        val open = tenders { rows(tender(if (it.url.parameters["is_approved"] == "eq.true") "yes" else "no")) }
        open.model.select(TenderTab.Approved)
        runCurrent()
        open.leave()
        val page = tenders { throw IOException("no network") }.model
        assertEquals("no", page.tenders.value.items.single().id)
        page.select(TenderTab.Approved)
        runCurrent()
        assertEquals("yes", page.tenders.value.items.single().id)
    }
}
