package com.xirfadnet.app.ui.notifications

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.ui.Loadable
import com.xirfadnet.app.data.auth.AuthRepository
import com.xirfadnet.app.data.messaging.LiveEvent
import com.xirfadnet.app.data.messaging.LiveUpdates
import com.xirfadnet.app.data.messaging.NotificationsRepository
import com.xirfadnet.app.data.model.AppNotification
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.ui.components.CardSkeletons
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.ErrorState
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.jobs.PageTitle
import com.xirfadnet.app.ui.theme.LocalExtraColors
import com.xirfadnet.app.ui.work.SignedInViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class NotificationsState(
    val items: Loadable<List<AppNotification>> = Loadable.Loading,
    val hasMore: Boolean = false,
    val loadingMore: Boolean = false,
    val refreshing: Boolean = false,
) {
    val unread: Int get() = (items as? Loadable.Ready)?.value?.count { it.readAt == null } ?: 0
}

@HiltViewModel
class NotificationsViewModel @Inject constructor(
    auth: AuthRepository,
    private val repository: NotificationsRepository,
    private val live: LiveUpdates,
) : SignedInViewModel(auth) {
    private val _state = MutableStateFlow(NotificationsState())
    val state: StateFlow<NotificationsState> = _state.asStateFlow()

    init {
        viewModelScope.launch { live.events.collect { if (it is LiveEvent.Notifications) load() } }
    }

    /** First page again (the website shows the last 100; the app pages through all of them). */
    fun load(pull: Boolean = false) {
        viewModelScope.launch {
            if (pull) _state.update { it.copy(refreshing = true) }
            val r = repository.page(user().userId, 0, PAGE)
            _state.update {
                when (r) {
                    is AppResult.Success -> it.copy(items = Loadable.Ready(r.value), hasMore = r.value.size >= PAGE, refreshing = false)
                    is AppResult.Failure -> it.copy(items = if (it.items is Loadable.Ready && !pull) it.items else Loadable.Failed(r.error), refreshing = false)
                }
            }
        }
    }

    fun loadMore() {
        val s = _state.value
        val current = (s.items as? Loadable.Ready)?.value ?: return
        if (s.loadingMore || !s.hasMore) return
        _state.update { it.copy(loadingMore = true) }
        viewModelScope.launch {
            val r = repository.page(user().userId, current.size.toLong(), PAGE)
            _state.update {
                val now = (it.items as? Loadable.Ready)?.value.orEmpty()
                when (r) {
                    is AppResult.Success -> it.copy(
                        items = Loadable.Ready((now + r.value).distinctBy(AppNotification::id)),
                        hasMore = r.value.size >= PAGE,
                        loadingMore = false,
                    )
                    is AppResult.Failure -> it.copy(loadingMore = false)
                }
            }
        }
    }

    fun markRead(n: AppNotification) {
        if (n.readAt != null) return
        edit { list -> list.map { if (it.id == n.id) it.copy(readAt = NOW_MARK) else it } }
        viewModelScope.launch {
            repository.markRead(n.id)
            live.refresh()
        }
    }

    fun markAllRead() {
        edit { list -> list.map { if (it.readAt == null) it.copy(readAt = NOW_MARK) else it } }
        viewModelScope.launch {
            repository.markAllRead(user().userId)
            live.refresh()
        }
    }

    fun delete(n: AppNotification) {
        edit { list -> list.filterNot { it.id == n.id } }
        viewModelScope.launch {
            if (repository.delete(n.id) is AppResult.Failure) load()
            live.refresh()
        }
    }

    private fun edit(change: (List<AppNotification>) -> List<AppNotification>) {
        _state.update { s -> (s.items as? Loadable.Ready)?.let { s.copy(items = Loadable.Ready(change(it.value))) } ?: s }
    }

    private companion object {
        const val PAGE = 30L
        /** Any non-null value marks the row read on screen; the server stores its own time. */
        const val NOW_MARK = "read"
    }
}

/** Where tapping a notification leads (lib/notifications.ts notificationLink). */
sealed interface NotificationTarget {
    data class Applicants(val jobId: String) : NotificationTarget
    data object MyApplications : NotificationTarget
    data class Chat(val conversationId: String) : NotificationTarget
    data object ProfileEdit : NotificationTarget
    data object Dashboard : NotificationTarget
    data object Verification : NotificationTarget
    data object MyTenders : NotificationTarget
    data object Notifications : NotificationTarget
}

