package com.xirfadnet.app.ui.work

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.xirfadnet.app.R
import com.xirfadnet.app.core.load.Loaded
import com.xirfadnet.app.core.load.Loader
import com.xirfadnet.app.core.load.Topic
import com.xirfadnet.app.core.load.WHILE_SHOWN
import com.xirfadnet.app.core.load.finish
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.result.getOrNull
import com.xirfadnet.app.core.result.orNotFound
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.core.ui.kept
import com.xirfadnet.app.data.market.Seen
import com.xirfadnet.app.data.model.Job
import com.xirfadnet.app.data.model.JobInput
import com.xirfadnet.app.data.model.SiteSettings
import com.xirfadnet.app.data.work.EmployerJobsRepository
import com.xirfadnet.app.ui.PageTools
import com.xirfadnet.app.ui.account.AccountViewModel
import com.xirfadnet.app.ui.navigation.JobFormRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import javax.inject.Inject

data class JobFormState(
    val form: JobForm = JobForm(),
    val errors: Map<String, Int> = emptyMap(),
    val saving: Boolean = false,
    /** The job once it is saved: the page then opens it. */
    val saved: String? = null,
)

/** A new job, or changes to one of the employer's jobs (JobForm.tsx). */
@HiltViewModel
class JobFormViewModel @Inject constructor(
    handle: SavedStateHandle,
    tools: PageTools,
    private val repository: EmployerJobsRepository,
    seen: Seen,
) : AccountViewModel(tools) {
    /** What is typed, and what the job was before. */
    @Serializable
    private data class Typed(val form: JobForm = JobForm(), val before: JobForm? = null)

    val jobId: String? = handle.toRoute<JobFormRoute>().id
    private val typed = handle.kept("form", Typed(), Typed.serializer())
    private val _state = MutableStateFlow(JobFormState(typed.value.form))
    val state: StateFlow<JobFormState> = _state.asStateFlow()
    val settings: StateFlow<SiteSettings?> = tools.reference.settings.stateIn(viewModelScope, WHILE_SHOWN, null)

    private val own: Loader<Job>? = jobId?.let { id ->
        load(seen = seen.jobs[id]?.takeIf { it.employerId == userId }) { repository.own(id, userId).orNotFound() }
    }

    /** The job that is edited; null for a new one. */
    val job: StateFlow<Loaded<Job>?> = own?.state ?: MutableStateFlow(null)

    init {
        own?.let { loader -> viewModelScope.launch { loader.state.mapNotNull { it.value }.distinctUntilChanged().collect(::fill) } }
    }

    fun refresh() {
        own?.refresh()
    }

    /** The form shows the job as it is on the server, unless the user has begun to change it. */
    private fun fill(job: Job) {
        val now = JobForm.of(job)
        typed.update { if (it.before == null || it.form == it.before) Typed(now, now) else it }
        show()
    }

    fun edit(change: (JobForm) -> JobForm) {
        typed.update { it.copy(form = change(it.form)) }
        show()
    }

    private fun show() {
        val form = typed.value.form
        _state.update { it.copy(form = form, errors = if (it.errors.isEmpty()) it.errors else form.validate()) }
    }

    fun save() {
        val now = _state.value
        if (now.saving || now.saved != null) return
        val errors = now.form.validate()
        _state.value = now.copy(errors = errors, saving = errors.isEmpty())
        if (errors.isEmpty()) finish { send(now.form.toInput()) }
    }

    private suspend fun send(input: JobInput) {
        val result = repository.save(jobId, userId, input)
        _state.update { it.copy(saving = false, saved = result.getOrNull()?.id) }
        val done = when {
            jobId != null -> R.string.jobForm_updated
            result.getOrNull()?.isApproved == true -> R.string.jobForm_published
            else -> R.string.jobForm_submittedForReview
        }
        result.tell(UiText.Res(done), Topic.Jobs)
    }
}
