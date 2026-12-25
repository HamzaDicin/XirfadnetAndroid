package com.xirfadnet.app.ui.admin

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.xirfadnet.app.core.result.ErrorKind
import com.xirfadnet.app.core.result.toError
import com.xirfadnet.app.core.ui.Toasts
import com.xirfadnet.app.data.model.AdminDocument
import com.xirfadnet.app.data.model.DocKind
import com.xirfadnet.app.data.model.DocStatus
import com.xirfadnet.app.data.model.DocUser
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.testing.AdminScreenTest
import com.xirfadnet.app.ui.navigation.WorkerDetailRoute
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.Shadows

/** The documents that wait for a decision, and how one is looked at and refused. */
class AdminVerificationScreenTest : AdminScreenTest() {
    private val card = AdminDocument(
        "d1", DocKind.Id, "w1/id.jpg", note = "Front side", createdAt = "2026-12-20T08:00:00Z", user = DocUser("w1", "Ali Hassan"),
    )
    private val company = AdminDocument(
        "d2", DocKind.CompanyRegistration, "e1/papers.pdf", createdAt = "2026-12-19T08:00:00Z", user = DocUser("e1", "Omar Farah", Role.Employer),
    )
    private val documents = MutableStateFlow(loaded(card, company))
    private val tab = MutableStateFlow(DocStatus.Pending)
    private val preview = MutableStateFlow<ShownDocument?>(null)
    private val link = MutableStateFlow<String?>(null)
    private val rejecting = SheetForm(page, SavedStateHandle(), "rejected", Rejection.serializer())
    private val model = mockk<AdminVerificationViewModel>(relaxed = true) {
        every { documents } returns this@AdminVerificationScreenTest.documents
        every { tab } returns this@AdminVerificationScreenTest.tab
        every { busy } returns working
        every { messages } returns Toasts()
        every { rejecting } returns this@AdminVerificationScreenTest.rejecting
        every { preview } returns this@AdminVerificationScreenTest.preview
        every { link } returns this@AdminVerificationScreenTest.link
        every { reject(any()) } answers { rejecting.open(Rejection(firstArg())) }
    }

    private fun show() = open { AdminVerificationScreen(nav, model) }

    @Test fun `a document says whose it is, and what can be done with it`() {
        show()
        shown("Ali Hassan", "Worker", "Identity document · 20 Dec 2026", "Front side")
        shown("Omar Farah", "Employer", "Company registration · 19 Dec 2026")
        assertEquals("the tab and both documents", 3, count("Pending"))
        listOf("View document", "Approve", "Reject").forEach { assertEquals(it, 2, count(it)) }
        texts("Approve").onFirst().performClick()
        verify(exactly = 1) { model.approve(card) }
        texts("View document").onLast().performClick()
        verify(exactly = 1) { model.view(company) }
    }

    @Test fun `what was decided is only offered the other way round`() {
        documents.value = loaded(card.copy(status = DocStatus.Rejected, rejectionReason = "The photo is blurred"))
        show()
        shown("Reason: The photo is blurred", "Approve")
        gone("Reject")
        documents.value = loaded(card.copy(status = DocStatus.Approved))
        text("Reject").assertIsDisplayed()
        gone("Approve")
    }

    @Test fun `only workers have a page to look at`() {
        show()
        text("Ali Hassan").performClick()
        verify(exactly = 1) { nav.open(WorkerDetailRoute("w1")) }
        text("Omar Farah").assertHasNoClickAction()
    }

    @Test fun `while a decision is sent, the buttons of that document wait`() {
        working.value = setOf("d1")
        show()
        texts("Approve").onFirst().assertIsNotEnabled()
        texts("Reject").onFirst().assertIsNotEnabled()
        texts("Approve").onLast().assertIsEnabled()
        texts("View document").onFirst().assertIsEnabled()
    }

    @Test fun `a document is only rejected with a reason`() {
        show()
        texts("Reject").onFirst().performClick()
        shown("Reject this document", "The user will see this reason and can upload a new document.")
        texts("Reject").onLast().assertIsNotEnabled()
        text("Reason").performTextInput("no")
        texts("Reject").onLast().assertIsNotEnabled()
        compose.runOnIdle { rejecting.edit { it.copy(reason = "The photo is blurred") } }
        texts("Reject").onLast().performClick()
        verify(exactly = 1) { model.sendRejection() }
        text("The photo is blurred").performTextInput("x".repeat(400))
        compose.runOnIdle { assertEquals(300, rejecting.state.value.form?.reason?.length) }
    }

    @Test fun `the pages of a document are shown one below the other`() {
        preview.value = ShownDocument(company)
        show()
        assertEquals("the button and the title", 3, count("View document"))
        button("Loading…").assertIsDisplayed()
        preview.value = ShownDocument(company, Preview.Pages(List(2) { Bitmap.createBitmap(20, 10, Bitmap.Config.ARGB_8888).asImageBitmap() }))
        button("Page 1 of 2").assertIsDisplayed()
        button("Page 2 of 2").assertExists()
        text("Open in another app").performClick()
        verify(exactly = 1) { model.openElsewhere(company) }
        working.value = setOf(AdminVerificationViewModel.LINK)
        text("Open in another app").assertIsNotEnabled()
        button("Close").performClick()
        compose.waitForIdle()
        verify(exactly = 1) { model.closePreview() }
    }

    @Test fun `what cannot be shown is said, and what did not arrive can be asked for again`() {
        preview.value = ShownDocument(card, Preview.Unsupported)
        show()
        shown("This file cannot be shown here.", "Open in another app")
        preview.value = ShownDocument(card, Preview.Failed(ErrorKind.Network.toError()))
        text("No connection. Check your internet and try again.").assertIsDisplayed()
        text("Try again").performClick()
        verify(exactly = 1) { model.view(card) }
    }

    @Test fun `another app gets the link once`() {
        show()
        link.value = "https://files.example/id.jpg?token=1"
        compose.waitForIdle()
        val started = Shadows.shadowOf(ApplicationProvider.getApplicationContext<Application>()).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW to link.value, started?.action to started?.dataString)
        verify(exactly = 1) { model.linkOpened() }
    }

    @Test fun `there is a tab for every decision`() {
        documents.value = loaded()
        show()
        text("Nothing to review").assertIsDisplayed()
        text("Pending").assertIsSelected()
        text("Rejected").performClick()
        verify(exactly = 1) { model.select(DocStatus.Rejected) }
        tab.value = DocStatus.Rejected
        text("Rejected").assertIsSelected()
    }
}
