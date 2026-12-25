package com.xirfadnet.app.ui.tenders

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.Txt
import com.xirfadnet.app.core.load.Loaded
import com.xirfadnet.app.core.load.Topic
import com.xirfadnet.app.core.load.WHILE_SHOWN
import com.xirfadnet.app.core.load.finish
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.result.onSuccess
import com.xirfadnet.app.core.result.orNotFound
import com.xirfadnet.app.core.ui.Toasts
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.data.auth.user
import com.xirfadnet.app.data.model.ManagedBid
import com.xirfadnet.app.data.model.ManagedTender
import com.xirfadnet.app.data.model.SavedTender
import com.xirfadnet.app.data.model.TenderStatus
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.data.tenders.SavedTendersStore
import com.xirfadnet.app.data.tenders.TenderRepository
import com.xirfadnet.app.ui.PageTools
import com.xirfadnet.app.ui.navigation.TenderManageRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import kotlin.time.Duration.Companion.minutes

enum class QuoteSort { Newest, Cheapest }

/** TenderManage.tsx sort: newest first, or the cheapest quote first. */
fun sortQuotes(bids: List<ManagedBid>, sort: QuoteSort): List<ManagedBid> = when (sort) {
    QuoteSort.Newest -> bids.sortedByDescending { it.createdAt }
    QuoteSort.Cheapest -> bids.sortedBy { it.amount }
}

@StringRes
fun statusLabel(status: TenderStatus): Int = when (status) {
    TenderStatus.Open -> R.string.tenderStatus_open
    TenderStatus.Awarded -> R.string.tenderStatus_awarded
    TenderStatus.Closed -> R.string.tenderStatus_closed
}

/** A tender for whoever has posted it: anyone with the private link can manage it, no account is needed (TenderManage.tsx). */
@HiltViewModel
class TenderManageViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val tools: PageTools,
    private val repository: TenderRepository,
    private val links: SavedTendersStore,
) : ViewModel() {
    private val token: String = handle.toRoute<TenderManageRoute>().token
    val reference: StateFlow<ReferenceData> = tools.reference.data.stateIn(viewModelScope, WHILE_SHOWN, ReferenceData())
    val messages = Toasts(tools.notices.messages)
    private val _deleting = MutableStateFlow(false)
    val deleting: StateFlow<Boolean> = _deleting.asStateFlow()
    private val _deleted = MutableStateFlow(false)
    val deleted: StateFlow<Boolean> = _deleted.asStateFlow()

    /** Whether the link is already kept on this phone. */
    private var linkKept = false

    /** The quotes come with phone numbers: without an account, nobody else could be kept from a copy of them. */
    private val copy = tools.auth.state.value.user?.let { tools.cache.of(it.userId).managedTender(token) }
    private val page = tools.loaders.one(viewModelScope, Topic.Tenders, saved = copy) {
        repository.byToken(token).onSuccess { remember(it) }.orNotFound()
    }

    /** While the page is shown, new quotes are asked for from time to time. */
    private val newQuotes: Flow<Nothing> = flow {
        while (true) {
            delay(ASK_EVERY)
            page.refresh()
        }
    }
    val tender: StateFlow<Loaded<ManagedTender>> = merge(page.state, newQuotes).stateIn(viewModelScope, WHILE_SHOWN, Loaded())

    /** The link is kept on this phone once it has led somewhere, and forgotten when there is nothing behind it any more. */
    private suspend fun remember(found: ManagedTender?) {
        if (found == null) return links.forget(token)
        if (linkKept || _deleted.value) return
        linkKept = true
        links.save(found.tender.run { SavedTender(id, token, title, createdAt) })
    }

    fun refresh() = page.refresh()

    fun setStatus(status: TenderStatus) = finish {
        val result = page.change({ it.copy(tender = it.tender.copy(status = status)) }) { repository.setStatus(token, status) }
        result.onSuccess { tools.changes.announce(Topic.Tenders) }
        messages.show(result, Txt.tenders_statusChanged(UiText.Res(statusLabel(status))))
    }

    fun delete() {
        if (_deleting.value || _deleted.value) return
        _deleting.value = true
        finish {
            val result = repository.delete(token)
            if (result is AppResult.Success) {
                _deleted.value = true
                links.forget(token)
                tools.changes.announce(Topic.Tenders)
            } else {
                refresh() // perhaps it was deleted all the same, and only the answer was lost
            }
            messages.show(result, R.string.tenders_deleted)
            _deleting.value = false
        }
    }

    private companion object {
        val ASK_EVERY = 1.minutes
    }
}
