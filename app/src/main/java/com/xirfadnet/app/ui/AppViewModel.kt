package com.xirfadnet.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.core.i18n.LanguageManager
import com.xirfadnet.app.core.network.Connectivity
import com.xirfadnet.app.core.ui.Notices
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.data.auth.AuthRepository
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.auth.user
import com.xirfadnet.app.data.messaging.LiveUpdates
import com.xirfadnet.app.data.messaging.Outbox
import com.xirfadnet.app.data.messaging.UnreadCounts
import com.xirfadnet.app.data.model.SiteSettings
import com.xirfadnet.app.data.prefs.PreferencesRepository
import com.xirfadnet.app.data.prefs.ThemeMode
import com.xirfadnet.app.data.reference.ReferenceRepository
import com.xirfadnet.app.data.supabase.SupabaseConfig
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** State shared by the whole app: session, theme and language. */
@HiltViewModel
class AppViewModel @Inject constructor(
    private val auth: AuthRepository,
    private val prefs: PreferencesRepository,
    private val languages: LanguageManager,
    private val reference: ReferenceRepository,
    private val live: LiveUpdates,
    private val outbox: Outbox,
    connectivity: Connectivity,
    config: SupabaseConfig,
    later: Notices,
) : ViewModel() {
    val isConfigured: Boolean = config.isConfigured

    /** Host of the website (xirfadnet.com): only its links are opened as deep links. */
    val siteHost: String = runCatching { java.net.URI(config.siteUrl).host }.getOrNull() ?: "xirfadnet.com"

    /** The public website address, for share links. */
    val siteUrl: String = config.siteUrl
    val authState: StateFlow<AuthState> = auth.state

    /** The colours the user has chosen; null until they are read from the phone. */
    val theme: StateFlow<ThemeMode?> = prefs.theme.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** The first page can be drawn, for the right user and in the right colours; the splash screen stays until then. */
    val isReady: Boolean get() = theme.value != null && (!isConfigured || authState.value != AuthState.Loading)

    val language: AppLanguage get() = languages.current()

    val online: StateFlow<Boolean> = connectivity.online
    val settings: StateFlow<SiteSettings?> = reference.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    /** Unread messages and notifications for the Messages tab and the bell. */
    val unread: StateFlow<UnreadCounts> = live.unread

    /** Messages of work that went on after its page was left, such as sending a document. */
    val notices: Flow<UiText> = later.messages

    private var away = false

    /** How often the user came back to the app. */
    private val returns = MutableStateFlow(0)

    /** Realtime runs only while the app is on screen. */
    fun foreground(visible: Boolean) {
        if (!isConfigured) return
        if (visible) {
            live.start()
            if (away) returns.value++
        } else {
            live.stop()
        }
        away = !visible
    }

    private val _announcementDismissed = MutableStateFlow(false)

    /** Like the website, the announcement can be closed for the rest of the session. */
    val announcementDismissed: StateFlow<Boolean> = _announcementDismissed.asStateFlow()

    init {
        if (isConfigured) {
            // When the network or the user comes back, what is missing or old is asked for at once
            val chances = combine(connectivity.online, returns) { online, _ -> online }
            viewModelScope.launch { chances.collectLatest { online -> if (online) reference.keepCurrent() } }
            viewModelScope.launch { chances.drop(1).collectLatest { online -> if (online) catchUp() } }
        }
    }

    private suspend fun catchUp() {
        outbox.retry()
        val user = auth.state.value.user ?: return
        if (user.profile == null || !user.adminChecked) auth.refreshProfile()
    }

    /** Asks for the profile of whoever is logged in. */
    suspend fun loadProfile() = auth.refreshProfile()

    fun dismissAnnouncement() {
        _announcementDismissed.value = true
    }

    fun setTheme(mode: ThemeMode) {
        viewModelScope.launch { prefs.setTheme(mode) }
    }

    /** Applies the language (the activity is recreated) and stores it on the profile, like the website. */
    fun setLanguage(language: AppLanguage) {
        if (language == languages.current()) return
        viewModelScope.launch { auth.saveLanguage(language) }
        languages.set(language)
    }

    fun signOut() {
        viewModelScope.launch { auth.signOut() }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
