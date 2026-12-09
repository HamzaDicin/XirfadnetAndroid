package com.xirfadnet.app.ui.jobs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.core.ui.Loadable
import com.xirfadnet.app.core.ui.toLoadable
import com.xirfadnet.app.data.auth.AuthRepository
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.market.JobsRepository
import com.xirfadnet.app.data.model.DurationUnit
import com.xirfadnet.app.data.model.EmployerType
import com.xirfadnet.app.data.model.Job
import com.xirfadnet.app.data.model.PayType
import com.xirfadnet.app.data.model.ReportTarget
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.data.reference.ReferenceRepository
import com.xirfadnet.app.data.supabase.SupabaseConfig
import com.xirfadnet.app.ui.components.Avatar
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.ErrorState
import com.xirfadnet.app.ui.components.IconTile
import com.xirfadnet.app.ui.components.Intents
import com.xirfadnet.app.ui.components.JobStatusBadge
import com.xirfadnet.app.ui.components.SkeletonBox
import com.xirfadnet.app.ui.components.VerifiedIcon
import com.xirfadnet.app.ui.components.XnCard
import com.xirfadnet.app.ui.components.accentText
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.components.money
import com.xirfadnet.app.ui.components.tradeIcon
import com.xirfadnet.app.ui.navigation.JobDetailRoute
import com.xirfadnet.app.ui.report.ReportButton
import com.xirfadnet.app.ui.theme.LocalExtraColors
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class JobDetailViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val repository: JobsRepository,
    reference: ReferenceRepository,
    auth: AuthRepository,
    config: SupabaseConfig,
) : ViewModel() {
    val id: String = handle.toRoute<JobDetailRoute>().id
    val shareUrl: String = "${config.siteUrl}/jobs/$id"
    private val _job = MutableStateFlow<Loadable<Job?>>(Loadable.Loading)
    val job: StateFlow<Loadable<Job?>> = _job.asStateFlow()
    val auth: StateFlow<AuthState> = auth.state
    val reference: StateFlow<ReferenceData> = reference.data.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), ReferenceData())

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _job.value = Loadable.Loading
            _job.value = repository.job(id).toLoadable()
        }
    }

    private companion object {
        const val STOP_MS = 5_000L
    }
}

data class JobDetailActions(
    val back: () -> Unit,
    val login: () -> Unit,
    val signupWorker: () -> Unit,
    val reported: () -> Unit,
)

@Composable
fun JobDetailScreen(actions: JobDetailActions, viewModel: JobDetailViewModel = hiltViewModel()) {
    val job by viewModel.job.collectAsStateWithLifecycle()
    val auth by viewModel.auth.collectAsStateWithLifecycle()
    val ref by viewModel.reference.collectAsStateWithLifecycle()
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        when (val j = job) {
            Loadable.Loading -> {
                SkeletonBox(Modifier.fillMaxWidth(0.66f).height(28.dp))
                SkeletonBox(Modifier.fillMaxWidth(0.33f).height(16.dp))
                SkeletonBox(Modifier.fillMaxWidth().height(200.dp))
            }
            is Loadable.Failed -> ErrorState(viewModel::load, error = j.error)
            is Loadable.Ready -> {
                val value = j.value
                if (value == null) {
                    EmptyState(stringResource(R.string.jobs_notFound), icon = Icons.Outlined.WorkOutline, action = {
                        Button(onClick = actions.back) { Text(stringResource(R.string.jobs_backToList)) }
                    })
                } else {
                    JobContent(value, ref, auth, viewModel.shareUrl, actions)
                }
            }
        }
    }
}

