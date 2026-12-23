package dev.quietinbox.core.designsystem.components

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import dev.quietinbox.core.designsystem.R
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DecimalStyle
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

/**
 * Locale-aware, time-zone-explicit formatting helpers (never fabricate precision). The locale is
 * required on purpose: the UI passes [currentLocale], and a default of `Locale.getDefault()` would
 * quietly bring back the process-default bug the moment a call site forgot it.
 */
object TimeFormat {
    fun time(epochMs: Long, zone: ZoneId = ZoneId.systemDefault(), locale: Locale): String =
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).inLocale(locale).format(Instant.ofEpochMilli(epochMs).atZone(zone))

    fun time(hour: Int, minute: Int, locale: Locale): String =
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).inLocale(locale).format(LocalTime.of(hour, minute))

    fun dateTime(epochMs: Long, zone: ZoneId = ZoneId.systemDefault(), locale: Locale): String =
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).inLocale(locale).format(Instant.ofEpochMilli(epochMs).atZone(zone))

    fun date(epochMs: Long, zone: ZoneId = ZoneId.systemDefault(), locale: Locale): String =
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).inLocale(locale).format(Instant.ofEpochMilli(epochMs).atZone(zone))

    /** Day and month in the order the language uses: 9/3 in English, 3/9 in Indonesian, 3.9. in German. */
    fun monthDay(date: LocalDate, locale: Locale): String =
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "Md"), locale).inLocale(locale).format(date)

    /** Day, month and time; the year only when it is not [nowMs]'s, so that a sentence stays short. */
    fun moment(epochMs: Long, nowMs: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault(), locale: Locale): String {
        val day = localDate(epochMs, zone)
        if (day.year != localDate(nowMs, zone).year) return dateTime(epochMs, zone, locale)
        val date = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "MMMd"), locale).inLocale(locale).format(day)
        return "$date ${time(epochMs, zone, locale)}"
    }

    /** The end of a span that began at [startMs]: only the time while it is still the same day. */
    fun spanEnd(startMs: Long?, endMs: Long, nowMs: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault(), locale: Locale): String =
        if (startMs != null && localDate(startMs, zone) == localDate(endMs, zone)) time(endMs, zone, locale) else moment(endMs, nowMs, zone, locale)

    /** Short weekday name; 1 is Monday, as in `java.time`. */
    fun weekday(isoDay: Int, locale: Locale): String = DayOfWeek.of(isoDay).getDisplayName(TextStyle.SHORT, locale)

    /**
     * `java.time` keeps writing 0–9 unless told otherwise, while Android's `getString` writes the
     * digits of the language. Without this an Arabic screen would mix both in one sentence.
     */
    private fun DateTimeFormatter.inLocale(locale: Locale): DateTimeFormatter =
        withLocale(locale).withDecimalStyle(DecimalStyle.of(locale))

    fun localDate(epochMs: Long, zone: ZoneId = ZoneId.systemDefault()): LocalDate = Instant.ofEpochMilli(epochMs).atZone(zone).toLocalDate()
}

/**
 * The locale the UI is composed in, read through the composition so it follows a per-app language
 * (Android 13+) and every configuration change. `Locale.getDefault()` is the *process* default: when
 * the user changes the app language while the process is alive — it always is, the notification
 * listener keeps it up — resources switch but the default locale does not until the next
 * process-level configuration change, so every date and time went on in the device language
 * (round-21 finding). The fallback is only for an empty locale list, which Android never provides.
 */
@Composable
fun currentLocale(): Locale = LocalConfiguration.current.locales.let { if (it.isEmpty) Locale.ENGLISH else it[0] }

/** A bare number in the digits of the UI language, as `getString("%1$d")` would write it. */
@Composable
fun numberText(value: Long): String = String.format(currentLocale(), "%d", value)

@Composable
fun numberText(value: Int): String = numberText(value.toLong())

/** "just now", "5 min", "yesterday", or a date, for list rows. */
@Composable
fun relativeTime(epochMs: Long, nowMs: Long = System.currentTimeMillis()): String {
    val locale = currentLocale()
    val diff = nowMs - epochMs
    val minutes = diff / 60_000
    val hours = diff / 3_600_000
    val today = TimeFormat.localDate(nowMs)
    val day = TimeFormat.localDate(epochMs)
    return when {
        diff < 60_000 -> stringResource(R.string.time_just_now)
        minutes < 60 -> stringResource(R.string.time_minutes_ago, minutes)
        day == today -> TimeFormat.time(epochMs, locale = locale)
        day == today.minusDays(1) -> stringResource(R.string.time_yesterday)
        hours < 24 * 6 -> TimeFormat.weekday(day.dayOfWeek.value, locale)
        else -> TimeFormat.monthDay(day, locale)
    }
}

@Composable
fun dayLabel(epochMs: Long, nowMs: Long = System.currentTimeMillis()): String {
    val today = TimeFormat.localDate(nowMs)
    val day = TimeFormat.localDate(epochMs)
    return when (day) {
        today -> stringResource(R.string.date_today)
        today.minusDays(1) -> stringResource(R.string.date_yesterday)
        else -> TimeFormat.date(epochMs, locale = currentLocale())
    }
}
