package com.xirfadnet.app.ui.tenders

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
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
import com.xirfadnet.app.ui.navigation.SiteUrls
import com.xirfadnet.app.core.i18n.Txt
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.core.validation.Validators
import com.xirfadnet.app.data.auth.AuthRepository
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.model.SavedTender
import com.xirfadnet.app.data.model.TenderInput
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.data.reference.ReferenceRepository
import com.xirfadnet.app.data.supabase.SupabaseConfig
import com.xirfadnet.app.data.tenders.SavedTendersStore
import com.xirfadnet.app.data.tenders.TenderRepository
import com.xirfadnet.app.ui.components.ErrorBanner
import com.xirfadnet.app.ui.components.FormField
import com.xirfadnet.app.ui.components.InfoBox
import com.xirfadnet.app.ui.components.Intents
import com.xirfadnet.app.ui.components.LoadingButton
import com.xirfadnet.app.ui.components.LocationPicker
import com.xirfadnet.app.ui.components.TradePicker
import com.xirfadnet.app.ui.components.XnCard
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.components.whatsappLink
import com.xirfadnet.app.ui.jobs.PageTitle
import com.xirfadnet.app.ui.theme.LocalExtraColors
import com.xirfadnet.app.ui.work.DateField
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Limits of TenderNew.tsx (zod). */
object TenderRules {
    const val TITLE_MIN = 5
    const val TITLE_MAX = 140
    const val DESCRIPTION_MIN = 20
    const val DESCRIPTION_MAX = 4000
    const val NAME_MIN = 2
    const val NAME_MAX = 120
    const val BUDGET_MAX = 1_000_000_000L
    const val QUOTE_MESSAGE_MAX = 2000
}

/** The tender form as text fields hold it. */
data class TenderForm(
    val title: String = "",
    val description: String = "",
    val tradeId: Int? = null,
    val locationId: Int? = null,
    val budgetMin: String = "",
    val budgetMax: String = "",
    /** ISO date or empty. */
    val deadline: String = "",
    val contactName: String = "",
    val contactPhone: String = "",
    val contactWhatsapp: String = "",
    val contactEmail: String = "",
) {
    fun validate(): Map<String, Int> = buildMap {
        Validators.text(title, TenderRules.TITLE_MIN, TenderRules.TITLE_MAX)?.let { put("title", it) }
        Validators.text(description, TenderRules.DESCRIPTION_MIN, TenderRules.DESCRIPTION_MAX)?.let { put("description", it) }
        if (locationId == null) put("location", R.string.validation_required)
        Validators.optionalInt(budgetMin, 0, TenderRules.BUDGET_MAX)?.let { put("budgetMin", it) }
        (Validators.optionalInt(budgetMax, 0, TenderRules.BUDGET_MAX) ?: budgetOrderError())?.let { put("budgetMax", it) }
        Validators.text(contactName, TenderRules.NAME_MIN, TenderRules.NAME_MAX)?.let { put("name", it) }
        Validators.phone(contactPhone)?.let { put("phone", it) }
        Validators.optionalPhone(contactWhatsapp)?.let { put("whatsapp", it) }
        if (contactEmail.isNotBlank()) Validators.email(contactEmail)?.let { put("email", it) }
    }

    /** validation.budgetOrder: the minimum must not exceed the maximum. */
    private fun budgetOrderError(): Int? {
        val min = budgetMin.trim().toLongOrNull() ?: return null
        val max = budgetMax.trim().toLongOrNull() ?: return null
        return if (min > max) R.string.validation_budgetOrder else null
    }

    /** Call only when [validate] is empty. */
    fun toInput() = TenderInput(
        title = title.trim(),
        description = description.trim(),
        tradeId = tradeId,
        locationId = requireNotNull(locationId),
        budgetMin = budgetMin.trim().toLongOrNull(),
        budgetMax = budgetMax.trim().toLongOrNull(),
        deadline = deadline.ifBlank { null },
        contactName = contactName.trim(),
        contactPhone = contactPhone.trim(),
        contactWhatsapp = contactWhatsapp.trim().ifEmpty { null },
        contactEmail = contactEmail.trim().ifEmpty { null },
    )

    companion object {
        /**
         * Pre-filled from the signed-in profile, as TenderNew.tsx. Phone accounts have no real
         * e-mail: their internal login address is never shown.
         */
        fun of(user: AuthState.SignedIn): TenderForm {
            val p = user.profile
            return TenderForm(
                locationId = p?.locationId,
                contactName = p?.fullName.orEmpty(),
                contactPhone = p?.phone.orEmpty(),
                contactWhatsapp = p?.whatsapp.orEmpty(),
                contactEmail = if (user.isPhoneAccount) "" else user.login,
            )
        }
    }
}

