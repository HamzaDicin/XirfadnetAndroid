package com.xirfadnet.app.ui.info

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.Mail
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.xirfadnet.app.R
import com.xirfadnet.app.core.result.AppError
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.ui.asString
import com.xirfadnet.app.core.validation.Validators
import com.xirfadnet.app.data.model.SiteSettings
import com.xirfadnet.app.data.reference.ReferenceRepository
import com.xirfadnet.app.data.support.SupportRepository
import com.xirfadnet.app.ui.components.ErrorBanner
import com.xirfadnet.app.ui.components.FormField
import com.xirfadnet.app.ui.components.Intents
import com.xirfadnet.app.ui.components.LoadingButton
import com.xirfadnet.app.ui.components.SkeletonBox
import com.xirfadnet.app.ui.components.XnCard
import com.xirfadnet.app.ui.components.telUri
import com.xirfadnet.app.ui.components.whatsappLink
import com.xirfadnet.app.ui.jobs.PageTitle
import com.xirfadnet.app.ui.theme.LocalExtraColors
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Contact.tsx limits. */
object ContactRules {
    const val MESSAGE_MIN = 5
    const val MESSAGE_MAX = 4000
}

data class ContactForm(
    val name: String = "",
    val email: String = "",
    val phone: String = "",
    val message: String = "",
    val errors: Map<String, Int> = emptyMap(),
    val busy: Boolean = false,
    val error: AppError? = null,
    val sent: Boolean = false,
)

@HiltViewModel
class ContactViewModel @Inject constructor(
    private val support: SupportRepository,
    reference: ReferenceRepository,
) : ViewModel() {
    private val _form = MutableStateFlow(ContactForm())
    val form: StateFlow<ContactForm> = _form.asStateFlow()

    /** null while the cached settings are not there yet (first start offline). */
    val settings: StateFlow<SiteSettings?> = reference.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), null)

    fun edit(transform: (ContactForm) -> ContactForm) = _form.update { transform(it).copy(error = null) }

    fun validate(f: ContactForm): Map<String, Int> = buildMap {
        Validators.name(f.name)?.let { put("name", it) }
        Validators.email(f.email)?.let { put("email", it) }
        Validators.optionalPhone(f.phone)?.let { put("phone", it) }
        Validators.text(f.message, ContactRules.MESSAGE_MIN, ContactRules.MESSAGE_MAX)?.let { put("message", it) }
    }

    fun send() {
        val f = _form.value
        val errors = validate(f)
        _form.value = f.copy(errors = errors)
        if (errors.isNotEmpty() || f.busy) return
        viewModelScope.launch {
            _form.update { it.copy(busy = true, error = null) }
            when (val r = support.sendContact(f.name, f.email, f.phone, f.message)) {
                is AppResult.Success -> _form.value = ContactForm(sent = true)
                is AppResult.Failure -> _form.update { it.copy(busy = false, error = r.error) }
            }
        }
    }

    fun sendAnother() {
        _form.value = ContactForm()
    }

    private companion object {
        const val STOP_MS = 5_000L
    }
}

@Composable
fun ContactScreen(viewModel: ContactViewModel = hiltViewModel()) {
    val form by viewModel.form.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        PageTitle(stringResource(R.string.contact_title), stringResource(R.string.contact_subtitle))
        XnCard(padding = 20.dp) {
            if (form.sent) Sent(viewModel::sendAnother) else ContactFields(form, viewModel)
        }
        ReachUs(settings)
    }
}

@Composable
private fun Sent(onAnother: () -> Unit) {
    Column(Modifier.padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = LocalExtraColors.current.success, modifier = Modifier.size(48.dp))
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.contact_sentTitle), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(stringResource(R.string.contact_sentText), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        OutlinedButton(onClick = onAnother) { Text(stringResource(R.string.contact_sendAnother)) }
    }
}

@Composable
private fun ContactFields(form: ContactForm, viewModel: ContactViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FormField(form.name, { v -> viewModel.edit { it.copy(name = v) } }, R.string.fields_fullName, error = form.errors["name"], required = true)
        FormField(form.email, { v -> viewModel.edit { it.copy(email = v) } }, R.string.fields_email, error = form.errors["email"], required = true,
            ltr = true, keyboardType = KeyboardType.Email)
        FormField(form.phone, { v -> viewModel.edit { it.copy(phone = v) } }, R.string.fields_phoneOptional, error = form.errors["phone"],
            ltr = true, keyboardType = KeyboardType.Phone, placeholder = "+253 77 …")
        FormField(form.message, { v -> viewModel.edit { it.copy(message = v) } }, R.string.fields_message, error = form.errors["message"], required = true,
            singleLine = false)
        form.error?.let { ErrorBanner(it.message.asString()) }
        LoadingButton(stringResource(R.string.contact_send), onClick = viewModel::send, loading = form.busy, accent = true)
    }
}

@Composable
private fun ReachUs(settings: SiteSettings?) {
    val context = LocalContext.current
    XnCard(padding = 20.dp) {
        Text(stringResource(R.string.contact_reachUs), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(12.dp))
        if (settings == null) {
            SkeletonBox(Modifier.height(112.dp).width(240.dp))
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ContactLine(Icons.Outlined.Mail, settings.contactEmail, ltr = true) { Intents.email(context, settings.contactEmail) }
                ContactLine(Icons.Outlined.Phone, settings.contactPhone, ltr = true) { Intents.open(context, telUri(settings.contactPhone)) }
                ContactLine(Icons.AutoMirrored.Outlined.Chat, stringResource(R.string.app_whatsapp), tint = LocalExtraColors.current.success) {
                    Intents.open(context, whatsappLink(settings.contactWhatsapp).toUri())
                }
                ContactLine(Icons.Outlined.Place, settings.address, onClick = null)
            }
        }
    }
}

@Composable
private fun ContactLine(
    icon: ImageVector,
    text: String,
    ltr: Boolean = false,
    tint: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.primary,
    onClick: (() -> Unit)?,
) {
    val style = if (ltr) MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr) else MaterialTheme.typography.bodyMedium
    val row: @Composable () -> Unit = {
        Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            Text(text, style = style)
        }
    }
    if (onClick != null) {
        androidx.compose.material3.TextButton(onClick = onClick, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) { row() }
    } else {
        row()
    }
}
