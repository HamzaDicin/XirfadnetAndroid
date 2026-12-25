package com.xirfadnet.app.ui.admin

import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.SavedStateHandle
import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.core.ui.Toasts
import com.xirfadnet.app.data.admin.JobFilter
import com.xirfadnet.app.data.model.AdminJobEdit
import com.xirfadnet.app.data.model.EmployerSummary
import com.xirfadnet.app.data.model.EmployerType
import com.xirfadnet.app.data.model.Job
import com.xirfadnet.app.data.model.JobEmployer
import com.xirfadnet.app.data.model.JobStatus
import com.xirfadnet.app.data.model.PayType
import com.xirfadnet.app.testing.AdminScreenTest
import com.xirfadnet.app.ui.navigation.JobDetailRoute
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Test

/** All jobs, and the sheet in which one is changed. */
class AdminJobsScreenTest : AdminScreenTest() {
    private val waiting = Job(
        "j1", "e1", "3 masons for a villa", tradeId = 1, description = "Walls of two floors", locationId = 1, workersNeeded = 3, payAmount = 8000,
        isApproved = false, createdAt = "2026-12-20T08:00:00Z",
        employer = JobEmployer("e1", "Omar Farah", employerProfile = EmployerSummary(EmployerType.Company, "Buildit SARL")),
    )
    private val closed = Job(
        "j2", "e2", "New pipes", tradeId = 3, locationId = 2, payType = PayType.Fixed, payAmount = 45_000, status = JobStatus.Closed,
        createdAt = "2026-12-19T08:00:00Z", employer = JobEmployer("e2", "Fatouma Aden"),
    )
    private val jobs = MutableStateFlow(loaded(waiting, closed))
    private val filter = MutableStateFlow(JobFilter())
    private val editing = SheetForm(page, SavedStateHandle(), "edited", EditedJob.serializer(), check = { it.edit.errors() })
    private val model = mockk<AdminJobsViewModel>(relaxed = true) {
        every { jobs } returns this@AdminJobsScreenTest.jobs
        every { filter } returns this@AdminJobsScreenTest.filter
        every { query } returns MutableStateFlow("")
        every { busy } returns working
        every { reference } returns names
        every { messages } returns Toasts()
        every { csv } returns this@AdminJobsScreenTest.csv
        every { editing } returns this@AdminJobsScreenTest.editing
        every { edit(any()) } answers { firstArg<Job>().let { editing.open(EditedJob(it.id, AdminJobEdit.of(it))) } }
    }

    private fun show() = open { AdminJobsScreen(nav, model) }

    private fun SemanticsNodeInteraction.click() = performScrollTo().performClick()

    @Test fun `a job says whose it is, where and for how much`() {
        show()
        shown("2 jobs", "3 masons for a villa", "New pipes", "Awaiting approval")
        // A price is not torn apart at the end of a line
        text("Buildit SARL · Mason · Balbala · 8,000\u00A0DJF\u00A0/\u00A0day · 20 Dec 2026").assertIsDisplayed()
        text("Fatouma Aden · Plumber · Tadjourah · 45,000\u00A0DJF · 19 Dec 2026").assertIsDisplayed()
        shown("Open", "Closed")
    }

    @Test fun `the buttons are those of what can still be done`() {
        show()
        assertEquals(listOf(1, 1, 1), listOf("Approve", "Unpublish", "Close").map(::count))
        text("Approve").performClick()
        verify(exactly = 1) { model.setApproved(waiting, true) }
        text("Unpublish").performClick()
        verify(exactly = 1) { model.setApproved(closed, false) }
        text("Close").performClick()
        verify(exactly = 1) { model.close(waiting) }
        buttons("View").onLast().performClick()
        verify(exactly = 1) { nav.open(JobDetailRoute("j2")) }
    }

    @Test fun `while something is done with a job, only its buttons wait`() {
        working.value = setOf("j1")
        show()
        text("Approve").assertIsNotEnabled()
        text("Close").assertIsNotEnabled()
        buttons("Edit").onFirst().assertIsNotEnabled()
        buttons("Delete").onFirst().assertIsNotEnabled()
        buttons("View").onFirst().assertIsEnabled()
        text("Unpublish").assertIsEnabled()
    }

    @Test fun `deleting asks first`() {
        show()
        buttons("Delete").onFirst().performClick()
        shown("Delete this job?", "The job and all its applications will be permanently deleted.")
        verify(exactly = 0) { model.delete(any()) }
        text("Delete").performClick()
        verify(exactly = 1) { model.delete(waiting) }
        gone("Delete this job?")
    }

    @Test fun `the list is searched and narrowed`() {
        show()
        text("Search jobs…").performTextInput("villa")
        verify { model.query("villa") }
        button("Status, All statuses").performClick()
        text("Filled").performClick()
        verify(exactly = 1) { model.status(JobStatus.Filled) }
        button("Approval, Any approval").performClick()
        texts("Awaiting approval").onLast().performClick()
        verify(exactly = 1) { model.approval(false) }
        filter.value = JobFilter(approved = false)
        button("Approval, Awaiting approval").performClick()
        text("Any approval").performClick()
        verify(exactly = 1) { model.approval(null) }
        jobs.value = loaded()
        text("No jobs found").assertIsDisplayed()
    }

    @Test fun `a job is changed in a sheet`() {
        show()
        buttons("Edit").onFirst().performClick()
        text("Edit job").assertIsDisplayed()
        texts("3 masons for a villa").onLast().performTextReplacement("4 masons")
        text("Pay (DJF)").performScrollTo().performTextReplacement("9000")
        text("Number of workers").performScrollTo().performTextReplacement("4")
        button("Trade needed, Mason").click()
        text("Plumber").performClick()
        button("Status, Open").click()
        text("Filled").performClick()
        text("Walls of two floors").performScrollTo().performTextReplacement("Walls")
        compose.runOnIdle {
            assertEquals(EditedJob("j1", AdminJobEdit("4 masons", "Walls", 3, 1, "9000", "4", JobStatus.Filled)), editing.state.value.form)
        }
        text("Save changes").click()
        verify(exactly = 1) { model.save() }
    }

    @Test fun `what the server would refuse is said at the field`() {
        show()
        compose.runOnIdle {
            editing.open(EditedJob("j1", AdminJobEdit("ab", "", 1, 1, "", "0", JobStatus.Open)))
            editing.send { error("not to be sent") }
        }
        shown("Too short", "This field is required", "Value too small")
        text("Job title").performTextReplacement("Masons")
        gone("Too short")
    }

    @Test fun `the list is exported once at a time`() {
        show()
        text("Export CSV").performClick()
        verify(exactly = 1) { model.export(AppLanguage.EN) }
        exporting.value = true
        text("Export CSV").assertIsNotEnabled()
    }
}
