package com.personal.assistant.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import com.personal.assistant.MainActivity
import com.personal.assistant.R
import com.personal.assistant.data.AppSettings
import com.personal.assistant.data.Keys
import com.personal.assistant.data.SettingsStore
import com.personal.assistant.notify.AlarmLog
import com.personal.assistant.prayer.Jamat
import com.personal.assistant.prayer.PrayerService
import com.personal.assistant.ui.Fmt
import com.personal.assistant.ui.Strings
import com.personal.assistant.ui.gradientByName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.format.DateTimeFormatter
import com.personal.assistant.ui.Langs
import java.time.Instant
import java.time.ZonedDateTime

/**
 * The five home-screen widgets, built from scratch for reliability:
 *  - layouts use only the few view types Android allows in a widget,
 *  - a widget that fails to draw shows a small "tap to open" card instead of "Can't load widget",
 *  - they refresh on events (no timer), so they cost almost no battery.
 * Five backgrounds and a compact mode for short launcher cells.
 */
object WidgetUpdater {
    const val ACTION_REFRESH = "com.personal.assistant.widget.REFRESH"
    const val ACTION_TOGGLE_PRAYER = "com.personal.assistant.widget.TOGGLE_PRAYER"
    const val ACTION_TASBIH_TAP = "com.personal.assistant.widget.TASBIH_TAP"
    const val ACTION_TASBIH_RESET = "com.personal.assistant.widget.TASBIH_RESET"
    private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    fun refreshAll(ctx: Context, delayMs: Long = 0L) {
        val app = ctx.applicationContext
        CoroutineScope(Dispatchers.Default).launch {
            if (delayMs > 0) delay(delayMs)
            runCatching { refreshNow(app) }
        }
    }

    private val refreshLock = Mutex()

    suspend fun refreshNow(ctx: Context) = refreshLock.withLock {
        val s = SettingsStore(ctx).flow.first()
        val mgr = AppWidgetManager.getInstance(ctx)
        var needsTimer = false
        fun redraw(cls: Class<*>, build: (Context, AppSettings) -> RemoteViews) {
            for (id in mgr.getAppWidgetIds(ComponentName(ctx, cls))) {
                if (cls != TasbihWidget::class.java || s.widgetStyle == "Scene") needsTimer = true
                try {
                    val rv = safe(ctx) {
                        val view = build(ctx, s)
                        val options = mgr.getAppWidgetOptions(id)
                        val h = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
                        val w = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
                        if (h > 0) compact(view, cls, h, w, s)
                        view
                    }
                    mgr.updateAppWidget(id, rv)
                } catch (e: Exception) {
                    AlarmLog.add(ctx, "Launcher update failed (${e.javaClass.simpleName})")
                }
            }
        }
        redraw(PrayerWidget::class.java, ::buildPrayer)
        redraw(SquareWidget::class.java, ::buildSquare)
        redraw(TowerWidget::class.java, ::buildTower)
        redraw(TickWidget::class.java, ::buildTick)
        redraw(TasbihWidget::class.java, ::buildTasbih)
        if (needsTimer) scheduleRefresh(ctx, s)
        else (ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager)
            .cancel(click(ctx, PrayerWidget::class.java, ACTION_REFRESH, 22))
    }

    internal fun compact(rv: RemoteViews, cls: Class<*>, height: Int, width: Int, settings: AppSettings) {
        fun show(id: Int, visible: Boolean) = rv.setViewVisibility(id, if (visible) View.VISIBLE else View.GONE)
        when (cls) {
            PrayerWidget::class.java -> show(R.id.widget_footer, height >= 122)
            SquareWidget::class.java -> show(R.id.date, height >= 130)
            TickWidget::class.java -> show(R.id.title, height >= 78)
            TowerWidget::class.java -> {
                val narrow = width in 1..135
                show(R.id.jamat, height >= 240 && !narrow)
                if (narrow) {
                    val prayer = PrayerService.next(settings).first
                    rv.setTextViewText(R.id.label, Strings.tr(settings.appLang, prayer.label))
                    rv.setTextColor(R.id.label, accent(settings))
                }
            }
        }
    }

