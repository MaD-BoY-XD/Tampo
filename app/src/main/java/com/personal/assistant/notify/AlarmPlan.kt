package com.personal.assistant.notify

import com.personal.assistant.data.AppSettings
import com.personal.assistant.prayer.Jamat
import com.personal.assistant.prayer.PrayerService
import java.time.*
import java.time.temporal.ChronoUnit

/** Pure calendar calculations shared by the scheduler, receiver and alarm health. */
internal object AlarmPlan {
    const val GRACE = 120_000L
    const val BACKUP_DELAY = 3_000L

    fun repeatAfter(base: Long, repeat: Int, now: Long, zone: ZoneId = ZoneId.systemDefault()): Long {
        if (base > now) return base
        val t = Instant.ofEpochMilli(base).atZone(zone)
        val step = if (repeat == 2) 7L else 1L
        val days = ChronoUnit.DAYS.between(t.toLocalDate(), Instant.ofEpochMilli(now).atZone(zone).toLocalDate())
        val offset = (days.coerceAtLeast(0) / step) * step
        val candidate = t.plusDays(offset).toInstant().toEpochMilli()
        return if (candidate > now) candidate else t.plusDays(offset + step).toInstant().toEpochMilli()
    }

    data class Congregation(val index: Int, val date: LocalDate, val minutes: Int, val trigger: Long) {
        fun message(lead: Int, now: Long): String {
            val label = if (index == 1 && date.dayOfWeek == DayOfWeek.FRIDAY) "Jummah" else Jamat.prayers[index].label
            val remaining = (trigger + lead * 60_000L - now + 59_999L) / 60_000L
            return if (lead > 0 && remaining > 0) "$label jamat in $remaining min (${Jamat.fmt(minutes)})"
            else "$label jamat time"
        }
    }

    // Include tomorrow's very early congregation when its heads-up falls before midnight.
    fun congregations(s: AppSettings, from: Long): List<Congregation> {
        val zone = PrayerService.zone(s)
        val today = Instant.ofEpochMilli(from).atZone(zone).toLocalDate()
        return Jamat.prayers.indices.filter { s.jamatOn(it) }.flatMap { i ->
            (0L..3L).map { shift ->
                val date = today.plusDays(shift)
                val m = Jamat.minutesFor(s, i, date)
                val at = date.atTime(m / 60, m % 60).atZone(zone).minusMinutes(s.jamatLeadMin.toLong())
                Congregation(i, date, m, at.toInstant().toEpochMilli())
            }.filter { it.trigger >= from }.take(3)
        }.sortedBy { it.trigger }
    }
}
