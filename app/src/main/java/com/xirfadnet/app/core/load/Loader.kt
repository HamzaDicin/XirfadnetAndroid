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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.time.TimeSource

/** A copy of something loaded before, kept on the phone. */
interface Saved<T> {
    suspend fun read(): T?
    suspend fun write(value: T)
}

/** What a page knows of one thing it shows. With a [value], a page goes on showing it while [loading] and after an [error]. */
data class Loaded<out T>(val value: T? = null, val loading: Boolean = true, val error: AppError? = null)

/** The same for a [part] of the value, or for something made of it. */
fun <A : Any, B : Any> Loaded<A>.map(part: (A) -> B): Loaded<B> = Loaded(value?.let(part), loading, error)

/**
 * One thing a page loads. It is there at once when it was [seen] in a list or [saved] on the phone, and it is
 * refreshed by itself while a page shows it (see [LoadTimes]). An error leaves what is already shown, unless the server
 * says that it does not exist or is not for this user. What the user changes shows at once ([change]).
 *
 * To be used on the main thread. The changes given to it must have the same result when they are applied twice.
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

    /** What the server has told; [state] is this with the changes that are still on their way. */
    private var known = Loaded(seen)
    private val onTheirWay = mutableListOf<(T) -> T>()
    private val oneByOne = Mutex()

    /** Changes confirmed while something is being loaded: the answer may be from before them. */
    private val confirmedMeanwhile = mutableListOf<(T) -> T>()

    init {
        scope.launch { times.watch(_state.subscriptionCount, ::refresh) }
    }

    /**
     * Asks the server again, unless that is already happening. What changes meanwhile is asked for after the answer: if
     * every change started it over, changes that keep coming would leave a page empty on a slow connection.
     */
    fun refresh() {
        if (running?.isActive == true) return
        running = scope.launch {
            do {
                val version = times.version()
                load(version)
            } while (version != times.version() && _state.subscriptionCount.value > 0)
        }
    }

    private suspend fun load(version: Int) {
        confirmedMeanwhile.clear()
        show(known.copy(loading = true))
        if (known.value == null) {
            val copy = withContext(worker) { saved?.read() }
            if (copy != null) show(known.copy(value = known.value ?: copy))
        }
        when (val result = withContext(worker) { fetch() }) {
            is AppResult.Success -> {
                times.loaded(version)
                val value = confirmedMeanwhile.appliedTo(result.value)
                show(Loaded(value, loading = false))
                withContext(worker) { saved?.write(value) }
            }
            is AppResult.Failure -> {
                times.missing()
                val gone = result.error.kind == ErrorKind.Forbidden || result.error.kind == ErrorKind.NotFound
                show(Loaded(known.value.takeUnless { gone }, loading = false, error = result.error))
            }
        }
    }

    private fun show(known: Loaded<T>) {
        this.known = known
        _state.value = known.copy(value = known.value?.let(onTheirWay::appliedTo))
    }

    /**
     * Shows a [change] of the user at once, while [send] tells the server, and takes it back when the server refuses.
     * Several changes are sent one after the other, so that the last one counts.
     */
    suspend fun <A> change(change: (T) -> T, send: suspend () -> AppResult<A>): AppResult<A> {
        onTheirWay += change
        show(known)
        var result: AppResult<A>? = null
        try {
            return oneByOne.withLock { send() }.also { result = it }
        } finally {
            onTheirWay -= change
            if (result is AppResult.Success) confirm(change) else show(known)
            withContext(worker) { known.value?.let { saved?.write(it) } }
        }
    }

    /**
     * Shows a [change] that the server has confirmed already, or told in another way. As long as nothing is known yet,
     * the change is made to [start], if there is one.
     */
    suspend fun update(start: T? = null, change: (T) -> T) {
        confirm(change, start)
        withContext(worker) { known.value?.let { saved?.write(it) } }
    }

    private fun confirm(change: (T) -> T, start: T? = null) {
        if (running?.isActive == true) confirmedMeanwhile += change
        show(known.copy(value = (known.value ?: start)?.let(change)))
    }
}

/** [first] after all these changes. */
internal fun <T> List<(T) -> T>.appliedTo(first: T): T = fold(first) { value, change -> change(value) }
