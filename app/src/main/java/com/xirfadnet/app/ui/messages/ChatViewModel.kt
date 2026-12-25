package com.xirfadnet.app.ui.messages

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.xirfadnet.app.core.load.Loaded
import com.xirfadnet.app.core.load.Loader
import com.xirfadnet.app.core.load.Saved
import com.xirfadnet.app.core.load.Topic
import com.xirfadnet.app.core.load.WHILE_SHOWN
import com.xirfadnet.app.core.load.finish
import com.xirfadnet.app.core.result.AppError
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.result.map
import com.xirfadnet.app.core.result.onSuccess
import com.xirfadnet.app.core.ui.kept
import com.xirfadnet.app.data.messaging.LiveUpdates
import com.xirfadnet.app.data.messaging.MessagingRepository
import com.xirfadnet.app.data.messaging.Outbox
import com.xirfadnet.app.data.messaging.Unsent
import com.xirfadnet.app.data.model.Conversation
import com.xirfadnet.app.data.model.Message
import com.xirfadnet.app.data.model.mergeMessages
import com.xirfadnet.app.ui.PageTools
import com.xirfadnet.app.ui.account.AccountViewModel
import com.xirfadnet.app.ui.navigation.ChatRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject

/** How far a message of the user has come. */
enum class Delivery { Sending, Failed, Sent, Read }

/** A message as the conversation shows it. [delivery] is null for those of the other person. */
data class ChatMessage(val message: Message, val delivery: Delivery?)

/** What is known of the messages before those that are shown. */
data class Older(val loading: Boolean = false, val error: AppError? = null, val end: Boolean = false)

private const val PAGE = MessagingRepository.PAGE.toInt()

@HiltViewModel
class ChatViewModel @Inject constructor(
    handle: SavedStateHandle,
    tools: PageTools,
    private val messaging: MessagingRepository,
    private val outbox: Outbox,
    private val live: LiveUpdates,
) : AccountViewModel(tools) {
    private val id = handle.toRoute<ChatRoute>().id

    private val about: Loader<Conversation> = load(saved = copies.conversation(id)) { messaging.conversation(id) }

    /** Who it is with and what it is about. */
    val conversation: StateFlow<Loaded<Conversation>> = about.state

    /** The messages before those shown; null as long as neither the phone nor the server has told any. */
    private val before = MutableStateFlow<Older?>(null)

    /** The phone keeps the newest messages only. */
    private val kept = object : Saved<List<Message>> {
        private val copy = copies.messages(id)
        override suspend fun read() = copy.read()?.also { before.value = Older() }
        override suspend fun write(value: List<Message>) = copy.write(value.takeLast(PAGE))
    }

    /** The messages the server has, as far as they are known, oldest first. */
    private val stored: Loader<List<Message>> = load(Topic.Messages, saved = kept) { newest() }

    /** All messages, oldest first; those the server does not have yet come last (the clock of the phone may be wrong). */
    val thread: StateFlow<Loaded<List<ChatMessage>>> =
        combine(stored.state, outbox.unsent) { stored, unsent -> shown(stored, unsent) }.stateIn(viewModelScope, WHILE_SHOWN, Loaded())

    /** What the user writes on a slow connection is there before all the others: these are still on their way then. */
    val older: StateFlow<Older> =
        combine(before, stored.state) { before, stored -> before ?: Older(loading = stored.loading) }.stateIn(viewModelScope, WHILE_SHOWN, Older())
    private var loadingOlder: Job? = null

    private val _draft = handle.kept("draft", "")
    val draft: StateFlow<String> = _draft.asStateFlow()

    private val visible = MutableStateFlow(false)

    init {
        viewModelScope.launch {
            live.messages.filter { it.conversationId == id }.collect { message -> stored.update(emptyList()) { mergeMessages(it, listOf(message)) } }
        }
        viewModelScope.launch { markWhatIsSeen() }
    }

    /** The newest messages together with the older ones already shown, unless some in between may be missing. */
    private suspend fun newest(): AppResult<List<Message>> = messaging.messages(id).map { page ->
        val known = stored.state.value.value.orEmpty()
        val complete = page.size < PAGE
        val gap = !complete && known.none { it.id == page.first().id }
        if (gap) loadingOlder?.cancel()
        if (complete || gap || before.value == null) before.value = Older(end = complete)
        if (complete || gap) page else mergeMessages(known, page)
    }

    private fun shown(stored: Loaded<List<Message>>, unsent: List<Unsent>): Loaded<List<ChatMessage>> {
        val there = stored.value.orEmpty()
        val written = unsent.filter { it.message.conversationId == id && there.none { message -> message.id == it.message.id } }
        val all = there.map { ChatMessage(it, it.delivery()) } +
            written.map { ChatMessage(it.message, if (it.problem == null) Delivery.Sending else Delivery.Failed) }
        return Loaded(all.takeUnless { stored.value == null && it.isEmpty() }, stored.loading, stored.error)
    }

    private fun Message.delivery() = when {
        senderId != userId -> null
        readAt == null -> Delivery.Sent
        else -> Delivery.Read
    }

    fun refresh() {
        about.refresh()
        stored.refresh()
    }

    /** Loads the messages before the first one. */
    fun showOlder() {
        val first = stored.state.value.takeIf { !it.loading && it.error == null }?.value?.firstOrNull() ?: return
        if (before.value?.run { loading || end } != false) return
        before.value = Older(loading = true)
        loadingOlder = viewModelScope.launch {
            when (val result = ask { messaging.messages(id, first.createdAt) }) {
                is AppResult.Success -> {
                    stored.update { mergeMessages(result.value, it) }
                    before.value = Older(end = result.value.size < PAGE)
                }
                is AppResult.Failure -> before.value = Older(error = result.error)
            }
        }
    }

    /** Whether the user sees the page. Behind another page or in the background nothing of it is read. */
    fun onScreen(visible: Boolean) {
        this.visible.value = visible
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun markWhatIsSeen() = visible
        .flatMapLatest { if (it) stored.state.map(::unread) else flowOf(emptySet()) }
        .distinctUntilChanged()
        .conflate()
        .collect { ids -> if (ids.isNotEmpty()) finish { markRead(ids) }.join() }

    /** What the other person has written and the user has not read yet. */
    private fun unread(messages: Loaded<List<Message>>): Set<String> =
        messages.value.orEmpty().takeUnless { messages.loading }.orEmpty().filter { it.senderId != userId && it.readAt == null }.map { it.id }.toSet()

    private suspend fun markRead(ids: Set<String>) {
        val now = Instant.now().toString()
        val result = messaging.markRead(id)
        result.onSuccess { stored.update { all -> all.map { if (it.id in ids && it.readAt == null) it.copy(readAt = now) else it } } }
        result.announce(Topic.Inbox, Topic.Notifications)
    }

    fun type(text: String) {
        _draft.value = text.take(MessagingRepository.BODY_MAX)
    }

    fun send() {
        if (draft.value.isBlank()) return
        outbox.send(id, draft.value)
        _draft.value = ""
    }

    fun sendAgain() = outbox.sendAgain(id)

    fun discard(message: Message) = outbox.discard(message.id)
}
