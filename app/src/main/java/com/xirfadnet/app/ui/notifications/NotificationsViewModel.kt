package com.xirfadnet.app.ui.notifications

import androidx.lifecycle.viewModelScope
import com.xirfadnet.app.core.load.Pages
import com.xirfadnet.app.core.load.Topic
import com.xirfadnet.app.core.load.WHILE_SHOWN
import com.xirfadnet.app.core.load.finish
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.data.messaging.LiveUpdates
import com.xirfadnet.app.data.messaging.NotificationsRepository
import com.xirfadnet.app.data.model.AppNotification
import com.xirfadnet.app.ui.PageTools
import com.xirfadnet.app.ui.account.AccountViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.Instant
import javax.inject.Inject

private const val PAGE_SIZE = 30

@HiltViewModel
class NotificationsViewModel @Inject constructor(
    tools: PageTools,
    private val repository: NotificationsRepository,
    private val live: LiveUpdates,
) : AccountViewModel(tools) {
    private val list = pages(Topic.Notifications, PAGE_SIZE, AppNotification::id, copies.notifications) { offset, limit ->
        repository.page(userId, offset, limit)
    }
    val notifications: StateFlow<Pages<AppNotification>> = list.state

    /** Whether there is anything to mark as read, also further down. */
    val unread: StateFlow<Boolean> = combine(list.state, live.unread) { pages, counts ->
        pages.items.any { it.readAt == null } || (counts.notifications ?: 0) > 0
    }.stateIn(viewModelScope, WHILE_SHOWN, false)

    fun refresh() = list.refresh()

    fun more() = list.more()

    fun read(notification: AppNotification) {
        if (notification.readAt != null) return
        live.read(all = false)
        change({ items -> items.map { if (it.id == notification.id) it.read() else it } }, quietly = true) { repository.markRead(notification.id) }
    }

    fun readAll() {
        live.read(all = true)
        change({ items -> items.map { it.read() } }) { repository.markAllRead(userId) }
    }

    fun delete(notification: AppNotification) {
        if (notification.readAt == null) live.read(all = false)
        change({ items -> items.filterNot { it.id == notification.id } }) { repository.delete(notification.id) }
    }

    /** Shows a change at once; when the server refuses it, it is taken back and the number on the bell is counted again. */
    private fun change(change: (List<AppNotification>) -> List<AppNotification>, quietly: Boolean = false, send: suspend () -> AppResult<Unit>) = finish {
        val result = list.change(change, send)
        if (result is AppResult.Failure) {
            live.notified(null)
            if (!quietly) messages.refused(result.error.message)
        }
    }
}

private fun AppNotification.read() = if (readAt == null) copy(readAt = Instant.now().toString()) else this
