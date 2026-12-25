package com.xirfadnet.app.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.xirfadnet.app.R
import com.xirfadnet.app.core.load.Pages
import com.xirfadnet.app.core.result.AppError
import com.xirfadnet.app.core.ui.asString
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.siteColors
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

private const val STARTS_WITHIN_MS = 500L

/** Loads again when the page is pulled down. The ring turns only for that, not when a page refreshes by itself. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PullToReload(loading: Boolean, onRefresh: () -> Unit, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    var pulled by remember { mutableStateOf(false) }
    val busy by rememberUpdatedState(loading)
    LaunchedEffect(pulled) {
        if (pulled) {
            withTimeoutOrNull(STARTS_WITHIN_MS) { snapshotFlow { busy }.first { it } }
            snapshotFlow { busy }.first { !it }
            pulled = false
        }
    }
    val state = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = pulled,
        onRefresh = {
            pulled = true
            onRefresh()
        },
        modifier = modifier.fillMaxSize(),
        state = state,
        indicator = {
            PullToRefreshDefaults.Indicator(
                state, pulled, Modifier.align(Alignment.TopCenter), containerColor = siteColors.card, color = siteColors.primary,
            )
        },
        content = content,
    )
}

/** A page that scrolls as a whole and is loaded again when it is pulled down. */
@Composable
fun ScrollPage(
    loading: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    scroll: ScrollState = rememberScrollState(),
    padding: PaddingValues = DetailPadding,
    content: @Composable ColumnScope.() -> Unit,
) {
    PullToReload(loading, onRefresh, modifier) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(padding), content = content)
    }
}

/** Padding of a page that starts with a [BackButton]. */
val DetailPadding = PaddingValues(top = 16.dp, bottom = 40.dp)

/** Above content that is still shown although it could not be refreshed. */
@Composable
fun RefreshFailed(error: AppError, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(Lucide.AlertTriangle, contentDescription = null, tint = siteColors.danger, modifier = Modifier.size(16.dp))
        Text(error.message.asString(), style = MaterialTheme.typography.bodyMedium, color = siteColors.mutedText, modifier = Modifier.weight(1f))
        XnButton(stringResource(R.string.common_retry), onRetry, kind = ButtonKind.Outline, size = ButtonSize.Small)
    }
}

/** "24 results", with a button that clears the filters as long as there are any, and what a page adds at the [end]. */
@Composable
fun ResultsLine(total: Long?, onClear: (() -> Unit)?, modifier: Modifier = Modifier, end: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            total?.toInt()?.let { pluralStringResource(R.plurals.common_results, it, it) }.orEmpty(),
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = siteColors.mutedText,
            modifier = Modifier.weight(1f).semantics {
                heading()
                liveRegion = LiveRegionMode.Polite
            },
        )
        onClear?.let { XnButton(stringResource(R.string.filters_clear), it, kind = ButtonKind.Ghost, size = ButtonSize.Small, icon = Lucide.Close) }
        end?.invoke()
    }
}

private const val AHEAD = 4

/**
 * A long list that loads its next rows a little before the user gets to them. [header] is the title and the filters.
 * Rows that were loaded stay on the screen while they are refreshed and when that fails; the grey placeholders are only
 * there as long as there is nothing to show.
 */
@Composable
fun <T : Any> PagedRows(
    pages: Pages<T>,
    key: (T) -> Any,
    onRefresh: () -> Unit,
    onMore: () -> Unit,
    empty: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    header: LazyListScope.() -> Unit = {},
    footer: LazyListScope.() -> Unit = {},
    row: @Composable (T) -> Unit,
) {
    PullToReload(pages.loading, onRefresh, modifier) {
        LazyColumn(Modifier.fillMaxSize(), state, contentPadding = PagePadding) {
            header()
            if (pages.items.isNotEmpty()) {
                pages.error?.let { item("refresh failed") { RefreshFailed(it, onRefresh, Modifier.gutter().padding(bottom = 16.dp)) } }
                ruledItems(pages.items, key) { row(it) }
                if (pages.loadingMore || pages.moreError != null) item("more") { NextRows(pages.moreError, onMore) }
            } else {
                item("nothing") {
                    when {
                        pages.loading -> RowSkeletons(count = 6)
                        pages.error != null -> ErrorState(onRefresh, Modifier.gutter(), pages.error)
                        else -> Box(Modifier.gutter()) { empty() }
                    }
                }
            }
            footer()
        }
    }
    val more by rememberUpdatedState(onMore)
    LaunchedEffect(state, pages.items.size, pages.loading) {
        snapshotFlow { state.layoutInfo.run { (visibleItemsInfo.lastOrNull()?.index ?: 0) >= totalItemsCount - AHEAD } }
            .distinctUntilChanged()
            .filter { it }
            .collect { if (pages.items.isNotEmpty() && pages.moreError == null) more() }
    }
}

@Composable
private fun NextRows(error: AppError?, onMore: () -> Unit) {
    if (error == null) {
        Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { Spinner(24.dp) }
    } else {
        RefreshFailed(error, onMore, Modifier.gutter().padding(vertical = 20.dp))
    }
}
