package com.xirfadnet.app.ui.profile

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xirfadnet.app.core.i18n.Txt
import com.xirfadnet.app.core.result.AppError
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.core.ui.uiText
import com.xirfadnet.app.data.auth.AuthRepository
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.data.profile.ProfileRepository
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.data.reference.ReferenceRepository
import com.xirfadnet.app.R
import dagger.hilt.android.lifecycle.HiltViewModel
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
import javax.inject.Inject

data class ProfileEditState(
    val loading: Boolean = true,
    val loadError: AppError? = null,
    val userId: String = "",
    val role: Role = Role.Worker,
    val avatarUrl: String? = null,
    val form: ProfileForm = ProfileForm(),
    val saved: ProfileForm = ProfileForm(),
    val errors: Map<String, Int> = emptyMap(),
    val saving: Boolean = false,
    val avatarBusy: Boolean = false,
    val portfolio: List<String> = emptyList(),
    val portfolioBusy: Boolean = false,
) {
    /** The website enables "Save changes" only when the form is dirty. */
    val dirty: Boolean get() = form != saved
}

@HiltViewModel
class ProfileEditViewModel @Inject constructor(
    private val auth: AuthRepository,
    private val profiles: ProfileRepository,
    reference: ReferenceRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(ProfileEditState())
    val state: StateFlow<ProfileEditState> = _state.asStateFlow()
    private val _messages = MutableSharedFlow<UiText>(extraBufferCapacity = 4)

    /** Snackbar texts (saved, photo updated, errors). */
    val messages: SharedFlow<UiText> = _messages.asSharedFlow()
    val reference: StateFlow<ReferenceData> = reference.data.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), ReferenceData())

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, loadError = null) }
            val me = auth.state.first { it !is AuthState.Loading } as? AuthState.SignedIn ?: return@launch
            val profile = me.profile ?: run {
                auth.refreshProfile()
                (auth.state.value as? AuthState.SignedIn)?.profile
            } ?: return@launch
            val loaded = if (profile.role == Role.Worker) {
                when (val r = profiles.worker(me.userId)) {
                    is AppResult.Failure -> Result.failure<Pair<ProfileForm, List<String>>>(LoadFailure(r.error))
                    is AppResult.Success -> Result.success(ProfileForm.ofWorker(profile, r.value) to r.value.profile.portfolioPhotos)
                }
            } else {
                when (val r = profiles.employer(me.userId)) {
                    is AppResult.Failure -> Result.failure(LoadFailure(r.error))
                    is AppResult.Success -> Result.success(ProfileForm.ofEmployer(profile, r.value) to emptyList())
                }
            }
            loaded.fold(
                onSuccess = { (form, photos) ->
                    _state.value = ProfileEditState(
                        loading = false,
                        userId = me.userId,
                        role = profile.role,
                        avatarUrl = profile.avatarUrl,
                        form = form,
                        saved = form,
                        portfolio = photos,
                    )
                },
                onFailure = { e -> _state.update { it.copy(loading = false, loadError = (e as LoadFailure).error) } },
            )
        }
    }

    private class LoadFailure(val error: AppError) : Exception()

    fun edit(transform: (ProfileForm) -> ProfileForm) = _state.update { s ->
        val next = transform(s.form)
        // re-validate only fields that already show an error, so typing clears them
        val errors = if (s.errors.isEmpty()) s.errors else validate(s.role, next).filterKeys { it in s.errors }
        s.copy(form = next, errors = errors)
    }

    private fun validate(role: Role, form: ProfileForm) = if (role == Role.Worker) form.validateWorker() else form.validateEmployer()

    fun addCertificate() = edit { f ->
        if (f.certificates.size >= ProfileRules.CERTIFICATES_MAX) f else f.copy(certificates = f.certificates + CertificateDraft())
    }

    fun removeCertificate(index: Int) = edit { f -> f.copy(certificates = f.certificates.filterIndexed { i, _ -> i != index }) }

    fun toggleSecondary(tradeId: Int) = edit { f ->
        f.copy(secondary = if (tradeId in f.secondary) f.secondary - tradeId else f.secondary + tradeId)
    }

    fun save() {
        val s = _state.value
        if (s.saving || s.loading) return
        val errors = validate(s.role, s.form)
        _state.update { it.copy(errors = errors) }
        if (errors.isNotEmpty()) return
        viewModelScope.launch {
            _state.update { it.copy(saving = true) }
            val r = if (s.role == Role.Worker) profiles.saveWorker(s.userId, s.form.toWorkerInput()) else profiles.saveEmployer(s.userId,
                s.form.toEmployerInput())
            when (r) {
                is AppResult.Success -> {
                    _state.update { it.copy(saving = false, saved = it.form) }
                    _messages.tryEmit(uiText(R.string.common_saved))
                    auth.refreshProfile()
                }
                is AppResult.Failure -> {
                    _state.update { it.copy(saving = false) }
                    _messages.tryEmit(r.error.message)
                }
            }
        }
    }

    fun changeAvatar(uri: Uri) {
        val s = _state.value
        if (s.avatarBusy) return
        viewModelScope.launch {
            _state.update { it.copy(avatarBusy = true) }
            when (val r = profiles.changeAvatar(s.userId, uri, s.avatarUrl)) {
                is AppResult.Success -> {
                    _state.update { it.copy(avatarBusy = false, avatarUrl = r.value) }
                    _messages.tryEmit(uiText(R.string.profile_photoUpdated))
                    auth.refreshProfile()
                }
                is AppResult.Failure -> {
                    _state.update { it.copy(avatarBusy = false) }
                    _messages.tryEmit(r.error.message)
                }
            }
        }
    }

    fun addPhotos(uris: List<Uri>) {
        val s = _state.value
        if (s.portfolioBusy || uris.isEmpty()) return
        viewModelScope.launch {
            _state.update { it.copy(portfolioBusy = true) }
            when (val r = profiles.addPortfolio(s.userId, s.portfolio, uris)) {
                is AppResult.Success -> {
                    val added = r.value.size - s.portfolio.size
                    _state.update { it.copy(portfolioBusy = false, portfolio = r.value) }
                    _messages.tryEmit(Txt.profile_photosAdded(added))
                }
                is AppResult.Failure -> {
                    _state.update { it.copy(portfolioBusy = false) }
                    _messages.tryEmit(r.error.message)
                }
            }
        }
    }

    fun removePhoto(url: String) {
        val s = _state.value
        viewModelScope.launch {
            when (val r = profiles.removePortfolio(s.userId, s.portfolio, url)) {
                is AppResult.Success -> _state.update { it.copy(portfolio = r.value) }
                is AppResult.Failure -> _messages.tryEmit(r.error.message)
            }
        }
    }

    private companion object {
        const val STOP_MS = 5_000L
    }
}
