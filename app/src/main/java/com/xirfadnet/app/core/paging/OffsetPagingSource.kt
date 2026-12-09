package com.xirfadnet.app.core.paging

import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.xirfadnet.app.core.result.AppError
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.data.model.Page

/** The failure a page load ended with, so the UI can show its translated message. */
class PageLoadException(val error: AppError) : Exception(error.kind.name)

/**
 * Pages a `range(from, to)` + `count: exact` query (the website's numbered pages) as an
 * infinite list. [onTotal] receives the total count for the "N results" line.
 */
class OffsetPagingSource<T : Any>(
    private val load: suspend (offset: Int, limit: Int) -> AppResult<Page<T>>,
    private val onTotal: (Long) -> Unit = {},
) : PagingSource<Int, T>() {
    override fun getRefreshKey(state: PagingState<Int, T>): Int? = null

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, T> {
        val offset = params.key ?: 0
        return when (val r = load(offset, params.loadSize)) {
            is AppResult.Failure -> LoadResult.Error(PageLoadException(r.error))
            is AppResult.Success -> {
                val page = r.value
                if (offset == 0) onTotal(page.total)
                val next = offset + page.rows.size
                LoadResult.Page(
                    data = page.rows,
                    prevKey = null,
                    nextKey = if (page.rows.isEmpty() || next >= page.total) null else next,
                )
            }
        }
    }
}
