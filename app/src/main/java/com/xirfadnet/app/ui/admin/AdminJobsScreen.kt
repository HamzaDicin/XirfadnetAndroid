package com.xirfadnet.app.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.ui.Loadable
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.core.ui.toLoadable
import com.xirfadnet.app.data.admin.ADMIN_PAGE
import com.xirfadnet.app.data.admin.AdminRepository
import com.xirfadnet.app.data.admin.JobFilter
import com.xirfadnet.app.data.auth.AuthRepository
import com.xirfadnet.app.data.model.AdminJobEdit
import com.xirfadnet.app.data.model.Job
import com.xirfadnet.app.data.model.JobEmployer
import com.xirfadnet.app.data.model.JobStatus
import com.xirfadnet.app.data.model.Page
import com.xirfadnet.app.data.model.PayType
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.data.reference.ReferenceRepository
import com.xirfadnet.app.ui.components.CardSkeletons
import com.xirfadnet.app.ui.components.ConfirmDialog
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.ErrorState
import com.xirfadnet.app.ui.components.FormField
import com.xirfadnet.app.ui.components.JobStatusBadge
import com.xirfadnet.app.ui.components.LocationPicker
import com.xirfadnet.app.ui.components.Picker
import com.xirfadnet.app.ui.components.PickerOption
import com.xirfadnet.app.ui.components.Pill
import com.xirfadnet.app.ui.components.Tone
import com.xirfadnet.app.ui.components.TradePicker
import com.xirfadnet.app.ui.components.XnCard
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.components.money
import com.xirfadnet.app.ui.jobs.PageTitle
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

data class JobsQuery(val filter: JobFilter = JobFilter(), val page: Int = 1)

data class AdminJobsState(val query: JobsQuery = JobsQuery(), val rows: Loadable<Page<Job>> = Loadable.Loading) {
    val total: Long get() = (rows as? Loadable.Ready)?.value?.total ?: 0
}

/** company_name || full_name, as the admin list shows the employer. */
fun JobEmployer?.adminName(): String = this?.employerProfile?.companyName?.takeIf { it.isNotBlank() } ?: this?.fullName.orEmpty()

/** Approval filter of AdminJobs.tsx: any, pending, approved. */
enum class Approval(val value: Boolean?) { Any(null), Pending(false), Approved(true) }

/** EditJobDialog only allows saving a title of 3 characters or more. */
object AdminJobRules {
    private const val MIN_TITLE = 3

    fun canSave(title: String): Boolean = title.trim().length >= MIN_TITLE
}

