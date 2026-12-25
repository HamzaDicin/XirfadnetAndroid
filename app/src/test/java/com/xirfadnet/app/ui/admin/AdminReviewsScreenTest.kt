package com.xirfadnet.app.ui.admin

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.xirfadnet.app.core.phone.PhoneAccount
import com.xirfadnet.app.core.ui.Toasts
import com.xirfadnet.app.data.model.AdminReview
import com.xirfadnet.app.data.model.ContactMessage
import com.xirfadnet.app.data.model.ReporterName
import com.xirfadnet.app.data.model.ReviewJob
import com.xirfadnet.app.data.model.ReviewTab
import com.xirfadnet.app.data.model.ReviewWorker
import com.xirfadnet.app.testing.AdminScreenTest
import com.xirfadnet.app.ui.navigation.WorkerDetailRoute
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.Shadows

/** What employers wrote about workers. */
class AdminReviewsScreenTest : AdminScreenTest() {
    private val low = AdminReview(
        "v1", 2, "Came two hours late", createdAt = "2026-12-20T08:00:00Z", worker = ReviewWorker("w1", "Ali Hassan"),
        employer = ReporterName("Omar Farah"), job = ReviewJob("3 masons for a villa"),
    )
    private val hidden = AdminReview("v2", 5, isHidden = true, createdAt = "2026-12-19T08:00:00Z")
    private val reviews = MutableStateFlow(loaded(low, hidden))
    private val model = mockk<AdminReviewsViewModel>(relaxed = true) {
        every { reviews } returns this@AdminReviewsScreenTest.reviews
        every { tab } returns MutableStateFlow(ReviewTab.All)
        every { busy } returns working
        every { messages } returns Toasts()
    }

    private fun show() = open { AdminReviewsScreen(nav, model) }

    @Test fun `a review says who thinks what of whom`() {
        show()
        button("Rated 2.0 out of 5").assertIsDisplayed()
        shown("Omar Farah reviewed", "3 masons for a villa · 20 Dec 2026", "Came two hours late")
        assertEquals("the tab and the second review", 2, count("Hidden"))
        text("— reviewed").assertIsDisplayed()
        text("Ali Hassan").performClick()
        verify(exactly = 1) { nav.open(WorkerDetailRoute("w1")) }
    }

    @Test fun `it can be hidden and shown again`() {
        show()
        text("Hide").performClick()
        verify(exactly = 1) { model.toggleHidden(low) }
        text("Show").performClick()
        verify(exactly = 1) { model.toggleHidden(hidden) }
        working.value = setOf("v1")
        text("Hide").assertIsNotEnabled()
        buttons("Delete").onFirst().assertIsNotEnabled()
        text("Show").assertIsEnabled()
    }

    @Test fun `deleting asks first`() {
        show()
        buttons("Delete").onLast().performClick()
        text("Delete this review?").assertIsDisplayed()
        verify(exactly = 0) { model.delete(any()) }
        text("Delete").performClick()
        verify(exactly = 1) { model.delete(hidden) }
        gone("Delete this review?")
    }

    @Test fun `there are tabs and an empty list`() {
        reviews.value = loaded()
        show()
        text("No reviews yet").assertIsDisplayed()
        text("Low ratings").performClick()
        verify(exactly = 1) { model.select(ReviewTab.Low) }
        text("Hidden").performClick()
        verify(exactly = 1) { model.select(ReviewTab.Hidden) }
    }
}

/** What was written to the contact form. */
class AdminInboxScreenTest : AdminScreenTest() {
    private val new = ContactMessage(
        "m1", "Asma Said", "asma@example.com", "+253 77 11 22 33", "How do I sign up?\nThank you", createdAt = "2026-12-20T08:05:00Z",
    )
    private val read = ContactMessage("m2", "Ali", PhoneAccount.loginEmail("25377000011"), null, "Hello", isRead = true, createdAt = "2026-12-19T08:00:00Z")
    private val inbox = MutableStateFlow(loaded(new, read))
    private val model = mockk<AdminInboxViewModel>(relaxed = true) {
        every { inbox } returns this@AdminInboxScreenTest.inbox
        every { busy } returns working
        every { messages } returns Toasts()
    }
    private val started get() = Shadows.shadowOf(ApplicationProvider.getApplicationContext<Application>()).nextStartedActivity?.dataString

    private fun show() = open { AdminInboxScreen(nav, model) }

    @Test fun `a message says who wrote it, when, and how to answer`() {
        show()
        shown("Asma Said", "asma@example.com", "+253 77 11 22 33", "How do I sign up?\nThank you", "Ali", "Hello")
        text("20 Dec 2026, ", part = true).assertIsDisplayed()
        assertEquals("only the first one", 1, count("New"))
        text("+253 77 00 00 11").assertIsDisplayed() // never the address behind a phone account
        text("asma@example.com").performClick()
        assertEquals("mailto:asma@example.com", started)
        text("+253 77 11 22 33").performClick()
        assertEquals("tel:+25377112233", started)
    }

    @Test fun `it is marked as read or unread`() {
        show()
        text("Mark as read").performClick()
        verify(exactly = 1) { model.toggleRead(new) }
        text("Mark as unread").performClick()
        verify(exactly = 1) { model.toggleRead(read) }
        working.value = setOf("m1")
        text("Mark as read").assertIsNotEnabled()
        texts("Delete").onFirst().assertIsNotEnabled()
        text("Mark as unread").assertIsEnabled()
    }

    @Test fun `deleting asks first and says whose message it is`() {
        show()
        texts("Delete").onFirst().performClick()
        shown("Delete this message?", "The message from Asma Said will be permanently deleted.")
        verify(exactly = 0) { model.delete(any()) }
        texts("Delete").onLast().performClick()
        verify(exactly = 1) { model.delete(new) }
        gone("Delete this message?")
        inbox.value = loaded()
        text("No messages").assertIsDisplayed()
    }
}
