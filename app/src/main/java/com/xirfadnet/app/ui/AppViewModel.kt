package com.xirfadnet.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.core.i18n.LanguageManager
import com.xirfadnet.app.data.auth.AuthRepository
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.db.UserCache
import com.xirfadnet.app.data.prefs.PreferencesRepository
import com.xirfadnet.app.data.prefs.ThemeMode
import com.xirfadnet.app.core.network.Connectivity
import com.xirfadnet.app.data.model.SiteSettings
import com.xirfadnet.app.data.reference.ReferenceRepository
import com.xirfadnet.app.data.messaging.LiveUpdates
import com.xirfadnet.app.data.messaging.UnreadCounts
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import com.xirfadnet.app.data.supabase.SupabaseConfig
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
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
    connectivity: Connectivity,
    config: SupabaseConfig,
    private val userCache: UserCache,
) : ViewModel() {
    val isConfigured: Boolean = config.isConfigured

    /** Host of the website (xirfadnet.com): only its links are opened as deep links. */
    val siteHost: String = runCatching { java.net.URI(config.siteUrl).host }.getOrNull() ?: "xirfadnet.com"

    /** The public website address, for share links. */
    val siteUrl: String = config.siteUrl
    val authState: StateFlow<AuthState> = auth.state
    val theme: StateFlow<ThemeMode> = prefs.theme.stateIn(viewModelScope, SharingStarted.Eagerly, ThemeMode.System)

    val language: AppLanguage get() = languages.current()

    val online: StateFlow<Boolean> = connectivity.online.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), true)
    val settings: StateFlow<SiteSettings?> = reference.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    /** Unread messages and notifications for the Messages tab and the bell. */
    val unread: StateFlow<UnreadCounts> = live.unread

    /** Realtime runs only while the app is on screen. */
    fun foreground(visible: Boolean) {
        if (!isConfigured) return
        if (visible) {
            live.start()
            live.refresh()
        } else {
            live.stop()
        }
    }

    private val _announcementDismissed = MutableStateFlow(false)

    /** Like the website, the announcement can be closed for the rest of the session. */
    val announcementDismissed: StateFlow<Boolean> = _announcementDismissed.asStateFlow()

    init {
        if (isConfigured) {
            // The offline copies of the user's lists are removed as soon as nobody is signed in.
            viewModelScope.launch {
                auth.state.filter { it == AuthState.SignedOut }.collect { userCache.clear() }
            }
            // Trades, locations and site settings: refreshed at start and whenever the network comes back.
            viewModelScope.launch {
                connectivity.online.distinctUntilChanged().filter { it }.collect { reference.refresh() }
            }
        }
    }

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
