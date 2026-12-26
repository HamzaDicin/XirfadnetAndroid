package com.xirfadnet.app.core.i18n

import android.icu.text.RelativeDateTimeFormatter
import android.icu.util.ULocale
import android.text.format.DateFormat.getBestDateTimePattern
import java.text.DateFormat
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DecimalStyle
import java.time.format.FormatStyle
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

/** Number, money and date formatting with the same locales as the website (fr, en-GB, ar-DJ). */
@Suppress("TooManyFunctions") // one small function per format of the website
object Formatters {
    /** The formatters of one language, each built once: creating them is slow and lists need several per row. */
    private class Kit(lang: AppLanguage) {
        private val locale = lang.formatLocale
        val integer: NumberFormat by lazy { NumberFormat.getIntegerInstance(locale) }

        /** Ratings and counts have Western digits in Arabic too, like the numbers in the texts beside them. */
        private val western = if (lang == AppLanguage.AR) Locale.ENGLISH else locale
        val oneDecimal: NumberFormat by lazy {
            NumberFormat.getNumberInstance(western).apply {
                minimumFractionDigits = 1
                maximumFractionDigits = 1
            }
        }
        val shortDecimal: NumberFormat by lazy { NumberFormat.getNumberInstance(western).apply { maximumFractionDigits = 1 } }
        val mediumDate: DateTimeFormatter by lazy { localized(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)) }
        val shortTime: DateTimeFormatter by lazy { localized(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)) }
        val dayMonth: DateTimeFormatter by lazy { localized(DateTimeFormatter.ofPattern(getBestDateTimePattern(locale, "dMMM"), locale)) }
        val monthYear: DateTimeFormatter by lazy { localized(DateTimeFormatter.ofPattern("LLLL yyyy", locale)) }
        val relative: RelativeDateTimeFormatter by lazy { RelativeDateTimeFormatter.getInstance(ULocale.forLocale(locale)) }

        /** Dates use the same digits as numbers (Arabic-Indic ones in Arabic). */
        private fun localized(f: DateTimeFormatter) = f.withLocale(locale).withDecimalStyle(DecimalStyle.of(locale))
    }

    private val kits = AppLanguage.entries.associateWith { Kit(it) }

    private fun kit(lang: AppLanguage) = kits.getValue(lang)

    /** NumberFormat keeps state while formatting, so only one thread may use an instance at a time. */
    private fun NumberFormat.text(value: Number): String = synchronized(this) { format(value) }

    private const val MINUTE = 60L
    private const val HOUR = 3_600L
    private const val DAY = 86_400L
    private const val WEEK = 604_800L
    private const val MONTH = 2_592_000L
    private const val YEAR = 31_536_000L

    /** Amounts and the figures of the site, with the digits of the language, like `formatNumber` on the website. */
    fun number(value: Number, lang: AppLanguage): String = kit(lang).integer.text(value)

    /** What is counted on a dashboard or in a chart. The website writes these numbers as they are: no Arabic-Indic digits. */
    fun count(value: Number, lang: AppLanguage): String = if (lang == AppLanguage.AR) value.toString() else number(value, lang)

    /** Ratings keep one decimal ("4.5" / "4,5"), as `toFixed(1)` on the website but with the comma of the language. */
    fun decimal1(value: Double, lang: AppLanguage): String = kit(lang).oneDecimal.text(value)

    /** "3", "4", "4.5" (filter options): at most one decimal, none when whole. */
    fun decimalShort(value: Double, lang: AppLanguage): String = kit(lang).shortDecimal.text(value)

    fun date(date: Date, lang: AppLanguage): String = DateFormat.getDateInstance(DateFormat.MEDIUM, lang.formatLocale).format(date)

    /** Parses PostgREST values: "2026-12-09" (date) or "2026-12-09T08:00:00.123+00:00" (timestamptz). */
    fun parseInstant(value: String?): Instant? {
        if (value.isNullOrBlank()) return null
        return runCatching { OffsetDateTime.parse(value).toInstant() }
            .recoverCatching { Instant.parse(value) }
            .recoverCatching { LocalDate.parse(value.take(DATE_LENGTH)).atStartOfDay(ZoneId.systemDefault()).toInstant() }
            .getOrNull()
    }

    /** The day meant by [value]: a plain date is not shifted by time zones. */
    private fun localDate(value: String?): LocalDate? = when {
        value.isNullOrBlank() -> null
        value.length == DATE_LENGTH -> runCatching { LocalDate.parse(value) }.getOrNull()
        else -> parseInstant(value)?.atZone(ZoneId.systemDefault())?.toLocalDate()
    }

    /** Medium date ("9 déc. 2026"), like `formatDate(d, lang)`. */
    fun date(value: String?, lang: AppLanguage): String = localDate(value)?.let { kit(lang).mediumDate.format(it) }.orEmpty()

    /** Day and short month ("9 déc."), for lists. */
    fun shortDate(value: String?, lang: AppLanguage): String = localDate(value)?.let { kit(lang).dayMonth.format(it) }.orEmpty()

    /** Date and local time ("20 Dec 2026, 14:05"), for what needs an answer. Not every version of Android writes the comma itself. */
    fun dateTime(value: String?, lang: AppLanguage): String {
        if (parseInstant(value) == null) return ""
        return date(value, lang) + (if (lang == AppLanguage.AR) "، " else ", ") + time(value, lang)
    }

    /** Short local time ("14:05" / "2:05 pm"), like `formatDate(d, lang, { timeStyle: "short" })`. */
    fun time(value: String?, lang: AppLanguage): String {
        val instant = parseInstant(value) ?: return ""
        return kit(lang).shortTime.format(instant.atZone(ZoneId.systemDefault()))
    }

    /** "décembre 2026", for "member since". */
    fun monthYear(value: String?, lang: AppLanguage): String {
        val instant = parseInstant(value) ?: return ""
        val ym = YearMonth.from(instant.atZone(ZoneId.systemDefault()))
        return kit(lang).monthYear.format(ym)
    }

    /** Relative time with the website's thresholds (`timeAgo`, Intl numeric "auto": "hier", "il y a 3 jours"). */
    fun timeAgo(value: String?, lang: AppLanguage, now: Instant = Instant.now()): String {
        val instant = parseInstant(value) ?: return ""
        val diff = instant.epochSecond - now.epochSecond
        val (unit, seconds) = unitFor(abs(diff))
        val amount = (diff.toDouble() / seconds).roundToLong()
        return relative(kit(lang).relative, unit, amount)
    }

    private fun unitFor(absSeconds: Long): Pair<RelativeDateTimeFormatter.RelativeUnit, Long> = when {
        absSeconds >= YEAR -> RelativeDateTimeFormatter.RelativeUnit.YEARS to YEAR
        absSeconds >= MONTH -> RelativeDateTimeFormatter.RelativeUnit.MONTHS to MONTH
        absSeconds >= WEEK -> RelativeDateTimeFormatter.RelativeUnit.WEEKS to WEEK
        absSeconds >= DAY -> RelativeDateTimeFormatter.RelativeUnit.DAYS to DAY
        absSeconds >= HOUR -> RelativeDateTimeFormatter.RelativeUnit.HOURS to HOUR
        absSeconds >= MINUTE -> RelativeDateTimeFormatter.RelativeUnit.MINUTES to MINUTE
        else -> RelativeDateTimeFormatter.RelativeUnit.SECONDS to 1L
    }

    private fun relative(fmt: RelativeDateTimeFormatter, unit: RelativeDateTimeFormatter.RelativeUnit, amount: Long): String {
        if (amount == 0L) return fmt.format(RelativeDateTimeFormatter.Direction.PLAIN, RelativeDateTimeFormatter.AbsoluteUnit.NOW)
        // numeric: "auto" says "yesterday" / "last week" for one day, week, month, year
        val absolute = when (unit) {
            RelativeDateTimeFormatter.RelativeUnit.DAYS -> RelativeDateTimeFormatter.AbsoluteUnit.DAY
            RelativeDateTimeFormatter.RelativeUnit.WEEKS -> RelativeDateTimeFormatter.AbsoluteUnit.WEEK
            RelativeDateTimeFormatter.RelativeUnit.MONTHS -> RelativeDateTimeFormatter.AbsoluteUnit.MONTH
            RelativeDateTimeFormatter.RelativeUnit.YEARS -> RelativeDateTimeFormatter.AbsoluteUnit.YEAR
            else -> null
        }
        val dir = if (amount < 0) RelativeDateTimeFormatter.Direction.LAST else RelativeDateTimeFormatter.Direction.NEXT
        val word = when {
            absolute == null -> null
            abs(amount) == 1L -> fmt.format(dir, absolute)
            // French and Arabic also have a word for two days ago; English does not
            amount == TWO_AGO -> fmt.format(RelativeDateTimeFormatter.Direction.LAST_2, absolute)
            else -> null
        }
        return word ?: fmt.format(abs(amount).toDouble(), dir, unit)
    }

    private const val DATE_LENGTH = 10
    private const val TWO_AGO = -2L
}
