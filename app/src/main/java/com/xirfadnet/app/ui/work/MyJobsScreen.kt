package com.xirfadnet.app.ui.work

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.ui.Loadable
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.core.ui.toLoadable
import com.xirfadnet.app.data.auth.AuthRepository
import com.xirfadnet.app.data.db.UserCache
import com.xirfadnet.app.data.model.JobStatus
import com.xirfadnet.app.data.model.MyJob
import com.xirfadnet.app.data.model.PayType
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.data.reference.ReferenceRepository
import com.xirfadnet.app.data.work.EmployerJobsRepository
import com.xirfadnet.app.ui.components.CardSkeletons
import com.xirfadnet.app.ui.components.ConfirmDialog
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.ErrorState
import com.xirfadnet.app.ui.components.JobStatusBadge
import com.xirfadnet.app.ui.components.LoadingButton
import com.xirfadnet.app.ui.components.Pill
import com.xirfadnet.app.ui.components.Tone
import com.xirfadnet.app.ui.components.XnCard
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.components.money
import com.xirfadnet.app.ui.jobs.PageTitle
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MyJobsViewModel @Inject constructor(
    auth: AuthRepository,
    private val repository: EmployerJobsRepository,
    reference: ReferenceRepository,
    private val cache: UserCache,
) : SignedInViewModel(auth) {
    private val _jobs = MutableStateFlow<Loadable<List<MyJob>>>(Loadable.Loading)
    val jobs: StateFlow<Loadable<List<MyJob>>> = _jobs.asStateFlow()
    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()
    private val _deleting = MutableStateFlow(false)
    val deleting: StateFlow<Boolean> = _deleting.asStateFlow()
    val reference: StateFlow<ReferenceData> = reference.data.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), ReferenceData())

    init {
        load()
    }

    fun load(pull: Boolean = false) {
        viewModelScope.launch {
            if (pull) _refreshing.value = true else if (_jobs.value !is Loadable.Ready) _jobs.value = Loadable.Loading
            val uid = user().userId
            _jobs.value = cache.load(cache.myJobs(uid)) { repository.mine(uid) }.toLoadable()
            _refreshing.value = false
        }
    }

    /** [statusLabel] is the translated status, for the "Status changed to …" message. */
    fun setStatus(job: MyJob, status: JobStatus, statusLabel: String) {
        viewModelScope.launch {
            when (val r = repository.setStatus(job.id, status)) {
                is AppResult.Success -> {
                    show(UiText.Res(R.string.myJobs_statusChanged, listOf(statusLabel)))
                    load()
                }
                is AppResult.Failure -> show(r.error.message)
            }
        }
    }

    fun delete(job: MyJob, onDone: () -> Unit) {
        viewModelScope.launch {
            _deleting.value = true
            when (val r = repository.delete(job.id)) {
                is AppResult.Success -> {
                    show(UiText.Res(R.string.myJobs_deleted))
                    onDone()
                    load()
                }
                is AppResult.Failure -> show(r.error.message)
            }
            _deleting.value = false
        }
    }

    private companion object {
        const val STOP_MS = 5_000L
    }
}

data class MyJobsActions(
    val job: (String) -> Unit,
    val edit: (String) -> Unit,
    val applicants: (String) -> Unit,
    val post: () -> Unit,
    val message: (String) -> Unit,
)

