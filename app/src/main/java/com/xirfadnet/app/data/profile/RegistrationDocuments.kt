package com.xirfadnet.app.data.profile

import android.net.Uri
import com.xirfadnet.app.core.load.Changes
import com.xirfadnet.app.core.load.Topic
import com.xirfadnet.app.core.result.onFailure
import com.xirfadnet.app.core.result.onSuccess
import com.xirfadnet.app.core.ui.Notices
import com.xirfadnet.app.data.auth.AuthRepository
import com.xirfadnet.app.data.auth.user
import com.xirfadnet.app.data.model.DocKind
import com.xirfadnet.app.data.supabase.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.seconds

/**
 * The registration document of a new company (Signup.tsx). It is sent while the user already goes on in the app: on a
 * slow connection it can take minutes. A failure does not block the account: the user is told, and can send the
 * document again on the Verification page.
 */
@Singleton
class RegistrationDocuments @Inject constructor(
    private val auth: AuthRepository,
    private val documents: VerificationRepository,
    private val changes: Changes,
    private val notices: Notices,
    @param:ApplicationScope private val scope: CoroutineScope,
) {
    fun send(file: Uri) {
        scope.launch {
            val user = withTimeoutOrNull(LOGIN_WAIT) { auth.state.mapNotNull { it.user }.first() } ?: return@launch
            documents.submit(user.userId, DocKind.CompanyRegistration, file)
                .onSuccess { changes.announce(Topic.Documents) }
                .onFailure { notices.messages.refused(it.message) }
        }
    }

    private companion object {
        val LOGIN_WAIT = 10.seconds
    }
}
