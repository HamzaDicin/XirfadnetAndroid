package com.xirfadnet.app.ui.admin

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.core.ui.ShowToasts
import com.xirfadnet.app.data.model.AdminStats
import com.xirfadnet.app.data.model.PairStat
import com.xirfadnet.app.data.model.pairStats
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.ui.components.ErrorState
import com.xirfadnet.app.ui.components.PageHeader
import com.xirfadnet.app.ui.components.RefreshFailed
import com.xirfadnet.app.ui.components.ScrollPage
import com.xirfadnet.app.ui.components.SkeletonBox
import com.xirfadnet.app.ui.components.Stat
import com.xirfadnet.app.ui.components.StatPanel
import com.xirfadnet.app.ui.components.TitledCard
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.components.gutter
import com.xirfadnet.app.ui.navigation.Navigator
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.siteColors

/** "12 Mar": the week that begins on this day, or what the server says when that is no day. */
fun weekLabel(week: String, lang: AppLanguage): String = Formatters.shortDate(week, lang).ifEmpty { week }

/** The figures of the site at a glance (Overview.tsx). */
@Composable
fun AdminOverviewScreen(nav: Navigator, viewModel: AdminFiguresViewModel = hiltViewModel()) {
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val ref by viewModel.reference.collectAsStateWithLifecycle()
    ShowToasts(viewModel.messages, nav::say)
    ScrollPage(stats.loading, viewModel::refresh, padding = AdminPadding) {
        Column(Modifier.gutter()) {
            PageHeader(stringResource(R.string.admin_nav_overview), description = stringResource(R.string.admin_overviewSubtitle))
            val error = stats.error.takeUnless { stats.loading }
            if (stats.value == null && error != null) {
                ErrorState(viewModel::refresh, error = error)
            } else {
                error?.let { RefreshFailed(it, viewModel::refresh, Modifier.padding(bottom = 24.dp)) }
                Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
                    Figures(stats.value)
                    Charts(stats.value, ref)
                }
            }
        }
    }
}

@Composable
private fun Figures(stats: AdminStats?) {
    val lang = currentLanguage()
    fun figure(value: Long?) = value?.let { Formatters.number(it, lang) }
    val open = stats?.openJobs?.toInt()
    val month = stats?.newSignups30d?.toInt()
    StatPanel(
        listOf(
            Stat(stringResource(R.string.admin_stats_workers), figure(stats?.workers), Lucide.HardHat),
            Stat(stringResource(R.string.admin_stats_employers), figure(stats?.employers), Lucide.Building),
            Stat(
                stringResource(R.string.admin_stats_jobs), figure(stats?.jobs), Lucide.Briefcase,
                open?.let { pluralStringResource(R.plurals.admin_stats_openJobs, it, it) },
            ),
            Stat(stringResource(R.string.admin_stats_applications), figure(stats?.applications), Lucide.ClipboardList),
            Stat(
                stringResource(R.string.admin_stats_newSignups), figure(stats?.newSignups7d), Lucide.UserPlus,
                month?.let { pluralStringResource(R.plurals.admin_stats_last30, it, it) },
            ),
        ),
    )
}

/** People are orange and work is navy in every chart. */
@Composable
private fun Charts(stats: AdminStats?, ref: ReferenceData) {
    val lang = currentLanguage()
    val people = siteColors.accent
    val work = siteColors.primary
    val workers = stringResource(R.string.admin_stats_workers)
    val jobs = stringResource(R.string.admin_stats_jobs)
    val weeks = stats?.signupsByWeek
    val labels = weeks?.map { weekLabel(it.week, lang) }
    ChartCard(R.string.admin_charts_signups, labels, TimeChartHeight) {
        val signups = listOf(
            Series(workers, people, weeks.orEmpty().map { it.workers }),
            Series(stringResource(R.string.admin_stats_employers), work, weeks.orEmpty().map { it.employers }),
        )
        TimeChart(it, signups, bars = false)
    }
    ChartCard(R.string.admin_charts_activity, labels, TimeChartHeight) {
        val activity = listOf(
            Series(jobs, work, weeks.orEmpty().map { it.jobs }),
            Series(stringResource(R.string.admin_stats_applications), people, weeks.orEmpty().map { it.applications }),
        )
        TimeChart(it, activity, bars = true)
    }
    val none = stringResource(R.string.app_none)
    fun pair(rows: List<PairStat>, first: String) = listOf(Series(first, people, rows.map { it.first }), Series(jobs, work, rows.map { it.second }))
    val trades = stats?.let { s -> pairStats(s.workersByTrade.map { it.tradeId to it.count }, s.jobsByTrade.map { it.tradeId to it.count }) }
    ChartCard(R.string.admin_charts_byTrade, trades?.map { ref.tradeName(it.id, lang).ifBlank { none } }, NamesChartHeight) {
        NamesChart(it, pair(trades.orEmpty(), workers))
    }
    val places = stats?.let { s -> pairStats(s.usersByLocation.map { it.locationId to it.count }, s.jobsByLocation.map { it.locationId to it.count }) }
    ChartCard(R.string.admin_charts_byLocation, places?.map { ref.locationName(it.id, lang).ifBlank { none } }, NamesChartHeight) {
        NamesChart(it, pair(places.orEmpty(), stringResource(R.string.admin_stats_users)))
    }
}

/** A chart with its title. [places] are the names on its axis: null as long as they are not there, empty when there is nothing to show. */
@Composable
private fun ChartCard(@StringRes title: Int, places: List<String>?, height: Dp, chart: @Composable (List<String>) -> Unit) {
    TitledCard(stringResource(title)) {
        when {
            places == null -> {
                val loading = stringResource(R.string.app_loading)
                SkeletonBox(Modifier.fillMaxWidth().height(height).semantics { contentDescription = loading })
            }
            places.isEmpty() -> Text(stringResource(R.string.admin_noData), style = MaterialTheme.typography.bodyMedium, color = siteColors.mutedText)
            else -> chart(places)
        }
    }
}
