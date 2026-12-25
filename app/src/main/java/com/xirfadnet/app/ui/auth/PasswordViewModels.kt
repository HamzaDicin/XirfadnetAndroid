package com.xirfadnet.app.ui.auth

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xirfadnet.app.R
import com.xirfadnet.app.core.result.AppError
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.ui.Toasts
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.core.validation.Validators
import com.xirfadnet.app.data.auth.AuthRepository
import com.xirfadnet.app.data.auth.AuthState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ForgotUiState(
    val email: String = "",
    val emailError: Int? = null,
    val formError: UiText? = null,
    val loading: Boolean = false,
    val sent: Boolean = false,
)

@HiltViewModel
class ForgotPasswordViewModel @Inject constructor(private val auth: AuthRepository) : ViewModel() {
    private val _state = MutableStateFlow(ForgotUiState())
    val state: StateFlow<ForgotUiState> = _state.asStateFlow()

    fun onEmail(v: String) = _state.update { it.copy(email = v, emailError = null) }

    fun submit() {
        val s = _state.value
        if (s.loading) return
        val err = Validators.email(s.email)
        if (err != null) {
            _state.update { it.copy(emailError = err) }
            return
        }
        _state.update { it.copy(loading = true, formError = null) }
        viewModelScope.launch {
            when (val r = auth.sendPasswordReset(s.email)) {
                is AppResult.Success -> _state.update { it.copy(loading = false, sent = true) }
                is AppResult.Failure -> _state.update { it.copy(loading = false, formError = r.error.message) }
            }
        }
    }
}

/** [Failed]: the link could not be checked (no network…); it can be tried again. */
enum class ResetPhase { Waiting, Ready, Invalid, Failed }

data class NewPasswordUiState(
    val phase: ResetPhase = ResetPhase.Waiting,
    val linkError: AppError? = null,
    val password: String = "",
    val confirm: String = "",
    val passwordError: Int? = null,
    val confirmError: Int? = null,
    val formError: UiText? = null,
    val loading: Boolean = false,
    val done: Boolean = false,
)

/** Choosing a new password, after a recovery link or from the account settings. */
@HiltViewModel
class ResetPasswordViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val auth: AuthRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(NewPasswordUiState())
    val state: StateFlow<NewPasswordUiState> = _state.asStateFlow()

    /** Says that the new password is saved: each time, it can be changed more than once in the account settings. */
    val messages = Toasts()

    private val fragment = savedState.get<String>(FRAGMENT)

    init {
        open()
    }

    /** Opens the session of the recovery link; without a link, whoever is signed in chooses a new password. */
    fun open() {
        _state.update { it.copy(phase = ResetPhase.Waiting, linkError = null) }
        viewModelScope.launch {
            val opened = if (fragment.isNullOrBlank()) {
                AppResult.Success(auth.state.first { it != AuthState.Loading } is AuthState.SignedIn)
            } else {
                auth.importRecoveryFragment(fragment)
            }
            _state.update {
                when (opened) {
                    is AppResult.Success -> it.copy(phase = if (opened.value) ResetPhase.Ready else ResetPhase.Invalid)
                    is AppResult.Failure -> it.copy(phase = ResetPhase.Failed, linkError = opened.error)
                }
            }
        }
    }

    fun onPassword(v: String) = _state.update { it.copy(password = v, passwordError = null) }
    fun onConfirm(v: String) = _state.update { it.copy(confirm = v, confirmError = null) }

    fun submit() {
        val s = _state.value
        if (s.loading || s.phase != ResetPhase.Ready) return
        val pErr = Validators.password(s.password)
        val cErr = Validators.passwordConfirm(s.password, s.confirm)
        if (pErr != null || cErr != null) {
            _state.update { it.copy(passwordError = pErr, confirmError = cErr) }
            return
        }
        _state.update { it.copy(loading = true, formError = null) }
        viewModelScope.launch {
            when (val r = auth.updatePassword(s.password)) {
                is AppResult.Success -> {
                    messages.show(R.string.auth_passwordUpdated)
                    _state.update { it.copy(loading = false, done = true, password = "", confirm = "") }
                }
                is AppResult.Failure -> _state.update { it.copy(loading = false, formError = r.error.message) }
            }
        }
    }

    private companion object {
        /** The property of ResetPasswordRoute. */
        const val FRAGMENT = "fragment"
    }
}
