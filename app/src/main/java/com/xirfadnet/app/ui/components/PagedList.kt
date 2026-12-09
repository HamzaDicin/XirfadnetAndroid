package com.xirfadnet.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.itemKey
import com.xirfadnet.app.R
import com.xirfadnet.app.core.paging.PageLoadException

/**
 * An infinitely scrolling list (replaces the website's numbered pages, same order and page size):
 * [header] (filters), the "N results" line, then cards, with skeletons, empty, error and
 * load-more states and pull to refresh.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T : Any> PagedList(
    items: LazyPagingItems<T>,
    total: Long?,
    key: (T) -> Any,
    modifier: Modifier = Modifier,
    header: LazyListScope.() -> Unit = {},
    empty: @Composable () -> Unit,
    card: @Composable (T) -> Unit,
) {
    val refresh = items.loadState.refresh
    PullToRefreshBox(
        isRefreshing = refresh is LoadState.Loading && items.itemCount > 0,
        onRefresh = { items.refresh() },
        modifier = modifier.fillMaxSize(),
    ) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            header()
            when {
                refresh is LoadState.Loading && items.itemCount == 0 -> item { CardSkeletons() }
                refresh is LoadState.Error && items.itemCount == 0 -> item {
                    ErrorState(onRetry = { items.retry() }, error = (refresh.error as? PageLoadException)?.error)
                }
                refresh is LoadState.NotLoading && items.itemCount == 0 -> item { empty() }
                else -> {
                    if (total != null) {
                        item {
                            Text(
                                pluralStringResource(R.plurals.common_results, total.toInt(), total.toInt()),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    items(count = items.itemCount, key = items.itemKey(key)) { index -> items[index]?.let { card(it) } }
                    item { LoadMoreFooter(items) }
                }
            }
        }
    }
}

@Composable
private fun <T : Any> LoadMoreFooter(items: LazyPagingItems<T>) {
    when (items.loadState.append) {
        is LoadState.Loading -> Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        is LoadState.Error -> Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.app_loadMoreError), style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = { items.retry() }) { Text(stringResource(R.string.common_retry)) }
        }
        is LoadState.NotLoading -> Unit
    }
}
