package com.xirfadnet.app.ui.tenders

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.core.load.map
import com.xirfadnet.app.core.ui.ShowToasts
import com.xirfadnet.app.data.model.MyBid
import com.xirfadnet.app.data.model.MyTender
import com.xirfadnet.app.ui.components.BadgeRow
import com.xirfadnet.app.ui.components.ButtonKind
import com.xirfadnet.app.ui.components.ButtonSize
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.PageHeader
import com.xirfadnet.app.ui.components.PagePadding
import com.xirfadnet.app.ui.components.Pill
import com.xirfadnet.app.ui.components.PullToReload
import com.xirfadnet.app.ui.components.SectionTitle
import com.xirfadnet.app.ui.components.TenderStatusBadge
import com.xirfadnet.app.ui.components.TimeText
import com.xirfadnet.app.ui.components.Tone
import com.xirfadnet.app.ui.components.UserText
import com.xirfadnet.app.ui.components.XnButton
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.components.dotted
import com.xirfadnet.app.ui.components.gutter
import com.xirfadnet.app.ui.components.loadedItems
import com.xirfadnet.app.ui.components.money
import com.xirfadnet.app.ui.navigation.Navigator
import com.xirfadnet.app.ui.navigation.TenderDetailRoute
import com.xirfadnet.app.ui.navigation.TenderManageRoute
import com.xirfadnet.app.ui.navigation.TenderNewRoute
import com.xirfadnet.app.ui.navigation.TendersRoute
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.TabularFigures
import com.xirfadnet.app.ui.theme.siteColors

/** One of the user's tenders, or only the private link to it when it was posted from this phone without an account. */
private class Mine(val id: String, val title: String, val token: String, val tender: MyTender?)

private val MyTendersList.rows: List<Mine>
    get() = own.map { Mine(it.id, it.title, it.manageToken, it) } + saved.map { Mine(it.id, it.title, it.token, null) }

/** The tenders the user has posted, and for workers and companies the quotes they have sent (MyTenders.tsx). */
@Composable
fun MyTendersScreen(nav: Navigator, viewModel: MyTendersViewModel = hiltViewModel()) {
    val tenders by viewModel.tenders.collectAsStateWithLifecycle()
    val quotes by viewModel.quotes.collectAsStateWithLifecycle()
    ShowToasts(viewModel.messages, nav::say)
    PullToReload(tenders.loading || quotes?.loading == true, viewModel::refresh) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PagePadding) {
            item("title") {
                PageHeader(stringResource(R.string.tenders_myTendersTitle), Modifier.gutter(), stringResource(R.string.tenders_myTendersSubtitle)) {
                    XnButton(stringResource(R.string.tenders_post), { nav.open(TenderNewRoute) }, kind = ButtonKind.Accent, icon = Lucide.Plus)
                }
            }
            loadedItems(
                "tenders", tenders.map { it.rows }, Mine::id, viewModel::refresh,
                empty = { EmptyState(stringResource(R.string.tenders_noMyTenders), icon = Lucide.FileText) }, placeholders = 2,
            ) { TenderRow(it, nav) }
            quotes?.let { sent ->
                item("quotes") {
                    SectionTitle(
                        stringResource(R.string.tenders_myQuotesTitle), Modifier.gutter().padding(top = 40.dp, bottom = 12.dp),
                        MaterialTheme.typography.headlineSmall,
                    )
                }
                loadedItems("sent", sent, MyBid::id, viewModel::refresh, empty = { NoQuotes(nav) }, placeholders = 2) { QuoteRow(it, nav) }
            }
        }
    }
}

@Composable
private fun NoQuotes(nav: Navigator) = EmptyState(stringResource(R.string.tenders_noMyQuotes), icon = Lucide.Send) {
    XnButton(stringResource(R.string.tenders_browse), { nav.openTab(TendersRoute) }, kind = ButtonKind.Outline)
}

@Composable
private fun TenderRow(mine: Mine, nav: Navigator) {
    val tender = mine.tender
    Column(Modifier.gutter().padding(vertical = 20.dp)) {
        if (tender != null) {
            BadgeRow(Modifier.padding(bottom = 4.dp)) {
                TenderStatusBadge(tender.status)
                if (!tender.isApproved) Pill(stringResource(R.string.jobs_pendingApproval), Tone.Accent)
            }
        }
        UserText(mine.title, MaterialTheme.typography.titleSmall)
        TimeText(
            if (tender == null) {
                stringResource(R.string.tenders_savedOnDevice)
            } else {
                val count = tender.bidCount.toInt()
                dotted(Formatters.timeAgo(tender.createdAt, currentLanguage()), pluralStringResource(R.plurals.tenders_quotesCount, count, count))
            },
        )
        XnButton(
            stringResource(R.string.tenders_manage), { nav.open(TenderManageRoute(mine.token)) }, Modifier.padding(top = 12.dp).fillMaxWidth(),
            kind = if (tender == null) ButtonKind.Outline else ButtonKind.Primary, size = ButtonSize.Small, icon = Lucide.Key,
        )
    }
}

@Composable
private fun QuoteRow(bid: MyBid, nav: Navigator) {
    val lang = currentLanguage()
    val tender = bid.tender
    Row(
        Modifier
            .then(if (tender == null) Modifier else Modifier.clickable { nav.open(TenderDetailRoute(tender.id)) })
            .gutter().padding(vertical = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            if (tender == null) {
                Text(stringResource(R.string.tenders_removed), style = MaterialTheme.typography.bodyLarge, color = siteColors.mutedText)
            } else {
                UserText(tender.title, MaterialTheme.typography.titleSmall)
            }
            TimeText(Formatters.timeAgo(bid.createdAt, lang))
        }
        Text(
            money(bid.amount, lang), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold).merge(TabularFigures),
            color = siteColors.primary,
        )
        if (tender != null) TenderStatusBadge(tender.status)
    }
}
