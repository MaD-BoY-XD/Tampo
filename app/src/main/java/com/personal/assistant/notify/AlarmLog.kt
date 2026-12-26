package com.personal.assistant.notify

import android.content.Context
import android.os.PowerManager
import com.personal.assistant.data.AppDatabase
import com.personal.assistant.data.SettingsStore
import com.personal.assistant.prayer.Jamat
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** A small on-phone diary of what the alarms did ("alarm received", "ringing", "stopped"), so a missed alarm can be traced. Never leaves the phone. */
object AlarmLog {
    private const val FILE = "alarm_log"
    private const val MAX = 40
    private val stamp = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US)

    @Synchronized
    fun add(ctx: Context, message: String) {
        runCatching {
            val p = ctx.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            val lines = (p.getString("lines", "") ?: "").split("\n").filter { it.isNotBlank() }.toMutableList()
            lines += stamp.format(Date()) + "  " + message.replace("\n", " ")
            p.edit().putString("lines", lines.takeLast(MAX).joinToString("\n")).apply()
        }
    }

    /** Remember when an alarm was planned for, so that when it arrives we can say how late it was. */
    @Synchronized
    fun planned(ctx: Context, at: Long) {
        runCatching {
            val p = ctx.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            val keep = (p.getString("planned", "") ?: "").split(",").mapNotNull { it.toLongOrNull() }
                .filter { it > System.currentTimeMillis() - 86_400_000L }.toMutableList()
            if (at !in keep) keep += at
            p.edit().putString("planned", keep.takeLast(60).joinToString(",")).apply()
        }
    }

    /** "[3s after its planned time; screen off, deep sleep (doze)]": the key clue when an alarm rings late. */
    fun lateness(ctx: Context): String = runCatching {
        val now = System.currentTimeMillis()
        val p = ctx.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val last = (p.getString("planned", "") ?: "").split(",").mapNotNull { it.toLongOrNull() }.filter { it <= now + 2_000 }.maxOrNull()
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
        val state = (if (pm.isInteractive) "screen on" else "screen off") + (if (pm.isDeviceIdleMode) ", deep sleep (doze)" else "")
        val late = if (last == null || now - last > 6 * 3_600_000L) "no matching plan" else "${(now - last) / 1000}s after its planned time"
        "[$late; $state]"
    }.getOrDefault("")

    fun all(ctx: Context): List<String> =
        (ctx.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString("lines", "") ?: "")
            .split("\n").filter { it.isNotBlank() }

    fun clear(ctx: Context) {
        ctx.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().remove("lines").apply()
    }
}

/** Re-plans every alarm in one go. Safe to run any time; it repairs alarms lost after a force-stop or a "clean-up" by the phone. */
object AlarmMaintenance {
    private const val FILE = "alarm_log"

    private val repair = Mutex()

    // v3.9 used a direct service alarm as well as unversioned broadcasts.
    // Retire those identities during upgrade so they cannot fire alongside the new ones.
    private suspend fun retireOldPlans(ctx: Context) {
        val p = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        if (p.getBoolean("occurrence_ids", false)) return
        val am = ctx.getSystemService(android.app.AlarmManager::class.java)
        val flags = android.app.PendingIntent.FLAG_NO_CREATE or android.app.PendingIntent.FLAG_IMMUTABLE
        fun retire(action: String, id: Int) {
            val intent = android.content.Intent(ctx, ReminderReceiver::class.java).setAction(action)
            android.app.PendingIntent.getBroadcast(ctx, id, intent, flags)?.let { am.cancel(it) }
        }
        for (i in 0..4) {
            android.app.PendingIntent.getForegroundService(ctx, 7_000_000 + i,
                AlarmService.startIntent(ctx, "Jamat", "", 4_000_000+i, -1, "jamat", i), flags)?.let { am.cancel(it) }
            retire(JamatScheduler.ACTION_JAMAT, 5_000_000 + i)
            retire(JamatScheduler.ACTION_JAMAT, 6_000_000 + i)
        }
        for (d in 0..2) for (i in 0..5) retire(PrayerScheduler.ACTION_PRAYER, 2_000_000 + 10*d + i)
        AppDatabase.get(ctx).reminderDao().getAll().forEach { r ->
            for (base in listOf(0, 1_000_000, 3_000_000)) retire(ReminderScheduler.ACTION_REMINDER, base + r.id.toInt())
        }
        // Older diagnostic lines could contain personal reminder titles.
        p.edit().remove("lines").remove("next").putBoolean("occurrence_ids", true).apply()
    }

    suspend fun rescheduleEverything(ctx: Context) = repair.withLock {
        suspend fun repairOne(label: String, work: suspend () -> Unit) {
            try { work() } catch (e: Exception) { AlarmLog.add(ctx, "$label repair failed (${e.javaClass.simpleName})") }
        }
        repairOne("Upgrade") { retireOldPlans(ctx) }
        repairOne("Reminders") { ReminderScheduler.rescheduleAll(ctx) }
        repairOne("Prayer times") { PrayerScheduler.reschedule(ctx) }
        repairOne("Jamat") { JamatScheduler.reschedule(ctx) }
        repairOne("Snoozes") { Snoozes.restore(ctx) }
        repairOne("Summary") { DigestScheduler.reschedule(ctx) }
        repairOne("Keep alive") { KeepAlive.start(ctx) }
        if (!ReminderScheduler.canScheduleExact(ctx)) AlarmLog.add(ctx, "Exact timing off. Allow Alarms & reminders.")
        AlarmLog.add(ctx, "Finished checking alarm schedules")
    }

    fun rescheduleAsync(ctx: Context) {
        val app = ctx.applicationContext
        CoroutineScope(Dispatchers.Default).launch { rescheduleEverything(app) }
    }

    /** The soonest jamat or reminder alarm: (label, time in ms). */
    suspend fun nextPlanned(ctx: Context): Pair<String, Long>? {
        val now = System.currentTimeMillis()
        val s = SettingsStore(ctx).flow.first()
        val found = mutableListOf<Pair<String, Long>>()
        AlarmPlan.congregations(s, now + 1).firstOrNull()?.let {
            found += "Jamat · ${Jamat.prayers[it.index].label}" to it.trigger
        }
        Snoozes.next(ctx, now)?.let { found += "Snooze" to it }
        AppDatabase.get(ctx).reminderDao().getEnabled().filter { it.triggerAt > now }.minByOrNull { it.triggerAt }?.let {
            found += "Reminder" to it.triggerAt
        }
        return found.minByOrNull { it.second }
    }
}
