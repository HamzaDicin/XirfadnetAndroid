package com.xirfadnet.app.ui.profile

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.localName
import com.xirfadnet.app.core.ui.ShowToasts
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.auth.role
import com.xirfadnet.app.data.model.Availability
import com.xirfadnet.app.data.model.EmployerType
import com.xirfadnet.app.data.model.Role as UserRole
import com.xirfadnet.app.ui.components.ButtonKind
import com.xirfadnet.app.ui.components.ButtonSize
import com.xirfadnet.app.ui.components.ErrorState
import com.xirfadnet.app.ui.components.FieldLabel
import com.xirfadnet.app.ui.components.FormErrors
import com.xirfadnet.app.ui.components.FormField
import com.xirfadnet.app.ui.components.LocationPicker
import com.xirfadnet.app.ui.components.PageHeader
import com.xirfadnet.app.ui.components.Picker
import com.xirfadnet.app.ui.components.PickerOption
import com.xirfadnet.app.ui.components.SkeletonBox
import com.xirfadnet.app.ui.components.TitledCard
import com.xirfadnet.app.ui.components.TradePicker
import com.xirfadnet.app.ui.components.WithFormErrors
import com.xirfadnet.app.ui.components.XnButton
import com.xirfadnet.app.ui.components.XnIconButton
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.components.gutter
import com.xirfadnet.app.ui.components.lift
import com.xirfadnet.app.ui.components.link
import com.xirfadnet.app.ui.components.linkLook
import com.xirfadnet.app.ui.components.typingInAStrip
import com.xirfadnet.app.ui.navigation.Navigator
import com.xirfadnet.app.ui.navigation.VerificationRoute
import com.xirfadnet.app.ui.navigation.WorkerDetailRoute
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.siteColors

/** Users see and change their own profile (ProfileEdit.tsx). */
@Composable
fun ProfileEditScreen(user: AuthState.SignedIn, nav: Navigator, viewModel: ProfileEditViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val details by viewModel.details.collectAsStateWithLifecycle()
    val isWorker = user.role == UserRole.Worker
    val errors = remember { FormErrors() }
    ShowToasts(viewModel.messages, nav::say)
    Column(Modifier.fillMaxSize()) {
        Column(
            // The bar with the button is under the page and not over it, so that it never hides what is being typed
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 32.dp, bottom = 24.dp).gutter(),
        ) {
            PageHeader(
                stringResource(R.string.profile_title), description = stringResource(R.string.profile_subtitle),
                actions = if (isWorker) {
                    {
                        XnButton(
                            stringResource(R.string.profile_viewPublic), { nav.open(WorkerDetailRoute(user.userId)) },
                            kind = ButtonKind.Outline, icon = Lucide.Eye,
                        )
                    }
                } else {
                    null
                },
            )
            Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
                AvatarCard(user.profile, state, viewModel::changeAvatar)
                val form = state.form
                when {
                    form != null -> WithFormErrors(errors) {
                        if (isWorker) WorkerCards(form, state.errors, viewModel, nav) else EmployerCard(form, state.errors, viewModel, nav)
                    }
                    details.error != null && !details.loading -> ErrorState(viewModel::refresh, error = details.error)
                    else -> repeat(2) { SkeletonBox(Modifier.fillMaxWidth().height(384.dp)) }
                }
                if (isWorker && details.value != null) PortfolioCard(viewModel, state)
            }
        }
        if (!typingInAStrip()) {
            SaveBar(enabled = state.changed, saving = state.saving) {
                viewModel.save()
                errors.showFirst()
            }
        }
    }
}

/** The website's bar above the tabs: grey as long as there is nothing to save. */
@Composable
private fun SaveBar(enabled: Boolean, saving: Boolean, onSave: () -> Unit) {
    val shape = MaterialTheme.shapes.large
    Box(
        Modifier.gutter().padding(bottom = 8.dp).fillMaxWidth().lift(shape)
            .background(siteColors.card, shape).border(1.dp, siteColors.border, shape).padding(12.dp),
        contentAlignment = Alignment.CenterEnd,
    ) { XnButton(stringResource(R.string.common_saveChanges), onSave, kind = ButtonKind.Accent, loading = saving, enabled = enabled) }
}

