package com.xirfadnet.app.ui.admin

import androidx.lifecycle.viewModelScope
import com.xirfadnet.app.core.load.PagedLoader
import com.xirfadnet.app.core.load.Pages
import com.xirfadnet.app.core.load.Saved
import com.xirfadnet.app.core.load.Topic
import com.xirfadnet.app.core.load.finish
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.result.onSuccess
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.data.admin.ADMIN_PAGE
import com.xirfadnet.app.data.model.Page
import com.xirfadnet.app.ui.PageTools
import com.xirfadnet.app.ui.account.AccountViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A page of the admin area. It is only opened for users who are admins (see `adminPage` in the navigation). */
abstract class AdminViewModel(private val tools: PageTools) : AccountViewModel(tools) {
    private val _busy = MutableStateFlow<Set<String>>(emptySet())

    /** The rows something is being done with: their buttons wait. */
    val busy: StateFlow<Set<String>> = _busy.asStateFlow()

    /** Does something with the row [id]. A second tap on a slow connection does not do it twice, or take it back. */
    protected fun once(id: String, block: suspend () -> Unit) {
        if (id in _busy.value) return
        _busy.update { it + id }
        finish {
            try {
                block()
            } finally {
                _busy.update { it - id }
            }
        }
    }

    /**
     * For what was sent from a sheet: says that it is [done] and has these [topics] loaded again. The sheet says itself why
     * something was refused; only when the page was left meanwhile it is said elsewhere.
     */
    protected fun <T> AppResult<T>.told(done: UiText, vararg topics: Topic): AppResult<T> {
        if (this is AppResult.Success || !messages.heard) messages.show(this, done)
        if (this is AppResult.Success) tools.changes.announce(topics.toSet())
        return this
    }

    /** A long list; [belongs] tells whether a row is among those of a filter or tab. */
    @Suppress("LongParameterList")
    protected fun <F : Any, T : Any> rows(
        chosen: MutableStateFlow<F>,
        topic: Topic,
        id: (T) -> String,
        saved: (F) -> Saved<List<T>>?,
        belongs: (F, T) -> Boolean = { _, _ -> true },
        fetch: suspend (filter: F, offset: Int, limit: Int) -> AppResult<Page<T>>,
    ): AdminRows<F, T> {
        val pages = tools.loaders.pages(viewModelScope, chosen.value, topic, pageSize = ADMIN_PAGE, key = id, saved = saved, fetch = fetch)
        return AdminRows(viewModelScope, chosen, pages, id, belongs)
    }
}

/**
 * One of the long lists of the admin area, with the filter or tab chosen in it. What is done with a row shows at once,
 * but the row leaves its tab only when the server has it: until then a tap meant for it cannot hit the one that moves up.
 */
class AdminRows<F : Any, T : Any>(
    scope: CoroutineScope,
    private val chosen: MutableStateFlow<F>,
    private val pages: PagedLoader<F, T>,
    private val id: (T) -> String,
    private val belongs: (F, T) -> Boolean,
) {
    val filter: StateFlow<F> = chosen.asStateFlow()
    val state: StateFlow<Pages<T>> = pages.state

    init {
        scope.launch { chosen.collect(pages::show) }
    }

    fun choose(change: (F) -> F) = chosen.update(change)

    fun refresh() = pages.refresh()

    fun more() = pages.more()

    /** Changes the rows [which] fit, while [send] tells the server. */
    suspend fun <A> change(which: (T) -> Boolean, change: (T) -> T, send: suspend () -> AppResult<A>): AppResult<A> =
        pages.change({ rows -> rows.map { if (which(it)) change(it) else it } }, send)
            .onSuccess { pages.update { filter, rows -> rows.filter { belongs(filter, it) } } }

    suspend fun <A> change(row: T, change: (T) -> T, send: suspend () -> AppResult<A>): AppResult<A> = change({ id(it) == id(row) }, change, send)

    /** Takes a row away, while [send] tells the server; it comes back when the server refuses. */
    suspend fun <A> remove(row: T, send: suspend () -> AppResult<A>): AppResult<A> =
        pages.change({ rows -> rows.filterNot { id(it) == id(row) } }, send)
}
