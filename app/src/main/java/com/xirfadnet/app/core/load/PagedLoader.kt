package com.xirfadnet.app.core.load

import com.xirfadnet.app.core.result.AppError
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.data.model.Page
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

/** What a page knows of a long list: the [items] loaded so far, [total] of them on the server. */
data class Pages<out T>(
    val items: List<T> = emptyList(),
    val total: Long? = null,
    /** The beginning of the list is being loaded. */
    val loading: Boolean = true,
    val error: AppError? = null,
    /** The next items are being loaded. */
    val loadingMore: Boolean = false,
    val moreError: AppError? = null,
    val end: Boolean = false,
) {
    internal val hasMore get() = !loading && !end && error == null
}

/**
 * A list with a filter, loaded in pages as the user scrolls. Like [Loader] it shows a [saved] copy first, refreshes
 * by itself and keeps its items after an error. The lists of the last filters are kept, so going back is immediate.
 */
@Suppress("LongParameterList")
class PagedLoader<F : Any, T : Any>(
    private val scope: CoroutineScope,
    online: StateFlow<Boolean>,
    changes: Changes,
    topics: Set<Topic>,
    private var filter: F,
    private val saved: (F) -> Saved<List<T>>?,
    private val pageSize: Int,
    private val key: (T) -> Any,
    clock: TimeSource,
    private val worker: CoroutineDispatcher,
    private val fetch: suspend (filter: F, offset: Int, limit: Int) -> AppResult<Page<T>>,
) {
    private class Kept<T>(val pages: Pages<T>, val rows: Int, val answer: LoadTimes.Answer?)

    private val _state = MutableStateFlow(Pages<T>())
    val state: StateFlow<Pages<T>> = _state.asStateFlow()

    private val times = LoadTimes(online, changes, topics, clock)
    private val kept = object : LinkedHashMap<F, Kept<T>>() {
        override fun removeEldestEntry(eldest: Map.Entry<F, Kept<T>>) = size > KEPT_FILTERS
    }

    /** Rows received so far. Not the number of items: a row that moves while the user scrolls arrives twice. */
    private var rows = 0
    private var beginning: Job? = null
    private var beginningVersion = 0
    private var next: Job? = null

    init {
        scope.launch { times.watch(_state.subscriptionCount, ::reload) }
    }

    /** Changes the filter; its list is shown at once when it was loaded before. */
    fun show(filter: F) {
        if (filter == this.filter) return
        if (times.answer != null) kept[this.filter] = Kept(_state.value.copy(loading = false, loadingMore = false), rows, times.answer)
        beginning?.cancel()
        next?.cancel()
        this.filter = filter
        val before = kept.remove(filter)
        _state.value = before?.pages ?: Pages()
        rows = before?.rows ?: 0
        times.restore(before?.answer)
        if (before == null || times.version() != before.answer?.version) reload()
    }

    /** The user asks for the newest items: the list starts again from its first page. */
    fun refresh() = load(pageSize)

    /** Refreshes without losing the place in the list: everything loaded so far is asked for again, in one request. */
    private fun reload() {
        if (rows <= MAX_RELOAD) load(maxOf(rows, pageSize))
    }

    private fun load(limit: Int) {
        val version = times.version()
        if (beginning?.isActive == true && beginningVersion == version) return
        beginning?.cancel()
        next?.cancel()
        beginningVersion = version
        beginning = scope.launch {
            val filter = filter
            _state.update { it.copy(loading = true, loadingMore = false) }
            val copy = saved(filter)
            if (_state.value.items.isEmpty() && copy != null) {
                val items = withContext(worker) { copy.read() }.orEmpty().distinctBy(key)
                _state.update { it.copy(items = items) }
            }
            when (val result = withContext(worker) { fetch(filter, 0, limit) }) {
                is AppResult.Success -> {
                    val page = result.value
                    times.loaded(version)
                    rows = page.rows.size
                    _state.value = Pages(page.rows.distinctBy(key), page.total, loading = false, end = isEnd(page))
                    withContext(worker) { copy?.write(page.rows.take(pageSize)) }
                }
                is AppResult.Failure -> {
                    times.missing()
                    _state.update { it.copy(loading = false, error = result.error) }
                }
            }
        }
    }

    /** Loads the next page; does nothing while something is loading, after the end, or without a beginning. */
    fun more() {
        if (!_state.value.hasMore || next?.isActive == true) return
        next = scope.launch {
            _state.update { it.copy(loadingMore = true, moreError = null) }
            when (val result = withContext(worker) { fetch(filter, rows, pageSize) }) {
                is AppResult.Success -> {
                    val page = result.value
                    rows += page.rows.size
                    _state.update {
                        it.copy(items = (it.items + page.rows).distinctBy(key), total = page.total, loadingMore = false, end = isEnd(page))
                    }
                }
                is AppResult.Failure -> _state.update { it.copy(loadingMore = false, moreError = result.error) }
            }
        }
    }

    private fun isEnd(page: Page<T>) = page.rows.isEmpty() || rows >= page.total

    /** Shows a [change] of the user at once, before the server has confirmed it. */
    fun update(change: (List<T>) -> List<T>) = _state.update { it.copy(items = change(it.items)) }

    private companion object {
        const val KEPT_FILTERS = 10

        /** Someone who scrolled further than this many rows is not interrupted by a refresh. */
        const val MAX_RELOAD = 100
    }
}
