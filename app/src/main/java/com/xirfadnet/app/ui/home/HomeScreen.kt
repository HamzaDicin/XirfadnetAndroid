package com.xirfadnet.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role as SemanticsRole
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.core.i18n.localName
import com.xirfadnet.app.core.load.Loaded
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.auth.role
import com.xirfadnet.app.data.auth.user
import com.xirfadnet.app.data.model.Job
import com.xirfadnet.app.data.model.PublicStats
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.data.model.Tender
import com.xirfadnet.app.data.model.Trade
import com.xirfadnet.app.data.model.TradeCount
import com.xirfadnet.app.data.model.WorkerSummary
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.ui.components.ButtonKind
import com.xirfadnet.app.ui.components.ButtonSize
import com.xirfadnet.app.ui.components.DeepBand
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.ErrorState
import com.xirfadnet.app.ui.components.Hairline
import com.xirfadnet.app.ui.components.JobCard
import com.xirfadnet.app.ui.components.LocationPicker
import com.xirfadnet.app.ui.components.PullToReload
import com.xirfadnet.app.ui.components.QuietWhite
import com.xirfadnet.app.ui.components.RowSkeletons
import com.xirfadnet.app.ui.components.SiteFooter
import com.xirfadnet.app.ui.components.SitePhoto
import com.xirfadnet.app.ui.components.SkeletonBox
import com.xirfadnet.app.ui.components.TenderCard
import com.xirfadnet.app.ui.components.TradePicker
import com.xirfadnet.app.ui.components.WhiteLine
import com.xirfadnet.app.ui.components.WorkerCard
import com.xirfadnet.app.ui.components.XnButton
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.components.dotted
import com.xirfadnet.app.ui.components.gutter
import com.xirfadnet.app.ui.components.lift
import com.xirfadnet.app.ui.components.ruledItems
import com.xirfadnet.app.ui.navigation.AboutRoute
import com.xirfadnet.app.ui.navigation.DashboardRoute
import com.xirfadnet.app.ui.navigation.JobDetailRoute
import com.xirfadnet.app.ui.navigation.JobFormRoute
import com.xirfadnet.app.ui.navigation.JobsRoute
import com.xirfadnet.app.ui.navigation.Navigator
import com.xirfadnet.app.ui.navigation.SignupRoute
import com.xirfadnet.app.ui.navigation.TenderDetailRoute
import com.xirfadnet.app.ui.navigation.TenderNewRoute
import com.xirfadnet.app.ui.navigation.TendersRoute
import com.xirfadnet.app.ui.navigation.WorkerDetailRoute
import com.xirfadnet.app.ui.navigation.WorkersRoute
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.TabularFigures
import com.xirfadnet.app.ui.theme.compact
import com.xirfadnet.app.ui.theme.lead
import com.xirfadnet.app.ui.theme.reading
import com.xirfadnet.app.ui.theme.siteColors

/** The home page (Home.tsx): the search, the newest jobs and workers, and what XirfadNet is. */
@Composable
fun HomeScreen(auth: AuthState, nav: Navigator, viewModel: HomeViewModel = hiltViewModel()) {
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val counts by viewModel.tradeCounts.collectAsStateWithLifecycle()
    val jobs by viewModel.jobs.collectAsStateWithLifecycle()
    val workers by viewModel.workers.collectAsStateWithLifecycle()
    val tenders by viewModel.tenders.collectAsStateWithLifecycle()
    val ref by viewModel.reference.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val lang = currentLanguage()
    // With no open job yet, the workers come first: the page never opens on an empty box
    val workersFirst = jobs.value?.isEmpty() == true && workers.value?.isEmpty() != true
    val loading = listOf(stats, counts, jobs, workers, tenders).any { it.loading }
    PullToReload(loading, viewModel::refresh) {
        LazyColumn(Modifier.fillMaxSize()) {
            item("hero") { Hero() }
            item("search") { Search(ref, lang, nav) }
            item("stats") { Figures(stats, lang) }
            if (workersFirst) latestWorkers(workers, ref, nav, viewModel) else latestJobs(jobs, ref, auth, nav, viewModel)
            tradeIndex(ref.trades, counts.value, lang, nav)
            if (workersFirst) latestJobs(jobs, ref, auth, nav, viewModel) else latestWorkers(workers, ref, nav, viewModel)
            item("trust") { Trust() }
            item("how") { HowItWorks(auth.user != null, lang, nav) }
            latestTenders(tenders, ref, nav, viewModel)
            item("closing") { ClosingCall(auth.user != null, nav) }
            item("footer") { SiteFooter(settings, nav) }
        }
    }
}

