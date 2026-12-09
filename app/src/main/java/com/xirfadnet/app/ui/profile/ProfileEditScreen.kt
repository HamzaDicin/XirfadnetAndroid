package com.xirfadnet.app.ui.profile

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.localName
import com.xirfadnet.app.data.model.Availability
import com.xirfadnet.app.data.model.EmployerType
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.data.profile.ProfileRepository
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.ui.components.Avatar
import com.xirfadnet.app.ui.components.ErrorState
import com.xirfadnet.app.ui.components.FormField
import com.xirfadnet.app.ui.components.LoadingButton
import com.xirfadnet.app.ui.components.LocationPicker
import com.xirfadnet.app.ui.components.Picker
import com.xirfadnet.app.ui.components.PickerOption
import com.xirfadnet.app.ui.components.SkeletonBox
import com.xirfadnet.app.ui.components.TradePicker
import com.xirfadnet.app.ui.components.XnCard
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.jobs.PageTitle
import com.xirfadnet.app.ui.theme.LocalExtraColors

data class ProfileEditActions(
    val viewPublic: (String) -> Unit,
    val verification: () -> Unit,
    val message: (String) -> Unit,
)

@Composable
fun ProfileEditScreen(actions: ProfileEditActions, viewModel: ProfileEditViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val ref by viewModel.reference.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(viewModel) { viewModel.messages.collect { actions.message(it.resolve(context)) } }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            PageTitle(stringResource(R.string.profile_title), stringResource(R.string.profile_subtitle))
            when {
                state.loading -> {
                    SkeletonBox(Modifier.fillMaxWidth().height(96.dp))
                    SkeletonBox(Modifier.fillMaxWidth().height(320.dp))
                }
                state.loadError != null -> ErrorState(viewModel::load, error = state.loadError)
                else -> {
                    if (state.role == Role.Worker) {
                        OutlinedButton(onClick = { actions.viewPublic(state.userId) }) {
                            Icon(Icons.Outlined.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text(stringResource(R.string.profile_viewPublic), modifier = Modifier.padding(start = 6.dp))
                        }
                    }
                    AvatarCard(state, viewModel)
                    if (state.role == Role.Worker) WorkerFields(state, ref, viewModel, actions) else EmployerFields(state, ref, viewModel, actions)
                    if (state.role == Role.Worker) PortfolioCard(state, viewModel)
                }
            }
        }
        if (!state.loading && state.loadError == null) {
            HorizontalDivider()
            Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(12.dp)) {
                LoadingButton(stringResource(R.string.common_saveChanges), onClick = viewModel::save, loading = state.saving, accent = true,
                    enabled = state.dirty)
            }
        }
    }
}