    /** True if the phone's launcher accepted the request to pin the widget (it then shows its own confirmation). */
    fun requestPin(ctx: Context, kind: String): Boolean {
        val mgr = AppWidgetManager.getInstance(ctx)
        if (!mgr.isRequestPinAppWidgetSupported) return false
        val cls = when (kind) {
            "prayer" -> PrayerWidget::class.java
            "square" -> SquareWidget::class.java
            "tower" -> TowerWidget::class.java
            "tick" -> TickWidget::class.java
            else -> TasbihWidget::class.java
        }
        return runCatching { mgr.requestPinAppWidget(ComponentName(ctx, cls), null, null) }.getOrDefault(false)
    }

    // ---------------------------------------------------------------- look

    private fun isDark(s: AppSettings) = s.widgetStyle == "Paper" ||
        (s.widgetDark && s.widgetStyle in listOf("Glass", "Transparent"))
    private fun fg(s: AppSettings): Int = if (isDark(s)) 0xff122f2a.toInt() else 0xffffffff.toInt()
    private fun muted(s: AppSettings) = ColorUtils.setAlphaComponent(fg(s), if (isDark(s)) 0xc5 else 0xe0)
    private fun faint(s: AppSettings) = ColorUtils.setAlphaComponent(fg(s), 0x4d)
    private fun accent(s: AppSettings): Int {
        if (s.widgetStyle == "Scene") return 0xffffe4a7.toInt()
        val c = gradientByName(s.accent).c1.toArgb()
        if (s.widgetStyle == "Paper" && s.accent == "Jade") return 0xff006d57.toInt()
        return if (isDark(s)) ColorUtils.blendARGB(c, 0xff000000.toInt(), .53f)
               else ColorUtils.blendARGB(c, 0xffffffff.toInt(), .53f)
    }

    private fun badge(s: AppSettings) = if (isDark(s)) R.drawable.widget_bg_badge else R.drawable.widget_bg_badge_light

    /** Background for the chosen style and the text colours (strong = main text, soft = secondary text). */
    private fun look(ctx: Context, rv: RemoteViews, s: AppSettings, strong: IntArray, soft: IntArray, w: Int = 400, h: Int = 400) {
        if (s.widgetStyle == "Scene") {
            // a little sky that follows the prayer of the moment and the season
            rv.setInt(R.id.root, "setBackgroundResource", 0)
            rv.setViewVisibility(R.id.scene, View.VISIBLE)
            rv.setImageViewBitmap(R.id.scene, Scenes.draw(s, System.currentTimeMillis(), w, h))
        } else {
            rv.setViewVisibility(R.id.scene, View.GONE)
            val bg = when (s.widgetStyle) {
                "Paper" -> R.drawable.widget_bg_paper
                "Glass" -> if (isDark(s)) R.drawable.widget_bg_ice else R.drawable.widget_bg_glass
                "Gradient" -> when (s.accent) {
                    "Aurora" -> R.drawable.widget_bg_aurora
                    "Candy" -> R.drawable.widget_bg_candy
                    "Crimson" -> R.drawable.widget_bg_crimson
                    "Ember" -> R.drawable.widget_bg_ember
                    "Emerald" -> R.drawable.widget_bg_emerald
                    "Forest" -> R.drawable.widget_bg_forest
                    "Gold" -> R.drawable.widget_bg_gold
                    "Mono" -> R.drawable.widget_bg_mono
                    "Neon" -> R.drawable.widget_bg_neon
                    "Ocean" -> R.drawable.widget_bg_ocean
                    "Peach" -> R.drawable.widget_bg_peach
                    "Rose" -> R.drawable.widget_bg_rose
                    "Royal" -> R.drawable.widget_bg_royal
                    "Sky" -> R.drawable.widget_bg_sky
                    "Sunset" -> R.drawable.widget_bg_sunset
                    "Violet" -> R.drawable.widget_bg_violet
                    else -> R.drawable.widget_bg_jade
                }
                else -> 0
            }
            rv.setInt(R.id.root, "setBackgroundResource", bg)
        }
        strong.forEach { rv.setTextColor(it, fg(s)) }
        soft.forEach { rv.setTextColor(it, muted(s)) }
    }