@Composable
fun jobStatusLabel(status: JobStatus): String = stringResource(
    when (status) {
        JobStatus.Open -> R.string.jobStatus_open
        JobStatus.Filled -> R.string.jobStatus_filled
        JobStatus.Closed -> R.string.jobStatus_closed
        JobStatus.Completed -> R.string.jobStatus_completed
    },
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyJobsScreen(actions: MyJobsActions, viewModel: MyJobsViewModel = hiltViewModel()) {
    val jobs by viewModel.jobs.collectAsStateWithLifecycle()
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()
    val deleting by viewModel.deleting.collectAsStateWithLifecycle()
    val ref by viewModel.reference.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var toDelete by remember { mutableStateOf<MyJob?>(null) }
    LaunchedEffect(viewModel) { viewModel.messages.collect { actions.message(it.resolve(context)) } }
    PullToRefreshBox(refreshing, onRefresh = { viewModel.load(pull = true) }, modifier = Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxSize()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    PageTitle(stringResource(R.string.myJobs_title), stringResource(R.string.myJobs_subtitle))
                    PostJobButton(actions.post)
                }
            }
            when (val r = jobs) {
                Loadable.Loading -> item { CardSkeletons() }
                is Loadable.Failed -> item { ErrorState({ viewModel.load() }, error = r.error) }
                is Loadable.Ready -> if (r.value.isEmpty()) {
                    item {
                        EmptyState(
                            stringResource(R.string.myJobs_empty),
                            icon = Icons.Outlined.WorkOutline,
                            description = stringResource(R.string.myJobs_emptyText),
                            action = { PostJobButton(actions.post) },
                        )
                    }
                } else {
                    items(r.value, key = { it.id }) { job ->
                        MyJobRow(job, ref, actions, onStatus = { s, label -> viewModel.setStatus(job, s, label) }, onDelete = { toDelete = job })
                    }
                }
            }
        }
    }
    toDelete?.let { job ->
        ConfirmDialog(
            title = stringResource(R.string.myJobs_deleteTitle),
            text = stringResource(R.string.myJobs_deleteText),
            confirmLabel = stringResource(R.string.common_delete),
            onConfirm = { viewModel.delete(job) { toDelete = null } },
            onDismiss = { toDelete = null },
            destructive = true,
            busy = deleting,
        )
    }
}

@Composable
fun PostJobButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    LoadingButton(stringResource(R.string.jobs_post), onClick = onClick, accent = true, modifier = modifier)
}

@Composable
private fun MyJobRow(job: MyJob, ref: ReferenceData, actions: MyJobsActions, onStatus: (JobStatus, String) -> Unit, onDelete: () -> Unit) {
    val lang = currentLanguage()
    val fresh = job.newApplicants
    XnCard(onClick = { actions.job(job.id) }) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    JobStatusBadge(job.status)
                    if (!job.isApproved) Pill(stringResource(R.string.jobs_pendingApproval), Tone.Accent)
                    if (fresh > 0) Pill(pluralStringResource(R.plurals.myJobs_newApplicants, fresh, fresh), Tone.Accent)
                }
                Text(job.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
                Text(
                    listOf(
                        ref.tradeName(job.tradeId, lang),
                        ref.locationName(job.locationId, lang),
                        money(job.payAmount, lang, perDay = job.payType == PayType.Daily),
                    ).filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(Formatters.timeAgo(job.createdAt, lang), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            JobMenu(job, actions, onStatus, onDelete)
        }
        OutlinedButton(onClick = { actions.applicants(job.id) }, modifier = Modifier.padding(top = 8.dp)) {
            Icon(Icons.Outlined.Groups, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(pluralStringResource(R.plurals.myJobs_applicants, job.applications.size, job.applications.size), modifier = Modifier.padding(start = 6.dp))
        }
    }
}

@Composable
private fun JobMenu(job: MyJob, actions: MyJobsActions, onStatus: (JobStatus, String) -> Unit, onDelete: () -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.common_actions)) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.common_view)) },
                leadingIcon = { Icon(Icons.Outlined.Visibility, contentDescription = null) },
                onClick = { open = false; actions.job(job.id) },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.common_edit)) },
                leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                onClick = { open = false; actions.edit(job.id) },
            )
            HorizontalDivider()
            Text(
                stringResource(R.string.myJobs_changeStatus),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
            JobStatus.entries.filter { it != job.status }.forEach { s ->
                val label = jobStatusLabel(s)
                DropdownMenuItem(text = { Text(label) }, onClick = { open = false; onStatus(s, label) })
            }
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text(stringResource(R.string.common_delete), color = MaterialTheme.colorScheme.error) },
                leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                onClick = { open = false; onDelete() },
            )
        }
    }
}

