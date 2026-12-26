package com.personal.assistant.prayer

import com.personal.assistant.data.AppSettings
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

enum class Prayer(val label: String) {
    FAJR("Fajr"), SUNRISE("Sunrise"), DHUHR("Dhuhr"), ASR("Asr"), MAGHRIB("Maghrib"), ISHA("Isha")
}

enum class PrayerMethod(val label: String, val fajrAngle: Double, val ishaAngle: Double, val ishaMinutes: Double? = null) {
    KARACHI("Karachi (Univ. of Islamic Sciences)", 18.0, 18.0),
    MWL("Muslim World League", 18.0, 17.0),
    ISNA("ISNA (North America)", 15.0, 15.0),
    EGYPT("Egyptian General Authority", 19.5, 17.5),
    UMM_AL_QURA("Umm al-Qura (Makkah)", 18.5, 0.0, 90.0)
}

data class City(val name: String, val lat: Double, val lng: Double, val tz: String)

object Cities {
    val all = listOf(
        City("Rawalpindi", 33.5973, 73.0479, "Asia/Karachi"),
        City("Islamabad", 33.6844, 73.0479, "Asia/Karachi"),
        City("Lahore", 31.5204, 74.3587, "Asia/Karachi"),
        City("Karachi", 24.8607, 67.0011, "Asia/Karachi"),
        City("Peshawar", 34.0151, 71.5249, "Asia/Karachi"),
        City("Quetta", 30.1798, 66.9750, "Asia/Karachi"),
        City("Faisalabad", 31.4504, 73.1350, "Asia/Karachi"),
        City("Multan", 30.1575, 71.5249, "Asia/Karachi"),
        City("Hyderabad", 25.3960, 68.3578, "Asia/Karachi"),
        City("Sialkot", 32.4945, 74.5229, "Asia/Karachi"),
        City("Gujranwala", 32.1877, 74.1945, "Asia/Karachi"),
        City("Abbottabad", 34.1688, 73.2215, "Asia/Karachi"),
        City("Makkah", 21.3891, 39.8579, "Asia/Riyadh"),
        City("Madinah", 24.5247, 39.5692, "Asia/Riyadh"),
        City("Dubai", 25.2048, 55.2708, "Asia/Dubai"),
        City("London", 51.5072, -0.1276, "Europe/London"),
        City("New York", 40.7128, -74.0060, "America/New_York")
    )
}

/** Offline prayer-time maths (same family of formulas as PrayTimes.org). No internet needed. */
object PrayerCalculator {

    fun compute(
        date: LocalDate, lat: Double, lng: Double, zone: ZoneId,
        method: PrayerMethod, hanafi: Boolean
    ): Map<Prayer, ZonedDateTime> {
        val tz = zone.rules.getOffset(date.atTime(12, 0)).totalSeconds / 3600.0
        val jd = julian(date.year, date.monthValue, date.dayOfMonth) - lng / (15.0 * 24.0)
        val asrFactor = if (hanafi) 2.0 else 1.0

        var h = doubleArrayOf(5.0, 6.0, 12.0, 13.0, 18.0, 18.0) // fajr, sunrise, dhuhr, asr, maghrib, isha
        repeat(2) {
            val f = DoubleArray(6) { i -> h[i] / 24.0 }
            val fajr = angleTime(jd, lat, method.fajrAngle, f[0], true)
            val sunrise = angleTime(jd, lat, 0.833, f[1], true)
            val dhuhr = midDay(jd, f[2])
            val asr = asrTime(jd, lat, asrFactor, f[3])
            val maghrib = angleTime(jd, lat, 0.833, f[4], false)
            val isha = method.ishaMinutes?.let { maghrib + it / 60.0 }
                ?: angleTime(jd, lat, method.ishaAngle, f[5], false)
            h = doubleArrayOf(fajr, sunrise, dhuhr, asr, maghrib, isha)
        }

        val adjust = tz - lng / 15.0
        // The solar formula already includes the UTC offset at noon. Adding elapsed
        // minutes to local midnight would apply the DST shift a second time.
        fun at(hours: Double): ZonedDateTime =
            date.atStartOfDay().plusMinutes(Math.round((hours + adjust) * 60.0)).atZone(zone)

        return linkedMapOf(
            Prayer.FAJR to at(h[0]),
            Prayer.SUNRISE to at(h[1]),
            Prayer.DHUHR to at(h[2]),
            Prayer.ASR to at(h[3]),
            Prayer.MAGHRIB to at(h[4]),
            Prayer.ISHA to at(h[5])
        )
    }

    // ---- astronomy helpers (angles in degrees) ----
    private fun sinD(d: Double) = sin(Math.toRadians(d))
    private fun cosD(d: Double) = cos(Math.toRadians(d))
    private fun tanD(d: Double) = tan(Math.toRadians(d))
    private fun asinD(x: Double) = Math.toDegrees(asin(x))
    private fun acosD(x: Double) = Math.toDegrees(acos(x))
    private fun atanD(x: Double) = Math.toDegrees(atan(x))
    private fun atan2D(y: Double, x: Double) = Math.toDegrees(atan2(y, x))
    private fun fixAngle(a: Double) = a - 360.0 * floor(a / 360.0)
    private fun fixHour(a: Double) = a - 24.0 * floor(a / 24.0)