@OptIn(FlowPreview::class)
@HiltViewModel
class AdminJobsViewModel @Inject constructor(
    auth: AuthRepository,
    private val repository: AdminRepository,
    reference: ReferenceRepository,
) : AdminViewModel(auth) {
    private val _state = MutableStateFlow(AdminJobsState())
    val state: StateFlow<AdminJobsState> = _state.asStateFlow()
    private val _searchText = MutableStateFlow("")
    val searchText: StateFlow<String> = _searchText.asStateFlow()
    val names: StateFlow<ReferenceData> = reference.data.stateIn(viewModelScope, SharingStarted.Eagerly, ReferenceData())

    init {
        viewModelScope.launch {
            _searchText.drop(1).debounce(SEARCH_DEBOUNCE_MS).distinctUntilChanged().collect { text ->
                _state.update { it.copy(query = JobsQuery(it.query.filter.copy(search = text.trim()), 1)) }
            }
        }
        viewModelScope.launch {
            _state.map { it.query }.distinctUntilChanged().collectLatest { q ->
                val rows = repository.jobs(q.filter, (q.page - 1) * ADMIN_PAGE).toLoadable()
                _state.update { it.copy(rows = rows) }
            }
        }
    }

    fun search(text: String) {
        _searchText.value = text
    }

    fun status(status: JobStatus?) = _state.update { it.copy(query = JobsQuery(it.query.filter.copy(status = status), 1)) }

    fun approval(a: Approval) = _state.update { it.copy(query = JobsQuery(it.query.filter.copy(approved = a.value), 1)) }

    fun page(page: Int) = _state.update { it.copy(query = it.query.copy(page = page)) }

    fun reload() {
        val q = _state.value.query
        viewModelScope.launch { _state.update { it.copy(rows = repository.jobs(q.filter, (q.page - 1) * ADMIN_PAGE).toLoadable()) } }
    }

    fun setApproved(j: Job, approved: Boolean) = act(
        UiText.Res(if (approved) R.string.admin_jobs_approvedToast else R.string.admin_jobs_unapprovedToast),
        ::reload,
    ) { repository.updateJob(j.id, buildJsonObject { put("is_approved", approved) }) }

    fun close(j: Job) = act(UiText.Res(R.string.myJobs_statusChanged, listOf(UiText.Res(R.string.jobStatus_closed))), ::reload) {
        repository.updateJob(j.id, buildJsonObject { put("status", "closed") })
    }

    fun save(j: Job, edit: AdminJobEdit, done: () -> Unit) {
        if (!AdminJobRules.canSave(edit.title)) return
        act(UiText.Res(R.string.common_saved), { done(); reload() }) { repository.saveJob(j.id, edit) }
    }

    fun delete(j: Job, done: () -> Unit) = act(UiText.Res(R.string.myJobs_deleted), { done(); reload() }) { repository.deleteJob(j.id) }

    fun export(lang: AppLanguage) = export {
        val names = names.value
        when (val r = repository.allJobs(_state.value.query.filter)) {
            is AppResult.Failure -> r
            is AppResult.Success -> AppResult.Success(
                CsvTable(
                    "jobs",
                    listOf(
                        R.string.admin_csv_id, R.string.jobForm_title, R.string.jobForm_trade, R.string.jobForm_location, R.string.admin_csv_employer,
                        R.string.jobForm_workersNeeded, R.string.jobForm_payType, R.string.admin_csv_payDjf, R.string.jobForm_startDate,
                        R.string.jobForm_status, R.string.admin_csv_approved, R.string.admin_csv_created,
                    ).map { UiText.Res(it) },
                    r.value.map { j ->
                        listOf(
                            j.id, j.title, names.tradeName(j.tradeId, lang), names.locationName(j.locationId, lang), j.employer.adminName(), j.workersNeeded,
                            UiText.Res(if (j.payType == PayType.Daily) R.string.jobs_payDaily else R.string.jobs_payFixed), j.payAmount, j.startDate,
                            UiText.Res(AdminLabels.jobStatus(j.status)), yesNo(j.isApproved), j.createdAt,
                        )
                    },
                ),
            )
        }
    }

    private companion object {
        const val SEARCH_DEBOUNCE_MS = 350L
    }
}

data class AdminJobsActions(val job: (String) -> Unit, val message: (String) -> Unit)

