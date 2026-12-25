package com.xirfadnet.app.ui.workers

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role as SemanticsRole
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.core.load.Loaded
import com.xirfadnet.app.core.result.ErrorKind
import com.xirfadnet.app.core.ui.ShowToasts
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.auth.role
import com.xirfadnet.app.data.auth.user
import com.xirfadnet.app.data.model.Certificate
import com.xirfadnet.app.data.model.ContactInfo
import com.xirfadnet.app.data.model.ReportTarget
import com.xirfadnet.app.data.model.Review
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.data.model.WorkerExtras
import com.xirfadnet.app.data.model.WorkerSummary
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.ui.components.AvailabilityBadge
import com.xirfadnet.app.ui.components.Avatar
import com.xirfadnet.app.ui.components.BackButton
import com.xirfadnet.app.ui.components.ButtonKind
import com.xirfadnet.app.ui.components.ButtonSize
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.ErrorState
import com.xirfadnet.app.ui.components.Hairline
import com.xirfadnet.app.ui.components.Intents
import com.xirfadnet.app.ui.components.PhotoGrid
import com.xirfadnet.app.ui.components.PhotoViewer
import com.xirfadnet.app.ui.components.RatingStars
import com.xirfadnet.app.ui.components.RefreshFailed
import com.xirfadnet.app.ui.components.RowList
import com.xirfadnet.app.ui.components.ScrollPage
import com.xirfadnet.app.ui.components.SectionTitle
import com.xirfadnet.app.ui.components.SkeletonBox
import com.xirfadnet.app.ui.components.VerifiedPill
import com.xirfadnet.app.ui.components.XnButton
import com.xirfadnet.app.ui.components.XnCard
import com.xirfadnet.app.ui.components.amountText
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.components.dotted
import com.xirfadnet.app.ui.components.gutter
import com.xirfadnet.app.ui.components.money
import com.xirfadnet.app.ui.components.whatsappLink
import com.xirfadnet.app.ui.messages.rememberStartChat
import com.xirfadnet.app.ui.navigation.LoginRoute
import com.xirfadnet.app.ui.navigation.Navigator
import com.xirfadnet.app.ui.navigation.ProfileEditRoute
import com.xirfadnet.app.ui.navigation.WorkersRoute
import com.xirfadnet.app.ui.report.ShareAndReport
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.TabularFigures
import com.xirfadnet.app.ui.theme.WhatsAppIcon
import com.xirfadnet.app.ui.theme.lead
import com.xirfadnet.app.ui.theme.reading
import com.xirfadnet.app.ui.theme.siteColors

/** A worker's public page (WorkerDetail.tsx). */
@Composable
fun WorkerDetailScreen(nav: Navigator, viewModel: WorkerDetailViewModel = hiltViewModel()) {
    val worker by viewModel.worker.collectAsStateWithLifecycle()
    val extras by viewModel.extras.collectAsStateWithLifecycle()
    val reviews by viewModel.reviews.collectAsStateWithLifecycle()
    val auth by viewModel.auth.collectAsStateWithLifecycle()
    val contact by viewModel.contact.collectAsStateWithLifecycle()
    val favourite by viewModel.favourite.collectAsStateWithLifecycle()
    val ref by viewModel.reference.collectAsStateWithLifecycle()
    ShowToasts(viewModel.messages, nav::say)
    ScrollPage(worker.loading, viewModel::refresh) {
        BackButton(nav::back, Modifier.gutter().padding(bottom = 8.dp))
        val value = worker.value
        Column(Modifier.gutter()) {
            when {
                value != null -> {
                    worker.error?.let { RefreshFailed(it, viewModel::refresh, Modifier.padding(bottom = 16.dp)) }
                    Head(value, ref, currentLanguage())
                    ContactBox(value, auth, contact, favourite, viewModel::toggleFavourite, nav)
                    Text(
                        stringResource(R.string.workers_memberSince, Formatters.monthYear(value.createdAt, currentLanguage())),
                        style = MaterialTheme.typography.bodyMedium, color = siteColors.mutedText, modifier = Modifier.padding(top = 20.dp),
                    )
                    ShareAndReport(
                        value.fullName, viewModel.shareUrl, ReportTarget.User, value.id, auth, mine = auth.user?.userId == value.id,
                        next = "/workers/${value.id}", nav, Modifier.padding(top = 4.dp),
                    )
                    Hairline(Modifier.padding(top = 24.dp, bottom = 40.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(48.dp)) {
                        About(value, ref, currentLanguage())
                        Portfolio(extras, viewModel::refresh)
                        extras.value?.certificates?.takeIf { it.isNotEmpty() }?.let { Certificates(it) }
                        Reviews(reviews, viewModel::refreshReviews)
                    }
                }
                worker.loading -> WorkerSkeleton()
                worker.error?.kind == ErrorKind.NotFound -> EmptyState(stringResource(R.string.workers_notFound), icon = Lucide.Users) {
                    XnButton(stringResource(R.string.workers_backToList), { nav.openTab(WorkersRoute()) })
                }
                else -> ErrorState(viewModel::refresh, error = worker.error)
            }
        }
    }
}

@Composable
private fun WorkerSkeleton() {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SkeletonBox(Modifier.size(96.dp))
        SkeletonBox(Modifier.fillMaxWidth(fraction = 0.66f).height(32.dp))
        SkeletonBox(Modifier.fillMaxWidth(fraction = 0.4f).height(20.dp))
        SkeletonBox(Modifier.fillMaxWidth().height(240.dp))
    }
}

