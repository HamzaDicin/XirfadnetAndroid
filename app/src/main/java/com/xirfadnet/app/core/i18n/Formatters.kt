package com.xirfadnet.app.core.i18n

import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date

/** Number, money and date formatting with the same locales as the website (fr, en-GB, ar-DJ). */
object Formatters {
    fun number(value: Number, lang: AppLanguage): String = NumberFormat.getIntegerInstance(lang.formatLocale).format(value)

    fun date(date: Date, lang: AppLanguage): String = DateFormat.getDateInstance(DateFormat.MEDIUM, lang.formatLocale).format(date)
}
