package com.xirfadnet.app.ui.admin

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.core.i18n.Txt
import com.xirfadnet.app.core.load.Pages
import com.xirfadnet.app.core.load.Topic
import com.xirfadnet.app.core.result.map
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.core.ui.kept
import com.xirfadnet.app.core.validation.Validators
import com.xirfadnet.app.data.admin.AdminRepository
import com.xirfadnet.app.data.admin.JobFilter
import com.xirfadnet.app.data.admin.everything
import com.xirfadnet.app.data.model.AdminJobEdit
import com.xirfadnet.app.data.model.Job
import com.xirfadnet.app.data.model.JobEmployer
import com.xirfadnet.app.data.model.JobStatus
import com.xirfadnet.app.ui.PageTools
import com.xirfadnet.app.ui.work.JobRules
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import javax.inject.Inject

/** AdminJobs.tsx jobEmployer(): the company name first, then the person's name. */
fun JobEmployer?.adminName(): String = this?.employerProfile?.companyName?.takeIf { it.isNotBlank() } ?: this?.fullName.orEmpty()

/** Approval filter of AdminJobs.tsx: any, pending, approved. */
enum class Approval(val value: Boolean?) { Any(null), Pending(false), Approved(true) }

/** A job, and what is being changed about it. */
@Serializable
data class EditedJob(val id: String, val edit: AdminJobEdit)

/** The mistakes the database would refuse: field → message. The website only asks for a title. */
fun AdminJobEdit.errors(): Map<String, Int> = buildMap {
    Validators.text(title, JobRules.TITLE_MIN, JobRules.TITLE_MAX)?.let { put("title", it) }
    Validators.requiredInt(payAmount, 0, JobRules.PAY_MAX)?.let { put("pay", it) }
    Validators.requiredInt(workersNeeded, JobRules.WORKERS_MIN, JobRules.WORKERS_MAX)?.let { put("workers", it) }
    Validators.text(description, 0, JobRules.DESCRIPTION_MAX)?.let { put("description", it) }
}

/** The job as it is once [edit] is saved; [edit] has no mistakes. */
private fun Job.with(edit: AdminJobEdit) = copy(
    title = edit.title.trim(), description = edit.description.trim(), tradeId = edit.tradeId, locationId = edit.locationId,
    payAmount = edit.payAmount.trim().toLong(), workersNeeded = edit.workersNeeded.trim().toInt(), status = edit.status,
)

private fun JobFilter.fits(job: Job) = (status == null || status == job.status) && (approved == null || approved == job.isApproved)

/** All jobs (AdminJobs.tsx). */
@HiltViewModel
class AdminJobsViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val tools: PageTools,
    private val repository: AdminRepository,
) : AdminViewModel(tools) {
    private val list = rows(
        chosen = handle.kept("filter", JobFilter()),
        topic = Topic.Jobs,
        id = Job::id,
        saved = { filter -> copies.allJobs.takeIf { filter == JobFilter() } },
        belongs = JobFilter::fits,
        fetch = repository::jobs,
    )
    val jobs: StateFlow<Pages<Job>> = list.state
    val filter: StateFlow<JobFilter> = list.filter

    private val box = SearchBox(viewModelScope, list.filter.value.search) { text -> list.choose { it.copy(search = text) } }
    val query: StateFlow<String> = box.text

    val editing = SheetForm(this, handle, "edited", EditedJob.serializer(), check = { it.edit.errors() })
    val csv = CsvExport(viewModelScope, messages::show)

    fun refresh() = list.refresh()

    fun more() = list.more()

    fun query(text: String) = box.type(text)

    fun search() = box.search()

    fun status(status: JobStatus?) = list.choose { it.copy(status = status) }

    fun approval(approved: Boolean?) = list.choose { it.copy(approved = approved) }

    fun setApproved(job: Job, approved: Boolean) = once(job.id) {
        list.change(job, { it.copy(isApproved = approved) }) { repository.updateJob(job.id, buildJsonObject { put("is_approved", approved) }) }
            .tell(UiText.Res(if (approved) R.string.admin_jobs_approvedToast else R.string.admin_jobs_unapprovedToast), Topic.Jobs)
    }

    fun close(job: Job) = once(job.id) {
        list.change(job, { it.copy(status = JobStatus.Closed) }) { repository.updateJob(job.id, buildJsonObject { put("status", "closed") }) }
            .tell(Txt.myJobs_statusChanged(UiText.Res(R.string.jobStatus_closed)), Topic.Jobs)
    }

    fun delete(job: Job) = once(job.id) {
        list.remove(job) { repository.deleteJob(job.id) }.tell(UiText.Res(R.string.myJobs_deleted), Topic.Jobs)
    }

    fun edit(job: Job) = editing.open(EditedJob(job.id, AdminJobEdit.of(job)))

    fun save() = editing.send { (id, edit) ->
        list.change({ it.id == id }, { it.with(edit) }) { repository.saveJob(id, edit) }.told(UiText.Res(R.string.common_saved), Topic.Jobs)
    }

    fun export(lang: AppLanguage) = csv.start {
        val filter = list.filter.value
        val names = tools.reference.data.first()
        ask { everything(Job::id) { offset, limit -> repository.jobs(filter, offset, limit) }.map { jobsCsv(it, names, lang) } }
    }
}
