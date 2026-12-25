package com.xirfadnet.app.ui.admin

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xirfadnet.app.R
import com.xirfadnet.app.core.ui.ShowToasts
import com.xirfadnet.app.data.model.SiteSettings
import com.xirfadnet.app.ui.components.ButtonKind
import com.xirfadnet.app.ui.components.ErrorState
import com.xirfadnet.app.ui.components.FormField
import com.xirfadnet.app.ui.components.PageHeader
import com.xirfadnet.app.ui.components.RefreshFailed
import com.xirfadnet.app.ui.components.ScrollPage
import com.xirfadnet.app.ui.components.SkeletonBox
import com.xirfadnet.app.ui.components.SwitchBox
import com.xirfadnet.app.ui.components.TitledCard
import com.xirfadnet.app.ui.components.XnButton
import com.xirfadnet.app.ui.components.gutter
import com.xirfadnet.app.ui.navigation.Navigator

/** The settings of the site (SiteSettingsPage.tsx). */
@Composable
fun AdminSettingsScreen(nav: Navigator, viewModel: AdminSettingsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val loaded by viewModel.loaded.collectAsStateWithLifecycle()
    ShowToasts(viewModel.messages, nav::say)
    ScrollPage(loaded.loading, viewModel::refresh, padding = AdminPadding) {
        Column(Modifier.gutter()) {
            PageHeader(stringResource(R.string.admin_nav_settings), description = stringResource(R.string.admin_settings_subtitle))
            val form = state.form
            val error = loaded.error.takeUnless { loaded.loading }
            when {
                form != null -> {
                    error?.let { RefreshFailed(it, viewModel::refresh, Modifier.padding(bottom = 24.dp)) }
                    SettingsForm(form, state.saving, viewModel)
                }
                error != null -> ErrorState(viewModel::refresh, error = error)
                else -> {
                    val loading = stringResource(R.string.app_loading)
                    SkeletonBox(Modifier.fillMaxWidth().height(384.dp).semantics { contentDescription = loading })
                }
            }
        }
    }
}

@Composable
private fun SettingsForm(form: SiteSettings, saving: Boolean, viewModel: AdminSettingsViewModel) {
    val edit = viewModel::edit
    Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
        TitledCard(stringResource(R.string.admin_settings_contact)) {
            FormField(
                form.contactEmail, { v -> edit { it.copy(contactEmail = v) } }, R.string.fields_email, ltr = true, keyboardType = KeyboardType.Email,
            )
            FormField(
                form.contactPhone, { v -> edit { it.copy(contactPhone = v) } }, R.string.fields_phone, ltr = true, keyboardType = KeyboardType.Phone,
            )
            FormField(
                form.contactWhatsapp, { v -> edit { it.copy(contactWhatsapp = v) } }, R.string.fields_whatsapp, ltr = true,
                keyboardType = KeyboardType.Phone,
            )
            FormField(form.address, { v -> edit { it.copy(address = v) } }, R.string.admin_settings_address)
        }
        TitledCard(stringResource(R.string.admin_settings_announcement), subtitle = stringResource(R.string.admin_settings_announcementDesc)) {
            SwitchBox(stringResource(R.string.admin_settings_showBanner), form.announcementEnabled, { v -> edit { it.copy(announcementEnabled = v) } })
            Announcement(form.announcementFr, R.string.admin_named_nameFr) { v -> edit { it.copy(announcementFr = v) } }
            Announcement(form.announcementEn, R.string.admin_named_nameEn) { v -> edit { it.copy(announcementEn = v) } }
            Announcement(form.announcementAr, R.string.admin_named_nameAr) { v -> edit { it.copy(announcementAr = v) } }
        }
        TitledCard(stringResource(R.string.admin_settings_moderation)) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SwitchBox(
                    stringResource(R.string.admin_settings_requireApproval), form.requireJobApproval,
                    { v -> edit { it.copy(requireJobApproval = v) } }, description = stringResource(R.string.admin_settings_requireApprovalDesc),
                )
                SwitchBox(
                    stringResource(R.string.admin_settings_requireTenderApproval), form.requireTenderApproval,
                    { v -> edit { it.copy(requireTenderApproval = v) } }, description = stringResource(R.string.admin_settings_requireTenderApprovalDesc),
                )
            }
        }
        XnButton(stringResource(R.string.common_saveChanges), viewModel::save, Modifier.align(Alignment.End), ButtonKind.Accent, loading = saving)
    }
}

/** The text of the banner in one language. */
@Composable
private fun Announcement(text: String, @StringRes language: Int, onChange: (String) -> Unit) =
    FormField(text, onChange, language, singleLine = false, rows = 2)
