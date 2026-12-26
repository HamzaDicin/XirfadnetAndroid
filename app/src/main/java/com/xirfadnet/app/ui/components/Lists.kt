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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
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
import com.xirfadnet.app.core.load.Loaded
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
val DetailPadding = PaddingValues(top = 24.dp, bottom = 40.dp)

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

/** "24 results" and, as long as there are filters, the button that clears them: at the other end of the line or right beside it ([together]). */
@Composable
fun ResultsLine(total: Long?, onClear: (() -> Unit)?, modifier: Modifier = Modifier, together: Boolean = false) {
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (together) Arrangement.spacedBy(8.dp) else Arrangement.SpaceBetween,
    ) {
        Text(
            total?.toInt()?.let { pluralStringResource(R.plurals.common_results, it, it) }.orEmpty(),
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = siteColors.mutedText,
            modifier = Modifier.weight(1f, fill = false).semantics {
                heading()
                liveRegion = LiveRegionMode.Polite
            },
        )
        onClear?.let {
            XnButton(
                stringResource(R.string.filters_clear), it, if (together) Modifier else Modifier.outdent(Alignment.End),
                kind = ButtonKind.Ghost, size = ButtonSize.Small, icon = Lucide.Close,
            )
        }
    }
}

private const val AHEAD = 4

/**
 * A long list that loads its next rows a little before the user gets to them. [header] is the title and the filters.
 * Rows that were loaded stay on the screen while they are refreshed and when that fails; the grey placeholders are only
 * there as long as there is nothing to show. There are lines between them if they are [ruled].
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
    ruled: Boolean = true,
    padding: PaddingValues = PagePadding,
    header: LazyListScope.() -> Unit = {},
    footer: LazyListScope.() -> Unit = {},
    row: @Composable (T) -> Unit,
) {
    PullToReload(pages.loading, onRefresh, modifier) {
        LazyColumn(Modifier.fillMaxSize(), state, contentPadding = padding) {
            header()
            loadedItems("rows", Loaded(pages.items.ifEmpty { null }, pages.loading, pages.error), key, onRefresh, empty, ruled, row = row)
            if (pages.items.isNotEmpty() && (pages.loadingMore || pages.moreError != null)) item("more") { NextRows(pages.moreError, onMore) }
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

/**
 * A list that comes in one piece. As long as it is not there, there are grey placeholders; rows that were loaded stay
 * on the screen while they are refreshed and when that fails.
 */
@Composable
fun <T : Any> LoadedRows(
    rows: Loaded<List<T>>,
    key: (T) -> Any,
    onRefresh: () -> Unit,
    empty: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    loading: Boolean = rows.loading,
    padding: PaddingValues = PagePadding,
    ruled: Boolean = true,
    header: LazyListScope.() -> Unit = {},
    row: @Composable (T) -> Unit,
) {
    PullToReload(loading, onRefresh, modifier) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
            header()
            loadedItems("rows", rows, key, onRefresh, empty, ruled, row = row)
        }
    }
}

/** The rows of one of the lists of a page, or what is known instead of them; its [name] tells it from the others. */
fun <T : Any> LazyListScope.loadedItems(
    name: String,
    rows: Loaded<List<T>>,
    key: (T) -> Any,
    onRefresh: () -> Unit,
    empty: @Composable () -> Unit,
    ruled: Boolean = true,
    placeholders: Int = 6,
    row: @Composable (T) -> Unit,
) {
    val items = rows.value.orEmpty()
    if (items.isEmpty()) {
        item("no $name") {
            when {
                rows.loading && (rows.value == null || rows.error != null) ->
                    if (ruled) RowSkeletons(count = placeholders) else CardSkeletons(Modifier.gutter())
                rows.error != null -> ErrorState(onRefresh, Modifier.gutter(), rows.error)
                else -> Box(Modifier.gutter()) { empty() }
            }
        }
    } else {
        rows.error?.let { item("failed $name") { RefreshFailed(it, onRefresh, Modifier.gutter().padding(bottom = 16.dp)) } }
        if (ruled) ruledItems(items, key) { row(it) } else items(items, key, { "row" }) { Box(Modifier.animateItem()) { row(it) } }
    }
}

/** A part of a page that loads by itself: a [placeholder] until it is there, or a line that says what is wrong. */
@Composable
fun <T : Any> Part(part: Loaded<T>, onRetry: () -> Unit, placeholder: @Composable () -> Unit, content: @Composable (T) -> Unit) {
    val value = part.value
    when {
        value != null -> content(value)
        part.loading || part.error == null -> placeholder()
        else -> RefreshFailed(part.error, onRetry)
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
