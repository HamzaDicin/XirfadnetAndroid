package com.xirfadnet.app.ui.verification

import android.net.Uri
import androidx.core.net.toUri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.xirfadnet.app.R
import com.xirfadnet.app.core.load.Loaded
import com.xirfadnet.app.core.load.Topic
import com.xirfadnet.app.core.load.WHILE_SHOWN
import com.xirfadnet.app.core.load.finish
import com.xirfadnet.app.core.result.onFailure
import com.xirfadnet.app.core.result.onSuccess
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.core.ui.kept
import com.xirfadnet.app.data.auth.role
import com.xirfadnet.app.data.model.DocKind
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.data.model.VerificationDocument
import com.xirfadnet.app.data.profile.ProfileRepository
import com.xirfadnet.app.data.profile.VerificationRepository
import com.xirfadnet.app.data.storage.UploadRepository
import com.xirfadnet.app.ui.PageTools
import com.xirfadnet.app.ui.account.AccountViewModel
import com.xirfadnet.app.ui.theme.note
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import javax.inject.Inject

/** What is about to be sent: the address and name of the [file] on the phone, and what the user says about it. */
@Serializable
data class DocumentForm(val kind: DocKind, val file: String? = null, val name: String? = null, val note: String = "")

/** Users send documents that show who they are, and see what became of them (Verification.tsx). */
@HiltViewModel
class VerificationViewModel @Inject constructor(
    handle: SavedStateHandle,
    tools: PageTools,
    private val repository: VerificationRepository,
    profiles: ProfileRepository,
    private val uploads: UploadRepository,
) : AccountViewModel(tools) {
    private val isWorker = tools.auth.state.value.role == Role.Worker

    /** What a user of this role can send. */
    val kinds: List<DocKind> = if (isWorker) listOf(DocKind.Id, DocKind.Certificate) else listOf(DocKind.CompanyRegistration, DocKind.Id)

    private val _form = handle.kept("form", DocumentForm(kinds.first()))
    val form: StateFlow<DocumentForm> = _form.asStateFlow()
    private val _sending = MutableStateFlow(false)
    val sending: StateFlow<Boolean> = _sending.asStateFlow()

    private val sent = load(Topic.Documents, saved = copies.documents) { repository.mine(userId) }

    /** The documents that were sent, the newest first. */
    val documents: StateFlow<Loaded<List<VerificationDocument>>> = sent.state

    /** Whether the user has the badge. */
    val verified: StateFlow<Boolean> = badge(profiles).stateIn(viewModelScope, WHILE_SHOWN, false)

    private fun badge(profiles: ProfileRepository): Flow<Boolean> =
        if (isWorker) {
            load(Topic.Profile, saved = copies.workerProfile) { profiles.worker(userId) }.state.map { it.value?.profile?.isVerified == true }
        } else {
            load(Topic.Profile, saved = copies.employerProfile) { profiles.employer(userId) }.state.map { it.value?.isVerified == true }
        }

    fun refresh() = sent.refresh()

    fun choose(kind: DocKind) = _form.update { it.copy(kind = kind) }
    fun choose(file: Uri?) = _form.update { it.copy(file = file?.toString(), name = file?.let(uploads::displayName)) }
    fun note(text: String) = _form.update { it.copy(note = text.take(NOTE_MAX)) }

    fun submit() {
        val document = _form.value
        val file = document.file ?: return
        if (_sending.value) return
        _sending.value = true
        finish {
            val result = repository.submit(userId, document.kind, file.toUri(), document.note).onSuccess { row ->
                _form.update { it.without(document) }
                sent.update { rows -> listOf(row) + rows.filterNot { it.id == row.id } }
            }
            _sending.value = false
            result.tell(UiText.Res(R.string.verification_submitted), Topic.Documents)
        }
    }

    /** The form after a document was [sent]: what was changed meanwhile is for the next one. */
    private fun DocumentForm.without(sent: DocumentForm) = DocumentForm(
        kind,
        file.takeIf { it != sent.file },
        name.takeIf { file != sent.file },
        note.takeIf { it != sent.note }.orEmpty(),
    )

    fun delete(document: VerificationDocument) {
        finish {
            sent.change({ rows -> rows.filterNot { it.id == document.id } }) { repository.delete(document) }
                .onFailure {
                    messages.refused(it.message)
                    sent.refresh() // somebody may have decided on it
                }
                .announce(Topic.Documents)
        }
    }

    companion object {
        const val NOTE_MAX = 200
    }
}
