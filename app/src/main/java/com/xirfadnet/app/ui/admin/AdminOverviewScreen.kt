package com.xirfadnet.app.ui.admin

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apartment
import androidx.compose.material.icons.outlined.Assignment
import androidx.compose.material.icons.outlined.Engineering
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberAxisLabelComponent
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.compose.cartesian.data.columnSeries
import com.patrykandpatrick.vico.compose.cartesian.data.lineSeries
import com.patrykandpatrick.vico.compose.cartesian.layer.ColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.LineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLine
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.common.Fill
import com.patrykandpatrick.vico.compose.common.component.rememberLineComponent
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.core.ui.Loadable
import com.xirfadnet.app.core.ui.toLoadable
import com.xirfadnet.app.data.admin.AdminRepository
import com.xirfadnet.app.data.model.AdminStats
import com.xirfadnet.app.data.model.PairStat
import com.xirfadnet.app.data.model.WeekStat
import com.xirfadnet.app.data.model.pairStats
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.data.reference.ReferenceRepository
import com.xirfadnet.app.ui.components.ErrorState
import com.xirfadnet.app.ui.components.SkeletonBox
import com.xirfadnet.app.ui.components.XnCard
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.jobs.PageTitle
import com.xirfadnet.app.ui.theme.LocalExtraColors
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class AdminOverviewViewModel @Inject constructor(private val repository: AdminRepository, reference: ReferenceRepository) : ViewModel() {
    private val _stats = MutableStateFlow<Loadable<AdminStats>>(Loadable.Loading)
    val stats: StateFlow<Loadable<AdminStats>> = _stats.asStateFlow()
    val names: StateFlow<ReferenceData> = reference.data.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), ReferenceData())

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _stats.value = Loadable.Loading
            _stats.value = repository.stats().toLoadable()
        }
    }

    private companion object {
        const val STOP_MS = 5_000L
    }
}

/** Chart colours of Overview.tsx; navy is lightened on the dark theme. */
private data class ChartColors(val orange: Color, val navy: Color, val blue: Color)

@Composable
private fun chartColors(): ChartColors =
    if (LocalExtraColors.current.isDark) {
        ChartColors(Color(0xFFFD8502), Color(0xFF7AA7F5), Color(0xFF38BDF8))
    } else {
        ChartColors(Color(0xFFFD8502), Color(0xFF0A2D6E), Color(0xFF3B82F6))
    }

/** "12 Mar": day and short month in the app language, as the website's chart labels. */
fun weekLabel(week: String, lang: AppLanguage): String {
    val date = runCatching { LocalDate.parse(week.take(DATE_LENGTH)) }.getOrNull() ?: return week
    val pattern = DateFormat.getBestDateTimePattern(lang.formatLocale, "dMMM")
    return date.format(DateTimeFormatter.ofPattern(pattern, lang.formatLocale))
}

private const val DATE_LENGTH = 10

/** Overview.tsx: five stat cards and four charts. */
@Composable
fun AdminOverviewScreen(viewModel: AdminOverviewViewModel = hiltViewModel()) {
    val state by viewModel.stats.collectAsStateWithLifecycle()
    val names by viewModel.names.collectAsStateWithLifecycle()
    val lang = currentLanguage()
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        PageTitle(stringResource(R.string.admin_nav_overview), stringResource(R.string.admin_overviewSubtitle))
        when (val s = state) {
            Loadable.Loading -> {
                StatCards(null, lang)
                repeat(2) { SkeletonBox(Modifier.fillMaxWidth().height(240.dp)) }
            }
            is Loadable.Failed -> ErrorState(viewModel::load, error = s.error)
            is Loadable.Ready -> {
                StatCards(s.value, lang)
                OverviewCharts(s.value, names, lang)
            }
        }
    }
}

