package com.xirfadnet.app.ui.tenders

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.input.ImeAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.xirfadnet.app.core.load.Loaded
import com.xirfadnet.app.core.load.Pages
import com.xirfadnet.app.core.result.ErrorKind
import com.xirfadnet.app.core.result.toError
import com.xirfadnet.app.core.ui.Toasts
import com.xirfadnet.app.data.market.TenderFilter
import com.xirfadnet.app.data.model.BidTender
import com.xirfadnet.app.data.model.ManagedBid
import com.xirfadnet.app.data.model.ManagedTender
import com.xirfadnet.app.data.model.MyBid
import com.xirfadnet.app.data.model.MyTender
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.data.model.SavedTender
import com.xirfadnet.app.data.model.TenderBid
import com.xirfadnet.app.data.model.TenderDetail
import com.xirfadnet.app.data.model.TenderStatus
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.testing.FakeAuthRepository
import com.xirfadnet.app.testing.keyOfLastField
import com.xirfadnet.app.ui.navigation.LoginRoute
import com.xirfadnet.app.ui.navigation.MyTendersRoute
import com.xirfadnet.app.ui.navigation.Navigator
import com.xirfadnet.app.ui.navigation.TenderDetailRoute
import com.xirfadnet.app.ui.navigation.TenderManageRoute
import com.xirfadnet.app.ui.navigation.TendersRoute
import com.xirfadnet.app.ui.navigation.WorkerDetailRoute
import com.xirfadnet.app.ui.theme.XirfadNetTheme
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** What the pages of the tenders show, and where they lead. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en-w412dp-h1600dp")
class TenderScreensTest {
    @get:Rule val compose = createComposeRule()

    private val nav = mockk<Navigator>(relaxed = true)
    private val auth = FakeAuthRepository()
    private val names = MutableStateFlow(ReferenceData())
    private val offline = ErrorKind.Network.toError()
    private val gone = ErrorKind.NotFound.toError()
    private val tender = TenderDetail(
        id = "t1", title = "Roof repair", description = "Replace twenty metres of roof sheets", tradeId = 1, locationId = 1, budgetMin = null,
        budgetMax = null, deadline = null, contactName = "Hodan", contactPhone = "+253 77 11 22 33", contactWhatsapp = null, contactEmail = null,
        status = TenderStatus.Open, isApproved = true, createdBy = "u9", createdAt = "2026-12-20T08:00:00Z",
    )
    private val quote = TenderBid("b1", "t1", "w1", amount = 5000, durationDays = 3, message = "", createdAt = "2026-12-21T08:00:00Z")

    private fun show(page: @Composable () -> Unit) = compose.setContent { XirfadNetTheme { page() } }

    // One tender

    private val detail = MutableStateFlow(Loaded(tender, loading = false))
    private val bidder = MutableStateFlow(Loaded(Bidder(allowed = true), loading = false))
    private val draft = MutableStateFlow(QuoteDraft())
    private val step = MutableStateFlow<QuoteStep?>(null)
    private val detailModel = mockk<TenderDetailViewModel>(relaxed = true) {
        every { id } returns "t1"
        every { shareUrl } returns "https://example.com/tenders/t1"
        every { auth } returns this@TenderScreensTest.auth.state
        every { reference } returns names
        every { tender } returns detail
        every { count } returns MutableStateFlow(Loaded(4, loading = false))
        every { bidder } returns this@TenderScreensTest.bidder
        every { draft } returns this@TenderScreensTest.draft
        every { step } returns this@TenderScreensTest.step
        every { messages } returns Toasts()
    }

