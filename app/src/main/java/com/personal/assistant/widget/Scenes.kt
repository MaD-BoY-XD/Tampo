package com.personal.assistant.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.core.graphics.ColorUtils
import com.personal.assistant.data.AppSettings
import com.personal.assistant.prayer.Prayer
import com.personal.assistant.prayer.PrayerService
import java.time.Instant
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.random.Random

/**
 * Paints the "Scene" widget background: a small sky that follows the prayer of the moment
 * (sunrise glow, morning, sun at its peak, golden afternoon, dusk, night with stars and the real moon phase),
 * with a light touch for the season. Everything is drawn here, offline, with no image files.
 */
object Scenes {
    enum class Period { FAJR, MORNING, DHUHR, ASR, MAGHRIB, ISHA }
    enum class Season { WINTER, SPRING, SUMMER, MONSOON, AUTUMN }

    private fun c(argb: Long): Int = argb.toInt()

    fun draw(s: AppSettings, nowMs: Long, w: Int, h: Int): Bitmap {
        val day = Instant.ofEpochMilli(nowMs).atZone(PrayerService.zone(s)).toLocalDate()
        return render(w, h, periodAt(s, nowMs), seasonAt(s, nowMs), moonPhase(nowMs), day.dayOfYear)
    }

    // ------------------------------------------------------------------ what is it now?

    /** Which part of the prayer day we are in. Before Fajr is still "night" (Isha). */
    fun periodAt(s: AppSettings, nowMs: Long): Period {
        val now = Instant.ofEpochMilli(nowMs).atZone(PrayerService.zone(s))
        val t = PrayerService.day(s, now.toLocalDate())
        val fajr = t[Prayer.FAJR]
        val sunrise = t[Prayer.SUNRISE]
        val dhuhr = t[Prayer.DHUHR]
        val asr = t[Prayer.ASR]
        val maghrib = t[Prayer.MAGHRIB]
        val isha = t[Prayer.ISHA]
        if (fajr == null || sunrise == null || dhuhr == null || asr == null || maghrib == null || isha == null) {
            return when (now.hour) {
                in 4..5 -> Period.FAJR
                in 6..11 -> Period.MORNING
                in 12..15 -> Period.DHUHR
                in 16..17 -> Period.ASR
                in 18..19 -> Period.MAGHRIB
                else -> Period.ISHA
            }
        }
        return when {
            now.isBefore(fajr) -> Period.ISHA
            now.isBefore(sunrise) -> Period.FAJR
            now.isBefore(dhuhr) -> Period.MORNING
            now.isBefore(asr) -> Period.DHUHR
            now.isBefore(maghrib) -> Period.ASR
            now.isBefore(isha) -> Period.MAGHRIB
            else -> Period.ISHA
        }
    }

    /** South Asia uses its own five seasons (with the monsoon); everywhere else the usual four, flipped south of the equator. */
    fun seasonAt(s: AppSettings, nowMs: Long): Season {
        val month = Instant.ofEpochMilli(nowMs).atZone(PrayerService.zone(s)).monthValue
        if (s.lat in 5.0..37.0 && s.lng in 60.0..98.0) {
            return when (month) {
                12, 1, 2 -> Season.WINTER
                3, 4 -> Season.SPRING
                5, 6 -> Season.SUMMER
                7, 8, 9 -> Season.MONSOON
                else -> Season.AUTUMN
            }
        }
        val m = if (s.lat >= 0) month else (month + 5) % 12 + 1
        return when (m) {
            12, 1, 2 -> Season.WINTER
            3, 4, 5 -> Season.SPRING
            6, 7, 8 -> Season.SUMMER
            else -> Season.AUTUMN
        }
    }

    /** 0 = new moon, 0.5 = full moon (simple calculation, good to within about a day). */
    fun moonPhase(nowMs: Long): Double {
        val synodic = 29.530588853
        val days = nowMs / 86_400_000.0 - 10962.76 // days since the new moon of 6 Jan 2000, 18:14 UTC
        return (((days % synodic) + synodic) % synodic) / synodic
    }

    // ------------------------------------------------------------------ painting

