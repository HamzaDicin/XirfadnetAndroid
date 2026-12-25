package com.xirfadnet.app.ui.jobs

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.xirfadnet.app.core.load.Loaders
import com.xirfadnet.app.core.load.Pages
import com.xirfadnet.app.core.load.Topic
import com.xirfadnet.app.core.ui.kept
import com.xirfadnet.app.data.db.PublicCache
import com.xirfadnet.app.data.market.JobFilter
import com.xirfadnet.app.data.market.JobsRepository
import com.xirfadnet.app.data.market.PUBLIC_PAGE_SIZE
import com.xirfadnet.app.data.model.Job
import com.xirfadnet.app.data.model.PayType
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.data.reference.ReferenceRepository
import com.xirfadnet.app.core.load.WHILE_SHOWN
import com.xirfadnet.app.ui.navigation.JobsRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

const val SEARCH_DEBOUNCE_MS = 400L

@OptIn(FlowPreview::class)
@HiltViewModel
class JobsViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val repository: JobsRepository,
    reference: ReferenceRepository,
    loaders: Loaders,
    saved: PublicCache,
) : ViewModel() {
    private val route = handle.toRoute<JobsRoute>()
    private val _filter: MutableStateFlow<JobFilter> = handle.kept("filter", JobFilter(tradeId = route.trade, locationId = route.location))
    val filter: StateFlow<JobFilter> = _filter.asStateFlow()

    /** What the user types; it goes into [filter] after 400 ms without typing (Jobs.tsx). */
    private val _query = MutableStateFlow(_filter.value.q)
    val query: StateFlow<String> = _query.asStateFlow()

    private val list = loaders.pages(
        viewModelScope, _filter.value, Topic.Jobs,
        pageSize = PUBLIC_PAGE_SIZE,
        key = Job::id,
        saved = { filter -> saved.jobs.takeUnless { filter.isActive } },
        fetch = repository::page,
    )
    val jobs: StateFlow<Pages<Job>> = list.state
    val reference: StateFlow<ReferenceData> = reference.data.stateIn(viewModelScope, WHILE_SHOWN, ReferenceData())

    init {
        viewModelScope.launch { _filter.collect(list::show) }
        viewModelScope.launch {
            _query.drop(1).debounce(SEARCH_DEBOUNCE_MS).collect { q -> _filter.update { it.copy(q = q.trim()) } }
        }
    }

    fun refresh() = list.refresh()

    fun more() = list.more()

    fun setQuery(value: String) {
        _query.value = value
    }

    /** The search key of the keyboard: no need to wait. */
    fun search() = _filter.update { it.copy(q = _query.value.trim()) }

    fun setTrade(id: Int?) = _filter.update { it.copy(tradeId = id) }

    fun setLocation(id: Int?) = _filter.update { it.copy(locationId = id) }

    fun setPay(pay: PayType?) = _filter.update { it.copy(pay = pay) }

    fun clear() {
        _query.value = ""
        _filter.value = JobFilter()
    }
}
