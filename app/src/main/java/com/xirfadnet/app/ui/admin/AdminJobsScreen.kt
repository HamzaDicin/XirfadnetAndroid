package com.xirfadnet.app.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.core.ui.ShowToasts
import com.xirfadnet.app.core.ui.asString
import com.xirfadnet.app.data.model.AdminJobEdit
import com.xirfadnet.app.data.model.Job
import com.xirfadnet.app.data.model.JobStatus
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.ui.components.BadgeRow
import com.xirfadnet.app.ui.components.DialogButtons
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.ErrorBanner
import com.xirfadnet.app.ui.components.FormField
import com.xirfadnet.app.ui.components.JobStatusBadge
import com.xirfadnet.app.ui.components.LocationPicker
import com.xirfadnet.app.ui.components.PageHeader
import com.xirfadnet.app.ui.components.PagedRows
import com.xirfadnet.app.ui.components.Picker
import com.xirfadnet.app.ui.components.PickerOption
import com.xirfadnet.app.ui.components.Pill
import com.xirfadnet.app.ui.components.SearchField
import com.xirfadnet.app.ui.components.Tone
import com.xirfadnet.app.ui.components.TradePicker
import com.xirfadnet.app.ui.components.UserText
import com.xirfadnet.app.ui.components.XnSheet
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.components.dotted
import com.xirfadnet.app.ui.components.gutter
import com.xirfadnet.app.ui.components.label
import com.xirfadnet.app.ui.components.payInLine
import com.xirfadnet.app.ui.navigation.JobDetailRoute
import com.xirfadnet.app.ui.navigation.Navigator
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.siteColors

/** All jobs (AdminJobs.tsx). */
@Composable
fun AdminJobsScreen(nav: Navigator, viewModel: AdminJobsViewModel = hiltViewModel()) {
    val jobs by viewModel.jobs.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val ref by viewModel.reference.collectAsStateWithLifecycle()
    val lang = currentLanguage()
    ShowToasts(viewModel.messages, nav::say)
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    PagedRows(
        jobs, Job::id, viewModel::refresh, viewModel::more,
        empty = { EmptyState(stringResource(R.string.jobs_empty), icon = Lucide.Briefcase) },
        ruled = false,
        padding = AdminPadding,
        header = {
            item("title") {
                PageHeader(stringResource(R.string.admin_nav_jobs), Modifier.gutter(), counted(jobs.total, R.plurals.admin_jobs_subtitle)) {
                    ExportButton(viewModel.csv, { viewModel.export(lang) })
                }
            }
            item("filters") { Filters(viewModel) }
        },
    ) { job ->
        RowCard {
            JobFacts(job, ref)
            ButtonsRow(Modifier.padding(top = 12.dp)) {
                val free = job.id !in busy
                if (job.isApproved) {
                    SmallButton(stringResource(R.string.admin_jobs_unapprove), { viewModel.setApproved(job, false) }, enabled = free)
                } else {
                    ApproveButton({ viewModel.setApproved(job, true) }, free)
                }
                if (job.status != JobStatus.Closed) SmallButton(stringResource(R.string.admin_jobs_close), { viewModel.close(job) }, enabled = free)
                RowIcon(Lucide.ExternalLink, stringResource(R.string.common_view), { nav.open(JobDetailRoute(job.id)) })
                RowIcon(Lucide.Pencil, stringResource(R.string.common_edit), { viewModel.edit(job) }, enabled = free)
                RowIcon(Lucide.Trash, stringResource(R.string.common_delete), { deleting = job.id }, siteColors.danger, free)
            }
        }
    }
    jobs.items.firstOrNull { it.id == deleting }?.let { job ->
        ConfirmDelete(
            stringResource(R.string.myJobs_deleteTitle), stringResource(R.string.myJobs_deleteText),
            onDelete = { viewModel.delete(job) }, onClose = { deleting = null },
        )
    }
    EditJobSheet(viewModel, ref)
}

