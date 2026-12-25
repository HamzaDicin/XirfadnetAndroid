package com.xirfadnet.app.data.messaging

import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.result.orNotFound
import com.xirfadnet.app.core.result.runCatchingApp
import com.xirfadnet.app.data.model.AppNotification
import com.xirfadnet.app.data.model.Conversation
import com.xirfadnet.app.data.model.Inbox
import com.xirfadnet.app.data.model.Message
import com.xirfadnet.app.data.model.Page
import com.xirfadnet.app.data.supabase.toAppError
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Count
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

private fun mapError(e: Throwable) = e.toAppError()

private const val CONVERSATIONS_SELECT = "*, worker:profiles!conversations_worker_id_fkey(id, full_name, avatar_url), " +
    "employer:profiles!conversations_employer_id_fkey(id, full_name, avatar_url), job:jobs(id, title)"

@Serializable
private data class MessageRow(
    val id: String,
    @SerialName("conversation_id") val conversationId: String,
    @SerialName("sender_id") val senderId: String,
    val body: String,
)

@Serializable
private data class ConversationId(@SerialName("conversation_id") val conversationId: String)

/** Conversations and messages (Messages.tsx, lib/conversations.ts). */
@Singleton
class MessagingRepository @Inject constructor(private val supabase: SupabaseClient) {
    /** Newest activity first, and the unread incoming messages counted per conversation, as the website. */
    suspend fun inbox(userId: String): AppResult<Inbox> = runCatchingApp(::mapError) {
        coroutineScope {
            val unread = async { unread(userId) }
            val conversations = supabase.from("conversations").select(Columns.raw(CONVERSATIONS_SELECT)) {
                filter { or { eq("worker_id", userId); eq("employer_id", userId) } }
                order("last_message_at", Order.DESCENDING, nullsFirst = false)
            }.decodeList<Conversation>()
            Inbox(conversations, unread.await())
        }
    }

    private suspend fun unread(userId: String): Map<String, Int> = supabase.from("messages").select(Columns.list("conversation_id")) {
        filter {
            exact("read_at", null)
            neq("sender_id", userId)
        }
    }.decodeList<ConversationId>().groupingBy { it.conversationId }.eachCount()

    suspend fun conversation(id: String): AppResult<Conversation> = runCatchingApp(::mapError) {
        supabase.from("conversations").select(Columns.raw(CONVERSATIONS_SELECT)) { filter { eq("id", id) } }.decodeSingleOrNull<Conversation>()
    }.orNotFound()

    /**
     * One page of messages, oldest first. [before] is the created_at of the oldest message already shown:
     * the website loads the last 500 at once, the app pages back through older ones instead.
     */
    suspend fun messages(conversationId: String, before: String? = null, limit: Long = PAGE): AppResult<List<Message>> = runCatchingApp(::mapError) {
        supabase.from("messages").select {
            filter {
                eq("conversation_id", conversationId)
                if (before != null) lt("created_at", before)
            }
            order("created_at", Order.DESCENDING)
            limit(limit)
        }.decodeList<Message>().reversed()
    }

    /**
     * Stores a message of 1 to 2000 characters under the id it already has: when the answer is lost it can be sent
     * again, and the database refuses the second one as a duplicate. Refused for suspended users.
     */
    suspend fun send(message: Message): AppResult<Message> = runCatchingApp(::mapError) {
        val row = message.run { MessageRow(id, conversationId, senderId, body) }
        supabase.from("messages").insert(row) { select() }.decodeSingle<Message>()
    }

    suspend fun markRead(conversationId: String): AppResult<Unit> = runCatchingApp(::mapError) {
        supabase.postgrest.rpc("mark_conversation_read", buildJsonObject { put("p_conversation", conversationId) })
        Unit
    }

    /** Opens (or creates) the conversation with [otherUserId], about [jobId] when given. */
    suspend fun open(otherUserId: String, jobId: String? = null): AppResult<String> = runCatchingApp(::mapError) {
        supabase.postgrest.rpc(
            "get_or_create_conversation",
            buildJsonObject {
                put("p_other", otherUserId)
                put("p_job", jobId)
            },
        ).decodeAs<String>()
    }

    suspend fun unreadCount(): AppResult<Long> = runCatchingApp(::mapError) {
        supabase.postgrest.rpc("unread_message_count").decodeAs<Long>()
    }

    companion object {
        const val PAGE = 50L
        const val BODY_MAX = 2000
    }
}

/** The user's notifications (useNotifications.ts, Notifications.tsx). */
@Singleton
class NotificationsRepository @Inject constructor(private val supabase: SupabaseClient) {
    suspend fun page(userId: String, offset: Int, limit: Int): AppResult<Page<AppNotification>> = runCatchingApp(::mapError) {
        val result = supabase.from("notifications").select {
            count(Count.EXACT)
            filter { eq("user_id", userId) }
            order("created_at", Order.DESCENDING)
            range(offset.toLong(), offset + limit - 1L)
        }
        Page(result.decodeList<AppNotification>(), result.countOrNull() ?: 0)
    }

    suspend fun unreadCount(userId: String): AppResult<Long> = runCatchingApp(::mapError) {
        supabase.from("notifications").select {
            filter {
                eq("user_id", userId)
                exact("read_at", null)
            }
            count(Count.EXACT)
            limit(1)
        }.countOrNull() ?: 0L
    }

    suspend fun markRead(id: String): AppResult<Unit> = runCatchingApp(::mapError) {
        supabase.from("notifications").update(buildJsonObject { put("read_at", Instant.now().toString()) }) { filter { eq("id", id) } }
        Unit
    }

    suspend fun markAllRead(userId: String): AppResult<Unit> = runCatchingApp(::mapError) {
        supabase.from("notifications").update(buildJsonObject { put("read_at", Instant.now().toString()) }) {
            filter {
                eq("user_id", userId)
                exact("read_at", null)
            }
        }
        Unit
    }

    suspend fun delete(id: String): AppResult<Unit> = runCatchingApp(::mapError) {
        supabase.from("notifications").delete { filter { eq("id", id) } }
        Unit
    }
}
