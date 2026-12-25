package com.xirfadnet.app.ui.profile

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.Txt
import com.xirfadnet.app.core.load.Loaded
import com.xirfadnet.app.core.load.Topic
import com.xirfadnet.app.core.load.WHILE_SHOWN
import com.xirfadnet.app.core.load.finish
import com.xirfadnet.app.core.result.AppError
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.result.ErrorKind
import com.xirfadnet.app.core.result.onFailure
import com.xirfadnet.app.core.result.onSuccess
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.core.ui.kept
import com.xirfadnet.app.data.auth.role
import com.xirfadnet.app.data.auth.user
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.data.model.WorkerProfileData
import com.xirfadnet.app.data.model.with
import com.xirfadnet.app.data.profile.ProfileRepository
import com.xirfadnet.app.ui.PageTools
import com.xirfadnet.app.ui.account.AccountViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import javax.inject.Inject

data class ProfileEditState(
    /** Null until the profile is there. */
    val form: ProfileForm? = null,
    /** Something is typed that is not saved. */
    val changed: Boolean = false,
    val errors: Map<String, Int> = emptyMap(),
    val saving: Boolean = false,
    /** The new picture of the user while it is sent. */
    val avatar: Uri? = null,
    /** Pictures of the work while they are sent. */
    val sending: List<Uri> = emptyList(),
    /** The pictures that were sent from this page, by the address they have now: they need not be loaded from there. */
    val picked: Map<String, Uri> = emptyMap(),
) {
    /** Where the picture with this address is shown from. */
    fun shown(url: String): String = picked[url]?.toString() ?: url
}

/**
 * The user's own profile (ProfileEdit.tsx). What is typed stays until it is saved, also when the profile is loaded again
 * meanwhile or when Android closes the app. Pictures are saved at once, as on the website.
 */
