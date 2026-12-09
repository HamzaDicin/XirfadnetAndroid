package com.xirfadnet.app.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.HighlightOff
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.core.ui.Loadable
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.core.ui.toLoadable
import com.xirfadnet.app.data.admin.AdminRepository
import com.xirfadnet.app.data.auth.AuthRepository
import com.xirfadnet.app.data.model.AdminReport
import com.xirfadnet.app.data.model.AdminReview
import com.xirfadnet.app.data.model.ReportStatus
import com.xirfadnet.app.data.model.ReportTarget
import com.xirfadnet.app.data.model.ReviewTab
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.ui.components.CardSkeletons
import com.xirfadnet.app.ui.components.ConfirmDialog
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.ErrorState
import com.xirfadnet.app.ui.components.InfoBox
import com.xirfadnet.app.ui.components.Pill
import com.xirfadnet.app.ui.components.RatingStars
import com.xirfadnet.app.ui.components.Tone
import com.xirfadnet.app.ui.components.XnCard
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.jobs.PageTitle
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A list page with tabs (Reports, Reviews): the tab and its rows. */
data class TabbedList<T, R>(val tab: T, val rows: Loadable<List<R>> = Loadable.Loading)

@HiltViewModel
class AdminReportsViewModel @Inject constructor(auth: AuthRepository, private val repository: AdminRepository) : AdminViewModel(auth) {
    private val _state = MutableStateFlow(TabbedList<ReportStatus, AdminReport>(ReportStatus.Open))
    val state: StateFlow<TabbedList<ReportStatus, AdminReport>> = _state.asStateFlow()

    init {
        load()
    }

    fun tab(tab: ReportStatus) {
        _state.update { TabbedList(tab) }
        load()
    }

    fun load() {
        val tab = _state.value.tab
        viewModelScope.launch {
            val rows = repository.reports(tab).toLoadable()
            _state.update { if (it.tab == tab) it.copy(rows = rows) else it }
        }
    }

    fun setStatus(r: AdminReport, status: ReportStatus, note: String) =
        act(UiText.Res(R.string.admin_reports_updated), ::load) { repository.setReportStatus(r, status, note) }

    fun suspend(userId: String) = act(UiText.Res(R.string.admin_users_suspended), ::load) { repository.setSuspended(userId, true) }

    fun hideJob(jobId: String) = act(UiText.Res(R.string.admin_reports_jobHidden), ::load) { repository.updateJob(jobId, AdminRepository.HIDE) }

    fun hideTender(tenderId: String) = act(UiText.Res(R.string.admin_reports_jobHidden), ::load) { repository.updateTender(tenderId, AdminRepository.HIDE) }
}

data class AdminReportsActions(val worker: (String) -> Unit, val job: (String) -> Unit, val tender: (String) -> Unit, val message: (String) -> Unit)

/** Reports.tsx */
@Composable
fun AdminReportsScreen(actions: AdminReportsActions, viewModel: AdminReportsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val notes = remember { mutableStateMapOf<String, String>() }
    AdminEvents(viewModel, actions.message)
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PageTitle(stringResource(R.string.admin_nav_reports), stringResource(R.string.admin_reports_subtitle))
        AdminTabs(ReportStatus.entries.map { it to stringResource(AdminLabels.reportStatus(it)) }, state.tab, viewModel::tab)
        when (val rows = state.rows) {
            Loadable.Loading -> CardSkeletons()
            is Loadable.Failed -> ErrorState(viewModel::load, error = rows.error)
            is Loadable.Ready -> if (rows.value.isEmpty()) {
                EmptyState(stringResource(R.string.admin_reports_empty), icon = Icons.Outlined.Flag)
            } else {
                rows.value.forEach { r -> ReportCard(r, notes[r.id].orEmpty(), { notes[r.id] = it }, viewModel, actions) }
            }
        }
    }
}

