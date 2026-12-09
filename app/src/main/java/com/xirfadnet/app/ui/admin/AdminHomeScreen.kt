package com.xirfadnet.app.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.xirfadnet.app.R
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.data.admin.AdminRepository
import com.xirfadnet.app.data.model.AdminStats
import com.xirfadnet.app.data.model.NamedTable
import com.xirfadnet.app.ui.components.IconTile
import com.xirfadnet.app.ui.components.Pill
import com.xirfadnet.app.ui.components.Tone
import com.xirfadnet.app.ui.components.XnCard
import com.xirfadnet.app.ui.jobs.PageTitle
import com.xirfadnet.app.ui.navigation.badgeText
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The counts on the admin menu (AdminApp.tsx nav badges). */
data class AdminBadges(val verification: Long = 0, val jobs: Long = 0, val tenders: Long = 0, val reports: Long = 0, val inbox: Long = 0) {
    companion object {
        fun of(s: AdminStats?, pendingTenders: Int?) = AdminBadges(
            verification = s?.pendingVerifications ?: 0,
            jobs = s?.pendingJobs ?: 0,
            tenders = (pendingTenders ?: 0).toLong(),
            reports = s?.openReports ?: 0,
            inbox = s?.unreadContact ?: 0,
        )
    }
}

@HiltViewModel
class AdminHomeViewModel @Inject constructor(private val repository: AdminRepository) : ViewModel() {
    private val _badges = MutableStateFlow(AdminBadges())
    val badges: StateFlow<AdminBadges> = _badges.asStateFlow()

    /** Refreshed each time the menu shows, so counts follow what was just handled. */
    fun load() {
        viewModelScope.launch {
            val tenders = async { (repository.pendingTenders() as? AppResult.Success)?.value }
            val stats = (repository.stats() as? AppResult.Success)?.value
            _badges.value = AdminBadges.of(stats, tenders.await())
        }
    }
}

/** Where each admin menu entry leads; the nav graph maps it to a route. */
sealed interface AdminDestination {
    data object Overview : AdminDestination
    data object Users : AdminDestination
    data object Verification : AdminDestination
    data object Jobs : AdminDestination
    data object Tenders : AdminDestination
    data object Reports : AdminDestination
    data object Reviews : AdminDestination
    data class Named(val table: NamedTable) : AdminDestination
    data object Inbox : AdminDestination
    data object Settings : AdminDestination
    data object Account : AdminDestination
}

private data class MenuItem(val destination: AdminDestination, val label: Int, val icon: ImageVector, val count: Long = 0)

/** The admin sidebar of AdminApp.tsx, as a list; the account entry replaces the header's log-out button. */
@Composable
fun AdminHomeScreen(name: String, onOpen: (AdminDestination) -> Unit, viewModel: AdminHomeViewModel = hiltViewModel()) {
    val badges by viewModel.badges.collectAsStateWithLifecycle()
    LifecycleResumeEffect(viewModel) {
        viewModel.load()
        onPauseOrDispose { }
    }
    val items = listOf(
        MenuItem(AdminDestination.Overview, R.string.admin_nav_overview, Icons.Outlined.BarChart),
        MenuItem(AdminDestination.Users, R.string.admin_nav_users, Icons.Outlined.People),
        MenuItem(AdminDestination.Verification, R.string.admin_nav_verification, Icons.Outlined.FactCheck, badges.verification),
        MenuItem(AdminDestination.Jobs, R.string.admin_nav_jobs, Icons.Outlined.WorkOutline, badges.jobs),
        MenuItem(AdminDestination.Tenders, R.string.admin_nav_tenders, Icons.Outlined.Description, badges.tenders),
        MenuItem(AdminDestination.Reports, R.string.admin_nav_reports, Icons.Outlined.Flag, badges.reports),
        MenuItem(AdminDestination.Reviews, R.string.admin_nav_reviews, Icons.Outlined.StarOutline),
        MenuItem(AdminDestination.Named(NamedTable.Trades), R.string.admin_nav_trades, Icons.Outlined.Build),
        MenuItem(AdminDestination.Named(NamedTable.Locations), R.string.admin_nav_locations, Icons.Outlined.Place),
        MenuItem(AdminDestination.Inbox, R.string.admin_nav_inbox, Icons.Outlined.Inbox, badges.inbox),
        MenuItem(AdminDestination.Settings, R.string.admin_nav_settings, Icons.Outlined.Settings),
        MenuItem(AdminDestination.Account, R.string.common_myAccount, Icons.Outlined.AccountCircle),
    )
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PageTitle(stringResource(R.string.app_adminMenuTitle), name.ifBlank { null })
        items.forEach { MenuRow(it, onOpen) }
    }
}

@Composable
private fun MenuRow(item: MenuItem, onOpen: (AdminDestination) -> Unit) {
    val label = stringResource(item.label)
    val described = if (item.count > 0) "$label (${badgeText(item.count)})" else label
    XnCard(onClick = { onOpen(item.destination) }, padding = 12.dp, modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = described }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(item.icon, accent = false, size = 40.dp)
            Spacer(Modifier.width(12.dp))
            Text(label, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            if (item.count > 0) Pill(item.count.toString(), Tone.Accent)
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
