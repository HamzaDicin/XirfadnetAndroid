package com.xirfadnet.app.ui.work

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.core.load.Loaded
import com.xirfadnet.app.core.load.Topic
import com.xirfadnet.app.core.load.map
import com.xirfadnet.app.data.model.ApplicationStatus
import com.xirfadnet.app.data.model.JobStatus
import com.xirfadnet.app.data.model.MyApplication
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.data.work.ApplicationsRepository
import com.xirfadnet.app.ui.PageTools
import com.xirfadnet.app.ui.account.AccountViewModel
import com.xirfadnet.app.ui.components.ApplicationStatusBadge
import com.xirfadnet.app.ui.components.BadgeRow
import com.xirfadnet.app.ui.components.ButtonKind
import com.xirfadnet.app.ui.components.ButtonSize
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.JobStatusBadge
import com.xirfadnet.app.ui.components.LoadedRows
import com.xirfadnet.app.ui.components.PageGutter
import com.xirfadnet.app.ui.components.PageHeader
import com.xirfadnet.app.ui.components.TabItem
import com.xirfadnet.app.ui.components.TimeText
import com.xirfadnet.app.ui.components.UnderlineTabs
import com.xirfadnet.app.ui.components.UserText
import com.xirfadnet.app.ui.components.XnButton
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.components.dotted
import com.xirfadnet.app.ui.components.gutter
import com.xirfadnet.app.ui.components.label
import com.xirfadnet.app.ui.components.payInLine
import com.xirfadnet.app.ui.messages.StartChat
import com.xirfadnet.app.ui.messages.rememberStartChat
import com.xirfadnet.app.ui.navigation.JobDetailRoute
import com.xirfadnet.app.ui.navigation.JobsRoute
import com.xirfadnet.app.ui.navigation.Navigator
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.siteColors
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

@HiltViewModel
class MyApplicationsViewModel @Inject constructor(tools: PageTools, repository: ApplicationsRepository) : AccountViewModel(tools) {
    private val mine = load(Topic.Applications, saved = copies.myApplications) { repository.mine(userId) }
    val applications: StateFlow<Loaded<List<MyApplication>>> = mine.state

    fun refresh() = mine.refresh()
}

/** "All", then every answer an application can have. */
private val TABS: List<ApplicationStatus?> = listOf(null) + ApplicationStatus.entries

/** What the worker has applied for (MyApplications.tsx). */
@Composable
fun MyApplicationsScreen(nav: Navigator, viewModel: MyApplicationsViewModel = hiltViewModel()) {
    val all by viewModel.applications.collectAsStateWithLifecycle()
    val ref by viewModel.reference.collectAsStateWithLifecycle()
    val chat = rememberStartChat(nav)
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val shown = remember(all, tab) { all.map { list -> list.of(TABS[tab]) } }
    LoadedRows(
        shown, MyApplication::id, viewModel::refresh,
        empty = {
            EmptyState(stringResource(R.string.myApps_empty), icon = Lucide.Briefcase, description = stringResource(R.string.myApps_emptyText)) {
                XnButton(stringResource(R.string.myApps_browse), { nav.openTab(JobsRoute()) })
            }
        },
        header = {
            item("title") {
                PageHeader(stringResource(R.string.myApps_title), Modifier.gutter(), stringResource(R.string.myApps_subtitle)) {
                    XnButton(stringResource(R.string.myApps_browse), { nav.openTab(JobsRoute()) }, kind = ButtonKind.Accent)
                }
            }
            item("tabs") {
                val tabs = TABS.map { TabItem(stringResource(it?.label ?: R.string.common_all), all.value.orEmpty().of(it).size) }
                UnderlineTabs(tabs, tab, { tab = it }, Modifier.padding(bottom = 24.dp))
            }
        },
    ) { ApplicationRow(it, ref, nav, chat) }
}

private fun List<MyApplication>.of(status: ApplicationStatus?) = if (status == null) this else filter { it.status == status }

@Composable
private fun ApplicationRow(application: MyApplication, ref: ReferenceData, nav: Navigator, chat: StartChat) {
    val lang = currentLanguage()
    val quiet = siteColors.mutedText
    val job = application.job
    if (job == null) {
        Text(
            stringResource(R.string.myApps_jobRemoved), Modifier.fillMaxWidth().padding(horizontal = PageGutter, vertical = 20.dp),
            style = MaterialTheme.typography.bodyMedium, color = quiet,
        )
        return
    }
    Column(Modifier.fillMaxWidth().clickable { nav.open(JobDetailRoute(job.id)) }.padding(horizontal = PageGutter, vertical = 20.dp)) {
        BadgeRow {
            ApplicationStatusBadge(application.status)
            if (job.status != JobStatus.Open) JobStatusBadge(job.status)
        }
        UserText(job.title, MaterialTheme.typography.titleSmall, Modifier.padding(top = 6.dp))
        Text(
            dotted(job.employer?.displayName, ref.locationName(job.locationId, lang), payInLine(job.payAmount, job.payType, lang)),
            style = MaterialTheme.typography.bodyMedium, color = quiet,
        )
        TimeText(stringResource(R.string.myApps_appliedAgo, Formatters.timeAgo(application.createdAt, lang)), Modifier.padding(top = 4.dp))
        XnButton(
            stringResource(R.string.jobs_messageEmployer), { chat.start(job.employerId, job.id) }, Modifier.padding(top = 12.dp).fillMaxWidth(),
            kind = ButtonKind.Outline, size = ButtonSize.Small, icon = Lucide.MessageCircle, loading = chat.opens(job.employerId, job.id), enabled = !chat.busy,
        )
    }
}
