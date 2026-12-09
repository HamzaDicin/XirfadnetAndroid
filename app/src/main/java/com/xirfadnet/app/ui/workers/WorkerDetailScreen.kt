package com.xirfadnet.app.ui.workers

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.core.ui.Loadable
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.model.ContactInfo
import com.xirfadnet.app.data.model.ReportTarget
import com.xirfadnet.app.data.model.Review
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.data.model.WorkerDetail
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.ui.components.AvailabilityBadge
import com.xirfadnet.app.ui.components.Avatar
import com.xirfadnet.app.ui.components.CardSkeletons
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.ErrorState
import com.xirfadnet.app.ui.components.Intents
import com.xirfadnet.app.ui.components.MetaItem
import com.xirfadnet.app.ui.components.Pill
import com.xirfadnet.app.ui.components.RatingStars
import com.xirfadnet.app.ui.components.SkeletonBox
import com.xirfadnet.app.ui.components.Tone
import com.xirfadnet.app.ui.components.VerifiedIcon
import com.xirfadnet.app.ui.components.XnCard
import com.xirfadnet.app.ui.components.accentText
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.components.money
import com.xirfadnet.app.ui.components.whatsappLink
import com.xirfadnet.app.ui.messages.StartChat
import com.xirfadnet.app.ui.messages.rememberStartChat
import com.xirfadnet.app.ui.report.ReportButton
import com.xirfadnet.app.ui.theme.LocalExtraColors
import com.xirfadnet.app.ui.theme.Navy

data class WorkerDetailActions(
    val back: () -> Unit,
    val login: () -> Unit,
    val editProfile: () -> Unit,
    val message: (String) -> Unit,
    /** Opens a conversation by id. */
    val chat: (String) -> Unit,
)

@Composable
fun WorkerDetailScreen(actions: WorkerDetailActions, viewModel: WorkerDetailViewModel = hiltViewModel()) {
    val worker by viewModel.worker.collectAsStateWithLifecycle()
    val reviews by viewModel.reviews.collectAsStateWithLifecycle()
    val auth by viewModel.auth.collectAsStateWithLifecycle()
    val contact by viewModel.contact.collectAsStateWithLifecycle()
    val favourite by viewModel.favourite.collectAsStateWithLifecycle()
    val ref by viewModel.reference.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val added = stringResource(R.string.favourites_added)
    val removed = stringResource(R.string.favourites_removed)
    val startChat = rememberStartChat(actions.chat, actions.message)
    LaunchedEffect(viewModel) {
        viewModel.events.collect { e ->
            val text = when (e) {
                is FavouriteEvent.Changed -> if (e.added) added else removed
                is FavouriteEvent.Failed -> e.error.message.resolve(context)
            }
            actions.message(text)
        }
    }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        when (val w = worker) {
            Loadable.Loading -> {
                SkeletonBox(Modifier.fillMaxWidth().height(160.dp))
                SkeletonBox(Modifier.fillMaxWidth().height(240.dp))
            }
            is Loadable.Failed -> ErrorState(viewModel::load, error = w.error)
            is Loadable.Ready -> {
                val value = w.value
                if (value == null) {
                    EmptyState(stringResource(R.string.workers_notFound), icon = Icons.Outlined.Groups, action = {
                        Button(onClick = actions.back) { Text(stringResource(R.string.workers_backToList)) }
                    })
                } else {
                    val signedIn = auth as? AuthState.SignedIn
                    ProfileCard(value, ref, signedIn, contact, favourite, viewModel::toggleFavourite, actions, startChat)
                    Reviews(reviews, viewModel::loadReviews)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        val shareTitle = stringResource(R.string.app_share)
                        TextButton(onClick = { Intents.share(context, value.summary.fullName, viewModel.shareUrl, shareTitle) }) {
                            Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text(shareTitle, modifier = Modifier.padding(start = 6.dp))
                        }
                        Spacer(Modifier.weight(1f))
                        if (signedIn?.userId != value.summary.id) {
                            val sent = stringResource(R.string.report_sent)
                            ReportButton(ReportTarget.User, value.summary.id, signedIn != null, actions.login) { actions.message(sent) }
                        }
                    }
                }
            }
        }
    }
}

