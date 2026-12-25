package com.xirfadnet.app.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.core.ui.ShowToasts
import com.xirfadnet.app.data.model.AdminTender
import com.xirfadnet.app.data.model.TenderStatus
import com.xirfadnet.app.data.model.TenderTab
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.ui.components.BadgeRow
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.Ltr
import com.xirfadnet.app.ui.components.PageHeader
import com.xirfadnet.app.ui.components.PagedRows
import com.xirfadnet.app.ui.components.PickerOption
import com.xirfadnet.app.ui.components.Pill
import com.xirfadnet.app.ui.components.TenderStatusBadge
import com.xirfadnet.app.ui.components.TimeText
import com.xirfadnet.app.ui.components.Tone
import com.xirfadnet.app.ui.components.UserText
import com.xirfadnet.app.ui.components.budgetText
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.components.dotted
import com.xirfadnet.app.ui.components.gutter
import com.xirfadnet.app.ui.navigation.Navigator
import com.xirfadnet.app.ui.navigation.TenderDetailRoute
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.siteColors

/** All calls for tenders (AdminTenders.tsx). */
@Composable
fun AdminTendersScreen(nav: Navigator, viewModel: AdminTendersViewModel = hiltViewModel()) {
    val tenders by viewModel.tenders.collectAsStateWithLifecycle()
    val tab by viewModel.tab.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val ref by viewModel.reference.collectAsStateWithLifecycle()
    val lang = currentLanguage()
    ShowToasts(viewModel.messages, nav::say)
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    PagedRows(
        tenders, AdminTender::id, viewModel::refresh, viewModel::more,
        empty = { EmptyState(stringResource(R.string.tenders_empty), icon = Lucide.FileText) },
        ruled = false,
        padding = AdminPadding,
        header = {
            item("title") {
                PageHeader(stringResource(R.string.admin_nav_tenders), Modifier.gutter(), stringResource(R.string.admin_tenders_subtitle)) {
                    ExportButton(viewModel.csv, { viewModel.export(lang) }, icon = null)
                }
            }
            item("tabs") {
                val names = listOf(
                    PickerOption(TenderTab.Pending, stringResource(R.string.jobs_pendingApproval)),
                    PickerOption(TenderTab.Approved, stringResource(R.string.admin_jobs_approved)),
                    PickerOption(TenderTab.All, stringResource(R.string.common_all)),
                )
                ListTabs(names, tab, viewModel::select)
            }
        },
    ) { tender ->
        RowCard {
            TenderFacts(tender, ref)
            ButtonsRow(Modifier.padding(top = 12.dp)) {
                val free = tender.id !in busy
                if (tender.isApproved) {
                    SmallButton(stringResource(R.string.admin_jobs_unapprove), { viewModel.setApproved(tender, false) }, enabled = free)
                } else {
                    ApproveButton({ viewModel.setApproved(tender, true) }, free)
                }
                if (tender.status == TenderStatus.Open) {
                    SmallButton(stringResource(R.string.tenders_close), { viewModel.close(tender) }, Lucide.Lock, enabled = free)
                }
                if (tender.isApproved) RowIcon(Lucide.ExternalLink, stringResource(R.string.common_view), { nav.open(TenderDetailRoute(tender.id)) })
                RowIcon(Lucide.Trash, stringResource(R.string.common_delete), { deleting = tender.id }, siteColors.danger, free)
            }
        }
    }
    tenders.items.firstOrNull { it.id == deleting }?.let { tender ->
        ConfirmDelete(
            stringResource(R.string.tenders_deleteTitle), stringResource(R.string.tenders_deleteText),
            onDelete = { viewModel.delete(tender) }, onClose = { deleting = null },
        )
    }
}

@Composable
private fun TenderFacts(tender: AdminTender, ref: ReferenceData) {
    val lang = currentLanguage()
    val style = MaterialTheme.typography.bodyMedium
    val quiet = siteColors.mutedText
    BadgeRow {
        TenderStatusBadge(tender.status)
        if (!tender.isApproved) Pill(stringResource(R.string.jobs_pendingApproval), Tone.Accent)
        val quotes = pluralStringResource(R.plurals.tenders_quotesCount, tender.bidCount, tender.bidCount)
        TimeText(dotted(quotes, Formatters.dateTime(tender.createdAt, lang)))
        if (tender.createdBy == null) Pill(stringResource(R.string.admin_tenders_anonymous), Tone.Muted)
    }
    UserText(tender.title, MaterialTheme.typography.titleSmall, Modifier.padding(top = 4.dp))
    val trade = ref.tradeName(tender.tradeId, lang).ifBlank { stringResource(R.string.tenders_anyTrade) }
    Text(
        dotted(trade, ref.locationName(tender.locationId, lang), budgetText(tender.budgetMin, tender.budgetMax, lang)),
        style = style, color = quiet,
    )
    UserText(tender.description, style, Modifier.padding(top = 8.dp), maxLines = 3)
    FlowRow(Modifier.padding(top = 8.dp), Arrangement.spacedBy(12.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        UserText(tender.contactName, style, color = quiet)
        tender.contactPhone?.let {
            Ltr {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Lucide.Phone, contentDescription = null, Modifier.size(14.dp), tint = quiet)
                    Text(it, style = style, color = quiet)
                }
            }
        }
        tender.contactEmail?.takeIf { it.isNotBlank() }?.let { Ltr { Text(it, style = style, color = quiet) } }
    }
}
