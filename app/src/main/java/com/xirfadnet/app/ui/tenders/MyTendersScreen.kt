package com.xirfadnet.app.ui.tenders

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.ui.Loadable
import com.xirfadnet.app.core.ui.toLoadable
import com.xirfadnet.app.data.auth.AuthRepository
import com.xirfadnet.app.data.model.MyBid
import com.xirfadnet.app.data.model.MyTender
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.data.model.SavedTender
import com.xirfadnet.app.data.profile.ProfileRepository
import com.xirfadnet.app.data.tenders.SavedTendersStore
import com.xirfadnet.app.data.tenders.TenderRepository
import com.xirfadnet.app.ui.components.CardSkeletons
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.ErrorState
import com.xirfadnet.app.ui.components.Pill
import com.xirfadnet.app.ui.components.TenderStatusBadge
import com.xirfadnet.app.ui.components.Tone
import com.xirfadnet.app.ui.components.XnCard
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.components.money
import com.xirfadnet.app.ui.jobs.PageTitle
import com.xirfadnet.app.ui.theme.LocalExtraColors
import com.xirfadnet.app.ui.work.SignedInViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Own tenders, plus links saved on this device that are not among them (posted before signing in). */
data class MyTendersList(val own: List<MyTender>, val saved: List<SavedTender>) {
    val isEmpty: Boolean get() = own.isEmpty() && saved.isEmpty()

    companion object {
        fun of(own: List<MyTender>, saved: List<SavedTender>) = MyTendersList(own, saved.filter { s -> own.none { it.id == s.id } })
    }
}

data class MyTendersState(
    val mine: Loadable<MyTendersList> = Loadable.Loading,
    val canBid: Boolean = false,
    val bids: Loadable<List<MyBid>> = Loadable.Ready(emptyList()),
    val refreshing: Boolean = false,
)

@HiltViewModel
class MyTendersViewModel @Inject constructor(
    auth: AuthRepository,
    private val repository: TenderRepository,
    private val saved: SavedTendersStore,
    private val profiles: ProfileRepository,
) : SignedInViewModel(auth) {
    private val _state = MutableStateFlow(MyTendersState())
    val state: StateFlow<MyTendersState> = _state.asStateFlow()

    init {
        load()
    }

    /** [pull]: pull-to-refresh keeps the lists on screen under the spinner. */
    fun load(pull: Boolean = false) {
        viewModelScope.launch {
            val u = user()
            _state.update { if (pull) it.copy(refreshing = true) else it.copy(mine = Loadable.Loading) }
            val p = u.profile
            val type = if (p?.role == Role.Employer) (profiles.employer(u.userId) as? AppResult.Success)?.value?.employerType else null
            // MyTenders.tsx: workers and companies (suspended or not) see their quotes
            val canBid = canBid(p?.role, suspended = false, employerType = type)
            _state.update { it.copy(canBid = canBid, bids = if (canBid) Loadable.Loading else Loadable.Ready(emptyList())) }
            val bids = async { if (canBid) repository.myBids(u.userId).toLoadable() else Loadable.Ready(emptyList()) }
            val mine = when (val r = repository.myTenders()) {
                is AppResult.Success -> Loadable.Ready(MyTendersList.of(r.value, saved.saved.first()))
                is AppResult.Failure -> Loadable.Failed(r.error)
            }
            _state.update { it.copy(mine = mine, bids = bids.await(), refreshing = false) }
        }
    }
}

data class MyTendersActions(val post: () -> Unit, val manage: (String) -> Unit, val tender: (String) -> Unit, val browse: () -> Unit)

/** MyTenders.tsx (/dashboard/tenders) */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyTendersScreen(actions: MyTendersActions, viewModel: MyTendersViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val extra = LocalExtraColors.current
    PullToRefreshBox(state.refreshing, onRefresh = { viewModel.load(pull = true) }, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PageTitle(stringResource(R.string.tenders_myTendersTitle), stringResource(R.string.tenders_myTendersSubtitle))
            Button(
                onClick = actions.post,
                modifier = Modifier.heightIn(min = 48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = extra.accent, contentColor = extra.onAccent),
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null)
                Text(stringResource(R.string.tenders_post))
            }
            when (val m = state.mine) {
                Loadable.Loading -> CardSkeletons(count = 2)
                is Loadable.Failed -> ErrorState(viewModel::load, error = m.error)
                is Loadable.Ready -> if (m.value.isEmpty) {
                    EmptyState(stringResource(R.string.tenders_noMyTenders), icon = Icons.Outlined.Description)
                } else {
                    m.value.own.forEach { OwnTender(it, actions) }
                    m.value.saved.forEach { SavedRow(it, actions) }
                }
            }
            if (state.canBid) {
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.tenders_myQuotesTitle), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() })
                when (val b = state.bids) {
                    Loadable.Loading -> CardSkeletons(count = 2)
                    is Loadable.Failed -> ErrorState(viewModel::load, error = b.error)
                    is Loadable.Ready -> if (b.value.isEmpty()) {
                        EmptyState(stringResource(R.string.tenders_noMyQuotes), icon = Icons.AutoMirrored.Outlined.Send, action = {
                            OutlinedButton(onClick = actions.browse) { Text(stringResource(R.string.tenders_browse)) }
                        })
                    } else {
                        b.value.forEach { QuoteRow(it, actions) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ManageButton(token: String, actions: MyTendersActions, primary: Boolean) {
    val content: @Composable () -> Unit = {
        Icon(Icons.Outlined.Key, contentDescription = null, modifier = Modifier.size(18.dp))
        Text(stringResource(R.string.tenders_manage), modifier = Modifier.padding(start = 6.dp))
    }
    if (primary) {
        Button(onClick = { actions.manage(token) }, modifier = Modifier.heightIn(min = 48.dp)) { content() }
    } else {
        OutlinedButton(onClick = { actions.manage(token) }, modifier = Modifier.heightIn(min = 48.dp)) { content() }
    }
}

@Composable
private fun OwnTender(x: MyTender, actions: MyTendersActions) {
    val lang = currentLanguage()
    XnCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TenderStatusBadge(x.status)
                    if (!x.isApproved) Pill(stringResource(R.string.jobs_pendingApproval), Tone.Accent)
                }
                Text(x.title, fontWeight = FontWeight.SemiBold)
                Text(
                    Formatters.timeAgo(x.createdAt, lang) + " · " + pluralStringResource(R.plurals.tenders_quotesCount, x.bidCount, x.bidCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(8.dp))
            ManageButton(x.manageToken, actions, primary = true)
        }
    }
}

@Composable
private fun SavedRow(x: SavedTender, actions: MyTendersActions) {
    XnCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(x.title, fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.tenders_savedOnDevice), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(8.dp))
            ManageButton(x.token, actions, primary = false)
        }
    }
}

@Composable
private fun QuoteRow(b: MyBid, actions: MyTendersActions) {
    val lang = currentLanguage()
    val tender = b.tender
    XnCard(onClick = tender?.let { t -> { actions.tender(t.id) } }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                if (tender != null) {
                    Text(tender.title, fontWeight = FontWeight.SemiBold)
                } else {
                    Text(stringResource(R.string.tenders_removed), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(Formatters.timeAgo(b.createdAt, lang), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(money(b.amount, lang), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 8.dp))
            tender?.let { TenderStatusBadge(it.status) }
        }
    }
}
