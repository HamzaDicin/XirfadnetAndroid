package com.xirfadnet.app.ui.admin

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import com.xirfadnet.app.core.load.finish
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.core.ui.kept
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable

/** What is typed in a sheet; nothing when it is closed. */
@Serializable
private data class Opened<T>(val form: T? = null)

/**
 * A form in a sheet of a [page]. The sheet stays open until the server has what was typed, and says itself why it was
 * refused: a message at the bottom of the page would be behind it. What is typed is still there when Android closes the
 * app; it is kept under this [key].
 */
class SheetForm<T : Any>(
    private val page: ViewModel,
    handle: SavedStateHandle,
    key: String,
    serializer: KSerializer<T>,
    /** The mistakes in the fields: field → message. */
    private val check: (T) -> Map<String, Int> = { emptyMap() },
) {
    data class State<T>(
        val form: T? = null,
        /** It is being sent: the fields and buttons wait. */
        val sending: Boolean = false,
        val errors: Map<String, Int> = emptyMap(),
        /** Why it was refused. */
        val error: UiText? = null,
    )

    private val kept = handle.kept(key, Opened(), Opened.serializer(serializer))
    private val _state = MutableStateFlow(State(kept.value.form))
    val state: StateFlow<State<T>> = _state.asStateFlow()

    fun open(form: T) = show(State(form))

    fun close() {
        if (!_state.value.sending) show(State())
    }

    /** A mistake goes away as it is corrected. */
    fun edit(change: (T) -> T) {
        val now = _state.value
        val form = now.form?.takeUnless { now.sending }?.let(change) ?: return
        show(State(form, errors = if (now.errors.isEmpty()) now.errors else check(form)))
    }

    fun refuse(why: UiText) {
        if (!_state.value.sending) show(_state.value.copy(error = why))
    }

    /** Sends the form, once, and closes the sheet when that is done. */
    fun send(send: suspend (T) -> AppResult<*>) {
        val now = _state.value
        val form = now.form?.takeUnless { now.sending } ?: return
        val errors = check(form)
        show(State(form, sending = errors.isEmpty(), errors = errors))
        if (errors.isNotEmpty()) return
        page.finish {
            val result = send(form)
            show(if (result is AppResult.Failure) State(form, error = result.error.message) else State())
        }
    }

    private fun show(state: State<T>) {
        kept.value = Opened(state.form)
        _state.value = state
    }
}
