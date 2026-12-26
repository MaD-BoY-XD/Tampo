package com.personal.assistant.prayer

import com.personal.assistant.data.AppSettings
import java.time.Instant

/**
 * Missed ("qaza") prayers. A prayer counts as missed when its time window has ended and it was never ticked as prayed.
 * Windows: Fajr to sunrise, Dhuhr to Asr, Asr to Maghrib, Maghrib to Isha, Isha to the next Fajr.
 * Only prayers whose window ended after tracking began are counted, so nothing old appears out of nowhere.
 */
object Qaza {
    /** Missed prayers as (epochDay, prayer index 0..4 = Fajr..Isha), newest first. */
    fun missed(s: AppSettings, nowMs: Long, maxDays: Int = 30): List<Pair<Long, Int>> {
        if (s.qazaSince < 0) return emptyList()
        val zone = PrayerService.zone(s)
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        val out = mutableListOf<Pair<Long, Int>>()
        var d = today
        val oldest = today.toEpochDay() - maxDays
        while (d.toEpochDay() >= oldest) {
            val times = PrayerService.day(s, d)
            val next = PrayerService.day(s, d.plusDays(1))
            val ends = listOf(
                times.getValue(Prayer.SUNRISE), times.getValue(Prayer.ASR), times.getValue(Prayer.MAGHRIB),
                times.getValue(Prayer.ISHA), next.getValue(Prayer.FAJR)
            )
            for (i in 4 downTo 0) {
                val endMs = ends[i].toInstant().toEpochMilli()
                if (endMs > nowMs || endMs <= s.qazaSince) continue
                val key = "${d.toEpochDay()}:$i"
                if (s.prayed.contains(key) || s.qazaDone.contains(key)) continue
                out += d.toEpochDay() to i
            }
            d = d.minusDays(1)
        }
        return out
    }
}
