package com.xirfadnet.app.ui.workers

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.data.market.WorkerFilter
import com.xirfadnet.app.data.market.WorkerSort
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.ui.components.ButtonKind
import com.xirfadnet.app.ui.components.CheckRow
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.LocationPicker
import com.xirfadnet.app.ui.components.PageHeader
import com.xirfadnet.app.ui.components.PagedRows
import com.xirfadnet.app.ui.components.Picker
import com.xirfadnet.app.ui.components.PickerOption
import com.xirfadnet.app.ui.components.ResultsLine
import com.xirfadnet.app.ui.components.TradePicker
import com.xirfadnet.app.ui.components.WorkerCard
import com.xirfadnet.app.ui.components.XnButton
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.components.gutter
import com.xirfadnet.app.ui.navigation.Navigator
import com.xirfadnet.app.ui.navigation.WorkerDetailRoute
import com.xirfadnet.app.ui.theme.Lucide

/** Choices of the website's filters. */
val MIN_YEARS_OPTIONS = listOf(1, 3, 5, 10)
val MIN_RATING_OPTIONS = listOf(3.0, 4.0, 4.5)

/** The directory of workers with its filters (Workers.tsx). */
@Composable
fun WorkersScreen(nav: Navigator, viewModel: WorkersViewModel = hiltViewModel()) {
    val pages by viewModel.workers.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val ref by viewModel.reference.collectAsStateWithLifecycle()
    PagedRows(
        pages, { it.id }, viewModel::refresh, viewModel::more,
        header = {
            item("title") { PageHeader(stringResource(R.string.workers_title), Modifier.gutter(), stringResource(R.string.workers_subtitle)) }
            item("filters") { Filters(filter, ref, viewModel) }
            item("results") { Results(pages.total, filter, { order -> viewModel.update { it.copy(sort = order) } }, viewModel::clear) }
        },
        empty = {
            EmptyState(
                stringResource(R.string.workers_empty), icon = Lucide.Users,
                description = if (filter.isActive) stringResource(R.string.filters_tryOther) else null,
                action = if (filter.isActive) {
                    { XnButton(stringResource(R.string.filters_clear), viewModel::clear, kind = ButtonKind.Outline) }
                } else {
                    null
                },
            )
        },
    ) { worker -> WorkerCard(worker, ref, onClick = { nav.open(WorkerDetailRoute(worker.id)) }) }
}

/** Trade and place are always there; the other filters open with a button and stay while one of them is on. */
@Composable
private fun Filters(filter: WorkerFilter, ref: ReferenceData, viewModel: WorkersViewModel) {
    val lang = currentLanguage()
    var more by rememberSaveable { mutableStateOf(false) }
    val used = filter.minYears != null || filter.minRating != null || filter.availableOnly || filter.verifiedOnly
    Column(Modifier.gutter(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TradePicker(ref.trades, filter.tradeId, { id -> viewModel.update { it.copy(tradeId = id) } }, lang, showLabel = false)
        LocationPicker(ref.locations, filter.locationId, { id -> viewModel.update { it.copy(locationId = id) } }, lang, showLabel = false)
        XnButton(
            stringResource(R.string.filters_more), { more = !more }, Modifier.fillMaxWidth(), kind = ButtonKind.Outline, icon = Lucide.Sliders,
        )
        AnimatedVisibility(more || used) { MoreFilters(filter, viewModel::update) }
    }
}

@Composable
private fun MoreFilters(filter: WorkerFilter, update: ((WorkerFilter) -> WorkerFilter) -> Unit) {
    val lang = currentLanguage()
    val years = listOf(PickerOption<Int?>(null, stringResource(R.string.filters_anyExperience))) +
        MIN_YEARS_OPTIONS.map { PickerOption<Int?>(it, pluralStringResource(R.plurals.filters_minYears, it, it)) }
    val ratings = listOf(PickerOption<Double?>(null, stringResource(R.string.filters_anyRating))) +
        MIN_RATING_OPTIONS.map { PickerOption<Double?>(it, stringResource(R.string.filters_minRating, Formatters.decimalShort(it, lang))) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Picker(stringResource(R.string.filters_experience), years, filter.minYears, { v -> update { it.copy(minYears = v) } }, showLabel = false)
        Picker(stringResource(R.string.filters_rating), ratings, filter.minRating, { v -> update { it.copy(minRating = v) } }, showLabel = false)
        Column {
            Check(stringResource(R.string.filters_availableOnly), filter.availableOnly) { on -> update { it.copy(availableOnly = on) } }
            Check(stringResource(R.string.filters_verifiedOnly), filter.verifiedOnly) { on -> update { it.copy(verifiedOnly = on) } }
        }
    }
}

@Composable
private fun Check(text: String, checked: Boolean, onChange: (Boolean) -> Unit) =
    CheckRow(checked, onChange, Modifier.fillMaxWidth()) { Text(text, style = MaterialTheme.typography.bodyMedium) }

/** The number of workers and their order share a line, unless the button that clears the filters takes the room. */
@Composable
internal fun Results(total: Long?, filter: WorkerFilter, onSort: (WorkerSort) -> Unit, onClear: () -> Unit) {
    val orders = listOf(
        PickerOption(WorkerSort.Rating, stringResource(R.string.filters_sortRating)),
        PickerOption(WorkerSort.Experience, stringResource(R.string.filters_sortExperience)),
        PickerOption(WorkerSort.RateLow, stringResource(R.string.filters_sortRateLow)),
        PickerOption(WorkerSort.Newest, stringResource(R.string.filters_sortNewest)),
    )
    FlowRow(
        Modifier.gutter().fillMaxWidth().padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        ResultsLine(total, onClear.takeIf { filter.isActive }, Modifier.padding(end = 16.dp), together = true)
        Picker(
            stringResource(R.string.filters_sort), orders, filter.sort, onSort,
            Modifier.widthIn(max = 208.dp), showLabel = false,
        )
    }
}
