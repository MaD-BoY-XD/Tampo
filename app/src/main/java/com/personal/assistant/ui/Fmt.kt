package com.personal.assistant.ui

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Date

object Fmt {
    private val shortTime get() = java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT)
    private val medDate get() = java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM)
    private val medDateTime get() = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT)

    /** "Saturday" in the app language. */
    fun weekday(ms: Long, lang: String = "en"): String =
        java.time.Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).dayOfWeek
            .getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.forLanguageTag(lang))

    /** Hijri (Umm al-Qura) date like "2 Rajab 1448", shifted by [adjust] days and written in the app language. */
    fun hijri(ms: Long, adjust: Int = 0, lang: String = "en"): String = runCatching {
        val loc = android.icu.util.ULocale.forLanguageTag("$lang-u-ca-islamic-umalqura")
        android.icu.text.SimpleDateFormat("d MMMM y", loc).format(Date(ms + adjust * 86_400_000L))
    }.getOrDefault("")

    /** Day, normal date and Hijri date on one line: "Saturday · 12 Dec 2026 · 2 Rajab 1448". */
    fun fullDate(ms: Long, adjust: Int = 0, lang: String = "en"): String {
        val normal = java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM, java.util.Locale.forLanguageTag(lang)).format(Date(ms))
        val h = hijri(ms, adjust, lang)
        return weekday(ms, lang) + " · " + normal + (if (h.isNotEmpty()) " · $h" else "")
    }

    fun hijriDate(date: LocalDate, adjust: Int, lang: String) =
        hijri(date.plusDays(adjust.toLong()).atTime(12,0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), 0, lang)

    fun prayerDate(ms: Long, s: com.personal.assistant.data.AppSettings): String {
        val date = java.time.Instant.ofEpochMilli(ms).atZone(com.personal.assistant.prayer.PrayerService.zone(s)).toLocalDate()
        val gregorian = date.format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Langs.locale(s.appLang)))
        return listOf(gregorian, hijriDate(date, s.hijriAdjust, s.appLang)).filter { it.isNotBlank() }.joinToString(" · ")
    }

    fun time(ms: Long): String = shortTime.format(Date(ms))
    fun date(ms: Long): String = medDate.format(Date(ms))
    fun dateTime(ms: Long): String = medDateTime.format(Date(ms))

    /** Prayer times are shown in the prayer city's own time zone. */
    fun prayerTime(z: ZonedDateTime): String = z.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))

    fun startOfToday(): Long = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    fun startOfTomorrow(): Long = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    fun remaining(ms: Long): String {
        val totalMin = (ms / 60_000L).coerceAtLeast(0)
        val h = totalMin / 60
        val m = totalMin % 60
        return when {
            h > 0 && m > 0 -> "${h}h ${m}m"
            h > 0 -> "${h}h"
            m > 0 -> "${m}m"
            else -> "less than a minute"
        }
    }

    fun countdown(ms: Long): String {
        val s = (ms / 1000L).coerceAtLeast(0)
        return "%02d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60)
    }

    fun repeatLabel(repeat: Int) = when (repeat) { 1 -> "Every day"; 2 -> "Every week"; else -> "Once" }
}