    /** A thin rounded progress bar drawn as a picture (a plain ProgressBar is fragile inside widgets). */
    private fun barBitmap(fraction: Float, fill: Int, track: Int): Bitmap {
        val w = 400
        val h = 12
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = track
        c.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), h / 2f, h / 2f, p)
        if (fraction > 0f) {
            p.color = fill
            val fw = (w * fraction.coerceIn(0f, 1f)).coerceAtLeast(h.toFloat())
            c.drawRoundRect(RectF(0f, 0f, fw, h.toFloat()), h / 2f, h / 2f, p)
        }
        return bmp
    }

    /** How far we are between the previous prayer and the next one, 0..1. */
    private fun progress(s: AppSettings, now: Long, nextAt: Long): Float {
        val d = Instant.ofEpochMilli(now).atZone(PrayerService.zone(s)).toLocalDate()
        val all = (PrayerService.day(s, d.minusDays(1)).values + PrayerService.day(s, d).values).map { it.toInstant().toEpochMilli() }
        val prev = all.filter { it <= now }.maxOrNull() ?: return 0f
        val span = (nextAt - prev).coerceAtLeast(1L)
        return ((now - prev).toFloat() / span).coerceIn(0f, 1f)
    }

    private fun countdown(rv: RemoteViews, id: Int, now: Long, atMs: Long) {
        rv.setChronometer(id, SystemClock.elapsedRealtime() + (atMs - now), null, true)
        rv.setChronometerCountDown(id, true)
    }

    private fun openApp(ctx: Context, page: String = "prayer") = PendingIntent.getActivity(
        ctx, if (page == "prayer") 21 else 23, Intent(ctx, MainActivity::class.java)
            .putExtra("widget_page", page)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP), FLAGS
    )

    private fun click(ctx: Context, cls: Class<*>, action: String, code: Int, index: Int = 0) =
        PendingIntent.getBroadcast(ctx, code, Intent(ctx, cls).setAction(action).putExtra("i", index), FLAGS)

    private fun prayerDay(s: AppSettings, nowMs: Long) =
        Instant.ofEpochMilli(nowMs).atZone(PrayerService.zone(s)).toLocalDate().toEpochDay()

    private fun jamatLine(s: AppSettings, now: Long): String {
        val j = Jamat.next(s, now) ?: return s.cityName
        return Strings.tr(s.appLang, "Jamat") + " · " + Strings.tr(s.appLang, j.first.label) + " " + Fmt.prayerTime(j.second)
    }

    /** If a widget cannot be drawn for any reason, show a small card instead of the phone's "Can't load widget". */
    private fun safe(ctx: Context, build: () -> RemoteViews): RemoteViews = try {
        build()
    } catch (e: Exception) {
        AlarmLog.add(ctx, "a widget could not be drawn: ${e.javaClass.simpleName} ${e.message}")
        RemoteViews(ctx.packageName, R.layout.widget_error).apply {
            setTextViewText(R.id.msg, "Tampo · tap to open")
            setOnClickPendingIntent(R.id.root, openApp(ctx))
        }
    }

    /** One quiet refresh at the next prayer time or midnight, whichever is first. Non-waking. */
    private fun scheduleRefresh(ctx: Context, s: AppSettings) {
        val zone = PrayerService.zone(s)
        val nextPrayer = PrayerService.next(s).second.toInstant().toEpochMilli() + 2_000
        val midnight = ZonedDateTime.now(zone).toLocalDate().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() + 5_000
        val pi = click(ctx, PrayerWidget::class.java, ACTION_REFRESH, 22)
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val sunrise = PrayerService.day(s, ZonedDateTime.now(zone).toLocalDate())[com.personal.assistant.prayer.Prayer.SUNRISE]
            ?.toInstant()?.toEpochMilli()?.plus(2_000)?.takeIf { it > System.currentTimeMillis() } ?: Long.MAX_VALUE
        val jamat = Jamat.next(s)?.second?.toInstant()?.toEpochMilli()?.plus(2_000) ?: Long.MAX_VALUE
        val at = minOf(nextPrayer, midnight, sunrise, jamat)
        // Refresh only at a boundary. This does not wake a sleeping phone.
        runCatching { am.setExact(AlarmManager.RTC, at, pi) }
            .getOrElse { am.set(AlarmManager.RTC, at, pi) }
    }

    // ---------------------------------------------------------------- the five widgets

    private val COLUMNS = intArrayOf(R.id.col0, R.id.col1, R.id.col2, R.id.col3, R.id.col4)
    private val NAME_IDS = intArrayOf(R.id.n0, R.id.n1, R.id.n2, R.id.n3, R.id.n4)
    private val TIME_IDS = intArrayOf(R.id.t0, R.id.t1, R.id.t2, R.id.t3, R.id.t4)

    private fun fillPrayerColumns(rv: RemoteViews, s: AppSettings, times: Map<com.personal.assistant.prayer.Prayer, ZonedDateTime>, next: com.personal.assistant.prayer.Prayer) {
        val acc = accent(s)
        Jamat.prayers.forEachIndexed { i, p ->
            val isNext = p == next
            rv.setTextViewText(NAME_IDS[i], Strings.tr(s.appLang, p.label))
            rv.setTextViewText(TIME_IDS[i], times.getValue(p).format(DateTimeFormatter.ofPattern("HH:mm")))
            rv.setInt(COLUMNS[i], "setBackgroundResource", if (isNext) badge(s) else 0)
            rv.setTextColor(NAME_IDS[i], if (isNext) acc else muted(s))
            rv.setTextColor(TIME_IDS[i], if (isNext) acc else fg(s))
        }
    }

    internal fun buildPrayer(ctx: Context, s: AppSettings): RemoteViews {
        val rv = RemoteViews(ctx.packageName, R.layout.widget_prayer)
        val now = System.currentTimeMillis()
        val (next, at) = PrayerService.next(s, now)
        val atMs = at.toInstant().toEpochMilli()
        val date = Instant.ofEpochMilli(now).atZone(PrayerService.zone(s)).toLocalDate()
        val times = PrayerService.day(s, at.toLocalDate())
        look(ctx, rv, s, intArrayOf(R.id.countdown), intArrayOf(R.id.jamat, R.id.date), 560, 260)
        rv.setTextViewText(R.id.title, Strings.tr(s.appLang, "Next prayer") + " · " + Strings.tr(s.appLang, next.label))
        rv.setTextColor(R.id.title, accent(s))
        countdown(rv, R.id.countdown, now, atMs)
        rv.setImageViewBitmap(R.id.bar, barBitmap(progress(s, now, atMs), accent(s), faint(s)))
        fillPrayerColumns(rv, s, times, next)
        rv.setTextViewText(R.id.jamat, jamatLine(s, now))
        rv.setTextViewText(R.id.date, if (date != at.toLocalDate()) Strings.tr(s.appLang, "Tomorrow")
            else Fmt.hijriDate(date, s.hijriAdjust, s.appLang))
        rv.setOnClickPendingIntent(R.id.root, openApp(ctx))
        return rv
    }

    internal fun buildSquare(ctx: Context, s: AppSettings): RemoteViews {
        val rv = RemoteViews(ctx.packageName, R.layout.widget_square)
        val now = System.currentTimeMillis()
        val (next, at) = PrayerService.next(s, now)
        val atMs = at.toInstant().toEpochMilli()
        look(ctx, rv, s, intArrayOf(R.id.name, R.id.time, R.id.countdown), intArrayOf(R.id.label, R.id.date), 320, 320)
        rv.setTextViewText(R.id.label, Strings.tr(s.appLang, "Next prayer"))
        rv.setTextViewText(R.id.name, Strings.tr(s.appLang, next.label))
        rv.setTextViewText(R.id.time, Fmt.prayerTime(at))
        countdown(rv, R.id.countdown, now, atMs)
        rv.setImageViewBitmap(R.id.bar, barBitmap(progress(s, now, atMs), accent(s), faint(s)))
        val day = Instant.ofEpochMilli(now).atZone(PrayerService.zone(s)).toLocalDate()
        rv.setTextViewText(R.id.date, if (at.toLocalDate() == day) Fmt.hijriDate(day, s.hijriAdjust, s.appLang) else Strings.tr(s.appLang, "Tomorrow"))
        rv.setTextColor(R.id.countdown, accent(s))
        rv.setOnClickPendingIntent(R.id.root, openApp(ctx))
        return rv
    }

    internal fun buildTower(ctx: Context, s: AppSettings): RemoteViews {
        val rv = RemoteViews(ctx.packageName, R.layout.widget_tower)
        val now = System.currentTimeMillis()
        val (next, at) = PrayerService.next(s, now)
        val atMs = at.toInstant().toEpochMilli()
        val date = Instant.ofEpochMilli(now).atZone(PrayerService.zone(s)).toLocalDate()
        val times = PrayerService.day(s, at.toLocalDate())
        look(ctx, rv, s, intArrayOf(R.id.date, R.id.countdown), intArrayOf(R.id.label, R.id.jamat), 300, 640)
        rv.setInt(R.id.divider, "setBackgroundColor", faint(s))
        val dayLabel = if (at.toLocalDate() == date) date.format(DateTimeFormatter.ofPattern("EEE, d MMM", Langs.locale(s.appLang)))
            else Strings.tr(s.appLang, "Tomorrow")
        rv.setTextViewText(R.id.date, dayLabel + "\n" + Fmt.hijriDate(at.toLocalDate(), s.hijriAdjust, s.appLang))
        fillPrayerColumns(rv, s, times, next)
        rv.setTextViewText(R.id.label, Strings.tr(s.appLang, "Next prayer") + " · " + Strings.tr(s.appLang, next.label))
        countdown(rv, R.id.countdown, now, atMs)
        rv.setImageViewBitmap(R.id.bar, barBitmap(progress(s, now, atMs), accent(s), faint(s)))
        rv.setTextViewText(R.id.jamat, jamatLine(s, now))
        rv.setOnClickPendingIntent(R.id.root, openApp(ctx))
        return rv
    }

    internal fun buildTick(ctx: Context, s: AppSettings): RemoteViews {
        val rv = RemoteViews(ctx.packageName, R.layout.widget_tick)
        val day = prayerDay(s, System.currentTimeMillis())
        val acc = accent(s)
        val boxes = intArrayOf(R.id.b0, R.id.b1, R.id.b2, R.id.b3, R.id.b4)
        val checks = intArrayOf(R.id.c0, R.id.c1, R.id.c2, R.id.c3, R.id.c4)
        val labels = intArrayOf(R.id.l0, R.id.l1, R.id.l2, R.id.l3, R.id.l4)
        val done = (0..4).count { s.prayed.contains("$day:$it") }
        look(ctx, rv, s, intArrayOf(), labels, 560, 150)
        rv.setTextViewText(R.id.title, Strings.tr(s.appLang, "Prayers today") + " · $done/5")
        rv.setTextColor(R.id.title, acc)
        rv.setOnClickPendingIntent(R.id.title, openApp(ctx))
        Jamat.prayers.forEachIndexed { i, p ->
            val on = s.prayed.contains("$day:$i")
            rv.setTextViewText(checks[i], if (on) "✓" else "○")
            rv.setTextColor(checks[i], if (on) acc else muted(s))
            rv.setInt(boxes[i], "setBackgroundResource", if (on) badge(s) else 0)
            rv.setContentDescription(boxes[i], Strings.tr(s.appLang, p.label) + if (on) " ✓" else " ○")
            rv.setTextViewText(labels[i], Strings.tr(s.appLang, p.label))
            rv.setOnClickPendingIntent(boxes[i], click(ctx, TickWidget::class.java, ACTION_TOGGLE_PRAYER, 30 + i, i))
        }
        return rv
    }

    internal fun buildTasbih(ctx: Context, s: AppSettings): RemoteViews {
        val rv = RemoteViews(ctx.packageName, R.layout.widget_tasbih)
        val inRound = if (s.tasbihTarget > 0) s.tasbihCount % s.tasbihTarget else s.tasbihCount
        look(ctx, rv, s, intArrayOf(R.id.hint), intArrayOf(R.id.total, R.id.reset), 320, 320)
        rv.setTextViewText(R.id.hint, Strings.tr(s.appLang, "Tasbih") + " · " + Strings.tr(s.appLang, "Tap to count"))
        rv.setTextViewText(R.id.count, inRound.toString())
        rv.setTextColor(R.id.count, accent(s))
        rv.setTextViewText(R.id.total, (if (s.tasbihTarget > 0) "/ ${s.tasbihTarget}  ·  " else "") + Strings.tr(s.appLang, "Total") + " ${s.tasbihCount}")
        rv.setTextViewText(R.id.reset, Strings.tr(s.appLang, "Reset"))
        rv.setInt(R.id.reset, "setBackgroundResource", badge(s))
        rv.setOnClickPendingIntent(R.id.total, openApp(ctx, "tasbih"))
        rv.setOnClickPendingIntent(R.id.tap, click(ctx, TasbihWidget::class.java, ACTION_TASBIH_TAP, 40))
        rv.setOnClickPendingIntent(R.id.reset, click(ctx, TasbihWidget::class.java, ACTION_TASBIH_RESET, 41))
        return rv
    }

    // ---------------------------------------------------------------- what the taps do

    suspend fun togglePrayer(ctx: Context, index: Int) {
        if (index !in 0..4) return
        val store = SettingsStore(ctx)
        val s = store.flow.first()
        store.togglePrayer(prayerDay(s, System.currentTimeMillis()), index)
    }

    suspend fun tasbihTap(ctx: Context) {
        val store = SettingsStore(ctx)
        store.countTasbih()
    }

    suspend fun tasbihReset(ctx: Context) = SettingsStore(ctx).set(Keys.TASBIH_COUNT, 0)
}

