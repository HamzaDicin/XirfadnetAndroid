package com.xirfadnet.app.ui.admin

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xirfadnet.app.R
import com.xirfadnet.app.core.ui.asString
import com.xirfadnet.app.data.model.AdminUserEdit
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.ui.components.ButtonKind
import com.xirfadnet.app.ui.components.DialogButtons
import com.xirfadnet.app.ui.components.ErrorBanner
import com.xirfadnet.app.ui.components.FieldNote
import com.xirfadnet.app.ui.components.FormField
import com.xirfadnet.app.ui.components.LocationPicker
import com.xirfadnet.app.ui.components.Ltr
import com.xirfadnet.app.ui.components.Picker
import com.xirfadnet.app.ui.components.PickerOption
import com.xirfadnet.app.ui.components.SwitchBox
import com.xirfadnet.app.ui.components.XnButton
import com.xirfadnet.app.ui.components.XnSheet
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.components.label
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.note
import com.xirfadnet.app.ui.theme.siteColors

private val Name = KeyboardOptions(capitalization = KeyboardCapitalization.Words)

/** A password the admin reads out to the user: it can be seen, but the keyboard does not learn it. */
private val ShownPassword = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password)

/** What the admin may change about a user (EditUserDialog). */
@Composable
internal fun EditUserSheet(viewModel: AdminUsersViewModel) {
    val state by viewModel.editing.state.collectAsStateWithLifecycle()
    val (user, edit) = state.form ?: return
    val ref by viewModel.reference.collectAsStateWithLifecycle()
    val change: ((AdminUserEdit) -> AdminUserEdit) -> Unit = { part -> viewModel.editing.edit { it.copy(edit = part(it.edit)) } }
    XnSheet(
        stringResource(R.string.admin_users_editTitle), viewModel.editing::close, busy = state.sending,
        footer = { close -> DialogButtons(stringResource(R.string.common_saveChanges), viewModel::save, close, busy = state.sending) },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Ltr { Text(user.login, style = MaterialTheme.typography.bodyMedium, color = siteColors.mutedText) }
            FormField(edit.fullName, { v -> change { it.copy(fullName = v) } }, R.string.fields_fullName, keyboardOptions = Name)
            FormField(edit.phone, { v -> change { it.copy(phone = v) } }, R.string.fields_phone, ltr = true, keyboardType = KeyboardType.Phone)
            FormField(edit.whatsapp, { v -> change { it.copy(whatsapp = v) } }, R.string.fields_whatsapp, ltr = true, keyboardType = KeyboardType.Phone)
            LocationPicker(
                ref.locations, edit.locationId, { v -> change { it.copy(locationId = v) } }, currentLanguage(),
                label = stringResource(R.string.fields_location), emptyLabel = stringResource(R.string.fields_chooseLocation),
            )
            // Who is an administrator is decided by the list of the owners' addresses, not here
            val owner = user.role == Role.Admin
            Picker(
                stringResource(R.string.account_role),
                Role.entries.filter { (it == Role.Admin) == owner }.map { PickerOption(it, stringResource(it.label)) },
                edit.role, { v -> change { it.copy(role = v) } },
                enabled = !owner, hint = if (owner) stringResource(R.string.admin_users_ownerRole) else null,
            )
            if (!owner) {
                SwitchBox(stringResource(R.string.common_verified), edit.isVerified, { v -> change { it.copy(isVerified = v) } })
                SwitchBox(stringResource(R.string.admin_users_suspendedBadge), edit.isSuspended, { v -> change { it.copy(isSuspended = v) } })
                PasswordBox(viewModel)
            }
            state.error?.let { ErrorBanner(it.asString()) }
        }
    }
}

/** Sets a new password at once, apart from the other changes. How it went is said here: the page is behind the sheet. */
@Composable
private fun PasswordBox(viewModel: AdminUsersViewModel) {
    val password by viewModel.password.collectAsStateWithLifecycle()
    val type = MaterialTheme.typography
    Column(
        Modifier.fillMaxWidth().border(1.dp, siteColors.border, MaterialTheme.shapes.large).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        IconLine(Lucide.Key) { Text(stringResource(R.string.admin_users_setPassword), style = type.bodyMedium.copy(fontWeight = FontWeight.Medium)) }
        Text(stringResource(R.string.admin_users_setPasswordHint), style = type.note, color = siteColors.mutedText)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FormField(
                password.text, viewModel::password, R.string.fields_newPassword, Modifier.weight(1f),
                ltr = true, keyboardOptions = ShownPassword, onDone = viewModel::setPassword, showLabel = false,
            )
            XnButton(stringResource(R.string.common_save), viewModel::setPassword, kind = ButtonKind.Outline, loading = password.sending)
        }
        password.error?.let { FieldNote(it.asString(), hint = null) }
        if (password.set) {
            IconLine(Lucide.CheckCircle, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                Text(stringResource(R.string.admin_users_passwordSet), style = type.bodyMedium)
            }
        }
    }
}

/** An account for a worker who cannot sign up alone (CreateWorkerDialog). */
@Composable
internal fun NewWorkerSheet(viewModel: AdminUsersViewModel) {
    val state by viewModel.creating.state.collectAsStateWithLifecycle()
    val worker = state.form ?: return
    val lang = currentLanguage()
    val create = { viewModel.create(lang) }
    val label = stringResource(R.string.admin_users_createWorker)
    XnSheet(
        label, viewModel.creating::close, description = stringResource(R.string.admin_users_createWorkerHint), busy = state.sending,
        footer = { close -> DialogButtons(label, create, close, busy = state.sending) },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            FormField(
                worker.name, { v -> viewModel.creating.edit { it.copy(name = v) } }, R.string.fields_fullName, required = true, keyboardOptions = Name,
            )
            FormField(
                worker.phone, { v -> viewModel.creating.edit { it.copy(phone = v) } }, R.string.fields_phone,
                placeholder = PHONE_EXAMPLE, required = true, ltr = true, keyboardType = KeyboardType.Phone,
            )
            FormField(
                worker.password, { v -> viewModel.creating.edit { it.copy(password = v) } }, R.string.fields_password,
                hint = R.string.fields_passwordHint, required = true, ltr = true, keyboardOptions = ShownPassword, onDone = create,
            )
            state.error?.let { ErrorBanner(it.asString()) }
        }
    }
}

private const val PHONE_EXAMPLE = "77 12 34 56"