@Composable
private fun WorkerCards(form: ProfileForm, errors: Map<String, Int>, viewModel: ProfileEditViewModel, nav: Navigator) {
    TitledCard(stringResource(R.string.profile_personal)) {
        NameField(form, errors, R.string.fields_fullName, viewModel::edit)
        ContactFields(form, errors, viewModel, whatsappHint = R.string.fields_whatsappHint)
    }
    TitledCard(stringResource(R.string.profile_professional)) { WorkFields(form, errors, viewModel) }
    CertificatesCard(form.certificates, errors, nav) { certificates -> viewModel.edit { it.copy(certificates = certificates) } }
}

@Composable
private fun EmployerCard(form: ProfileForm, errors: Map<String, Int>, viewModel: ProfileEditViewModel, nav: Navigator) {
    val company = form.employerType == EmployerType.Company
    TitledCard(stringResource(R.string.profile_employerInfo)) {
        val types = listOf(
            PickerOption(EmployerType.Individual, stringResource(R.string.employerType_individual)),
            PickerOption(EmployerType.Company, stringResource(R.string.employerType_company)),
        )
        Picker(
            stringResource(R.string.fields_employerType), types, form.employerType,
            onSelect = { v -> viewModel.edit { it.copy(employerType = v) } }, modifier = Modifier.fillMaxWidth(),
        )
        if (company) {
            FormField(
                form.companyName, { v -> viewModel.edit { it.copy(companyName = v) } }, R.string.fields_companyName,
                error = errors["companyName"], required = true,
            )
        }
        NameField(form, errors, if (company) R.string.fields_contactName else R.string.fields_fullName, viewModel::edit)
        ContactFields(form, errors, viewModel)
        FormField(
            form.description, { v -> viewModel.edit { it.copy(description = v.take(ProfileRules.DESCRIPTION_MAX)) } }, R.string.fields_description,
            error = errors["description"], hint = R.string.fields_employerDescHint, singleLine = false,
        )
        if (company) {
            Text(
                withVerificationLink(R.string.profile_companyDocNote, nav),
                style = MaterialTheme.typography.bodyMedium, color = siteColors.mutedText,
            )
        }
    }
}

@Composable
private fun NameField(form: ProfileForm, errors: Map<String, Int>, @StringRes label: Int, edit: ((ProfileForm) -> ProfileForm) -> Unit) = FormField(
    form.fullName, { v -> edit { it.copy(fullName = v) } }, label, error = errors["fullName"], required = true, autofill = ContentType.PersonFullName,
)

@Composable
private fun ContactFields(form: ProfileForm, errors: Map<String, Int>, viewModel: ProfileEditViewModel, @StringRes whatsappHint: Int? = null) {
    val ref by viewModel.reference.collectAsStateWithLifecycle()
    FormField(
        form.phone, { v -> viewModel.edit { it.copy(phone = v) } }, R.string.fields_phone,
        error = errors["phone"], required = true, ltr = true, keyboardType = KeyboardType.Phone, autofill = ContentType.PhoneNumber,
    )
    FormField(
        form.whatsapp, { v -> viewModel.edit { it.copy(whatsapp = v) } }, R.string.fields_whatsapp,
        error = errors["whatsapp"], hint = whatsappHint, ltr = true, keyboardType = KeyboardType.Phone,
    )
    LocationPicker(
        ref.locations, form.locationId, { v -> viewModel.edit { it.copy(locationId = v) } }, currentLanguage(), Modifier.fillMaxWidth(),
        label = stringResource(R.string.fields_location), emptyLabel = stringResource(R.string.fields_chooseLocation),
    )
}

