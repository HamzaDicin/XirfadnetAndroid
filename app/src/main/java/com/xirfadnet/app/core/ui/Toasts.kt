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

/** A short message about what was [done], or why it was not. */
data class Toast(val text: UiText, val done: Boolean)

/**
 * Short messages of a page about what was done or refused, shown once at the top of the screen (the website's
 * toasts). When the page is not open any more they go [elsewhere].
 */
class Toasts(
    private val elsewhere: Toasts? = null,
    private val sent: MutableSharedFlow<Toast> = MutableSharedFlow(extraBufferCapacity = 4),
) : Flow<Toast> by sent {
    /** Whether the page is open. */
    val heard: Boolean get() = sent.subscriptionCount.value > 0

    private fun show(toast: Toast) {
        if (elsewhere != null && !heard) elsewhere.show(toast) else sent.tryEmit(toast)
    }

    /** Something was done. */
    fun done(what: UiText) = show(Toast(what, done = true))

    fun done(@StringRes what: Int) = done(UiText.Res(what))

    /** Something was not done. */
    fun refused(why: UiText) = show(Toast(why, done = false))

    /** What was [done], or why it was not. */
    fun show(result: AppResult<*>, @StringRes done: Int) = show(result, UiText.Res(done))

    fun show(result: AppResult<*>, done: UiText) = if (result is AppResult.Failure) refused(result.error.message) else done(done)
}

/** Messages about work whose page was left meanwhile: they are shown wherever the user is by then. */
@Singleton
class Notices @Inject constructor() {
    val messages = Toasts()
}

/** Passes the messages of a page to [show] while the page is there. */
@Composable
fun ShowToasts(toasts: Flow<Toast>, show: (message: String, done: Boolean) -> Unit) {
    val context = LocalContext.current
    val current by rememberUpdatedState(show)
    LaunchedEffect(toasts) { toasts.collect { current(it.text.resolve(context), it.done) } }
}
