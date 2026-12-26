package com.xirfadnet.app.ui.auth

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role as SemanticsRole
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.Txt
import com.xirfadnet.app.core.ui.asString
import com.xirfadnet.app.data.model.EmployerType
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.ui.components.AuthCard
import com.xirfadnet.app.ui.components.CheckRow
import com.xirfadnet.app.ui.components.ErrorBanner
import com.xirfadnet.app.ui.components.FieldNote
import com.xirfadnet.app.ui.components.FileField
import com.xirfadnet.app.ui.components.FormErrors
import com.xirfadnet.app.ui.components.FormField
import com.xirfadnet.app.ui.components.FormFooterLink
import com.xirfadnet.app.ui.components.LoadingButton
import com.xirfadnet.app.ui.components.RadioMark
import com.xirfadnet.app.ui.components.WithFormErrors
import com.xirfadnet.app.ui.components.XnButton
import com.xirfadnet.app.ui.components.link
import com.xirfadnet.app.ui.components.linkLook
import com.xirfadnet.app.ui.navigation.DashboardRoute
import com.xirfadnet.app.ui.navigation.LegalRoute
import com.xirfadnet.app.ui.navigation.Navigator
import com.xirfadnet.app.ui.navigation.ProfileEditRoute
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.siteColors

/** Signup.tsx. [onSignedIn] leaves for the given page, [onLogin] goes back to the login page. */
@Composable
fun SignupPage(signedIn: Boolean, onSignedIn: (next: Any) -> Unit, onLogin: () -> Unit, nav: Navigator, viewModel: SignupViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val welcome = stringResource(R.string.auth_welcome)
    LaunchedEffect(state.signedIn) {
        if (state.signedIn) {
            onSignedIn(ProfileEditRoute)
            nav.say(welcome)
        }
    }
    // Opened by a link although somebody is logged in
    LaunchedEffect(Unit) { if (signedIn && !state.loading && !state.signedIn) onSignedIn(DashboardRoute) }
    when (val email = state.checkEmail) {
        null -> SignupScreen(state, viewModel, onLogin, onTerms = { nav.open(LegalRoute(privacy = it)) })
        else -> CheckEmail(email, documentLater = state.form.isCompany && state.form.document != null, onLogin)
    }
}

/** Workers give a phone number and a password only; employers also an e-mail, companies their name. */
@Composable
internal fun SignupScreen(state: SignupUiState, form: SignupViewModel, onLogin: () -> Unit, onTerms: (privacy: Boolean) -> Unit) {
    val f = state.form
    val errors = remember { FormErrors() }
    WithFormErrors(errors) {
        AuthCard(
            title = stringResource(R.string.auth_signupTitle),
            subtitle = stringResource(R.string.auth_signupSubtitle),
            footer = { FormFooterLink(stringResource(R.string.nav_login), onLogin, text = stringResource(R.string.auth_haveAccount)) },
        ) {
            Row(Modifier.height(IntrinsicSize.Min).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val card = Modifier.weight(1f).fillMaxHeight()
                RoleCard(R.string.auth_iAm_worker, R.string.auth_iAmHint_worker, f.role == Role.Worker, { form.onRole(Role.Worker) }, card)
                RoleCard(R.string.auth_iAm_employer, R.string.auth_iAmHint_employer, f.role == Role.Employer, { form.onRole(Role.Employer) }, card)
            }
            if (f.role == Role.Employer) Employer(state, form)
            FormField(
                f.fullName, form::onFullName, if (f.isCompany) R.string.fields_contactName else R.string.fields_fullName,
                error = state.errors[SignupField.FullName], required = true, autofill = ContentType.PersonFullName,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier.testTag("signup_name"),
            )
            FormField(
                f.phone, form::onPhone, R.string.fields_phone,
                error = state.errors[SignupField.Phone],
                hint = if (f.role == Role.Worker) R.string.auth_phoneIsLogin else R.string.fields_phoneHint,
                placeholder = "+253 77 12 34 56", required = true, ltr = true, keyboardType = KeyboardType.Phone, autofill = ContentType.PhoneNumber,
                modifier = Modifier.testTag("signup_phone"),
            )
            if (f.role == Role.Employer) {
                FormField(
                    f.email, form::onEmail, R.string.fields_email, error = state.errors[SignupField.Email], required = true, ltr = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, autoCorrectEnabled = false), autofill = ContentType.EmailAddress,
                    modifier = Modifier.testTag("signup_email"),
                )
            }
            FormField(
                state.password, form::onPassword, R.string.fields_password, error = state.errors[SignupField.Password],
                hint = R.string.fields_passwordHint, required = true, ltr = true, password = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done), autofill = ContentType.NewPassword,
                modifier = Modifier.testTag("signup_password"),
            )
            Terms(f.terms, form::onTerms, state.errors[SignupField.Terms], onTerms)
            // Next to the button: at the top of this long form nobody would see it
            state.formError?.let { ErrorBanner(it.asString()) }
            LoadingButton(
                stringResource(R.string.auth_createAccount),
                {
                    form.submit()
                    errors.showFirst()
                },
                Modifier.testTag("signup_submit"), loading = state.loading, accent = true,
            )
        }
    }
}

