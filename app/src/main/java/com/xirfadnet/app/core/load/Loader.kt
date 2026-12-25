package com.xirfadnet.app.core.load

import com.xirfadnet.app.core.result.AppError
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.result.ErrorKind
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.time.TimeSource

/** A copy of something loaded before, kept on the phone. */
interface Saved<T> {
    suspend fun read(): T?
    suspend fun write(value: T)
}

/** What a page knows of one thing it shows. With a [value], a page goes on showing it while [loading] and after an [error]. */
data class Loaded<out T>(val value: T? = null, val loading: Boolean = true, val error: AppError? = null)

/**
 * One thing a page loads. It is there at once when it was [seen] in a list or [saved] on the phone, and it is
 * refreshed by itself while a page shows it (see [LoadTimes]). An error leaves what is already shown, unless the server
 * says that it does not exist or is not for this user.
 */
@Suppress("LongParameterList")
class Loader<T : Any>(
    private val scope: CoroutineScope,
    online: StateFlow<Boolean>,
    changes: Changes,
    topics: Set<Topic>,
    private val saved: Saved<T>?,
    seen: T?,
    clock: TimeSource,
    private val worker: CoroutineDispatcher,
    private val fetch: suspend () -> AppResult<T>,
) {
    private val _state = MutableStateFlow(Loaded(seen))
    val state: StateFlow<Loaded<T>> = _state.asStateFlow()

    private val times = LoadTimes(online, changes, topics, clock)
    private var running: Job? = null
    private var runningVersion = 0

    init {
        scope.launch { times.watch(_state.subscriptionCount, ::refresh) }
    }

    /** Asks the server again, unless that is already happening. */
    fun refresh() {
        val version = times.version()
        if (running?.isActive == true && runningVersion == version) return
        running?.cancel()
        runningVersion = version
        running = scope.launch { load(version) }
    }

    private suspend fun load(version: Int) {
        _state.update { it.copy(loading = true) }
        if (_state.value.value == null) {
            val copy = withContext(worker) { saved?.read() }
            if (copy != null) _state.update { it.copy(value = it.value ?: copy) }
        }
        when (val result = withContext(worker) { fetch() }) {
            is AppResult.Success -> {
                times.loaded(version)
                _state.value = Loaded(result.value, loading = false)
                withContext(worker) { saved?.write(result.value) }
            }
            is AppResult.Failure -> {
                times.missing()
                val gone = result.error.kind == ErrorKind.Forbidden || result.error.kind == ErrorKind.NotFound
                _state.update { Loaded(it.value.takeUnless { gone }, loading = false, error = result.error) }
            }
        }
    }

    /** Shows a [change] of the user at once, before the server has confirmed it. */
    fun update(change: (T) -> T) {
        val changed = change(_state.value.value ?: return)
        _state.update { it.copy(value = changed) }
        scope.launch(worker) { saved?.write(changed) }
    }
}
