package com.xirfadnet.app.core.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import com.xirfadnet.app.core.result.AppResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Short messages of a page about what was done or refused, shown once at the bottom of the screen (the website's
 * toasts). When the page is not open any more they go [elsewhere].
 */
class Toasts(
    private val elsewhere: Toasts? = null,
    private val sent: MutableSharedFlow<UiText> = MutableSharedFlow(extraBufferCapacity = 4),
) : Flow<UiText> by sent {
    /** Whether the page is open. */
    val heard: Boolean get() = sent.subscriptionCount.value > 0

    fun show(text: UiText) {
        if (elsewhere != null && !heard) elsewhere.show(text) else sent.tryEmit(text)
    }

    fun show(@StringRes id: Int) = show(UiText.Res(id))

    /** [done], or why it was not done. */
    fun show(result: AppResult<*>, @StringRes done: Int) = show(result, UiText.Res(done))

    fun show(result: AppResult<*>, done: UiText) = show(if (result is AppResult.Failure) result.error.message else done)
}

/** Messages about work whose page was left meanwhile: they are shown wherever the user is by then. */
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
