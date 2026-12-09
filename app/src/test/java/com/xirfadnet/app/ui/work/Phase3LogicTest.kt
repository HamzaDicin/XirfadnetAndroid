package com.xirfadnet.app.ui.work

import com.xirfadnet.app.R
import com.xirfadnet.app.core.validation.Validators
import com.xirfadnet.app.data.model.DurationUnit
import com.xirfadnet.app.data.model.Job
import com.xirfadnet.app.data.model.JobStatus
import com.xirfadnet.app.data.model.PayType
import com.xirfadnet.app.data.model.Profile
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.data.model.WorkerProfile
import com.xirfadnet.app.ui.dashboard.profileChecks
import com.xirfadnet.app.ui.dashboard.profileStrength
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Job form rules (JobForm.tsx) and the profile-strength checklist (Dashboard.tsx). */
class Phase3LogicTest {
    private val valid = JobForm(
        title = "  Build a wall ",
        tradeId = 3,
        description = "A long enough description",
        locationId = 2,
        workersNeeded = "2",
        startDate = "2026-12-20",
        durationValue = "",
        payType = PayType.Fixed,
        payAmount = "50000",
    )

    @Test fun `an empty form lists every required field`() {
        val errors = JobForm(workersNeeded = "", payAmount = "").validate()
        assertEquals(setOf("title", "trade", "description", "location", "workers", "pay"), errors.keys)
        assertEquals(R.string.validation_required, errors["trade"])
        assertEquals(R.string.validation_required, errors["pay"])
    }

    @Test fun `a valid form has no errors and trims what it writes`() {
        assertTrue(valid.validate().isEmpty())
        val input = valid.toInput()
        assertEquals("Build a wall", input.title)
        assertEquals(2, input.workersNeeded)
        assertNull(input.durationValue)
        assertEquals(50_000L, input.payAmount)
        assertEquals("2026-12-20", input.startDate)
    }

    @Test fun `numbers out of range are refused`() {
        val errors = valid.copy(workersNeeded = "0", durationValue = "5000", payAmount = "12a").validate()
        assertEquals(R.string.validation_tooSmall, errors["workers"])
        assertEquals(R.string.validation_tooBig, errors["duration"])
        assertEquals(R.string.validation_invalid, errors["pay"])
    }

    @Test fun `editing a job fills the form from the row`() {
        val job = Job(
            id = "j1", employerId = "e1", title = "Plumber", tradeId = 4, description = "Fix the pipes now", locationId = 1,
            workersNeeded = 3, startDate = "2026-12-24T00:00:00+00:00", durationValue = 2, durationUnit = DurationUnit.Weeks,
            payType = PayType.Daily, payAmount = 3000, status = JobStatus.Filled,
        )
        val form = JobForm.of(job)
        assertEquals("2026-12-24", form.startDate)
        assertEquals("3", form.workersNeeded)
        assertEquals("2", form.durationValue)
        assertEquals(JobStatus.Filled, form.status)
        assertTrue(form.validate().isEmpty())
    }

    @Test fun `requiredInt needs a value, optionalInt does not`() {
        assertEquals(R.string.validation_required, Validators.requiredInt(" ", 1, 5))
        assertNull(Validators.requiredInt("5", 1, 5))
        assertNull(Validators.optionalInt("", 1, 5))
    }

    @Test fun `profile strength counts the six checks of the website`() {
        val profile = Profile(id = "u1", role = Role.Worker, avatarUrl = "https://x/a.webp", locationId = 1)
        val worker = WorkerProfile(id = "u1", mainTradeId = 2, bio = "short bio")
        val checks = profileChecks(profile, worker)
        assertEquals(6, checks.size)
        assertEquals(3, checks.count { it.done })
        assertEquals(50, profileStrength(checks))
        val full = profileChecks(profile, worker.copy(bio = "x".repeat(21), portfolioPhotos = listOf("p"), isVerified = true))
        assertEquals(100, profileStrength(full))
        assertEquals(0, profileStrength(profileChecks(null, null)))
    }

    @Test fun `a bio of exactly twenty characters does not count yet`() {
        val checks = profileChecks(null, WorkerProfile(id = "u1", bio = "x".repeat(20)))
        assertTrue(checks.none { it.done })
    }
}
