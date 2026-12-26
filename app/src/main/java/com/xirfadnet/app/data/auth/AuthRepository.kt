package com.xirfadnet.app.data.auth

import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.data.model.EmployerType
import com.xirfadnet.app.data.model.Profile
import com.xirfadnet.app.data.model.Role
import kotlinx.coroutines.flow.StateFlow

sealed interface AuthState {
    data object Loading : AuthState
    data object SignedOut : AuthState

    /**
     * [login] is what the user signs in with: the phone number for worker accounts (the
     * internal login address is never exposed) or the e-mail. [profile] is null until it has been loaded once.
     * [isAdmin] comes from is_admin(); [adminChecked] is false until that has been answered.
     */
    data class SignedIn(
        val userId: String,
        val login: String,
        val isPhoneAccount: Boolean,
        val profile: Profile?,
        val isAdmin: Boolean,
        val adminChecked: Boolean = true,
    ) : AuthState
}

/** Whoever is logged in, or null. */
val AuthState.user: AuthState.SignedIn? get() = this as? AuthState.SignedIn

/** Null also as long as the profile has not been loaded. */
val AuthState.role: Role? get() = user?.profile?.role

data class EmployerSignup(
    val fullName: String,
    val phone: String,
    val email: String,
    val password: String,
    val employerType: EmployerType,
    val companyName: String?,
    val language: AppLanguage,
)

sealed interface SignupOutcome {
    data object SignedIn : SignupOutcome
    data class CheckEmail(val email: String) : SignupOutcome
}

interface AuthRepository {
    val state: StateFlow<AuthState>

    /** [login] is a phone number (workers) or an e-mail address (employers, admins). */
    suspend fun signIn(login: String, password: String): AppResult<Unit>
    suspend fun signUpWorker(fullName: String, phone: String, password: String, language: AppLanguage): AppResult<Unit>
    suspend fun signUpEmployer(input: EmployerSignup): AppResult<SignupOutcome>
    suspend fun sendPasswordReset(email: String): AppResult<Unit>
    suspend fun updatePassword(password: String): AppResult<Unit>

    /**
     * Signs in from the fragment of a password-recovery link: true when it held a valid session, false when the
     * link is not valid (any more). A failure (no network…) says nothing about the link: it can be tried again.
     */
    suspend fun importRecoveryFragment(fragment: String): AppResult<Boolean>

    /** Loads the profile and the admin rights again when they are old or missing; what cannot be loaded stays as it was. */
    suspend fun keepCurrent()

    /** The server has confirmed a [change] of the profile: it shows everywhere at once, without asking for it again. */
    suspend fun profileChanged(change: (Profile) -> Profile)
    suspend fun saveLanguage(language: AppLanguage)

    /** Signs out at once, also without a network. */
    suspend fun signOut()
}
