package com.xirfadnet.app.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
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
import com.xirfadnet.app.data.auth.AuthRepository
import com.xirfadnet.app.data.model.AdminTender
import com.xirfadnet.app.data.model.Page
import com.xirfadnet.app.data.model.TenderStatus
import com.xirfadnet.app.data.model.TenderTab
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.data.reference.ReferenceRepository
import com.xirfadnet.app.ui.components.CardSkeletons
import com.xirfadnet.app.ui.components.ConfirmDialog
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.ErrorState
import com.xirfadnet.app.ui.components.Pill
import com.xirfadnet.app.ui.components.TenderStatusBadge
import com.xirfadnet.app.ui.components.Tone
import com.xirfadnet.app.ui.components.XnCard
import com.xirfadnet.app.ui.components.budgetText
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.jobs.PageTitle
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

data class AdminTendersState(val tab: TenderTab = TenderTab.Pending, val page: Int = 1, val rows: Loadable<Page<AdminTender>> = Loadable.Loading) {
    val total: Long get() = (rows as? Loadable.Ready)?.value?.total ?: 0
}

@HiltViewModel
class AdminTendersViewModel @Inject constructor(
    auth: AuthRepository,
    private val repository: AdminRepository,
    reference: ReferenceRepository,
) : AdminViewModel(auth) {
    private val _state = MutableStateFlow(AdminTendersState())
    val state: StateFlow<AdminTendersState> = _state.asStateFlow()
    val names: StateFlow<ReferenceData> = reference.data.stateIn(viewModelScope, SharingStarted.Eagerly, ReferenceData())

    init {
        viewModelScope.launch {
            _state.map { it.tab to it.page }.distinctUntilChanged().collectLatest { (tab, page) ->
                val rows = repository.tenders(tab, (page - 1) * ADMIN_PAGE).toLoadable()
                _state.update { it.copy(rows = rows) }
            }
        }
    }

    fun tab(tab: TenderTab) = _state.update { it.copy(tab = tab, page = 1, rows = Loadable.Loading) }

    fun page(page: Int) = _state.update { it.copy(page = page) }

    fun reload() {
        val s = _state.value
        viewModelScope.launch { _state.update { it.copy(rows = repository.tenders(s.tab, (s.page - 1) * ADMIN_PAGE).toLoadable()) } }
    }

    fun setApproved(x: AdminTender, approved: Boolean) = act(
        UiText.Res(if (approved) R.string.admin_tenders_approvedToast else R.string.admin_jobs_unapprovedToast),
        ::reload,
    ) { repository.updateTender(x.id, buildJsonObject { put("is_approved", approved) }) }

    fun close(x: AdminTender) = act(UiText.Res(R.string.tenders_statusChanged, listOf(UiText.Res(R.string.tenderStatus_closed))), ::reload) {
        repository.updateTender(x.id, buildJsonObject { put("status", "closed") })
    }

    fun delete(x: AdminTender, done: () -> Unit) = act(UiText.Res(R.string.tenders_deleted), { done(); reload() }) { repository.deleteTender(x.id) }

    fun export(lang: AppLanguage) = export {
        val names = names.value
        when (val r = repository.allTenders(_state.value.tab)) {
            is AppResult.Failure -> r
            is AppResult.Success -> AppResult.Success(
                CsvTable(
                    "tenders",
                    listOf(
                        R.string.admin_csv_id, R.string.tenders_fTitle, R.string.tenders_fTrade, R.string.jobForm_location, R.string.tenders_fBudgetMin,
                        R.string.tenders_fBudgetMax, R.string.tenders_fDeadline, R.string.admin_csv_name, R.string.admin_csv_phone, R.string.admin_csv_email,
                        R.string.jobForm_status, R.string.admin_csv_approved, R.string.tenders_quotes, R.string.admin_csv_created,
                    ).map { UiText.Res(it) },
                    r.value.map { x ->
                        listOf(
                            x.id, x.title, names.tradeName(x.tradeId, lang), names.locationName(x.locationId, lang), x.budgetMin, x.budgetMax, x.deadline,
                            x.contactName, x.contactPhone, x.contactEmail, UiText.Res(AdminLabels.tenderStatus(x.status)), yesNo(x.isApproved),
                            x.bidCount, x.createdAt,
                        )
                    },
                ),
            )
        }
    }
}

data class AdminTendersActions(val tender: (String) -> Unit, val message: (String) -> Unit)

