package com.xirfadnet.app.ui.auth

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.core.validation.Validators
import com.xirfadnet.app.data.auth.AuthRepository
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.ui.navigation.ResetPasswordRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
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

enum class ResetPhase { Waiting, Ready, Invalid }

data class NewPasswordUiState(
    val phase: ResetPhase = ResetPhase.Waiting,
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

    init {
        val fragment = runCatching { savedState.toRoute<ResetPasswordRoute>().fragment }.getOrNull()
        viewModelScope.launch {
            if (!fragment.isNullOrBlank()) auth.importRecoveryFragment(fragment)
            // Like the website: wait a few seconds for the recovery session, then call the link invalid.
            val signedIn = withTimeoutOrNull(SESSION_WAIT_MS) {
                auth.state.first { it is AuthState.SignedIn || (it is AuthState.SignedOut && fragment.isNullOrBlank()) }
            }
            _state.update { it.copy(phase = if (signedIn is AuthState.SignedIn) ResetPhase.Ready else ResetPhase.Invalid) }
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
                is AppResult.Success -> _state.update { it.copy(loading = false, done = true, password = "", confirm = "") }
                is AppResult.Failure -> _state.update { it.copy(loading = false, formError = r.error.message) }
            }
        }
    }

    companion object {
        const val SESSION_WAIT_MS = 4_000L
    }
}
