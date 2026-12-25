package com.xirfadnet.app.ui.tenders

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.core.result.ErrorKind
import com.xirfadnet.app.core.ui.ShowToasts
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.auth.user
import com.xirfadnet.app.data.model.ReportTarget
import com.xirfadnet.app.data.model.TenderBid
import com.xirfadnet.app.data.model.TenderDetail
import com.xirfadnet.app.data.model.TenderStatus
import com.xirfadnet.app.ui.components.BackButton
import com.xirfadnet.app.ui.components.BadgeRow
import com.xirfadnet.app.ui.components.ButtonKind
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.ErrorState
import com.xirfadnet.app.ui.components.FactList
import com.xirfadnet.app.ui.components.FormErrors
import com.xirfadnet.app.ui.components.FormField
import com.xirfadnet.app.ui.components.Intents
import com.xirfadnet.app.ui.components.Part
import com.xirfadnet.app.ui.components.RefreshFailed
import com.xirfadnet.app.ui.components.ScrollPage
import com.xirfadnet.app.ui.components.SectionTitle
import com.xirfadnet.app.ui.components.SkeletonBox
import com.xirfadnet.app.ui.components.TenderStatusBadge
import com.xirfadnet.app.ui.components.TitledCard
import com.xirfadnet.app.ui.components.UserText
import com.xirfadnet.app.ui.components.WithFormErrors
import com.xirfadnet.app.ui.components.XnButton
import com.xirfadnet.app.ui.components.XnCard
import com.xirfadnet.app.ui.components.budgetText
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.components.dotted
import com.xirfadnet.app.ui.components.gutter
import com.xirfadnet.app.ui.components.money
import com.xirfadnet.app.ui.components.whatsappLink
import com.xirfadnet.app.ui.navigation.LoginRoute
import com.xirfadnet.app.ui.navigation.MyTendersRoute
import com.xirfadnet.app.ui.navigation.Navigator
import com.xirfadnet.app.ui.navigation.SignupRoute
import com.xirfadnet.app.ui.navigation.TendersRoute
import com.xirfadnet.app.ui.report.ShareAndReport
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.note
import com.xirfadnet.app.ui.theme.reading
import com.xirfadnet.app.ui.theme.siteColors