    private fun sky(p: Period): IntArray = when (p) {
        Period.FAJR -> intArrayOf(c(0xFF1B2250), c(0xFF6A4C93), c(0xFFF59E5B))
        Period.MORNING -> intArrayOf(c(0xFF3F7FD6), c(0xFF7FB6F0), c(0xFFFFD9A0))
        Period.DHUHR -> intArrayOf(c(0xFF1E6FD9), c(0xFF3F9BEF), c(0xFF8FD0FF))
        Period.ASR -> intArrayOf(c(0xFF3E6A9E), c(0xFFC9946A), c(0xFFF2B96A))
        Period.MAGHRIB -> intArrayOf(c(0xFF1D1B4B), c(0xFF8A3E78), c(0xFFE9692F))
        Period.ISHA -> intArrayOf(c(0xFF050816), c(0xFF0B1636), c(0xFF1B2A55))
    }

    private fun tint(s: Season): Pair<Int, Float> = when (s) {
        Season.WINTER -> c(0xFFBFD8FF) to 0.14f
        Season.SPRING -> c(0xFFFFC1D9) to 0.10f
        Season.SUMMER -> c(0xFFFFB347) to 0.10f
        Season.MONSOON -> c(0xFF4F6B7A) to 0.28f
        Season.AUTUMN -> c(0xFFE07B39) to 0.12f
    }

