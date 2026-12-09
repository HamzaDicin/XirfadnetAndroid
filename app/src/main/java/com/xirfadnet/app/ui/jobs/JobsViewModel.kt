package com.xirfadnet.app.ui.jobs

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.xirfadnet.app.core.paging.OffsetPagingSource
import com.xirfadnet.app.data.market.JobFilter
import com.xirfadnet.app.data.market.JobsRepository
import com.xirfadnet.app.data.market.PUBLIC_PAGE_SIZE
import com.xirfadnet.app.data.model.Job
import com.xirfadnet.app.data.model.PayType
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.data.reference.ReferenceRepository
import com.xirfadnet.app.ui.navigation.JobsRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Paging settings shared by the public lists: 12 per page like the website, first page included. */
fun publicPagingConfig() = PagingConfig(pageSize = PUBLIC_PAGE_SIZE, initialLoadSize = PUBLIC_PAGE_SIZE, prefetchDistance = 4, enablePlaceholders = false)

const val SEARCH_DEBOUNCE_MS = 400L

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel
class JobsViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val repository: JobsRepository,
    reference: ReferenceRepository,
) : ViewModel() {
    private val route = handle.toRoute<JobsRoute>()

    /** What the user types; applied to [filter] after 400 ms without typing (Jobs.tsx). */
    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _filter = MutableStateFlow(JobFilter(tradeId = route.trade, locationId = route.location))
    val filter: StateFlow<JobFilter> = _filter.asStateFlow()

    private val _total = MutableStateFlow<Long?>(null)
    val total: StateFlow<Long?> = _total.asStateFlow()

    val reference: StateFlow<ReferenceData> = reference.data.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), ReferenceData())

    val jobs: Flow<PagingData<Job>> = _filter.flatMapLatest { f ->
        _total.value = null
        Pager(publicPagingConfig()) { OffsetPagingSource({ offset, limit -> repository.page(f, offset, limit) }, { _total.value = it }) }.flow
    }.cachedIn(viewModelScope)

    init {
        viewModelScope.launch {
            _query.drop(1).debounce(SEARCH_DEBOUNCE_MS).collect { q -> _filter.update { it.copy(q = q.trim()) } }
        }
    }

    fun setQuery(value: String) {
        _query.value = value
    }

    fun setTrade(id: Int?) = _filter.update { it.copy(tradeId = id) }

    fun setLocation(id: Int?) = _filter.update { it.copy(locationId = id) }

    fun setPay(pay: PayType?) = _filter.update { it.copy(pay = pay) }

    fun clear() {
        _query.value = ""
        _filter.value = JobFilter()
    }

    private companion object {
        const val STOP_MS = 5_000L
    }
}