@Composable
private fun ReportStatusPill(s: ReportStatus) = Pill(
    stringResource(AdminLabels.reportStatus(s)),
    when (s) {
        ReportStatus.Open -> Tone.Accent
        ReportStatus.Resolved -> Tone.Success
        ReportStatus.Dismissed -> Tone.Muted
    },
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReportCard(r: AdminReport, note: String, onNote: (String) -> Unit, viewModel: AdminReportsViewModel, actions: AdminReportsActions) {
    val lang = currentLanguage()
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    XnCard(padding = 12.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                ReportStatusPill(r.status)
                Text(stringResource(AdminLabels.reportReason(r.reason)), fontWeight = FontWeight.SemiBold)
                Text(
                    "· " + stringResource(R.string.admin_reports_by, r.reporter?.fullName ?: "—") + " · " + Formatters.timeAgo(r.createdAt, lang),
                    style = MaterialTheme.typography.bodySmall,
                    color = muted,
                )
            }
            ReportTargetLine(r, actions)
            r.details?.takeIf { it.isNotBlank() }?.let { InfoBox { Text(it, style = MaterialTheme.typography.bodyMedium) } }
            r.adminNote?.takeIf { it.isNotBlank() }?.let {
                Text(stringResource(R.string.admin_reports_note) + ": " + it, style = MaterialTheme.typography.bodyMedium, color = muted)
            }
            if (r.status == ReportStatus.Open) {
                OutlinedTextField(
                    value = note,
                    onValueChange = onNote,
                    modifier = Modifier.heightIn(min = 48.dp),
                    singleLine = true,
                    label = { Text(stringResource(R.string.admin_reports_note)) },
                    placeholder = { Text(stringResource(R.string.admin_reports_notePlaceholder)) },
                    shape = MaterialTheme.shapes.medium,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    r.targetUser?.takeIf { !it.isSuspended }?.let { u ->
                        AdminAction(stringResource(R.string.admin_users_suspend), { viewModel.suspend(u.id) }, ActionTone.Danger, Icons.Outlined.Block)
                    }
                    r.targetTender?.takeIf { it.status != "closed" }?.let { t ->
                        AdminAction(stringResource(R.string.admin_reports_hideJob), { viewModel.hideTender(t.id) }, ActionTone.Danger, Icons.Outlined.Block)
                    }
                    r.targetJob?.takeIf { it.status != "closed" }?.let { j ->
                        AdminAction(stringResource(R.string.admin_reports_hideJob), { viewModel.hideJob(j.id) }, ActionTone.Danger, Icons.Outlined.Block)
                    }
                    AdminAction(
                        stringResource(R.string.admin_reports_resolve),
                        { viewModel.setStatus(r, ReportStatus.Resolved, note) },
                        ActionTone.Success,
                        Icons.Outlined.CheckCircle,
                    )
                    AdminAction(
                        stringResource(R.string.admin_reports_dismiss),
                        { viewModel.setStatus(r, ReportStatus.Dismissed, note) },
                        icon = Icons.Outlined.HighlightOff,
                    )
                }
            } else {
                TextButton(onClick = { viewModel.setStatus(r, ReportStatus.Open, note) }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.admin_reports_reopen))
                }
            }
        }
    }
}

/** The reported user, job or tender; a link when it can be opened, "Deleted" when it is gone. */
@Composable
private fun ReportTargetLine(r: AdminReport, actions: AdminReportsActions) {
    val deleted = stringResource(R.string.admin_reports_deleted)
    val (icon: ImageVector, label: String, open: (() -> Unit)?) = when (r.targetType) {
        ReportTarget.User -> Triple(
            Icons.Outlined.Person,
            r.targetUser?.fullName ?: deleted,
            r.targetUser?.takeIf { it.role == Role.Worker }?.let { u -> { actions.worker(u.id) } },
        )
        ReportTarget.Tender -> Triple(Icons.Outlined.Description, r.targetTender?.title ?: deleted, r.targetTender?.let { t -> { actions.tender(t.id) } })
        ReportTarget.Job -> Triple(Icons.Outlined.WorkOutline, r.targetJob?.title ?: deleted, r.targetJob?.let { j -> { actions.job(j.id) } })
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
        if (open != null) {
            TextButton(onClick = open, modifier = Modifier.heightIn(min = 48.dp)) { Text(label, fontWeight = FontWeight.Medium) }
        } else {
            Text(label, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 8.dp))
        }
    }
}

