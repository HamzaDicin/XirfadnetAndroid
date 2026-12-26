package com.xirfadnet.app.testing

import com.xirfadnet.app.data.supabase.SessionKeeper
import io.github.jan.supabase.annotations.SupabaseInternal
import io.github.jan.supabase.realtime.RealtimeMessage
import io.github.jan.supabase.realtime.RealtimeProtocolVersion
import io.github.jan.supabase.realtime.websocket.RealtimeWebsocket
import io.github.jan.supabase.realtime.websocket.RealtimeWebsocketFactory
import io.ktor.websocket.Frame
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.io.IOException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.time.Duration

/**
 * The server's side of the live connection. It treats channels as the real one does: when the same one is joined a second
 * time over the same connection, that counts and the first is closed. A join is confirmed at once, but what changes is only
 * told from the moment the server says that it is listening to the database.
 */
@OptIn(SupabaseInternal::class)
class FakeLive(private val keeper: SessionKeeper, private val scope: CoroutineScope) : RealtimeWebsocketFactory {
    val connections = mutableListOf<Connection>()

    /** Runs before a connection is there; throws when there will be none. */
    var onConnect: suspend () -> Unit = {}

    /** How long it takes to send something. */
    var sending = Duration.ZERO

    /** How long after a join it takes until the server listens to the database. */
    var listensAfter = Duration.ZERO

    /** What becomes of a join: [OK], [REFUSED], [UNANSWERED] (the channel is open, but the app does not know) or [LOST]. */
    var onJoin: () -> String = { OK }

    override suspend fun create(url: String): RealtimeWebsocket {
        keeper.awaitLive() // as every request for a live connection, see SessionRequests
        onConnect()
        return Connection().also { connections += it }
    }

    /** Tells whoever listens to [table] that it has a new row. */
    fun added(table: String, vararg row: Pair<String, String?>) = connections.lastOrNull()?.added(table, row.toMap()) ?: false

    inner class Connection : RealtimeWebsocket {
        var joins = 0
            private set
        var open = true
            private set
        private val joined = mutableMapOf<String, RealtimeMessage>()
        private val listening = mutableSetOf<RealtimeMessage>()
        val channels: Set<String> get() = joined.keys
        private val incoming = Channel<Frame>(Channel.UNLIMITED)
        private var ref = 0

        override val hasIncomingMessages = true
        override fun makeRef() = "${ref++}"
        override suspend fun receive() = incoming.receive()
        override suspend fun send(data: ByteArray) = Unit
        override suspend fun blockUntilDisconnect() = awaitCancellation()
        override fun disconnect() = lose()

        override suspend fun send(message: RealtimeMessage, vsn: RealtimeProtocolVersion) {
            delay(sending)
            when (message.event) {
                "phx_join" -> join(message)
                "phx_leave" -> joined.remove(message.topic)
                else -> say(message, "phx_reply", reply(OK))
            }
        }

        private fun join(message: RealtimeMessage) {
            joins++
            val status = onJoin()
            if (status == LOST) return
            val before = joined.remove(message.topic)
            if (status != REFUSED) joined[message.topic] = message
            if (status != UNANSWERED) say(message, "phx_reply", reply(status, "postgres_changes" to wanted(message)))
            if (before != null) say(before, "phx_close")
            if (status != REFUSED) scope.launch { listen(message) }
        }

        private suspend fun listen(join: RealtimeMessage) {
            delay(listensAfter)
            if (joined[join.topic] !== join) return
            listening += join
            val news = mapOf("extension" to "postgres_changes", "status" to OK, "message" to "Subscribed to PostgreSQL", "channel" to join.topic)
            say(join, "system", JsonObject(news.mapValues { text(it.value) }))
        }

        /** The server ends the channel, as it does when the token it was joined with has ended. */
        fun close() = joined.values.toList().also { joined.clear() }.forEach { say(it, "phx_close") }

        /** The network is gone. */
        fun lose() {
            open = false
            joined.clear()
            incoming.close(IOException("connection lost"))
        }

        fun added(table: String, row: Map<String, String?>): Boolean {
            val change = JsonObject(
                mapOf(
                    "type" to text("INSERT"), "schema" to text("public"), "table" to text(table),
                    "commit_timestamp" to text("2026-12-20T08:00:00Z"),
                    "columns" to buildJsonArray { row.keys.forEach { add(JsonObject(mapOf("name" to text(it), "type" to text("text")))) } },
                    "record" to JsonObject(row.mapValues { text(it.value) }),
                ),
            )
            val told = joined.values.filter { join -> join in listening && wanted(join).any { it.jsonObject["table"]?.jsonPrimitive?.content == table } }
            told.forEach { join ->
                val ids = wanted(join).filter { it.jsonObject["table"]?.jsonPrimitive?.content == table }.map { it.jsonObject.getValue("id") }
                say(join, "postgres_changes", JsonObject(mapOf("ids" to JsonArray(ids), "data" to change)))
            }
            return told.isNotEmpty()
        }

        private fun say(to: RealtimeMessage, event: String, payload: JsonObject = JsonObject(emptyMap())) {
            val ref = if (event == "phx_reply") to.ref else null
            incoming.trySend(Frame.Text(JsonArray(listOf(text(to.joinRef), text(ref), text(to.topic), text(event), payload)).toString()))
        }
    }

    companion object {
        const val OK = "ok"
        const val REFUSED = "error"
        const val UNANSWERED = "unanswered"
        const val LOST = "lost"

        private fun text(value: String?) = JsonPrimitive(value)

        private fun reply(status: String, vararg response: Pair<String, JsonElement>) =
            JsonObject(mapOf("status" to text(status), "response" to JsonObject(response.toMap())))

        /** What a join wants to hear of, numbered as the server does it. */
        private fun wanted(join: RealtimeMessage) = join.payload.getValue("config").jsonObject.getValue("postgres_changes").jsonArray
            .mapIndexed { i, wish -> JsonObject(wish.jsonObject + ("id" to JsonPrimitive(i + 1))) }
            .let(::JsonArray)
    }
}