@Composable
private fun RoleCard(@StringRes title: Int, @StringRes hint: Int, selected: Boolean, onSelect: () -> Unit, modifier: Modifier) {
    val c = siteColors
    val shape = MaterialTheme.shapes.medium
    Column(
        modifier
            .clip(shape)
            .selectable(selected, role = SemanticsRole.RadioButton, onClick = onSelect)
            .border(if (selected) 2.dp else 1.dp, if (selected) c.primary else c.input, shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(title), Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold, lineHeight = 22.sp),
            )
            RadioMark(selected, Modifier.padding(top = 1.dp))
        }
        Text(stringResource(hint), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium, color = c.mutedText)
    }
}

/** Private person or company; a company also gives its name and may add its registration document. */
@Composable
private fun Employer(state: SignupUiState, form: SignupViewModel) {
    val f = state.form
    Column(
        Modifier.fillMaxWidth().background(siteColors.muted, MaterialTheme.shapes.medium).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TypeButton(EmployerType.Individual, f.employerType, Lucide.User, R.string.employerType_individual, form::onEmployerType, Modifier.weight(1f))
            TypeButton(EmployerType.Company, f.employerType, Lucide.Building, R.string.employerType_company, form::onEmployerType, Modifier.weight(1f))
        }
        if (f.isCompany) {
            FormField(
                f.companyName, form::onCompanyName, R.string.fields_companyName, error = state.errors[SignupField.CompanyName], required = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            )
            FileField(R.string.fields_registrationDoc, f.documentName, form::onDocument, hint = R.string.fields_registrationDocHint)
        }
    }
}

@Composable
private fun TypeButton(
    value: EmployerType,
    current: EmployerType,
    icon: ImageVector,
    @StringRes label: Int,
    onSelect: (EmployerType) -> Unit,
    modifier: Modifier,
) {
    val c = siteColors
    val shape = MaterialTheme.shapes.small
    val on = value == current
    val color = if (on) c.foreground else c.mutedText
    Row(
        modifier
            .clip(shape)
            .selectable(on, role = SemanticsRole.RadioButton, onClick = { onSelect(value) })
            .then(if (on) Modifier.background(c.card).border(1.dp, c.primary, shape) else Modifier)
            .heightIn(min = 44.dp)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
        Text(stringResource(label), color = color, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
    }
}

/** "I accept the terms and the privacy policy": the two names open their page, the rest of the line ticks the box. */
@Composable
private fun Terms(checked: Boolean, onChange: (Boolean) -> Unit, @StringRes error: Int?, open: (privacy: Boolean) -> Unit) {
    val look = linkLook(underline = true)
    Column {
        CheckRow(checked, onChange, Modifier.testTag("signup_terms"), invalid = error != null) {
            Text(
                buildAnnotatedString {
                    append(stringResource(R.string.auth_acceptPrefix) + " ")
                    link(stringResource(R.string.nav_terms), look) { open(false) }
                    append(" " + stringResource(R.string.auth_and) + " ")
                    link(stringResource(R.string.nav_privacy), look) { open(true) }
                },
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        FieldNote(error?.let { stringResource(it) }, null)
    }
}

@Composable
private fun CheckEmail(email: String, documentLater: Boolean, onLogin: () -> Unit) {
    AuthCard(stringResource(R.string.auth_checkEmailTitle)) {
        Sent(Txt.auth_checkEmailText(email = email).asString()) {
            if (documentLater) {
                Text(
                    stringResource(R.string.auth_uploadDocLater), style = MaterialTheme.typography.bodyMedium, color = siteColors.mutedText,
                    textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp),
                )
            }
            XnButton(stringResource(R.string.nav_login), onLogin, Modifier.padding(top = 24.dp))
        }
    }
}
