package com.personal.assistant.notify

import android.app.AlarmManager
import android.os.PowerManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.personal.assistant.data.AppDatabase
import com.personal.assistant.data.SettingsStore
import com.personal.assistant.data.isScheduled
import com.personal.assistant.prayer.Jamat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Fires when a reminder or prayer alarm goes off. Not exported: only this app can trigger it. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        AlarmLog.add(app, "alarm received (" + (intent.action ?: "?").substringAfterLast('.') + ") " + AlarmLog.lateness(app))
        // AlarmManager's own wake lock ends as soon as onReceive returns.
        val cpu = runCatching {
            (app.getSystemService(Context.POWER_SERVICE) as PowerManager)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Tampo:delivery").apply { acquire(15_000L) }
        }.getOrNull()
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                handle(app, intent)
            } catch (e: Exception) {
                // Never crash from a background alarm, but never lose one silently either.
                AlarmLog.add(app, "Alarm failed (${e.javaClass.simpleName})")
                val a = intent.action ?: ""
                if (a.endsWith("REMINDER") || a.endsWith("JAMAT") || a.endsWith("SNOOZE") || a.endsWith("TEST")) {
                    runCatching {
                        NotificationHelper.showSimple(
                            app, 777_004, "Tampo",
                            "An alarm just went off but could not ring properly. Open Tampo and check Alarm health.",
                            NotificationHelper.CH_REMINDERS
                        )
                    }
                }
            } finally {
                runCatching { if (cpu?.isHeld == true) cpu.release() }
                pending.finish()
            }
        }
    }

    /** Rings the alarm (sound / voice / vibration as chosen in Settings); falls back to a normal notification. */
    private suspend fun ring(ctx: Context, title: String, text: String, notifId: Int, reminderId: Long, kind: String, index: Int = -1, fallback: () -> Unit) {
        val s = SettingsStore(ctx).flow.first()
        val hasAzan = kind == "jamat" && (s.azanUri.isNotBlank() || (index == 0 && s.azanFajrUri.isNotBlank()))
        val wantsEffects = hasAzan || s.alarmSound || s.alarmVoice || s.alarmVibrate
        val started = wantsEffects && AlarmService.start(ctx, title, text, notifId, reminderId, kind, index)
        AlarmLog.add(ctx, if (started) "Starting $kind alarm" else "$kind notification only")
        if (!started) fallback()
    }

    internal suspend fun handle(ctx: Context, intent: Intent) {
        NotificationHelper.ensureChannels(ctx)
        val at = intent.getLongExtra(ReminderScheduler.EXTRA_AT, 0)
        when (intent.action) {
            ReminderScheduler.ACTION_REMINDER -> {
                val id = intent.getLongExtra(ReminderScheduler.EXTRA_ID, -1L)
                val snoozed = intent.getBooleanExtra(ReminderScheduler.EXTRA_SNOOZED, false)
                ReminderScheduler.consume(ctx, id, at, snoozed) { r ->
                    ring(ctx, "Reminder", r.title.text, id.toInt(), id, "reminder") { NotificationHelper.showReminder(ctx, r) }
                }
            }
            ReminderScheduler.ACTION_TEST -> {
                val msg = "Your 60-second test alarm"
                ring(ctx, "Test", msg, 777_003, -1L, "reminder") { NotificationHelper.showSimple(ctx, 777_003, "Test", msg, NotificationHelper.CH_REMINDERS) }
            }
            ReminderScheduler.ACTION_SNOOZE -> {
                val id = intent.getLongExtra(ReminderScheduler.EXTRA_ID, -1L)
                if (id >= 0) {
                    NotificationHelper.cancel(ctx, id.toInt())
                    ReminderScheduler.scheduleSnooze(ctx, id, 10)
                }
            }
            JamatScheduler.ACTION_JAMAT -> {
                val index = intent.getIntExtra(JamatScheduler.EXTRA_INDEX, -1)
                val s = SettingsStore(ctx).flow.first()
                if (index !in 0..4 || !s.jamatOn(index)) return
                val snoozed = intent.getBooleanExtra(JamatScheduler.EXTRA_SNOOZED, false)
                val text = if (snoozed) {
                    if (!Snoozes.take(ctx, true, index.toLong(), at)) return
                    "${Jamat.prayers[index].label} jamat time"
                } else {
                    if (!CalendarAlarms.claim(ctx, JamatScheduler.ACTION_JAMAT, index, at)) return
                    val event = AlarmPlan.congregations(s, at).firstOrNull { it.index == index && it.trigger == at } ?: return
                    event.message(s.jamatLeadMin, System.currentTimeMillis())
                }
                ring(ctx, "Jamat", text, 4_000_000 + index, -1L, "jamat", index) {
                    NotificationHelper.showSimple(ctx, 4_000_000 + index, "Jamat", text)
                }
                JamatScheduler.reschedule(ctx) // plan tomorrow's alarm
                runCatching { com.personal.assistant.widget.WidgetUpdater.refreshNow(ctx) } // widgets show the next jamat
            }
            DigestScheduler.ACTION_DIGEST -> {
                val s = SettingsStore(ctx).flow.first()
                if (s.digestOn) {
                    val db = AppDatabase.get(ctx)
                    val openTasks = db.taskDao().getAll().count { !it.isDone }
                    val today = java.time.LocalDate.now().toEpochDay()
                    val logs = db.habitDao().getAllLogs().filter { it.epochDay == today }.map { it.habitId }.toSet()
                    val habitsLeft = db.habitDao().getAllHabits().count { !it.isArchived && it.isScheduled(today) && it.id !in logs }
                    val slot = intent.getIntExtra("slot", 0)
                    val text = "$openTasks open tasks · $habitsLeft habits left today"
                    if (openTasks > 0 || habitsLeft > 0) {
                        NotificationHelper.showSimple(ctx, 7_000_100 + slot, if (slot == 0) "Good morning" else "Good evening", text, NotificationHelper.CH_DIGEST)
                    }
                }
                DigestScheduler.reschedule(ctx)
            }
            PrayerScheduler.ACTION_PRAYER -> {
                val index = intent.getIntExtra(PrayerScheduler.EXTRA_INDEX, -1)
                if (!CalendarAlarms.claim(ctx, PrayerScheduler.ACTION_PRAYER, index, at)) return
                val name = com.personal.assistant.prayer.Prayer.entries.getOrNull(index)?.label ?: return
                val s = SettingsStore(ctx).flow.first()
                if (s.prayerNotify) NotificationHelper.showPrayer(ctx, name, index, s.cityName)
                PrayerScheduler.reschedule(ctx) // keep the rolling 3-day window topped up
                runCatching { com.personal.assistant.widget.WidgetUpdater.refreshNow(ctx) } // widgets flip to the next prayer on time
            }
        }
    }
}

/** Re-creates all alarms after reboot, app update, or time/zone change (Android forgets alarms on reboot). */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val allowed = setOf(
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_TIME_CHANGED
        )
        val granted = android.os.Build.VERSION.SDK_INT >= 31 &&
            intent.action == AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED &&
            ReminderScheduler.canScheduleExact(context)
        if (!granted && intent.action !in allowed) return
        val app = context.applicationContext
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                AlarmLog.add(app, "Repair after ${intent.action?.substringAfterLast('.')}")
                AlarmMaintenance.rescheduleEverything(app)
                com.personal.assistant.widget.WidgetUpdater.refreshNow(app)
            } catch (e: Exception) {
                AlarmLog.add(app, "Background repair failed (${e.javaClass.simpleName})")
            } finally {
                pending.finish()
            }
        }
    }
}
