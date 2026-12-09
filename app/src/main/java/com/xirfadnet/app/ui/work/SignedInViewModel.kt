package com.xirfadnet.app.ui.work

import androidx.lifecycle.ViewModel
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.data.auth.AuthRepository
import com.xirfadnet.app.data.auth.AuthState
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first

/** Base of the dashboard screens: the signed-in user and one-off messages (the website's toasts). */
abstract class SignedInViewModel(protected val auth: AuthRepository) : ViewModel() {
    private val _messages = MutableSharedFlow<UiText>(extraBufferCapacity = 4)
    val messages: SharedFlow<UiText> = _messages.asSharedFlow()

    protected suspend fun user(): AuthState.SignedIn = auth.state.filterIsInstance<AuthState.SignedIn>().first()

    protected fun show(text: UiText) {
        _messages.tryEmit(text)
    }
}
