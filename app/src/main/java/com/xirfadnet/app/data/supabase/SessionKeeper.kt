package com.xirfadnet.app.data.supabase

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.annotations.SupabaseInternal
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.status.SessionSource
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.auth.user.UserSession
import io.github.jan.supabase.exceptions.RestException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * Keeps the user signed in on a slow or missing connection.
 *
 * supabase-kt's own handling asks the server for a new access token before it says who is signed in, forgets the
 * session while the app is in the background, and meanwhile sends requests as an anonymous visitor, so pages come
 * back empty or "not allowed". Here the saved session counts at once, a token is renewed when it is about to end,
 * and a request waits for the new one (see [SessionRequests]).
 */
@Singleton
class SessionKeeper @Inject constructor(@ApplicationScope appScope: CoroutineScope) {
    private val scope = appScope + SupervisorJob(appScope.coroutineContext[Job])
    private val restored = CompletableDeferred<Unit>()
    private lateinit var auth: Auth
    private lateinit var publicKey: String

    private val lock = Any()
    private var renewal: Deferred<String?>? = null

    /** The token before the last renewal: requests prepared just before it still carry it. */
    @Volatile private var replaced: String? = null

    /** Restores the saved session of [client]; called once, when the client is created. */
    @OptIn(SupabaseInternal::class)
    internal fun attach(client: SupabaseClient) {
        auth = client.auth
        publicKey = client.supabaseKey
        scope.launch {
            val saved = auth.sessionManager.loadSessionOrNull()
            auth.setSessionStatus(
                if (saved == null) SessionStatus.NotAuthenticated() else SessionStatus.Authenticated(saved, SessionSource.Storage),
            )
            restored.complete(Unit)
        }
    }

    /** Waits until the saved session has been read (a few milliseconds after the start). */
    suspend fun awaitRestored() = restored.await()

    /** How many are running [keepFresh]: one while the app is on screen, none in the background. */
    private val keeping = MutableStateFlow(0)

    /** Renews the token ahead of time while the app is on screen, so requests rarely have to wait for it. */
    suspend fun keepFresh() {
        awaitRestored()
        keeping.update { it + 1 }
        try {
            auth.sessionStatus.collectLatest { status -> (status as? SessionStatus.Authenticated)?.let { renewInTime(it.session) } }
        } finally {
            keeping.update { it - 1 }
        }
    }

    private suspend fun renewInTime(session: UserSession) {
        delay(session.timeLeft() - minOf(RENEW_AHEAD, session.expiresIn.seconds * RENEW_SHARE))
        while (true) {
            try {
                renew(session)
                return
            } catch (e: CancellationException) {
                throw e
            } catch (@Suppress("TooGenericExceptionCaught", "SwallowedException") e: Exception) {
                delay(RETRY_DELAY) // no network yet
            }
        }
    }

    /** Waits until the token can be used; [keepFresh] renews it meanwhile. */
    suspend fun awaitFresh() {
        auth.sessionStatus.first { it is SessionStatus.Authenticated && it.session.timeLeft() > SPARE }
    }

    /**
     * Waits until the live connection can be of use. The library tries to open a lost one again every few seconds and
     * cannot be stopped: in the background, where nobody listens, it would go on until the app is closed.
     */
    internal suspend fun awaitLive() {
        keeping.first { it > 0 }
        awaitFresh()
    }

    /**
     * The token a request must carry when it was prepared with [sent]: a valid one of the signed-in user, waiting
     * for it when needed. A token that is not this session's own was chosen on purpose and stays.
     */
    internal suspend fun tokenFor(sent: String): String {
        awaitRestored()
        val session = auth.currentSessionOrNull()
        return when {
            sent != publicKey && sent != replaced && sent != session?.accessToken -> sent
            session == null -> publicKey
            session.timeLeft() > SPARE -> session.accessToken
            else -> renew(session) ?: publicKey
        }
    }

    /** After the server refused [used]: another token to try, or null when there is none. */
    internal suspend fun tokenAfterRefusal(used: String): String? {
        val session = auth.currentSessionOrNull() ?: return null
        return when (used) {
            session.accessToken -> renew(session)
            replaced -> session.accessToken
            else -> null
        }
    }

    /** One renewal at a time, shared by everyone waiting for it; it goes on when a waiting page is closed. */
    private suspend fun renew(old: UserSession): String? {
        val running = synchronized(lock) {
            renewal?.takeIf { it.isActive } ?: scope.async { fetchToken(old) }.also { renewal = it }
        }
        return running.await()
    }

    private suspend fun fetchToken(old: UserSession): String? {
        val session = auth.currentSessionOrNull()
        if (session == null || session.accessToken != old.accessToken) return session?.accessToken // signed out, or renewed meanwhile
        val fresh = try {
            auth.refreshSession(session.refreshToken)
        } catch (e: RestException) {
            if (e.statusCode !in SESSION_ENDED) throw IOException("The session could not be renewed (${e.statusCode})", e)
            if (stillSignedInWith(session)) auth.clearSession()
            return null
        }
        // Signed out (or in again) while waiting: that decision stands
        if (!stillSignedInWith(session)) return auth.currentAccessTokenOrNull()
        replaced = session.accessToken
        auth.importSession(fresh, autoRefresh = false, source = SessionSource.Refresh(session))
        return fresh.accessToken
    }

    private fun stillSignedInWith(session: UserSession) = auth.currentSessionOrNull()?.refreshToken == session.refreshToken

    private fun UserSession.timeLeft(): Duration = expiresAt - Clock.System.now()

    private companion object {
        /** A token must last at least this long for a request to leave with it. */
        val SPARE = 1.minutes
        val RENEW_AHEAD = 10.minutes

        /** Not earlier than for this last part of a token's life: where tokens are short-lived, a new one would be due at once. */
        const val RENEW_SHARE = 0.25
        val RETRY_DELAY = 15.seconds

        /** Answers that mean "sign in again"; anything else (busy, rate limit, …) is worth another try later. */
        val SESSION_ENDED = setOf(400, 401, 403)
    }
}