@Composable
private fun Head(worker: WorkerSummary, ref: ReferenceData, lang: AppLanguage) {
    Avatar(worker.avatarUrl, worker.fullName, 96.dp)
    FlowRow(
        Modifier.padding(top = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(worker.fullName, style = MaterialTheme.typography.headlineLarge, modifier = Modifier.semantics { heading() })
        if (worker.isVerified) VerifiedPill()
    }
    Text(
        ref.tradeName(worker.mainTradeId, lang).ifEmpty { stringResource(R.string.workers_noTrade) },
        style = MaterialTheme.typography.lead, modifier = Modifier.padding(top = 8.dp),
    )
    Text(
        dotted(ref.locationName(worker.locationId, lang), pluralStringResource(R.plurals.workers_yearsExp, worker.yearsExperience, worker.yearsExperience)),
        style = MaterialTheme.typography.bodyLarge, color = siteColors.mutedText, modifier = Modifier.padding(top = 4.dp),
    )
    RatingStars(worker.avgRating, lang, Modifier.padding(top = 12.dp), count = worker.reviewCount, starSize = 16.dp)
}

/** Rate, availability and contact: the three things an employer decides on. */
@Composable
private fun ContactBox(
    worker: WorkerSummary,
    auth: AuthState,
    contact: ContactInfo?,
    favourite: Boolean?,
    onFavourite: () -> Unit,
    nav: Navigator,
) {
    val context = LocalContext.current
    val isMe = auth.user?.userId == worker.id
    XnCard(Modifier.padding(top = 40.dp), padding = 24.dp, filled = false) {
        Text(stringResource(R.string.workers_dailyRate), style = MaterialTheme.typography.bodySmall, color = siteColors.mutedText)
        if (worker.dailyRate != null) {
            Text(
                amountText(money(worker.dailyRate, currentLanguage()), stringResource(R.string.common_perDay), MaterialTheme.typography.headlineSmall),
                style = MaterialTheme.typography.headlineMedium.merge(TabularFigures), modifier = Modifier.padding(top = 4.dp),
            )
        } else {
            Text(stringResource(R.string.workers_rateOnRequest), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 4.dp))
        }
        AvailabilityBadge(worker.availability, Modifier.padding(top = 8.dp))
        val full = Modifier.fillMaxWidth()
        when {
            isMe -> XnButton(
                stringResource(R.string.nav_editProfile), { nav.open(ProfileEditRoute) }, full.padding(top = 20.dp),
                kind = ButtonKind.Outline, icon = Lucide.Pencil,
            )
            auth.role == Role.Employer -> Column(Modifier.padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                EmployerActions(worker, contact, favourite, onFavourite, nav)
            }
            auth == AuthState.SignedOut -> XnButton(
                stringResource(R.string.workers_loginToContact), { nav.open(LoginRoute(next = "/workers/${worker.id}")) }, full.padding(top = 20.dp),
                kind = ButtonKind.Accent, size = ButtonSize.Large,
            )
        }
        val phone = contact?.phone?.takeIf { it.isNotBlank() && !isMe }
        if (phone != null) {
            val call = stringResource(R.string.app_call) + " " + phone
            Hairline(Modifier.padding(top = 16.dp))
            Row(
                full.clickable(role = SemanticsRole.Button) { Intents.dial(context, phone) }.semantics { contentDescription = call }.heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            ) {
                Icon(Lucide.Phone, contentDescription = null, tint = siteColors.primary, modifier = Modifier.size(16.dp))
                Text(
                    phone, color = siteColors.primary,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium, textDirection = TextDirection.Ltr),
                )
            }
        }
    }
}