    @Test fun `a visitor is told to log in and comes back to the tender after that`() {
        detail.value = Loaded(tender.withoutContact(), loading = false)
        show { TenderDetailScreen(nav, detailModel) }
        compose.onNodeWithText("Log in as a worker or company to see the phone number and send a quote.").assertIsDisplayed()
        compose.onNodeWithContentDescription("Call", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Total price (DJF)").assertDoesNotExist()
        compose.onNodeWithText("Log in").performClick()
        verify(exactly = 1) { nav.open(LoginRoute(next = "/tenders/t1")) }
    }

    @Test fun `a worker sees how to reach the poster and what can be quoted`() {
        auth.user("w1")
        show { TenderDetailScreen(nav, detailModel) }
        compose.onNodeWithContentDescription("Call +253 77 11 22 33").assertIsDisplayed()
        compose.onNodeWithText("4 quotes").assertIsDisplayed()
        compose.onNodeWithText("Withdraw my quote").assertDoesNotExist()
        compose.onAllNodesWithText("Send a quote").onLast().performClick()
        verify(exactly = 1) { detailModel.send() }
    }

    @Test fun `a quote that was sent can be changed and withdrawn`() {
        auth.user("w1")
        bidder.value = Loaded(Bidder(allowed = true, quote), loading = false)
        show { TenderDetailScreen(nav, detailModel) }
        compose.onNodeWithText("Sent on 21 Dec 2026 · 5,000 DJF").assertIsDisplayed()
        compose.onNodeWithText("5000").assertIsDisplayed()
        compose.onNodeWithText("Update my quote").assertIsEnabled()
        compose.onNodeWithText("Withdraw my quote").performClick()
        verify(exactly = 1) { detailModel.withdraw() }
        step.value = QuoteStep.Withdraw
        compose.onNodeWithText("Update my quote").assertIsNotEnabled()
    }

    @Test fun `who may not send a quote is told why instead of getting a form`() {
        auth.user("e1", Role.Employer)
        bidder.value = Loaded(Bidder(allowed = false), loading = false)
        show { TenderDetailScreen(nav, detailModel) }
        compose.onNodeWithText("Only workers and companies can send quotes.").assertIsDisplayed()
        detail.value = Loaded(tender.copy(status = TenderStatus.Closed), loading = false)
        compose.onNodeWithText("This call for tenders is no longer accepting quotes.").assertIsDisplayed()
        detail.value = Loaded(tender.copy(status = TenderStatus.Closed, createdBy = "e1"), loading = false)
        compose.onNodeWithText("Manage my calls for tenders").performClick()
        verify(exactly = 1) { nav.open(MyTendersRoute) }
        compose.onNodeWithText("Report").assertDoesNotExist()
    }

    @Test fun `a lost connection does not take away a tender that is there, and says so when there is none`() {
        auth.user("w1")
        detail.value = Loaded(tender, loading = false, offline)
        show { TenderDetailScreen(nav, detailModel) }
        compose.onNodeWithText("Roof repair").assertIsDisplayed()
        compose.onNodeWithText("Try again").performClick()
        verify(exactly = 1) { detailModel.refresh() }
        detail.value = Loaded(null, loading = false, gone)
        compose.onNodeWithText("This call for tenders does not exist or is no longer available").assertIsDisplayed()
        compose.onNodeWithText("Back to calls for tenders").performClick()
        verify(exactly = 1) { nav.openTab(TendersRoute, any()) }
    }

    // Posting

    private val new = MutableStateFlow(TenderNewState())
    private val newModel = mockk<TenderNewViewModel>(relaxed = true) {
        every { state } returns new
        every { auth } returns this@TenderScreensTest.auth.state
        every { reference } returns names
        every { messages } returns Toasts()
        every { manageLink("key") } returns "https://example.com/tenders/manage/key"
        every { publish() } answers { new.update { it.copy(tried = true) } }
    }

    @Test
    @Config(qualifiers = "en-w412dp-h600dp")
    fun `after a refused form the first wrong field is on the screen`() {
        show { TenderNewScreen(nav, newModel) }
        compose.onNodeWithText("Publish my call for tenders").performScrollTo().performClick()
        compose.onNodeWithText("Project title", substring = true).assertIsDisplayed()
        compose.onAllNodesWithText("This field is required").onFirst().assertIsDisplayed()
    }

    @Test fun `the keyboard goes away after the last field`() {
        show { TenderNewScreen(nav, newModel) }
        assertEquals(ImeAction.Done, compose.keyOfLastField())
    }

    @Test fun `only people without an account read that they need none`() {
        show { TenderNewScreen(nav, newModel) }
        compose.onNodeWithText("No account needed.", substring = true).assertIsDisplayed()
        auth.user("e1", Role.Employer)
        compose.onNodeWithText("No account needed.", substring = true).assertDoesNotExist()
    }

    @Test fun `the private link is shown in full and opens the page of the quotes`() {
        new.value = TenderNewState(posted = PostedTender("t1", "key", approved = false))
        show { TenderNewScreen(nav, newModel) }
        compose.onNodeWithTag("manage-link").assertTextEquals("https://example.com/tenders/manage/key")
        compose.onNodeWithText("Our team will check it shortly", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Open my quotes page").performClick()
        verify(exactly = 1) { nav.replace(TenderManageRoute("key")) }
    }

    // The private page

    private val bids = listOf(
        bid("b1", "Fatouma", amount = 9000, at = "2026-12-22T08:00:00Z"),
        bid("b2", "Mahdi", amount = 4000, at = "2026-12-21T08:00:00Z"),
    )
    private val managed = MutableStateFlow(Loaded(ManagedTender(tender, bids), loading = false))
    private val deleted = MutableStateFlow(false)
    private val manageModel = mockk<TenderManageViewModel>(relaxed = true) {
        every { tender } returns managed
        every { reference } returns names
        every { messages } returns Toasts()
        every { deleting } returns MutableStateFlow(false)
        every { deleted } returns this@TenderScreensTest.deleted
    }

    private fun bid(id: String, name: String, amount: Long, at: String) = ManagedBid(
        id, amount, durationDays = null, message = "", createdAt = at, bidderId = "w$id", fullName = name, avatarUrl = null, phone = null, whatsapp = null,
        role = Role.Worker, companyName = null, mainTradeId = null, avgRating = null, reviewCount = null, isVerified = false,
    )

    private fun top(name: String) = compose.onNodeWithText(name).getUnclippedBoundsInRoot().top

    @Test fun `quotes are sorted by date or by price and lead to the worker`() {
        show { TenderManageScreen(nav, manageModel) }
        assertTrue("the newest first", top("Fatouma") < top("Mahdi"))
        compose.onNodeWithText("Lowest price").performClick()
        assertTrue("the cheapest first", top("Mahdi") < top("Fatouma"))
        compose.onNodeWithText("Mahdi").performClick()
        verify(exactly = 1) { nav.open(WorkerDetailRoute("wb2")) }
    }

    @Test fun `a tender is only deleted after a question, and then the page is left`() {
        show { TenderManageScreen(nav, manageModel) }
        compose.onNodeWithText("Delete").performClick()
        verify(exactly = 0) { manageModel.delete() }
        compose.onNodeWithText("It will be removed with all its quotes. This cannot be undone.").assertIsDisplayed()
        compose.onAllNodesWithText("Delete").onLast().performClick()
        verify(exactly = 1) { manageModel.delete() }
        verify(exactly = 0) { nav.openTab(any(), any()) }
        deleted.value = true
        compose.waitForIdle()
        verify(exactly = 1) { nav.openTab(TendersRoute, any()) }
    }

    @Test fun `what can be done depends on the state of the tender`() {
        show { TenderManageScreen(nav, manageModel) }
        compose.onNodeWithText("Reopen").assertDoesNotExist()
        compose.onNodeWithText("Mark as awarded").performClick()
        verify(exactly = 1) { manageModel.setStatus(TenderStatus.Awarded) }
        managed.value = Loaded(ManagedTender(tender.copy(status = TenderStatus.Awarded, isApproved = false), emptyList()), loading = false)
        compose.onNodeWithText("Mark as awarded").assertDoesNotExist()
        compose.onNodeWithText("View public page").assertDoesNotExist()
        compose.onNodeWithText("No quotes yet").assertIsDisplayed()
        compose.onNodeWithText("Reopen").performClick()
        verify(exactly = 1) { manageModel.setStatus(TenderStatus.Open) }
    }

    @Test fun `a link that leads nowhere is something else than no connection`() {
        managed.value = Loaded(null, loading = false, gone)
        show { TenderManageScreen(nav, manageModel) }
        compose.onNodeWithText("This management link is invalid or the call for tenders was deleted").assertIsDisplayed()
        managed.value = Loaded(null, loading = false, offline)
        compose.onNodeWithText("This management link is invalid or the call for tenders was deleted").assertDoesNotExist()
        compose.onNodeWithText("Try again").performClick()
        verify(exactly = 1) { manageModel.refresh() }
    }

    // One's own tenders and quotes

    private val saved = List(5) { SavedTender("s$it", "saved$it", "Saved $it", "2026-12-20T08:00:00Z") }
    private val mine =
        MyTender("t1", "Roof repair", TenderStatus.Open, isApproved = false, createdAt = "2026-12-20T08:00:00Z", manageToken = "key", bidCount = 2)
    private val quotes = MutableStateFlow<Loaded<List<MyBid>>?>(null)
    private val mineModel = mockk<MyTendersViewModel>(relaxed = true) {
        every { tenders } returns MutableStateFlow(Loaded(MyTendersList(listOf(mine), saved.take(1)), loading = false))
        every { quotes } returns this@TenderScreensTest.quotes
        every { messages } returns Toasts()
    }

    @Test fun `own tenders and links kept on the phone lead to their private pages`() {
        show { MyTendersScreen(nav, mineModel) }
        compose.onNodeWithText("2 quotes", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Quotes I sent").assertDoesNotExist()
        compose.onAllNodesWithText("Manage").onFirst().performClick()
        compose.onAllNodesWithText("Manage").onLast().performClick()
        verify(exactly = 1) { nav.open(TenderManageRoute("key")) }
        verify(exactly = 1) { nav.open(TenderManageRoute("saved0")) }
    }

    @Test fun `sent quotes are listed, also when the tender is gone`() {
        val left = MyBid("b1", 5000, "2026-12-21T08:00:00Z", BidTender("t7", "Painting", TenderStatus.Open))
        quotes.value = Loaded(listOf(left, MyBid("b2", 700, "2026-12-21T08:00:00Z", null)), loading = false)
        show { MyTendersScreen(nav, mineModel) }
        compose.onNodeWithText("This call for tenders has been removed.").assertIsDisplayed()
        compose.onNodeWithText("Painting").performClick()
        verify(exactly = 1) { nav.open(TenderDetailRoute("t7")) }
        quotes.value = Loaded(emptyList(), loading = false)
        compose.onNodeWithText("You have not sent any quote yet").assertIsDisplayed()
    }

    @Test fun `people without an account find their private links above the list`() {
        val model = mockk<TendersViewModel>(relaxed = true) {
            every { tenders } returns MutableStateFlow(Pages(emptyList(), loading = false, end = true))
            every { filter } returns MutableStateFlow(TenderFilter())
            every { reference } returns names
            every { saved } returns MutableStateFlow(this@TenderScreensTest.saved)
        }
        show { TendersScreen(nav, model) }
        compose.onNodeWithText("Saved 2").assertIsDisplayed()
        compose.onNodeWithText("Saved 4").assertDoesNotExist()
        compose.onNodeWithText("View all").performClick()
        compose.onNodeWithText("Saved 4").assertIsDisplayed()
        compose.onAllNodesWithText("Manage").onLast().performClick()
        verify(exactly = 1) { nav.open(TenderManageRoute("saved4")) }
    }
}
