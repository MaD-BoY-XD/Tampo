package com.personal.assistant.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.assistant.data.AppSettings
import com.personal.assistant.prayer.PrayerService
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date

/** A month grid of the Hijri (Umm al-Qura) calendar, with the matching Gregorian day under each date. */
@Composable
fun HijriCalendarSection(s: AppSettings) {
    SectionTitle("Hijri calendar")
    AppCard { HijriCalendar(s) }
}

private class MonthData(
    val title: String, val range: String, val firstDow: Int, val days: Int,
    val gregorian: List<Int>, val todayDay: Int
)

/** [offset] is the number of months away from the current Hijri month. The existing date correction setting is honoured. */
private fun buildMonth(offset: Int, adjust: Int, lang: String, zone: ZoneId): MonthData {
    val loc = android.icu.util.ULocale.forLanguageTag("$lang-u-ca-islamic-umalqura")
    val cal = android.icu.util.Calendar.getInstance(loc)
    cal.timeZone = android.icu.util.TimeZone.getTimeZone(zone.id)
    cal.timeInMillis = LocalDate.now(zone).plusDays(adjust.toLong()).atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
    val todayDay = cal.get(android.icu.util.Calendar.DAY_OF_MONTH)
    cal.add(android.icu.util.Calendar.MONTH, offset)
    cal.set(android.icu.util.Calendar.DAY_OF_MONTH, 1)
    val first = cal.timeInMillis
    val firstDow = cal.get(android.icu.util.Calendar.DAY_OF_WEEK) - 1 // Sunday = 0
    val days = cal.getActualMaximum(android.icu.util.Calendar.DAY_OF_MONTH)
    val fmt = android.icu.text.SimpleDateFormat("MMMM y", loc)
    fmt.timeZone = cal.timeZone
    val g0 = java.time.Instant.ofEpochMilli(first).atZone(zone).toLocalDate().minusDays(adjust.toLong())
    val short = DateTimeFormatter.ofPattern("d MMM", Langs.locale(lang))
    return MonthData(
        title = fmt.format(Date(first)),
        range = g0.format(short) + " – " + g0.plusDays(days - 1L).format(short),
        firstDow = firstDow, days = days,
        gregorian = (0 until days).map { g0.plusDays(it.toLong()).dayOfMonth },
        todayDay = if (offset == 0) todayDay else -1
    )
}

@Composable
private fun HijriCalendar(s: AppSettings) {
    var offset by rememberSaveable { mutableIntStateOf(0) }
    val zone = PrayerService.zone(s)
    val data = remember(offset, s.hijriAdjust, s.appLang, zone) {
        runCatching { buildMonth(offset, s.hijriAdjust, s.appLang, zone) }.getOrNull()
    }
    if (data == null) {
        Text("The calendar is not available on this phone.", color = Muted, fontSize = 13.sp)
        return
    }
    val primary = MaterialTheme.colorScheme.primary
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { offset -= 1 }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous month") }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(data.title, fontWeight = FontWeight.Bold, fontSize = 18.sp, textAlign = TextAlign.Center)
                Text(data.range, color = Muted, fontSize = 12.sp, textAlign = TextAlign.Center)
            }
            IconButton(onClick = { offset += 1 }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next month") }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            listOf("S", "M", "T", "W", "T", "F", "S").forEachIndexed { i, d ->
                Text(d, Modifier.weight(1f), color = if (i == 5) primary else Muted, fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            }
        }
        val rows = (data.firstDow + data.days + 6) / 7
        repeat(rows) { r ->
            Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                repeat(7) { col ->
                    val day = r * 7 + col - data.firstDow + 1
                    Box(Modifier.weight(1f).aspectRatio(0.9f).padding(2.dp), contentAlignment = Alignment.Center) {
                        if (day in 1..data.days) {
                            val today = day == data.todayDay
                            Column(
                                Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp))
                                    .background(if (today) primary else if (col == 5) primary.copy(alpha = .10f) else Color.Transparent),
                                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center
                            ) {
                                Text("$day", fontWeight = FontWeight.Bold, fontSize = 15.sp,
                                    color = if (today) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                                Text("${data.gregorian[day - 1]}", fontSize = 10.sp,
                                    color = if (today) MaterialTheme.colorScheme.onPrimary.copy(alpha = .85f) else Muted)
                            }
                        }
                    }
                }
            }
        }
        if (offset != 0) TextButton(onClick = { offset = 0 }) { Text("Back to this month") }
    }
}
