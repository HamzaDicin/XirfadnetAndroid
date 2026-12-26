package com.xirfadnet.app.testing

import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.result.ErrorMapper
import com.xirfadnet.app.data.auth.AuthRepository
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.auth.EmployerSignup
import com.xirfadnet.app.data.auth.SignupOutcome
import com.xirfadnet.app.data.model.Profile
import com.xirfadnet.app.data.model.Role
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlin.time.Duration

/** In-memory [AuthRepository] that records calls and answers with preset results. */
class FakeAuthRepository : AuthRepository {
    override val state = MutableStateFlow<AuthState>(AuthState.SignedOut)

    var signInResult: AppResult<Unit> = AppResult.Success(Unit)
    var workerResult: AppResult<Unit> = AppResult.Success(Unit)
    var employerResult: AppResult<SignupOutcome> = AppResult.Success(SignupOutcome.SignedIn)
    var resetResult: AppResult<Unit> = AppResult.Success(Unit)
    var updateResult: AppResult<Unit> = AppResult.Success(Unit)
    var recoveryResult: AppResult<Boolean> = AppResult.Success(true)
    var recoveryDelay = Duration.ZERO

    val signIns = mutableListOf<Pair<String, String>>()
    val workerSignups = mutableListOf<List<Any>>()
    val employerSignups = mutableListOf<EmployerSignup>()
    val resets = mutableListOf<String>()
    val passwords = mutableListOf<String>()
    val fragments = mutableListOf<String>()
    val languages = mutableListOf<AppLanguage>()

    /** How often the profile was looked at again. */
    var refreshes = 0

    /** Somebody is signed in. */
    fun user(id: String = "u1", role: Role = Role.Worker, admin: Boolean = false) {
        val profile = Profile(id, role, "Ali Hassan", phone = "77123456")
        state.value = AuthState.SignedIn(id, "77 12 34 56", isPhoneAccount = true, profile = profile, isAdmin = admin)
    }

    override suspend fun signIn(login: String, password: String): AppResult<Unit> {
        signIns += login to password
        return signInResult
    }

    override suspend fun signUpWorker(fullName: String, phone: String, password: String, language: AppLanguage): AppResult<Unit> {
        workerSignups += listOf(fullName, phone, password, language)
        return workerResult
    }

    override suspend fun signUpEmployer(input: EmployerSignup): AppResult<SignupOutcome> {
        employerSignups += input
        return employerResult
    }

    override suspend fun sendPasswordReset(email: String): AppResult<Unit> {
        resets += email
        return resetResult
    }

    override suspend fun updatePassword(password: String): AppResult<Unit> {
        passwords += password
        return updateResult
    }

    override suspend fun importRecoveryFragment(fragment: String): AppResult<Boolean> {
        fragments += fragment
        delay(recoveryDelay)
        return recoveryResult
    }

    override suspend fun keepCurrent() {
        refreshes++
    }

    override suspend fun profileChanged(change: (Profile) -> Profile) =
        state.update { if (it is AuthState.SignedIn) it.copy(profile = it.profile?.let(change)) else it }

    override suspend fun saveLanguage(language: AppLanguage) {
        languages += language
    }

    override suspend fun signOut() {
        state.value = AuthState.SignedOut
    }

    companion object {
        fun failure(serverMessage: String) = AppResult.Failure(ErrorMapper.error(serverMessage))
    }
}
