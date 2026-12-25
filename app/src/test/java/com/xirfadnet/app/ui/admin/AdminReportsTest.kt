package com.xirfadnet.app.ui.admin

import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.xirfadnet.app.R
import com.xirfadnet.app.core.load.Topic
import com.xirfadnet.app.data.model.ReportStatus
import com.xirfadnet.app.data.model.ReviewTab
import com.xirfadnet.app.testing.AdminPageTest
import com.xirfadnet.app.testing.FakeServer
import com.xirfadnet.app.testing.OpenPage
import com.xirfadnet.app.testing.id
import com.xirfadnet.app.testing.reopened
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpMethod
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.time.Duration.Companion.seconds

/** Reports, reviews and messages from the contact form, on a pretend server. */
@RunWith(AndroidJUnit4::class)
class AdminReportsTest : AdminPageTest() {
    private fun report(id: String, about: String = userReport(), status: String = "open", note: String = "null") =
        """{"id":"$id","reason":"fraud","status":"$status","admin_note":$note,$about}"""

    private fun userReport(suspended: Boolean = false) =
        """"target_type":"user","target_user":{"id":"u1","full_name":"Ali","role":"worker","is_suspended":$suspended}"""

    private fun jobReport(status: String = "open") = """"target_type":"job","target_job":{"id":"j1","title":"Paint","status":"$status"}"""

    private val tenderReport = """"target_type":"tender","target_tender":{"id":"t1","title":"Roof","status":"open"}"""

    private suspend fun TestScope.reports(
        handle: SavedStateHandle = SavedStateHandle(), answer: suspend FakeServer.(HttpRequestData) -> FakeServer.Reply,
    ): OpenPage<AdminReportsViewModel> {
        val page = AdminReportsViewModel(handle, tools(), repository(answer))
        return OpenPage(this, page, page.messages, page.reports)
    }

    private val AdminReportsViewModel.shown get() = reports.value.items

    @Test fun `a resolved report is sent once with its note, and then leaves the tab`() = runTest {
        val open = reports { request ->
            if (request.changes) return@reports done().also { delay(5.seconds) }
            if (asked("reports").size > 1) delay(20.seconds)
            rows(report("r1"), report("r2"))
        }
        val page = open.model
        page.note("r1", " Called them ")
        val report = page.shown.first()
        page.setStatus(report, ReportStatus.Resolved)
        page.setStatus(report, ReportStatus.Dismissed)
        runCurrent()
        assertEquals(listOf(ReportStatus.Resolved, ReportStatus.Open), page.shown.map { it.status })
        advanceTimeBy(6.seconds)
        assertEquals(listOf("""{"status":"resolved","admin_note":"Called them"}"""), changed("reports"))
        assertEquals(listOf("r2"), page.shown.map { it.id })
        assertEquals("the note was sent", emptyMap<String, String>(), page.notes.value)
        assertEquals(listOf(R.string.admin_reports_updated), open.said.map { it.id() })
    }

    @Test fun `a note is still there after a refusal and when Android closes the app`() = runTest {
        val handle = SavedStateHandle()
        val open = reports(handle) { if (it.changes) refused() else rows(report("r1")) }
        open.model.note("r1", "Called them")
        open.model.setStatus(open.model.shown.single(), ReportStatus.Resolved)
        runCurrent()
        assertEquals("Called them", open.model.notes.value["r1"])
        assertEquals(ReportStatus.Open, open.model.shown.single().status)
        val again = reports(handle.reopened()) { rows(report("r1")) }.model
        assertEquals("Called them", again.notes.value["r1"])
    }

    @Test fun `a suspended user is so in every report about them, and those reports stay`() = runTest {
        var suspended = false
        val open = reports { request ->
            if (request.changes) return@reports done().also { delay(5.seconds) }.also { suspended = true }
            rows(report("r1", userReport(suspended)), report("r2", userReport(suspended)), report("r3", jobReport()))
        }
        val page = open.model
        page.suspendUser(page.shown.first())
        runCurrent()
        assertEquals("at once", listOf(true, true, null), page.shown.map { it.targetUser?.isSuspended })
        advanceTimeBy(6.seconds)
        assertEquals(3, page.shown.size)
        assertEquals(listOf("""{"is_suspended":true}"""), changed("profiles"))
        assertEquals(listOf(R.string.admin_users_suspended), open.said.map { it.id() })
    }

    @Test fun `a reported job or tender is hidden, and the public lists follow`() = runTest {
        val open = reports { if (it.changes) done() else rows(report("r1", jobReport()), report("r2", tenderReport)).also { delay(5.seconds) } }
        val page = open.model
        advanceTimeBy(6.seconds)
        val before = listOf(Topic.Jobs, Topic.Tenders).map { changes.version(setOf(it)) }
        page.hide(page.shown[0])
        page.hide(page.shown[1])
        runCurrent()
        assertEquals(listOf("""{"status":"closed","is_approved":false}"""), changed("jobs"))
        assertEquals(changed("jobs"), changed("tenders"))
        assertEquals("closed" to "closed", page.shown[0].targetJob?.status to page.shown[1].targetTender?.status)
        assertEquals(before.map { it + 1 }, listOf(Topic.Jobs, Topic.Tenders).map { changes.version(setOf(it)) })
        assertEquals(List(2) { R.string.admin_reports_jobHidden }, open.said.map { it.id() })
    }