@HiltViewModel
class AdminReviewsViewModel @Inject constructor(auth: AuthRepository, private val repository: AdminRepository) : AdminViewModel(auth) {
    private val _state = MutableStateFlow(TabbedList<ReviewTab, AdminReview>(ReviewTab.All))
    val state: StateFlow<TabbedList<ReviewTab, AdminReview>> = _state.asStateFlow()

    init {
        load()
    }

    fun tab(tab: ReviewTab) {
        _state.update { TabbedList(tab) }
        load()
    }

    fun load() {
        val tab = _state.value.tab
        viewModelScope.launch {
            val rows = repository.reviews(tab).toLoadable()
            _state.update { if (it.tab == tab) it.copy(rows = rows) else it }
        }
    }

    fun toggle(r: AdminReview) = act(UiText.Res(if (r.isHidden) R.string.admin_reviews_shown else R.string.admin_reviews_hidden), ::load) {
        repository.setReviewHidden(r.id, !r.isHidden)
    }

    fun delete(r: AdminReview, done: () -> Unit) = act(UiText.Res(R.string.admin_reviews_deleted), { done(); load() }) { repository.deleteReview(r.id) }
}

/** AdminReviews.tsx */
@Composable
fun AdminReviewsScreen(worker: (String) -> Unit, message: (String) -> Unit, viewModel: AdminReviewsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    var deleting by remember { mutableStateOf<AdminReview?>(null) }
    AdminEvents(viewModel, message)
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PageTitle(stringResource(R.string.admin_nav_reviews), stringResource(R.string.admin_reviews_subtitle))
        AdminTabs(
            listOf(
                ReviewTab.All to stringResource(R.string.common_all),
                ReviewTab.Low to stringResource(R.string.admin_reviews_low),
                ReviewTab.Hidden to stringResource(R.string.admin_reviews_hiddenTab),
            ),
            state.tab,
            viewModel::tab,
        )
        when (val rows = state.rows) {
            Loadable.Loading -> CardSkeletons()
            is Loadable.Failed -> ErrorState(viewModel::load, error = rows.error)
            is Loadable.Ready -> if (rows.value.isEmpty()) {
                EmptyState(stringResource(R.string.reviews_empty), icon = Icons.Outlined.StarOutline)
            } else {
                rows.value.forEach { r -> ReviewCard(r, worker, onToggle = { viewModel.toggle(r) }, onDelete = { deleting = r }) }
            }
        }
    }
    deleting?.let { r ->
        ConfirmDialog(
            title = stringResource(R.string.admin_reviews_deleteTitle),
            text = stringResource(R.string.admin_reviews_deleteText),
            confirmLabel = stringResource(R.string.common_delete),
            onConfirm = { viewModel.delete(r) { deleting = null } },
            onDismiss = { deleting = null },
            destructive = true,
            busy = busy,
        )
    }
}

@Composable
private fun ReviewCard(r: AdminReview, worker: (String) -> Unit, onToggle: () -> Unit, onDelete: () -> Unit) {
    val lang = currentLanguage()
    XnCard(padding = 12.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RatingStars(r.rating.toDouble(), lang)
                if (r.isHidden) Pill(stringResource(R.string.admin_reviews_hiddenBadge), Tone.Muted)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.admin_reviews_line, r.employer?.fullName ?: "—"), style = MaterialTheme.typography.bodyMedium)
                val w = r.worker
                if (w != null) {
                    TextButton(onClick = { worker(w.id) }, modifier = Modifier.heightIn(min = 48.dp)) { Text(w.fullName, fontWeight = FontWeight.Medium) }
                } else {
                    Text(" —")
                }
            }
            Text(
                listOfNotNull(r.job?.title, Formatters.date(r.createdAt, lang)).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            r.comment?.takeIf { it.isNotBlank() }?.let { InfoBox { Text(it, style = MaterialTheme.typography.bodyMedium) } }
            Row(verticalAlignment = Alignment.CenterVertically) {
                AdminAction(
                    stringResource(if (r.isHidden) R.string.admin_reviews_show else R.string.admin_reviews_hide),
                    onToggle,
                    icon = if (r.isHidden) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                )
                AdminIconAction(Icons.Outlined.Delete, stringResource(R.string.common_delete), onDelete, danger = true)
            }
        }
    }
}
