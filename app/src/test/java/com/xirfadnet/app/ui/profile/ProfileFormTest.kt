package com.xirfadnet.app.ui.profile

import com.xirfadnet.app.R
import com.xirfadnet.app.data.model.Availability
import com.xirfadnet.app.data.model.EmployerType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileFormTest {
    private val validWorker = ProfileForm(fullName = "Ahmed Ali", phone = "+253 77 12 34 56", mainTradeId = 2, years = "4")

    @Test fun `a complete worker form is valid`() {
        assertTrue(validWorker.validateWorker().isEmpty())
    }

    @Test fun `worker rules match the website`() {
        val e = validWorker.copy(
            fullName = "A",
            whatsapp = "12",
            mainTradeId = null,
            years = "61",
            certificates = listOf(CertificateDraft(title = "X", year = "1900"), CertificateDraft(title = "CAP Maçon", year = "2020")),
        ).validateWorker()
        assertEquals(R.string.validation_required, e["mainTrade"])
        assertTrue("fullName" in e && "whatsapp" in e && "years" in e)
        assertTrue("cert.0.title" in e && "cert.0.year" in e)
        assertNull(e["cert.1.title"])
        assertNull(e["cert.1.year"])
    }

    @Test fun `worker input trims and drops the main trade from the others`() {
        val input = validWorker.copy(
            fullName = "  Ahmed Ali ",
            whatsapp = " ",
            secondary = listOf(2, 5),
            dailyRate = "3000",
            certificates = listOf(CertificateDraft(" CAP ", " ", "2019")),
        ).toWorkerInput()
        assertEquals("Ahmed Ali", input.personal.fullName)
        assertNull(input.personal.whatsapp)
        assertEquals(listOf(5), input.secondaryTradeIds)
        assertEquals(3000L, input.dailyRate)
        assertEquals("CAP", input.certificates.single().title)
        assertNull(input.certificates.single().issuer)
        assertEquals(2019, input.certificates.single().year)
    }

    @Test fun `what was not changed follows the profile, what was changed stays`() {
        val before = validWorker.copy(secondary = listOf(3), certificates = listOf(CertificateDraft("CAP")))
        val now = ProfileForm(
            "Ahmed Omar", "+253 77 65 43 21", "+253 77 00 00 00", locationId = 4, mainTradeId = 5, secondary = listOf(3, 7), years = "6", dailyRate = "8000",
            availability = Availability.Busy, bio = "Roofs", certificates = emptyList(), employerType = EmployerType.Company, companyName = "ACME",
            description = "Roads",
        )
        assertEquals("nothing was changed", now, before.rebased(before, now))
        val other = ProfileForm(
            "Ali", "21350000", "77111111", 9, 8, listOf(1), "1", "1", Availability.Busy, "b", listOf(CertificateDraft("BEP")), EmployerType.Company, "c", "d",
        )
        assertEquals("everything was changed", other, other.rebased(before, now.copy(availability = Availability.Available)))
        assertEquals(now.copy(bio = "Walls"), before.copy(bio = "Walls").rebased(before, now))
    }

    @Test fun `company name is required only for companies`() {
        val base = ProfileForm(fullName = "Ali Omar", phone = "77123456")
        assertTrue(base.validateEmployer().isEmpty())
        val company = base.copy(employerType = EmployerType.Company)
        assertTrue("companyName" in company.validateEmployer())
        assertNull(base.copy(companyName = "Ignored").toEmployerInput().companyName)
        assertEquals("ACME", company.copy(companyName = " ACME ").toEmployerInput().companyName)
    }
}
