package com.xirfadnet.app.core.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Short messages of a page about what was done or refused, shown once at the bottom of the screen (the website's toasts). */
class Toasts(private val sent: MutableSharedFlow<UiText> = MutableSharedFlow(extraBufferCapacity = 4)) : Flow<UiText> by sent {
    fun show(text: UiText) {
        sent.tryEmit(text)
    }

    fun show(@StringRes id: Int) = show(UiText.Res(id))
}

/** Messages of work that goes on after its page was left: they are shown wherever the user is by then. */
@Singleton
class Notices @Inject constructor() {
    val messages = Toasts()
}

/** Passes the messages of a page to [show] while the page is there. */
@Composable
fun ShowToasts(toasts: Flow<UiText>, show: (String) -> Unit) {
    val context = LocalContext.current
    val current by rememberUpdatedState(show)
    LaunchedEffect(toasts) { toasts.collect { current(it.resolve(context)) } }
}
