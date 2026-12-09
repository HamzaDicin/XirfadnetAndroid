package com.xirfadnet.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.core.i18n.LanguageManager
import com.xirfadnet.app.data.auth.AuthRepository
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.prefs.PreferencesRepository
import com.xirfadnet.app.data.prefs.ThemeMode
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
    config: SupabaseConfig,
) : ViewModel() {
    val isConfigured: Boolean = config.isConfigured
    val authState: StateFlow<AuthState> = auth.state
    val theme: StateFlow<ThemeMode> = prefs.theme.stateIn(viewModelScope, SharingStarted.Eagerly, ThemeMode.System)

    val language: AppLanguage get() = languages.current()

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
}
