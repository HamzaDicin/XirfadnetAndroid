package com.xirfadnet.app.ui.auth

import android.net.Uri
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.profile.ProfileRepository
import com.xirfadnet.app.data.storage.UploadRepository
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.LanguageManager
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.core.validation.Validators
import com.xirfadnet.app.data.auth.AuthRepository
import com.xirfadnet.app.data.auth.EmployerSignup
import com.xirfadnet.app.data.auth.SignupOutcome
import com.xirfadnet.app.data.model.EmployerType
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.ui.navigation.SignupRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SignupUiState(
    val role: Role = Role.Worker,
    val employerType: EmployerType = EmployerType.Individual,
    val companyName: String = "",
    val fullName: String = "",
    val phone: String = "",
    val email: String = "",
    val password: String = "",
    val terms: Boolean = false,
    val errors: Map<SignupField, Int> = emptyMap(),
    val formError: UiText? = null,
    val loading: Boolean = false,
    /** Set when the account is ready and the user is signed in. */
    val signedIn: Boolean = false,
    /** Set when Supabase sent a confirmation e-mail to this address. */
    val checkEmail: String? = null,
    /** Optional company registration document (image or PDF), sent once a session exists. */
    val document: Uri? = null,
    val documentName: String? = null,
) {
    val isCompany: Boolean get() = role == Role.Employer && employerType == EmployerType.Company
}

enum class SignupField { CompanyName, FullName, Phone, Email, Password, Terms }

@HiltViewModel
class SignupViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val auth: AuthRepository,
    private val languages: LanguageManager,
    private val profiles: ProfileRepository,
    private val uploads: UploadRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(
        SignupUiState(role = if (savedState.toRouteOrNull()?.employer == true) Role.Employer else Role.Worker),
    )
    val state: StateFlow<SignupUiState> = _state.asStateFlow()

    private fun clear(field: SignupField, block: (SignupUiState) -> SignupUiState) =
        _state.update { block(it).copy(errors = it.errors - field) }

    fun onRole(role: Role) = _state.update { it.copy(role = role, email = if (role == Role.Worker) "" else it.email, errors = emptyMap()) }
    fun onEmployerType(t: EmployerType) = _state.update { it.copy(employerType = t) }
    fun onCompanyName(v: String) = clear(SignupField.CompanyName) { it.copy(companyName = v) }
    fun onFullName(v: String) = clear(SignupField.FullName) { it.copy(fullName = v) }
    fun onPhone(v: String) = clear(SignupField.Phone) { it.copy(phone = v) }
    fun onEmail(v: String) = clear(SignupField.Email) { it.copy(email = v) }
    fun onPassword(v: String) = clear(SignupField.Password) { it.copy(password = v) }
    fun onDocument(uri: Uri?) = _state.update { it.copy(document = uri, documentName = uri?.let(uploads::displayName)) }
    fun onTerms(v: Boolean) = clear(SignupField.Terms) { it.copy(terms = v) }

    /** Same rules as the website's signup schema. */
    fun validate(s: SignupUiState): Map<SignupField, Int> = buildMap {
        if (s.isCompany) {
            Validators.name(s.companyName, max = Validators.COMPANY_MAX)?.let { put(SignupField.CompanyName, R.string.validation_required) }
        }
        Validators.name(s.fullName)?.let { put(SignupField.FullName, it) }
        (if (s.role == Role.Worker) Validators.loginPhone(s.phone) else Validators.phone(s.phone))?.let { put(SignupField.Phone, it) }
        if (s.role == Role.Employer) Validators.email(s.email)?.let { put(SignupField.Email, it) }
        Validators.password(s.password)?.let { put(SignupField.Password, it) }
        if (!s.terms) put(SignupField.Terms, R.string.validation_acceptTerms)
    }

    fun submit() {
        val s = _state.value
        if (s.loading) return
        val errors = validate(s)
        if (errors.isNotEmpty()) {
            _state.update { it.copy(errors = errors) }
            return
        }
        _state.update { it.copy(loading = true, formError = null) }
        val lang = languages.current()
        viewModelScope.launch {
            if (s.role == Role.Worker) {
                when (val r = auth.signUpWorker(s.fullName, s.phone, s.password, lang)) {
                    is AppResult.Success -> _state.update { it.copy(loading = false, signedIn = true) }
                    is AppResult.Failure -> _state.update { it.copy(loading = false, formError = r.error.message) }
                }
            } else {
                val input = EmployerSignup(
                    fullName = s.fullName,
                    phone = s.phone,
                    email = s.email,
                    password = s.password,
                    employerType = s.employerType,
                    companyName = s.companyName.takeIf { s.isCompany },
                    language = lang,
                )
                when (val r = auth.signUpEmployer(input)) {
                    is AppResult.Success -> when (val o = r.value) {
                        SignupOutcome.SignedIn -> {
                            s.document?.takeIf { s.isCompany }?.let { sendDocument(it) }
                            _state.update { it.copy(loading = false, signedIn = true) }
                        }
                        is SignupOutcome.CheckEmail -> _state.update { it.copy(loading = false, checkEmail = o.email) }
                    }
                    is AppResult.Failure -> _state.update { it.copy(loading = false, formError = r.error.message) }
                }
            }
        }
    }

    /**
     * Like the website: with a session, the document goes to the documents bucket and the
     * verification queue. A failure does not block the account; it can be sent again from
     * the Verification page.
     */
    private suspend fun sendDocument(uri: Uri) {
        val user = withTimeoutOrNull(SESSION_WAIT_MS) { auth.state.filterIsInstance<AuthState.SignedIn>().first() } ?: return
        profiles.sendRegistrationDocument(user.userId, uri)
    }

    private fun SavedStateHandle.toRouteOrNull(): SignupRoute? = runCatching { toRoute<SignupRoute>() }.getOrNull()

    private companion object {
        const val SESSION_WAIT_MS = 10_000L
    }
}
