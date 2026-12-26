package com.xirfadnet.app.data.auth

import com.xirfadnet.app.core.phone.PhoneAccount
import com.xirfadnet.app.core.result.getOrNull
import com.xirfadnet.app.core.result.runCatchingApp
import com.xirfadnet.app.data.db.UserCache
import com.xirfadnet.app.data.model.Profile
import com.xirfadnet.app.data.supabase.toAppError
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.auth.user.UserInfo
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * Who is signed in. The session counts as soon as it has been read from the phone, with the saved profile; the
 * server's answers follow, and a missing one is asked for again. Nothing but signing out closes the signed-in pages.
 */
internal class Account(
    private val supabase: SupabaseClient,
    private val saved: UserCache,
    private val scope: CoroutineScope,
    private val clock: TimeSource,
) {
    private val _state = MutableStateFlow<AuthState>(AuthState.Loading)
    val state: StateFlow<AuthState> = _state.asStateFlow()

    private val lock = Mutex()

    /** Counts the changes made on this phone: an answer that was asked for before one is out of date. */
    private val changes = AtomicInteger()
    private var loading: Job? = null

    /** When the server had answered everything about the user. */
    private class Answer(val userId: String, val at: TimeMark)

    @Volatile private var lastAnswer: Answer? = null

    /** Brings [state] in line with the session. Also called directly after signing in or out, to have the result at once. */
    suspend fun follow() = lock.withLock {
        when (val status = supabase.auth.sessionStatus.value) {
            is SessionStatus.Authenticated -> status.session.user?.let { open(it) } ?: close()
            is SessionStatus.NotAuthenticated -> close()
            is SessionStatus.RefreshFailure, SessionStatus.Initializing -> Unit // the user is still the same
        }
    }

    private suspend fun open(user: UserInfo) {
        val current = _state.value
        if (current is AuthState.SignedIn) {
            if (current.userId == user.id) return
            saved.clear()
        }
        _state.value = AuthState.SignedIn(
            userId = user.id,
            login = PhoneAccount.displayLogin(user.email).orEmpty(),
            isPhoneAccount = PhoneAccount.isPhoneAccountEmail(user.email),
            profile = saved.of(user.id).profile.read(),
            isAdmin = false,
            adminChecked = false,
        )
        loading?.cancel()
        loading = scope.launch {
            for (pause in RETRY_PAUSES) {
                if (load(user.id)) break
                delay(pause)
            }
        }
    }

    /** Nobody is signed in. */
    suspend fun close() {
        loading?.cancel()
        _state.value = AuthState.SignedOut
        saved.clear()
    }

    /**
     * Asks for the profile and the admin rights together. What the server answers is used, the rest stays as it was;
     * false when something could not be loaded. Admin rights come only from the database's is_admin().
     */
    private suspend fun load(userId: String): Boolean = coroutineScope {
        val before = changes.get()
        val profile = async {
            runCatchingApp(Throwable::toAppError) {
                supabase.from("profiles").select { filter { eq("id", userId) } }.decodeSingleOrNull<Profile>()
            }.getOrNull()?.also { if (changes.get() == before) keep(it) }
        }
        val admin = async {
            runCatchingApp(Throwable::toAppError) { supabase.postgrest.rpc("is_admin").decodeAs<Boolean>() }
                .getOrNull()?.also { answer -> updateUser(userId) { it.copy(isAdmin = answer, adminChecked = true) } }
        }
        listOf(profile.await(), admin.await()).none { it == null }.also { if (it) lastAnswer = Answer(userId, clock.markNow()) }
    }

    /**
     * Asks again when something is missing, or when the last answer is old: an admin may have changed the account
     * since, for example lifted a suspension. (The website does the same when its tab is shown again.)
     */
    suspend fun keepCurrent() {
        val userId = state.value.user?.userId ?: return
        val last = lastAnswer?.takeIf { it.userId == userId }
        if (last == null || last.at.elapsedNow() >= FRESH_FOR) load(userId)
    }

    /** The server has confirmed a [change] of the profile. */
    suspend fun changed(change: (Profile) -> Profile) {
        changes.incrementAndGet()
        state.value.user?.profile?.let { keep(change(it)) }
    }

    private suspend fun keep(profile: Profile) {
        updateUser(profile.id) { it.copy(profile = profile) }
        if (state.value.user?.userId == profile.id) saved.of(profile.id).profile.write(profile)
    }

    private fun updateUser(userId: String, change: (AuthState.SignedIn) -> AuthState.SignedIn) =
        _state.update { if (it is AuthState.SignedIn && it.userId == userId) change(it) else it }

    private companion object {
        val RETRY_PAUSES = listOf(5, 10, 20, 40, 60, 120).map { it.seconds }
        val FRESH_FOR = 30.seconds
    }
}
