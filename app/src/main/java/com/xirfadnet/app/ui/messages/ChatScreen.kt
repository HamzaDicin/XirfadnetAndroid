package com.xirfadnet.app.ui.messages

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Done
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.ui.Loadable
import com.xirfadnet.app.core.ui.toLoadable
import com.xirfadnet.app.data.auth.AuthRepository
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.messaging.LiveEvent
import com.xirfadnet.app.data.messaging.LiveUpdates
import com.xirfadnet.app.data.messaging.MessagingRepository
import com.xirfadnet.app.data.model.Conversation
import com.xirfadnet.app.data.model.Message
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.ui.components.Avatar
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.ErrorState
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.navigation.ChatRoute
import com.xirfadnet.app.ui.theme.LocalExtraColors
import com.xirfadnet.app.ui.work.SignedInViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ChatState(
    val userId: String? = null,
    val conversation: Loadable<Conversation?> = Loadable.Loading,
    /** Oldest first. */
    val messages: List<Message> = emptyList(),
    val hasOlder: Boolean = false,
    val loadingOlder: Boolean = false,
    val sending: Boolean = false,
)

/** Adds [incoming] to [current] (replacing rows with the same id, so read marks update), oldest first. */
fun mergeMessages(current: List<Message>, incoming: List<Message>): List<Message> =
    (current.associateBy { it.id } + incoming.associateBy { it.id }).values.sortedWith(compareBy({ it.createdAt }, { it.id }))

@HiltViewModel
class ChatViewModel @Inject constructor(
    handle: SavedStateHandle,
    auth: AuthRepository,
    private val messaging: MessagingRepository,
    private val live: LiveUpdates,
) : SignedInViewModel(auth) {
    val conversationId: String = handle.toRoute<ChatRoute>().id
    private val _state = MutableStateFlow(ChatState())
    val state: StateFlow<ChatState> = _state.asStateFlow()

    init {
        load()
        viewModelScope.launch {
            live.events.collect { e ->
                if (concerns(e)) refreshLatest()
            }
        }
    }

    private fun concerns(e: LiveEvent): Boolean = when (e) {
        is LiveEvent.NewMessage -> e.conversationId == null || e.conversationId == conversationId
        LiveEvent.Conversations -> true
        LiveEvent.Notifications -> false
    }

    fun load() {
        viewModelScope.launch {
            val uid = user().userId
            _state.update { it.copy(userId = uid, conversation = Loadable.Loading) }
            val conv = messaging.conversation(conversationId).toLoadable()
            _state.update { it.copy(conversation = conv) }
            if (conv is Loadable.Ready && conv.value != null) refreshLatest()
        }
    }

    /** Newest page, merged into what is shown; then marks incoming messages read (mark_conversation_read). */
    fun refreshLatest() {
        viewModelScope.launch {
            val r = messaging.messages(conversationId)
            if (r !is AppResult.Success) return@launch
            _state.update {
                val first = it.messages.isEmpty()
                it.copy(messages = mergeMessages(it.messages, r.value), hasOlder = if (first) r.value.size >= MessagingRepository.PAGE else it.hasOlder)
            }
            markReadIfNeeded()
        }
    }

    fun loadOlder() {
        val s = _state.value
        if (s.loadingOlder || !s.hasOlder) return
        val oldest = s.messages.firstOrNull()?.createdAt ?: return
        _state.update { it.copy(loadingOlder = true) }
        viewModelScope.launch {
            val r = messaging.messages(conversationId, before = oldest)
            _state.update {
                when (r) {
                    is AppResult.Success -> it.copy(
                        messages = mergeMessages(it.messages, r.value),
                        hasOlder = r.value.size >= MessagingRepository.PAGE,
                        loadingOlder = false,
                    )
                    is AppResult.Failure -> it.copy(loadingOlder = false)
                }
            }
        }
    }

    /** [onSent] runs once the message is stored, so the field can be cleared. */
    fun send(text: String, onSent: () -> Unit) {
        val body = text.trim()
        if (body.isEmpty() || _state.value.sending) return
        viewModelScope.launch {
            _state.update { it.copy(sending = true) }
            when (val r = messaging.send(conversationId, user().userId, body)) {
                is AppResult.Success -> {
                    _state.update { it.copy(sending = false, messages = mergeMessages(it.messages, listOf(r.value))) }
                    onSent()
                }
                is AppResult.Failure -> {
                    _state.update { it.copy(sending = false) }
                    show(r.error.message)
                }
            }
        }
    }

    private suspend fun markReadIfNeeded() {
        val uid = _state.value.userId ?: return
        if (_state.value.messages.any { it.senderId != uid && it.readAt == null }) {
            if (messaging.markRead(conversationId) is AppResult.Success) live.refresh()
        }
    }
}

data class ChatActions(val back: () -> Unit, val worker: (String) -> Unit, val job: (String) -> Unit, val message: (String) -> Unit)

