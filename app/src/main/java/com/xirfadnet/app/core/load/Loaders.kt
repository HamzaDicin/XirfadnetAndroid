package com.xirfadnet.app.core.load

import com.xirfadnet.app.core.network.Connectivity
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.data.model.Page
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.TimeSource

/** Makes the loaders of a page; they all follow the same network state and changes. */
@Singleton
class Loaders internal constructor(
    private val online: StateFlow<Boolean>,
    private val changes: Changes,
    private val clock: TimeSource,
    private val worker: CoroutineDispatcher,
) {
    @Inject constructor(connectivity: Connectivity, changes: Changes) : this(connectivity.online, changes, PhoneClock, Dispatchers.Default)

    /** One thing. [seen] is what another page already knows of it, [saved] the copy on the phone. */
    fun <T : Any> one(
        scope: CoroutineScope,
        vararg topics: Topic,
        saved: Saved<T>? = null,
        seen: T? = null,
        fetch: suspend () -> AppResult<T>,
    ): Loader<T> = one(scope, topics.toSet(), saved, seen, fetch)

    fun <T : Any> one(scope: CoroutineScope, topics: Set<Topic>, saved: Saved<T>?, seen: T?, fetch: suspend () -> AppResult<T>): Loader<T> =
        Loader(scope, online, changes, topics, saved, seen, clock, worker, fetch)

    /** Asks for something once; a long answer is not read on the main thread. */
    suspend fun <T> ask(fetch: suspend () -> AppResult<T>): AppResult<T> = withContext(worker) { fetch() }

    /** A long list. [saved] gives the copy on the phone for the filters that have one. */
    @Suppress("LongParameterList")
    fun <F : Any, T : Any> pages(
        scope: CoroutineScope,
        filter: F,
        vararg topics: Topic,
        pageSize: Int,
        key: (T) -> Any,
        saved: (F) -> Saved<List<T>>? = { null },
        fetch: suspend (filter: F, offset: Int, limit: Int) -> AppResult<Page<T>>,
    ): PagedLoader<F, T> = PagedLoader(scope, online, changes, topics.toSet(), filter, saved, pageSize, key, clock, worker, fetch)
}