/** One tender and the reader's own quote for it (TenderDetail.tsx). */
@Composable
fun TenderDetailScreen(nav: Navigator, viewModel: TenderDetailViewModel = hiltViewModel()) {
    val tender by viewModel.tender.collectAsStateWithLifecycle()
    val auth by viewModel.auth.collectAsStateWithLifecycle()
    ShowToasts(viewModel.messages, nav::say)
    ScrollPage(tender.loading, viewModel::refresh) {
        BackButton(nav::back, Modifier.gutter().padding(bottom = 24.dp))
        val value = tender.value
        Column(Modifier.gutter()) {
            when {
                value != null -> {
                    tender.error?.let { RefreshFailed(it, viewModel::refresh, Modifier.padding(bottom = 16.dp)) }
                    TenderText(value, viewModel)
                    ShareAndReport(
                        value.title, viewModel.shareUrl, ReportTarget.Tender, value.id, auth, mine = value.isOf(auth),
                        next = value.link, nav, Modifier.padding(top = 40.dp),
                    )
                    Column(Modifier.padding(top = 40.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        ContactBox(value, auth, tender.loading)
                        QuoteBox(value, auth, viewModel, nav)
                    }
                }
                tender.loading -> {
                    SkeletonBox(Modifier.fillMaxWidth(fraction = 0.66f).height(32.dp))
                    SkeletonBox(Modifier.padding(top = 16.dp).fillMaxWidth().height(192.dp))
                }
                tender.error?.kind == ErrorKind.NotFound -> EmptyState(stringResource(R.string.tenders_notFound)) {
                    XnButton(stringResource(R.string.tenders_backToList), { nav.openTab(TendersRoute) })
                }
                else -> ErrorState(viewModel::refresh, error = tender.error)
            }
        }
    }
}

private val TenderDetail.link get() = "/tenders/$id"

private fun TenderDetail.isOf(auth: AuthState) = createdBy != null && createdBy == auth.user?.userId

@Composable
private fun TenderText(tender: TenderDetail, viewModel: TenderDetailViewModel) {
    val count by viewModel.count.collectAsStateWithLifecycle()
    val ref by viewModel.reference.collectAsStateWithLifecycle()
    val lang = currentLanguage()
    BadgeRow {
        TenderStatusBadge(tender.status)
        count.value?.let {
            Text(pluralStringResource(R.plurals.tenders_quotesCount, it, it), style = MaterialTheme.typography.bodyMedium, color = siteColors.mutedText)
        }
        if (!tender.isApproved) {
            Text("· " + stringResource(R.string.jobs_pendingApproval), style = MaterialTheme.typography.labelMedium, color = siteColors.mutedText)
        }
    }
    UserText(tender.title, MaterialTheme.typography.headlineLarge, Modifier.padding(top = 12.dp).semantics { heading() })
    Text(
        stringResource(R.string.jobs_posted, Formatters.timeAgo(tender.createdAt, lang)), Modifier.padding(top = 12.dp),
        style = MaterialTheme.typography.bodyLarge, color = siteColors.mutedText,
    )
    FactList(
        listOf(
            stringResource(R.string.tenders_budget) to budgetText(tender.budgetMin, tender.budgetMax, lang),
            stringResource(R.string.jobs_location) to ref.locationName(tender.locationId, lang).ifEmpty { stringResource(R.string.app_none) },
            stringResource(R.string.tenders_fTrade) to ref.tradeName(tender.tradeId, lang).ifEmpty { stringResource(R.string.tenders_anyTrade) },
            stringResource(R.string.tenders_fDeadline) to (tender.deadline?.let { Formatters.date(it, lang) } ?: stringResource(R.string.jobs_flexible)),
        ),
        Modifier.padding(top = 32.dp),
    )
    SectionTitle(stringResource(R.string.jobs_description), Modifier.padding(top = 36.dp), MaterialTheme.typography.titleLarge)
    UserText(tender.description, MaterialTheme.typography.reading, Modifier.padding(top = 12.dp), color = siteColors.bodyText)
}

/** Who has posted the tender; how to reach them is only told to people who are logged in. */
@Composable
private fun ContactBox(tender: TenderDetail, auth: AuthState, loading: Boolean) {
    val context = LocalContext.current
    XnCard {
        Text(stringResource(R.string.tenders_postedBy), style = MaterialTheme.typography.bodySmall, color = siteColors.mutedText)
        UserText(tender.contactName, MaterialTheme.typography.titleSmall, Modifier.padding(top = 2.dp))
        when {
            auth == AuthState.SignedOut -> Text(
                stringResource(R.string.tenders_loginForContact), Modifier.padding(top = 12.dp),
                style = MaterialTheme.typography.bodyMedium, color = siteColors.mutedText,
            )
            tender.contactPhone == null -> if (loading) SkeletonBox(Modifier.padding(top = 12.dp).fillMaxWidth().height(72.dp))
            else -> {
                Spacer(Modifier.height(8.dp))
                ContactLink(Lucide.Phone, tender.contactPhone, stringResource(R.string.app_call)) { Intents.dial(context, tender.contactPhone) }
                tender.contactEmail?.takeIf { it.isNotBlank() }?.let { address ->
                    ContactLink(Lucide.Mail, address, stringResource(R.string.fields_email)) { Intents.email(context, address) }
                }
                tender.whatsappNumber?.let { number ->
                    val text = stringResource(R.string.tenders_waText, tender.title)
                    XnButton(
                        stringResource(R.string.app_whatsapp), { Intents.open(context, whatsappLink(number, text).toUri()) },
                        Modifier.padding(top = 4.dp).fillMaxWidth(), kind = ButtonKind.Outline,
                    )
                }
            }
        }
    }
}

/** A phone number or an address that can be tapped; [action] is what screen readers say before it. */
@Composable
private fun ContactLink(icon: ImageVector, text: String, action: String, onClick: () -> Unit) {
    Row(
        Modifier.clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = "$action $text" }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, contentDescription = null, tint = siteColors.primary, modifier = Modifier.size(16.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr), color = siteColors.primary)
    }
}