/** One conversation (Messages.tsx Thread): header, messages with day separators, and the send box. */
@Composable
fun ChatScreen(signedIn: AuthState.SignedIn, actions: ChatActions, viewModel: ChatViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(viewModel) { viewModel.messages.collect { actions.message(it.resolve(context)) } }
    LifecycleResumeEffect(viewModel) {
        viewModel.refreshLatest()
        onPauseOrDispose { }
    }
    Column(Modifier.fillMaxSize().imePadding()) {
        when (val c = state.conversation) {
            Loadable.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            is Loadable.Failed -> ErrorState(viewModel::load, Modifier.padding(16.dp), c.error)
            is Loadable.Ready -> {
                val conv = c.value
                if (conv == null) {
                    EmptyState(stringResource(R.string.messages_notFound), Modifier.padding(16.dp))
                } else {
                    ChatHeader(conv, signedIn, actions)
                    HorizontalDivider()
                    MessageList(state, signedIn.userId, viewModel::loadOlder, Modifier.weight(1f))
                    HorizontalDivider()
                    SendBox(state.sending, signedIn.profile?.isSuspended == true, viewModel::send)
                }
            }
        }
    }
}

@Composable
private fun ChatHeader(conv: Conversation, signedIn: AuthState.SignedIn, actions: ChatActions) {
    val other = conv.other(signedIn.userId)
    val name = other?.fullName?.ifBlank { null } ?: stringResource(R.string.common_someone)
    // As the website: the employer can open the worker's profile; workers have no employer page.
    val canOpenProfile = signedIn.profile?.role == Role.Employer && other != null
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = actions.back) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.common_back)) }
        Avatar(other?.avatarUrl, name, 40.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                name,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = if (canOpenProfile) Modifier.clickable { actions.worker(other.id) } else Modifier,
            )
            conv.job?.let { job ->
                Text(
                    job.title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable { actions.job(job.id) },
                )
            }
        }
    }
}

@Composable
private fun MessageList(state: ChatState, userId: String, loadOlder: () -> Unit, modifier: Modifier) {
    val lang = currentLanguage()
    val listState = rememberLazyListState()
    // Newest at the bottom: reverse layout keeps the view pinned to the latest message.
    val newestFirst = remember(state.messages) { state.messages.asReversed() }
    val nearTop by remember { derivedStateOf { (listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= listState.layoutInfo.totalItemsCount - 3 } }
    LaunchedEffect(nearTop, state.hasOlder) { if (nearTop && state.hasOlder) loadOlder() }
    LaunchedEffect(state.messages.lastOrNull()?.id) { if (listState.firstVisibleItemIndex <= 1) listState.animateScrollToItem(0) }
    Box(modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))) {
        if (state.messages.isEmpty()) {
            Text(
                stringResource(R.string.messages_startConversation),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.Center).padding(24.dp),
            )
        }
        LazyColumn(
            Modifier.fillMaxSize().semantics { liveRegion = LiveRegionMode.Polite },
            state = listState,
            reverseLayout = true,
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            newestFirst.forEachIndexed { i, m ->
                item(key = m.id) { Bubble(m, mine = m.senderId == userId) }
                val day = Formatters.date(m.createdAt, lang)
                val olderDay = newestFirst.getOrNull(i + 1)?.let { Formatters.date(it.createdAt, lang) }
                if (day != olderDay) {
                    item(key = "day-${m.id}") {
                        Text(
                            day,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        )
                    }
                }
            }
            if (state.loadingOlder) {
                item(key = "older") {
                    Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(24.dp)) }
                }
            }
        }
    }
}

@Composable
private fun Bubble(m: Message, mine: Boolean) {
    val lang = currentLanguage()
    val big = 18.dp
    val small = 6.dp
    // Start/end corners follow the layout direction, so the tail side flips in Arabic.
    val shape = if (mine) RoundedCornerShape(big, big, small, big) else RoundedCornerShape(big, big, big, small)
    val bg = if (mine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface
    val fg = if (mine) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
        Surface(color = bg, contentColor = fg, shape = shape, shadowElevation = 1.dp, modifier = Modifier.widthIn(max = 300.dp)) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                Text(m.body, style = MaterialTheme.typography.bodyMedium)
                Row(Modifier.align(Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                    Text(Formatters.time(m.createdAt, lang), style = MaterialTheme.typography.labelSmall, color = fg.copy(alpha = 0.7f))
                    if (mine) {
                        val read = m.readAt != null
                        Icon(
                            if (read) Icons.Outlined.DoneAll else Icons.Outlined.Done,
                            contentDescription = stringResource(if (read) R.string.messages_read else R.string.messages_sent),
                            tint = if (read) LocalExtraColors.current.accent else fg.copy(alpha = 0.7f),
                            modifier = Modifier.padding(start = 4.dp).size(14.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SendBox(sending: Boolean, suspended: Boolean, send: (String, () -> Unit) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val extra = LocalExtraColors.current
    val placeholder = stringResource(R.string.messages_placeholder)
    Column(Modifier.fillMaxWidth().padding(12.dp)) {
        if (suspended) {
            Text(stringResource(R.string.errors_suspended), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(bottom = 8.dp))
        }
        Row(verticalAlignment = Alignment.Bottom) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(MessagingRepository.BODY_MAX) },
                placeholder = { Text(placeholder) },
                label = null,
                maxLines = 5,
                enabled = !suspended,
                modifier = Modifier.weight(1f).semantics { contentDescription = placeholder },
            )
            Spacer(Modifier.width(8.dp))
            FilledIconButton(
                onClick = { send(text) { text = "" } },
                enabled = text.isNotBlank() && !sending && !suspended,
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = extra.accent, contentColor = extra.onAccent),
                modifier = Modifier.size(52.dp),
            ) {
                if (sending) {
                    CircularProgressIndicator(Modifier.size(20.dp), color = extra.onAccent, strokeWidth = 2.dp)
                } else {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = stringResource(R.string.messages_send))
                }
            }
        }
    }
}
