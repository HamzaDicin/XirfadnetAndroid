package com.xirfadnet.app.ui.messages

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.core.load.Loaded
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.model.Conversation
import com.xirfadnet.app.data.model.Inbox
import com.xirfadnet.app.data.model.Party
import com.xirfadnet.app.ui.components.Avatar
import com.xirfadnet.app.ui.components.CardSkeletons
import com.xirfadnet.app.ui.components.CountBadge
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.ErrorState
import com.xirfadnet.app.ui.components.Hairline
import com.xirfadnet.app.ui.components.PageGutter
import com.xirfadnet.app.ui.components.PullToReload
import com.xirfadnet.app.ui.components.RefreshFailed
import com.xirfadnet.app.ui.components.UserText
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.navigation.ChatRoute
import com.xirfadnet.app.ui.navigation.Navigator
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.note
import com.xirfadnet.app.ui.theme.siteColors

/** The card around the messages, as high as the screen. */
@Composable
internal fun MessagesCard(content: @Composable ColumnScope.() -> Unit) {
    val c = siteColors
    val shape = MaterialTheme.shapes.large
    Column(Modifier.fillMaxSize().padding(PageGutter).clip(shape).background(c.card).border(1.dp, c.border, shape).padding(1.dp), content = content)
}

/** The user's conversations, the latest first (Messages.tsx): those with something unread are bold and have its number. */
@Composable
fun ConversationsScreen(user: AuthState.SignedIn, nav: Navigator, viewModel: ConversationsViewModel = hiltViewModel()) {
    val inbox by viewModel.inbox.collectAsStateWithLifecycle()
    val unsent by viewModel.unsent.collectAsStateWithLifecycle()
    MessagesCard {
        Text(
            stringResource(R.string.messages_title),
            Modifier.padding(16.dp).semantics { heading() },
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
        )
        Hairline()
        PullToReload(inbox.loading, viewModel::refresh, Modifier.weight(1f)) {
            Conversations(inbox, unsent, user.userId, viewModel::refresh) { conversation ->
                viewModel.opened(conversation.id)
                nav.open(ChatRoute(conversation.id))
            }
        }
    }
}

@Composable
private fun Conversations(inbox: Loaded<Inbox>, unsent: Set<String>, userId: String, onRefresh: () -> Unit, onOpen: (Conversation) -> Unit) {
    val rows = inbox.value?.conversations.orEmpty()
    LazyColumn(Modifier.fillMaxSize()) {
        inbox.error?.let { error ->
            item("error") {
                if (rows.isEmpty()) ErrorState(onRefresh, Modifier.padding(12.dp), error) else RefreshFailed(error, onRefresh, Modifier.padding(16.dp))
            }
        }
        when {
            rows.isNotEmpty() -> items(rows, key = { it.id }) {
                ConversationRow(it, it.other(userId), inbox.value?.unread?.get(it.id) ?: 0, notSent = it.id in unsent) { onOpen(it) }
            }
            inbox.value == null && inbox.loading -> item("loading") { CardSkeletons(Modifier.padding(12.dp), count = 4) }
            inbox.error == null -> item("empty") {
                EmptyState(
                    stringResource(R.string.messages_empty), Modifier.padding(12.dp), icon = Lucide.MessageCircle,
                    description = stringResource(R.string.messages_emptyText),
                )
            }
        }
    }
}

@Composable
private fun ConversationRow(conversation: Conversation, other: Party?, unread: Int, notSent: Boolean, onClick: () -> Unit) {
    val c = siteColors
    val type = MaterialTheme.typography
    val name = other?.fullName.orEmpty().ifBlank { stringResource(R.string.common_someone) }
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Avatar(other?.avatarUrl, name, 44.dp)
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = type.labelLarge.copy(fontWeight = if (unread > 0) FontWeight.Bold else FontWeight.SemiBold),
                )
                conversation.lastMessageAt?.let { Text(Formatters.timeAgo(it, currentLanguage()), style = type.labelSmall, color = c.mutedText) }
            }
            if (notSent) {
                NotSentLabel(type.note)
            } else {
                UserText(
                    conversation.lastMessage ?: conversation.job?.title ?: stringResource(R.string.messages_noMessages),
                    type.note, color = if (unread > 0) c.foreground else c.mutedText, maxLines = 1,
                )
            }
        }
        if (unread > 0) CountBadge(unread.toString(), Modifier.defaultMinSize(minWidth = 20.dp))
    }
}

/** Says that a message of the user has not left the phone. */
@Composable
internal fun NotSentLabel(style: TextStyle, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(Lucide.AlertTriangle, contentDescription = null, Modifier.size(12.dp), tint = siteColors.danger)
        Text(stringResource(R.string.app_notSent), style = style, color = siteColors.danger, maxLines = 1)
    }
}