@Composable
private fun OverviewCharts(s: AdminStats, names: ReferenceData, lang: AppLanguage) {
    val colors = chartColors()
    val labels = s.signupsByWeek.map { weekLabel(it.week, lang) }
    val workers = stringResource(R.string.admin_stats_workers)
    val employers = stringResource(R.string.admin_stats_employers)
    val jobs = stringResource(R.string.admin_stats_jobs)
    ChartCard(stringResource(R.string.admin_charts_signups)) {
        SignupsChart(s.signupsByWeek, labels, colors)
        Legend(listOf(workers to colors.orange, employers to colors.navy))
    }
    ChartCard(stringResource(R.string.admin_charts_activity)) {
        ActivityChart(s.signupsByWeek, labels, colors)
        Legend(listOf(jobs to colors.navy, stringResource(R.string.admin_stats_applications) to colors.orange))
    }
    val byTrade = pairStats(s.workersByTrade.map { it.tradeId to it.count }, s.jobsByTrade.map { it.tradeId to it.count })
    ChartCard(stringResource(R.string.admin_charts_byTrade)) {
        PairBars(byTrade, { names.tradeName(it, lang) }, colors.orange, colors.navy, workers, jobs, lang)
    }
    val byLocation = pairStats(s.usersByLocation.map { it.locationId to it.count }, s.jobsByLocation.map { it.locationId to it.count })
    ChartCard(stringResource(R.string.admin_charts_byLocation)) {
        PairBars(byLocation, { names.locationName(it, lang) }, colors.blue, colors.navy, stringResource(R.string.admin_stats_users), jobs, lang)
    }
}

private data class StatCard(val icon: ImageVector, val label: String, val value: Long?, val sub: String? = null)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StatCards(s: AdminStats?, lang: AppLanguage) {
    val cards = listOf(
        StatCard(Icons.Outlined.Engineering, stringResource(R.string.admin_stats_workers), s?.workers),
        StatCard(Icons.Outlined.Apartment, stringResource(R.string.admin_stats_employers), s?.employers),
        StatCard(
            Icons.Outlined.WorkOutline,
            stringResource(R.string.admin_stats_jobs),
            s?.jobs,
            s?.let { pluralStringResource(R.plurals.admin_stats_openJobs, it.openJobs.toInt(), it.openJobs.toInt()) },
        ),
        StatCard(Icons.Outlined.Assignment, stringResource(R.string.admin_stats_applications), s?.applications),
        StatCard(
            Icons.Outlined.PersonAdd,
            stringResource(R.string.admin_stats_newSignups),
            s?.newSignups7d,
            s?.let { pluralStringResource(R.plurals.admin_stats_last30, it.newSignups30d.toInt(), it.newSignups30d.toInt()) },
        ),
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp), maxItemsInEachRow = 2) {
        cards.forEach { c ->
            XnCard(Modifier.weight(1f)) {
                Column(Modifier.semantics(mergeDescendants = true) {}) {
                    Icon(c.icon, contentDescription = null, tint = LocalExtraColors.current.accent, modifier = Modifier.size(20.dp))
                    if (c.value == null) {
                        SkeletonBox(Modifier.padding(vertical = 4.dp).width(56.dp).height(28.dp))
                    } else {
                        Text(Formatters.number(c.value, lang), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    }
                    Text(c.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    c.sub?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
        }
    }
}

@Composable
private fun ChartCard(title: String, content: @Composable () -> Unit) {
    XnCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
            content()
        }
    }
}

@Composable
private fun axisLabel() = rememberAxisLabelComponent(TextStyle(color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp))

@Composable
private fun bottomAxis(labels: List<String>) = HorizontalAxis.rememberBottom(
    label = axisLabel(),
    valueFormatter = remember(labels) { CartesianValueFormatter { _, x, _ -> labels.getOrNull(x.toInt()).orEmpty() } },
)

@Composable
private fun startAxis() = VerticalAxis.rememberStart(label = axisLabel(), valueFormatter = remember { CartesianValueFormatter.decimal(decimalCount = 0) })

private const val AREA_ALPHA = 0.2f

/** Sign-ups per week: two area series (workers orange, employers navy). */
@Composable
private fun SignupsChart(weeks: List<WeekStat>, labels: List<String>, colors: ChartColors) {
    val producer = remember { CartesianChartModelProducer() }
    LaunchedEffect(weeks) {
        if (weeks.isNotEmpty()) {
            producer.runTransaction {
                lineSeries {
                    series(weeks.map { it.workers })
                    series(weeks.map { it.employers })
                }
            }
        }
    }
    val lines = listOf(colors.orange, colors.navy).map { c ->
        LineCartesianLayer.rememberLine(
            fill = remember(c) { LineCartesianLayer.LineFill.single(Fill(c)) },
            areaFill = remember(c) { LineCartesianLayer.AreaFill.single(Fill(c.copy(alpha = AREA_ALPHA))) },
        )
    }
    ChartHost(weeks.isEmpty()) {
        CartesianChartHost(
            rememberCartesianChart(
                rememberLineCartesianLayer(LineCartesianLayer.LineProvider.series(lines)),
                startAxis = startAxis(),
                bottomAxis = bottomAxis(labels),
            ),
            producer,
            modifier = Modifier.fillMaxWidth().height(CHART_HEIGHT.dp),
        )
    }
}

/** Jobs and applications per week: grouped columns (jobs navy, applications orange). */
@Composable
private fun ActivityChart(weeks: List<WeekStat>, labels: List<String>, colors: ChartColors) {
    val producer = remember { CartesianChartModelProducer() }
    LaunchedEffect(weeks) {
        if (weeks.isNotEmpty()) {
            producer.runTransaction {
                columnSeries {
                    series(weeks.map { it.jobs })
                    series(weeks.map { it.applications })
                }
            }
        }
    }
    val columns = listOf(colors.navy, colors.orange).map { c ->
        rememberLineComponent(fill = Fill(c), thickness = COLUMN_WIDTH.dp, shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
    }
    ChartHost(weeks.isEmpty()) {
        CartesianChartHost(
            rememberCartesianChart(
                rememberColumnCartesianLayer(ColumnCartesianLayer.ColumnProvider.series(columns)),
                startAxis = startAxis(),
                bottomAxis = bottomAxis(labels),
            ),
            producer,
            modifier = Modifier.fillMaxWidth().height(CHART_HEIGHT.dp),
        )
    }
}

private const val CHART_HEIGHT = 240
private const val COLUMN_WIDTH = 6

/** Charts are pictures for TalkBack; the numbers are in the cards above. */
@Composable
private fun ChartHost(empty: Boolean, content: @Composable () -> Unit) {
    if (empty) {
        Text(stringResource(R.string.admin_noData), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else {
        Box(Modifier.fillMaxWidth()) { content() }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Legend(entries: List<Pair<String, Color>>) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally), modifier = Modifier.fillMaxWidth()) {
        entries.forEach { (label, color) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).background(color, CircleShape))
                Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 6.dp))
            }
        }
    }
}

