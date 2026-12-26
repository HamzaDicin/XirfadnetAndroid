package com.xirfadnet.app.ui.jobs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xirfadnet.app.R
import com.xirfadnet.app.data.market.JobFilter
import com.xirfadnet.app.data.model.PayType
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.ui.components.ButtonKind
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.FilterBar
import com.xirfadnet.app.ui.components.JobCard
import com.xirfadnet.app.ui.components.LocationPicker
import com.xirfadnet.app.ui.components.PageHeader
import com.xirfadnet.app.ui.components.PagedRows
import com.xirfadnet.app.ui.components.Picker
import com.xirfadnet.app.ui.components.PickerOption
import com.xirfadnet.app.ui.components.ResultsLine
import com.xirfadnet.app.ui.components.SearchField
import com.xirfadnet.app.ui.components.TradePicker
import com.xirfadnet.app.ui.components.XnButton
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.components.gutter
import com.xirfadnet.app.ui.navigation.JobDetailRoute
import com.xirfadnet.app.ui.navigation.JobFormRoute
import com.xirfadnet.app.ui.navigation.Navigator
import com.xirfadnet.app.ui.theme.Lucide

/** The open jobs with their filters (Jobs.tsx). */
@Composable
fun JobsScreen(canPost: Boolean, nav: Navigator, viewModel: JobsViewModel = hiltViewModel()) {
    val pages by viewModel.jobs.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val ref by viewModel.reference.collectAsStateWithLifecycle()
    PagedRows(
        pages, { it.id }, viewModel::refresh, viewModel::more,
        header = {
            item("title") {
                PageHeader(
                    stringResource(R.string.jobs_title), Modifier.gutter(), stringResource(R.string.jobs_subtitle),
                    actions = if (canPost) {
                        { XnButton(stringResource(R.string.jobs_post), { nav.open(JobFormRoute()) }, kind = ButtonKind.Accent) }
                    } else {
                        null
                    },
                )
            }
            item("filters") { Filters(query, filter, ref, viewModel) }
            item("results") { ResultsLine(pages.total, viewModel::clear.takeIf { filter.isActive }, Modifier.gutter().fillMaxWidth().heightIn(min = 56.dp)) }
        },
        empty = {
            EmptyState(
                stringResource(R.string.jobs_empty), icon = Lucide.Briefcase,
                description = stringResource(if (filter.isActive) R.string.filters_tryOther else R.string.jobs_emptyText),
                action = if (filter.isActive) {
                    { XnButton(stringResource(R.string.filters_clear), viewModel::clear, kind = ButtonKind.Outline) }
                } else {
                    null
                },
            )
        },
    ) { job -> JobCard(job, ref, onClick = { nav.open(JobDetailRoute(job.id)) }) }
}

@Composable
private fun Filters(query: String, filter: JobFilter, ref: ReferenceData, viewModel: JobsViewModel) {
    val lang = currentLanguage()
    FilterBar(Modifier.gutter()) {
        SearchField(query, viewModel::setQuery, stringResource(R.string.jobs_searchPlaceholder), onSearch = viewModel::search)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TradePicker(ref.trades, filter.tradeId, viewModel::setTrade, lang, Modifier.weight(1f), showLabel = false)
            LocationPicker(ref.locations, filter.locationId, viewModel::setLocation, lang, Modifier.weight(1f), showLabel = false)
        }
        Picker(
            stringResource(R.string.filters_payType),
            listOf(
                PickerOption<PayType?>(null, stringResource(R.string.filters_anyPay)),
                PickerOption<PayType?>(PayType.Daily, stringResource(R.string.jobs_payDaily)),
                PickerOption<PayType?>(PayType.Fixed, stringResource(R.string.jobs_payFixed)),
            ),
            filter.pay, viewModel::setPay, Modifier.fillMaxWidth(), showLabel = false,
        )
    }
}
