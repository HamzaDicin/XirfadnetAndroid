package com.xirfadnet.app.ui.auth

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Engineering
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.Txt
import com.xirfadnet.app.core.ui.asString
import com.xirfadnet.app.data.model.EmployerType
import com.xirfadnet.app.data.model.Role as UserRole
import com.xirfadnet.app.ui.components.AuthCard
import com.xirfadnet.app.ui.components.ErrorBanner
import com.xirfadnet.app.ui.components.FormField
import com.xirfadnet.app.ui.components.LoadingButton
import com.xirfadnet.app.ui.theme.LocalExtraColors

@Composable
fun SignupRoute(
    onSignedIn: () -> Unit,
    onLogin: () -> Unit,
    onOpenTerms: () -> Unit,
    onOpenPrivacy: () -> Unit,
    viewModel: SignupViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.signedIn) { if (state.signedIn) onSignedIn() }
    val email = state.checkEmail
    if (email != null) {
        CheckEmailScreen(email, onLogin)
        return
    }
    SignupScreen(
        state = state,
        actions = SignupActions(
            onRole = viewModel::onRole,
            onEmployerType = viewModel::onEmployerType,
            onCompanyName = viewModel::onCompanyName,
            onFullName = viewModel::onFullName,
            onPhone = viewModel::onPhone,
            onEmail = viewModel::onEmail,
            onPassword = viewModel::onPassword,
            onTerms = viewModel::onTerms,
            onDocument = viewModel::onDocument,
            onSubmit = viewModel::submit,
            onLogin = onLogin,
            onOpenTerms = onOpenTerms,
            onOpenPrivacy = onOpenPrivacy,
        ),
    )
}

/** All callbacks of the sign-up form, grouped so the screen stays previewable. */
@Suppress("LongParameterList")
class SignupActions(
    val onRole: (UserRole) -> Unit,
    val onEmployerType: (EmployerType) -> Unit,
    val onCompanyName: (String) -> Unit,
    val onFullName: (String) -> Unit,
    val onPhone: (String) -> Unit,
    val onEmail: (String) -> Unit,
    val onPassword: (String) -> Unit,
    val onTerms: (Boolean) -> Unit,
    val onDocument: (Uri?) -> Unit,
    val onSubmit: () -> Unit,
    val onLogin: () -> Unit,
    val onOpenTerms: () -> Unit,
    val onOpenPrivacy: () -> Unit,
)

@Composable
fun SignupScreen(state: SignupUiState, actions: SignupActions) {
    val e = state.errors
    AuthCard(
        title = stringResource(R.string.auth_signupTitle),
        subtitle = stringResource(R.string.auth_signupSubtitle),
        footer = { FooterLink(R.string.auth_haveAccount, R.string.nav_login, actions.onLogin) },
    ) {
        state.formError?.let { ErrorBanner(it.asString()) }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RoleCard(
                UserRole.Worker,
                state.role == UserRole.Worker,
                Icons.Outlined.Engineering,
                R.string.auth_iAm_worker,
                R.string.auth_iAmHint_worker,
                actions.onRole,
                Modifier.weight(1f),
            )
            RoleCard(
                UserRole.Employer,
                state.role == UserRole.Employer,
                Icons.Outlined.Business,
                R.string.auth_iAm_employer,
                R.string.auth_iAmHint_employer,
                actions.onRole,
                Modifier.weight(1f),
            )
        }
        if (state.role == UserRole.Employer) {
            Column(
                Modifier.clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceVariant).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EmployerTypeChip(
                        EmployerType.Individual,
                        state.employerType,
                        Icons.Outlined.Person,
                        R.string.employerType_individual,
                        actions.onEmployerType,
                        Modifier.weight(1f),
                    )
                    EmployerTypeChip(
                        EmployerType.Company,
                        state.employerType,
                        Icons.Outlined.Business,
                        R.string.employerType_company,
                        actions.onEmployerType,
                        Modifier.weight(1f),
                    )
                }
                if (state.isCompany) {
                    FormField(state.companyName, actions.onCompanyName, R.string.fields_companyName, error = e[SignupField.CompanyName], required = true)
                    DocumentPicker(state.documentName, state.document != null, actions.onDocument)
                }
            }
        }
        FormField(
            state.fullName, actions.onFullName,
            if (state.isCompany) R.string.fields_contactName else R.string.fields_fullName,
            error = e[SignupField.FullName], required = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            modifier = Modifier.testTag("signup_name"),
        )
        FormField(
            state.phone, actions.onPhone, R.string.fields_phone,
            error = e[SignupField.Phone],
            hint = if (state.role == UserRole.Worker) R.string.auth_phoneIsLogin else R.string.fields_phoneHint,
            placeholder = "+253 77 12 34 56", required = true, ltr = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Next),
            modifier = Modifier.testTag("signup_phone"),
        )
        if (state.role == UserRole.Employer) {
            FormField(
                state.email, actions.onEmail, R.string.fields_email, error = e[SignupField.Email], required = true, ltr = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next, autoCorrectEnabled = false),
                modifier = Modifier.testTag("signup_email"),
            )
        }
        FormField(
            state.password, actions.onPassword, R.string.fields_password, error = e[SignupField.Password],
            hint = R.string.fields_passwordHint, required = true, ltr = true, password = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            modifier = Modifier.testTag("signup_password"),
        )
        TermsRow(state.terms, e[SignupField.Terms], actions)
        LoadingButton(
            text = stringResource(R.string.auth_createAccount), onClick = actions.onSubmit, loading = state.loading, accent = true,
            modifier = Modifier.testTag("signup_submit"),
        )
    }
}

