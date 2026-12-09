package com.xirfadnet.app.ui.tenders

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.compose.collectAsLazyPagingItems
import com.xirfadnet.app.R
import com.xirfadnet.app.core.paging.OffsetPagingSource
import com.xirfadnet.app.data.market.TenderFilter
import com.xirfadnet.app.data.market.TendersRepository
import com.xirfadnet.app.data.model.Tender
import com.xirfadnet.app.data.model.TenderStatus
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.data.reference.ReferenceRepository
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.LocationPicker
import com.xirfadnet.app.ui.components.PagedList
import com.xirfadnet.app.ui.components.Picker
import com.xirfadnet.app.ui.components.PickerOption
import com.xirfadnet.app.ui.components.TenderCard
import com.xirfadnet.app.ui.components.TradePicker
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.jobs.PageTitle
import com.xirfadnet.app.ui.jobs.publicPagingConfig
import com.xirfadnet.app.ui.theme.LocalExtraColors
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

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TendersViewModel @Inject constructor(
    private val repository: TendersRepository,
    reference: ReferenceRepository,
) : ViewModel() {
    private val _filter = MutableStateFlow(TenderFilter())
    val filter: StateFlow<TenderFilter> = _filter.asStateFlow()
    private val _total = MutableStateFlow<Long?>(null)
    val total: StateFlow<Long?> = _total.asStateFlow()
    val reference: StateFlow<ReferenceData> = reference.data.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), ReferenceData())

    val tenders: Flow<PagingData<Tender>> = _filter.flatMapLatest { f ->
        _total.value = null
        Pager(publicPagingConfig()) { OffsetPagingSource({ offset, limit -> repository.page(f, offset, limit) }, { _total.value = it }) }.flow
    }.cachedIn(viewModelScope)

    fun update(transform: (TenderFilter) -> TenderFilter) = _filter.update(transform)

    fun clear() {
        _filter.value = TenderFilter()
    }

    private companion object {
        const val STOP_MS = 5_000L
    }
}

/** Tenders.tsx: open calls for tenders, filters and the "how it works" note. */
@Composable
fun TendersScreen(onTender: (String) -> Unit, onPost: () -> Unit, viewModel: TendersViewModel = hiltViewModel()) {
    val items = viewModel.tenders.collectAsLazyPagingItems()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val total by viewModel.total.collectAsStateWithLifecycle()
    val ref by viewModel.reference.collectAsStateWithLifecycle()
    val lang = currentLanguage()
    val extra = LocalExtraColors.current
    val postButton: @Composable () -> Unit = {
        Button(
            onClick = onPost,
            modifier = Modifier.heightIn(min = 48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = extra.accent, contentColor = extra.onAccent),
        ) {
            Icon(Icons.Outlined.Add, contentDescription = null)
            Text(stringResource(R.string.tenders_post))
        }
    }
    PagedList(
        items = items,
        total = total,
        key = { it.id },
        header = {
            item { PageTitle(stringResource(R.string.tenders_title), stringResource(R.string.tenders_subtitle)) }
            item { postButton() }
            item {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .border(1.dp, extra.accent.copy(alpha = 0.3f), MaterialTheme.shapes.medium)
                        .background(extra.accent.copy(alpha = 0.05f))
                        .padding(16.dp),
                ) {
                    Text(stringResource(R.string.tenders_howTitle), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.tenders_howText), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TradePicker(ref.trades, filter.tradeId, { id -> viewModel.update { it.copy(tradeId = id) } }, lang, Modifier.fillMaxWidth())
                    LocationPicker(ref.locations, filter.locationId, { id -> viewModel.update { it.copy(locationId = id) } }, lang, Modifier.fillMaxWidth())
                    Picker(
                        label = stringResource(R.string.tenders_statusFilter),
                        options = listOf(
                            PickerOption<TenderStatus?>(TenderStatus.Open, stringResource(R.string.tenderStatus_open)),
                            PickerOption<TenderStatus?>(TenderStatus.Awarded, stringResource(R.string.tenderStatus_awarded)),
                            PickerOption<TenderStatus?>(TenderStatus.Closed, stringResource(R.string.tenderStatus_closed)),
                            PickerOption<TenderStatus?>(null, stringResource(R.string.common_all)),
                        ),
                        selected = filter.status,
                        onSelect = { s -> viewModel.update { it.copy(status = s) } },
                        modifier = Modifier.fillMaxWidth(),
                    )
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
                stringResource(R.string.tenders_empty),
                icon = Icons.Outlined.Description,
                description = stringResource(if (filter.isActive) R.string.filters_tryOther else R.string.tenders_emptyText),
                action = postButton,
            )
        },
    ) { tender -> TenderCard(tender, ref, onClick = { onTender(tender.id) }) }
}
