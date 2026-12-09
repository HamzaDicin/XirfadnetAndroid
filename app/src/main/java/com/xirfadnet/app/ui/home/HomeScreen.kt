package com.xirfadnet.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Assignment
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Handshake
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.core.i18n.localName
import com.xirfadnet.app.core.ui.Loadable
import com.xirfadnet.app.data.model.TradeCount
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.ui.components.CardSkeletons
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.ErrorState
import com.xirfadnet.app.ui.components.IconTile
import com.xirfadnet.app.ui.components.JobCard
import com.xirfadnet.app.ui.components.LocationPicker
import com.xirfadnet.app.ui.components.SectionHeader
import com.xirfadnet.app.ui.components.SkeletonBox
import com.xirfadnet.app.ui.components.TenderCard
import com.xirfadnet.app.ui.components.TradePicker
import com.xirfadnet.app.ui.components.WorkerCard
import com.xirfadnet.app.ui.components.XnCard
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.components.tradeIcon
import com.xirfadnet.app.ui.theme.LocalExtraColors
import com.xirfadnet.app.ui.theme.Navy
import com.xirfadnet.app.ui.theme.Orange

/** Where the home page's buttons lead. */
data class HomeActions(
    val search: (workers: Boolean, tradeId: Int?, locationId: Int?) -> Unit,
    val signup: (employer: Boolean) -> Unit,
    val dashboard: () -> Unit,
    val job: (String) -> Unit,
    val worker: (String) -> Unit,
    val tender: (String) -> Unit,
    val allJobs: () -> Unit,
    val allWorkers: () -> Unit,
    val allTenders: () -> Unit,
    val postTender: () -> Unit,
    val postJob: () -> Unit,
    val about: () -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(signedIn: Boolean, actions: HomeActions, viewModel: HomeViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val ref by viewModel.reference.collectAsStateWithLifecycle()
    val lang = currentLanguage()
    PullToRefreshBox(state.refreshing, onRefresh = viewModel::pull, modifier = Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            item { Hero(signedIn, ref, lang, actions) }
            item { Stats(state.stats, lang, Modifier.padding(horizontal = 16.dp)) }
            item { HowItWorks(signedIn, actions, Modifier.padding(horizontal = 16.dp)) }
            item { PopularTrades(ref, state.tradeCounts, lang, onTrade = { actions.search(true, it, null) }) }
            section(
                title = { SectionHeader(stringResource(R.string.home_featured_title), subtitle = stringResource(R.string.home_featured_subtitle),
                    action = { ViewAll(actions.allWorkers) }) },
                data = state.featured,
                onRetry = viewModel::loadFeatured,
                empty = {
                    EmptyState(stringResource(R.string.home_featured_empty), icon = Icons.Outlined.Groups, action = {
                        Button(onClick = { actions.signup(false) }) { Text(stringResource(R.string.home_hero_ctaWorker)) }
                    })
                },
            ) { w -> WorkerCard(w, ref, onClick = { actions.worker(w.id) }) }
            section(
                title = { SectionHeader(stringResource(R.string.home_latest_title), subtitle = stringResource(R.string.home_latest_subtitle),
                    action = { ViewAll(actions.allJobs) }) },
                data = state.jobs,
                onRetry = viewModel::loadJobs,
                empty = {
                    EmptyState(stringResource(R.string.home_latest_empty), icon = Icons.Outlined.WorkOutline, action = {
                        Button(onClick = actions.postJob) { Text(stringResource(R.string.jobs_post)) }
                    })
                },
            ) { j -> JobCard(j, ref, onClick = { actions.job(j.id) }) }
            item { TendersIntro(actions, Modifier.padding(horizontal = 16.dp)) }
            section(
                title = null,
                data = state.tenders,
                onRetry = viewModel::loadTenders,
                empty = { EmptyState(stringResource(R.string.tenders_empty), icon = Icons.Outlined.Description,
                    description = stringResource(R.string.tenders_emptyText)) },
            ) { t -> TenderCard(t, ref, onClick = { actions.tender(t.id) }) }
            item { CallToAction(signedIn, actions, Modifier.padding(horizontal = 16.dp)) }
        }
    }
}

@Composable
private fun ViewAll(onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Text(stringResource(R.string.common_viewAll))
        Spacer(Modifier.width(4.dp))
        Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
    }
}

