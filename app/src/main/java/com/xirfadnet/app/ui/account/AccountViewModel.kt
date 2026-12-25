package com.xirfadnet.app.ui.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xirfadnet.app.core.load.Loader
import com.xirfadnet.app.core.load.PagedLoader
import com.xirfadnet.app.core.load.Saved
import com.xirfadnet.app.core.load.Topic
import com.xirfadnet.app.core.load.WHILE_SHOWN
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.ui.Toasts
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.data.auth.user
import com.xirfadnet.app.data.db.UserCopies
import com.xirfadnet.app.data.model.Page
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.ui.PageTools
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

/**
 * A page of whoever is logged in. It is only opened while somebody is, and closed when they leave (see `accountPage`
 * in the navigation), so its user never changes.
 */
abstract class AccountViewModel(private val tools: PageTools) : ViewModel() {
    protected val userId: String = tools.auth.state.value.user?.userId.orEmpty()

    /** What this user saw last. */
    protected val copies: UserCopies = tools.cache.of(userId)

    /** The trades and places. */
    val reference: StateFlow<ReferenceData> = tools.reference.data.stateIn(viewModelScope, WHILE_SHOWN, ReferenceData())

    /** Short messages about what was done or refused; they are shown elsewhere when the page was left meanwhile. */
    val messages = Toasts(tools.notices.messages)

    protected fun <T : Any> load(vararg topics: Topic, saved: Saved<T>? = null, seen: T? = null, fetch: suspend () -> AppResult<T>): Loader<T> =
        tools.loaders.one(viewModelScope, topics.toSet(), saved, seen, fetch)

    /** A long list of the user, loaded in pages of [size] while they scroll. */
    protected fun <T : Any> pages(
        topic: Topic, size: Int, key: (T) -> Any, saved: Saved<List<T>>, fetch: suspend (offset: Int, limit: Int) -> AppResult<Page<T>>,
    ): PagedLoader<Unit, T> =
        tools.loaders.pages(viewModelScope, Unit, topic, pageSize = size, key = key, saved = { saved }) { _, offset, limit -> fetch(offset, limit) }

    protected suspend fun <T> ask(fetch: suspend () -> AppResult<T>): AppResult<T> = tools.loaders.ask(fetch)

    /** Says that something was [done], and has the pages that show these [topics] load again; or says why it was not done. */
    protected fun AppResult<*>.tell(done: UiText, vararg topics: Topic) {
        messages.show(this, done)
        if (this is AppResult.Success) tools.changes.announce(topics.toSet())
    }

    /** The same without a word about success. */
    protected fun AppResult<*>.announce(vararg topics: Topic) {
        if (this is AppResult.Success) tools.changes.announce(topics.toSet())
    }
}
