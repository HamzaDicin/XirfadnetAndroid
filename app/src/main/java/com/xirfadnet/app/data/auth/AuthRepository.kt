package com.xirfadnet.app.data.auth

import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.data.model.EmployerType
import com.xirfadnet.app.data.model.Profile
import kotlinx.coroutines.flow.StateFlow

sealed interface AuthState {
    data object Loading : AuthState
    data object SignedOut : AuthState

    /**
     * [login] is what the user signs in with: the phone number for worker accounts (the
     * internal login address is never exposed) or the e-mail. [isAdmin] comes from is_admin().
     */
    data class SignedIn(
        val userId: String,
        val login: String,
        val isPhoneAccount: Boolean,
        val profile: Profile?,
        val isAdmin: Boolean,
    ) : AuthState
}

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

    /** Signs in from the fragment of a password-recovery link; true when it held a valid session. */
    suspend fun importRecoveryFragment(fragment: String): Boolean
    suspend fun refreshProfile()
    suspend fun saveLanguage(language: AppLanguage)
    suspend fun signOut()
}