@Composable
private fun EmployerActions(worker: WorkerSummary, contact: ContactInfo?, favourite: Boolean?, onFavourite: () -> Unit, nav: Navigator) {
    val context = LocalContext.current
    val chat = rememberStartChat(nav)
    val full = Modifier.fillMaxWidth()
    XnButton(
        stringResource(R.string.workers_message), { chat.start(worker.id, null) }, full,
        kind = ButtonKind.Accent, icon = Lucide.MessageCircle, loading = chat.busy,
    )
    val number = contact?.whatsapp?.takeIf { it.isNotBlank() } ?: contact?.phone?.takeIf { it.isNotBlank() }
    if (number != null) {
        val hello = stringResource(R.string.workers_waText, worker.fullName)
        XnButton(
            stringResource(R.string.app_whatsapp), { Intents.open(context, whatsappLink(number, hello).toUri()) }, full,
            kind = ButtonKind.Outline, icon = WhatsAppIcon, iconTint = siteColors.success,
        )
    }
    if (favourite != null) {
        XnButton(
            stringResource(if (favourite) R.string.favourites_remove else R.string.favourites_add), onFavourite, full, kind = ButtonKind.Ghost,
            icon = if (favourite) Lucide.HeartFilled else Lucide.Heart, iconTint = if (favourite) siteColors.primary else siteColors.foreground,
        )
    }
}

private const val BODY = 0.85f

@Composable
private fun About(worker: WorkerSummary, ref: ReferenceData, lang: AppLanguage) {
    val others = worker.tradeIds.filter { it != worker.mainTradeId }.map { ref.tradeName(it, lang) }.filter { it.isNotEmpty() }
    Column {
        SectionTitle(stringResource(R.string.workers_about))
        Text(
            worker.bio.ifBlank { stringResource(R.string.workers_noBio) },
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, lineHeight = 27.sp),
            color = siteColors.foreground.copy(alpha = BODY),
            modifier = Modifier.padding(top = 12.dp),
        )
        if (others.isNotEmpty()) {
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = siteColors.mutedText)) {
                        append(stringResource(R.string.workers_otherTrades) + if (lang == AppLanguage.FR) "\u00a0: " else ": ")
                    }
                    append(others.joinToString(", "))
                },
                style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}

@Composable
private fun Portfolio(extras: Loaded<WorkerExtras>, onRetry: () -> Unit) {
    var open by rememberSaveable { mutableStateOf<Int?>(null) }
    val photos = extras.value?.portfolioPhotos
    Column {
        SectionTitle(stringResource(R.string.workers_portfolio), Modifier.padding(bottom = 16.dp))
        when {
            photos == null && extras.loading -> SkeletonBox(Modifier.fillMaxWidth().height(200.dp))
            photos == null -> ErrorState(onRetry, error = extras.error)
            photos.isEmpty() -> Quiet(stringResource(R.string.workers_noPortfolio))
            else -> PhotoGrid(photos, onOpen = { open = it })
        }
    }
    open?.let { first -> if (photos != null) PhotoViewer(photos, first.coerceAtMost(photos.lastIndex)) { open = null } }
}

@Composable
private fun Quiet(text: String) = Text(text, style = MaterialTheme.typography.bodyLarge, color = siteColors.mutedText)

@Composable
private fun Certificates(certificates: List<Certificate>) {
    Column {
        SectionTitle(stringResource(R.string.workers_certificates), Modifier.padding(bottom = 16.dp))
        RowList(certificates, lineInset = 0.dp) { c ->
            FlowRow(
                Modifier.fillMaxWidth().padding(vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(c.title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium), modifier = Modifier.padding(end = 24.dp))
                Text(dotted(c.issuer, c.year?.toString()), style = MaterialTheme.typography.bodyMedium, color = siteColors.mutedText)
            }
        }
    }
}

@Composable
private fun Reviews(reviews: Loaded<List<Review>>, onRetry: () -> Unit) {
    val lang = currentLanguage()
    val list = reviews.value
    Column {
        SectionTitle(stringResource(R.string.reviews_title), Modifier.padding(bottom = 16.dp))
        when {
            list == null && reviews.loading -> SkeletonBox(Modifier.fillMaxWidth().height(96.dp))
            list == null -> ErrorState(onRetry, error = reviews.error)
            list.isEmpty() -> Quiet(stringResource(R.string.reviews_empty))
            else -> RowList(list, lineInset = 0.dp) { ReviewRow(it, lang) }
        }
    }
}

@Composable
private fun ReviewRow(review: Review, lang: AppLanguage) {
    val small = MaterialTheme.typography.bodyMedium
    Column(Modifier.fillMaxWidth().padding(vertical = 24.dp)) {
        Text(review.employer?.fullName.orEmpty().ifBlank { stringResource(R.string.common_someone) }, style = MaterialTheme.typography.titleSmall)
        Text(Formatters.date(review.createdAt, lang), style = small, color = siteColors.mutedText, modifier = Modifier.padding(top = 2.dp))
        RatingStars(review.rating.toDouble(), lang, Modifier.padding(top = 12.dp))
        if (review.comment.isNotBlank()) Text(review.comment, style = MaterialTheme.typography.reading, modifier = Modifier.padding(top = 6.dp))
        review.job?.title?.takeIf { it.isNotBlank() }?.let {
            Text(it, style = small, color = siteColors.mutedText, modifier = Modifier.padding(top = 6.dp))
        }
    }
}
