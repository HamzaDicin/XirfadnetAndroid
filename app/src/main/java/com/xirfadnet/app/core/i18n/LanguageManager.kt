package com.xirfadnet.app.core.i18n

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Per-app language: the platform API on Android 13+, AppCompat's stored setting below that.
 * The website starts in French whatever the browser says, so the app does the same.
 */
@Singleton
class LanguageManager @Inject constructor() {
    fun current(): AppLanguage {
        val locales = AppCompatDelegate.getApplicationLocales()
        return if (locales.isEmpty) AppLanguage.DEFAULT else AppLanguage.fromTag(locales[0]?.toLanguageTag())
    }

    /** Called once at start-up: applies French when the user never chose a language. */
    fun ensureDefault() {
        if (AppCompatDelegate.getApplicationLocales().isEmpty) set(AppLanguage.DEFAULT)
    }

    fun set(language: AppLanguage) {
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(language.code))
    }
}