/** AdminTenders.tsx */
@Composable
fun AdminTendersScreen(actions: AdminTendersActions, viewModel: AdminTendersViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val names by viewModel.names.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val lang = currentLanguage()
    var deleting by remember { mutableStateOf<AdminTender?>(null) }
    AdminEvents(viewModel, actions.message)
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PageTitle(stringResource(R.string.admin_nav_tenders), stringResource(R.string.admin_tenders_subtitle))
        ExportButton { viewModel.export(lang) }
        AdminTabs(
            listOf(
                TenderTab.Pending to stringResource(R.string.jobs_pendingApproval),
                TenderTab.Approved to stringResource(R.string.admin_jobs_approved),
                TenderTab.All to stringResource(R.string.common_all),
            ),
            state.tab,
            viewModel::tab,
        )
        when (val rows = state.rows) {
            Loadable.Loading -> CardSkeletons()
            is Loadable.Failed -> ErrorState(viewModel::reload, error = rows.error)
            is Loadable.Ready -> if (rows.value.rows.isEmpty()) {
                EmptyState(stringResource(R.string.tenders_empty), icon = Icons.Outlined.Description)
            } else {
                rows.value.rows.forEach { x -> TenderRow(x, names, lang, viewModel, onView = { actions.tender(x.id) }, onDelete = { deleting = x }) }
            }
        }
        AdminPager(state.page, ADMIN_PAGE, state.total, viewModel::page)
    }
    deleting?.let { x ->
        ConfirmDialog(
            title = stringResource(R.string.tenders_deleteTitle),
            text = stringResource(R.string.tenders_deleteText),
            confirmLabel = stringResource(R.string.common_delete),
            onConfirm = { viewModel.delete(x) { deleting = null } },
            onDismiss = { deleting = null },
            destructive = true,
            busy = busy,
        )
    }
}

private val Ltr = TextStyle(textDirection = TextDirection.Ltr)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TenderRow(x: AdminTender, names: ReferenceData, lang: AppLanguage, viewModel: AdminTendersViewModel, onView: () -> Unit, onDelete: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    XnCard(padding = 12.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                TenderStatusBadge(x.status)
                if (!x.isApproved) Pill(stringResource(R.string.jobs_pendingApproval), Tone.Accent)
                Text(
                    pluralStringResource(R.plurals.tenders_quotesCount, x.bidCount, x.bidCount) + " · " +
                        Formatters.date(x.createdAt, lang) + " " + Formatters.time(x.createdAt, lang),
                    style = MaterialTheme.typography.bodySmall,
                    color = muted,
                )
                if (x.createdBy == null) Pill(stringResource(R.string.admin_tenders_anonymous), Tone.Muted)
            }
            Text(x.title, fontWeight = FontWeight.SemiBold)
            Text(
                listOf(
                    names.tradeName(x.tradeId, lang).ifBlank { stringResource(R.string.tenders_anyTrade) },
                    names.locationName(x.locationId, lang),
                    budgetText(x.budgetMin, x.budgetMax, lang),
                ).filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = muted,
            )
            Text(x.description, style = MaterialTheme.typography.bodyMedium, maxLines = DESCRIPTION_LINES, overflow = TextOverflow.Ellipsis)
            // Admins see the contact details, as on the website
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                Text(x.contactName, style = MaterialTheme.typography.bodySmall, color = muted)
                x.contactPhone?.let {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Phone, contentDescription = null, tint = muted, modifier = Modifier.size(14.dp))
                        Text(it, style = MaterialTheme.typography.bodySmall.merge(Ltr), color = muted, modifier = Modifier.padding(start = 4.dp))
                    }
                }
                x.contactEmail?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall.merge(Ltr), color = muted) }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                if (!x.isApproved) {
                    AdminAction(stringResource(R.string.admin_jobs_approve), { viewModel.setApproved(x, true) }, ActionTone.Success, Icons.Outlined.Check)
                } else {
                    AdminAction(stringResource(R.string.admin_jobs_unapprove), { viewModel.setApproved(x, false) })
                }
                if (x.status == TenderStatus.Open) AdminAction(stringResource(R.string.tenders_close), { viewModel.close(x) }, icon = Icons.Outlined.Lock)
                if (x.isApproved) AdminIconAction(Icons.AutoMirrored.Outlined.OpenInNew, stringResource(R.string.common_view), onView)
                AdminIconAction(Icons.Outlined.Delete, stringResource(R.string.common_delete), onDelete, danger = true)
            }
        }
    }
}

private const val DESCRIPTION_LINES = 3