@HiltViewModel
class ProfileEditViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val tools: PageTools,
    private val profiles: ProfileRepository,
) : AccountViewModel(tools) {
    /** What is typed, and the profile it was typed over (null until that is known). */
    @Serializable
    private data class Typed(val form: ProfileForm = ProfileForm(), val before: ProfileForm? = null)

    private val isWorker = tools.auth.state.value.role == Role.Worker
    private val worker = load(Topic.Profile, saved = copies.workerProfile) { profiles.worker(userId) }
    private val employer = load(Topic.Profile, saved = copies.employerProfile) { profiles.employer(userId) }

    private val typed = handle.kept("form", Typed(), Typed.serializer())
    private val _state = MutableStateFlow(ProfileEditState())
    val state: StateFlow<ProfileEditState> = _state.asStateFlow()

    /** What only workers or only employers have. */
    val details: StateFlow<Loaded<Any>> = if (isWorker) worker.state else employer.state

    /** The pictures of a worker's work. */
    val photos: StateFlow<List<String>> = worker.state.map { it.value?.profile?.portfolioPhotos.orEmpty() }.stateIn(viewModelScope, WHILE_SHOWN, emptyList())
    private val oneByOne = Mutex()

    init {
        show()
        viewModelScope.launch { combine(tools.auth.state, details) { _, _ -> }.collect { follow() } }
    }

    fun refresh() = if (isWorker) worker.refresh() else employer.refresh()

    // --- the form

    /** The profile as it is now; null as long as a part of it is missing. */
    private fun profile(): ProfileForm? = tools.auth.state.value.user?.profile?.let { profile ->
        if (isWorker) {
            worker.state.value.value?.let { ProfileForm.ofWorker(profile, it) }
        } else {
            employer.state.value.value?.let { ProfileForm.ofEmployer(profile, it) }
        }
    }

    /** The form shows the profile as it is now, but for what the user has changed. */
    private fun follow() {
        val now = profile()
        if (now != null && !_state.value.saving) {
            typed.update { Typed(if (it.before == null) now else it.form.rebased(it.before, now), now) }
        }
        show()
    }

    private fun show() {
        val (form, before) = typed.value
        if (before == null) return
        _state.update { it.copy(form = form, changed = form != before, errors = if (it.errors.isEmpty()) it.errors else form.mistakes()) }
    }

    private fun ProfileForm.mistakes() = if (isWorker) validateWorker() else validateEmployer()

    fun edit(change: (ProfileForm) -> ProfileForm) {
        typed.update { it.copy(form = change(it.form)) }
        show()
    }

    fun save() {
        val (form, before) = typed.value
        if (before == null || _state.value.saving) return
        val errors = form.mistakes()
        _state.update { it.copy(errors = errors, saving = errors.isEmpty()) }
        if (errors.isEmpty()) finish { send(form, before) }
    }

    private suspend fun send(form: ProfileForm, before: ProfileForm) {
        val result = if (isWorker) {
            val input = form.toWorkerInput()
            worker.change({ it.with(input) }) { profiles.saveWorker(userId, input, before.toWorkerInput()) }
        } else {
            val input = form.toEmployerInput()
            employer.change({ it.with(input) }) { profiles.saveEmployer(userId, input, before.toEmployerInput()) }
        }
        result.onSuccess {
            typed.update { it.copy(before = form) } // something else may be typed by now
            tools.auth.profileChanged { it.with(form.personal()) }
        }
        _state.update { it.copy(saving = false) }
        follow()
        result.tell(UiText.Res(R.string.common_saved), Topic.Profile)
    }

    // --- pictures

    fun changeAvatar(uri: Uri) {
        if (_state.value.avatar != null) return
        _state.update { it.copy(avatar = uri) }
        finish {
            val result = profiles.changeAvatar(userId, uri, tools.auth.state.value.user?.profile?.avatarUrl).onSuccess { url ->
                _state.update { it.copy(picked = it.picked + (url to uri)) }
                tools.auth.profileChanged { it.copy(avatarUrl = url) }
            }
            _state.update { it.copy(avatar = null) }
            result.tell(UiText.Res(R.string.profile_photoUpdated), Topic.Profile)
        }
    }

    /** Sends pictures of the work, as many as there is room for. */
    fun addPhotos(uris: List<Uri>) {
        val sending = _state.value.sending
        val shown = worker.state.value.value?.profile?.portfolioPhotos ?: return
        val chosen = (uris.distinct() - sending.toSet()).take(maxOf(0, ProfileRepository.MAX_PORTFOLIO - shown.size - sending.size))
        _state.update { it.copy(sending = sending + chosen) }
        if (chosen.isNotEmpty()) finish { oneByOne.withLock { send(chosen) } }
    }

    /** One after the other, so that those that were sent stay when the connection is lost. */
    private suspend fun send(pictures: List<Uri>) {
        var added = 0
        var refusal: AppError? = null
        for (picture in pictures) {
            if (refusal?.kind?.isTemporary == true) break // the next ones would fail as well
            add(picture).onSuccess { added++ }.onFailure { refusal = it }
        }
        _state.update { it.copy(sending = it.sending - pictures.toSet()) }
        if (added > 0) AppResult.Success(added).tell(Txt.profile_photosAdded(added), Topic.Profile)
        refusal?.let { messages.show(it.message) }
    }

    private suspend fun add(picture: Uri): AppResult<List<String>> = when (val sent = profiles.uploadPhoto(userId, picture)) {
        is AppResult.Failure -> sent
        is AppResult.Success -> {
            val url = sent.value
            _state.update { it.copy(sending = it.sending - picture, picked = it.picked + (url to picture)) }
            changePhotos({ it - url + url }) { profiles.addPhoto(userId, url) }
        }
    }

    fun removePhoto(url: String) {
        finish { changePhotos({ it - url }) { profiles.removePhoto(userId, url) }.onFailure { messages.show(it.message) }.announce(Topic.Profile) }
    }

    /** Shows a [change] of the pictures at once, and then those the server has. */
    private suspend fun changePhotos(change: (List<String>) -> List<String>, send: suspend () -> AppResult<List<String>>) =
        worker.change({ it.withPhotos(change(it.profile.portfolioPhotos)) }, send).onSuccess { now -> worker.update { it.withPhotos(now) } }
}

private fun WorkerProfileData.withPhotos(photos: List<String>) = copy(profile = profile.copy(portfolioPhotos = photos))
