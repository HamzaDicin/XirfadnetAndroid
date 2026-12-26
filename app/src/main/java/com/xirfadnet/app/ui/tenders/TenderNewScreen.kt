package com.xirfadnet.app.ui.tenders

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.getSystemService
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xirfadnet.app.R
import com.xirfadnet.app.core.ui.ShowToasts
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.ui.components.ButtonKind
import com.xirfadnet.app.ui.components.ButtonSize
import com.xirfadnet.app.ui.components.DateField
import com.xirfadnet.app.ui.components.FormErrors
import com.xirfadnet.app.ui.components.FormField
import com.xirfadnet.app.ui.components.InfoLine
import com.xirfadnet.app.ui.components.Intents
import com.xirfadnet.app.ui.components.LocationPicker
import com.xirfadnet.app.ui.components.NoteBox
import com.xirfadnet.app.ui.components.PageHeader
import com.xirfadnet.app.ui.components.PagePadding
import com.xirfadnet.app.ui.components.TradePicker
import com.xirfadnet.app.ui.components.WithFormErrors
import com.xirfadnet.app.ui.components.XnButton
import com.xirfadnet.app.ui.components.XnCard
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.components.gutter
import com.xirfadnet.app.ui.components.link
import com.xirfadnet.app.ui.components.linkLook
import com.xirfadnet.app.ui.components.whatsappLink
import com.xirfadnet.app.ui.navigation.LegalRoute
import com.xirfadnet.app.ui.navigation.Navigator
import com.xirfadnet.app.ui.navigation.TenderManageRoute
import com.xirfadnet.app.ui.navigation.TendersRoute
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.note
import com.xirfadnet.app.ui.theme.siteColors

/** Posting a tender, and then the private link to its quotes (TenderNew.tsx). */
@Composable
fun TenderNewScreen(nav: Navigator, viewModel: TenderNewViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    ShowToasts(viewModel.messages, nav::say)
    val posted = state.posted
    if (posted == null) Form(state, viewModel, nav) else Posted(posted, viewModel.manageLink(posted.token), nav)
}

@Composable
private fun Form(state: TenderNewState, viewModel: TenderNewViewModel, nav: Navigator) {
    val auth by viewModel.auth.collectAsStateWithLifecycle()
    val errors = remember { FormErrors() }
    WithFormErrors(errors) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(PagePadding).gutter()) {
            PageHeader(stringResource(R.string.tenders_newTitle), description = stringResource(R.string.tenders_newSubtitle))
            if (auth == AuthState.SignedOut) InfoLine(Lucide.Info, stringResource(R.string.tenders_noAccountNote), Modifier.padding(bottom = 16.dp))
            XnCard { Column(verticalArrangement = Arrangement.spacedBy(16.dp)) { ProjectFields(state, viewModel) } }
            XnCard(Modifier.padding(top = 24.dp)) { Column(verticalArrangement = Arrangement.spacedBy(16.dp)) { ContactFields(state, viewModel::edit) } }
            val look = linkLook(underline = true)
            Text(
                buildAnnotatedString {
                    append(stringResource(R.string.tenders_termsNote) + " ")
                    link(stringResource(R.string.nav_terms), look) { nav.open(LegalRoute(privacy = false)) }
                },
                Modifier.padding(top = 24.dp), style = MaterialTheme.typography.note, color = siteColors.mutedText,
            )
            XnButton(
                stringResource(R.string.tenders_publish),
                {
                    viewModel.publish()
                    errors.showFirst()
                },
                Modifier.padding(top = 24.dp).align(Alignment.End), kind = ButtonKind.Accent, size = ButtonSize.Large, loading = state.saving,
            )
        }
    }
}

/** What is to be done, where, for how much and until when. */
@Composable
private fun ProjectFields(state: TenderNewState, viewModel: TenderNewViewModel) {
    val ref by viewModel.reference.collectAsStateWithLifecycle()
    val f = state.form
    val e = state.errors
    val lang = currentLanguage()
    FormField(
        f.title, { v -> viewModel.edit { it.copy(title = v.take(TenderRules.TITLE_MAX)) } }, R.string.tenders_fTitle,
        error = e["title"], hint = R.string.tenders_fTitleHint, required = true,
    )
    FormField(
        f.description, { v -> viewModel.edit { it.copy(description = v.take(TenderRules.DESCRIPTION_MAX)) } }, R.string.tenders_fDescription,
        error = e["description"], hint = R.string.tenders_fDescriptionHint, required = true, singleLine = false, rows = 6,
    )
    TradePicker(
        ref.trades, f.tradeId, { v -> viewModel.edit { it.copy(tradeId = v) } }, lang, Modifier.fillMaxWidth(),
        label = stringResource(R.string.tenders_fTrade), emptyLabel = stringResource(R.string.tenders_anyTrade),
    )
    LocationPicker(
        ref.locations, f.locationId, { v -> viewModel.edit { it.copy(locationId = v) } }, lang, Modifier.fillMaxWidth(),
        label = stringResource(R.string.jobForm_location), emptyLabel = stringResource(R.string.fields_chooseLocation),
        error = e["location"]?.let { stringResource(it) }, required = true,
    )
    FormField(
        f.budgetMin, { v -> viewModel.edit { it.copy(budgetMin = v.filter(Char::isDigit)) } }, R.string.tenders_fBudgetMin,
        error = e["budgetMin"], keyboardType = KeyboardType.Number,
    )
    FormField(
        f.budgetMax, { v -> viewModel.edit { it.copy(budgetMax = v.filter(Char::isDigit)) } }, R.string.tenders_fBudgetMax,
        error = e["budgetMax"], keyboardType = KeyboardType.Number,
    )
    DateField(f.deadline, R.string.tenders_fDeadline, hint = R.string.tenders_fDeadlineHint) { v -> viewModel.edit { it.copy(deadline = v) } }
}

