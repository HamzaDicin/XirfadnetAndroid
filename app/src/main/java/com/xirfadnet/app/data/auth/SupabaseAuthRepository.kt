package com.xirfadnet.app.data.auth

import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.core.load.PhoneClock
import com.xirfadnet.app.core.phone.PhoneAccount
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.result.ErrorKind
import com.xirfadnet.app.core.result.ErrorMapper
import com.xirfadnet.app.core.result.getOrNull
import com.xirfadnet.app.core.result.runCatchingApp
import com.xirfadnet.app.core.result.toError
import com.xirfadnet.app.data.db.UserCache
import com.xirfadnet.app.data.model.EmployerType
import com.xirfadnet.app.data.model.Profile
import com.xirfadnet.app.data.supabase.ApplicationScope
import com.xirfadnet.app.data.supabase.SupabaseConfig
import com.xirfadnet.app.data.supabase.toAppError
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.status.SessionSource
import io.github.jan.supabase.auth.user.UserSession
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.postgrest.from
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.net.URLDecoder
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.TimeSource

/** Signing in, up and out with Supabase; [Account] knows who is signed in. */
@Singleton
class SupabaseAuthRepository internal constructor(
    private val supabase: SupabaseClient,
    private val config: SupabaseConfig,
    private val phoneAccounts: PhoneAccountApi,
    saved: UserCache,
    private val scope: CoroutineScope,
    clock: TimeSource,
) : AuthRepository {
    @Inject constructor(
        supabase: SupabaseClient,
        config: SupabaseConfig,
        phoneAccounts: PhoneAccountApi,
        saved: UserCache,
        @ApplicationScope scope: CoroutineScope,
    ) : this(supabase, config, phoneAccounts, saved, scope, PhoneClock)

    private val account = Account(supabase, saved, scope, clock)
    override val state: StateFlow<AuthState> = account.state

    init {
        scope.launch { if (config.isConfigured) supabase.auth.sessionStatus.collect { account.follow() } else account.close() }
    }

    override suspend fun signIn(login: String, password: String): AppResult<Unit> {
        val phone = login.trim().takeIf(PhoneAccount::looksLikePhone)?.let(PhoneAccount::normalize)
        return openSession(if (phone != null) PhoneAccount.loginEmail(phone) else login.trim(), password)
    }

    private suspend fun openSession(address: String, password: String): AppResult<Unit> = runCatchingApp(Throwable::toAppError) {
        supabase.auth.signInWith(Email) {
            email = address
            this.password = password
        }
        account.follow()
    }

    override suspend fun signUpWorker(fullName: String, phone: String, password: String, language: AppLanguage): AppResult<Unit> {
        val digits = PhoneAccount.normalize(phone) ?: return AppResult.Failure(ErrorMapper.error("invalid_phone"))
        val created = runCatchingApp(Throwable::toAppError) {
            phoneAccounts.signUp(phone = phone.trim(), password = password, fullName = fullName.trim(), lang = language.code)
        }
        return if (created is AppResult.Failure && created.error.kind != ErrorKind.PhoneTaken) {
            created
        } else {
            // "Taken" may be this very sign-up, sent before on a bad connection: then the password fits
            val signedIn = openSession(PhoneAccount.loginEmail(digits), password)
            if (created is AppResult.Failure && signedIn.isRefused()) created else signedIn
        }
    }

    override suspend fun signUpEmployer(input: EmployerSignup): AppResult<SignupOutcome> {
        val address = input.email.trim()
        val created = runCatchingApp(Throwable::toAppError) {
            val user = supabase.auth.signUpWith(Email, redirectUrl = "${config.siteUrl}/login") {
                email = address
                password = input.password
                data = buildJsonObject {
                    put("role", "employer")
                    put("full_name", input.fullName.trim())
                    put("phone", input.phone.trim())
                    put("lang", input.language.code)
                    put("employer_type", if (input.employerType == EmployerType.Company) "company" else "individual")
                    if (input.employerType == EmployerType.Company) put("company_name", input.companyName?.trim().orEmpty())
                }
            }
            // Supabase answers with a user without identities when the e-mail is already registered
            user?.identities?.isEmpty() == true
        }
        val known = created.getOrNull() == true || (created is AppResult.Failure && created.error.kind in ACCOUNT_MAY_EXIST)
        return when {
            known -> signInInstead(address, input.password, refused = created as? AppResult.Failure ?: EMAIL_TAKEN)
            created is AppResult.Failure -> created
            supabase.auth.currentSessionOrNull() == null -> AppResult.Success(SignupOutcome.CheckEmail(address))
            else -> {
                account.follow()
                AppResult.Success(SignupOutcome.SignedIn)
            }
        }
    }

    /** As for the phone: the account may have been created by this very sign-up, whose answer was lost. Otherwise it was [refused]. */
    private suspend fun signInInstead(address: String, password: String, refused: AppResult.Failure): AppResult<SignupOutcome> =
        when (val r = openSession(address, password)) {
            is AppResult.Success -> AppResult.Success(SignupOutcome.SignedIn)
            is AppResult.Failure -> when {
                r.error.kind == ErrorKind.EmailNotConfirmed -> AppResult.Success(SignupOutcome.CheckEmail(address))
                r.isRefused() -> refused
                else -> r
            }
        }

    private fun AppResult<*>.isRefused() = this is AppResult.Failure && !error.kind.isTemporary

    override suspend fun sendPasswordReset(email: String): AppResult<Unit> = runCatchingApp(Throwable::toAppError) {
        supabase.auth.resetPasswordForEmail(email.trim(), redirectUrl = "${config.siteUrl}/reset-password")
    }

    override suspend fun updatePassword(password: String): AppResult<Unit> = runCatchingApp<Unit>(Throwable::toAppError) {
        supabase.auth.updateUser { this.password = password }
    }

    override suspend fun importRecoveryFragment(fragment: String): AppResult<Boolean> {
        val params = fragment.removePrefix("#").split('&').mapNotNull { part ->
            part.split('=', limit = 2).takeIf { it.size == 2 }?.let { URLDecoder.decode(it[0], "UTF-8") to URLDecoder.decode(it[1], "UTF-8") }
        }.toMap()
        val access = params["access_token"]
        val refresh = params["refresh_token"]
        if (access.isNullOrEmpty() || refresh.isNullOrEmpty()) return AppResult.Success(false)
        return runCatchingApp(Throwable::toAppError) {
            val user = try {
                supabase.auth.retrieveUser(access)
            } catch (e: RestException) {
                if (e.statusCode in LINK_REFUSED) null else throw e
            }
            if (user != null) {
                val session = UserSession(
                    accessToken = access,
                    refreshToken = refresh,
                    expiresIn = params["expires_in"]?.toLongOrNull() ?: DEFAULT_LIFE,
                    tokenType = "bearer",
                    user = user,
                )
                supabase.auth.importSession(session, autoRefresh = false, source = SessionSource.External)
                account.follow()
            }
            user != null
        }
    }

    override suspend fun keepCurrent() = account.keepCurrent()

    override suspend fun profileChanged(change: (Profile) -> Profile) = account.changed(change)

    /** Same as the website: the language goes to profiles.preferred_language and to the auth metadata. */
    override suspend fun saveLanguage(language: AppLanguage) {
        val profile = (state.value as? AuthState.SignedIn)?.profile ?: return
        if (profile.preferredLanguage == language.code) return
        runCatchingApp(Throwable::toAppError) {
            supabase.from("profiles").update({ set("preferred_language", language.code) }) {
                filter { eq("id", profile.id) }
            }
            account.changed { it.copy(preferredLanguage = language.code) }
            supabase.auth.updateUser { data = buildJsonObject { put("lang", language.code) } }
        }
    }

    override suspend fun signOut() {
        val token = supabase.auth.currentAccessTokenOrNull()
        supabase.auth.clearSession()
        account.follow()
        // The user is out at once, also without a network; the server hears of it when it can be reached
        if (token != null) scope.launch { runCatchingApp(Throwable::toAppError) { supabase.auth.admin.signOut(token) } }
    }

    private companion object {
        val EMAIL_TAKEN = AppResult.Failure(ErrorKind.EmailTaken.toError())

        /** A sign-up is refused like this when the e-mail has an account, or when a link was sent to it less than a minute ago. */
        val ACCOUNT_MAY_EXIST = setOf(ErrorKind.EmailTaken, ErrorKind.RateLimited)

        val LINK_REFUSED = setOf(400, 401, 403, 404, 422)

        /** Seconds a Supabase access token lasts when the link does not say. */
        const val DEFAULT_LIFE = 3600L
    }
}