    fun render(w: Int, h: Int, period: Period, season: Season, moonPhase: Double, seed: Int): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val wf = w.toFloat()
        val hf = h.toFloat()
        val u = min(wf, hf) / 200f
        val corner = min(wf, hf) * 0.09f
        cv.clipPath(Path().apply { addRoundRect(RectF(0f, 0f, wf, hf), corner, corner, Path.Direction.CW) })
        val rnd = Random(seed * 131 + w)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)

        // sky + season tint
        p.shader = LinearGradient(0f, 0f, 0f, hf, sky(period), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, wf, hf, p)
        p.shader = null
        val (tintColor, tintAlpha) = tint(season)
        p.color = ColorUtils.setAlphaComponent(tintColor, (tintAlpha * 255).toInt())
        cv.drawRect(0f, 0f, wf, hf, p)

        // stars
        val stars = when (period) {
            Period.ISHA -> if (season == Season.MONSOON) 10 else 60
            Period.MAGHRIB -> 7
            Period.FAJR -> 9
            else -> 0
        }
        p.color = Color.WHITE
        repeat(stars) {
            val x = rnd.nextFloat() * wf
            val y = rnd.nextFloat() * hf * (if (period == Period.ISHA) 0.7f else 0.4f)
            p.alpha = 110 + rnd.nextInt(145)
            cv.drawCircle(x, y, (0.6f + rnd.nextFloat() * 1.1f) * u, p)
        }
        p.alpha = 255

        // sun or moon
        val glow = when (season) { Season.MONSOON -> 0.5f; Season.SUMMER -> 1.25f; else -> 1f }
        when (period) {
            Period.ISHA -> moon(cv, wf * 0.78f, hf * 0.28f, 17f * u, moonPhase)
            Period.FAJR -> sun(cv, wf * 0.28f, hf * 0.92f, 15f * u, c(0xFFFFB86B), 3.2f * glow)
            Period.MORNING -> sun(cv, wf * 0.24f, hf * 0.58f, 14f * u, c(0xFFFFE2A0), 3.0f * glow)
            Period.DHUHR -> sun(cv, wf * 0.62f, hf * 0.24f, 17f * u, c(0xFFFFF6C8), 3.6f * glow)
            Period.ASR -> sun(cv, wf * 0.76f, hf * 0.68f, 16f * u, c(0xFFFFB05A), 3.2f * glow)
            Period.MAGHRIB -> sun(cv, wf * 0.80f, hf * 0.97f, 16f * u, c(0xFFFF7A3D), 3.4f * glow)
        }

        // clouds
        val (cloudColor, cloudAlpha, cloudCount) = when {
            season == Season.MONSOON -> Triple(c(0xFF3C4A57), 150, 5)
            period == Period.ISHA -> Triple(Color.WHITE, 0, 0)
            period == Period.MORNING || period == Period.DHUHR -> Triple(Color.WHITE, 120, 3)
            else -> Triple(c(0xFFFFD2B0), 90, 2)
        }
        repeat(cloudCount) { i ->
            val cx = (wf * (0.12f + 0.38f * i + rnd.nextFloat() * 0.1f)).coerceAtMost(wf * 0.95f)
            val cy = hf * (0.14f + rnd.nextFloat() * 0.30f)
            cloud(cv, cx, cy, u * (1.0f + rnd.nextFloat() * 0.8f), cloudColor, cloudAlpha)
        }

        // hills, coloured by season (white snow in winter)
        val (far, near) = when (season) {
            Season.WINTER -> c(0x70DCE8F8) to c(0x99F4F8FF)
            Season.SPRING -> c(0x66195F3E) to c(0x99144A32)
            Season.SUMMER -> c(0x55503418) to c(0x80382410)
            Season.MONSOON -> c(0x661E3B32) to c(0x99162A24)
            Season.AUTUMN -> c(0x66603010) to c(0x8A452008)
        }
        hill(cv, wf, hf, 0.86f, 0.06f, 0f, far)
        hill(cv, wf, hf, 0.93f, 0.05f, 0.12f, near)

        // a mosque on the horizon: darker by day, lit windows from Fajr dusk to night; small and faint behind the prayer tick bar
        val tick = wf / hf > 3f
        val tall = hf / wf > 1.6f
        val dim = period == Period.DHUHR || period == Period.MORNING
        val mosqueColor = ColorUtils.setAlphaComponent(
            ColorUtils.blendARGB(sky(period)[2], Color.BLACK, if (dim) .55f else .78f), if (tick) 150 else 235
        )
        val ms = (if (tick) 0.70f else 0.36f) * hf / 48f
        val mx = if (tick || tall) wf * 0.5f else wf * 0.80f
        mosque(cv, mx, hf * (if (tick) 0.95f else 0.965f), ms, mosqueColor, period == Period.MAGHRIB || period == Period.ISHA || period == Period.FAJR)

        // season decoration
        when (season) {
            Season.WINTER -> {
                p.color = Color.WHITE
                repeat(28) {
                    p.alpha = 90 + rnd.nextInt(110)
                    cv.drawCircle(rnd.nextFloat() * wf, rnd.nextFloat() * hf, (0.8f + rnd.nextFloat() * 1.8f) * u, p)
                }
            }
            Season.SPRING -> repeat(9) {
                p.color = c(0xFFFFC2D6)
                p.alpha = 170
                cv.drawCircle(rnd.nextFloat() * wf, rnd.nextFloat() * hf * 0.9f, (1.1f + rnd.nextFloat() * 0.8f) * u, p)
            }
            Season.AUTUMN -> repeat(9) {
                p.color = if (rnd.nextBoolean()) c(0xFFE98A2E) else c(0xFFB5541C)
                p.alpha = 200
                val x = rnd.nextFloat() * wf
                val y = rnd.nextFloat() * hf * 0.9f
                cv.save()
                cv.rotate(rnd.nextFloat() * 180f, x, y)
                cv.drawOval(RectF(x - 2.6f * u, y - 1.5f * u, x + 2.6f * u, y + 1.5f * u), p)
                cv.restore()
            }
            Season.MONSOON -> {
                p.color = Color.WHITE
                p.alpha = 70
                p.strokeWidth = 0.9f * u
                repeat(34) {
                    val x = rnd.nextFloat() * wf
                    val y = rnd.nextFloat() * hf
                    cv.drawLine(x, y, x - 3f * u, y + 12f * u, p)
                }
            }
            Season.SUMMER -> Unit // warm tint and a bigger sun glow are the summer touch
        }
        p.alpha = 255

        // soft shade at the top and bottom so white text stays readable on every scene
        p.color = Color.BLACK
        p.shader = LinearGradient(
            0f, 0f, 0f, hf,
            intArrayOf(c(0x95041929), c(0x85041C2C), c(0x81051621), c(0xA9071B28)),
            floatArrayOf(0f, 0.25f, 0.55f, 1f), Shader.TileMode.CLAMP
        )
        cv.drawRect(0f, 0f, wf, hf, p)
        p.shader = null
        return bmp
    }

    private fun sun(cv: Canvas, cx: Float, cy: Float, r: Float, color: Int, glowMul: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val gr = r * glowMul
        p.shader = RadialGradient(
            cx, cy, gr,
            intArrayOf(ColorUtils.setAlphaComponent(color, 150), ColorUtils.setAlphaComponent(color, 0)),
            null, Shader.TileMode.CLAMP
        )
        cv.drawCircle(cx, cy, gr, p)
        p.shader = null
        p.color = color
        cv.drawCircle(cx, cy, r, p)
    }

    private fun moon(cv: Canvas, cx: Float, cy: Float, r: Float, phase: Double) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = RadialGradient(
            cx, cy, r * 3f,
            intArrayOf(ColorUtils.setAlphaComponent(c(0xFFFFF3CF), 70), ColorUtils.setAlphaComponent(c(0xFFFFF3CF), 0)),
            null, Shader.TileMode.CLAMP
        )
        cv.drawCircle(cx, cy, r * 3f, p)
        p.shader = null
        val lit = ((1 - cos(2 * PI * phase)) / 2).toFloat() // 0 = new, 1 = full
        val waxing = phase < 0.5
        val shift = 2f * r * lit
        // a faint disc so even a new moon leaves a hint
        p.color = ColorUtils.setAlphaComponent(c(0xFFDCE6FF), 40)
        cv.drawCircle(cx, cy, r, p)
        val layer = cv.saveLayer(RectF(cx - r * 1.5f, cy - r * 1.5f, cx + r * 1.5f, cy + r * 1.5f), null)
        p.color = c(0xFFFFF3CF)
        cv.drawCircle(cx, cy, r, p)
        val cut = Paint(Paint.ANTI_ALIAS_FLAG)
        cut.xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        cv.drawCircle(if (waxing) cx - shift else cx + shift, cy, r, cut)
        cv.restoreToCount(layer)
    }

    /** A simple mosque silhouette: main dome, two minarets, and a lit door and windows when it is dark. [s] is one unit, the whole mosque is about 48 units tall. */
    private fun mosque(cv: Canvas, cx: Float, base: Float, s: Float, color: Int, lit: Boolean) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = color
        cv.drawRect(cx - 24 * s, base - 16 * s, cx + 24 * s, base, p)
        val dome = Path()
        dome.moveTo(cx - 17 * s, base - 16 * s)
        dome.cubicTo(cx - 17 * s, base - 34 * s, cx - 8 * s, base - 40 * s, cx, base - 40 * s)
        dome.cubicTo(cx + 8 * s, base - 40 * s, cx + 17 * s, base - 34 * s, cx + 17 * s, base - 16 * s)
        dome.close()
        cv.drawPath(dome, p)
        cv.drawRect(cx - 0.6f * s, base - 47 * s, cx + 0.6f * s, base - 40 * s, p)
        cv.drawCircle(cx, base - 47.5f * s, 1.7f * s, p)
        for (dir in listOf(-1f, 1f)) {
            val mx = cx + dir * 34 * s
            cv.drawRect(mx - 3 * s, base - 40 * s, mx + 3 * s, base, p)
            cv.drawRect(mx - 4.5f * s, base - 30 * s, mx + 4.5f * s, base - 28.5f * s, p)
            val cap = Path()
            cap.moveTo(mx - 3.5f * s, base - 40 * s)
            cap.lineTo(mx, base - 48 * s)
            cap.lineTo(mx + 3.5f * s, base - 40 * s)
            cap.close()
            cv.drawPath(cap, p)
        }
        if (lit) {
            p.color = c(0xFFFFD98A)
            cv.drawRoundRect(RectF(cx - 3.5f * s, base - 11 * s, cx + 3.5f * s, base), 3.5f * s, 3.5f * s, p)
            for (dir in listOf(-1f, 1f)) {
                cv.drawRect(cx + dir * 12 * s - 1.8f * s, base - 12 * s, cx + dir * 12 * s + 1.8f * s, base - 6 * s, p)
                cv.drawRect(cx + dir * 34 * s - 1 * s, base - 24 * s, cx + dir * 34 * s + 1 * s, base - 19 * s, p)
            }
        }
    }

    private fun cloud(cv: Canvas, cx: Float, cy: Float, s: Float, color: Int, alpha: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = ColorUtils.setAlphaComponent(color, alpha)
        cv.drawOval(RectF(cx - 22 * s, cy - 6 * s, cx + 22 * s, cy + 8 * s), p)
        cv.drawOval(RectF(cx - 12 * s, cy - 14 * s, cx + 10 * s, cy + 6 * s), p)
        cv.drawOval(RectF(cx + 2 * s, cy - 10 * s, cx + 24 * s, cy + 6 * s), p)
    }

    private fun hill(cv: Canvas, wf: Float, hf: Float, base: Float, amp: Float, shift: Float, color: Int) {
        val path = Path()
        path.moveTo(0f, hf)
        path.lineTo(0f, hf * base)
        path.cubicTo(wf * (0.25f + shift), hf * (base - amp), wf * (0.55f + shift), hf * (base + amp), wf, hf * (base - amp * 0.4f))
        path.lineTo(wf, hf)
        path.close()
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = color
        cv.drawPath(path, p)
    }
}
