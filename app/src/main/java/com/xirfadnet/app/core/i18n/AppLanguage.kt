package com.xirfadnet.app.core.i18n

import java.util.Locale

/** The app's languages. Somali exists on the website but not in the app; its *_so columns are never written. */
enum class AppLanguage(val code: String, val label: String, val short: String, val formatLocale: Locale) {
    FR("fr", "Français", "FR", Locale.FRENCH),
    EN("en", "English", "EN", Locale.UK),
    AR("ar", "العربية", "ع", Locale.Builder().setLanguage("ar").setRegion("DJ").build()),
    ;

    val isRtl: Boolean get() = this == AR

    companion object {
        val DEFAULT = FR

        /** Maps any language tag ("ar-DJ", "en", "so", null) to an app language, French by default. */
        fun fromTag(tag: String?): AppLanguage {
            val code = tag?.take(2)?.lowercase()
            return entries.firstOrNull { it.code == code } ?: DEFAULT
        }
    }
}

/** A database row with a name in each language (trades, locations). */
interface Named {
    val nameFr: String
    val nameEn: String
    val nameAr: String
}

/** Same rule as the website's localName(): the current language, then French, then English. */
fun Named.localName(lang: AppLanguage): String {
    val v = when (lang) {
        AppLanguage.FR -> nameFr
        AppLanguage.EN -> nameEn
        AppLanguage.AR -> nameAr
    }
    return v.ifBlank { nameFr.ifBlank { nameEn } }
}

/** Picks the column of the current language from a FR/EN/AR triple (e.g. site announcements). */
fun pickLocalized(lang: AppLanguage, fr: String?, en: String?, ar: String?): String {
    val v = when (lang) {
        AppLanguage.FR -> fr
        AppLanguage.EN -> en
        AppLanguage.AR -> ar
    }
    return v?.takeIf { it.isNotBlank() } ?: fr?.takeIf { it.isNotBlank() } ?: en.orEmpty()
}
