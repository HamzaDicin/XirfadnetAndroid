package com.xirfadnet.app.ui.dashboard

import androidx.lifecycle.viewModelScope
import com.xirfadnet.app.R
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.ui.Loadable
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.core.ui.toLoadable
import com.xirfadnet.app.data.auth.AuthRepository
import com.xirfadnet.app.data.model.Availability
import com.xirfadnet.app.data.model.EmployerProfile
import com.xirfadnet.app.data.model.Job
import com.xirfadnet.app.data.model.MyApplication
import com.xirfadnet.app.data.model.MyJob
import com.xirfadnet.app.data.model.Profile
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.data.model.WorkerProfile
import com.xirfadnet.app.data.profile.ProfileRepository
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.data.reference.ReferenceRepository
import com.xirfadnet.app.data.work.DashboardRepository
import com.xirfadnet.app.data.work.EmployerJobsRepository
import com.xirfadnet.app.ui.work.SignedInViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** One line of the profile-strength checklist (Dashboard.tsx). */
data class ProfileCheck(val label: Int, val done: Boolean)

/** The six checks of the website, in its order. */
fun profileChecks(profile: Profile?, worker: WorkerProfile?): List<ProfileCheck> = listOf(
    ProfileCheck(R.string.dashboard_check_photo, !profile?.avatarUrl.isNullOrBlank()),
    ProfileCheck(R.string.dashboard_check_trade, worker?.mainTradeId != null),
    ProfileCheck(R.string.dashboard_check_location, profile?.locationId != null),
    ProfileCheck(R.string.dashboard_check_bio, (worker?.bio?.length ?: 0) > BIO_MIN),
    ProfileCheck(R.string.dashboard_check_portfolio, !worker?.portfolioPhotos.isNullOrEmpty()),
    ProfileCheck(R.string.dashboard_check_verified, worker?.isVerified == true),
)

/** Rounded percentage of checks done. */
fun profileStrength(checks: List<ProfileCheck>): Int =
    if (checks.isEmpty()) 0 else Math.round(checks.count { it.done } * PERCENT.toDouble() / checks.size).toInt()

private const val BIO_MIN = 20
private const val PERCENT = 100

data class WorkerDashboard(
    val worker: Loadable<WorkerProfile> = Loadable.Loading,
    val applications: Loadable<List<MyApplication>> = Loadable.Loading,
    val suggested: Loadable<List<Job>> = Loadable.Loading,
)

data class EmployerDashboard(
    val employer: EmployerProfile? = null,
    val jobs: Loadable<List<MyJob>> = Loadable.Loading,
    val favourites: Long? = null,
)

data class DashboardState(
    val worker: WorkerDashboard = WorkerDashboard(),
    val employer: EmployerDashboard = EmployerDashboard(),
    val unread: Long = 0,
    val refreshing: Boolean = false,
)

@HiltViewModel
class DashboardViewModel @Inject constructor(
    auth: AuthRepository,
    private val profiles: ProfileRepository,
    private val dashboard: DashboardRepository,
    private val jobs: EmployerJobsRepository,
    reference: ReferenceRepository,
) : SignedInViewModel(auth) {
    private val _state = MutableStateFlow(DashboardState())
    val state: StateFlow<DashboardState> = _state.asStateFlow()
    val reference: StateFlow<ReferenceData> = reference.data.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), ReferenceData())

    fun load(pull: Boolean = false) {
        viewModelScope.launch {
            _state.update { it.copy(refreshing = pull) }
            val u = user()
            coroutineScope {
                launch { (dashboard.unreadMessages() as? AppResult.Success)?.value?.let { n -> _state.update { it.copy(unread = n) } } }
                when (u.profile?.role) {
                    Role.Worker -> loadWorker(u.userId)
                    Role.Employer -> loadEmployer(u.userId)
                    else -> Unit
                }
            }
            _state.update { it.copy(refreshing = false) }
        }
    }

    private suspend fun loadWorker(uid: String) = coroutineScope {
        val apps = async { dashboard.recentApplications(uid).toLoadable() }
        val worker: Loadable<WorkerProfile> = when (val r = profiles.worker(uid)) {
            is AppResult.Success -> Loadable.Ready(r.value.profile)
            is AppResult.Failure -> Loadable.Failed(r.error)
        }
        val tradeId = (worker as? Loadable.Ready)?.value?.mainTradeId
        val suggested = if (tradeId != null) dashboard.suggestedJobs(tradeId).toLoadable() else Loadable.Ready(emptyList())
        _state.update { it.copy(worker = WorkerDashboard(worker, apps.await(), suggested)) }
    }

    private suspend fun loadEmployer(uid: String) = coroutineScope {
        val employer = async { (profiles.employer(uid) as? AppResult.Success)?.value }
        val favourites = async { (jobs.favouritesCount(uid) as? AppResult.Success)?.value }
        val list = jobs.mine(uid).toLoadable()
        _state.update { it.copy(employer = EmployerDashboard(employer.await(), list, favourites.await())) }
    }

    fun setAvailable(available: Boolean) {
        val current = (_state.value.worker.worker as? Loadable.Ready)?.value ?: return
        val value = if (available) Availability.Available else Availability.Busy
        viewModelScope.launch {
            when (val r = dashboard.setAvailability(current.id, value)) {
                is AppResult.Success -> {
                    _state.update { s -> s.copy(worker = s.worker.copy(worker = Loadable.Ready(current.copy(availability = value)))) }
                    show(UiText.Res(if (available) R.string.dashboard_nowAvailable else R.string.dashboard_nowBusy))
                }
                is AppResult.Failure -> show(r.error.message)
            }
        }
    }

    private companion object {
        const val STOP_MS = 5_000L
    }
}
