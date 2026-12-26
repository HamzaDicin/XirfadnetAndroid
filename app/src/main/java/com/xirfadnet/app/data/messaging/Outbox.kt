package com.xirfadnet.app.data.messaging

import com.xirfadnet.app.R
import com.xirfadnet.app.core.load.Changes
import com.xirfadnet.app.core.load.Topic
import com.xirfadnet.app.core.result.AppError
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.result.ErrorKind
import com.xirfadnet.app.core.ui.Notices
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.data.auth.AuthRepository
import com.xirfadnet.app.data.auth.user
import com.xirfadnet.app.data.db.UserCache
import com.xirfadnet.app.data.db.UserCopies
import com.xirfadnet.app.data.model.Message
import com.xirfadnet.app.data.model.mergeMessages
import com.xirfadnet.app.data.supabase.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** A message of the user that the server does not have yet: it is on its way or, with a [problem], it was not sent. */
@Serializable
data class Unsent(
    val message: Message,
    val problem: ErrorKind? = null,
    /** The user has been told that it was not sent. */
    val told: Boolean = false,
)

/**
 * The messages the user has written, until the server has them. They are sent one after the other, also when the page
 * was left meanwhile, and kept on the phone in case the app is closed first. What fails because of the network is tried
 * again by itself; what the server refuses stays until the user sends it again or gives it up.
 */
@Singleton
class Outbox @Inject constructor(
    private val auth: AuthRepository,
    private val messaging: MessagingRepository,
    private val live: LiveUpdates,
    private val cache: UserCache,
    private val changes: Changes,
    private val notices: Notices,
    @param:ApplicationScope private val scope: CoroutineScope,
) {
    private val _unsent = MutableStateFlow<List<Unsent>>(emptyList())

    /** In the order they were written. */
    val unsent: StateFlow<List<Unsent>> = _unsent.asStateFlow()

    init {
        scope.launch {
            auth.state.map { it.user?.userId }.distinctUntilChanged().collectLatest { userId ->
                // Nobody sends or sees what somebody else has written on this phone
                _unsent.update { list -> list.filter { it.message.senderId == userId } }
                if (userId != null) work(cache.of(userId))
            }
        }
    }

    fun send(conversationId: String, text: String) {
        val userId = auth.state.value.user?.userId ?: return
        val message = Message(UUID.randomUUID().toString(), conversationId, userId, text.trim(), createdAt = Instant.now().toString())
        retry() // what was written before goes first
        _unsent.update { it + Unsent(message) }
    }

    /** The user wants what was not sent in this conversation to be sent all the same. */
    fun sendAgain(conversationId: String) = _unsent.update { list ->
        list.map { if (it.problem != null && it.message.conversationId == conversationId) Unsent(it.message) else it }
    }

    /** The network or the user is back: what could not be sent without a network is sent now. */
    fun retry() = _unsent.update { list -> list.map { if (it.problem?.isTemporary == true) it.copy(problem = null) else it } }

    fun discard(messageId: String) = _unsent.update { list -> list.filterNot { it.message.id == messageId } }

    /** Sends for as long as this user is logged in. */
    private suspend fun work(copies: UserCopies): Unit = coroutineScope {
        val before = copies.unsent.read().orEmpty()
        _unsent.update { written -> before + written }
        launch { unsent.collect { copies.unsent.write(it) } }
        launch { changes.returns.collect { retry() } }
        var failures = 0
        while (true) {
            val next = withTimeoutOrNull(pauseAfter(failures)) { unsent.map { it.firstWaiting() }.first { it != null } }
            when {
                next == null -> retry()
                deliver(next, copies) -> failures = 0
                else -> failures++
            }
        }
    }

    private fun List<Unsent>.firstWaiting() = firstOrNull { it.problem == null }

    /** How long to wait before trying again by itself. */
    private fun pauseAfter(failures: Int): Duration =
        if (unsent.value.any { it.problem?.isTemporary == true }) PAUSES.getOrElse(failures - 1) { Duration.INFINITE } else Duration.INFINITE

    /** Whether the server could be reached. */
    private suspend fun deliver(unsent: Unsent, copies: UserCopies): Boolean {
        val message = unsent.message
        when (val result = messaging.send(message)) {
            is AppResult.Success -> delivered(result.value, copies)
            is AppResult.Failure -> when {
                result.error.kind == ErrorKind.Duplicate -> {
                    // It had arrived, only the answer was lost: the open page has to ask for the time it was sent at
                    delivered(message, copies)
                    changes.announce(Topic.Messages)
                }
                result.error.kind.isTemporary -> {
                    failed(result.error, unsent) { it.problem == null }
                    return false
                }
                else -> failed(result.error, unsent) { it.message.id == message.id }
            }
        }
        return true
    }

    /** The page is told before the message leaves this list, so that it never disappears in between. */
    private suspend fun delivered(message: Message, copies: UserCopies) {
        val conversation = copies.messages(message.conversationId)
        conversation.write(mergeMessages(conversation.read().orEmpty(), listOf(message)).takeLast(MessagingRepository.PAGE.toInt()))
        live.arrived(message)
        discard(message.id)
    }

    private fun failed(error: AppError, first: Unsent, which: (Unsent) -> Boolean) {
        _unsent.update { list -> list.map { if (which(it)) it.copy(problem = error.kind, told = true) else it } }
        if (!first.told) notices.messages.refused(UiText.Res(R.string.app_messageNotSent, listOf(error.message)))
    }

    private companion object {
        /** After these the network or the user has to come back first. */
        val PAUSES = listOf(5.seconds, 15.seconds, 30.seconds, 1.minutes, 2.minutes, 5.minutes)
    }
}
