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
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
 * by itself, keeps its items after an error and shows at once what the user changes. The lists of the last filters are
 * kept, so going back is immediate.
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
    private class Kept<T>(val pages: Pages<T>, val rows: Int, val answer: LoadTimes.Answer?) {
        fun after(change: (List<T>) -> List<T>): Kept<T> {
            val items = change(pages.items)
            val added = items.size - pages.items.size
            return Kept(pages.copy(items = items, total = pages.total?.plus(added)), rows + added, answer)
        }
    }

    private val _state = MutableStateFlow(Pages<T>())
    val state: StateFlow<Pages<T>> = _state.asStateFlow()

    private val times = LoadTimes(online, changes, topics, clock)
    private val kept = object : LinkedHashMap<F, Kept<T>>() {
        override fun removeEldestEntry(eldest: Map.Entry<F, Kept<T>>) = size > KEPT_FILTERS
    }

    /** Rows received so far. Not the number of items: a row that moves while the user scrolls arrives twice. */
    private var rows = 0
    private var beginning: Job? = null
    private var next: Job? = null

    /** What the server has told; [state] is this with the changes that are still on their way. */
    private var known = Pages<T>()
    private val onTheirWay = mutableListOf<(List<T>) -> List<T>>()
    private val oneByOne = Mutex()

    /** Changes confirmed while the beginning is being loaded: the answer may be from before them. */
    private val confirmedMeanwhile = mutableListOf<(List<T>) -> List<T>>()

    init {
        scope.launch { times.watch(_state.subscriptionCount, ::reload) }
    }

    /** Changes the filter; its list is shown at once when it was loaded before. */
    fun show(filter: F) {
        if (filter == this.filter) return
        if (times.answer != null) kept[this.filter] = Kept(known.copy(loading = false, loadingMore = false), rows, times.answer)
        beginning?.cancel()
        next?.cancel()
        this.filter = filter
        val before = kept.remove(filter)
        rows = before?.rows ?: 0
        show(before?.pages ?: Pages())
        times.restore(before?.answer)
        if (before == null || times.version() != before.answer?.version) reload()
    }

    /** The user asks for the newest items: the list starts again from its first page. */
    fun refresh() = load(pageSize)

    /** Refreshes without losing the place in the list: everything loaded so far is asked for again, in one request. */
    private fun reload() {
        if (rows <= MAX_RELOAD) load(maxOf(rows, pageSize))
    }

    /** What changes while the answer is on its way is asked for after it, as in [Loader.refresh]. */
    private fun load(limit: Int) {
        if (beginning?.isActive == true) return
        next?.cancel()
        beginning = scope.launch {
            do {
                val version = times.version()
                loadBeginning(version, limit)
            } while (version != times.version() && _state.subscriptionCount.value > 0)
        }
    }

    private suspend fun loadBeginning(version: Int, limit: Int) {
        val filter = filter
        confirmedMeanwhile.clear()
        show(known.copy(loading = true, loadingMore = false))
        val copy = saved(filter)
        if (known.items.isEmpty() && copy != null) {
            val items = withContext(worker) { copy.read() }.orEmpty().distinctBy(key)
            show(known.copy(items = items))
        }
        when (val result = withContext(worker) { fetch(filter, 0, limit) }) {
            is AppResult.Success -> {
                val page = result.value
                times.loaded(version)
                rows = page.rows.size
                known = Pages(page.rows.distinctBy(key), page.total, loading = false, end = isEnd(page))
                apply(confirmedMeanwhile::appliedTo)
                withContext(worker) { copy?.write(known.items.take(pageSize)) }
            }
            is AppResult.Failure -> {
                times.missing()
                show(known.copy(loading = false, error = result.error))
            }
        }
    }

    /** Loads the next page; does nothing while something is loading, after the end, or without a beginning. */
    fun more() {
        if (!known.hasMore || next?.isActive == true) return
        next = scope.launch {
            show(known.copy(loadingMore = true, moreError = null))
            when (val result = withContext(worker) { fetch(filter, rows, pageSize) }) {
                is AppResult.Success -> {
                    val page = result.value
                    rows += page.rows.size
                    show(known.copy(items = (known.items + page.rows).distinctBy(key), total = page.total, loadingMore = false, end = isEnd(page)))
                }
                is AppResult.Failure -> show(known.copy(loadingMore = false, moreError = result.error))
            }
        }
    }

    private fun isEnd(page: Page<T>) = page.rows.isEmpty() || rows >= page.total

    private fun show(known: Pages<T>) {
        this.known = known
        _state.value = known.copy(items = onTheirWay.appliedTo(known.items))
    }

    /**
     * Shows a [change] of the user at once, while [send] tells the server; see [Loader.change]. It is made in every list,
     * whatever the filter: another one may be shown by the time the server answers.
     */
    suspend fun <A> change(change: (List<T>) -> List<T>, send: suspend () -> AppResult<A>): AppResult<A> {
        onTheirWay += change
        show(known)
        var result: AppResult<A>? = null
        try {
            return oneByOne.withLock { send() }.also { result = it }
        } finally {
            onTheirWay -= change
            if (result is AppResult.Success) {
                kept.entries.forEach { it.setValue(it.value.after(change)) }
                confirm(change)
                save()
            } else {
                show(known)
            }
        }
    }

    /** Shows a [change] that the server has confirmed already, in the list of every filter. */
    suspend fun update(change: (filter: F, items: List<T>) -> List<T>) {
        kept.entries.forEach { (filter, list) -> kept[filter] = list.after { items -> change(filter, items) } }
        val shown = filter
        confirm { change(shown, it) }
        save()
    }

    /** Writes the copies on the phone. There is nothing to write yet of a list whose beginning is still to come. */
    private suspend fun save() {
        val lists = kept.mapValues { it.value.pages } + (filter to known)
        withContext(worker) {
            for ((filter, pages) in lists) {
                if (pages.items.isNotEmpty() || !pages.loading) saved(filter)?.write(pages.items.take(pageSize))
            }
        }
    }

    private fun confirm(change: (List<T>) -> List<T>) {
        if (beginning?.isActive == true) confirmedMeanwhile += change
        val rowsBefore = rows
        apply(change)
        if (next?.isActive == true && rows != rowsBefore) {
            // The next page was asked for with the old number of rows
            next?.cancel()
            next = null
            more()
        }
    }

    private fun apply(change: (List<T>) -> List<T>) {
        val items = change(known.items)
        val added = items.size - known.items.size
        rows += added
        show(known.copy(items = items, total = known.total?.plus(added)))
    }

    private companion object {
        const val KEPT_FILTERS = 10

        /** Someone who scrolled further than this many rows is not interrupted by a refresh. */
        const val MAX_RELOAD = 100
    }
}