/** The point of the photo that stays in view (object-position 50% 42%). */
private val HeroFocus = BiasAlignment(horizontalBias = 0f, verticalBias = -0.16f)

@Composable
private fun Hero() {
    Column {
        SitePhoto(R.drawable.photo_hero, Modifier.fillMaxWidth().height(192.dp), HeroFocus)
        Text(
            stringResource(R.string.home_hero_title) + " " + stringResource(R.string.home_hero_titleAccent),
            style = MaterialTheme.typography.displaySmall,
            modifier = Modifier.gutter().padding(top = 28.dp, bottom = 24.dp).semantics { heading() },
        )
    }
}

@Composable
private fun Search(ref: ReferenceData, lang: AppLanguage, nav: Navigator) {
    var workers by rememberSaveable { mutableStateOf(false) }
    var trade by rememberSaveable { mutableStateOf<Int?>(null) }
    var location by rememberSaveable { mutableStateOf<Int?>(null) }
    val shape = MaterialTheme.shapes.medium
    Column(Modifier.gutter().fillMaxWidth().lift(shape).background(siteColors.card, shape).border(1.dp, siteColors.border, shape)) {
        Row(Modifier.padding(horizontal = 20.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            SearchMode(stringResource(R.string.home_hero_findJob), !workers) { workers = false }
            SearchMode(stringResource(R.string.home_hero_findWorker), workers) { workers = true }
        }
        Hairline()
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            TradePicker(ref.trades, trade, { trade = it }, lang)
            LocationPicker(ref.locations, location, { location = it }, lang)
            XnButton(
                stringResource(R.string.common_search),
                onClick = { nav.openTab(if (workers) WorkersRoute(trade, location) else JobsRoute(trade, location), fresh = true) },
                modifier = Modifier.fillMaxWidth(), kind = ButtonKind.Accent, size = ButtonSize.Large, icon = Lucide.Search,
            )
        }
    }
}

@Composable
private fun SearchMode(text: String, selected: Boolean, onClick: () -> Unit) {
    val c = siteColors
    val line = c.primary
    Text(
        text,
        style = MaterialTheme.typography.compact.copy(fontWeight = FontWeight.SemiBold),
        color = if (!selected) c.mutedText else if (c.isDark) c.foreground else c.primary,
        modifier = Modifier
            .selectable(selected, role = SemanticsRole.Tab, onClick = onClick)
            .drawBehind { if (selected) drawRect(line, Offset(0f, size.height - 2.dp.toPx()), Size(size.width, 2.dp.toPx())) }
            .padding(vertical = 16.dp),
    )
}

@Composable
private fun Figures(stats: Loaded<PublicStats>, lang: AppLanguage) {
    val figures = listOf(
        R.string.home_stats_workers to PublicStats::workers,
        R.string.home_stats_verified to PublicStats::verifiedWorkers,
        R.string.home_stats_openJobs to PublicStats::openJobs,
        R.string.home_stats_completed to PublicStats::completedJobs,
    )
    val style = MaterialTheme.typography.compact
    Column(Modifier.gutter().padding(top = 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        figures.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                pair.forEach { (label, figure) ->
                    Row(Modifier.weight(1f).semantics(mergeDescendants = true) { }, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (stats.value == null && stats.loading) {
                            SkeletonBox(Modifier.size(width = 36.dp, height = 20.dp))
                        } else {
                            val value = stats.value?.let { Formatters.number(figure.get(it), lang) } ?: stringResource(R.string.app_none)
                            Text(value, style = style.copy(fontWeight = FontWeight.SemiBold).merge(TabularFigures), modifier = Modifier.alignByBaseline())
                        }
                        Text(stringResource(label), style = style, color = siteColors.mutedText, modifier = Modifier.alignByBaseline())
                    }
                }
            }
        }
    }
}

