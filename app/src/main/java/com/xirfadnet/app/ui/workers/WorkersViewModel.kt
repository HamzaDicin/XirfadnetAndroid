package com.xirfadnet.app.ui.workers

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.xirfadnet.app.core.load.Loaders
import com.xirfadnet.app.core.load.Pages
import com.xirfadnet.app.core.load.Topic
import com.xirfadnet.app.core.load.WHILE_SHOWN
import com.xirfadnet.app.core.ui.kept
import com.xirfadnet.app.data.db.PublicCache
import com.xirfadnet.app.data.market.PUBLIC_PAGE_SIZE
import com.xirfadnet.app.data.market.WorkerFilter
import com.xirfadnet.app.data.market.WorkersRepository
import com.xirfadnet.app.data.model.WorkerSummary
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.data.reference.ReferenceRepository
import com.xirfadnet.app.ui.navigation.WorkersRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class WorkersViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val repository: WorkersRepository,
    reference: ReferenceRepository,
    loaders: Loaders,
    saved: PublicCache,
) : ViewModel() {
    private val route = handle.toRoute<WorkersRoute>()
    private val _filter: MutableStateFlow<WorkerFilter> = handle.kept("filter", WorkerFilter(tradeId = route.trade, locationId = route.location))
    val filter: StateFlow<WorkerFilter> = _filter.asStateFlow()

    private val list = loaders.pages(
        viewModelScope, _filter.value, Topic.Profile,
        pageSize = PUBLIC_PAGE_SIZE,
        key = WorkerSummary::id,
        saved = { filter -> saved.workers.takeIf { filter == WorkerFilter() } },
        fetch = repository::page,
    )
    val workers: StateFlow<Pages<WorkerSummary>> = list.state
    val reference: StateFlow<ReferenceData> = reference.data.stateIn(viewModelScope, WHILE_SHOWN, ReferenceData())

    init {
        viewModelScope.launch { _filter.collect(list::show) }
    }

    fun refresh() = list.refresh()

    fun more() = list.more()

    fun update(change: (WorkerFilter) -> WorkerFilter) = _filter.update(change)

    /** Like the website's reset, the order goes back to the usual one too. */
    fun clear() {
        _filter.value = WorkerFilter()
    }
}