/** The posted screen: the private management link to keep. */
data class PostedTender(val id: String, val token: String, val approved: Boolean)

data class TenderNewState(
    val form: TenderForm = TenderForm(),
    val errors: Map<String, Int> = emptyMap(),
    val saving: Boolean = false,
    val signedIn: Boolean = false,
    val posted: PostedTender? = null,
)

@HiltViewModel
class TenderNewViewModel @Inject constructor(
    private val auth: AuthRepository,
    private val repository: TenderRepository,
    private val saved: SavedTendersStore,
    reference: ReferenceRepository,
    private val config: SupabaseConfig,
) : ViewModel() {
    private val _state = MutableStateFlow(TenderNewState())
    val state: StateFlow<TenderNewState> = _state.asStateFlow()
    val reference: StateFlow<ReferenceData> = reference.data.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), ReferenceData())
    private val _messages = MutableSharedFlow<UiText>(extraBufferCapacity = 2)
    val messages: SharedFlow<UiText> = _messages.asSharedFlow()

    init {
        viewModelScope.launch {
            val a = auth.state.first { it !is AuthState.Loading }
            if (a is AuthState.SignedIn) _state.update { it.copy(signedIn = true, form = TenderForm.of(a)) }
        }
    }

    fun manageLink(token: String): String = manageUrl(config.siteUrl, token)

    fun edit(transform: (TenderForm) -> TenderForm) = _state.update { s ->
        val form = transform(s.form)
        s.copy(form = form, errors = if (s.errors.isEmpty()) s.errors else form.validate())
    }

    fun submit() {
        val s = _state.value
        if (s.saving) return
        val errors = s.form.validate()
        _state.update { it.copy(errors = errors) }
        if (errors.isNotEmpty()) return
        viewModelScope.launch {
            _state.update { it.copy(saving = true) }
            when (val r = repository.create(s.form.toInput())) {
                is AppResult.Success -> {
                    val c = r.value
                    saved.save(SavedTender(c.id, c.manageToken, s.form.title.trim(), Instant.now().toString()))
                    _state.update { it.copy(posted = PostedTender(c.id, c.manageToken, c.isApproved)) }
                }
                is AppResult.Failure -> _messages.emit(r.error.message)
            }
            _state.update { it.copy(saving = false) }
        }
    }

    private companion object {
        const val STOP_MS = 5_000L
    }
}

/** lib/tenderLinks.ts manageUrl */
fun manageUrl(siteUrl: String, token: String): String = SiteUrls.manageUrl(siteUrl, token)

data class TenderNewActions(
    val manage: (String) -> Unit,
    val backToList: () -> Unit,
    val terms: () -> Unit,
    val message: (String) -> Unit,
)

/** TenderNew.tsx: the form, then the "posted" screen with the private management link. */
@Composable
fun TenderNewScreen(actions: TenderNewActions, viewModel: TenderNewViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val ref by viewModel.reference.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(viewModel) { viewModel.messages.collect { actions.message(it.resolve(context)) } }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        val posted = state.posted
        if (posted != null) {
            Posted(posted, viewModel.manageLink(posted.token), actions)
        } else {
            PageTitle(stringResource(R.string.tenders_newTitle), stringResource(R.string.tenders_newSubtitle))
            if (!state.signedIn) {
                InfoBox {
                    Row {
                        Icon(Icons.Outlined.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.tenders_noAccountNote), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            XnCard(padding = 20.dp) { ProjectFields(state, ref, viewModel) }
            XnCard(padding = 20.dp) { ContactFields(state, viewModel) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.tenders_termsNote), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f, fill = false))
                TextButton(onClick = actions.terms) { Text(stringResource(R.string.nav_terms)) }
            }
            LoadingButton(stringResource(R.string.tenders_publish), onClick = viewModel::submit, loading = state.saving, accent = true)
        }
    }
}

