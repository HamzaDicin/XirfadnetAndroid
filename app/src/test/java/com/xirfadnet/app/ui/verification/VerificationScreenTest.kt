package com.xirfadnet.app.ui.verification

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.input.ImeAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.xirfadnet.app.core.load.Loaded
import com.xirfadnet.app.core.ui.Toasts
import com.xirfadnet.app.data.model.DocKind
import com.xirfadnet.app.data.model.DocStatus
import com.xirfadnet.app.data.model.VerificationDocument
import com.xirfadnet.app.testing.FakeAuthRepository
import com.xirfadnet.app.testing.NoNavigator
import com.xirfadnet.app.testing.keyOfLastField
import com.xirfadnet.app.ui.theme.XirfadNetTheme
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** What the verification page shows, and lets users do. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en-w412dp-h2000dp")
class VerificationScreenTest {
    @get:Rule val compose = createComposeRule()

    private val form = MutableStateFlow(DocumentForm(DocKind.Id))
    private val sending = MutableStateFlow(false)
    private val rows = MutableStateFlow(Loaded<List<VerificationDocument>>())
    private val viewModel = mockk<VerificationViewModel>(relaxed = true) {
        every { kinds } returns listOf(DocKind.Id, DocKind.Certificate)
        every { form } returns this@VerificationScreenTest.form
        every { sending } returns this@VerificationScreenTest.sending
        every { documents } returns rows
        every { verified } returns MutableStateFlow(true)
        every { messages } returns Toasts()
    }

    private fun show() = compose.setContent { XirfadNetTheme { VerificationScreen(NoNavigator, viewModel) } }

    @Test fun `a document can only be sent once it is chosen, and not twice`() {
        show()
        compose.onNodeWithText("Submit for review").assertIsNotEnabled()
        form.value = form.value.copy(file = "content://files/cin.pdf", name = "cin.pdf")
        compose.onNodeWithText("cin.pdf").assertIsDisplayed()
        compose.onNodeWithText("Submit for review").assertIsEnabled().performClick()
        verify(exactly = 1) { viewModel.submit() }
        sending.value = true
        compose.onNodeWithText("Submit for review").assertIsNotEnabled()
    }

    @Test fun `the keyboard goes away after the note`() {
        show()
        assertEquals(ImeAction.Done, compose.keyOfLastField())
    }

    @Test fun `only a document that nobody has decided on can be deleted, and that is asked first`() {
        val pending = VerificationDocument("d1", DocKind.Certificate, note = "CAP", createdAt = "2026-12-20T08:00:00Z")
        val refused = VerificationDocument("d2", status = DocStatus.Rejected, rejectionReason = "The photo is blurred")
        rows.value = Loaded(listOf(pending, refused), loading = false)
        show()
        compose.onNodeWithText("Reason: The photo is blurred").assertIsDisplayed()
        compose.onNodeWithText("20 Dec 2026 · CAP").assertIsDisplayed()
        compose.onNodeWithContentDescription("Delete").performClick()
        verify(exactly = 0) { viewModel.delete(any()) }
        compose.onNodeWithText("Delete").performClick()
        verify(exactly = 1) { viewModel.delete(pending) }
        compose.onNodeWithText("Delete this document?").assertDoesNotExist()
    }

    @Test fun `documents stay on the page when they could not be loaded again`() {
        rows.value = Loaded(listOf(VerificationDocument("d1")), loading = false, error = FakeAuthRepository.failure("network").error)
        show()
        compose.onNodeWithText("Pending").assertIsDisplayed()
        compose.onNodeWithText("Try again").performClick()
        verify(exactly = 1) { viewModel.refresh() }
    }

    @Test fun `nothing sent yet`() {
        rows.value = Loaded(emptyList(), loading = false)
        show()
        compose.onNodeWithText("No documents uploaded yet").assertIsDisplayed()
        compose.onNodeWithText("Your account is verified.").assertIsDisplayed()
    }
}
