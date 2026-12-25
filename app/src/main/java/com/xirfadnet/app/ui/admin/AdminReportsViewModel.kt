package com.xirfadnet.app.ui.admin

import androidx.lifecycle.SavedStateHandle
import com.xirfadnet.app.R
import com.xirfadnet.app.core.load.Pages
import com.xirfadnet.app.core.load.Topic
import com.xirfadnet.app.core.result.onSuccess
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.core.ui.kept
import com.xirfadnet.app.data.admin.AdminRepository
import com.xirfadnet.app.data.model.AdminReport
import com.xirfadnet.app.data.model.ReportStatus
import com.xirfadnet.app.ui.PageTools
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject

/** Reported users, jobs and tenders (Reports.tsx). */
@HiltViewModel
class AdminReportsViewModel @Inject constructor(
    handle: SavedStateHandle,
    tools: PageTools,
    private val repository: AdminRepository,
) : AdminViewModel(tools) {
    private val list = rows(
        chosen = handle.kept("tab", ReportStatus.Open),
        topic = Topic.Reports,
        id = AdminReport::id,
        saved = copies::reports,
        belongs = { status, report -> report.status == status },
        fetch = repository::reports,
    )
    val reports: StateFlow<Pages<AdminReport>> = list.state
    val tab: StateFlow<ReportStatus> = list.filter

    private val _notes = handle.kept("notes", emptyMap<String, String>())

    /** What is typed about a report and not sent yet. */
    val notes: StateFlow<Map<String, String>> = _notes.asStateFlow()

    fun refresh() = list.refresh()

    fun more() = list.more()

    fun select(tab: ReportStatus) = list.choose { tab }

    fun note(id: String, text: String) = _notes.update { it + (id to text) }

    fun setStatus(report: AdminReport, status: ReportStatus) = once(report.id) {
        val note = _notes.value[report.id].orEmpty().trim()
        list.change(report, { it.copy(status = status, adminNote = note.ifEmpty { it.adminNote }) }) { repository.setReportStatus(report, status, note) }
            .onSuccess { _notes.update { it - report.id } }
            .tell(UiText.Res(R.string.admin_reports_updated), Topic.Reports)
    }

    /** Suspends the reported user: every report about them shows it. */
    fun suspendUser(report: AdminReport) = once(report.id) {
        val user = report.targetUser ?: return@once
        list.change({ it.targetUser?.id == user.id }, { it.copy(targetUser = user.copy(isSuspended = true)) }) { repository.setSuspended(user.id, true) }
            .tell(UiText.Res(R.string.admin_users_suspended), Topic.Reports, Topic.Users, Topic.Profile)
    }

    /** Closes the reported job or tender and takes its approval back. */
    fun hide(report: AdminReport) = once(report.id) {
        val done = UiText.Res(R.string.admin_reports_jobHidden)
        report.targetJob?.let { job ->
            list.change({ it.targetJob?.id == job.id }, { it.copy(targetJob = job.copy(status = CLOSED)) }) {
                repository.updateJob(job.id, AdminRepository.HIDE)
            }.tell(done, Topic.Reports, Topic.Jobs)
        }
        report.targetTender?.let { tender ->
            list.change({ it.targetTender?.id == tender.id }, { it.copy(targetTender = tender.copy(status = CLOSED)) }) {
                repository.updateTender(tender.id, AdminRepository.HIDE)
            }.tell(done, Topic.Reports, Topic.Tenders)
        }
    }

    companion object {
        const val CLOSED = "closed"
    }
}
