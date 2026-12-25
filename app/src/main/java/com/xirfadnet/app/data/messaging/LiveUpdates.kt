package com.xirfadnet.app.data.messaging

import com.xirfadnet.app.core.load.Changes
import com.xirfadnet.app.core.load.Topic
import com.xirfadnet.app.core.result.onSuccess
import com.xirfadnet.app.core.result.runCatchingApp
import com.xirfadnet.app.data.auth.AuthRepository
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.auth.user
import com.xirfadnet.app.data.model.AppNotification
import com.xirfadnet.app.data.model.Message
import com.xirfadnet.app.data.supabase.ApplicationScope
import com.xirfadnet.app.data.supabase.SessionKeeper
import com.xirfadnet.app.data.supabase.toAppError
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.query.filter.FilterOperator
import io.github.jan.supabase.realtime.HasRecord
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
import kotlinx.coroutines.channels.Channel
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
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** Unread counts shown on the bell, the Messages tab and the dashboard; null as long as they are not known. */
data class UnreadCounts(val messages: Long? = null, val notifications: Long? = null)

/** What a notification says has happened, besides the notification itself (its types are those of the database triggers). */
private fun topicsOf(notification: String?): Set<Topic> = when (notification) {
    "application_new" -> setOf(Topic.Applicants, Topic.Jobs)
    "application_status" -> setOf(Topic.Applications)
    "review_new" -> setOf(Topic.Profile)
    "verification_approved", "verification_rejected" -> setOf(Topic.Documents, Topic.Profile)
    "tender_bid" -> setOf(Topic.Tenders)
    else -> emptySet()
}

/**
 * One realtime channel per signed-in user while the app is in the foreground, as useRealtimeSync on
 * the website: notifications (filtered by user_id), messages and conversations. RLS decides which rows
 * reach the user. The open conversation listens to [messages], the badges read [unread], and every other
 * page hears of it through [Changes].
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
    private val _messages = MutableSharedFlow<Message>(extraBufferCapacity = MESSAGE_BUFFER)

    /** Messages as soon as they are known: new ones, the user's own that were just sent, and those that were just read. */
    val messages: SharedFlow<Message> = _messages.asSharedFlow()
    private val _unread = MutableStateFlow(UnreadCounts())
    val unread: StateFlow<UnreadCounts> = _unread.asStateFlow()

    private var session: Job? = null
    private val news = Channel<Set<Topic>>(Channel.UNLIMITED)

    init {
        scope.launch { for (first in news) announceTogether(first) }
    }

    /** One message changes several rows, and each of them is told by itself: the pages are to load only once for all. */
    private suspend fun announceTogether(first: Set<Topic>) {
        delay(MOMENT)
        changes.announce(generateSequence { news.tryReceive().getOrNull() }.fold(first) { all, topics -> all + topics })
    }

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

    /** There is a new message, or one was read. */
    suspend fun arrived(message: Message) {
        _messages.emit(message)
        val readByOther = message.readAt != null && message.senderId == auth.state.value.user?.userId
        if (!readByOther) inboxChanged()
    }

    /** A conversation has a new last message, or there is a new one. */
    fun inboxChanged() {
        news.trySend(setOf(Topic.Inbox))
    }

    /** There is a new notification of this [type]; null when one was read or deleted. */
    fun notified(type: String?) {
        news.trySend(topicsOf(type) + Topic.Notifications)
    }

    /** The connection is there. What happened before is not told, and may have come after the pages were loaded. */
    fun connected() {
        changes.connected()
        news.trySend(setOf(Topic.Messages, Topic.Inbox, Topic.Notifications))
    }

    /** The user has read one notification, or [all] of them. */
    fun read(all: Boolean) = _unread.update { counts ->
        counts.copy(notifications = if (all) 0 else counts.notifications?.let { (it - 1).coerceAtLeast(0) })
    }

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
                }.onEach { notified((it as? PostgresAction.Insert)?.decodeRecord<AppNotification>()?.type) }.launchIn(this)
                channel.postgresChangeFlow<PostgresAction>(schema = "public") { table = "messages" }
                    .onEach { if (it is HasRecord) arrived(it.decodeRecord<Message>()) }
                    .launchIn(this)
                channel.postgresChangeFlow<PostgresAction>(schema = "public") { table = "conversations" }.onEach { inboxChanged() }.launchIn(this)
                channel.status.filter { it == RealtimeChannel.Status.SUBSCRIBED }.onEach { connected() }.launchIn(this)
                channel.subscribe()
                awaitCancellation()
            }
        } finally {
            withContext(NonCancellable) { supabase.realtime.removeChannel(channel) }
        }
    }

    private companion object {
        const val MESSAGE_BUFFER = 16
        val MOMENT = 300.milliseconds
        val RECONNECT_AFTER = 15.seconds
    }
}