@Composable
private fun AvatarCard(state: ProfileEditState, viewModel: ProfileEditViewModel) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(viewModel::changeAvatar) }
    val pick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    val extra = LocalExtraColors.current
    XnCard(padding = 20.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box {
                Avatar(state.avatarUrl, state.form.fullName.ifBlank { "?" }, 80.dp)
                Surface(
                    onClick = pick,
                    enabled = !state.avatarBusy,
                    shape = CircleShape,
                    color = extra.accent,
                    contentColor = extra.onAccent,
                    modifier = Modifier.align(Alignment.BottomEnd).size(36.dp).border(2.dp, MaterialTheme.colorScheme.surface, CircleShape),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.PhotoCamera, contentDescription = stringResource(R.string.profile_changePhoto), modifier = Modifier.size(18.dp))
                    }
                }
            }
            Spacer(Modifier.width(16.dp))
            Column {
                OutlinedButton(onClick = pick, enabled = !state.avatarBusy) {
                    if (state.avatarBusy) CircularProgressIndicator(Modifier.size(16.dp),
                        strokeWidth = 2.dp) else Text(stringResource(R.string.profile_changePhoto))
                }
                Text(stringResource(R.string.profile_photoHint), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun CardTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
    Spacer(Modifier.height(12.dp))
}

@Composable
private fun PersonalFields(state: ProfileEditState, ref: ReferenceData, viewModel: ProfileEditViewModel, nameLabel: Int) {
    val f = state.form
    val e = state.errors
    val lang = currentLanguage()
    FormField(f.fullName, { v -> viewModel.edit { it.copy(fullName = v) } }, nameLabel, error = e["fullName"], required = true)
    FormField(f.phone, { v -> viewModel.edit { it.copy(phone = v) } }, R.string.fields_phone, error = e["phone"], required = true, ltr = true,
        keyboardType = KeyboardType.Phone)
    FormField(f.whatsapp, { v -> viewModel.edit { it.copy(whatsapp = v) } }, R.string.fields_whatsapp, error = e["whatsapp"],
        hint = R.string.fields_whatsappHint,
        ltr = true, keyboardType = KeyboardType.Phone)
    LocationPicker(
        ref.locations, f.locationId, { v -> viewModel.edit { it.copy(locationId = v) } }, lang, Modifier.fillMaxWidth(),
        label = stringResource(R.string.fields_location), emptyLabel = stringResource(R.string.fields_chooseLocation),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorkerFields(state: ProfileEditState, ref: ReferenceData, viewModel: ProfileEditViewModel, actions: ProfileEditActions) {
    val f = state.form
    val e = state.errors
    val lang = currentLanguage()
    XnCard(padding = 20.dp) {
        CardTitle(stringResource(R.string.profile_personal))
        PersonalFields(state, ref, viewModel, R.string.fields_fullName)
    }
    XnCard(padding = 20.dp) {
        CardTitle(stringResource(R.string.profile_professional))
        TradePicker(
            ref.trades, f.mainTradeId, { v -> viewModel.edit { it.copy(mainTradeId = v) } }, lang, Modifier.fillMaxWidth(),
            label = stringResource(R.string.fields_mainTrade) + " *", emptyLabel = stringResource(R.string.fields_chooseTrade),
            error = e["mainTrade"]?.let { stringResource(it) },
        )
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.fields_secondaryTrades), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ref.trades.filter { it.id != f.mainTradeId }.forEach { t ->
                FilterChip(selected = t.id in f.secondary, onClick = { viewModel.toggleSecondary(t.id) }, label = { Text(t.localName(lang)) })
            }
        }
        Spacer(Modifier.height(8.dp))
        FormField(f.years, { v -> viewModel.edit { it.copy(years = v.filter(Char::isDigit)) } }, R.string.fields_yearsExperience, error = e["years"],
            keyboardType = KeyboardType.Number)
        FormField(f.dailyRate, { v -> viewModel.edit { it.copy(dailyRate = v.filter(Char::isDigit)) } }, R.string.fields_dailyRate, error = e["dailyRate"],
            hint = R.string.fields_dailyRateHint, keyboardType = KeyboardType.Number)
        Picker(
            stringResource(R.string.fields_availability),
            listOf(
                PickerOption(Availability.Available, stringResource(R.string.availability_available)),
                PickerOption(Availability.Busy, stringResource(R.string.availability_busy)),
            ),
            f.availability,
            { v -> viewModel.edit { it.copy(availability = v) } },
            Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        FormField(f.bio, { v -> viewModel.edit { it.copy(bio = v.take(ProfileRules.BIO_MAX)) } }, R.string.fields_bio, error = e["bio"],
            hint = R.string.fields_bioHint,
            singleLine = false)
    }
    CertificatesCard(state, viewModel, actions)
}

@Composable
private fun CertificatesCard(state: ProfileEditState, viewModel: ProfileEditViewModel, actions: ProfileEditActions) {
    val extra = LocalExtraColors.current
    XnCard(padding = 20.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Outlined.WorkspacePremium, contentDescription = null, tint = extra.accent)
            Text(stringResource(R.string.workers_certificates), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.semantics { heading() })
        }
        Text(stringResource(R.string.profile_certificatesDesc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton(onClick = actions.verification) { Text(stringResource(R.string.profile_verifyLink)) }
        state.form.certificates.forEachIndexed { i, c ->
            Column(
                Modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium).padding(12.dp),
            ) {
                FormField(c.title, { v -> viewModel.edit { f -> f.copy(certificates = f.certificates.replace(i) { it.copy(title = v) }) } },
                    R.string.fields_certTitle, error = state.errors["cert.$i.title"])
                FormField(c.issuer, { v -> viewModel.edit { f -> f.copy(certificates = f.certificates.replace(i) { it.copy(issuer = v) }) } },
                    R.string.fields_certIssuer, error = state.errors["cert.$i.issuer"])
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FormField(
                        c.year,
                        { v -> viewModel.edit { f -> f.copy(certificates = f.certificates.replace(i) { it.copy(year = v.filter(Char::isDigit)) }) } },
                        R.string.fields_certYear, error = state.errors["cert.$i.year"], keyboardType = KeyboardType.Number, modifier = Modifier.weight(1f))
                    IconButton(onClick = { viewModel.removeCertificate(i) }) {
                        Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.common_delete))
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        if (state.form.certificates.size < ProfileRules.CERTIFICATES_MAX) {
            OutlinedButton(onClick = viewModel::addCertificate) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.profile_addCertificate), modifier = Modifier.padding(start = 6.dp))
            }
        }
    }
}

