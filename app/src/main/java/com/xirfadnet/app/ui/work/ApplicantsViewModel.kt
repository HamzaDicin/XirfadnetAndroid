package com.xirfadnet.app.ui.work

import androidx.lifecycle.SavedStateHandle
import androidx.navigation.toRoute
import com.xirfadnet.app.R
import com.xirfadnet.app.core.load.Loaded
import com.xirfadnet.app.core.load.Topic
import com.xirfadnet.app.core.load.finish
import com.xirfadnet.app.core.result.AppError
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.result.onSuccess
import com.xirfadnet.app.core.result.orNotFound
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.data.market.Seen
import com.xirfadnet.app.data.model.Applicant
import com.xirfadnet.app.data.model.ApplicationStatus
import com.xirfadnet.app.data.model.Job
import com.xirfadnet.app.data.model.JobStatus
import com.xirfadnet.app.data.work.EmployerJobsRepository
import com.xirfadnet.app.ui.PageTools
import com.xirfadnet.app.ui.account.AccountViewModel
import com.xirfadnet.app.ui.navigation.ApplicantsRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

/** A rating on its way, or why it was refused. */
data class Reviewing(val busy: Boolean = false, val error: AppError? = null)

/** Who has applied for one of the employer's jobs (Applicants.tsx). */
@HiltViewModel
class ApplicantsViewModel @Inject constructor(
    handle: SavedStateHandle,
    tools: PageTools,
    private val repository: EmployerJobsRepository,
    seen: Seen,
) : AccountViewModel(tools) {
    val jobId: String = handle.toRoute<ApplicantsRoute>().jobId

    private val own = load(Topic.Jobs, seen = seen.jobs[jobId]?.takeIf { it.employerId == userId }) { repository.own(jobId, userId).orNotFound() }
    private val people = load(saved = copies.applicants(jobId)) { repository.applicants(jobId).onSuccess(::markSeen) }
    private val given = load { repository.ratings(jobId) }
    val job: StateFlow<Loaded<Job>> = own.state
    val applicants: StateFlow<Loaded<List<Applicant>>> = people.state

    /** Worker id to the rating already given for this job. */
    val ratings: StateFlow<Loaded<Map<String, Int>>> = given.state

    private val _reviewing = MutableStateFlow(Reviewing())
    val reviewing: StateFlow<Reviewing> = _reviewing.asStateFlow()

    fun refresh() = listOf(own, people, given).forEach { it.refresh() }

    /** Opening the list tells the workers that their application was seen. */
    private fun markSeen(list: List<Applicant>) {
        val new = list.map { it.application }.filter { it.status == ApplicationStatus.Sent }.map { it.id }
        if (new.isEmpty()) return
        finish {
            people.change({ all -> all.map { if (it.application.id in new) it.seen() else it } }) { repository.markViewed(new) }.announce(Topic.Applicants)
        }
    }

    private fun Applicant.seen() = if (application.status == ApplicationStatus.Sent) answered(ApplicationStatus.Viewed) else this

    private fun Applicant.answered(status: ApplicationStatus) = copy(application = application.copy(status = status))

    fun setStatus(applicant: Applicant, status: ApplicationStatus) = finish {
        val id = applicant.application.id
        people.change({ all -> all.map { if (it.application.id == id) it.answered(status) else it } }) { repository.setApplicationStatus(id, status) }
            .tell(UiText.Res(if (status == ApplicationStatus.Accepted) R.string.applicants_accepted else R.string.applicants_rejected), Topic.Applicants)
    }

    /** The work is done: from now on the accepted workers can be rated. */
    fun complete() = finish {
        own.change({ it.copy(status = JobStatus.Completed) }) { repository.setStatus(jobId, JobStatus.Completed) }
            .tell(UiText.Res(R.string.applicants_completedToast), Topic.Jobs)
    }

    fun review(workerId: String, rating: Int, comment: String) {
        if (_reviewing.value.busy) return
        _reviewing.value = Reviewing(busy = true)
        finish {
            val result = repository.review(jobId, workerId, userId, rating, comment)
            result.onSuccess {
                given.update { it + (workerId to rating) }
                people.refresh() // the average next to the name
            }
            // Said where it was written, as long as that is still open
            val refused = (result as? AppResult.Failure)?.error?.takeIf { messages.heard }
            if (refused == null) result.tell(UiText.Res(R.string.reviews_thanks))
            _reviewing.value = Reviewing(error = refused)
        }
    }
}