@Composable
private fun TermsRow(checked: Boolean, error: Int?, actions: SignupActions) {
    Column {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .toggleable(value = checked, role = Role.Checkbox, onValueChange = actions.onTerms)
                .testTag("signup_terms"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = checked, onCheckedChange = null)
            Spacer(Modifier.size(8.dp))
            Text(
                listOf(R.string.auth_acceptPrefix, R.string.nav_terms, R.string.auth_and, R.string.nav_privacy)
                    .map { stringResource(it) }.joinToString(" "),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            androidx.compose.material3.TextButton(onClick = actions.onOpenTerms) { Text(stringResource(R.string.nav_terms)) }
            androidx.compose.material3.TextButton(onClick = actions.onOpenPrivacy) { Text(stringResource(R.string.nav_privacy)) }
        }
        if (error != null) Text(stringResource(error), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun RoleCard(
    value: UserRole,
    selected: Boolean,
    icon: ImageVector,
    title: Int,
    hint: Int,
    onSelect: (UserRole) -> Unit,
    modifier: Modifier = Modifier,
) {
    val extra = LocalExtraColors.current
    OutlinedCard(
        modifier = modifier.selectable(selected = selected, role = Role.RadioButton, onClick = { onSelect(value) }),
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(2.dp, if (selected) extra.accent else MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.outlinedCardColors(containerColor = if (selected) extra.accent.copy(alpha = 0.1f) else MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (selected) extra.accent else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(28.dp),
            )
            Text(stringResource(title), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            Text(
                stringResource(hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun EmployerTypeChip(
    value: EmployerType,
    current: EmployerType,
    icon: ImageVector,
    label: Int,
    onSelect: (EmployerType) -> Unit,
    modifier: Modifier = Modifier,
) {
    val selected = value == current
    OutlinedCard(
        modifier = modifier.heightIn(min = 48.dp).selectable(selected = selected, role = Role.RadioButton, onClick = { onSelect(value) }),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.size(8.dp))
            Text(
                stringResource(label),
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CheckEmailScreen(email: String, onLogin: () -> Unit) {
    AuthCard(title = stringResource(R.string.auth_checkEmailTitle)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Outlined.MarkEmailRead, contentDescription = null, tint = LocalExtraColors.current.success, modifier = Modifier.size(56.dp))
            Spacer(Modifier.height(16.dp))
            Text(Txt.auth_checkEmailText(email = email).asString(), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(20.dp))
            LoadingButton(text = stringResource(R.string.nav_login), onClick = onLogin)
        }
    }
}

/** Image or PDF, like the file input of the website. */
@Composable
private fun DocumentPicker(name: String?, chosen: Boolean, onDocument: (Uri?) -> Unit) {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) onDocument(uri) }
    Column(Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.fields_registrationDoc), style = MaterialTheme.typography.labelLarge)
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { launcher.launch(arrayOf("image/*", "application/pdf")) }) {
                Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.app_chooseFile), modifier = Modifier.padding(start = 6.dp))
            }
            if (chosen) {
                Text(name.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
                IconButton(onClick = { onDocument(null) }) { Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.app_removeFile)) }
            }
        }
        Text(stringResource(R.string.fields_registrationDocHint), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
