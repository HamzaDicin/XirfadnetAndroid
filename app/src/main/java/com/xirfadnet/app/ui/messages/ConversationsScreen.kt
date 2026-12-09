package com.xirfadnet.app.ui.messages

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.core.ui.Loadable
import com.xirfadnet.app.core.ui.toLoadable
import com.xirfadnet.app.data.auth.AuthRepository
import com.xirfadnet.app.data.db.UserCache
import com.xirfadnet.app.data.messaging.LiveEvent
import com.xirfadnet.app.data.messaging.LiveUpdates
import com.xirfadnet.app.data.messaging.MessagingRepository
import com.xirfadnet.app.data.model.Conversation
import com.xirfadnet.app.data.model.Inbox
import com.xirfadnet.app.ui.components.Avatar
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

data class ConversationsState(val userId: String? = null, val inbox: Loadable<Inbox> = Loadable.Loading, val refreshing: Boolean = false)

@HiltViewModel
class ConversationsViewModel @Inject constructor(
    auth: AuthRepository,
    private val messaging: MessagingRepository,
    live: LiveUpdates,
    private val cache: UserCache,
) : SignedInViewModel(auth) {
    private val _state = MutableStateFlow(ConversationsState())
    val state: StateFlow<ConversationsState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            live.events.collect { if (it is LiveEvent.NewMessage || it is LiveEvent.Conversations) load() }
        }
    }

    fun load(pull: Boolean = false) {
        viewModelScope.launch {
            val uid = user().userId
            if (pull) _state.update { it.copy(refreshing = true) }
            val r = cache.load(cache.inbox(uid)) { messaging.inbox(uid) }.toLoadable()
            // A failed background refresh keeps the list already shown.
            _state.update { s ->
                val keep = r is Loadable.Failed && s.inbox is Loadable.Ready && !pull
                s.copy(userId = uid, inbox = if (keep) s.inbox else r, refreshing = false)
            }
        }
    }
}

/** Conversation list (Messages.tsx aside): newest activity first, unread in bold with a count. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversationsScreen(onChat: (String) -> Unit, viewModel: ConversationsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(viewModel) {
        viewModel.load()
        onPauseOrDispose { }
    }
    PullToRefreshBox(state.refreshing, onRefresh = { viewModel.load(pull = true) }, modifier = Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 16.dp)) {
            item { Box(Modifier.padding(horizontal = 16.dp)) { PageTitle(stringResource(R.string.messages_title)) } }
            when (val inbox = state.inbox) {
                Loadable.Loading -> item { CardSkeletons(Modifier.padding(16.dp)) }
                is Loadable.Failed -> item { ErrorState({ viewModel.load() }, Modifier.padding(16.dp), inbox.error) }
                is Loadable.Ready -> if (inbox.value.conversations.isEmpty()) {
                    item {
                        EmptyState(
                            stringResource(R.string.messages_empty),
                            Modifier.padding(16.dp),
                            icon = Icons.AutoMirrored.Outlined.Chat,
                            description = stringResource(R.string.messages_emptyText),
                        )
                    }
                } else {
                    items(inbox.value.conversations, key = { it.id }) { c ->
                        ConversationRow(c, state.userId.orEmpty(), inbox.value.unread[c.id] ?: 0) { onChat(c.id) }
                        HorizontalDivider(Modifier.padding(start = 76.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun ConversationRow(c: Conversation, userId: String, unread: Int, onClick: () -> Unit) {
    val lang = currentLanguage()
    val extra = LocalExtraColors.current
    val other = c.other(userId)
    val name = other?.fullName?.ifBlank { null } ?: stringResource(R.string.common_someone)
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(other?.avatarUrl, name, 48.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    name,
                    fontWeight = if (unread > 0) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (c.lastMessageAt != null) {
                    Text(
                        Formatters.timeAgo(c.lastMessageAt, lang),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(
                c.lastMessage ?: c.job?.title ?: stringResource(R.string.messages_noMessages),
                style = MaterialTheme.typography.bodySmall,
                color = if (unread > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (unread > 0) FontWeight.Medium else null,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (unread > 0) {
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.defaultMinSize(minWidth = 22.dp, minHeight = 22.dp).background(extra.accent, CircleShape).padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(Formatters.number(unread, lang), color = extra.onAccent, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            }
        }
    }
}
