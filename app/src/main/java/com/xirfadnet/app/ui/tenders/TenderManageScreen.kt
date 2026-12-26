package com.xirfadnet.app.ui.tenders

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.core.load.map
import com.xirfadnet.app.core.result.AppError
import com.xirfadnet.app.core.result.ErrorKind
import com.xirfadnet.app.core.ui.ShowToasts
import com.xirfadnet.app.data.model.ManagedBid
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.data.model.TenderDetail
import com.xirfadnet.app.data.model.TenderStatus
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.ui.components.Avatar
import com.xirfadnet.app.ui.components.BadgeRow
import com.xirfadnet.app.ui.components.ButtonKind
import com.xirfadnet.app.ui.components.ButtonSize
import com.xirfadnet.app.ui.components.ConfirmDialog
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.ErrorState
import com.xirfadnet.app.ui.components.InfoLine
import com.xirfadnet.app.ui.components.Intents
import com.xirfadnet.app.ui.components.LoadedRows
import com.xirfadnet.app.ui.components.Ltr
import com.xirfadnet.app.ui.components.NoteBox
import com.xirfadnet.app.ui.components.PagePadding
import com.xirfadnet.app.ui.components.PickerOption
import com.xirfadnet.app.ui.components.Pill
import com.xirfadnet.app.ui.components.RatingStars
import com.xirfadnet.app.ui.components.ScrollPage
import com.xirfadnet.app.ui.components.SectionTitle
import com.xirfadnet.app.ui.components.Segments
import com.xirfadnet.app.ui.components.SkeletonBox
import com.xirfadnet.app.ui.components.TenderStatusBadge
import com.xirfadnet.app.ui.components.Tone
import com.xirfadnet.app.ui.components.UserText
import com.xirfadnet.app.ui.components.VerifiedIcon
import com.xirfadnet.app.ui.components.XnButton
import com.xirfadnet.app.ui.components.budgetText
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.components.dotted
import com.xirfadnet.app.ui.components.gutter
import com.xirfadnet.app.ui.components.money
import com.xirfadnet.app.ui.components.whatsappLink
import com.xirfadnet.app.ui.navigation.Navigator
import com.xirfadnet.app.ui.navigation.TenderDetailRoute
import com.xirfadnet.app.ui.navigation.TendersRoute
import com.xirfadnet.app.ui.navigation.WorkerDetailRoute
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.TabularFigures
import com.xirfadnet.app.ui.theme.WhatsAppIcon
import com.xirfadnet.app.ui.theme.compact
import com.xirfadnet.app.ui.theme.siteColors

/** The private page of a tender: its state and the quotes for it (TenderManage.tsx). */
@Composable
fun TenderManageScreen(nav: Navigator, viewModel: TenderManageViewModel = hiltViewModel()) {
    val tender by viewModel.tender.collectAsStateWithLifecycle()
    val ref by viewModel.reference.collectAsStateWithLifecycle()
    val deleted by viewModel.deleted.collectAsStateWithLifecycle()
    var sort by rememberSaveable { mutableStateOf(QuoteSort.Newest) }
    ShowToasts(viewModel.messages, nav::say)
    LaunchedEffect(deleted) { if (deleted) nav.openTab(TendersRoute) }
    val value = tender.value
    if (value == null && !tender.loading) return NoTender(tender.error, viewModel, nav)
    LoadedRows(
        tender.map { sortQuotes(it.bids, sort) }, ManagedBid::id, viewModel::refresh,
        header = {
            item("private") { InfoLine(Lucide.Lock, stringResource(R.string.tenders_managePrivate), Modifier.gutter(), centered = true) }
            item("tender") {
                Column(Modifier.gutter().padding(top = 32.dp, bottom = 48.dp)) {
                    if (value != null) TenderHead(value.tender, ref, viewModel, nav) else SkeletonBox(Modifier.fillMaxWidth().height(128.dp))
                }
            }
            if (value != null) item("quotes") { QuotesLine(value.bids.size, sort, { sort = it }, Modifier.gutter()) }
        },
        empty = { EmptyState(stringResource(R.string.tenders_noQuotes), icon = Lucide.FileText, description = stringResource(R.string.tenders_noQuotesText)) },
    ) { bid -> QuoteRow(bid, value?.tender?.title.orEmpty(), ref, nav) }
}

/** The link leads nowhere, or that is not known. */
@Composable
private fun NoTender(error: AppError?, viewModel: TenderManageViewModel, nav: Navigator) {
    ScrollPage(false, viewModel::refresh, padding = PagePadding) {
        if (error?.kind == ErrorKind.NotFound) {
            EmptyState(stringResource(R.string.tenders_manageInvalid), Modifier.gutter(), Lucide.Key) {
                XnButton(stringResource(R.string.tenders_backToList), { nav.openTab(TendersRoute) })
            }
        } else {
            ErrorState(viewModel::refresh, Modifier.gutter(), error)
        }
    }
}

@Composable
private fun TenderHead(tender: TenderDetail, ref: ReferenceData, viewModel: TenderManageViewModel, nav: Navigator) {
    val lang = currentLanguage()
    BadgeRow {
        TenderStatusBadge(tender.status)
        if (!tender.isApproved) Pill(stringResource(R.string.jobs_pendingApproval), Tone.Accent)
    }
    UserText(tender.title, MaterialTheme.typography.headlineLarge, Modifier.padding(top = 12.dp).semantics { heading() })
    Text(
        dotted(
            budgetText(tender.budgetMin, tender.budgetMax, lang), ref.locationName(tender.locationId, lang),
            tender.deadline?.let { stringResource(R.string.tenders_deadlineShort, Formatters.date(it, lang)) },
        ),
        Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyLarge, color = siteColors.mutedText,
    )
    if (!tender.isApproved) NoteBox(stringResource(R.string.tenders_pendingNote), Modifier.padding(top = 12.dp))
    TenderActions(tender, viewModel, nav, Modifier.padding(top = 16.dp))
}