/** Title of a part of the home page, with the text under it. */
@Composable
private fun SectionHead(title: String, subtitle: String, modifier: Modifier = Modifier, quiet: Color = siteColors.mutedText) {
    Column(modifier) {
        Text(title, style = MaterialTheme.typography.headlineLarge, modifier = Modifier.semantics { heading() })
        Text(subtitle, style = MaterialTheme.typography.lead, color = quiet, modifier = Modifier.padding(top = 12.dp))
    }
}

/** A list on the home page: its title, then the rows, or why there are none. */
private fun <T : Any> LazyListScope.section(
    name: String,
    list: Loaded<List<T>>,
    id: (T) -> String,
    head: @Composable () -> Unit,
    onRetry: () -> Unit,
    empty: @Composable () -> Unit,
    row: @Composable (T) -> Unit,
) {
    item("$name head") { Column(Modifier.gutter().padding(top = 64.dp, bottom = 36.dp)) { head() } }
    val rows = list.value.orEmpty()
    ruledItems(rows, { "$name ${id(it)}" }) { row(it) }
    if (rows.isEmpty()) {
        item("$name nothing") {
            when {
                list.value != null -> Column(Modifier.gutter()) { empty() }
                list.loading -> RowSkeletons()
                else -> ErrorState(onRetry, Modifier.gutter(), list.error)
            }
        }
    }
}

private fun LazyListScope.gap(name: String) = item("$name gap") { Spacer(Modifier.height(64.dp)) }

private fun LazyListScope.latestJobs(jobs: Loaded<List<Job>>, ref: ReferenceData, auth: AuthState, nav: Navigator, viewModel: HomeViewModel) {
    section(
        "jobs", jobs, Job::id, onRetry = viewModel::refresh,
        head = { SectionHead(stringResource(R.string.home_latest_title), stringResource(R.string.home_latest_subtitle)) },
        empty = {
            EmptyState(stringResource(R.string.home_latest_empty), icon = Lucide.Briefcase) {
                XnButton(stringResource(R.string.jobs_post), onClick = { nav.postJob(auth) })
            }
        },
    ) { JobCard(it, ref, onClick = { nav.open(JobDetailRoute(it.id)) }) }
    gap("jobs")
}

private fun Navigator.postJob(auth: AuthState) = when {
    auth.user == null -> open(SignupRoute(employer = true))
    auth.role == Role.Employer -> open(JobFormRoute())
    else -> openTab(DashboardRoute)
}

private fun LazyListScope.latestWorkers(workers: Loaded<List<WorkerSummary>>, ref: ReferenceData, nav: Navigator, viewModel: HomeViewModel) {
    section(
        "workers", workers, WorkerSummary::id, onRetry = viewModel::refresh,
        head = { SectionHead(stringResource(R.string.home_featured_title), stringResource(R.string.home_featured_subtitle)) },
        empty = {
            EmptyState(stringResource(R.string.home_featured_empty), icon = Lucide.Users) {
                XnButton(stringResource(R.string.home_hero_ctaWorker), onClick = { nav.open(SignupRoute()) })
            }
        },
    ) { WorkerCard(it, ref, onClick = { nav.open(WorkerDetailRoute(it.id)) }, showBio = false) }
    gap("workers")
}

private const val TRADE_PLACEHOLDERS = 12
private const val SUBTLE = 0.65f
private const val TRADE_LINE = 0.2f
private const val PLACEHOLDER = 0.1f

