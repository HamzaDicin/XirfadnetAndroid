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
    /** AppCompat can only answer while an activity exists; this is what it last said. */
    @Volatile private var language = AppLanguage.DEFAULT

    fun current(): AppLanguage = language

    /**
     * Reads the chosen language, or applies French when there is none. Must be called by the activity once it is
     * created: before that AppCompat does not know the choice yet, and setting French would replace it.
     */
    fun onActivityCreated() {
        val chosen = AppCompatDelegate.getApplicationLocales()
        if (chosen.isEmpty) set(AppLanguage.DEFAULT) else language = AppLanguage.fromTag(chosen[0]?.toLanguageTag())
    }

    fun set(language: AppLanguage) {
        this.language = language
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(language.code))
    }
}
