package com.xirfadnet.app.ui.admin

import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.xirfadnet.app.core.ui.Toasts
import com.xirfadnet.app.data.model.AdminReport
import com.xirfadnet.app.data.model.ReportItem
import com.xirfadnet.app.data.model.ReportReason
import com.xirfadnet.app.data.model.ReportStatus
import com.xirfadnet.app.data.model.ReportTarget
import com.xirfadnet.app.data.model.ReportUser
import com.xirfadnet.app.data.model.ReporterName
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.testing.AdminScreenTest
import com.xirfadnet.app.ui.navigation.JobDetailRoute
import com.xirfadnet.app.ui.navigation.TenderDetailRoute
import com.xirfadnet.app.ui.navigation.WorkerDetailRoute
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

/** What was reported, and what can be done about it. */
class AdminReportsScreenTest : AdminScreenTest() {
    private val user = AdminReport(
        "r1", ReportTarget.User, ReportReason.Fraud, "Asked for money first", createdAt = Instant.now().minusSeconds(7300).toString(),
        reporter = ReporterName("Omar Farah"), targetUser = ReportUser("w1", "Ali Hassan"),
    )
    private val job = AdminReport(
        "r2", ReportTarget.Job, ReportReason.Spam, adminNote = "Seen twice", createdAt = "2026-12-01T08:00:00Z",
        targetJob = ReportItem("j1", "3 masons for a villa", "open"),
    )
    private val tender = AdminReport(
        "r3", ReportTarget.Tender, ReportReason.Other, createdAt = "2026-12-01T08:00:00Z", reporter = ReporterName("Hodan"),
        targetTender = ReportItem("t1", "Roof of a school", "closed"),
    )
    private val reports = MutableStateFlow(loaded(user, job, tender))
    private val tab = MutableStateFlow(ReportStatus.Open)
    private val notes = MutableStateFlow(mapOf("r2" to "Called them"))
    private val model = mockk<AdminReportsViewModel>(relaxed = true) {
        every { reports } returns this@AdminReportsScreenTest.reports
        every { tab } returns this@AdminReportsScreenTest.tab
        every { notes } returns this@AdminReportsScreenTest.notes
        every { busy } returns working
        every { messages } returns Toasts()
    }

    private fun show() = open { AdminReportsScreen(nav, model) }

    @Test fun `a report says what is wrong, with whom and who says so`() {
        show()
        shown("Fraud or scam", "Ali Hassan", "Asked for money first")
        text("· reported by Omar Farah · 2 hours ago").assertIsDisplayed()
        shown("Spam or advertising", "3 masons for a villa", "Admin note: Seen twice")
        text("reported by —", part = true).assertIsDisplayed()
        shown("Other", "Roof of a school")
        assertEquals("the tab and the three reports", 4, count("Open"))
    }

    @Test fun `it leads to what was reported`() {
        show()
        text("Ali Hassan").performClick()
        verify(exactly = 1) { nav.open(WorkerDetailRoute("w1")) }
        text("3 masons for a villa").performClick()
        verify(exactly = 1) { nav.open(JobDetailRoute("j1")) }
        text("Roof of a school").performClick()
        verify(exactly = 1) { nav.open(TenderDetailRoute("t1")) }
    }

    @Test fun `employers have no page, and what is gone is called deleted`() {
        reports.value = loaded(user.copy(targetUser = ReportUser("e1", "Omar Farah", Role.Employer)), job.copy(targetJob = null))
        show()
        text("Omar Farah").assertHasNoClickAction()
        text("Deleted").assertHasNoClickAction()
        gone("Close and hide job")
    }

    @Test fun `what can be done depends on what was reported`() {
        show()
        assertEquals(listOf(1, 1, 3, 3), listOf("Suspend", "Close and hide job", "Resolve", "Dismiss").map(::count))
        text("Suspend").performClick()
        verify(exactly = 1) { model.suspendUser(user) }
        text("Close and hide job").performClick()
        verify(exactly = 1) { model.hide(job) }
        texts("Resolve").onFirst().performClick()
        verify(exactly = 1) { model.setStatus(user, ReportStatus.Resolved) }
        texts("Dismiss").onLast().performClick()
        verify(exactly = 1) { model.setStatus(tender, ReportStatus.Dismissed) }
        reports.value = loaded(user.copy(targetUser = user.targetUser?.copy(isSuspended = true)))
        compose.waitForIdle()
        gone("Suspend")
    }

    @Test fun `a note can be written before it is closed`() {
        show()
        text("Called them").assertIsDisplayed()
        texts("Note (optional)").onFirst().performTextInput("Warned")
        verify(exactly = 1) { model.note("r1", "Warned") }
    }

    @Test fun `while something is done about a report, only its buttons wait`() {
        working.value = setOf("r1")
        show()
        text("Suspend").assertIsNotEnabled()
        texts("Resolve").onFirst().assertIsNotEnabled()
        texts("Dismiss").onFirst().assertIsNotEnabled()
        texts("Resolve").onLast().assertIsEnabled()
    }

    @Test fun `a closed report can only be opened again`() {
        val closed = user.copy(status = ReportStatus.Resolved)
        reports.value = loaded(closed)
        tab.value = ReportStatus.Resolved
        show()
        texts("Resolved").onFirst().assertIsSelected()
        gone("Suspend", "Resolve", "Dismiss", "Note (optional)")
        text("Reopen").performClick()
        verify(exactly = 1) { model.setStatus(closed, ReportStatus.Open) }
        reports.value = loaded()
        text("No reports").assertIsDisplayed()
        text("Dismissed").performClick()
        verify(exactly = 1) { model.select(ReportStatus.Dismissed) }
    }
}