/** Who can be asked about it. */
@Composable
private fun ContactFields(state: TenderNewState, edit: ((TenderForm) -> TenderForm) -> Unit) {
    val f = state.form
    val e = state.errors
    Text(stringResource(R.string.tenders_contactTitle), Modifier.semantics { heading() }, style = MaterialTheme.typography.labelLarge)
    FormField(
        f.contactName, { v -> edit { it.copy(contactName = v.take(TenderRules.NAME_MAX)) } }, R.string.fields_fullName,
        error = e["name"], required = true, autofill = ContentType.PersonFullName,
    )
    FormField(
        f.contactPhone, { v -> edit { it.copy(contactPhone = v) } }, R.string.fields_phone, error = e["phone"], required = true,
        placeholder = "+253 77 12 34 56", ltr = true, keyboardType = KeyboardType.Phone, autofill = ContentType.PhoneNumber,
    )
    FormField(
        f.contactWhatsapp, { v -> edit { it.copy(contactWhatsapp = v) } }, R.string.fields_whatsapp, error = e["whatsapp"],
        ltr = true, keyboardType = KeyboardType.Phone,
    )
    FormField(
        f.contactEmail, { v -> edit { it.copy(contactEmail = v) } }, R.string.tenders_fEmail, error = e["email"],
        ltr = true, keyboardType = KeyboardType.Email, autofill = ContentType.EmailAddress, last = true,
    )
    Text(stringResource(R.string.tenders_contactPrivacy), style = MaterialTheme.typography.note, color = siteColors.mutedText)
}

/** The tender is posted: the private link is the only way to its quotes for people without an account. */
@Composable
private fun Posted(posted: PostedTender, link: String, nav: Navigator) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 40.dp).gutter()) {
        XnCard(padding = 24.dp) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Lucide.CheckCircle, contentDescription = null, tint = siteColors.success, modifier = Modifier.size(56.dp))
                Text(
                    stringResource(R.string.tenders_postedTitle), Modifier.padding(top = 16.dp).semantics { heading() },
                    style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center,
                )
                Text(
                    stringResource(if (posted.approved) R.string.tenders_postedLive else R.string.tenders_postedReview), Modifier.padding(top = 8.dp),
                    style = MaterialTheme.typography.bodyLarge, color = siteColors.mutedText, textAlign = TextAlign.Center,
                )
                PrivateLink(link, { nav.replace(TenderManageRoute(posted.token)) }, nav::say)
                XnButton(
                    stringResource(R.string.tenders_backToList), { nav.openTab(TendersRoute) }, Modifier.padding(top = 24.dp), kind = ButtonKind.Outline,
                )
            }
        }
    }
}

@Composable
private fun PrivateLink(link: String, open: () -> Unit, say: (String) -> Unit) {
    val context = LocalContext.current
    val copied = stringResource(R.string.tenders_copied)
    val message = stringResource(R.string.tenders_waSelf, link)
    NoteBox(Modifier.padding(top = 24.dp), 20.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Lucide.Key, contentDescription = null, tint = siteColors.accent, modifier = Modifier.size(20.dp))
            Text(stringResource(R.string.tenders_manageLinkTitle), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
        }
        Text(
            stringResource(R.string.tenders_manageLinkText), Modifier.padding(top = 4.dp),
            style = MaterialTheme.typography.bodyMedium, color = siteColors.mutedText,
        )
        Text(
            link,
            Modifier.padding(top = 12.dp).fillMaxWidth().background(siteColors.card, MaterialTheme.shapes.large).padding(12.dp).testTag("manage-link"),
            style = MaterialTheme.typography.note.copy(fontFamily = FontFamily.Monospace, textDirection = TextDirection.Ltr),
        )
        FlowRow(
            Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            XnButton(
                stringResource(R.string.tenders_copyLink),
                {
                    context.getSystemService<ClipboardManager>()?.setPrimaryClip(ClipData.newPlainText(link, link))
                    // Newer phones say it themselves
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) say(copied)
                },
                kind = ButtonKind.Outline, size = ButtonSize.Small, icon = Lucide.Copy,
            )
            XnButton(
                stringResource(R.string.app_whatsapp), { Intents.open(context, whatsappLink("", message).toUri()) }, size = ButtonSize.Small,
            )
            XnButton(stringResource(R.string.tenders_openManage), open, size = ButtonSize.Small, icon = Lucide.ExternalLink)
        }
    }
}
