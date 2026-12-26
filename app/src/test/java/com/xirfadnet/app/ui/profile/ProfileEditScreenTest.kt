package com.xirfadnet.app.ui.profile

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.xirfadnet.app.core.load.Loaded
import com.xirfadnet.app.core.ui.Toasts
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.model.Profile
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.testing.keyboard
import com.xirfadnet.app.ui.navigation.Navigator
import com.xirfadnet.app.ui.theme.XirfadNetTheme
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The page where users change their profile. */
@RunWith(AndroidJUnit4::class)
class ProfileEditScreenTest {
    @get:Rule val compose = createComposeRule()

    private val state = MutableStateFlow(ProfileEditState(form = ProfileForm(fullName = "Hodan Ali"), changed = true))
    private val viewModel = mockk<ProfileEditViewModel>(relaxed = true) {
        every { state } returns this@ProfileEditScreenTest.state
        every { photos } returns MutableStateFlow(emptyList())
        every { details } returns MutableStateFlow(Loaded<Any>(Unit, loading = false))
        every { reference } returns MutableStateFlow(ReferenceData())
        every { messages } returns Toasts()
    }

    private fun show(role: Role) {
        val user = AuthState.SignedIn("u1", "77 12 34 56", isPhoneAccount = true, Profile("u1", role), isAdmin = false)
        compose.setContent { XirfadNetTheme { ProfileEditScreen(user, mockk<Navigator>(relaxed = true), viewModel) } }
    }

    @Test
    @Config(qualifiers = "en-w760dp-h360dp-land")
    fun `the bar with the button makes room for what is typed on a phone that lies on its side`() {
        show(Role.Employer)
        compose.onNodeWithText("Save changes").assertIsDisplayed()
        compose.keyboard(200.dp)
        compose.onNodeWithText("Save changes").assertDoesNotExist()
        compose.keyboard(0.dp)
        compose.onNodeWithText("Save changes").assertIsDisplayed()
    }

    @Test fun `the keyboard leads from one certificate to the next and goes away after the last`() {
        state.update { it.copy(form = ProfileForm(certificates = listOf(CertificateDraft(year = "2019"), CertificateDraft(year = "2024")))) }
        show(Role.Worker)
        fun key(year: String) = compose.onNodeWithText(year).fetchSemanticsNode().config[SemanticsProperties.ImeAction]
        assertEquals(ImeAction.Next, key("2019"))
        assertEquals(ImeAction.Done, key("2024"))
    }

    @Test fun `adding pictures ends the typing`() {
        show(Role.Worker)
        compose.onNodeWithText("Hodan Ali").performScrollTo().performClick().assertIsFocused()
        compose.onNodeWithText("Add photos").performScrollTo().performClick()
        compose.onNodeWithText("Hodan Ali").assertIsNotFocused()
    }
}
