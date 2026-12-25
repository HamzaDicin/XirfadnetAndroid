package com.xirfadnet.app.ui.dashboard

import androidx.lifecycle.viewModelScope
import com.xirfadnet.app.R
import com.xirfadnet.app.core.load.Loaded
import com.xirfadnet.app.core.load.Loader
import com.xirfadnet.app.core.load.Topic
import com.xirfadnet.app.core.load.WHILE_SHOWN
import com.xirfadnet.app.core.load.finish
import com.xirfadnet.app.core.load.map
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.data.messaging.LiveUpdates
import com.xirfadnet.app.data.messaging.UnreadCounts
import com.xirfadnet.app.data.model.Availability
import com.xirfadnet.app.data.model.Job
import com.xirfadnet.app.data.model.MyApplication
import com.xirfadnet.app.data.model.WorkerProfile
import com.xirfadnet.app.data.profile.ProfileRepository
import com.xirfadnet.app.data.profile.WorkerProfileData
import com.xirfadnet.app.data.work.ApplicationsRepository
import com.xirfadnet.app.data.work.DashboardRepository
import com.xirfadnet.app.ui.PageTools
import com.xirfadnet.app.ui.account.AccountViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** What a worker sees after logging in (Dashboard.tsx). Every part loads by itself, so a slow one does not hold up the others. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class WorkerDashboardViewModel @Inject constructor(
    tools: PageTools,
    profiles: ProfileRepository,
    applications: ApplicationsRepository,
    private val dashboard: DashboardRepository,
    live: LiveUpdates,
) : AccountViewModel(tools) {
    private val profile = load(Topic.Profile, saved = copies.workerProfile) { profiles.worker(userId) }
    private val sent = load(Topic.Applications, saved = copies.myApplications) { applications.mine(userId) }
    private val suggestions = mutableMapOf<Int, Loader<List<Job>>>()
    val worker: StateFlow<Loaded<WorkerProfile>> =
        profile.state.map { it.map(WorkerProfileData::profile) }.stateIn(viewModelScope, WHILE_SHOWN, Loaded())

    /** The latest change first. */
    val applications: StateFlow<Loaded<List<MyApplication>>> = sent.state.map { it.map(::latest) }.stateIn(viewModelScope, WHILE_SHOWN, Loaded())

    /** Open jobs in the main trade of the worker; null as long as there is none. */
    val suggested: StateFlow<Loaded<List<Job>>?> = worker.map { it.value?.mainTradeId }.distinctUntilChanged()
        .flatMapLatest { trade -> trade?.let { suggestions(it).state } ?: flowOf(null) }
        .stateIn(viewModelScope, WHILE_SHOWN, null)
    val unread: StateFlow<UnreadCounts> = live.unread

    private fun latest(list: List<MyApplication>) = list.sortedByDescending { it.updatedAt }

    private fun suggestions(trade: Int) = suggestions.getOrPut(trade) { load(saved = copies.suggestedJobs(trade)) { dashboard.suggestedJobs(trade) } }

    fun refresh() {
        profile.refresh()
        sent.refresh()
        worker.value.value?.mainTradeId?.let { suggestions(it).refresh() }
    }

    fun setAvailable(available: Boolean) = finish {
        val now = if (available) Availability.Available else Availability.Busy
        profile.change({ it.copy(profile = it.profile.copy(availability = now)) }) { dashboard.setAvailability(userId, now) }
            .tell(UiText.Res(if (available) R.string.dashboard_nowAvailable else R.string.dashboard_nowBusy))
    }
}
