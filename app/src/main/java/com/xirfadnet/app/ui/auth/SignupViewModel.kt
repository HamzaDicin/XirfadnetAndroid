package com.xirfadnet.app.ui.auth

import android.net.Uri
import androidx.compose.material.icons.outlined.Phone
import androidx.core.net.toUri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.LanguageManager
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.result.map
import com.xirfadnet.app.core.result.onSuccess
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.core.ui.kept
import com.xirfadnet.app.core.validation.Validators
import com.xirfadnet.app.data.auth.AuthRepository
import com.xirfadnet.app.data.auth.EmployerSignup
import com.xirfadnet.app.data.auth.SignupOutcome
import com.xirfadnet.app.data.model.EmployerType
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.data.profile.RegistrationDocuments
import com.xirfadnet.app.data.storage.UploadRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put
import javax.inject.Inject

/** What is typed on the sign-up page. The password is not part of it: it is never written to the phone. */
@Serializable
data class SignupForm(
    val role: Role = Role.Worker,
    val employerType: EmployerType = EmployerType.Individual,
    val companyName: String = "",
    val fullName: String = "",
    val phone: String = "",
    val email: String = "",
    val terms: Boolean = false,
    /** Optional registration document of a company (image or PDF): its address on the phone and its name. */
    val document: String? = null,
    val documentName: String? = null,
) {
    val isCompany: Boolean get() = role == Role.Employer && employerType == EmployerType.Company
}

data class SignupUiState(
    val form: SignupForm = SignupForm(),
    val password: String = "",
    val errors: Map<SignupField, Int> = emptyMap(),
    val formError: UiText? = null,
    val loading: Boolean = false,
    /** Set when the account is ready and the user is signed in. */
    val signedIn: Boolean = false,
    /** Set when Supabase sent a confirmation e-mail to this address. */
    val checkEmail: String? = null,
)

enum class SignupField { CompanyName, FullName, Phone, Email, Password, Terms }

@HiltViewModel
class SignupViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val auth: AuthRepository,
    private val languages: LanguageManager,
    private val documents: RegistrationDocuments,
    private val uploads: UploadRepository,
) : ViewModel() {
    private val form = savedState.kept("form", SignupForm(role = if (savedState.get<Boolean>(EMPLOYER) == true) Role.Employer else Role.Worker))
    private val _state = MutableStateFlow(SignupUiState(form.value))
    val state: StateFlow<SignupUiState> = _state.asStateFlow()

    /** Changes what is typed; [fields] are no longer marked as wrong. */
    private fun edit(vararg fields: SignupField, change: (SignupForm) -> SignupForm) {
        form.update(change)
        _state.update { it.copy(form = form.value, errors = it.errors - fields.toSet()) }
    }

    fun onRole(role: Role) {
        edit { it.copy(role = role, email = if (role == Role.Worker) "" else it.email) }
        _state.update { it.copy(errors = emptyMap()) }
    }

    fun onEmployerType(t: EmployerType) = edit(SignupField.CompanyName) { it.copy(employerType = t) }
    fun onCompanyName(v: String) = edit(SignupField.CompanyName) { it.copy(companyName = v) }
    fun onFullName(v: String) = edit(SignupField.FullName) { it.copy(fullName = v) }
    fun onPhone(v: String) = edit(SignupField.Phone) { it.copy(phone = v) }
    fun onEmail(v: String) = edit(SignupField.Email) { it.copy(email = v) }
    fun onTerms(v: Boolean) = edit(SignupField.Terms) { it.copy(terms = v) }
    fun onDocument(uri: Uri?) = edit { it.copy(document = uri?.toString(), documentName = uri?.let(uploads::displayName)) }
    fun onPassword(v: String) = _state.update { it.copy(password = v, errors = it.errors - SignupField.Password) }

    /** Same rules as the website's signup schema. */
    fun validate(f: SignupForm, password: String): Map<SignupField, Int> = buildMap {
        if (f.isCompany) {
            Validators.name(f.companyName, max = Validators.COMPANY_MAX)?.let { put(SignupField.CompanyName, R.string.validation_required) }
        }
        Validators.name(f.fullName)?.let { put(SignupField.FullName, it) }
        (if (f.role == Role.Worker) Validators.loginPhone(f.phone) else Validators.phone(f.phone))?.let { put(SignupField.Phone, it) }
        if (f.role == Role.Employer) Validators.email(f.email)?.let { put(SignupField.Email, it) }
        Validators.password(password)?.let { put(SignupField.Password, it) }
        if (!f.terms) put(SignupField.Terms, R.string.validation_acceptTerms)
    }

    fun submit() {
        val s = _state.value
        if (s.loading) return
        val errors = validate(s.form, s.password)
        _state.update { it.copy(loading = errors.isEmpty(), errors = errors, formError = null) }
        if (errors.isNotEmpty()) return
        viewModelScope.launch {
            val result = if (s.form.role == Role.Worker) worker(s.form, s.password) else employer(s.form, s.password)
            _state.update {
                when (result) {
                    is AppResult.Failure -> it.copy(loading = false, formError = result.error.message)
                    is AppResult.Success -> when (val outcome = result.value) {
                        SignupOutcome.SignedIn -> it.copy(loading = false, signedIn = true)
                        is SignupOutcome.CheckEmail -> it.copy(loading = false, checkEmail = outcome.email)
                    }
                }
            }
        }
    }

    private suspend fun worker(f: SignupForm, password: String): AppResult<SignupOutcome> =
        auth.signUpWorker(f.fullName, f.phone, password, languages.current()).map { SignupOutcome.SignedIn }

    private suspend fun employer(f: SignupForm, password: String): AppResult<SignupOutcome> = auth.signUpEmployer(
        EmployerSignup(
            fullName = f.fullName, phone = f.phone, email = f.email, password = password, employerType = f.employerType,
            companyName = f.companyName.takeIf { f.isCompany }, language = languages.current(),
        ),
    ).onSuccess { if (it == SignupOutcome.SignedIn && f.isCompany) f.document?.let { file -> documents.send(file.toUri()) } }

    private companion object {
        /** The property of SignupRoute. */
        const val EMPLOYER = "employer"
    }
}
