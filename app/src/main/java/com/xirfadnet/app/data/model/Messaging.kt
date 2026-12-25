package com.xirfadnet.app.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** One side of a conversation, as embedded from profiles. */
@Serializable
data class Party(
    val id: String,
    @SerialName("full_name") val fullName: String = "",
    @SerialName("avatar_url") val avatarUrl: String? = null,
)

@Serializable
data class JobRef(val id: String, val title: String = "")

/** public.conversations with both parties and the job (Messages.tsx). */
@Serializable
data class Conversation(
    val id: String,
    @SerialName("worker_id") val workerId: String,
    @SerialName("employer_id") val employerId: String,
    @SerialName("job_id") val jobId: String? = null,
    @SerialName("last_message") val lastMessage: String? = null,
    @SerialName("last_message_at") val lastMessageAt: String? = null,
    @SerialName("created_at") val createdAt: String = "",
    val worker: Party? = null,
    val employer: Party? = null,
    val job: JobRef? = null,
) {
    fun other(userId: String): Party? = if (workerId == userId) employer else worker
}

/** The conversation list with the number of unread incoming messages per conversation. */
@Serializable
data class Inbox(val conversations: List<Conversation>, val unread: Map<String, Int>)

@Serializable
data class Message(
    val id: String,
    @SerialName("conversation_id") val conversationId: String,
    @SerialName("sender_id") val senderId: String,
    val body: String,
    @SerialName("read_at") val readAt: String? = null,
    @SerialName("created_at") val createdAt: String,
)

/** public.notifications; [data] holds names, titles and ids written by the database triggers. */
@Serializable
data class AppNotification(
    val id: String,
    @SerialName("user_id") val userId: String,
    val type: String,
    val data: JsonObject? = null,
    @SerialName("read_at") val readAt: String? = null,
    @SerialName("created_at") val createdAt: String,
) {
    /** A value of [data] as text: strings and numbers alike, null when missing or empty. */
    fun value(key: String): String? = (data?.get(key) as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
}

/** Adds [incoming] to [current] (replacing rows with the same id, so read marks update), oldest first. */
fun mergeMessages(current: List<Message>, incoming: List<Message>): List<Message> =
    (current.associateBy { it.id } + incoming.associateBy { it.id }).values.sortedWith(compareBy({ it.createdAt }, { it.id }))
