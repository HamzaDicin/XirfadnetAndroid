package com.xirfadnet.app.ui.messages

import androidx.lifecycle.viewModelScope
import com.xirfadnet.app.core.load.Loaded
import com.xirfadnet.app.core.load.Topic
import com.xirfadnet.app.core.load.WHILE_SHOWN
import com.xirfadnet.app.data.messaging.MessagingRepository
import com.xirfadnet.app.data.messaging.Outbox
import com.xirfadnet.app.data.model.Inbox
import com.xirfadnet.app.ui.PageTools
import com.xirfadnet.app.ui.account.AccountViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ConversationsViewModel @Inject constructor(tools: PageTools, messaging: MessagingRepository, outbox: Outbox) : AccountViewModel(tools) {
    private val list = load(Topic.Inbox, saved = copies.inbox) { messaging.inbox(userId) }
    val inbox: StateFlow<Loaded<Inbox>> = list.state

    /** The conversations with a message that could not be sent. */
    val unsent: StateFlow<Set<String>> = outbox.unsent
        .map { all -> all.filter { it.problem != null }.map { it.message.conversationId }.toSet() }
        .stateIn(viewModelScope, WHILE_SHOWN, emptySet())

    fun refresh() = list.refresh()

    /** The user opens a conversation and reads it: when they come back to the list, it says so at once. */
    fun opened(conversationId: String) {
        viewModelScope.launch { list.update { it.copy(unread = it.unread - conversationId) } }
    }
}