    @Test fun `each tab of the reports is there from the last time`() = runTest {
        val open = reports { rows(report(it.url.parameters["status"].orEmpty())) }
        open.model.select(ReportStatus.Dismissed)
        runCurrent()
        open.leave()
        val page = reports { throw IOException("no network") }.model
        assertEquals("eq.open", page.shown.single().id)
        page.select(ReportStatus.Dismissed)
        runCurrent()
        assertEquals("eq.dismissed", page.shown.single().id)
    }

    // --- reviews

    private fun review(id: String, rating: Int = 1, hidden: Boolean = false) = """{"id":"$id","rating":$rating,"is_hidden":$hidden}"""

    private suspend fun TestScope.reviews(answer: suspend FakeServer.(HttpRequestData) -> FakeServer.Reply): OpenPage<AdminReviewsViewModel> {
        val page = AdminReviewsViewModel(SavedStateHandle(), tools(), repository(answer))
        return OpenPage(this, page, page.messages, page.reviews)
    }

    @Test fun `a hidden review stays among all, and one that is shown again leaves the hidden ones`() = runTest {
        val open = reviews { request ->
            when {
                request.changes -> done()
                request.url.parameters["is_hidden"] != null -> rows(review("v2", hidden = true), review("v3", hidden = true)).also { delay(5.seconds) }
                else -> rows(review("v1")).also { delay(5.seconds) }
            }
        }
        val page = open.model
        advanceTimeBy(6.seconds)
        page.toggleHidden(page.reviews.value.items.single())
        runCurrent()
        assertTrue(page.reviews.value.items.single().isHidden)
        page.select(ReviewTab.Hidden)
        advanceTimeBy(6.seconds)
        page.toggleHidden(page.reviews.value.items.first())
        runCurrent()
        assertEquals(listOf("v3"), page.reviews.value.items.map { it.id })
        assertEquals(listOf(R.string.admin_reviews_hidden, R.string.admin_reviews_shown), open.said.map { it.id() })
    }

    @Test fun `a deleted review goes at once, and the ratings of the workers follow`() = runTest {
        val open = reviews { if (it.changes) done().also { delay(5.seconds) } else rows(review("v1"), review("v2")) }
        val before = changes.version(setOf(Topic.Profile))
        open.model.delete(open.model.reviews.value.items.first())
        runCurrent()
        assertEquals(listOf("v2"), open.model.reviews.value.items.map { it.id })
        advanceTimeBy(6.seconds)
        assertEquals(before + 1, changes.version(setOf(Topic.Profile)))
        assertEquals(listOf(R.string.admin_reviews_deleted), open.said.map { it.id() })
    }

    // --- the inbox

    private fun message(id: String, read: Boolean = false) = """{"id":"$id","name":"Asma","email":"a@b.dj","message":"Hello","is_read":$read}"""

    private suspend fun TestScope.inbox(answer: suspend FakeServer.(HttpRequestData) -> FakeServer.Reply): OpenPage<AdminInboxViewModel> {
        val page = AdminInboxViewModel(tools(), repository(answer))
        return OpenPage(this, page, page.messages, page.inbox)
    }

    @Test fun `a message is marked as read at once, and nothing is said about it`() = runTest {
        val open = inbox { if (it.changes) done().also { delay(5.seconds) } else rows(message("m1")) }
        val page = open.model
        val before = changes.version(setOf(Topic.Contact))
        page.toggleRead(page.inbox.value.items.single())
        page.toggleRead(page.inbox.value.items.single())
        runCurrent()
        assertTrue(page.inbox.value.items.single().isRead)
        advanceTimeBy(6.seconds)
        assertEquals(listOf("""{"is_read":true}"""), changed("contact_messages"))
        assertEquals(before + 1, changes.version(setOf(Topic.Contact)))
        assertEquals(0, open.said.size)
    }

    @Test fun `a message that could not be deleted comes back`() = runTest {
        val open = inbox { if (it.changes) refused().also { delay(5.seconds) } else rows(message("m1"), message("m2", read = true)) }
        val page = open.model
        page.delete(page.inbox.value.items.first())
        runCurrent()
        assertEquals(listOf("m2"), page.inbox.value.items.map { it.id })
        advanceTimeBy(6.seconds)
        assertEquals(listOf("m1", "m2"), page.inbox.value.items.map { it.id })
        assertEquals(listOf(R.string.errors_forbidden), open.said.map { it.id() })
        assertEquals(1, server.requests.count { it.method == HttpMethod.Delete })
        assertFalse(page.inbox.value.items.first().isRead)
    }
}
