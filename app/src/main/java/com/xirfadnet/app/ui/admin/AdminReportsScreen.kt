package com.xirfadnet.app.ui.admin

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.core.ui.ShowToasts
import com.xirfadnet.app.data.model.AdminReport
import com.xirfadnet.app.data.model.ReportStatus
import com.xirfadnet.app.data.model.ReportTarget
import com.xirfadnet.app.data.model.Role as UserRole
import com.xirfadnet.app.ui.components.BadgeRow
import com.xirfadnet.app.ui.components.ButtonKind
import com.xirfadnet.app.ui.components.ButtonSize
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.FormField
import com.xirfadnet.app.ui.components.PageHeader
import com.xirfadnet.app.ui.components.PagedRows
import com.xirfadnet.app.ui.components.PickerOption
import com.xirfadnet.app.ui.components.Pill
import com.xirfadnet.app.ui.components.TimeText
import com.xirfadnet.app.ui.components.Tone
import com.xirfadnet.app.ui.components.UserText
import com.xirfadnet.app.ui.components.XnButton
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.components.dotted
import com.xirfadnet.app.ui.components.gutter
import com.xirfadnet.app.ui.navigation.JobDetailRoute
import com.xirfadnet.app.ui.navigation.Navigator
import com.xirfadnet.app.ui.navigation.TenderDetailRoute
import com.xirfadnet.app.ui.navigation.WorkerDetailRoute
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.siteColors

/** What users have reported (Reports.tsx). */
@Composable
fun AdminReportsScreen(nav: Navigator, viewModel: AdminReportsViewModel = hiltViewModel()) {
    val reports by viewModel.reports.collectAsStateWithLifecycle()
    val tab by viewModel.tab.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    ShowToasts(viewModel.messages, nav::say)
    PagedRows(
        reports, AdminReport::id, viewModel::refresh, viewModel::more,
        empty = { EmptyState(stringResource(R.string.admin_reports_empty), icon = Lucide.Flag) },
        ruled = false,
        padding = AdminPadding,
        header = {
            item("title") {
                PageHeader(stringResource(R.string.admin_nav_reports), Modifier.gutter(), stringResource(R.string.admin_reports_subtitle))
            }
            item("tabs") {
                ListTabs(ReportStatus.entries.map { PickerOption(it, stringResource(AdminLabels.reportStatus(it))) }, tab, viewModel::select)
            }
        },
    ) { report ->
        RowCard {
            ReportFacts(report, nav)
            val free = report.id !in busy
            if (report.status == ReportStatus.Open) {
                Answer(report, notes[report.id].orEmpty(), free, viewModel)
            } else {
                XnButton(
                    stringResource(R.string.admin_reports_reopen), { viewModel.setStatus(report, ReportStatus.Open) }, Modifier.padding(top = 8.dp),
                    ButtonKind.Ghost, ButtonSize.Small, enabled = free,
                )
            }
        }
    }
}

/** Who reported what, and why. */
@Composable
private fun ReportFacts(report: AdminReport, nav: Navigator) {
    val style = MaterialTheme.typography.bodyMedium
    BadgeRow {
        ReportBadge(report.status)
        Text(stringResource(AdminLabels.reportReason(report.reason)), style = MaterialTheme.typography.labelLarge)
        val name = report.reporter?.fullName?.ifBlank { null } ?: stringResource(R.string.app_none)
        val since = Formatters.timeAgo(report.createdAt, currentLanguage())
        TimeText("· " + dotted(stringResource(R.string.admin_reports_by, name), since))
    }
    val (icon, target, page) = report.target()
    IconLine(icon, Modifier.padding(top = 8.dp), siteColors.mutedText) {
        if (target == null) {
            Text(stringResource(R.string.admin_reports_deleted), style = style)
        } else {
            NameLink(target, style.copy(fontWeight = FontWeight.Medium), page, nav)
        }
    }
    report.details?.takeIf { it.isNotBlank() }?.let { Quote(it) }
    report.adminNote?.takeIf { it.isNotBlank() }?.let {
        UserText(stringResource(R.string.admin_reports_note) + ": " + it, style, Modifier.padding(top = 8.dp), siteColors.mutedText)
    }
}

@Composable
private fun ReportBadge(status: ReportStatus) = Pill(
    stringResource(AdminLabels.reportStatus(status)),
    when (status) {
        ReportStatus.Open -> Tone.Accent
        ReportStatus.Resolved -> Tone.Success
        ReportStatus.Dismissed -> Tone.Muted
    },
)

/** What was reported: its picture, its name (null when it is gone), and where to look at it. */
private fun AdminReport.target(): Triple<ImageVector, String?, Any?> = when (targetType) {
    ReportTarget.User -> Triple(Lucide.User, targetUser?.fullName, targetUser?.takeIf { it.role == UserRole.Worker }?.let { WorkerDetailRoute(it.id) })
    ReportTarget.Job -> Triple(Lucide.Briefcase, targetJob?.title, targetJob?.let { JobDetailRoute(it.id) })
    ReportTarget.Tender -> Triple(Lucide.FileText, targetTender?.title, targetTender?.let { TenderDetailRoute(it.id) })
}

/** What can be done about an open report, with a note for the other admins. */
@Composable
private fun Answer(report: AdminReport, note: String, free: Boolean, viewModel: AdminReportsViewModel) {
    FormField(
        note, { viewModel.note(report.id, it) }, R.string.admin_reports_notePlaceholder, Modifier.padding(top = 12.dp),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), showLabel = false,
    )
    ButtonsRow(Modifier.padding(top = 8.dp), gap = 8.dp) {
        val item = report.targetJob ?: report.targetTender
        if (report.targetUser?.isSuspended == false) StopButton(R.string.admin_users_suspend, { viewModel.suspendUser(report) }, free)
        if (item != null && item.status != AdminReportsViewModel.CLOSED) StopButton(R.string.admin_reports_hideJob, { viewModel.hide(report) }, free)
        XnButton(
            stringResource(R.string.admin_reports_resolve), { viewModel.setStatus(report, ReportStatus.Resolved) },
            size = ButtonSize.Small, icon = Lucide.CheckCircle, enabled = free,
        )
        SmallButton(stringResource(R.string.admin_reports_dismiss), { viewModel.setStatus(report, ReportStatus.Dismissed) }, Lucide.XCircle, enabled = free)
    }
}

@Composable
private fun StopButton(@StringRes text: Int, onClick: () -> Unit, enabled: Boolean) =
    XnButton(stringResource(text), onClick, kind = ButtonKind.Danger, size = ButtonSize.Small, icon = Lucide.Ban, enabled = enabled)
