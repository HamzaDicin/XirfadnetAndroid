package com.xirfadnet.app.ui.info

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.datastore.preferences.core.edit
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.xirfadnet.app.R
import com.xirfadnet.app.core.result.AppError
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.ui.asString
import com.xirfadnet.app.core.ui.kept
import com.xirfadnet.app.core.validation.Validators
import com.xirfadnet.app.data.model.SiteSettings
import com.xirfadnet.app.data.reference.ReferenceRepository
import com.xirfadnet.app.data.support.SupportRepository
import com.xirfadnet.app.ui.components.ButtonKind
import com.xirfadnet.app.ui.components.ErrorBanner
import com.xirfadnet.app.ui.components.FormErrors
import com.xirfadnet.app.ui.components.FormField
import com.xirfadnet.app.ui.components.Intents
import com.xirfadnet.app.ui.components.PageHeader
import com.xirfadnet.app.ui.components.PagePadding
import com.xirfadnet.app.ui.components.SkeletonBox
import com.xirfadnet.app.ui.components.WithFormErrors
import com.xirfadnet.app.ui.components.XnButton
import com.xirfadnet.app.ui.components.XnCard
import com.xirfadnet.app.ui.components.gutter
import com.xirfadnet.app.ui.components.whatsappLink
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.siteColors
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.put
import javax.inject.Inject

/** Contact.tsx limits. */
object ContactRules {
    const val MESSAGE_MIN = 5
    const val MESSAGE_MAX = 4000
}

@Serializable
data class ContactForm(
    val name: String = "",
    val email: String = "",
    val phone: String = "",
    val message: String = "",
    @Transient val errors: Map<String, Int> = emptyMap(),
    @Transient val busy: Boolean = false,
    @Transient val error: AppError? = null,
    val sent: Boolean = false,
)

@HiltViewModel
class ContactViewModel @Inject constructor(
    private val support: SupportRepository,
    reference: ReferenceRepository,
    handle: SavedStateHandle,
) : ViewModel() {
    private val _form = handle.kept("form", ContactForm())
    val form: StateFlow<ContactForm> = _form.asStateFlow()

    /** null while the cached settings are not there yet (first start offline). */
    val settings: StateFlow<SiteSettings?> = reference.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), null)

    /** Changes what is typed; [field] is no longer marked as wrong. */
    fun edit(field: String = "", change: (ContactForm) -> ContactForm) = _form.update { change(it).copy(error = null, errors = it.errors - field) }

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

/** Contact.tsx: a message to the team, and how to reach it otherwise. */
@Composable
fun ContactScreen(viewModel: ContactViewModel = hiltViewModel()) {
    val form by viewModel.form.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(PagePadding).gutter()) {
        PageHeader(stringResource(R.string.contact_title), description = stringResource(R.string.contact_subtitle))
        XnCard { if (form.sent) MessageSent(viewModel::sendAnother) else MessageForm(form, viewModel) }
        ReachUs(settings, Modifier.padding(top = 24.dp))
    }
}

@Composable
private fun MessageSent(onAnother: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Lucide.CheckCircle, contentDescription = null, tint = siteColors.success, modifier = Modifier.size(48.dp))
        Text(
            stringResource(R.string.contact_sentTitle), Modifier.padding(top = 16.dp).semantics { heading() },
            style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center,
        )
        Text(
            stringResource(R.string.contact_sentText), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyLarge,
            color = siteColors.mutedText, textAlign = TextAlign.Center,
        )
        XnButton(stringResource(R.string.contact_sendAnother), onAnother, Modifier.padding(top = 24.dp), kind = ButtonKind.Outline)
    }
}

@Composable
private fun MessageForm(form: ContactForm, viewModel: ContactViewModel) {
    val errors = remember { FormErrors() }
    WithFormErrors(errors) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            FormField(
                form.name, { v -> viewModel.edit("name") { it.copy(name = v) } }, R.string.fields_fullName, error = form.errors["name"], required = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words), autofill = ContentType.PersonFullName,
            )
            FormField(
                form.email, { v -> viewModel.edit("email") { it.copy(email = v) } }, R.string.fields_email, error = form.errors["email"], required = true,
                ltr = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, autoCorrectEnabled = false),
                autofill = ContentType.EmailAddress,
            )
            FormField(
                form.phone, { v -> viewModel.edit("phone") { it.copy(phone = v) } }, R.string.fields_phoneOptional, error = form.errors["phone"],
                ltr = true, keyboardType = KeyboardType.Phone, placeholder = "+253 77 …", autofill = ContentType.PhoneNumber,
            )
            FormField(
                form.message, { v -> viewModel.edit("message") { it.copy(message = v) } }, R.string.fields_message, error = form.errors["message"],
                required = true, singleLine = false, rows = 6, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            form.error?.let { ErrorBanner(it.message.asString()) }
            XnButton(
                stringResource(R.string.contact_send),
                {
                    viewModel.send()
                    errors.showFirst()
                },
                kind = ButtonKind.Accent, icon = Lucide.Send, loading = form.busy,
            )
        }
    }
}

@Composable
private fun ReachUs(settings: SiteSettings?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val c = siteColors
    XnCard(modifier) {
        Text(stringResource(R.string.contact_reachUs), style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
        if (settings == null) {
            SkeletonBox(Modifier.padding(top = 16.dp).fillMaxWidth().height(112.dp))
            return@XnCard
        }
        Column(Modifier.padding(top = 4.dp)) {
            Way(Lucide.Mail, settings.contactEmail, c.primary, ltr = true) { Intents.email(context, settings.contactEmail) }
            Way(Lucide.Phone, settings.contactPhone, c.primary, ltr = true) { Intents.dial(context, settings.contactPhone) }
            Way(Lucide.MessageCircle, stringResource(R.string.app_whatsapp), c.success) {
                Intents.open(context, whatsappLink(settings.contactWhatsapp).toUri())
            }
            Way(Lucide.MapPin, settings.address, c.primary, onClick = null)
        }
    }
}

/** One way to reach the team; nothing is shown for what the site does not give. */
@Composable
private fun Way(icon: ImageVector, text: String, tint: Color, ltr: Boolean = false, onClick: (() -> Unit)?) {
    if (text.isBlank()) return
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).heightIn(min = 44.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium.copy(textDirection = if (ltr) TextDirection.Ltr else TextDirection.Content))
    }
}
