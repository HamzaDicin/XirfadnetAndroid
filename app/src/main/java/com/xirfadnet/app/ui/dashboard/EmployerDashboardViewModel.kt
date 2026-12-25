package com.xirfadnet.app.ui.dashboard

import com.xirfadnet.app.core.load.Loaded
import com.xirfadnet.app.core.load.Topic
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.data.messaging.LiveUpdates
import com.xirfadnet.app.data.messaging.UnreadCounts
import com.xirfadnet.app.data.model.EmployerProfile
import com.xirfadnet.app.data.model.MyJob
import com.xirfadnet.app.data.profile.ProfileRepository
import com.xirfadnet.app.data.work.EmployerJobsRepository
import com.xirfadnet.app.ui.PageTools
import com.xirfadnet.app.ui.account.AccountViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/** What an employer sees after logging in (Dashboard.tsx). Every part loads by itself. */
@HiltViewModel
class EmployerDashboardViewModel @Inject constructor(
    tools: PageTools,
    profiles: ProfileRepository,
    repository: EmployerJobsRepository,
    live: LiveUpdates,
) : AccountViewModel(tools) {
    private val profile = load(Topic.Profile, saved = copies.employerProfile) { profiles.employer(userId) }
    private val mine = load(Topic.Jobs, Topic.Applicants, saved = copies.myJobs) { repository.mine(userId) }
    private val count = load(Topic.Favourites, saved = copies.favouritesCount) { repository.favouritesCount(userId) }
    val employer: StateFlow<Loaded<EmployerProfile>> = profile.state
    val jobs: StateFlow<Loaded<List<MyJob>>> = mine.state

    /** How many workers are saved. */
    val favourites: StateFlow<Loaded<Long>> = count.state
    val unread: StateFlow<UnreadCounts> = live.unread

    fun refresh() = listOf(profile, mine, count).forEach { it.refresh() }
}
