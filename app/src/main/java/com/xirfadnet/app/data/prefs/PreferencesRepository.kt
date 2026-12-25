package com.xirfadnet.app.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.stringPreferencesKey
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

enum class ThemeMode { System, Light, Dark }

/** Device settings kept between launches. The language is kept by the per-app locale API. */
@Singleton
class PreferencesRepository internal constructor(private val settings: SettingsFile) {
    @Inject constructor(@ApplicationContext context: Context) : this(SettingsFile(context, "settings"))

    private val themeKey = stringPreferencesKey("theme")

    val theme: Flow<ThemeMode> = settings.data.map { prefs ->
        ThemeMode.entries.firstOrNull { it.name == prefs[themeKey] } ?: ThemeMode.System
    }

    suspend fun setTheme(mode: ThemeMode) {
        settings.edit { it[themeKey] = mode.name }
    }
}
