package com.xirfadnet.app.ui

import androidx.lifecycle.SavedStateHandle
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.core.i18n.LanguageManager
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.auth.SignupOutcome
import com.xirfadnet.app.data.model.EmployerType
import com.xirfadnet.app.data.model.Role
import io.mockk.mockk
import com.xirfadnet.app.testing.FakeAuthRepository
import com.xirfadnet.app.testing.MainDispatcherRule
import com.xirfadnet.app.ui.auth.ForgotPasswordViewModel
import com.xirfadnet.app.ui.auth.LoginViewModel
import com.xirfadnet.app.ui.auth.ResetPasswordViewModel
import com.xirfadnet.app.ui.auth.ResetPhase
import com.xirfadnet.app.ui.auth.SignupField
import com.xirfadnet.app.ui.auth.SignupViewModel
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModelsTest {
    @get:Rule val main = MainDispatcherRule()
    private val auth = FakeAuthRepository()
    private val languages = mockk<LanguageManager> { every { current() } returns AppLanguage.AR }

    @Test fun `login validates before calling the server`() {
        val vm = LoginViewModel(auth)
        vm.onLogin("bob")
        vm.submit()
        assertEquals(R.string.validation_phoneOrEmail, vm.state.value.loginError)
        assertEquals(R.string.validation_required, vm.state.value.passwordError)
        assertTrue(auth.signIns.isEmpty())
    }

    @Test fun `login with a phone number succeeds`() {
        val vm = LoginViewModel(auth)
        vm.onLogin("77 12 34 56")
        vm.onPassword("secret123")
        vm.submit()
        assertEquals(listOf("77 12 34 56" to "secret123"), auth.signIns)
        assertTrue(vm.state.value.done)
    }

    @Test fun `login shows the server error`() {
        auth.signInResult = FakeAuthRepository.failure("Invalid login credentials")
        val vm = LoginViewModel(auth)
        vm.onLogin("boss@example.com")
        vm.onPassword("wrong-pass")
        vm.submit()
        assertEquals(UiText.Res(R.string.errors_invalidCredentials), vm.state.value.formError)
        assertFalse(vm.state.value.done)
        assertFalse(vm.state.value.loading)
    }

    @Test fun `worker signup needs a valid phone, name, password and the terms`() {
        val vm = SignupViewModel(SavedStateHandle(), auth, languages, mockk(relaxed = true), mockk(relaxed = true))
        vm.onPhone("123")
        vm.submit()
        val e = vm.state.value.errors
        assertEquals(R.string.validation_required, e[SignupField.FullName])
        assertEquals(R.string.validation_phone, e[SignupField.Phone])
        assertEquals(R.string.validation_required, e[SignupField.Password])
        assertEquals(R.string.validation_acceptTerms, e[SignupField.Terms])
        assertNull(e[SignupField.Email])
        assertTrue(auth.workerSignups.isEmpty())
    }

    @Test fun `worker signup sends the current language`() {
        val vm = SignupViewModel(SavedStateHandle(), auth, languages, mockk(relaxed = true), mockk(relaxed = true))
        vm.onFullName("Ali Hassan")
        vm.onPhone("77 12 34 56")
        vm.onPassword("password1")
        vm.onTerms(true)
        vm.submit()
        assertEquals(listOf("Ali Hassan", "77 12 34 56", "password1", AppLanguage.AR), auth.workerSignups.single())
        assertTrue(vm.state.value.signedIn)
    }

    @Test fun `phone already used shows the phone-taken message`() {
        auth.workerResult = FakeAuthRepository.failure("phone_taken")
        val vm = SignupViewModel(SavedStateHandle(), auth, languages, mockk(relaxed = true), mockk(relaxed = true))
        vm.onFullName("Ali Hassan")
        vm.onPhone("77 12 34 56")
        vm.onPassword("password1")
        vm.onTerms(true)
        vm.submit()
        assertEquals(UiText.Res(R.string.errors_phoneTaken), vm.state.value.formError)
    }

    @Test fun `company employer needs a company name and an e-mail`() {
        val vm = SignupViewModel(SavedStateHandle(), auth, languages, mockk(relaxed = true), mockk(relaxed = true))
        vm.onRole(Role.Employer)
        vm.onEmployerType(EmployerType.Company)
        vm.onFullName("Amina")
        vm.onPhone("+253 77 12 34 56")
        vm.onPassword("password1")
        vm.onTerms(true)
        vm.submit()
        assertEquals(R.string.validation_required, vm.state.value.errors[SignupField.CompanyName])
        assertEquals(R.string.validation_required, vm.state.value.errors[SignupField.Email])
    }

    @Test fun `employer signup waiting for e-mail confirmation`() {
        auth.employerResult = AppResult.Success(SignupOutcome.CheckEmail("boss@example.com"))
        val vm = SignupViewModel(SavedStateHandle(), auth, languages, mockk(relaxed = true), mockk(relaxed = true))
        vm.onRole(Role.Employer)
        vm.onEmployerType(EmployerType.Company)
        vm.onCompanyName("BTP Djibouti")
        vm.onFullName("Amina")
        vm.onPhone("+253 77 12 34 56")
        vm.onEmail("boss@example.com")
        vm.onPassword("password1")
        vm.onTerms(true)
        vm.submit()
        val sent = auth.employerSignups.single()
        assertEquals("BTP Djibouti", sent.companyName)
        assertEquals(EmployerType.Company, sent.employerType)
        assertEquals("boss@example.com", vm.state.value.checkEmail)
    }

    @Test fun `individual employers send no company name`() {
        val vm = SignupViewModel(SavedStateHandle(), auth, languages, mockk(relaxed = true), mockk(relaxed = true))
        vm.onRole(Role.Employer)
        vm.onCompanyName("ignored")
        vm.onFullName("Amina")
        vm.onPhone("77123456")
        vm.onEmail("amina@example.com")
        vm.onPassword("password1")
        vm.onTerms(true)
        vm.submit()
        assertNull(auth.employerSignups.single().companyName)
        assertTrue(vm.state.value.signedIn)
    }

    @Test fun `forgot password sends the link`() {
        val vm = ForgotPasswordViewModel(auth)
        vm.onEmail("x")
        vm.submit()
        assertEquals(R.string.validation_email, vm.state.value.emailError)
        vm.onEmail("boss@example.com")
        vm.submit()
        assertEquals(listOf("boss@example.com"), auth.resets)
        assertTrue(vm.state.value.sent)
    }

    @Test fun `reset password is invalid without a session`() = runTest(main.dispatcher) {
        val vm = ResetPasswordViewModel(SavedStateHandle(), auth)
        assertEquals(ResetPhase.Invalid, vm.state.value.phase)
    }

    @Test fun `a recovery link on a slow connection is waited for, not called invalid`() = runTest(main.dispatcher) {
        auth.recoveryDelay = 40.seconds
        val vm = ResetPasswordViewModel(SavedStateHandle(mapOf("fragment" to "access_token=a&refresh_token=b")), auth)
        advanceTimeBy(39.seconds)
        assertEquals(ResetPhase.Waiting, vm.state.value.phase)
        advanceTimeBy(2.seconds)
        assertEquals(ResetPhase.Ready, vm.state.value.phase)
        assertEquals(listOf("access_token=a&refresh_token=b"), auth.fragments)
    }

    @Test fun `a recovery link opened without a network can be tried again`() = runTest(main.dispatcher) {
        auth.recoveryResult = FakeAuthRepository.failure("network")
        val vm = ResetPasswordViewModel(SavedStateHandle(mapOf("fragment" to "access_token=a&refresh_token=b")), auth)
        assertEquals(ResetPhase.Failed, vm.state.value.phase)
        auth.recoveryResult = AppResult.Success(true)
        vm.open()
        assertEquals(ResetPhase.Ready, vm.state.value.phase)
    }

    @Test fun `an ended recovery link is called invalid even when someone is signed in`() = runTest(main.dispatcher) {
        auth.user("someone else")
        auth.recoveryResult = AppResult.Success(false)
        val vm = ResetPasswordViewModel(SavedStateHandle(mapOf("fragment" to "error_code=otp_expired")), auth)
        assertEquals(ResetPhase.Invalid, vm.state.value.phase)
    }

    @Test fun `reset password saves once signed in`() = runTest(main.dispatcher) {
        auth.state.value = AuthState.SignedIn("u1", "+253 77 12 34 56", true, null, false)
        val vm = ResetPasswordViewModel(SavedStateHandle(), auth)
        assertEquals(ResetPhase.Ready, vm.state.value.phase)
        vm.onPassword("newpass12")
        vm.onConfirm("newpass13")
        vm.submit()
        assertEquals(R.string.validation_passwordMatch, vm.state.value.confirmError)
        vm.onConfirm("newpass12")
        vm.submit()
        assertEquals(listOf("newpass12"), auth.passwords)
        assertTrue(vm.state.value.done)
    }
}
