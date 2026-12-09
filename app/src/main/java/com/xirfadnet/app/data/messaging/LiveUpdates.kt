package com.xirfadnet.app.data.messaging

import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.data.auth.AuthRepository
import com.xirfadnet.app.data.auth.AuthState
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.query.filter.FilterOperator
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.RealtimeChannel
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** What changed on the server for the signed-in user. */
sealed interface LiveEvent {
    data object Notifications : LiveEvent
    data class NewMessage(val conversationId: String?) : LiveEvent
    data object Conversations : LiveEvent
}

/** Unread counts shown on the bell and the Messages tab. */
data class UnreadCounts(val messages: Long = 0, val notifications: Long = 0)

/**
 * One realtime channel per signed-in user while the app is in the foreground, as useRealtimeSync on
 * the website: notifications (filtered by user_id), new messages and conversation changes. RLS decides
 * which rows reach the user. Screens listen to [events]; the badges read [unread].
 */
@Singleton
class LiveUpdates @Inject constructor(
    private val supabase: SupabaseClient,
    private val auth: AuthRepository,
    private val messaging: MessagingRepository,
    private val notifications: NotificationsRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _events = MutableSharedFlow<LiveEvent>(extraBufferCapacity = EVENT_BUFFER)
    val events: SharedFlow<LiveEvent> = _events.asSharedFlow()
    private val _unread = MutableStateFlow(UnreadCounts())
    val unread: StateFlow<UnreadCounts> = _unread.asStateFlow()

    private var session: Job? = null

    /** Called when the app comes to the foreground; idempotent. */
    fun start() {
        if (session?.isActive == true) return
        session = scope.launch {
            auth.state.map { (it as? AuthState.SignedIn)?.userId }.distinctUntilChanged().collectLatest { userId ->
                if (userId == null) {
                    _unread.value = UnreadCounts()
                } else {
                    refreshCounts(userId)
                    listen(userId)
                }
            }
        }
    }

    /** Called when the app goes to the background: the socket is closed until [start]. */
    fun stop() {
        session?.cancel()
        session = null
    }

    /** Re-reads both counts, e.g. after reading a conversation or a notification. */
    fun refresh() {
        val userId = (auth.state.value as? AuthState.SignedIn)?.userId ?: return
        scope.launch { refreshCounts(userId) }
    }

    private suspend fun refreshCounts(userId: String) {
        val messages = (messaging.unreadCount() as? AppResult.Success)?.value ?: _unread.value.messages
        val notes = (notifications.unreadCount(userId) as? AppResult.Success)?.value ?: _unread.value.notifications
        _unread.value = UnreadCounts(messages, notes)
    }

    private suspend fun listen(userId: String) {
        val channel: RealtimeChannel = supabase.channel("user-$userId")
        try {
            coroutineScope {
                channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                    table = "notifications"
                    filter("user_id", FilterOperator.EQ, userId)
                }.onEach {
                    _events.emit(LiveEvent.Notifications)
                    refreshCounts(userId)
                }.launchIn(this)
                channel.postgresChangeFlow<PostgresAction.Insert>(schema = "public") { table = "messages" }.onEach { insert ->
                    val id = (insert.record["conversation_id"] as? JsonPrimitive)?.contentOrNull
                    _events.emit(LiveEvent.NewMessage(id))
                    refreshCounts(userId)
                }.launchIn(this)
                channel.postgresChangeFlow<PostgresAction>(schema = "public") { table = "conversations" }.onEach {
                    _events.emit(LiveEvent.Conversations)
                }.launchIn(this)
                channel.subscribe()
                awaitCancellation()
            }
        } finally {
            withContext(NonCancellable) { supabase.realtime.removeChannel(channel) }
        }
    }

    private companion object {
        const val EVENT_BUFFER = 16
    }
}