private inline fun <T> List<T>.replace(index: Int, transform: (T) -> T): List<T> = mapIndexed { i, v -> if (i == index) transform(v) else v }

@Composable
private fun EmployerFields(state: ProfileEditState, ref: ReferenceData, viewModel: ProfileEditViewModel, actions: ProfileEditActions) {
    val f = state.form
    val company = f.employerType == EmployerType.Company
    XnCard(padding = 20.dp) {
        CardTitle(stringResource(R.string.profile_employerInfo))
        Picker(
            stringResource(R.string.fields_employerType),
            listOf(
                PickerOption(EmployerType.Individual, stringResource(R.string.employerType_individual)),
                PickerOption(EmployerType.Company, stringResource(R.string.employerType_company)),
            ),
            f.employerType,
            { v -> viewModel.edit { it.copy(employerType = v) } },
            Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        if (company) {
            FormField(f.companyName, { v -> viewModel.edit { it.copy(companyName = v) } }, R.string.fields_companyName,
                error = state.errors["companyName"], required = true)
        }
        PersonalFields(state, ref, viewModel, if (company) R.string.fields_contactName else R.string.fields_fullName)
        Spacer(Modifier.height(8.dp))
        FormField(f.description, { v -> viewModel.edit { it.copy(description = v.take(ProfileRules.DESCRIPTION_MAX)) } }, R.string.fields_description,
            error = state.errors["description"], hint = R.string.fields_employerDescHint, singleLine = false)
        if (company) {
            Text(stringResource(R.string.profile_companyDocNote), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = actions.verification) { Text(stringResource(R.string.profile_verifyLink)) }
        }
    }
}

private const val PORTFOLIO_COLUMNS = 3

@Composable
private fun PortfolioCard(state: ProfileEditState, viewModel: ProfileEditViewModel) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(ProfileRepository.MAX_PORTFOLIO)) { uris ->
        viewModel.addPhotos(uris)
    }
    XnCard(padding = 20.dp) {
        CardTitle(stringResource(R.string.workers_portfolio))
        Text(stringResource(R.string.profile_portfolioDesc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        val tiles: List<String?> = state.portfolio + if (state.portfolio.size < ProfileRepository.MAX_PORTFOLIO) listOf(null) else emptyList()
        tiles.chunked(PORTFOLIO_COLUMNS).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                row.forEach { url ->
                    Box(Modifier.weight(1f).aspectRatio(1f).clip(MaterialTheme.shapes.small)) {
                        if (url != null) {
                            AsyncImage(url, contentDescription = stringResource(R.string.workers_portfolioPhoto), contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant))
                            IconButton(
                                onClick = { viewModel.removePhoto(url) },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp)
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.6f)),
                            ) {
                                Icon(
                                    Icons.Outlined.Delete,
                                    contentDescription = stringResource(R.string.common_delete),
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        } else {
                            Column(
                                Modifier
                                    .fillMaxSize()
                                    .border(2.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small)
                                    .clickable(enabled = !state.portfolioBusy) {
                                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    },
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                if (state.portfolioBusy) CircularProgressIndicator(Modifier.size(24.dp)) else Icon(Icons.Outlined.AddPhotoAlternate,
                                    contentDescription = null)
                                Text(
                                    stringResource(if (state.portfolioBusy) R.string.common_uploading else R.string.profile_addPhotos),
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                        }
                    }
                }
                repeat(PORTFOLIO_COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Text(stringResource(R.string.profile_portfolioHint, ProfileRepository.MAX_PORTFOLIO), style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
