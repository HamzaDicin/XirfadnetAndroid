package com.xirfadnet.app.ui.admin

import com.xirfadnet.app.R
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.data.model.AdminJobEdit
import com.xirfadnet.app.data.model.AdminStats
import com.xirfadnet.app.data.model.EmployerSummary
import com.xirfadnet.app.data.model.JobEmployer
import com.xirfadnet.app.data.model.JobStatus
import com.xirfadnet.app.data.model.NamedEdit
import com.xirfadnet.app.data.model.PairStat
import com.xirfadnet.app.data.model.pairStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class Phase6LogicTest {
    @Test fun `chart pairs follow the first series, drop empty rows and keep ten`() {
        val first = (1..12).map { it to it.toLong() } + (99 to 0L)
        val rows = pairStats(first, listOf(2 to 5L, 99 to 0L))
        assertEquals(10, rows.size)
        assertEquals(PairStat(2, 2, 5), rows[1])
        assertTrue(rows.none { it.id == 99 })
    }

    @Test fun `csv quotes commas, quotes, semicolons and new lines and starts with a BOM`() {
        assertEquals("plain", Csv.escape("plain"))
        assertEquals("\"a,b\"", Csv.escape("a,b"))
        assertEquals("\"say \"\"hi\"\"\"", Csv.escape("say \"hi\""))
        assertEquals("\"x;y\"", Csv.escape("x;y"))
        assertEquals("", Csv.escape(null))
        val csv = Csv.build(listOf("Name", "Note"), listOf(listOf("Ali", "line1\nline2")))
        assertTrue(csv.startsWith("﻿Name,Note\n"))
        assertTrue(csv.endsWith("Ali,\"line1\nline2\""))
        assertEquals("xirfadnet-users-2026-12-09.csv", Csv.fileName("users", LocalDate.of(2026, 12, 9)))
    }

    @Test fun `create worker checks name, phone and password in order`() {
        assertEquals(UiText.Res(R.string.validation_required), CreateWorkerRules.error(" A ", "77123456", "password1"))
        assertEquals(UiText.Res(R.string.validation_phone), CreateWorkerRules.error("Ali", "12", "password1"))
        assertEquals(UiText.Res(R.string.validation_passwordMin), CreateWorkerRules.error("Ali", "77 12 34 56", "short"))
        assertNull(CreateWorkerRules.error("Ali", "77 12 34 56", "password1"))
    }

    @Test fun `a rejection reason needs 3 to 300 characters`() {
        assertFalse(RejectRules.valid("  ab "))
        assertTrue(RejectRules.valid("Blurry"))
        assertFalse(RejectRules.valid("x".repeat(301)))
    }

    @Test fun `trade and location names are required in French, English and Arabic`() {
        assertFalse(NamedRules.valid(NamedEdit(nameFr = "Plomberie", nameEn = "Plumbing")))
        assertTrue(NamedRules.valid(NamedEdit(nameFr = "Plomberie", nameEn = "Plumbing", nameAr = "سباكة")))
        val fresh = NamedRules.new(14)
        assertEquals("15", fresh.sortOrder)
        assertTrue(fresh.isActive)
        assertEquals("hammer", fresh.icon)
        assertEquals("djibouti_ville", fresh.region)
    }

    @Test fun `menu badges come from admin_stats and pending_tender_count`() {
        val b = AdminBadges.of(AdminStats(pendingVerifications = 2, pendingJobs = 3, openReports = 1, unreadContact = 4), 5)
        assertEquals(AdminBadges(2, 3, 5, 1, 4), b)
        assertEquals(AdminBadges(), AdminBadges.of(null, null))
    }

    @Test fun `admin job title needs three characters`() {
        fun titled(title: String) = AdminJobEdit(title, "", 1, 2, "5000", "1", JobStatus.Open)
        assertTrue("title" in titled(" ab ").errors())
        assertFalse("title" in titled("abc").errors())
    }

    @Test fun `employer name is the company name when there is one`() {
        assertEquals("Ali", JobEmployer("e1", "Ali").adminName())
        assertEquals("BTP SA", JobEmployer("e1", "Ali", employerProfile = EmployerSummary(companyName = "BTP SA")).adminName())
        assertEquals("", (null as JobEmployer?).adminName())
    }

    @Test fun `regions keep the website's order and labels`() {
        assertEquals(7, AdminLabels.REGIONS.size)
        assertEquals("djibouti_ville", AdminLabels.REGIONS.first())
        assertEquals(R.string.regions_obock, AdminLabels.region("obock"))
    }
}
