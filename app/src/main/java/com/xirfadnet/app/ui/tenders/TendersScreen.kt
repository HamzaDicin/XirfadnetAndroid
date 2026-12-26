package com.xirfadnet.app.ui.tenders

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xirfadnet.app.R
import com.xirfadnet.app.data.market.TenderFilter
import com.xirfadnet.app.data.model.SavedTender
import com.xirfadnet.app.data.model.TenderStatus
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.ui.components.ButtonKind
import com.xirfadnet.app.ui.components.ButtonSize
import com.xirfadnet.app.ui.components.DividedRows
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.FilterBar
import com.xirfadnet.app.ui.components.LocationPicker
import com.xirfadnet.app.ui.components.PageHeader
import com.xirfadnet.app.ui.components.PagedRows
import com.xirfadnet.app.ui.components.Picker
import com.xirfadnet.app.ui.components.PickerOption
import com.xirfadnet.app.ui.components.ResultsLine
import com.xirfadnet.app.ui.components.TenderCard
import com.xirfadnet.app.ui.components.TitledCard
import com.xirfadnet.app.ui.components.TradePicker
import com.xirfadnet.app.ui.components.UserText
import com.xirfadnet.app.ui.components.XnButton
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.components.gutter
import com.xirfadnet.app.ui.navigation.Navigator
import com.xirfadnet.app.ui.navigation.TenderDetailRoute
import com.xirfadnet.app.ui.navigation.TenderManageRoute
import com.xirfadnet.app.ui.navigation.TenderNewRoute
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.reading
import com.xirfadnet.app.ui.theme.siteColors

/** Calls for tenders with their filters, and how they work (Tenders.tsx). */
@Composable
fun TendersScreen(nav: Navigator, viewModel: TendersViewModel = hiltViewModel()) {
    val pages by viewModel.tenders.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val ref by viewModel.reference.collectAsStateWithLifecycle()
    val saved by viewModel.saved.collectAsStateWithLifecycle()
    val post: @Composable () -> Unit = {
        XnButton(stringResource(R.string.tenders_post), { nav.open(TenderNewRoute) }, kind = ButtonKind.Accent, icon = Lucide.Plus)
    }
    PagedRows(
        pages, { it.id }, viewModel::refresh, viewModel::more,
        header = {
            item("title") { PageHeader(stringResource(R.string.tenders_title), Modifier.gutter(), stringResource(R.string.tenders_subtitle), post) }
            if (saved.isNotEmpty()) item("saved") { SavedLinks(saved, nav, Modifier.gutter().padding(bottom = 24.dp)) }
            item("filters") { Filters(filter, ref, viewModel::update) }
            item("results") { ResultsLine(pages.total, viewModel::clear.takeIf { filter.isActive }, Modifier.gutter().fillMaxWidth().heightIn(min = 56.dp)) }
        },
        empty = {
            EmptyState(
                stringResource(R.string.tenders_empty), icon = Lucide.FileText,
                description = stringResource(if (filter.isActive) R.string.filters_tryOther else R.string.tenders_emptyText), action = post,
            )
        },
        footer = { item("how") { HowTendersWork() } },
    ) { tender -> TenderCard(tender, ref, onClick = { nav.open(TenderDetailRoute(tender.id)) }) }
}

private const val LINKS_SHOWN = 3

/** For people without an account: the private links to the tenders they have posted from this phone. */
@Composable
private fun SavedLinks(saved: List<SavedTender>, nav: Navigator, modifier: Modifier) {
    var all by rememberSaveable { mutableStateOf(false) }
    val more = saved.size > LINKS_SHOWN && !all
    TitledCard(
        stringResource(R.string.tenders_myTendersTitle), modifier, subtitle = stringResource(R.string.tenders_savedOnDevice),
        action = if (more) ({ XnButton(stringResource(R.string.common_viewAll), { all = true }, kind = ButtonKind.Link) }) else null,
    ) {
        DividedRows(if (more) saved.take(LINKS_SHOWN) else saved) { tender ->
            Row(Modifier.padding(vertical = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                UserText(tender.title, MaterialTheme.typography.titleSmall, Modifier.weight(1f))
                XnButton(
                    stringResource(R.string.tenders_manage), { nav.open(TenderManageRoute(tender.token)) },
                    kind = ButtonKind.Outline, size = ButtonSize.Small, icon = Lucide.Key,
                )
            }
        }
    }
}

@Composable
private fun Filters(filter: TenderFilter, ref: ReferenceData, update: ((TenderFilter) -> TenderFilter) -> Unit) {
    val lang = currentLanguage()
    FilterBar(Modifier.gutter()) {
        TradePicker(ref.trades, filter.tradeId, { id -> update { it.copy(tradeId = id) } }, lang, showLabel = false)
        LocationPicker(ref.locations, filter.locationId, { id -> update { it.copy(locationId = id) } }, lang, showLabel = false)
        Picker(
            stringResource(R.string.tenders_statusFilter),
            listOf(
                PickerOption<TenderStatus?>(TenderStatus.Open, stringResource(R.string.tenderStatus_open)),
                PickerOption<TenderStatus?>(TenderStatus.Awarded, stringResource(R.string.tenderStatus_awarded)),
                PickerOption<TenderStatus?>(TenderStatus.Closed, stringResource(R.string.tenderStatus_closed)),
                PickerOption<TenderStatus?>(null, stringResource(R.string.common_all)),
            ),
            filter.status, { status -> update { it.copy(status = status) } }, showLabel = false,
        )
    }
}

@Composable
private fun HowTendersWork() {
    Column(Modifier.gutter().padding(top = 40.dp).fillMaxWidth().background(siteColors.muted, MaterialTheme.shapes.large).padding(24.dp)) {
        Text(stringResource(R.string.tenders_howTitle), style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
        Text(
            stringResource(R.string.tenders_howText), style = MaterialTheme.typography.reading, color = siteColors.mutedText,
            modifier = Modifier.padding(top = 12.dp),
        )
    }
}