/** AdminJobs.tsx */
@Composable
fun AdminJobsScreen(actions: AdminJobsActions, viewModel: AdminJobsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val searchText by viewModel.searchText.collectAsStateWithLifecycle()
    val names by viewModel.names.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val lang = currentLanguage()
    var editing by remember { mutableStateOf<Job?>(null) }
    var deleting by remember { mutableStateOf<Job?>(null) }
    AdminEvents(viewModel, actions.message)
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PageTitle(stringResource(R.string.admin_nav_jobs), pluralStringResource(R.plurals.admin_jobs_subtitle, state.total.toInt(), state.total.toInt()))
        ExportButton { viewModel.export(lang) }
        AdminSearch(searchText, viewModel::search, stringResource(R.string.jobs_searchPlaceholder))
        Picker(
            stringResource(R.string.jobForm_status),
            listOf(PickerOption<JobStatus?>(null, stringResource(R.string.admin_jobs_allStatuses))) +
                JobStatus.entries.map { PickerOption<JobStatus?>(it, stringResource(AdminLabels.jobStatus(it))) },
            state.query.filter.status,
            viewModel::status,
        )
        Picker(
            stringResource(R.string.admin_jobs_approval),
            listOf(
                PickerOption(Approval.Any, stringResource(R.string.admin_jobs_anyApproval)),
                PickerOption(Approval.Pending, stringResource(R.string.jobs_pendingApproval)),
                PickerOption(Approval.Approved, stringResource(R.string.admin_jobs_approved)),
            ),
            Approval.entries.first { it.value == state.query.filter.approved },
            viewModel::approval,
        )
        when (val rows = state.rows) {
            Loadable.Loading -> CardSkeletons()
            is Loadable.Failed -> ErrorState(viewModel::reload, error = rows.error)
            is Loadable.Ready -> if (rows.value.rows.isEmpty()) {
                EmptyState(stringResource(R.string.jobs_empty), icon = Icons.Outlined.WorkOutline)
            } else {
                rows.value.rows.forEach { j ->
                    JobRow(j, names, lang, viewModel, onView = { actions.job(j.id) }, onEdit = { editing = j }, onDelete = { deleting = j })
                }
            }
        }
        AdminPager(state.query.page, ADMIN_PAGE, state.total, viewModel::page)
    }
    editing?.let { j -> EditJobDialog(j, names, lang, busy, onSave = { e -> viewModel.save(j, e) { editing = null } }, onClose = { editing = null }) }
    deleting?.let { j ->
        ConfirmDialog(
            title = stringResource(R.string.myJobs_deleteTitle),
            text = stringResource(R.string.myJobs_deleteText),
            confirmLabel = stringResource(R.string.common_delete),
            onConfirm = { viewModel.delete(j) { deleting = null } },
            onDismiss = { deleting = null },
            destructive = true,
            busy = busy,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Suppress("LongParameterList")
@Composable
private fun JobRow(
    j: Job,
    names: ReferenceData,
    lang: AppLanguage,
    viewModel: AdminJobsViewModel,
    onView: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    XnCard(padding = 12.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                JobStatusBadge(j.status)
                if (!j.isApproved) Pill(stringResource(R.string.jobs_pendingApproval), Tone.Accent)
            }
            Text(j.title, fontWeight = FontWeight.SemiBold)
            Text(
                listOf(
                    j.employer.adminName(),
                    names.tradeName(j.tradeId, lang),
                    names.locationName(j.locationId, lang),
                    money(j.payAmount, lang, perDay = j.payType == PayType.Daily),
                    Formatters.date(j.createdAt, lang),
                ).filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                if (!j.isApproved) {
                    AdminAction(stringResource(R.string.admin_jobs_approve), { viewModel.setApproved(j, true) }, ActionTone.Success, Icons.Outlined.Check)
                } else {
                    AdminAction(stringResource(R.string.admin_jobs_unapprove), { viewModel.setApproved(j, false) })
                }
                if (j.status != JobStatus.Closed) AdminAction(stringResource(R.string.admin_jobs_close), { viewModel.close(j) })
                AdminIconAction(Icons.AutoMirrored.Outlined.OpenInNew, stringResource(R.string.common_view), onView)
                AdminIconAction(Icons.Outlined.Edit, stringResource(R.string.common_edit), onEdit)
                AdminIconAction(Icons.Outlined.Delete, stringResource(R.string.common_delete), onDelete, danger = true)
            }
        }
    }
}

@Composable
private fun EditJobDialog(j: Job, names: ReferenceData, lang: AppLanguage, busy: Boolean, onSave: (AdminJobEdit) -> Unit, onClose: () -> Unit) {
    var title by rememberSaveable(j.id) { mutableStateOf(j.title) }
    var description by rememberSaveable(j.id) { mutableStateOf(j.description) }
    var trade by rememberSaveable(j.id) { mutableStateOf(j.tradeId) }
    var location by rememberSaveable(j.id) { mutableStateOf(j.locationId) }
    var pay by rememberSaveable(j.id) { mutableStateOf(j.payAmount.toString()) }
    var workers by rememberSaveable(j.id) { mutableStateOf(j.workersNeeded.toString()) }
    var status by rememberSaveable(j.id) { mutableStateOf(j.status) }
    AdminDialog(
        title = stringResource(R.string.jobForm_editTitle),
        confirmLabel = stringResource(R.string.common_saveChanges),
        onConfirm = { onSave(AdminJobEdit(title, description, trade, location, pay, workers, status)) },
        onDismiss = onClose,
        busy = busy,
        confirmEnabled = AdminJobRules.canSave(title),
    ) {
        FormField(title, { title = it }, R.string.jobForm_title)
        TradePicker(names.trades, trade, { trade = it }, lang, label = stringResource(R.string.jobForm_trade))
        LocationPicker(names.locations, location, { location = it }, lang, label = stringResource(R.string.jobForm_location))
        FormField(pay, { pay = it.filter(Char::isDigit) }, R.string.admin_csv_payDjf, keyboardType = KeyboardType.Number)
        FormField(workers, { workers = it.filter(Char::isDigit) }, R.string.jobForm_workersNeeded, keyboardType = KeyboardType.Number)
        Picker(
            stringResource(R.string.jobForm_status),
            JobStatus.entries.map { PickerOption(it, stringResource(AdminLabels.jobStatus(it))) },
            status,
            { status = it },
        )
        FormField(description, { description = it }, R.string.jobForm_description, singleLine = false)
    }
}