/** What workers do, since when, for how much, and how they present themselves. */
@Composable
private fun WorkFields(form: ProfileForm, errors: Map<String, Int>, viewModel: ProfileEditViewModel) {
    val ref by viewModel.reference.collectAsStateWithLifecycle()
    val lang = currentLanguage()
    TradePicker(
        ref.trades, form.mainTradeId, { v -> viewModel.edit { it.copy(mainTradeId = v) } }, lang, Modifier.fillMaxWidth(),
        label = stringResource(R.string.fields_mainTrade), emptyLabel = stringResource(R.string.fields_chooseTrade),
        error = errors["mainTrade"]?.let { stringResource(it) }, required = true,
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FieldLabel(stringResource(R.string.fields_secondaryTrades))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ref.trades.filter { it.id != form.mainTradeId }.forEach { trade ->
                Toggle(trade.localName(lang), trade.id in form.secondary) { viewModel.edit { it.toggled(trade.id) } }
            }
        }
    }
    FormField(
        form.years, { v -> viewModel.edit { it.copy(years = v.filter(Char::isDigit)) } }, R.string.fields_yearsExperience,
        error = errors["years"], keyboardType = KeyboardType.Number,
    )
    FormField(
        form.dailyRate, { v -> viewModel.edit { it.copy(dailyRate = v.filter(Char::isDigit)) } }, R.string.fields_dailyRate,
        error = errors["dailyRate"], hint = R.string.fields_dailyRateHint, keyboardType = KeyboardType.Number,
    )
    val availability = listOf(
        PickerOption(Availability.Available, stringResource(R.string.availability_available)),
        PickerOption(Availability.Busy, stringResource(R.string.availability_busy)),
    )
    Picker(
        stringResource(R.string.fields_availability), availability, form.availability, { v -> viewModel.edit { it.copy(availability = v) } },
        Modifier.fillMaxWidth(),
    )
    FormField(
        form.bio, { v -> viewModel.edit { it.copy(bio = v.take(ProfileRules.BIO_MAX)) } }, R.string.fields_bio,
        error = errors["bio"], hint = R.string.fields_bioHint, singleLine = false,
    )
}

/** One of several choices that can be on together: navy when it is on. */
@Composable
private fun Toggle(text: String, on: Boolean, onChange: () -> Unit) {
    val c = siteColors
    val shape = MaterialTheme.shapes.extraSmall
    Text(
        text, color = if (on) c.onPrimary else c.foreground, style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier
            .clip(shape)
            .background(if (on) c.primary else c.card)
            .border(1.dp, if (on) c.primary else c.border, shape)
            .toggleable(on, role = Role.Checkbox) { onChange() }
            .padding(horizontal = 13.dp, vertical = 7.dp),
    )
}

@Composable
private fun CertificatesCard(certificates: List<CertificateDraft>, errors: Map<String, Int>, nav: Navigator, onChange: (List<CertificateDraft>) -> Unit) {
    TitledCard(
        stringResource(R.string.workers_certificates), subtitle = withVerificationLink(R.string.profile_certificatesDesc, nav),
        icon = Lucide.Award, iconTint = siteColors.accent,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            certificates.forEachIndexed { i, certificate ->
                CertificateBox(
                    certificate, last = i == certificates.lastIndex, error = { field -> errors["cert.$i.$field"] },
                    onChange = { new -> onChange(certificates.mapIndexed { at, old -> if (at == i) new else old }) },
                    onDelete = { onChange(certificates.filterIndexed { at, _ -> at != i }) },
                )
            }
            if (certificates.size < ProfileRules.CERTIFICATES_MAX) {
                XnButton(
                    stringResource(R.string.profile_addCertificate), { onChange(certificates + CertificateDraft()) },
                    kind = ButtonKind.Outline, size = ButtonSize.Small, icon = Lucide.Plus,
                )
            }
        }
    }
}

@Composable
private fun CertificateBox(
    certificate: CertificateDraft,
    last: Boolean,
    error: (String) -> Int?,
    onChange: (CertificateDraft) -> Unit,
    onDelete: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().border(1.dp, siteColors.border, MaterialTheme.shapes.large).padding(13.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FormField(certificate.title, { onChange(certificate.copy(title = it)) }, R.string.fields_certTitle, error = error("title"))
        FormField(certificate.issuer, { onChange(certificate.copy(issuer = it)) }, R.string.fields_certIssuer, error = error("issuer"))
        FormField(
            certificate.year, { v -> onChange(certificate.copy(year = v.filter(Char::isDigit))) }, R.string.fields_certYear,
            error = error("year"), keyboardType = KeyboardType.Number, last = last,
        )
        XnIconButton(Lucide.Trash, stringResource(R.string.common_delete), onDelete, iconSize = 16.dp)
    }
}

/** A sentence that ends with "… on the **Verification page**". */
@Composable
private fun withVerificationLink(@StringRes text: Int, nav: Navigator): AnnotatedString {
    val sentence = stringResource(text)
    val page = stringResource(R.string.profile_verifyLink)
    val look = linkLook(weight = FontWeight.Medium)
    return buildAnnotatedString {
        append("$sentence ")
        link(page, look) { nav.open(VerificationRoute) }
    }
}
