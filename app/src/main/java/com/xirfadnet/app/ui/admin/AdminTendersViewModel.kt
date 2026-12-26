package com.xirfadnet.app.ui.admin

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.core.i18n.Txt
import com.xirfadnet.app.core.load.Pages
import com.xirfadnet.app.core.load.Topic
import com.xirfadnet.app.core.result.map
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.core.ui.kept
import com.xirfadnet.app.data.admin.AdminRepository
import com.xirfadnet.app.data.admin.everything
import com.xirfadnet.app.data.model.AdminTender
import com.xirfadnet.app.data.model.TenderStatus
import com.xirfadnet.app.data.model.TenderTab
import com.xirfadnet.app.ui.PageTools
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import javax.inject.Inject

private fun TenderTab.fits(tender: AdminTender) = when (this) {
    TenderTab.Pending -> !tender.isApproved
    TenderTab.Approved -> tender.isApproved
    TenderTab.All -> true
}

/** All calls for tenders (AdminTenders.tsx). */
@HiltViewModel
class AdminTendersViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val tools: PageTools,
    private val repository: AdminRepository,
) : AdminViewModel(tools) {
    private val list = rows(
        chosen = handle.kept("tab", TenderTab.Pending),
        topic = Topic.Tenders,
        id = AdminTender::id,
        saved = copies::allTenders,
        belongs = TenderTab::fits,
        fetch = repository::tenders,
    )
    val tenders: StateFlow<Pages<AdminTender>> = list.state
    val tab: StateFlow<TenderTab> = list.filter
    val csv = CsvExport(viewModelScope, messages::refused)

    fun refresh() = list.refresh()

    fun more() = list.more()

    fun select(tab: TenderTab) = list.choose { tab }

    fun setApproved(tender: AdminTender, approved: Boolean) = once(tender.id) {
        list.change(tender, { it.copy(isApproved = approved) }) { repository.updateTender(tender.id, buildJsonObject { put("is_approved", approved) }) }
            .tell(UiText.Res(if (approved) R.string.admin_tenders_approvedToast else R.string.admin_jobs_unapprovedToast), Topic.Tenders)
    }

    fun close(tender: AdminTender) = once(tender.id) {
        list.change(tender, { it.copy(status = TenderStatus.Closed) }) { repository.updateTender(tender.id, buildJsonObject { put("status", "closed") }) }
            .tell(Txt.tenders_statusChanged(UiText.Res(R.string.tenderStatus_closed)), Topic.Tenders)
    }

    fun delete(tender: AdminTender) = once(tender.id) {
        list.remove(tender) { repository.deleteTender(tender.id) }.tell(UiText.Res(R.string.tenders_deleted), Topic.Tenders)
    }

    fun export(lang: AppLanguage) = csv.start {
        val tab = list.filter.value
        val names = tools.reference.data.first()
        ask { everything(AdminTender::id) { offset, limit -> repository.tenders(tab, offset, limit) }.map { tendersCsv(it, names, lang) } }
    }
}
