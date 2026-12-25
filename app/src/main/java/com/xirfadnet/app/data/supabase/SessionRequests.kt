package com.xirfadnet.app.data.supabase

import io.ktor.client.call.HttpClientCall
import io.ktor.client.plugins.api.ClientPlugin
import io.ktor.client.plugins.api.Send
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.isWebsocket
import kotlinx.coroutines.delay
import java.io.IOException
import kotlin.time.Duration.Companion.seconds

/**
 * Database functions that only read, or whose repetition changes nothing. The library repeats lost GET requests
 * itself; functions are called with POST, so it leaves them alone.
 */
private val REPEATABLE_FUNCTIONS = setOf(
    "admin_list_users", "admin_stats", "get_or_create_conversation", "get_tender_by_token", "is_admin", "mark_conversation_read",
    "my_tenders", "pending_tender_count", "public_stats", "tender_bid_count", "trade_job_counts", "unread_message_count",
)
private val REPEAT_DELAYS = listOf(1.seconds, 2.seconds)
private const val BEARER = "Bearer "

/** Every request of a signed-in user leaves with a valid token; see [SessionKeeper]. */
@Suppress("FunctionNaming")
internal fun SessionRequests(keeper: SessionKeeper): ClientPlugin<Unit> = createClientPlugin("SessionRequests") {
    on(Send) { request ->
        if (request.url.protocol.isWebsocket()) keeper.awaitLive()
        val sent = request.token ?: return@on proceed(request)
        request.token = keeper.tokenFor(sent)
        val call = proceedRepeating(request)
        // The phone's clock can be wrong: the token looked valid here, but not to the server
        if (call.response.status != HttpStatusCode.Unauthorized || !request.canBeSentAgain()) return@on call
        val other = request.token?.let { keeper.tokenAfterRefusal(it) } ?: return@on call
        request.token = other
        proceed(request)
    }
}

private suspend fun Send.Sender.proceedRepeating(request: HttpRequestBuilder): HttpClientCall {
    if (request.isRepeatableFunction()) {
        for (pause in REPEAT_DELAYS) {
            try {
                return proceed(request)
            } catch (@Suppress("SwallowedException") e: IOException) {
                delay(pause) // the connection was lost: try again
            }
        }
    }
    return proceed(request)
}

private var HttpRequestBuilder.token: String?
    get() = headers[HttpHeaders.Authorization]?.takeIf { it.startsWith(BEARER) }?.removePrefix(BEARER)
    set(value) {
        headers[HttpHeaders.Authorization] = BEARER + value
    }

private fun HttpRequestBuilder.isRepeatableFunction(): Boolean {
    val path = url.pathSegments
    return method == HttpMethod.Post && path.getOrNull(path.size - 2) == "rpc" && path.last() in REPEATABLE_FUNCTIONS
}

/** False for a file being uploaded: its content can be read only once. */
private fun HttpRequestBuilder.canBeSentAgain() = body is OutgoingContent.ByteArrayContent || body is OutgoingContent.NoContent