    private fun julian(year: Int, month: Int, day: Int): Double {
        var y = year
        var m = month
        if (m <= 2) { y -= 1; m += 12 }
        val a = floor(y / 100.0)
        val b = 2 - a + floor(a / 4.0)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + day + b - 1524.5
    }

    /** Returns (sun declination in degrees, equation of time in hours). */
    private fun sunPosition(jd: Double): Pair<Double, Double> {
        val d = jd - 2451545.0
        val g = fixAngle(357.529 + 0.98560028 * d)
        val q = fixAngle(280.459 + 0.98564736 * d)
        val l = fixAngle(q + 1.915 * sinD(g) + 0.020 * sinD(2 * g))
        val e = 23.439 - 0.00000036 * d
        val ra = fixHour(atan2D(cosD(e) * sinD(l), cosD(l)) / 15.0)
        var eqt = q / 15.0 - ra
        if (eqt > 12.0) eqt -= 24.0
        if (eqt < -12.0) eqt += 24.0
        return asinD(sinD(e) * sinD(l)) to eqt
    }

    private fun midDay(jd: Double, t: Double): Double = fixHour(12.0 - sunPosition(jd + t).second)

    private fun angleTime(jd: Double, lat: Double, angle: Double, t: Double, ccw: Boolean): Double {
        val decl = sunPosition(jd + t).first
        val noon = midDay(jd, t)
        val term = (-sinD(angle) - sinD(decl) * sinD(lat)) / (cosD(decl) * cosD(lat))
        val tt = acosD(term.coerceIn(-1.0, 1.0)) / 15.0
        return noon + if (ccw) -tt else tt
    }

    private fun asrTime(jd: Double, lat: Double, factor: Double, t: Double): Double {
        val decl = sunPosition(jd + t).first
        val angle = -atanD(1.0 / (factor + tanD(abs(lat - decl))))
        return angleTime(jd, lat, angle, t, false)
    }
}

object PrayerService {
    fun zone(s: AppSettings): ZoneId =
        try { ZoneId.of(s.tzId) } catch (e: Exception) { ZoneId.systemDefault() }

    fun method(s: AppSettings): PrayerMethod =
        PrayerMethod.entries.firstOrNull { it.name == s.method } ?: PrayerMethod.KARACHI

    /** Calculated times before any correction (used to show the user what the formula gives). */
    fun rawDay(s: AppSettings, date: LocalDate): Map<Prayer, ZonedDateTime> =
        PrayerCalculator.compute(date, s.lat, s.lng, zone(s), method(s), s.hanafi)

    /** Times after the user's own corrections, so they can match their local mosque timetable. */
    fun day(s: AppSettings, date: LocalDate): Map<Prayer, ZonedDateTime> =
        rawDay(s, date).mapValues { (p, t) -> t.plusMinutes((s.prayerOffsets.getOrNull(p.ordinal) ?: 0).toLong()) }

    /** The next prayer (sunrise is not counted as a prayer). */
    fun next(s: AppSettings, nowMs: Long = System.currentTimeMillis()): Pair<Prayer, ZonedDateTime> {
        val now = Instant.ofEpochMilli(nowMs).atZone(zone(s))
        val today = day(s, now.toLocalDate())
        val upcoming = today.entries
            .filter { it.key != Prayer.SUNRISE && it.value.isAfter(now) }
            .minByOrNull { it.value }
        if (upcoming != null) return upcoming.key to upcoming.value
        val tomorrow = day(s, now.toLocalDate().plusDays(1))
        return Prayer.FAJR to tomorrow.getValue(Prayer.FAJR)
    }
}

/** The five obligatory prayers that can have a jamat (congregation) alarm. */
object Jamat {
    val prayers = listOf(Prayer.FAJR, Prayer.DHUHR, Prayer.ASR, Prayer.MAGHRIB, Prayer.ISHA)
    fun index(p: Prayer): Int = prayers.indexOf(p)

    fun fmt(minutes: Int): String =
        java.time.LocalTime.of((minutes / 60) % 24, minutes % 60)
            .format(java.time.format.DateTimeFormatter.ofLocalizedTime(java.time.format.FormatStyle.SHORT))

    /** Jamat minutes for a prayer on a given date (Friday Dhuhr can use its own Jummah time). */
    fun minutesFor(s: AppSettings, index: Int, date: java.time.LocalDate): Int =
        if (index == 1 && date.dayOfWeek == java.time.DayOfWeek.FRIDAY && s.jummahMinutes >= 0) s.jummahMinutes
        else s.jamatMinutes[index]

    /** Next jamat moment (the actual jamat time, ignoring any "minutes before" heads-up). Null if none is switched on. */
    fun next(s: AppSettings, nowMs: Long = System.currentTimeMillis()): Pair<Prayer, ZonedDateTime>? {
        val zone = PrayerService.zone(s)
        val now = Instant.ofEpochMilli(nowMs).atZone(zone)
        var best: Pair<Prayer, ZonedDateTime>? = null
        for (i in prayers.indices) {
            if (!s.jamatOn(i)) continue
            var date = now.toLocalDate()
            var m = minutesFor(s, i, date)
            var at = date.atTime(m / 60, m % 60).atZone(zone)
            if (!at.isAfter(now)) {
                date = date.plusDays(1); m = minutesFor(s, i, date)
                at = date.atTime(m / 60, m % 60).atZone(zone)
            }
            if (best == null || at.isBefore(best.second)) best = prayers[i] to at
        }
        return best
    }
}
