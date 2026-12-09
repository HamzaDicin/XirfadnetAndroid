package com.xirfadnet.app.ui.work

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.core.ui.Loadable
import com.xirfadnet.app.core.ui.toLoadable
import com.xirfadnet.app.data.auth.AuthRepository
import com.xirfadnet.app.data.db.UserCache
import com.xirfadnet.app.data.model.ApplicationStatus
import com.xirfadnet.app.data.model.JobStatus
import com.xirfadnet.app.data.model.MyApplication
import com.xirfadnet.app.data.model.PayType
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.data.reference.ReferenceRepository
import com.xirfadnet.app.data.work.ApplicationsRepository
import com.xirfadnet.app.ui.components.ApplicationStatusBadge
import com.xirfadnet.app.ui.components.CardSkeletons
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.ErrorState
import com.xirfadnet.app.ui.components.JobStatusBadge
import com.xirfadnet.app.ui.components.XnCard
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.components.money
import com.xirfadnet.app.ui.jobs.PageTitle
import com.xirfadnet.app.ui.messages.MessageButton
import com.xirfadnet.app.ui.messages.StartChat
import com.xirfadnet.app.ui.messages.messageEmployerLabel
import com.xirfadnet.app.ui.messages.rememberStartChat
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class MyApplicationsViewModel @Inject constructor(
    auth: AuthRepository,
    private val repository: ApplicationsRepository,
    reference: ReferenceRepository,
    private val cache: UserCache,
) : SignedInViewModel(auth) {
    private val _rows = MutableStateFlow<Loadable<List<MyApplication>>>(Loadable.Loading)
    val rows: StateFlow<Loadable<List<MyApplication>>> = _rows.asStateFlow()
    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()
    val reference: StateFlow<ReferenceData> = reference.data.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), ReferenceData())

    init {
        load()
    }

    fun load(pull: Boolean = false) {
        viewModelScope.launch {
            if (pull) _refreshing.value = true else _rows.value = Loadable.Loading
            val uid = user().userId
            _rows.value = cache.load(cache.myApplications(uid)) { repository.mine(uid) }.toLoadable()
            _refreshing.value = false
        }
    }

    private companion object {
        const val STOP_MS = 5_000L
    }
}

/** null = all; the tabs of MyApplications.tsx. */
private val TABS: List<ApplicationStatus?> = listOf(null) + ApplicationStatus.entries

@Composable
private fun statusLabel(status: ApplicationStatus?): String = stringResource(
    when (status) {
        null -> R.string.common_all
        ApplicationStatus.Sent -> R.string.appStatus_sent
        ApplicationStatus.Viewed -> R.string.appStatus_viewed
        ApplicationStatus.Accepted -> R.string.appStatus_accepted
        ApplicationStatus.Rejected -> R.string.appStatus_rejected
    },
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyApplicationsScreen(
    onJob: (String) -> Unit,
    onBrowse: () -> Unit,
    onChat: (String) -> Unit,
    onMessage: (String) -> Unit,
    viewModel: MyApplicationsViewModel = hiltViewModel(),
) {
    val startChat = rememberStartChat(onChat, onMessage)
    val rows by viewModel.rows.collectAsStateWithLifecycle()
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()
    val ref by viewModel.reference.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(0) }
    val all = (rows as? Loadable.Ready)?.value.orEmpty()
    PullToRefreshBox(refreshing, onRefresh = { viewModel.load(pull = true) }, modifier = Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxSize()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    PageTitle(stringResource(R.string.myApps_title), stringResource(R.string.myApps_subtitle))
                    PrimaryScrollableTabRow(selectedTabIndex = tab, edgePadding = 0.dp) {
                        TABS.forEachIndexed { i, s ->
                            val n = all.count { s == null || it.status == s }
                            Tab(selected = tab == i, onClick = { tab = i }, text = { Text("${statusLabel(s)}  ${Formatters.number(n, currentLanguage())}") })
                        }
                    }
                }
            }
            when (val r = rows) {
                Loadable.Loading -> item { CardSkeletons() }
                is Loadable.Failed -> item { ErrorState({ viewModel.load() }, error = r.error) }
                is Loadable.Ready -> {
                    val shown = r.value.filter { TABS[tab] == null || it.status == TABS[tab] }
                    if (shown.isEmpty()) {
                        item {
                            EmptyState(
                                stringResource(R.string.myApps_empty),
                                icon = Icons.Outlined.WorkOutline,
                                description = stringResource(R.string.myApps_emptyText),
                                action = { Button(onClick = onBrowse) { Text(stringResource(R.string.myApps_browse)) } },
                            )
                        }
                    } else {
                        items(shown, key = { it.id }) { ApplicationRow(it, ref, onJob, startChat) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ApplicationRow(row: MyApplication, ref: ReferenceData, onJob: (String) -> Unit, startChat: StartChat) {
    val lang = currentLanguage()
    val job = row.job
    XnCard(onClick = job?.let { { onJob(it.id) } }) {
        if (job == null) {
            Text(stringResource(R.string.myApps_jobRemoved), color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@XnCard
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            ApplicationStatusBadge(row.status)
            if (job.status != JobStatus.Open) JobStatusBadge(job.status)
        }
        Text(job.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
        val employer = job.employer?.let { it.employerProfile?.companyName?.takeIf(String::isNotBlank) ?: it.fullName }.orEmpty()
        Text(
            listOf(employer, ref.locationName(job.locationId, lang), money(job.payAmount, lang, perDay = job.payType == PayType.Daily))
                .filter { it.isNotBlank() }.joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            stringResource(R.string.myApps_appliedAgo, Formatters.timeAgo(row.createdAt, lang)),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
        MessageButton(
            messageEmployerLabel(),
            enabled = !startChat.busy,
            onClick = { startChat.start(job.employerId, job.id) },
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}