/** Shared behaviour: redraw on update or resize, handle the tap actions, then redraw. */
abstract class BaseWidget : AppWidgetProvider() {
    private fun work(context: Context, block: suspend (Context) -> Unit) {
        val pending = goAsync()
        val app = context.applicationContext
        CoroutineScope(Dispatchers.Default).launch {
            try {
                runCatching { block(app) }
                runCatching { WidgetUpdater.refreshNow(app) }
            } finally {
                pending.finish()
            }
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) = work(context) { }

    override fun onDisabled(context: Context) = work(context) { }

    override fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle) =
        work(context) { }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            WidgetUpdater.ACTION_REFRESH -> work(context) { }
            WidgetUpdater.ACTION_TOGGLE_PRAYER -> work(context) { WidgetUpdater.togglePrayer(it, intent.getIntExtra("i", -1)) }
            WidgetUpdater.ACTION_TASBIH_TAP -> work(context) { WidgetUpdater.tasbihTap(it) }
            WidgetUpdater.ACTION_TASBIH_RESET -> work(context) { WidgetUpdater.tasbihReset(it) }
        }
    }
}

class PrayerWidget : BaseWidget()
class SquareWidget : BaseWidget()
class TowerWidget : BaseWidget()
class TickWidget : BaseWidget()
class TasbihWidget : BaseWidget()