/** Every trade with its number of workers and open jobs (TradeIndex.tsx). */
private fun LazyListScope.tradeIndex(trades: List<Trade>, counts: List<TradeCount>?, lang: AppLanguage, nav: Navigator) {
    item("trades head") {
        DeepBand {
            SectionHead(
                stringResource(R.string.home_trades_title), stringResource(R.string.home_trades_subtitle),
                Modifier.gutter().padding(top = 64.dp, bottom = 36.dp), quiet = QuietWhite,
            )
            Hairline(Modifier.gutter(), Color.White.copy(alpha = TRADE_LINE))
        }
    }
    items(trades, key = { "trade ${it.id}" }, contentType = { "trade" }) { trade ->
        val count = counts?.firstOrNull { it.tradeId == trade.id }
        DeepBand {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(role = SemanticsRole.Button) { nav.openTab(WorkersRoute(trade = trade.id), fresh = true) }
                    .gutter()
                    .padding(vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    trade.localName(lang), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Medium),
                    modifier = Modifier.weight(1f).alignByBaseline(),
                )
                Text(
                    dotted(
                        pluralStringResource(R.plurals.jobs_workersNeeded, count?.workers?.toInt() ?: 0, count?.workers?.toInt() ?: 0),
                        pluralStringResource(R.plurals.jobs_count, count?.openJobs?.toInt() ?: 0, count?.openJobs?.toInt() ?: 0),
                    ),
                    style = MaterialTheme.typography.bodyMedium.merge(TabularFigures),
                    color = Color.White.copy(alpha = SUBTLE),
                    modifier = Modifier.alignByBaseline(),
                )
            }
            Hairline(Modifier.gutter(), Color.White.copy(alpha = TRADE_LINE))
        }
    }
    item("trades end") {
        DeepBand {
            if (trades.isEmpty()) {
                repeat(TRADE_PLACEHOLDERS) {
                    Spacer(
                        Modifier.gutter().padding(vertical = 14.dp).fillMaxWidth().height(28.dp)
                            .background(Color.White.copy(alpha = PLACEHOLDER), MaterialTheme.shapes.small),
                    )
                }
            }
            Spacer(Modifier.height(64.dp))
        }
    }
}

/** Why it can be trusted: only what the platform really enforces. */
@Composable
private fun Trust() {
    val facts = listOf(
        R.string.home_trust_t1Title to R.string.home_trust_t1Text,
        R.string.home_trust_t2Title to R.string.home_trust_t2Text,
        R.string.home_trust_t3Title to R.string.home_trust_t3Text,
        R.string.home_trust_t4Title to R.string.home_trust_t4Text,
    )
    Column(Modifier.background(siteColors.muted).gutter().padding(vertical = 64.dp)) {
        SitePhoto(R.drawable.photo_trust, Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(MaterialTheme.shapes.medium))
        Text(
            stringResource(R.string.home_trust_title), style = MaterialTheme.typography.headlineLarge,
            modifier = Modifier.padding(top = 40.dp).semantics { heading() },
        )
        Text(
            stringResource(R.string.home_trust_text), style = MaterialTheme.typography.lead, color = siteColors.mutedText,
            modifier = Modifier.padding(top = 16.dp, bottom = 32.dp),
        )
        facts.forEach { (title, text) ->
            Hairline()
            TitleAndText(stringResource(title), stringResource(text), Modifier.padding(vertical = 20.dp))
        }
        Hairline()
    }
}

@Composable
private fun TitleAndText(title: String, text: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Text(text, style = MaterialTheme.typography.reading, color = siteColors.mutedText, modifier = Modifier.padding(top = 4.dp))
    }
}

private val WorkerSteps = listOf(
    R.string.home_how_w1Title to R.string.home_how_w1Text,
    R.string.home_how_w2Title to R.string.home_how_w2Text,
    R.string.home_how_w3Title to R.string.home_how_w3Text,
)
private val EmployerSteps = listOf(
    R.string.home_how_e1Title to R.string.home_how_e1Text,
    R.string.home_how_e2Title to R.string.home_how_e2Text,
    R.string.home_how_e3Title to R.string.home_how_e3Text,
)

