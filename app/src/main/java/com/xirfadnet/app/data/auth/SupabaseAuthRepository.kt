package com.xirfadnet.app.data.auth

import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.core.phone.PhoneAccount
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.result.ErrorMapper
import com.xirfadnet.app.core.result.runCatchingApp
import com.xirfadnet.app.data.model.EmployerType
import com.xirfadnet.app.data.model.Profile
import com.xirfadnet.app.data.supabase.ApplicationScope
import com.xirfadnet.app.data.supabase.PhoneAccountException
import com.xirfadnet.app.data.supabase.SupabaseConfig
import com.xirfadnet.app.data.supabase.toAppError
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.net.URLDecoder
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException

/** Profile and admin look-ups fall back to "unknown" on failure on purpose (swallowed exceptions). */
@Suppress("SwallowedException")
@Singleton
class SupabaseAuthRepository @Inject constructor(
    private val supabase: SupabaseClient,
    private val config: SupabaseConfig,
    private val phoneAccounts: PhoneAccountApi,
    @param:ApplicationScope private val scope: CoroutineScope,
) : AuthRepository {
    private val _state = MutableStateFlow<AuthState>(AuthState.Loading)
    override val state: StateFlow<AuthState> = _state.asStateFlow()

    init {
        if (!config.isConfigured) {
            _state.value = AuthState.SignedOut
        } else {
            scope.launch {
                supabase.auth.sessionStatus.collect { status -> onStatus(status) }
            }
        }
    }

    private suspend fun onStatus(status: SessionStatus) {
        when (status) {
            is SessionStatus.Authenticated -> {
                val user = status.session.user ?: supabase.auth.currentUserOrNull()
                val id = user?.id ?: return
                val current = _state.value
                if (current is AuthState.SignedIn && current.userId == id && current.profile != null) return
                load(id, user.email)
            }
            is SessionStatus.NotAuthenticated -> _state.value = AuthState.SignedOut
            is SessionStatus.RefreshFailure -> Unit // keep the cached session; the next refresh retries
            SessionStatus.Initializing -> _state.value = AuthState.Loading
        }
    }

    private suspend fun load(userId: String, email: String?) {
        val profile = fetchProfile(userId)
        val isAdmin = fetchIsAdmin()
        _state.value = AuthState.SignedIn(
            userId = userId,
            login = PhoneAccount.displayLogin(email).orEmpty(),
            isPhoneAccount = PhoneAccount.isPhoneAccountEmail(email),
            profile = profile,
            isAdmin = isAdmin,
        )
    }

    private suspend fun fetchProfile(userId: String): Profile? = try {
        supabase.from("profiles").select { filter { eq("id", userId) } }.decodeSingleOrNull<Profile>()
    } catch (e: CancellationException) {
        throw e
    } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
        null
    }

    /** Admin rights come only from the database's is_admin(); the app never grants or changes them. */
    private suspend fun fetchIsAdmin(): Boolean = try {
        supabase.postgrest.rpc("is_admin").decodeAs<Boolean>()
    } catch (e: CancellationException) {
        throw e
    } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
        false
    }

    override suspend fun signIn(login: String, password: String): AppResult<Unit> = runCatchingApp(Throwable::toAppError) {
        val trimmed = login.trim()
        val email = if (PhoneAccount.looksLikePhone(trimmed)) PhoneAccount.loginEmail(PhoneAccount.normalize(trimmed)!!) else trimmed
        supabase.auth.signInWith(Email) {
            this.email = email
            this.password = password
        }
        refreshProfile()
    }

    override suspend fun signUpWorker(
        fullName: String,
        phone: String,
        password: String,
        language: AppLanguage,
    ): AppResult<Unit> = runCatchingApp(Throwable::toAppError) {
        val digits = PhoneAccount.normalize(phone) ?: throw PhoneAccountException("invalid_phone")
        phoneAccounts.signUp(phone = phone.trim(), password = password, fullName = fullName.trim(), lang = language.code)
        supabase.auth.signInWith(Email) {
            email = PhoneAccount.loginEmail(digits)
            this.password = password
        }
        refreshProfile()
    }

    override suspend fun signUpEmployer(input: EmployerSignup): AppResult<SignupOutcome> {
        val result = runCatchingApp(Throwable::toAppError) {
            supabase.auth.signUpWith(Email, redirectUrl = "${config.siteUrl}/login") {
                email = input.email.trim()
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
        }
        return when (result) {
            is AppResult.Failure -> result
            is AppResult.Success -> {
                val user = result.value
                // Supabase answers with a user without identities when the e-mail is already registered
                if (user != null && user.identities?.isEmpty() == true) {
                    AppResult.Failure(ErrorMapper.error("already registered"))
                } else if (supabase.auth.currentSessionOrNull() != null) {
                    refreshProfile()
                    AppResult.Success(SignupOutcome.SignedIn)
                } else {
                    AppResult.Success(SignupOutcome.CheckEmail(input.email.trim()))
                }
            }
        }
    }

    override suspend fun sendPasswordReset(email: String): AppResult<Unit> = runCatchingApp(Throwable::toAppError) {
        supabase.auth.resetPasswordForEmail(email.trim(), redirectUrl = "${config.siteUrl}/reset-password")
    }

    override suspend fun updatePassword(password: String): AppResult<Unit> = runCatchingApp<Unit>(Throwable::toAppError) {
        supabase.auth.updateUser { this.password = password }
    }

    override suspend fun importRecoveryFragment(fragment: String): Boolean {
        val params = fragment.removePrefix("#").split('&').mapNotNull { part ->
            part.split('=', limit = 2).takeIf { it.size == 2 }?.let { URLDecoder.decode(it[0], "UTF-8") to URLDecoder.decode(it[1], "UTF-8") }
        }.toMap()
        val access = params["access_token"]
        val refresh = params["refresh_token"]
        if (access.isNullOrEmpty() || refresh.isNullOrEmpty()) return false
        return try {
            supabase.auth.importAuthToken(access, refresh, retrieveUser = true, autoRefresh = true)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            false
        }
    }

    override suspend fun refreshProfile() {
        val user = supabase.auth.currentUserOrNull() ?: return
        load(user.id, user.email)
    }

    /** Same as the website: the language goes to profiles.preferred_language and to the auth metadata. */
    override suspend fun saveLanguage(language: AppLanguage) {
        val signedIn = _state.value as? AuthState.SignedIn ?: return
        val profile = signedIn.profile ?: return
        if (profile.preferredLanguage == language.code) return
        runCatchingApp(Throwable::toAppError) {
            supabase.from("profiles").update({ set("preferred_language", language.code) }) {
                filter { eq("id", profile.id) }
            }
            supabase.auth.updateUser { data = buildJsonObject { put("lang", language.code) } }
            _state.value = signedIn.copy(profile = profile.copy(preferredLanguage = language.code))
        }
    }

    override suspend fun signOut() {
        runCatchingApp(Throwable::toAppError) { supabase.auth.signOut() }
        _state.value = AuthState.SignedOut
    }
}
