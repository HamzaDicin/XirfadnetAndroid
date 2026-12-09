package com.xirfadnet.app.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.core.validation.Validators
import com.xirfadnet.app.data.auth.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LoginUiState(
    val login: String = "",
    val password: String = "",
    val loginError: Int? = null,
    val passwordError: Int? = null,
    val formError: UiText? = null,
    val loading: Boolean = false,
    val done: Boolean = false,
)

@HiltViewModel
class LoginViewModel @Inject constructor(private val auth: AuthRepository) : ViewModel() {
    private val _state = MutableStateFlow(LoginUiState())
    val state: StateFlow<LoginUiState> = _state.asStateFlow()

    fun onLogin(v: String) = _state.update { it.copy(login = v, loginError = null) }
    fun onPassword(v: String) = _state.update { it.copy(password = v, passwordError = null) }

    fun submit() {
        val s = _state.value
        if (s.loading) return
        val loginError = Validators.phoneOrEmail(s.login)
        val passwordError = Validators.required(s.password)
        if (loginError != null || passwordError != null) {
            _state.update { it.copy(loginError = loginError, passwordError = passwordError) }
            return
        }
        _state.update { it.copy(loading = true, formError = null) }
        viewModelScope.launch {
            when (val r = auth.signIn(s.login, s.password)) {
                is AppResult.Success -> _state.update { it.copy(loading = false, done = true) }
                is AppResult.Failure -> _state.update { it.copy(loading = false, formError = r.error.message) }
            }
        }
    }
}
