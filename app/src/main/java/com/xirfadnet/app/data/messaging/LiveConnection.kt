package com.xirfadnet.app.data.messaging

import com.xirfadnet.app.data.supabase.ApplicationScope
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.realtime.RealtimeChannel
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.realtime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.seconds

/**
 * The connection through which the server tells its news. The library opens a lost one again by itself and then joins the
 * channels it knows. It gets confused when somebody else asks for a connection meanwhile: a channel is joined twice, of
 * which the server closes one, or the next lost connection is not opened again. So it is only asked for one when it is not
 * opening one already, and hears of the channel when the connection is there.
 */
@Singleton
class LiveConnection @Inject constructor(
    private val supabase: SupabaseClient,
    @param:ApplicationScope private val scope: CoroutineScope,
) {
    private val realtime get() = supabase.realtime

    /** From the request for a connection until it is closed on purpose, the library sees to it that there is one. */
    private var requested = false
    private var closing: Job? = null

    /** Listens to the channel [name] until cancelled, whatever happens to the connection; [listen] says to what. */
    suspend fun join(name: String, listen: RealtimeChannel.(CoroutineScope) -> Unit) {
        try {
            open()
            val channel = supabase.channel(name)
            try {
                coroutineScope {
                    channel.listen(this)
                    channel.subscribe()
                    channel.stayJoined()
                }
            } finally {
                withContext(NonCancellable) {
                    channel.unsubscribe()
                    realtime.removeChannel(channel)
                }
            }
        } finally {
            close()
        }
    }

    private suspend fun open() {
        closing?.cancelAndJoin()
        if (realtime.status.value == Realtime.Status.CONNECTED) return
        if (!requested) {
            requested = true
            scope.launch { realtime.connect() } // goes on when nobody waits for it any more
        }
        realtime.status.first { it == Realtime.Status.CONNECTED }
        delay(LIBRARY_JOINS)
    }

    /** Nobody listens any more. After a short pause the connection is still there. */
    private fun close() {
        closing = scope.launch {
            delay(KEPT)
            realtime.status.first { it == Realtime.Status.CONNECTED }
            realtime.disconnect()
            requested = false
        }
    }

    /**
     * The server closes the channel when the token it was joined with has ended, and may refuse a join or leave it without
     * an answer when it is busy. The library gives up then, or after a few attempts.
     */
    private suspend fun RealtimeChannel.stayJoined() =
        combine(realtime.status, status) { connection, channel ->
            connection == Realtime.Status.CONNECTED && channel != RealtimeChannel.Status.SUBSCRIBED
        }.distinctUntilChanged().collectLatest { missing ->
            while (missing) {
                delay(UNANSWERED)
                subscribe()
            }
        }

    private companion object {
        /** How long the library may take to join the channels it knows on a new connection. */
        val LIBRARY_JOINS = 1.seconds
        val KEPT = 30.seconds
        val UNANSWERED = 30.seconds
    }
}