@Composable
private fun ProjectFields(state: TenderNewState, ref: ReferenceData, viewModel: TenderNewViewModel) {
    val f = state.form
    val e = state.errors
    val lang = currentLanguage()
    FormField(f.title, { v -> viewModel.edit { it.copy(title = v.take(TenderRules.TITLE_MAX)) } }, R.string.tenders_fTitle, error = e["title"],
        hint = R.string.tenders_fTitleHint, required = true)
    FormField(f.description, { v -> viewModel.edit { it.copy(description = v.take(TenderRules.DESCRIPTION_MAX)) } }, R.string.tenders_fDescription,
        error = e["description"], hint = R.string.tenders_fDescriptionHint, required = true, singleLine = false)
    TradePicker(ref.trades, f.tradeId, { v -> viewModel.edit { it.copy(tradeId = v) } }, lang, Modifier.fillMaxWidth(),
        label = stringResource(R.string.tenders_fTrade), emptyLabel = stringResource(R.string.tenders_anyTrade))
    Spacer(Modifier.height(8.dp))
    LocationPicker(
        ref.locations, f.locationId, { v -> viewModel.edit { it.copy(locationId = v) } }, lang, Modifier.fillMaxWidth(),
        label = stringResource(R.string.jobForm_location) + " *", emptyLabel = stringResource(R.string.fields_chooseLocation),
        error = e["location"]?.let { stringResource(it) },
    )
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FormField(f.budgetMin, { v -> viewModel.edit { it.copy(budgetMin = v.filter(Char::isDigit)) } }, R.string.tenders_fBudgetMin,
            error = e["budgetMin"], ltr = true, keyboardType = KeyboardType.Number, modifier = Modifier.weight(1f))
        FormField(f.budgetMax, { v -> viewModel.edit { it.copy(budgetMax = v.filter(Char::isDigit)) } }, R.string.tenders_fBudgetMax,
            error = e["budgetMax"], ltr = true, keyboardType = KeyboardType.Number, modifier = Modifier.weight(1f))
    }
    DateField(f.deadline, R.string.tenders_fDeadline) { v -> viewModel.edit { it.copy(deadline = v) } }
    Text(stringResource(R.string.tenders_fDeadlineHint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, top = 4.dp))
}

@Composable
private fun ContactFields(state: TenderNewState, viewModel: TenderNewViewModel) {
    val f = state.form
    val e = state.errors
    Text(stringResource(R.string.tenders_contactTitle), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(bottom = 8.dp).semantics { heading() })
    FormField(f.contactName, { v -> viewModel.edit { it.copy(contactName = v.take(TenderRules.NAME_MAX)) } }, R.string.fields_fullName,
        error = e["name"], required = true)
    FormField(f.contactPhone, { v -> viewModel.edit { it.copy(contactPhone = v) } }, R.string.fields_phone, error = e["phone"], required = true,
        ltr = true, keyboardType = KeyboardType.Phone, placeholder = "+253 77 12 34 56")
    FormField(f.contactWhatsapp, { v -> viewModel.edit { it.copy(contactWhatsapp = v) } }, R.string.fields_whatsapp, error = e["whatsapp"],
        ltr = true, keyboardType = KeyboardType.Phone)
    FormField(f.contactEmail, { v -> viewModel.edit { it.copy(contactEmail = v) } }, R.string.tenders_fEmail, error = e["email"],
        ltr = true, keyboardType = KeyboardType.Email)
    Text(stringResource(R.string.tenders_contactPrivacy), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Posted(posted: PostedTender, link: String, actions: TenderNewActions) {
    val context = LocalContext.current
    val extra = LocalExtraColors.current
    val copied = stringResource(R.string.tenders_copied)
    val waText = Txt.tenders_waSelf(link).resolve(context)
    XnCard(padding = 24.dp) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = extra.success, modifier = Modifier.size(56.dp))
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.tenders_postedTitle), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
            Spacer(Modifier.height(6.dp))
            Text(stringResource(if (posted.approved) R.string.tenders_postedLive else R.string.tenders_postedReview), textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(20.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.large)
                .border(2.dp, extra.accent.copy(alpha = 0.5f), MaterialTheme.shapes.large)
                .background(extra.accent.copy(alpha = 0.05f))
                .padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Key, contentDescription = null, tint = extra.accent, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.tenders_manageLinkTitle), fontWeight = FontWeight.SemiBold)
            }
            Text(stringResource(R.string.tenders_manageLinkText), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(10.dp))
            Text(
                link,
                style = TextStyle(fontFamily = FontFamily.Monospace, textDirection = TextDirection.Ltr),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(12.dp)
                    .testTag("manage-link"),
            )
            Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { copy(context, link); actions.message(copied) }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.tenders_copyLink), modifier = Modifier.padding(start = 6.dp))
                }
                Button(
                    onClick = { Intents.open(context, whatsappLink("", waText).toUri()) },
                    modifier = Modifier.heightIn(min = 48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = extra.success, contentColor = Color.White),
                ) { Text(stringResource(R.string.app_whatsapp)) }
                Button(onClick = { actions.manage(posted.token) }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.tenders_openManage), modifier = Modifier.padding(start = 6.dp))
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            OutlinedButton(onClick = actions.backToList, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.tenders_backToList)) }
        }
    }
}

private fun copy(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("XirfadNet", text))
}
