package com.xirfadnet.app.testing

import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.result.ErrorMapper
import com.xirfadnet.app.data.auth.AuthRepository
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.auth.EmployerSignup
import com.xirfadnet.app.data.auth.SignupOutcome
import kotlinx.coroutines.flow.MutableStateFlow

/** In-memory [AuthRepository] that records calls and answers with preset results. */
class FakeAuthRepository : AuthRepository {
    override val state = MutableStateFlow<AuthState>(AuthState.SignedOut)

    var signInResult: AppResult<Unit> = AppResult.Success(Unit)
    var workerResult: AppResult<Unit> = AppResult.Success(Unit)
    var employerResult: AppResult<SignupOutcome> = AppResult.Success(SignupOutcome.SignedIn)
    var resetResult: AppResult<Unit> = AppResult.Success(Unit)
    var updateResult: AppResult<Unit> = AppResult.Success(Unit)

    val signIns = mutableListOf<Pair<String, String>>()
    val workerSignups = mutableListOf<List<Any>>()
    val employerSignups = mutableListOf<EmployerSignup>()
    val resets = mutableListOf<String>()
    val passwords = mutableListOf<String>()
    val fragments = mutableListOf<String>()
    val languages = mutableListOf<AppLanguage>()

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

    override suspend fun importRecoveryFragment(fragment: String): Boolean {
        fragments += fragment
        return fragment.contains("access_token")
    }

    override suspend fun refreshProfile() = Unit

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