/** Closing, reopening, deleting. */
@Composable
private fun TenderActions(tender: TenderDetail, viewModel: TenderManageViewModel, nav: Navigator, modifier: Modifier) {
    val deleting by viewModel.deleting.collectAsStateWithLifecycle()
    val deleted by viewModel.deleted.collectAsStateWithLifecycle()
    var asked by rememberSaveable { mutableStateOf(false) }
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (tender.isApproved) SmallButton(R.string.tenders_viewPublic, Lucide.Eye) { nav.open(TenderDetailRoute(tender.id)) }
        if (tender.status == TenderStatus.Open) {
            SmallButton(R.string.tenders_markAwarded, Lucide.Award, ButtonKind.Primary) { viewModel.setStatus(TenderStatus.Awarded) }
            SmallButton(R.string.tenders_close, Lucide.Lock) { viewModel.setStatus(TenderStatus.Closed) }
        } else {
            SmallButton(R.string.tenders_reopen, Lucide.Refresh) { viewModel.setStatus(TenderStatus.Open) }
        }
        SmallButton(R.string.common_delete, Lucide.Trash, ButtonKind.Ghost, siteColors.danger) { asked = true }
    }
    if (asked && !deleted) {
        ConfirmDialog(
            stringResource(R.string.tenders_deleteTitle), stringResource(R.string.tenders_deleteText), stringResource(R.string.common_delete),
            onConfirm = viewModel::delete, onDismiss = { asked = false }, destructive = true, busy = deleting,
        )
    }
}

@Composable
private fun SmallButton(
    @StringRes text: Int, icon: ImageVector, kind: ButtonKind = ButtonKind.Outline, color: Color = Color.Unspecified, onClick: () -> Unit,
) = XnButton(stringResource(text), onClick, kind = kind, size = ButtonSize.Small, icon = icon, contentColor = color)

/** "4 quotes", and in which order. */
@Composable
private fun QuotesLine(count: Int, sort: QuoteSort, onSort: (QuoteSort) -> Unit, modifier: Modifier) {
    FlowRow(
        modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        SectionTitle(pluralStringResource(R.plurals.tenders_quotesCount, count, count), style = MaterialTheme.typography.titleLarge)
        if (count > 1) {
            val orders = listOf(
                PickerOption(QuoteSort.Newest, stringResource(R.string.tenders_sort_newest)),
                PickerOption(QuoteSort.Cheapest, stringResource(R.string.tenders_sort_cheapest)),
            )
            Segments(orders, sort, onSort)
        }
    }
}

/** One quote, and how to reach who has sent it. */
@Composable
private fun QuoteRow(bid: ManagedBid, title: String, ref: ReferenceData, nav: Navigator) {
    val lang = currentLanguage()
    Column(Modifier.gutter().padding(vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Avatar(bid.avatarUrl, bid.displayName, 48.dp)
            Column(Modifier.weight(1f)) {
                val worker = bid.role == Role.Worker
                val open = if (worker) Modifier.clickable { nav.open(WorkerDetailRoute(bid.bidderId)) } else Modifier
                BadgeRow {
                    UserText(bid.displayName, MaterialTheme.typography.titleSmall, open)
                    if (bid.isVerified) VerifiedIcon()
                }
                val trade = if (worker) ref.tradeName(bid.mainTradeId, lang) else ""
                val work = trade.ifEmpty { stringResource(if (worker) R.string.roles_worker else R.string.employerType_company) }
                Text(
                    dotted(work, Formatters.timeAgo(bid.createdAt, lang)), style = MaterialTheme.typography.bodyMedium, color = siteColors.mutedText,
                )
                if (worker) RatingStars(bid.avgRating ?: 0.0, lang, Modifier.padding(top = 4.dp), bid.reviewCount ?: 0)
                if (bid.message.isNotBlank()) UserText(bid.message, MaterialTheme.typography.compact, Modifier.padding(top = 12.dp))
            }
        }
        Column {
            Text(money(bid.amount, lang), style = MaterialTheme.typography.headlineSmall.merge(TabularFigures))
            bid.durationDays?.let {
                Text(pluralStringResource(R.plurals.duration_days, it, it), style = MaterialTheme.typography.bodyMedium, color = siteColors.mutedText)
            }
            Reach(bid, title, Modifier.padding(top = 12.dp))
        }
    }
}

@Composable
private fun Reach(bid: ManagedBid, title: String, modifier: Modifier) {
    val context = LocalContext.current
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        bid.phone?.takeIf { it.isNotBlank() }?.let { phone ->
            val call = stringResource(R.string.app_call) + " " + phone
            Ltr {
                XnButton(
                    phone, { Intents.dial(context, phone) }, Modifier.semantics { contentDescription = call },
                    kind = ButtonKind.Outline, size = ButtonSize.Small, icon = Lucide.Phone,
                )
            }
        }
        bid.whatsappNumber?.let { number ->
            val text = stringResource(R.string.tenders_waBidder, title)
            XnButton(
                stringResource(R.string.app_whatsapp), { Intents.open(context, whatsappLink(number, text).toUri()) },
                kind = ButtonKind.Outline, size = ButtonSize.Small, icon = WhatsAppIcon, iconTint = siteColors.success,
            )
        }
    }
}
