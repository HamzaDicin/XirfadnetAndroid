package com.xirfadnet.app.ui.jobs

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.xirfadnet.app.R
import com.xirfadnet.app.core.load.Changes
import com.xirfadnet.app.core.load.Loaded
import com.xirfadnet.app.core.load.Loader
import com.xirfadnet.app.core.load.Loaders
import com.xirfadnet.app.core.load.Topic
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.result.map
import com.xirfadnet.app.core.result.orNotFound
import com.xirfadnet.app.core.ui.Toasts
import com.xirfadnet.app.core.ui.kept
import com.xirfadnet.app.data.auth.AuthRepository
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.market.JobsRepository
import com.xirfadnet.app.data.market.Seen
import com.xirfadnet.app.data.model.Application
import com.xirfadnet.app.data.model.Job
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.data.reference.ReferenceRepository
import com.xirfadnet.app.data.supabase.SupabaseConfig
import com.xirfadnet.app.data.work.ApplicationsRepository
import com.xirfadnet.app.core.load.WHILE_SHOWN
import com.xirfadnet.app.ui.navigation.JobDetailRoute
import com.xirfadnet.app.ui.navigation.SiteUrls
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Whether the worker has applied: [application] is null when not. */
data class Applied(val application: Application?)

/** One job with everything needed to apply (JobView.tsx). */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class JobDetailViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val jobs: JobsRepository,
    private val applications: ApplicationsRepository,
    authRepository: AuthRepository,
    private val changes: Changes,
    loaders: Loaders,
    seen: Seen,
    reference: ReferenceRepository,
    config: SupabaseConfig,
) : ViewModel() {
    val id: String = handle.toRoute<JobDetailRoute>().id
    val shareUrl: String = SiteUrls.jobUrl(config.siteUrl, id)
    val auth: StateFlow<AuthState> = authRepository.state
    val reference: StateFlow<ReferenceData> = reference.data.stateIn(viewModelScope, WHILE_SHOWN, ReferenceData())

    private val page = loaders.one(viewModelScope, Topic.Jobs, seen = seen.jobs[id]) { jobs.job(id).orNotFound() }
    val job: StateFlow<Loaded<Job>> = page.state

    /** Whether the worker who is logged in has applied; nobody else is asked about. */
    private val mine: StateFlow<Loader<Applied>?> = auth
        .map { (it as? AuthState.SignedIn)?.takeIf { user -> user.profile?.role == Role.Worker }?.userId }
        .distinctUntilChanged()
        .map { worker -> worker?.let { loaders.one(viewModelScope, Topic.Applications) { applications.forJob(id, it).map(::Applied) } } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val application: StateFlow<Loaded<Applied>> = mine
        .flatMapLatest { it?.state ?: flowOf(Loaded(Applied(null), loading = false)) }
        .stateIn(viewModelScope, WHILE_SHOWN, Loaded())

    /** The message to the employer. */
    val message: MutableStateFlow<String> = handle.kept("message", "")
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()
    val messages = Toasts()

    fun refresh() {
        page.refresh()
        mine.value?.refresh()
    }

    fun checkApplication() {
        mine.value?.refresh()
    }

    fun apply() = send(R.string.apply_sent) { worker ->
        applications.apply(id, worker, message.value).map { sent ->
            message.value = ""
            Applied(sent)
        }
    }

    fun withdraw() = send(R.string.apply_withdrawn) {
        val sent = application.value.value?.application ?: return@send null
        applications.withdraw(sent.id).map { Applied(null) }
    }

    private fun send(@StringRes done: Int, action: suspend (worker: String) -> AppResult<Applied>?) {
        val worker = (auth.value as? AuthState.SignedIn)?.userId ?: return
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            when (val result = action(worker)) {
                is AppResult.Success -> {
                    mine.value?.update { result.value }
                    changes.announce(Topic.Applications)
                    messages.show(done)
                }
                is AppResult.Failure -> {
                    // For example sent before, on another phone
                    checkApplication()
                    messages.show(result.error.message)
                }
                null -> Unit
            }
            _busy.value = false
        }
    }
}
