package com.xirfadnet.app.ui.work

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.core.ui.ShowToasts
import com.xirfadnet.app.data.model.JobStatus
import com.xirfadnet.app.data.model.MyJob
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.ui.components.BadgeRow
import com.xirfadnet.app.ui.components.ButtonKind
import com.xirfadnet.app.ui.components.ButtonSize
import com.xirfadnet.app.ui.components.ConfirmDialog
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.JobStatusBadge
import com.xirfadnet.app.ui.components.LoadedRows
import com.xirfadnet.app.ui.components.PageGutter
import com.xirfadnet.app.ui.components.PageHeader
import com.xirfadnet.app.ui.components.Pill
import com.xirfadnet.app.ui.components.TimeText
import com.xirfadnet.app.ui.components.Tone
import com.xirfadnet.app.ui.components.UserText
import com.xirfadnet.app.ui.components.XnButton
import com.xirfadnet.app.ui.components.XnIconButton
import com.xirfadnet.app.ui.components.XnMenu
import com.xirfadnet.app.ui.components.XnMenuItem
import com.xirfadnet.app.ui.components.XnMenuLabel
import com.xirfadnet.app.ui.components.XnMenuLine
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.components.dotted
import com.xirfadnet.app.ui.components.gutter
import com.xirfadnet.app.ui.components.label
import com.xirfadnet.app.ui.components.payInLine
import com.xirfadnet.app.ui.navigation.ApplicantsRoute
import com.xirfadnet.app.ui.navigation.JobDetailRoute
import com.xirfadnet.app.ui.navigation.JobFormRoute
import com.xirfadnet.app.ui.navigation.Navigator
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.siteColors

/** The orange button to the form of a new job. */
@Composable
fun PostJobButton(nav: Navigator, size: ButtonSize = ButtonSize.Normal) =
    XnButton(stringResource(R.string.jobs_post), { nav.open(JobFormRoute()) }, kind = ButtonKind.Accent, size = size, icon = Lucide.Plus)

/** The employer's own jobs (MyJobs.tsx). */
@Composable
fun MyJobsScreen(nav: Navigator, viewModel: MyJobsViewModel = hiltViewModel()) {
    val jobs by viewModel.jobs.collectAsStateWithLifecycle()
    val ref by viewModel.reference.collectAsStateWithLifecycle()
    ShowToasts(viewModel.messages, nav::say)
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    LoadedRows(
        jobs, MyJob::id, viewModel::refresh,
        empty = {
            EmptyState(stringResource(R.string.myJobs_empty), icon = Lucide.Briefcase, description = stringResource(R.string.myJobs_emptyText)) {
                PostJobButton(nav)
            }
        },
        header = {
            item("title") {
                PageHeader(stringResource(R.string.myJobs_title), Modifier.gutter(), stringResource(R.string.myJobs_subtitle)) { PostJobButton(nav) }
            }
        },
    ) { job -> JobRow(job, ref, nav, onStatus = { viewModel.setStatus(job.id, it) }, onDelete = { deleting = job.id }) }
    deleting?.let { id ->
        ConfirmDialog(
            stringResource(R.string.myJobs_deleteTitle), stringResource(R.string.myJobs_deleteText), stringResource(R.string.common_delete),
            onConfirm = {
                viewModel.delete(id)
                deleting = null
            },
            onDismiss = { deleting = null }, destructive = true,
        )
    }
}

@Composable
private fun JobRow(job: MyJob, ref: ReferenceData, nav: Navigator, onStatus: (JobStatus) -> Unit, onDelete: () -> Unit) {
    val lang = currentLanguage()
    val quiet = siteColors.mutedText
    val new = job.newApplicants
    val all = job.applications.size
    Row(
        Modifier.fillMaxWidth().clickable { nav.open(JobDetailRoute(job.id)) }.padding(horizontal = PageGutter, vertical = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            BadgeRow {
                JobStatusBadge(job.status)
                if (!job.isApproved) Pill(stringResource(R.string.jobs_pendingApproval), Tone.Accent)
                if (new > 0) Pill(pluralStringResource(R.plurals.myJobs_newApplicants, new, new), Tone.Accent)
            }
            UserText(job.title, MaterialTheme.typography.titleSmall, Modifier.padding(top = 6.dp))
            Text(
                dotted(ref.tradeName(job.tradeId, lang), ref.locationName(job.locationId, lang), payInLine(job.payAmount, job.payType, lang)),
                style = MaterialTheme.typography.bodyMedium, color = quiet,
            )
            TimeText(Formatters.timeAgo(job.createdAt, lang), Modifier.padding(top = 4.dp))
            XnButton(
                pluralStringResource(R.plurals.myJobs_applicants, all, all), { nav.open(ApplicantsRoute(job.id)) }, Modifier.padding(top = 12.dp),
                kind = ButtonKind.Outline, size = ButtonSize.Small, icon = Lucide.Users,
            )
        }
        JobMenu(job, nav, onStatus, onDelete)
    }
}

@Composable
private fun JobMenu(job: MyJob, nav: Navigator, onStatus: (JobStatus) -> Unit, onDelete: () -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }

    /** What an entry of the menu does, once the menu is closed. */
    fun entry(action: () -> Unit): () -> Unit = {
        open = false
        action()
    }
    Box {
        XnIconButton(Lucide.MoreVertical, stringResource(R.string.common_actions), { open = true }, iconSize = 16.dp)
        XnMenu(open, { open = false }) {
            XnMenuItem(stringResource(R.string.common_view), entry { nav.open(JobDetailRoute(job.id)) }, icon = Lucide.Eye)
            XnMenuItem(stringResource(R.string.common_edit), entry { nav.open(JobFormRoute(job.id)) }, icon = Lucide.Pencil)
            XnMenuLine()
            XnMenuLabel(stringResource(R.string.myJobs_changeStatus))
            JobStatus.entries.filter { it != job.status }.forEach { status -> XnMenuItem(stringResource(status.label), entry { onStatus(status) }) }
            XnMenuLine()
            XnMenuItem(stringResource(R.string.common_delete), entry(onDelete), icon = Lucide.Trash, danger = true)
        }
    }
}