/** Header, then skeletons / error / empty / the cards of a loaded list. */
private fun <T> LazyListScope.section(
    title: (@Composable () -> Unit)?,
    data: Loadable<List<T>>,
    onRetry: () -> Unit,
    empty: @Composable () -> Unit,
    card: @Composable (T) -> Unit,
) {
    val pad = Modifier.padding(horizontal = 16.dp)
    title?.let { item { Box(pad) { it() } } }
    when (data) {
        Loadable.Loading -> item { CardSkeletons(modifier = pad) }
        is Loadable.Failed -> item { ErrorState(onRetry, pad, data.error) }
        is Loadable.Ready -> if (data.value.isEmpty()) item { Box(pad) { empty() } } else items(data.value) { Box(pad) { card(it) } }
    }
}

@Composable
private fun Hero(signedIn: Boolean, ref: ReferenceData, lang: AppLanguage, actions: HomeActions) {
    var workers by rememberSaveable { mutableStateOf(false) }
    var trade by rememberSaveable { mutableStateOf<Int?>(null) }
    var location by rememberSaveable { mutableStateOf<Int?>(null) }
    Column(
        Modifier
            .fillMaxWidth()
            .background(Brush.linearGradient(listOf(Navy, Color(0xFF0D3A8A), Navy)))
            .padding(horizontal = 16.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.1f)).padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(Icons.Outlined.Shield, contentDescription = null, tint = Orange, modifier = Modifier.size(14.dp))
            Text(stringResource(R.string.home_hero_badge), style = MaterialTheme.typography.labelMedium, color = Color.White)
        }
        Text(
            buildAnnotatedString {
                append(stringResource(R.string.home_hero_title))
                append(" ")
                withStyle(SpanStyle(color = Orange)) { append(stringResource(R.string.home_hero_titleAccent)) }
            },
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            modifier = Modifier.semantics { heading() },
        )
        Text(stringResource(R.string.home_hero_subtitle), style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = 0.85f))
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    SegmentedButton(selected = !workers, onClick = { workers = false }, shape = SegmentedButtonDefaults.itemShape(0, 2)) {
                        Text(stringResource(R.string.home_hero_findJob))
                    }
                    SegmentedButton(selected = workers, onClick = { workers = true }, shape = SegmentedButtonDefaults.itemShape(1, 2)) {
                        Text(stringResource(R.string.home_hero_findWorker))
                    }
                }
                TradePicker(ref.trades, trade, { trade = it }, lang, Modifier.fillMaxWidth())
                LocationPicker(ref.locations, location, { location = it }, lang, Modifier.fillMaxWidth())
                Button(
                    onClick = { actions.search(workers, trade, location) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = LocalExtraColors.current.accent, contentColor = LocalExtraColors.current.onAccent),
                ) {
                    Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.common_search))
                }
            }
        }
        if (!signedIn) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HeroOutline(stringResource(R.string.home_hero_ctaWorker), Modifier.weight(1f)) { actions.signup(false) }
                HeroOutline(stringResource(R.string.home_hero_ctaEmployer), Modifier.weight(1f)) { actions.signup(true) }
            }
        }
    }
}

@Composable
private fun HeroOutline(text: String, modifier: Modifier, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White.copy(alpha = 0.1f), contentColor = Color.White),
        border = ButtonDefaults.outlinedButtonBorder(enabled = true).copy(brush = androidx.compose.ui.graphics.SolidColor(Color.White.copy(alpha = 0.3f))),
    ) { Text(text) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Stats(stats: Loadable<com.xirfadnet.app.data.model.PublicStats>, lang: AppLanguage, modifier: Modifier) {
    val s = stats.valueOrNull
    val items = listOf(
        Triple(Icons.Outlined.Groups, R.string.home_stats_workers, s?.workers),
        Triple(Icons.Outlined.WorkOutline, R.string.home_stats_openJobs, s?.openJobs),
        Triple(Icons.Outlined.Verified, R.string.home_stats_verified, s?.verifiedWorkers),
        Triple(Icons.Outlined.Handshake, R.string.home_stats_completed, s?.completedJobs),
    )
    XnCard(modifier) {
        FlowRow(maxItemsInEachRow = 2, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            items.forEach { (icon, label, value) ->
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    IconTile(icon, accent = false)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        if (stats is Loadable.Loading) {
                            SkeletonBox(Modifier.size(width = 48.dp, height = 22.dp))
                        } else {
                            Text(Formatters.number(value ?: 0, lang), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        }
                        Text(stringResource(label), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2)
                    }
                }
            }
        }
    }
}