fun notificationTarget(n: AppNotification, role: Role?): NotificationTarget = when (n.type) {
    "application_new" -> n.value("job_id")?.let { NotificationTarget.Applicants(it) } ?: NotificationTarget.Notifications
    "application_status" -> NotificationTarget.MyApplications
    "message_new" -> n.value("conversation_id")?.let { NotificationTarget.Chat(it) } ?: NotificationTarget.Notifications
    "review_new" -> if (role == Role.Worker) NotificationTarget.ProfileEdit else NotificationTarget.Dashboard
    "verification_approved", "verification_rejected" -> NotificationTarget.Verification
    "tender_bid" -> NotificationTarget.MyTenders
    else -> NotificationTarget.Notifications
}

/** The sentence for a notification (lib/notifications.ts notificationText). */
@Composable
fun notificationText(n: AppNotification): String {
    val someone = stringResource(R.string.common_someone)
    return when (n.type) {
        "application_new" -> stringResource(R.string.notif_applicationNew, n.value("job_title").orEmpty(), n.value("worker_name") ?: someone)
        "application_status" -> stringResource(R.string.notif_applicationStatus, n.value("job_title").orEmpty(), applicationStatusLabel(n.value("status")))
        "message_new" -> stringResource(R.string.notif_messageNew, n.value("sender_name") ?: someone)
        "review_new" -> stringResource(R.string.notif_reviewNew, n.value("job_title").orEmpty(), n.value("rating").orEmpty())
        "verification_approved" -> stringResource(R.string.notif_verificationApproved)
        "verification_rejected" -> n.value("reason")?.let { stringResource(R.string.notif_verificationRejectedReason, it) }
            ?: stringResource(R.string.notif_verificationRejected)
        "tender_bid" -> stringResource(R.string.notif_tenderBid, n.value("bidder_name") ?: someone, n.value("tender_title").orEmpty())
        else -> stringResource(R.string.notif_generic)
    }
}

@Composable
private fun applicationStatusLabel(status: String?): String = when (status) {
    "sent" -> stringResource(R.string.appStatus_sent)
    "viewed" -> stringResource(R.string.appStatus_viewed)
    "accepted" -> stringResource(R.string.appStatus_accepted)
    "rejected" -> stringResource(R.string.appStatus_rejected)
    else -> status.orEmpty()
}

/** Notifications page: unread highlighted, tap = mark read + open, mark all read, delete one. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsScreen(role: Role?, onOpen: (NotificationTarget) -> Unit, viewModel: NotificationsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(viewModel) {
        viewModel.load()
        onPauseOrDispose { }
    }
    val listState = rememberLazyListState()
    val nearEnd by remember { derivedStateOf { (listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= listState.layoutInfo.totalItemsCount - 3 } }
    LaunchedEffect(nearEnd) { if (nearEnd) viewModel.loadMore() }
    PullToRefreshBox(state.refreshing, onRefresh = { viewModel.load(pull = true) }, modifier = Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { PageTitle(stringResource(R.string.nav_notifications)) }
                    if (state.unread > 0) {
                        OutlinedButton(onClick = viewModel::markAllRead) {
                            Icon(Icons.Outlined.DoneAll, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text(stringResource(R.string.notif_markAllRead), modifier = Modifier.padding(start = 6.dp))
                        }
                    }
                }
            }
            when (val items = state.items) {
                Loadable.Loading -> item { CardSkeletons() }
                is Loadable.Failed -> item { ErrorState({ viewModel.load() }, error = items.error) }
                is Loadable.Ready -> if (items.value.isEmpty()) {
                    item {
                        EmptyState(
                            stringResource(R.string.notif_empty),
                            icon = Icons.Outlined.NotificationsOff,
                            description = stringResource(R.string.notif_emptyText),
                        )
                    }
                } else {
                    items(items.value, key = { it.id }) { n ->
                        NotificationRow(
                            n,
                            onOpen = {
                                viewModel.markRead(n)
                                onOpen(notificationTarget(n, role))
                            },
                            onDelete = { viewModel.delete(n) },
                        )
                    }
                    if (state.loadingMore) {
                        item {
                            Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(24.dp)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationRow(n: AppNotification, onOpen: () -> Unit, onDelete: () -> Unit) {
    val extra = LocalExtraColors.current
    val unread = n.readAt == null
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (unread) extra.accent.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surface,
        tonalElevation = if (unread) 0.dp else 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).background(
                    if (unread) extra.accent.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant,
                    RoundedCornerShape(12.dp),
                ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Outlined.Notifications,
                    contentDescription = null,
                    tint = if (unread) extra.accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f).clickable(onClick = onOpen).padding(vertical = 14.dp)) {
                Text(notificationText(n), style = MaterialTheme.typography.bodyMedium, fontWeight = if (unread) FontWeight.SemiBold else null)
                Text(
                    Formatters.timeAgo(n.createdAt, currentLanguage()),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onDelete) { Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.common_delete)) }
        }
    }
}
