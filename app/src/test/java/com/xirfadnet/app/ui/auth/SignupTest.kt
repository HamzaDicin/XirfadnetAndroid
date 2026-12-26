package com.xirfadnet.app.ui.auth

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performFirstLinkClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.core.i18n.LanguageManager
import com.xirfadnet.app.core.load.Changes
import com.xirfadnet.app.core.ui.Notices
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.core.ui.kept
import com.xirfadnet.app.data.auth.user
import com.xirfadnet.app.data.model.DocKind
import com.xirfadnet.app.data.model.EmployerType
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.data.profile.RegistrationDocuments
import com.xirfadnet.app.data.profile.VerificationRepository
import com.xirfadnet.app.testing.FakeAuthRepository
import com.xirfadnet.app.testing.MainDispatcherRule
import com.xirfadnet.app.testing.NoNavigator
import com.xirfadnet.app.testing.lines
import com.xirfadnet.app.testing.sent
import com.xirfadnet.app.ui.navigation.shows
import com.xirfadnet.app.ui.theme.XirfadNetTheme
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Signing up on a slow phone and a slow connection. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr-w412dp-h915dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE) // real text widths: links are found where they are drawn
class SignupTest {
    @get:Rule(order = 0) val main = MainDispatcherRule()
    @get:Rule(order = 1) val compose = createComposeRule()

    private val auth = FakeAuthRepository()
    private val languages = mockk<LanguageManager> { every { current() } returns AppLanguage.FR }
    private val documents = mockk<VerificationRepository>()
    private val changes = Changes()
    private val notices = Notices()

    private fun page(handle: SavedStateHandle = SavedStateHandle(), scope: CoroutineScope = CoroutineScope(main.dispatcher)) =
        SignupViewModel(handle, auth, languages, RegistrationDocuments(auth, documents, changes, notices, scope), mockk(relaxed = true))

    private fun SignupViewModel.fillCompany() {
        onRole(Role.Employer)
        onEmployerType(EmployerType.Company)
        onCompanyName("BTP Djibouti")
        onFullName("Amina")
        onPhone("+253 77 12 34 56")
        onEmail("boss@example.com")
        onPassword("password1")
        onTerms(true)
    }

    @Test fun `a company goes on at once, its document is sent meanwhile`() {
        coEvery { documents.submit(any(), any(), any(), any()) } coAnswers { awaitCancellation() }
        val page = page()
        page.fillCompany()
        page.onDocument("content://files/1".toUri())
        auth.user("e1", Role.Employer)
        page.submit()
        assertTrue(page.state.value.signedIn)
        coVerify { documents.submit("e1", DocKind.CompanyRegistration, "content://files/1".toUri(), "") }
    }

    @Test fun `the user is told when the document could not be sent, wherever they are by then`() = runTest(main.dispatcher) {
        coEvery { documents.submit(any(), any(), any(), any()) } returns FakeAuthRepository.failure("network")
        val told = mutableListOf<UiText>()
        backgroundScope.launch { notices.messages.map { it.text }.toList(told) }
        val page = page()
        page.fillCompany()
        page.onDocument("content://files/1".toUri())
        auth.user("e1", Role.Employer)
        page.submit()
        assertEquals(listOf<UiText>(FakeAuthRepository.failure("network").error.message), told)
    }

    @Test fun `the form is still filled in when Android closes the app, the password is not kept`() {
        val handle = SavedStateHandle()
        page(handle).fillCompany()
        val state = page(SavedStateHandle.createHandle(handle.savedStateProvider().saveState(), null)).state.value
        val form = state.form
        assertEquals(listOf("BTP Djibouti", "Amina", "+253 77 12 34 56", "boss@example.com"), listOf(form.companyName, form.fullName, form.phone, form.email))
        assertTrue(form.isCompany && form.terms)
        assertEquals("", state.password)
    }

    @Test fun `a refused form goes up to the first field that is wrong`() {
        val page = page()
        page.onPhone("77 12 34 56")
        page.onPassword("password1")
        page.onTerms(true)
        compose.setContent {
            XirfadNetTheme {
                val state by page.state.collectAsStateWithLifecycle()
                Box(Modifier.height(300.dp)) { SignupScreen(state, page, onLogin = {}, onTerms = {}) }
            }
        }
        compose.onNodeWithTag("signup_submit").performScrollTo()
        compose.onNodeWithTag("signup_name").assertIsNotDisplayed()
        compose.onNodeWithTag("signup_submit").performClick()
        compose.onNodeWithTag("signup_name").assertIsDisplayed()
        assertTrue(auth.workerSignups.isEmpty())
    }

    @Test fun `the names of the terms open their page, the rest of the line ticks the box`() {
        val page = page()
        val opened = mutableListOf<Boolean>()
        compose.setContent {
            XirfadNetTheme {
                val state by page.state.collectAsStateWithLifecycle()
                SignupScreen(state, page, onLogin = {}, onTerms = { opened += it })
            }
        }
        compose.onNodeWithTag("signup_terms").performScrollTo().performFirstLinkClick()
        assertEquals(listOf(false), opened)
        assertFalse(page.state.value.form.terms)
        compose.onNodeWithTag("signup_terms").performTouchInput { click(centerLeft + Offset(12f, 0f)) }
        compose.waitForIdle()
        assertTrue(page.state.value.form.terms)
    }

    @Test @Config(qualifiers = "fr-w360dp-h760dp-xhdpi")
    fun `the choice with the shorter text shows it in the middle of its card`() {
        val page = page()
        compose.setContent {
            XirfadNetTheme {
                val state by page.state.collectAsStateWithLifecycle()
                SignupScreen(state, page, onLogin = {}, onTerms = {})
            }
        }
        val texts = listOf("Je suis ouvrier" to "Je cherche du travail", "Je suis employeur" to "Je veux recruter")
        assertEquals(listOf(4, 3), texts.map { (title, hint) -> compose.unmerged(title).lines().size + compose.unmerged(hint).lines().size })
        texts.forEach { (title, hint) ->
            val card = compose.onNodeWithText(title).getBoundsInRoot()
            val above = compose.unmerged(title).getBoundsInRoot().top - card.top
            val below = card.bottom - compose.unmerged(hint).getBoundsInRoot().bottom
            assertEquals(title, above.value, below.value, 1f)
        }
    }

    private fun ComposeContentTestRule.unmerged(text: String) = onNodeWithText(text, useUnmergedTree = true)

    @Test fun `whoever is logged in already does not see the login page`() {
        var left = 0
        val page = LoginViewModel(auth)
        compose.setContent { XirfadNetTheme { LoginPage(signedIn = true, onSignedIn = { left++ }, NoNavigator, page) } }
        compose.waitForIdle()
        assertEquals(1, left)
    }

    @Test fun `each change of the password is confirmed`() = runTest(main.dispatcher) {
        auth.user()
        val page = ResetPasswordViewModel(SavedStateHandle(), auth)
        val told = mutableListOf<UiText>()
        backgroundScope.launch { page.messages.map { it.text }.toList(told) }
        listOf("password1", "password2").forEach {
            page.onPassword(it)
            page.onConfirm(it)
            page.submit()
        }
        assertEquals(listOf("password1", "password2"), auth.passwords)
        assertEquals(2, told.size)
    }
}
