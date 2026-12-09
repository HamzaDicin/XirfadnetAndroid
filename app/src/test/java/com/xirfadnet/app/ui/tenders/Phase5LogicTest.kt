package com.xirfadnet.app.ui.tenders

import com.xirfadnet.app.R
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.model.EmployerType
import com.xirfadnet.app.data.model.ManagedBid
import com.xirfadnet.app.data.model.MyTender
import com.xirfadnet.app.data.model.Profile
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.data.model.SavedTender
import com.xirfadnet.app.data.model.TenderBid
import com.xirfadnet.app.data.tenders.SavedTendersStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase5LogicTest {
    private val valid = TenderForm(
        title = "Roof repair",
        description = "Replace twenty metres of roof sheets",
        locationId = 1,
        contactName = "Ali",
        contactPhone = "+253 77 12 34 56",
    )

    @Test fun `a complete form is valid and trims its values`() {
        assertTrue(valid.validate().isEmpty())
        val input = valid.copy(title = "  Roof repair  ", contactEmail = " ").toInput()
        assertEquals("Roof repair", input.title)
        assertNull(input.contactEmail)
        assertNull(input.budgetMin)
    }

    @Test fun `required fields and lengths follow TenderNew`() {
        val e = TenderForm(title = "Roof", description = "short").validate()
        assertEquals(R.string.validation_tooShort, e["title"])
        assertEquals(R.string.validation_tooShort, e["description"])
        assertEquals(R.string.validation_required, e["location"])
        assertEquals(R.string.validation_required, e["name"])
        assertEquals(R.string.validation_required, e["phone"])
        assertFalse(e.containsKey("email"))
        assertFalse(e.containsKey("whatsapp"))
    }

    @Test fun `the minimum budget cannot exceed the maximum`() {
        assertEquals(R.string.validation_budgetOrder, valid.copy(budgetMin = "5000", budgetMax = "1000").validate()["budgetMax"])
        assertTrue(valid.copy(budgetMin = "1000", budgetMax = "1000").validate().isEmpty())
        assertTrue(valid.copy(budgetMin = "1000").validate().isEmpty())
        assertEquals(R.string.validation_tooBig, valid.copy(budgetMax = "2000000000").validate()["budgetMax"])
    }

    @Test fun `optional e-mail and WhatsApp are checked only when filled`() {
        assertEquals(R.string.validation_email, valid.copy(contactEmail = "nope").validate()["email"])
        assertEquals(R.string.validation_phone, valid.copy(contactWhatsapp = "12").validate()["whatsapp"])
    }

    @Test fun `phone accounts never pre-fill their internal login address`() {
        val profile = Profile(id = "u1", role = Role.Worker, fullName = "Omar", phone = "77123456", locationId = 4)
        val phone = TenderForm.of(AuthState.SignedIn("u1", "+25377123456", isPhoneAccount = true, profile = profile, isAdmin = false))
        assertEquals("", phone.contactEmail)
        assertEquals("Omar", phone.contactName)
        assertEquals(4, phone.locationId)
        val mail = TenderForm.of(AuthState.SignedIn("u1", "a@b.dj", isPhoneAccount = false, profile = profile, isAdmin = false))
        assertEquals("a@b.dj", mail.contactEmail)
    }

    @Test fun `saved links keep the newest first, without duplicates, at most 20`() {
        fun saved(i: Int) = SavedTender("t$i", "k$i", "T$i", "2026-12-09")
        var list = (1..20).map(::saved)
        list = SavedTendersStore.add(list, saved(21))
        assertEquals(20, list.size)
        assertEquals("t21", list.first().id)
        assertFalse(list.any { it.id == "t20" })
        list = SavedTendersStore.add(list, saved(5))
        assertEquals("t5", list.first().id)
        assertEquals(1, list.count { it.id == "t5" })
    }

    @Test fun `my tenders hide device links already listed`() {
        val own = listOf(MyTender("t1", manageToken = "k1"))
        val list = MyTendersList.of(own, listOf(SavedTender("t1", "k1", "A", ""), SavedTender("t2", "k2", "B", "")))
        assertEquals(listOf("t2"), list.saved.map { it.id })
    }

    @Test fun `quotes sort by date or by amount`() {
        val a = ManagedBid("a", amount = 300, createdAt = "2026-12-01", bidderId = "w1")
        val b = ManagedBid("b", amount = 100, createdAt = "2026-12-05", bidderId = "w2")
        assertEquals(listOf("b", "a"), sortQuotes(listOf(a, b), QuoteSort.Newest).map { it.id })
        assertEquals(listOf("b", "a"), sortQuotes(listOf(b, a), QuoteSort.Cheapest).map { it.id })
        assertEquals(listOf("a", "b"), sortQuotes(listOf(a, b.copy(amount = 900)), QuoteSort.Cheapest).map { it.id })
    }

    @Test fun `only workers and companies that are not suspended can quote`() {
        assertTrue(canBid(Role.Worker, false, null))
        assertTrue(canBid(Role.Employer, false, EmployerType.Company))
        assertFalse(canBid(Role.Employer, false, EmployerType.Individual))
        assertFalse(canBid(Role.Worker, true, null))
        assertFalse(canBid(null, false, null))
    }

    @Test fun `a quote needs an amount and at least one day`() {
        assertNull(QuoteForm(amount = "").toInput())
        val q = QuoteForm(amount = "5000", days = "0", message = " ok ").toInput()!!
        assertEquals(5000L, q.amount)
        assertEquals(1, q.durationDays)
        assertEquals("ok", q.message)
        assertNull(QuoteForm(amount = "1").toInput()!!.durationDays)
        val existing = QuoteForm.of(TenderBid("b1", "t1", "w1", amount = 700, durationDays = 2, message = "m"))
        assertEquals(QuoteForm("700", "2", "m"), existing)
    }

    @Test fun `the management link matches the website`() {
        assertEquals("https://xirfadnet.com/tenders/manage/abc", manageUrl("https://xirfadnet.com", "abc"))
    }
}
