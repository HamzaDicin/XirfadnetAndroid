package com.xirfadnet.app.ui.workers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import androidx.paging.Pager
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.compose.collectAsLazyPagingItems
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.core.paging.OffsetPagingSource
import com.xirfadnet.app.data.market.WorkerFilter
import com.xirfadnet.app.data.market.WorkerSort
import com.xirfadnet.app.data.market.WorkersRepository
import com.xirfadnet.app.data.model.WorkerSummary
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.data.reference.ReferenceRepository
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.LocationPicker
import com.xirfadnet.app.ui.components.PagedList
import com.xirfadnet.app.ui.components.Picker
import com.xirfadnet.app.ui.components.PickerOption
import com.xirfadnet.app.ui.components.TradePicker
import com.xirfadnet.app.ui.components.WorkerCard
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.jobs.PageTitle
import com.xirfadnet.app.ui.jobs.publicPagingConfig
import com.xirfadnet.app.ui.navigation.WorkersRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import javax.inject.Inject

/** Options of the website's selects (Workers.tsx). */
val MIN_YEARS_OPTIONS = listOf(1, 3, 5, 10)
val MIN_RATING_OPTIONS = listOf(3.0, 4.0, 4.5)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class WorkersViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val repository: WorkersRepository,
    reference: ReferenceRepository,
) : ViewModel() {
    private val route = handle.toRoute<WorkersRoute>()
    private val _filter = MutableStateFlow(WorkerFilter(tradeId = route.trade, locationId = route.location))
    val filter: StateFlow<WorkerFilter> = _filter.asStateFlow()
    private val _total = MutableStateFlow<Long?>(null)
    val total: StateFlow<Long?> = _total.asStateFlow()
    val reference: StateFlow<ReferenceData> = reference.data.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), ReferenceData())

    val workers: Flow<PagingData<WorkerSummary>> = _filter.flatMapLatest { f ->
        _total.value = null
        Pager(publicPagingConfig()) { OffsetPagingSource({ offset, limit -> repository.page(f, offset, limit) }, { _total.value = it }) }.flow
    }.cachedIn(viewModelScope)

    fun update(transform: (WorkerFilter) -> WorkerFilter) = _filter.update(transform)

    /** Clears the filters; like the website's reset, the sort goes back to the default too. */
    fun clear() {
        _filter.value = WorkerFilter()
    }

    private companion object {
        const val STOP_MS = 5_000L
    }
}

@Composable
fun WorkersScreen(onWorker: (String) -> Unit, viewModel: WorkersViewModel = hiltViewModel()) {
    val items = viewModel.workers.collectAsLazyPagingItems()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val total by viewModel.total.collectAsStateWithLifecycle()
    val ref by viewModel.reference.collectAsStateWithLifecycle()
    val lang = currentLanguage()
    var more by rememberSaveable { mutableStateOf(false) }
    PagedList(
        items = items,
        total = total,
        key = { it.id },
        header = {
            item { PageTitle(stringResource(R.string.workers_title), stringResource(R.string.workers_subtitle)) }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TradePicker(ref.trades, filter.tradeId, { id -> viewModel.update { it.copy(tradeId = id) } }, lang, Modifier.fillMaxWidth())
                    LocationPicker(ref.locations, filter.locationId, { id -> viewModel.update { it.copy(locationId = id) } }, lang, Modifier.fillMaxWidth())
                    Picker(
                        label = stringResource(R.string.filters_sort),
                        options = listOf(
                            PickerOption(WorkerSort.Rating, stringResource(R.string.filters_sortRating)),
                            PickerOption(WorkerSort.Experience, stringResource(R.string.filters_sortExperience)),
                            PickerOption(WorkerSort.RateLow, stringResource(R.string.filters_sortRateLow)),
                            PickerOption(WorkerSort.Newest, stringResource(R.string.filters_sortNewest)),
                        ),
                        selected = filter.sort,
                        onSelect = { s -> viewModel.update { it.copy(sort = s) } },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedButton(onClick = { more = !more }) {
                        Icon(Icons.Outlined.Tune, contentDescription = null)
                        Text(stringResource(R.string.filters_more))
                    }
                    if (more || filter.isActive) MoreFilters(filter, viewModel)
                    if (filter.isActive) {
                        TextButton(onClick = viewModel::clear) {
                            Icon(Icons.Outlined.Close, contentDescription = null)
                            Text(stringResource(R.string.filters_clear))
                        }
                    }
                }
            }
        },
        empty = {
            EmptyState(
                stringResource(R.string.workers_empty),
                icon = Icons.Outlined.Groups,
                description = if (filter.isActive) stringResource(R.string.filters_tryOther) else null,
                action = if (filter.isActive) {
                    { OutlinedButton(onClick = viewModel::clear) { Text(stringResource(R.string.filters_clear)) } }
                } else {
                    null
                },
            )
        },
    ) { worker -> WorkerCard(worker, ref, onClick = { onWorker(worker.id) }) }
}

@Composable
private fun MoreFilters(filter: WorkerFilter, viewModel: WorkersViewModel) {
    val lang = currentLanguage()
    Picker(
        label = stringResource(R.string.filters_experience),
        options = listOf(PickerOption<Int?>(null, stringResource(R.string.filters_anyExperience))) +
            MIN_YEARS_OPTIONS.map { PickerOption<Int?>(it, pluralStringResource(R.plurals.filters_minYears, it, it)) },
        selected = filter.minYears,
        onSelect = { v -> viewModel.update { it.copy(minYears = v) } },
        modifier = Modifier.fillMaxWidth(),
    )
    Picker(
        label = stringResource(R.string.filters_rating),
        options = listOf(PickerOption<Double?>(null, stringResource(R.string.filters_anyRating))) +
            MIN_RATING_OPTIONS.map { PickerOption<Double?>(it, stringResource(R.string.filters_minRating, Formatters.decimalShort(it, lang))) },
        selected = filter.minRating,
        onSelect = { v -> viewModel.update { it.copy(minRating = v) } },
        modifier = Modifier.fillMaxWidth(),
    )
    CheckRow(stringResource(R.string.filters_availableOnly), filter.availableOnly) { v -> viewModel.update { it.copy(availableOnly = v) } }
    CheckRow(stringResource(R.string.filters_verifiedOnly), filter.verifiedOnly) { v -> viewModel.update { it.copy(verifiedOnly = v) } }
}

@Composable
fun CheckRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(value = checked, role = Role.Checkbox, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}