@Suppress("LongParameterList") // one card, many independent pieces of state
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileCard(
    detail: WorkerDetail,
    ref: ReferenceData,
    viewer: AuthState.SignedIn?,
    contact: ContactInfo?,
    favourite: Boolean?,
    onToggleFavourite: () -> Unit,
    actions: WorkerDetailActions,
    startChat: StartChat,
) {
    val w = detail.summary
    val lang = currentLanguage()
    val context = LocalContext.current
    val isMe = viewer?.userId == w.id
    var photo by rememberSaveable { mutableStateOf<String?>(null) }
    XnCard(padding = 0.dp) {
        Box(Modifier.fillMaxWidth().height(96.dp).background(Brush.horizontalGradient(listOf(Navy, Color(0xFF1450B4)))))
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 20.dp)) {
            Avatar(
                w.avatarUrl,
                w.fullName,
                96.dp,
                Modifier.offset(y = (-48).dp).border(4.dp, MaterialTheme.colorScheme.surface, CircleShape),
            )
            Column(Modifier.offset(y = (-36).dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(w.fullName, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
                    if (w.isVerified) VerifiedIcon(size = 20.dp)
                }
                Text(ref.tradeName(w.mainTradeId, lang).ifEmpty { stringResource(R.string.workers_noTrade) },
                    style = MaterialTheme.typography.titleSmall, color = accentText())
                RatingStars(w.avgRating, lang, count = w.reviewCount)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    if (w.locationId != null) MetaItem(Icons.Outlined.Place, ref.locationName(w.locationId, lang))
                    MetaItem(Icons.Outlined.WorkOutline, pluralStringResource(R.plurals.workers_yearsExp, w.yearsExperience, w.yearsExperience))
                }
                Spacer(Modifier.height(8.dp))
                val onChat: (() -> Unit)? = if (startChat.busy) null else ({ startChat.start(w.id, null) })
                ContactActions(w.fullName, isMe, viewer, contact, favourite, onToggleFavourite, actions, onChat)
            }
            Column(Modifier.offset(y = (-20).dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Section(stringResource(R.string.workers_about)) {
                    Text(w.bio.ifBlank { stringResource(R.string.workers_noBio) }, style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                val secondary = w.tradeIds.filter { it != w.mainTradeId }
                if (secondary.isNotEmpty()) {
                    Section(stringResource(R.string.workers_otherTrades)) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            secondary.forEach { Pill(ref.tradeName(it, lang), Tone.Muted) }
                        }
                    }
                }
                Section(stringResource(R.string.workers_portfolio)) {
                    if (detail.extras.portfolioPhotos.isEmpty()) {
                        Text(stringResource(R.string.workers_noPortfolio), style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        PhotoGrid(detail.extras.portfolioPhotos) { photo = it }
                    }
                }
                RateCard(detail, viewer != null && !isMe, contact) { Intents.dial(context, it) }
                if (detail.extras.certificates.isNotEmpty()) Certificates(detail)
                Text(stringResource(R.string.workers_memberSince, Formatters.monthYear(w.createdAt, lang)), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    photo?.let { PhotoViewer(it) { photo = null } }
}

@Suppress("LongParameterList")
@Composable
private fun ContactActions(
    name: String,
    isMe: Boolean,
    viewer: AuthState.SignedIn?,
    contact: ContactInfo?,
    favourite: Boolean?,
    onToggleFavourite: () -> Unit,
    actions: WorkerDetailActions,
    onChat: (() -> Unit)?,
) {
    val context = LocalContext.current
    val extra = LocalExtraColors.current
    when {
        isMe -> OutlinedButton(onClick = actions.editProfile, modifier = Modifier.heightIn(min = 48.dp)) {
            Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(stringResource(R.string.nav_editProfile), modifier = Modifier.padding(start = 6.dp))
        }
        viewer?.profile?.role == Role.Employer -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            val wa = contact?.whatsapp?.takeIf { it.isNotBlank() } ?: contact?.phone?.takeIf { it.isNotBlank() }
            val waText = stringResource(R.string.workers_waText, name)
            Button(
                onClick = { onChat?.invoke() },
                enabled = onChat != null,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Icon(Icons.AutoMirrored.Outlined.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.workers_message), modifier = Modifier.padding(start = 6.dp))
            }
            if (wa != null) {
                Button(
                    onClick = { Intents.open(context, whatsappLink(wa, waText).toUri()) },
                    colors = ButtonDefaults.buttonColors(containerColor = extra.success, contentColor = Color.White),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.app_whatsapp)) }
            }
            if (favourite != null) {
                IconToggleButton(checked = favourite, onCheckedChange = { onToggleFavourite() }) {
                    Icon(
                        if (favourite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = stringResource(if (favourite) R.string.favourites_remove else R.string.favourites_add),
                        tint = if (favourite) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        viewer == null -> Button(
            onClick = actions.login,
            colors = ButtonDefaults.buttonColors(containerColor = extra.accent, contentColor = extra.onAccent),
            modifier = Modifier.heightIn(min = 48.dp),
        ) { Text(stringResource(R.string.workers_loginToContact)) }
        else -> Unit
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
        content()
    }
}

private const val GRID_COLUMNS = 3

@Composable
private fun PhotoGrid(photos: List<String>, onOpen: (String) -> Unit) {
    val description = stringResource(R.string.app_enlargePhoto)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        photos.chunked(GRID_COLUMNS).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { url ->
                    AsyncImage(
                        model = url,
                        contentDescription = description,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .clip(MaterialTheme.shapes.small)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { onOpen(url) },
                    )
                }
                repeat(GRID_COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
fun PhotoViewer(url: String, onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            AsyncImage(
                model = url,
                contentDescription = stringResource(R.string.workers_portfolioPhoto),
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
            IconButton(onClick = onClose, modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)) {
                Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.common_close), tint = Color.White)
            }
        }
    }
}

@Composable
private fun RateCard(detail: WorkerDetail, showPhone: Boolean, contact: ContactInfo?, onCall: (String) -> Unit) {
    val w = detail.summary
    val lang = currentLanguage()
    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(stringResource(R.string.workers_dailyRate), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            w.dailyRate?.let { money(it, lang, perDay = true) } ?: stringResource(R.string.workers_rateOnRequest),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )
        AvailabilityBadge(w.availability)
        val phone = contact?.phone?.takeIf { it.isNotBlank() }
        if (showPhone && phone != null) {
            TextButton(onClick = { onCall(phone) }, modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(Icons.Outlined.Call, contentDescription = stringResource(R.string.app_call), modifier = Modifier.size(18.dp))
                Text(phone, modifier = Modifier.padding(start = 6.dp), style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr))
            }
        }
    }
}

@Composable
private fun Certificates(detail: WorkerDetail) {
    val extra = LocalExtraColors.current
    Column(
        Modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Outlined.WorkspacePremium, contentDescription = null, tint = extra.accent, modifier = Modifier.size(18.dp))
            Text(stringResource(R.string.workers_certificates), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        }
        detail.extras.certificates.forEach { c ->
            Column {
                Text(c.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                val sub = listOfNotNull(c.issuer?.takeIf { it.isNotBlank() }, c.year?.toString()).joinToString(" · ")
                if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun Reviews(reviews: Loadable<List<Review>>, onRetry: () -> Unit) {
    val lang = currentLanguage()
    val extra = LocalExtraColors.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Outlined.Star, contentDescription = null, tint = extra.accent)
        Text(stringResource(R.string.reviews_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
            modifier = Modifier.semantics { heading() })
    }
    when (reviews) {
        Loadable.Loading -> CardSkeletons(count = 1)
        is Loadable.Failed -> ErrorState(onRetry, error = reviews.error)
        is Loadable.Ready -> if (reviews.value.isEmpty()) {
            EmptyState(stringResource(R.string.reviews_empty), icon = Icons.Outlined.Star)
        } else {
            reviews.value.forEach { r ->
                XnCard {
                    Row {
                        Avatar(r.employer?.avatarUrl, r.employer?.fullName ?: "?", 36.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(r.employer?.fullName.orEmpty(), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f))
                                Text(Formatters.date(r.createdAt, lang), style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            RatingStars(r.rating.toDouble(), lang)
                            r.job?.title?.takeIf { it.isNotBlank() }?.let {
                                Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (r.comment.isNotBlank()) Text(r.comment, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}
