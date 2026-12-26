package com.xirfadnet.app.ui.admin

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.xirfadnet.app.R
import com.xirfadnet.app.core.load.Pages
import com.xirfadnet.app.core.load.Topic
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.result.onFailure
import com.xirfadnet.app.core.result.onSuccess
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.core.ui.kept
import com.xirfadnet.app.data.admin.AdminRepository
import com.xirfadnet.app.data.model.AdminDocument
import com.xirfadnet.app.data.model.DocStatus
import com.xirfadnet.app.ui.PageTools
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import javax.inject.Inject

/** Rejection reason rules of the website: 3 to 300 characters. */
object RejectRules {
    const val MIN = 3
    const val MAX = 300

    fun valid(reason: String): Boolean = reason.trim().length in MIN..MAX
}

/** A document, and why it is rejected. */
@Serializable
data class Rejection(val document: AdminDocument, val reason: String = "")

/** A document that is being looked at. */
data class ShownDocument(val document: AdminDocument, val content: Preview = Preview.Loading)

/** Identity papers and certificates that wait for a decision (VerificationQueue.tsx). */
@HiltViewModel
class AdminVerificationViewModel @Inject constructor(
    handle: SavedStateHandle,
    tools: PageTools,
    private val repository: AdminRepository,
    private val reader: DocumentReader,
) : AdminViewModel(tools) {
    private val list = rows(
        chosen = handle.kept("tab", DocStatus.Pending),
        topic = Topic.Documents,
        id = AdminDocument::id,
        saved = copies::allDocuments,
        belongs = { status, document -> document.status == status },
        fetch = repository::documents,
    )
    val documents: StateFlow<Pages<AdminDocument>> = list.state
    val tab: StateFlow<DocStatus> = list.filter
    val rejecting = SheetForm(this, handle, "rejected", Rejection.serializer())

    private val _preview = MutableStateFlow<ShownDocument?>(null)
    val preview: StateFlow<ShownDocument?> = _preview.asStateFlow()
    private var download: Job? = null

    /** The one that was looked at last: it need not be downloaded a second time. */
    private var last: ShownDocument? = null

    private val _link = MutableStateFlow<String?>(null)

    /** Where another app can open the document, for two minutes. */
    val link: StateFlow<String?> = _link.asStateFlow()

    fun refresh() = list.refresh()

    fun more() = list.more()

    fun select(tab: DocStatus) = list.choose { tab }

    fun approve(document: AdminDocument) = once(document.id) {
        list.change(document, { it.copy(status = DocStatus.Approved, rejectionReason = null) }) { repository.decide(document.id, true, null) }
            .tell(UiText.Res(R.string.admin_verification_approvedToast), Topic.Documents, Topic.Users, Topic.Profile)
    }

    fun reject(document: AdminDocument) = rejecting.open(Rejection(document))

    fun sendRejection() {
        val reason = rejecting.state.value.form?.reason?.trim() ?: return
        if (!RejectRules.valid(reason)) return
        rejecting.send { (document) ->
            list.change(document, { it.copy(status = DocStatus.Rejected, rejectionReason = reason) }) { repository.decide(document.id, false, reason) }
                .told(UiText.Res(R.string.admin_verification_rejectedToast), Topic.Documents, Topic.Users, Topic.Profile)
        }
    }

    fun view(document: AdminDocument) {
        download?.cancel()
        val before = last?.takeIf { it.document.filePath == document.filePath }
        _preview.value = before ?: ShownDocument(document)
        if (before != null) return
        download = viewModelScope.launch {
            val shown = ShownDocument(
                document,
                when (val file = ask { repository.download(document.filePath) }) {
                    is AppResult.Success -> reader.read(file.value, document.isPdf)
                    is AppResult.Failure -> Preview.Failed(file.error)
                },
            )
            if (shown.content !is Preview.Failed) last = shown
            _preview.value = shown
        }
    }

    fun closePreview() {
        download?.cancel()
        _preview.value = null
    }

    fun openElsewhere(document: AdminDocument) = once(LINK) {
        repository.signedUrl(document.filePath).onSuccess { _link.value = it }.onFailure { messages.refused(it.message) }
    }

    fun linkOpened() {
        _link.value = null
    }

    companion object {
        /** Busy while the link for another app is asked for. */
        const val LINK = "link"
    }
}
