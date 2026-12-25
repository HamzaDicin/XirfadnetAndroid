package com.xirfadnet.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xirfadnet.app.core.load.Loaded
import com.xirfadnet.app.core.load.Loaders
import com.xirfadnet.app.core.load.Topic
import com.xirfadnet.app.data.db.PublicCache
import com.xirfadnet.app.data.market.JobsRepository
import com.xirfadnet.app.data.market.StatsRepository
import com.xirfadnet.app.data.market.TendersRepository
import com.xirfadnet.app.data.market.WorkersRepository
import com.xirfadnet.app.data.model.Job
import com.xirfadnet.app.data.model.PublicStats
import com.xirfadnet.app.data.model.SiteSettings
import com.xirfadnet.app.data.model.Tender
import com.xirfadnet.app.data.model.TradeCount
import com.xirfadnet.app.data.model.WorkerSummary
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.data.reference.ReferenceRepository
import com.xirfadnet.app.core.load.WHILE_SHOWN
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** The sections of the home page (Home.tsx). Each one loads and fails on its own, and starts with what was there last time. */
@HiltViewModel
class HomeViewModel @Inject constructor(
    loaders: Loaders,
    saved: PublicCache,
    reference: ReferenceRepository,
    private val statistics: StatsRepository,
    private val jobsRepository: JobsRepository,
    private val workersRepository: WorkersRepository,
    private val tendersRepository: TendersRepository,
) : ViewModel() {
    private val statsLoader = loaders.one(viewModelScope, saved = saved.stats) { statistics.publicStats() }
    private val countsLoader = loaders.one(viewModelScope, saved = saved.tradeCounts) { statistics.tradeCounts() }
    private val jobsLoader = loaders.one(viewModelScope, Topic.Jobs, saved = saved.latestJobs) { jobsRepository.latest() }
    private val workersLoader = loaders.one(viewModelScope, Topic.Profile, saved = saved.featuredWorkers) { workersRepository.featured() }
    private val tendersLoader = loaders.one(viewModelScope, Topic.Tenders, saved = saved.latestTenders) { tendersRepository.latestOpen() }

    val stats: StateFlow<Loaded<PublicStats>> = statsLoader.state
    val tradeCounts: StateFlow<Loaded<List<TradeCount>>> = countsLoader.state
    val jobs: StateFlow<Loaded<List<Job>>> = jobsLoader.state
    val workers: StateFlow<Loaded<List<WorkerSummary>>> = workersLoader.state
    val tenders: StateFlow<Loaded<List<Tender>>> = tendersLoader.state
    val reference: StateFlow<ReferenceData> = reference.data.stateIn(viewModelScope, WHILE_SHOWN, ReferenceData())
    val settings: StateFlow<SiteSettings?> = reference.settings.stateIn(viewModelScope, WHILE_SHOWN, null)

    fun refresh() = listOf(statsLoader, countsLoader, jobsLoader, workersLoader, tendersLoader).forEach { it.refresh() }
}