@Composable
private fun HowItWorks(signedIn: Boolean, actions: HomeActions, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeader(stringResource(R.string.home_how_title), subtitle = stringResource(R.string.home_how_subtitle))
        HowCard(
            title = R.string.home_how_workerTitle,
            steps = listOf(
                Triple(Icons.Outlined.PersonAdd, R.string.home_how_w1Title, R.string.home_how_w1Text),
                Triple(Icons.Outlined.Search, R.string.home_how_w2Title, R.string.home_how_w2Text),
                Triple(Icons.Outlined.Star, R.string.home_how_w3Title, R.string.home_how_w3Text),
            ),
            accent = true,
            cta = R.string.home_how_workerCta,
            onCta = { if (signedIn) actions.allJobs() else actions.signup(false) },
        )
        HowCard(
            title = R.string.home_how_employerTitle,
            steps = listOf(
                Triple(Icons.Outlined.Assignment, R.string.home_how_e1Title, R.string.home_how_e1Text),
                Triple(Icons.Outlined.Groups, R.string.home_how_e2Title, R.string.home_how_e2Text),
                Triple(Icons.Outlined.Forum, R.string.home_how_e3Title, R.string.home_how_e3Text),
            ),
            accent = false,
            cta = R.string.home_how_employerCta,
            onCta = { if (signedIn) actions.allWorkers() else actions.signup(true) },
        )
    }
}

@Composable
private fun HowCard(title: Int, steps: List<Triple<ImageVector, Int, Int>>, accent: Boolean, cta: Int, onCta: () -> Unit) {
    val extra = LocalExtraColors.current
    XnCard(padding = 20.dp) {
        Text(stringResource(title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
        Spacer(Modifier.height(14.dp))
        steps.forEachIndexed { i, (icon, t, d) ->
            Row(Modifier.padding(bottom = 14.dp)) {
                IconTile(icon, accent = accent)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text("${i + 1}. " + stringResource(t), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                    Text(stringResource(d), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Button(
            onClick = onCta,
            modifier = Modifier.heightIn(min = 48.dp),
            colors = if (accent) ButtonDefaults.buttonColors(containerColor = extra.accent, contentColor = extra.onAccent) else ButtonDefaults.buttonColors(),
        ) {
            Text(stringResource(cta))
            Spacer(Modifier.width(6.dp))
            Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PopularTrades(ref: ReferenceData, counts: Map<Int, TradeCount>, lang: AppLanguage, onTrade: (Int) -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SectionHeader(stringResource(R.string.home_trades_title), subtitle = stringResource(R.string.home_trades_subtitle))
        val trades = popularTrades(ref.trades, counts)
        FlowRow(maxItemsInEachRow = 2, horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (trades.isEmpty()) {
                repeat(POPULAR_PLACEHOLDERS) { SkeletonBox(Modifier.weight(1f).height(72.dp)) }
            }
            trades.forEach { t ->
                val c = counts[t.id]
                XnCard(Modifier.weight(1f), padding = 12.dp, onClick = { onTrade(t.id) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(40.dp).clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center,
                        ) { Icon(tradeIcon(t.icon), contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(20.dp)) }
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(t.localName(lang), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            Text(
                                stringResource(R.string.home_trades_counts, Formatters.number(c?.openJobs ?: 0, lang),
                                    Formatters.number(c?.workers ?: 0, lang)),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
            if (trades.size % 2 == 1) Spacer(Modifier.weight(1f))
        }
    }
}

private const val POPULAR_PLACEHOLDERS = 4

@Composable
private fun TendersIntro(actions: HomeActions, modifier: Modifier) {
    val extra = LocalExtraColors.current
    XnCard(modifier, padding = 20.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(Icons.Outlined.Description, size = 52.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.home_tenders_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() })
                Text(stringResource(R.string.home_tenders_text), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = actions.postTender,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = extra.accent, contentColor = extra.onAccent),
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.tenders_post))
            }
            OutlinedButton(onClick = actions.allTenders, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                Text(stringResource(R.string.common_viewAll))
            }
        }
    }
}

@Composable
private fun CallToAction(signedIn: Boolean, actions: HomeActions, modifier: Modifier) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .background(Brush.linearGradient(listOf(Orange, Color(0xFFF36F00))))
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.home_cta_title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Navy,
            modifier = Modifier.semantics { heading() })
        Text(stringResource(R.string.home_cta_text), style = MaterialTheme.typography.bodyLarge, color = Navy.copy(alpha = 0.85f))
        Button(
            onClick = { if (signedIn) actions.dashboard() else actions.signup(false) },
            colors = ButtonDefaults.buttonColors(containerColor = Navy, contentColor = Color.White),
            modifier = Modifier.heightIn(min = 48.dp),
        ) { Text(stringResource(if (signedIn) R.string.nav_dashboard else R.string.home_cta_button)) }
        OutlinedButton(
            onClick = actions.about,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Navy),
            modifier = Modifier.heightIn(min = 48.dp),
        ) { Text(stringResource(R.string.home_cta_learn)) }
    }
}