/**
 * The "by trade" / "by location" horizontal bar charts, drawn natively: each row has its name
 * and two bars scaled to the largest value, with the numbers (see README).
 */
@Suppress("LongParameterList")
@Composable
private fun PairBars(
    rows: List<PairStat>,
    name: (Int?) -> String,
    firstColor: Color,
    secondColor: Color,
    firstLabel: String,
    secondLabel: String,
    lang: AppLanguage,
) {
    if (rows.isEmpty()) {
        Text(stringResource(R.string.admin_noData), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    val max = rows.maxOf { maxOf(it.first, it.second) }.coerceAtLeast(1)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        rows.forEach { r ->
            val label = name(r.id).ifBlank { "—" }
            val first = Formatters.number(r.first, lang)
            val second = Formatters.number(r.second, lang)
            Column(Modifier.clearAndSetSemantics { contentDescription = "$label: $firstLabel $first, $secondLabel $second" }) {
                Text(label, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Bar(r.first.toFloat() / max, firstColor, first)
                Bar(r.second.toFloat() / max, secondColor, second)
            }
        }
        Legend(listOf(firstLabel to firstColor, secondLabel to secondColor))
    }
}

@Composable
private fun Bar(fraction: Float, color: Color, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
        Box(Modifier.weight(1f)) {
            if (fraction > 0f) Box(Modifier.fillMaxWidth(fraction).height(BAR_HEIGHT.dp).background(color, RoundedCornerShape(4.dp)))
        }
        Text(value, style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(VALUE_WIDTH.dp).padding(start = 6.dp))
    }
}

private const val BAR_HEIGHT = 10
private const val VALUE_WIDTH = 44