/** What the reader can do: manage their own tender, send a quote, or first log in. */
@Composable
private fun QuoteBox(tender: TenderDetail, auth: AuthState, viewModel: TenderDetailViewModel, nav: Navigator) {
    when {
        tender.isOf(auth) -> XnCard {
            Text(stringResource(R.string.tenders_yourTender), style = MaterialTheme.typography.bodyMedium)
            XnButton(stringResource(R.string.tenders_manageMine), { nav.open(MyTendersRoute) }, Modifier.padding(top = 12.dp).fillMaxWidth())
        }
        tender.status != TenderStatus.Open -> QuietCard(stringResource(R.string.tenders_notOpen))
        auth == AuthState.SignedOut -> QuietCard(stringResource(R.string.tenders_loginToQuote)) {
            XnButton(
                stringResource(R.string.nav_signup), { nav.open(SignupRoute()) }, Modifier.padding(top = 16.dp).fillMaxWidth(), kind = ButtonKind.Accent,
            )
            // Logging in comes back to this tender
            XnButton(
                stringResource(R.string.nav_login), { nav.open(LoginRoute(next = tender.link)) }, Modifier.padding(top = 8.dp).fillMaxWidth(),
                kind = ButtonKind.Outline,
            )
        }
        else -> {
            val bidder by viewModel.bidder.collectAsStateWithLifecycle()
            Part(bidder, viewModel::refresh, { SkeletonBox(Modifier.fillMaxWidth().height(192.dp)) }) {
                if (it.allowed) QuoteCard(it.quote, viewModel) else QuietCard(stringResource(R.string.tenders_cannotQuote))
            }
        }
    }
}

@Composable
private fun QuietCard(text: String, more: @Composable () -> Unit = {}) = XnCard {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = siteColors.mutedText)
    more()
}

/** The form of the [quote]; there is one per person, which can be changed as long as the tender is open. */
@Composable
private fun QuoteCard(quote: TenderBid?, viewModel: TenderDetailViewModel) {
    val step by viewModel.step.collectAsStateWithLifecycle()
    val errors = remember { FormErrors() }
    TitledCard(stringResource(if (quote == null) R.string.tenders_sendQuote else R.string.tenders_yourQuote)) {
        WithFormErrors(errors) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                quote?.let { SentQuote(it) }
                QuoteFields(quote, viewModel)
                XnButton(
                    stringResource(if (quote == null) R.string.tenders_sendQuote else R.string.tenders_updateQuote),
                    {
                        viewModel.send()
                        errors.showFirst()
                    },
                    Modifier.fillMaxWidth(), kind = ButtonKind.Accent, icon = Lucide.Send, loading = step == QuoteStep.Send, enabled = step == null,
                )
                if (quote != null) {
                    XnButton(
                        stringResource(R.string.tenders_withdrawQuote), viewModel::withdraw, Modifier.fillMaxWidth(),
                        kind = ButtonKind.Ghost, contentColor = siteColors.danger, loading = step == QuoteStep.Withdraw, enabled = step == null,
                    )
                }
                Text(stringResource(R.string.tenders_quotePrivacy), style = MaterialTheme.typography.note, color = siteColors.mutedText)
            }
        }
    }
}

@Composable
private fun SentQuote(quote: TenderBid) {
    val lang = currentLanguage()
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Lucide.CheckCircle, contentDescription = null, tint = siteColors.success, modifier = Modifier.size(20.dp))
        Text(
            dotted(stringResource(R.string.tenders_quoteSentOn, Formatters.date(quote.createdAt, lang)), money(quote.amount, lang)),
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
        )
    }
}

@Composable
private fun QuoteFields(quote: TenderBid?, viewModel: TenderDetailViewModel) {
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    val form = draft.shown(quote)
    val wrong = draft.errors(quote)
    FormField(
        form.amount, { v -> viewModel.edit { it.copy(amount = v.filter(Char::isDigit)) } }, R.string.tenders_amount,
        error = wrong["amount"], keyboardType = KeyboardType.Number,
    )
    FormField(
        form.days, { v -> viewModel.edit { it.copy(days = v.filter(Char::isDigit)) } }, R.string.tenders_durationDays,
        error = wrong["days"], keyboardType = KeyboardType.Number, icon = Lucide.Clock,
    )
    FormField(
        form.message, { v -> viewModel.edit { it.copy(message = v.take(TenderRules.QUOTE_MESSAGE_MAX)) } }, R.string.tenders_quoteMessage,
        placeholder = stringResource(R.string.tenders_quotePlaceholder), singleLine = false,
    )
}