@Composable
private fun JobContent(job: Job, ref: ReferenceData, auth: AuthState, shareUrl: String, actions: JobDetailActions) {
    val lang = currentLanguage()
    val context = LocalContext.current
    val signedIn = auth as? AuthState.SignedIn
    val isOwner = signedIn?.userId == job.employerId
    val shareTitle = stringResource(R.string.app_share)
    XnCard(padding = 20.dp) {
        Row(verticalAlignment = Alignment.Top) {
            IconTile(tradeIcon(ref.trade(job.tradeId)?.icon), size = 56.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    JobStatusBadge(job.status)
                    ref.tradeName(job.tradeId, lang).takeIf { it.isNotEmpty() }?.let {
                        Text(it, style = MaterialTheme.typography.labelLarge, color = accentText())
                    }
                }
                if (!job.isApproved) {
                    Text(stringResource(R.string.jobs_pendingApproval), style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(job.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
                Text(stringResource(R.string.jobs_posted, Formatters.timeAgo(job.createdAt, lang)), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(16.dp))
        val pay = money(job.payAmount, lang, perDay = job.payType == PayType.Daily) +
            if (job.payType == PayType.Fixed) " (" + stringResource(R.string.jobs_payFixed) + ")" else ""
        val duration = job.durationValue?.let { n ->
            val res = when (job.durationUnit) {
                DurationUnit.Days -> R.plurals.duration_days
                DurationUnit.Weeks -> R.plurals.duration_weeks
                DurationUnit.Months -> R.plurals.duration_months
            }
            pluralStringResource(res, n, n)
        } ?: stringResource(R.string.app_none)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Detail(Icons.Outlined.Payments, stringResource(R.string.jobs_pay), pay)
            Detail(Icons.Outlined.Place, stringResource(R.string.jobs_location), ref.locationName(job.locationId,
                lang).ifEmpty { stringResource(R.string.app_none) })
            Detail(Icons.Outlined.Groups, stringResource(R.string.jobs_workers), pluralStringResource(R.plurals.jobs_workersNeeded, job.workersNeeded,
                job.workersNeeded))
            Detail(Icons.Outlined.CalendarMonth, stringResource(R.string.jobs_startDate),
                job.startDate?.let { Formatters.date(it, lang) } ?: stringResource(R.string.jobs_flexible))
            Detail(Icons.Outlined.Schedule, stringResource(R.string.jobs_duration), duration)
        }
        Spacer(Modifier.height(20.dp))
        Text(stringResource(R.string.jobs_description), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.semantics { heading() })
        Spacer(Modifier.height(6.dp))
        Text(job.description, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        HorizontalDivider()
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { Intents.share(context, job.title, shareUrl, shareTitle) }) {
                Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(shareTitle, modifier = Modifier.padding(start = 6.dp))
            }
            Spacer(Modifier.weight(1f))
            if (!isOwner) ReportButton(ReportTarget.Job, job.id, signedIn != null, actions.login, actions.reported)
        }
    }
    if (auth is AuthState.SignedOut) SignedOutApply(actions)
    EmployerCard(job)
}

@Composable
private fun Detail(icon: ImageVector, label: String, value: String) {
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Column {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun SignedOutApply(actions: JobDetailActions) {
    val extra = LocalExtraColors.current
    XnCard(padding = 20.dp) {
        Text(stringResource(R.string.apply_loginPrompt), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = actions.signupWorker,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = extra.accent, contentColor = extra.onAccent),
        ) { Text(stringResource(R.string.nav_signup)) }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = actions.login, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.nav_login)) }
    }
}

@Composable
private fun EmployerCard(job: Job) {
    val emp = job.employer ?: return
    XnCard(padding = 20.dp) {
        Text(stringResource(R.string.jobs_postedBy).uppercase(), style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(emp.avatarUrl, emp.displayName, 48.dp)
            Spacer(Modifier.width(12.dp))
            Column {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(emp.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    if (emp.employerProfile?.isVerified == true) VerifiedIcon()
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Outlined.Business, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        stringResource(
                            if (emp.employerProfile?.employerType == EmployerType.Company) R.string.employerType_company else R.string.employerType_individual,
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