/** The same three steps, seen from both sides. */
@Composable
private fun HowItWorks(signedIn: Boolean, lang: AppLanguage, nav: Navigator) {
    Column(Modifier.gutter().padding(vertical = 64.dp)) {
        SectionHead(stringResource(R.string.home_how_title), stringResource(R.string.home_how_subtitle), Modifier.padding(bottom = 36.dp))
        Steps(stringResource(R.string.home_how_workerTitle), WorkerSteps, stringResource(R.string.home_how_workerCta), lang) {
            if (signedIn) nav.openTab(JobsRoute()) else nav.open(SignupRoute())
        }
        Spacer(Modifier.height(48.dp))
        Steps(stringResource(R.string.home_how_employerTitle), EmployerSteps, stringResource(R.string.home_how_employerCta), lang) {
            if (signedIn) nav.openTab(WorkersRoute()) else nav.open(SignupRoute(employer = true))
        }
    }
}

@Composable
private fun Steps(title: String, steps: List<Pair<Int, Int>>, button: String, lang: AppLanguage, onClick: () -> Unit) {
    Column {
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 12.dp).semantics { heading() })
        Spacer(Modifier.fillMaxWidth().height(2.dp).background(siteColors.foreground))
        steps.forEachIndexed { i, (stepTitle, text) ->
            if (i > 0) Hairline()
            Row(Modifier.padding(vertical = 20.dp)) {
                Text(
                    Formatters.number(i + 1L, lang), style = MaterialTheme.typography.titleSmall.merge(TabularFigures), color = siteColors.mutedText,
                    modifier = Modifier.width(36.dp),
                )
                TitleAndText(stringResource(stepTitle), stringResource(text), Modifier.weight(1f))
            }
        }
        XnButton(button, onClick, Modifier.padding(top = 12.dp), kind = ButtonKind.Outline, trailingIcon = Lucide.ArrowRight)
    }
}

private fun LazyListScope.latestTenders(tenders: Loaded<List<Tender>>, ref: ReferenceData, nav: Navigator, viewModel: HomeViewModel) {
    item("tenders line") { Hairline() }
    section(
        "tenders", tenders, Tender::id, onRetry = viewModel::refresh,
        head = {
            SectionHead(stringResource(R.string.home_tenders_title), stringResource(R.string.home_tenders_text))
            XnButton(stringResource(R.string.tenders_post), { nav.open(TenderNewRoute) }, Modifier.padding(top = 20.dp), size = ButtonSize.Large)
        },
        empty = {
            EmptyState(stringResource(R.string.tenders_empty), icon = Lucide.FileText, description = stringResource(R.string.tenders_emptyText))
        },
    ) { TenderCard(it, ref, onClick = { nav.open(TenderDetailRoute(it.id)) }) }
    if (!tenders.value.isNullOrEmpty()) {
        item("tenders all") {
            XnButton(
                stringResource(R.string.tenders_browse), { nav.openTab(TendersRoute) }, Modifier.gutter().padding(top = 16.dp),
                kind = ButtonKind.Link, size = ButtonSize.Large, trailingIcon = Lucide.ArrowRight,
            )
        }
    }
    gap("tenders")
}

/** The last call to join, resting on the footer. */
@Composable
private fun ClosingCall(signedIn: Boolean, nav: Navigator) {
    DeepBand {
        Column(Modifier.gutter().padding(vertical = 64.dp)) {
            Text(stringResource(R.string.home_cta_title), style = MaterialTheme.typography.headlineLarge, modifier = Modifier.semantics { heading() })
            Text(stringResource(R.string.home_cta_text), style = MaterialTheme.typography.lead, color = QuietWhite, modifier = Modifier.padding(top = 16.dp))
            Row(
                Modifier.padding(top = 32.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(28.dp),
            ) {
                XnButton(
                    stringResource(if (signedIn) R.string.nav_dashboard else R.string.home_cta_button),
                    { if (signedIn) nav.openTab(DashboardRoute) else nav.open(SignupRoute()) },
                    Modifier.weight(1f, fill = false), kind = ButtonKind.Accent, size = ButtonSize.Large,
                )
                XnButton(
                    stringResource(R.string.home_cta_learn), { nav.open(AboutRoute) },
                    kind = ButtonKind.Link, size = ButtonSize.Large, contentColor = Color.White,
                )
            }
        }
        SitePhoto(R.drawable.photo_cta, Modifier.fillMaxWidth().aspectRatio(4f / 3f), Alignment.TopCenter)
        Hairline(color = WhiteLine)
    }
}
