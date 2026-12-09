package com.xirfadnet.app.core.i18n

import android.icu.text.RelativeDateTimeFormatter
import android.icu.util.ULocale
import java.text.DateFormat
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Date
import kotlin.math.abs
import kotlin.math.roundToLong

/** Number, money and date formatting with the same locales as the website (fr, en-GB, ar-DJ). */
@Suppress("TooManyFunctions") // one small function per format of the website
object Formatters {
    private const val MINUTE = 60L
    private const val HOUR = 3_600L
    private const val DAY = 86_400L
    private const val WEEK = 604_800L
    private const val MONTH = 2_592_000L
    private const val YEAR = 31_536_000L

    fun number(value: Number, lang: AppLanguage): String = NumberFormat.getIntegerInstance(lang.formatLocale).format(value)

    /** Ratings keep one decimal ("4.5" / "4,5"), as `toFixed(1)` on the website but localised. */
    fun decimal1(value: Double, lang: AppLanguage): String =
        NumberFormat.getNumberInstance(lang.formatLocale).apply {
            minimumFractionDigits = 1
            maximumFractionDigits = 1
        }.format(value)

    /** "3", "4", "4.5" (filter options): at most one decimal, none when whole. */
    fun decimalShort(value: Double, lang: AppLanguage): String =
        NumberFormat.getNumberInstance(lang.formatLocale).apply { maximumFractionDigits = 1 }.format(value)

    fun date(date: Date, lang: AppLanguage): String = DateFormat.getDateInstance(DateFormat.MEDIUM, lang.formatLocale).format(date)

    /** Parses PostgREST values: "2026-12-09" (date) or "2026-12-09T08:00:00.123+00:00" (timestamptz). */
    fun parseInstant(value: String?): Instant? {
        if (value.isNullOrBlank()) return null
        return runCatching { OffsetDateTime.parse(value).toInstant() }
            .recoverCatching { Instant.parse(value) }
            .recoverCatching { LocalDate.parse(value.take(DATE_LENGTH)).atStartOfDay(ZoneId.systemDefault()).toInstant() }
            .getOrNull()
    }

    /** Medium date ("9 déc. 2026"), like `formatDate(d, lang)`. A plain date is not shifted by time zones. */
    fun date(value: String?, lang: AppLanguage): String {
        if (value.isNullOrBlank()) return ""
        val local = if (value.length == DATE_LENGTH) {
            runCatching { LocalDate.parse(value) }.getOrNull()
        } else {
            parseInstant(value)?.atZone(ZoneId.systemDefault())?.toLocalDate()
        } ?: return ""
        return DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(lang.formatLocale).format(local)
    }

    /** Short local time ("14:05" / "2:05 pm"), like `formatDate(d, lang, { timeStyle: "short" })`. */
    fun time(value: String?, lang: AppLanguage): String {
        val instant = parseInstant(value) ?: return ""
        return DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(lang.formatLocale).format(instant.atZone(ZoneId.systemDefault()))
    }

    /** "décembre 2026", for "member since". */
    fun monthYear(value: String?, lang: AppLanguage): String {
        val instant = parseInstant(value) ?: return ""
        val ym = YearMonth.from(instant.atZone(ZoneId.systemDefault()))
        return DateTimeFormatter.ofPattern("LLLL yyyy", lang.formatLocale).format(ym)
    }

    /** Relative time with the website's thresholds (`timeAgo`, Intl numeric "auto": "hier", "il y a 3 jours"). */
    fun timeAgo(value: String?, lang: AppLanguage, now: Instant = Instant.now()): String {
        val instant = parseInstant(value) ?: return ""
        val diff = instant.epochSecond - now.epochSecond
        val (unit, seconds) = unitFor(abs(diff))
        val amount = (diff.toDouble() / seconds).roundToLong()
        val fmt = RelativeDateTimeFormatter.getInstance(ULocale.forLocale(lang.formatLocale))
        return relative(fmt, unit, amount)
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
        // numeric: "auto" says "yesterday" / "last week" for ±1 day, week, month, year
        val absolute = when (unit) {
            RelativeDateTimeFormatter.RelativeUnit.DAYS -> RelativeDateTimeFormatter.AbsoluteUnit.DAY
            RelativeDateTimeFormatter.RelativeUnit.WEEKS -> RelativeDateTimeFormatter.AbsoluteUnit.WEEK
            RelativeDateTimeFormatter.RelativeUnit.MONTHS -> RelativeDateTimeFormatter.AbsoluteUnit.MONTH
            RelativeDateTimeFormatter.RelativeUnit.YEARS -> RelativeDateTimeFormatter.AbsoluteUnit.YEAR
            else -> null
        }
        if (absolute != null && abs(amount) == 1L) {
            val dir = if (amount < 0) RelativeDateTimeFormatter.Direction.LAST else RelativeDateTimeFormatter.Direction.NEXT
            return fmt.format(dir, absolute)
        }
        val dir = if (amount < 0) RelativeDateTimeFormatter.Direction.LAST else RelativeDateTimeFormatter.Direction.NEXT
        return fmt.format(abs(amount).toDouble(), dir, unit)
    }

    private const val DATE_LENGTH = 10
}
