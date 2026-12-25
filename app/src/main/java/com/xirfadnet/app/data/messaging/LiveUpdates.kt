package com.xirfadnet.app.data.messaging

import com.xirfadnet.app.core.load.Changes
import com.xirfadnet.app.core.load.Topic
import com.xirfadnet.app.core.result.onSuccess
import com.xirfadnet.app.core.result.runCatchingApp
import com.xirfadnet.app.data.auth.AuthRepository
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.model.Message
import com.xirfadnet.app.data.supabase.ApplicationScope
import com.xirfadnet.app.data.supabase.SessionKeeper
import com.xirfadnet.app.data.supabase.toAppError
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.query.filter.FilterOperator
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.RealtimeChannel
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.decodeRecord
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.seconds

/** What an open conversation must know at once; everything else is announced as a change of its topic. */
sealed interface LiveEvent {
    data class NewMessage(val message: Message) : LiveEvent

    /** The connection was lost for a while: messages may have been missed. */
    data object Reconnected : LiveEvent
}

/** Unread counts shown on the bell, the Messages tab and the dashboard; null as long as they are not known. */
data class UnreadCounts(val messages: Long? = null, val notifications: Long? = null)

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
    private val keeper: SessionKeeper,
    private val changes: Changes,
    @param:ApplicationScope private val scope: CoroutineScope,
) {
    private val _events = MutableSharedFlow<LiveEvent>(extraBufferCapacity = EVENT_BUFFER)
    val events: SharedFlow<LiveEvent> = _events.asSharedFlow()
    private val _unread = MutableStateFlow(UnreadCounts())
    val unread: StateFlow<UnreadCounts> = _unread.asStateFlow()

    private var session: Job? = null

    /** Called when the app comes to the foreground; idempotent. */
    fun start() {
        if (session?.isActive == true) return
        session = scope.launch {
            launch { keeper.keepFresh() }
            auth.state.map { (it as? AuthState.SignedIn)?.userId }.distinctUntilChanged().collectLatest { userId ->
                if (userId == null) {
                    _unread.value = UnreadCounts()
                } else {
                    launch { countMessages() }
                    launch { countNotifications(userId) }
                    stayConnected(userId)
                }
            }
        }
    }

    /** Looks again, e.g. after something was read. */
    fun refresh() = changes.announce(Topic.Inbox, Topic.Notifications)

    /** Called when the app goes to the background: the socket is closed until [start]. */
    fun stop() {
        session?.cancel()
        session = null
    }

    /** Counts now and after every change of the inbox. Changes that come while counting are counted together. */
    private suspend fun countMessages() = changes.versions(setOf(Topic.Inbox)).conflate().collect {
        messaging.unreadCount().onSuccess { count -> _unread.update { it.copy(messages = count) } }
    }

    private suspend fun countNotifications(userId: String) = changes.versions(setOf(Topic.Notifications)).conflate().collect {
        notifications.unreadCount(userId).onSuccess { count -> _unread.update { it.copy(notifications = count) } }
    }

    /** Listens for as long as the user stays; a connection that fails is opened again later. */
    private suspend fun stayConnected(userId: String) {
        while (true) {
            runCatchingApp(Throwable::toAppError) { listen(userId) }
            delay(RECONNECT_AFTER)
        }
    }

    private suspend fun listen(userId: String) {
        keeper.awaitFresh() // the server refuses to send rows for an ended token
        val channel: RealtimeChannel = supabase.channel("user-$userId")
        try {
            coroutineScope {
                channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                    table = "notifications"
                    filter("user_id", FilterOperator.EQ, userId)
                }.onEach { changes.announce(Topic.Notifications) }.launchIn(this)
                channel.postgresChangeFlow<PostgresAction.Insert>(schema = "public") { table = "messages" }.onEach { insert ->
                    _events.emit(LiveEvent.NewMessage(insert.decodeRecord<Message>()))
                    changes.announce(Topic.Inbox)
                }.launchIn(this)
                channel.postgresChangeFlow<PostgresAction>(schema = "public") { table = "conversations" }
                    .onEach { changes.announce(Topic.Inbox) }
                    .launchIn(this)
                // What happened while the connection was lost is not sent again: look once after every reconnection
                channel.status.filter { it == RealtimeChannel.Status.SUBSCRIBED }.drop(1).onEach {
                    _events.emit(LiveEvent.Reconnected)
                    changes.announce(Topic.Inbox, Topic.Notifications)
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
        val RECONNECT_AFTER = 15.seconds
    }
}