@Composable
private fun Filters(viewModel: AdminJobsViewModel) {
    val query by viewModel.query.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    Column(Modifier.gutter().padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SearchField(query, viewModel::query, stringResource(R.string.jobs_searchPlaceholder), onSearch = viewModel::search)
        Picker(
            stringResource(R.string.jobForm_status),
            listOf(PickerOption<JobStatus?>(null, stringResource(R.string.admin_jobs_allStatuses))) + statusOptions(),
            filter.status, viewModel::status, showLabel = false,
        )
        Picker(
            stringResource(R.string.admin_jobs_approval),
            listOf(
                PickerOption(null, stringResource(R.string.admin_jobs_anyApproval)),
                PickerOption(false, stringResource(R.string.jobs_pendingApproval)),
                PickerOption(true, stringResource(R.string.admin_jobs_approved)),
            ),
            filter.approved, viewModel::approval, showLabel = false,
        )
    }
}

@Composable
private fun statusOptions(): List<PickerOption<JobStatus>> = JobStatus.entries.map { PickerOption(it, stringResource(it.label)) }

@Composable
private fun JobFacts(job: Job, ref: ReferenceData) {
    val lang = currentLanguage()
    BadgeRow {
        JobStatusBadge(job.status)
        if (!job.isApproved) Pill(stringResource(R.string.jobs_pendingApproval), Tone.Accent)
    }
    UserText(job.title, MaterialTheme.typography.titleSmall, Modifier.padding(top = 4.dp))
    Text(
        dotted(
            job.employer.adminName(), ref.tradeName(job.tradeId, lang), ref.locationName(job.locationId, lang),
            payInLine(job.payAmount, job.payType, lang), Formatters.date(job.createdAt, lang),
        ),
        style = MaterialTheme.typography.bodyMedium, color = siteColors.mutedText,
    )
}

/** What the admin may change about a job (EditJobDialog). */
@Composable
private fun EditJobSheet(viewModel: AdminJobsViewModel, ref: ReferenceData) {
    val state by viewModel.editing.state.collectAsStateWithLifecycle()
    val job = state.form?.edit ?: return
    val lang = currentLanguage()
    val change: ((AdminJobEdit) -> AdminJobEdit) -> Unit = { part -> viewModel.editing.edit { it.copy(edit = part(it.edit)) } }
    XnSheet(
        stringResource(R.string.jobForm_editTitle), viewModel.editing::close, busy = state.sending,
        footer = { close -> DialogButtons(stringResource(R.string.common_saveChanges), viewModel::save, close, busy = state.sending) },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            FormField(job.title, { v -> change { it.copy(title = v) } }, R.string.jobForm_title, error = state.errors["title"])
            TradePicker(ref.trades, job.tradeId, { v -> change { it.copy(tradeId = v) } }, lang, label = stringResource(R.string.jobForm_trade))
            LocationPicker(ref.locations, job.locationId, { v -> change { it.copy(locationId = v) } }, lang, label = stringResource(R.string.jobForm_location))
            FormField(
                job.payAmount, { v -> change { it.copy(payAmount = v) } }, R.string.admin_csv_payDjf,
                error = state.errors["pay"], ltr = true, keyboardType = KeyboardType.Number,
            )
            FormField(
                job.workersNeeded, { v -> change { it.copy(workersNeeded = v) } }, R.string.jobForm_workersNeeded,
                error = state.errors["workers"], ltr = true, keyboardType = KeyboardType.Number,
            )
            Picker(stringResource(R.string.jobForm_status), statusOptions(), job.status, { v -> change { it.copy(status = v) } })
            FormField(
                job.description, { v -> change { it.copy(description = v) } }, R.string.jobForm_description,
                error = state.errors["description"], singleLine = false, rows = 5,
            )
            state.error?.let { ErrorBanner(it.asString()) }
        }
    }
}
