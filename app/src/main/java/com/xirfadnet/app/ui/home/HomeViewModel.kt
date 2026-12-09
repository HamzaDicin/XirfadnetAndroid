package com.xirfadnet.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xirfadnet.app.core.result.getOrNull
import com.xirfadnet.app.core.ui.Loadable
import com.xirfadnet.app.core.ui.toLoadable
import com.xirfadnet.app.data.market.JobsRepository
import com.xirfadnet.app.data.market.StatsRepository
import com.xirfadnet.app.data.market.TendersRepository
import com.xirfadnet.app.data.market.WorkersRepository
import com.xirfadnet.app.data.model.Job
import com.xirfadnet.app.data.model.PublicStats
import com.xirfadnet.app.data.model.Tender
import com.xirfadnet.app.data.model.Trade
import com.xirfadnet.app.data.model.TradeCount
import com.xirfadnet.app.data.model.WorkerSummary
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.data.reference.ReferenceRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Job as LoadJob
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeState(
    val stats: Loadable<PublicStats> = Loadable.Loading,
    val tradeCounts: Map<Int, TradeCount> = emptyMap(),
    val featured: Loadable<List<WorkerSummary>> = Loadable.Loading,
    val jobs: Loadable<List<Job>> = Loadable.Loading,
    val tenders: Loadable<List<Tender>> = Loadable.Loading,
    val refreshing: Boolean = false,
)

private const val POPULAR_TRADES = 8

/** Top 8 trades by workers + open jobs (Home.tsx), stable for equal counts. */
fun popularTrades(trades: List<Trade>, counts: Map<Int, TradeCount>): List<Trade> =
    trades.sortedByDescending { t -> counts[t.id]?.let { it.workers + it.openJobs } ?: 0L }.take(POPULAR_TRADES)

@HiltViewModel
class HomeViewModel @Inject constructor(
    reference: ReferenceRepository,
    private val stats: StatsRepository,
    private val jobs: JobsRepository,
    private val workers: WorkersRepository,
    private val tenders: TendersRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(HomeState())
    val state: StateFlow<HomeState> = _state.asStateFlow()
    val reference: StateFlow<ReferenceData> = reference.data.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), ReferenceData())

    init {
        refresh()
    }

    fun refresh() {
        loadAll()
    }

    /** Pull-to-refresh: reloads every section and keeps the spinner until all have answered. */
    fun pull() {
        if (_state.value.refreshing) return
        viewModelScope.launch {
            _state.update { it.copy(refreshing = true) }
            loadAll().joinAll()
            _state.update { it.copy(refreshing = false) }
        }
    }

    private fun loadAll(): List<LoadJob> = listOf(
        viewModelScope.launch {
            _state.update { it.copy(stats = Loadable.Loading) }
            _state.update { it.copy(stats = stats.publicStats().toLoadable()) }
        },
        viewModelScope.launch { stats.tradeCounts().getOrNull()?.let { c -> _state.update { it.copy(tradeCounts = c) } } },
        loadFeatured(),
        loadJobs(),
        loadTenders(),
    )

    fun loadFeatured(): LoadJob =
        viewModelScope.launch {
            _state.update { it.copy(featured = Loadable.Loading) }
            _state.update { it.copy(featured = workers.featured().toLoadable()) }
        }

    fun loadJobs(): LoadJob =
        viewModelScope.launch {
            _state.update { it.copy(jobs = Loadable.Loading) }
            _state.update { it.copy(jobs = jobs.latest().toLoadable()) }
        }

    fun loadTenders(): LoadJob =
        viewModelScope.launch {
            _state.update { it.copy(tenders = Loadable.Loading) }
            _state.update { it.copy(tenders = tenders.latestOpen().toLoadable()) }
        }

    private companion object {
        const val STOP_MS = 5_000L
    }
}
