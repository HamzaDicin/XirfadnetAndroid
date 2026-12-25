package com.xirfadnet.app.ui.admin

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.core.ui.Toasts
import com.xirfadnet.app.data.model.AdminTender
import com.xirfadnet.app.data.model.BidCount
import com.xirfadnet.app.data.model.TenderStatus
import com.xirfadnet.app.data.model.TenderTab
import com.xirfadnet.app.testing.AdminScreenTest
import com.xirfadnet.app.ui.navigation.TenderDetailRoute
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Test

/** All calls for tenders. */
class AdminTendersScreenTest : AdminScreenTest() {
    private val waiting = AdminTender(
        "t1", "Roof of a school", "Metal roof, 200 m²", locationId = 1, budgetMin = 500_000, budgetMax = 900_000, contactName = "Hodan Ali",
        contactPhone = "+253 77 12 34 56", contactEmail = "hodan@example.com", isApproved = false, createdAt = "2026-12-20T08:05:00Z",
    )
    private val awarded = AdminTender(
        "t2", "Paint a house", "Two floors", tradeId = 1, locationId = 2, contactName = "Omar", contactPhone = "77000000", status = TenderStatus.Awarded,
        createdBy = "e1", createdAt = "2026-12-19T08:00:00Z", bids = listOf(BidCount(4)),
    )
    private val tenders = MutableStateFlow(loaded(waiting, awarded))
    private val tab = MutableStateFlow(TenderTab.Pending)
    private val model = mockk<AdminTendersViewModel>(relaxed = true) {
        every { tenders } returns this@AdminTendersScreenTest.tenders
        every { tab } returns this@AdminTendersScreenTest.tab
        every { busy } returns working
        every { reference } returns names
        every { messages } returns Toasts()
        every { csv } returns this@AdminTendersScreenTest.csv
    }

    private fun show() = open { AdminTendersScreen(nav, model) }

    @Test fun `a call says what is wanted and who can be asked`() {
        show()
        shown("Roof of a school", "Metal roof, 200 m²", "Hodan Ali", "+253 77 12 34 56", "hodan@example.com", "Posted without an account")
        text("Several trades / any · Balbala · 500,000", part = true).assertIsDisplayed()
        text("0 quotes · 20 Dec 2026", part = true).assertIsDisplayed()
        text("Mason · Tadjourah", part = true).assertIsDisplayed()
        text("4 quotes · 19 Dec 2026", part = true).assertIsDisplayed()
        shown("Open", "Awarded", "Paint a house")
        assertEquals("the tab and the first call", 2, count("Awaiting approval"))
        tenders.value = loaded(awarded)
        compose.waitForIdle()
        gone("Posted without an account")
    }

    @Test fun `the buttons are those of what can still be done`() {
        show()
        assertEquals(listOf(1, 1, 1, 1, 2), listOf("Approve", "Unpublish", "Close", "View", "Delete").map(::count))
        text("Approve").performClick()
        verify(exactly = 1) { model.setApproved(waiting, true) }
        text("Unpublish").performClick()
        verify(exactly = 1) { model.setApproved(awarded, false) }
        text("Close").performClick()
        verify(exactly = 1) { model.close(waiting) }
        button("View").performClick()
        verify(exactly = 1) { nav.open(TenderDetailRoute("t2")) }
    }

    @Test fun `while something is done with a call, only its buttons wait`() {
        working.value = setOf("t1")
        show()
        text("Approve").assertIsNotEnabled()
        text("Close").assertIsNotEnabled()
        buttons("Delete").onFirst().assertIsNotEnabled()
        buttons("Delete").onLast().assertIsEnabled()
        text("Unpublish").assertIsEnabled()
    }

    @Test fun `deleting asks first`() {
        show()
        buttons("Delete").onLast().performClick()
        text("Delete this call for tenders?").assertIsDisplayed()
        verify(exactly = 0) { model.delete(any()) }
        text("Delete").performClick()
        verify(exactly = 1) { model.delete(awarded) }
        gone("Delete this call for tenders?")
    }

    @Test fun `there are tabs, a file and an empty list`() {
        tenders.value = loaded()
        show()
        text("No calls for tenders yet").assertIsDisplayed()
        text("Approved").performClick()
        verify(exactly = 1) { model.select(TenderTab.Approved) }
        text("All").performClick()
        verify(exactly = 1) { model.select(TenderTab.All) }
        text("Export CSV").performClick()
        verify(exactly = 1) { model.export(AppLanguage.EN) }
    }
}
