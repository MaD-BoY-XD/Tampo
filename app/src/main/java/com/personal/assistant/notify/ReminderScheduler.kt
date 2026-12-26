package com.personal.assistant.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.personal.assistant.MainActivity
import com.personal.assistant.data.*
import com.personal.assistant.prayer.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate

private fun Context.alarms() = getSystemService(Context.ALARM_SERVICE) as AlarmManager
private fun Context.plans() = getSharedPreferences("tampo_plans", Context.MODE_PRIVATE)
private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

/** Snoozes survive a reboot. Only opaque IDs and times are stored here. */
internal object Snoozes {
    private const val PREFIX = "snooze."
    private fun key(jamat: Boolean, id: Long) = PREFIX + (if (jamat) "j." else "r.") + id

    @Synchronized fun arm(ctx: Context, jamat: Boolean, id: Long, at: Long) {
        val action = if (jamat) JamatScheduler.ACTION_JAMAT else ReminderScheduler.ACTION_REMINDER
        val pi = ReminderScheduler.pendingIntent(ctx, action, id.toInt()) {
            data = Uri.parse("tampo://snooze/$id")
            putExtra(ReminderScheduler.EXTRA_ID, id)
            putExtra(JamatScheduler.EXTRA_INDEX, id.toInt())
            putExtra(ReminderScheduler.EXTRA_SNOOZED, true)
            putExtra(ReminderScheduler.EXTRA_AT, at)
        }
        ctx.plans().edit().putLong(key(jamat, id), at).apply()
        ReminderScheduler.setAlarm(ctx, maxOf(at, System.currentTimeMillis() + 500), pi)
    }

    @Synchronized fun take(ctx: Context, jamat: Boolean, id: Long, at: Long): Boolean {
        val k = key(jamat, id)
        if (at <= 0 || ctx.plans().getLong(k, 0) != at) return false
        ctx.plans().edit().remove(k).apply()
        return true
    }

    @Synchronized fun cancel(ctx: Context, jamat: Boolean, id: Long) {
        val k = key(jamat, id)
        if (!ctx.plans().contains(k)) return
        ctx.plans().edit().remove(k).apply()
        val action = if (jamat) JamatScheduler.ACTION_JAMAT else ReminderScheduler.ACTION_REMINDER
        ctx.alarms().cancel(ReminderScheduler.pendingIntent(ctx, action, id.toInt()) {
            data = Uri.parse("tampo://snooze/$id")
        })
    }

    @Synchronized fun restore(ctx: Context) {
        val now = System.currentTimeMillis()
        ctx.plans().all.forEach { (k, value) ->
            if (k.startsWith(PREFIX) && value is Long) {
                val id = k.substringAfterLast('.').toLongOrNull() ?: return@forEach
                val jamat = k.startsWith(PREFIX + "j.")
                if (value >= now - AlarmPlan.GRACE) arm(ctx, jamat, id, value)
                else cancel(ctx, jamat, id)
            }
        }
    }

    fun next(ctx: Context, now: Long) = ctx.plans().all.entries
        .filter { it.key.startsWith(PREFIX) }.mapNotNull { it.value as? Long }.filter { it > now }.minOrNull()
}

object ReminderScheduler {
    const val ACTION_REMINDER = "com.personal.assistant.action.REMINDER"
    const val ACTION_SNOOZE = "com.personal.assistant.action.SNOOZE"
    const val ACTION_TEST = "com.personal.assistant.action.TEST"
    const val EXTRA_ID = "id"
    const val EXTRA_SNOOZED = "snoozed"
    const val EXTRA_AT = "scheduled_at"
    private const val MISSED_WINDOW_MS = 24L * 60 * 60 * 1000
    private val lock = Mutex()

    fun canScheduleExact(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || ctx.alarms().canScheduleExactAlarms()

    internal fun pendingIntent(ctx: Context, action: String, requestCode: Int, extras: Intent.() -> Unit = {}): PendingIntent =
        PendingIntent.getBroadcast(ctx, requestCode, Intent(ctx, ReminderReceiver::class.java).setAction(action).apply(extras), FLAGS)

    /** Never claim exact delivery if Android has only accepted an inexact alarm. */
    internal fun setAlarm(ctx: Context, atMillis: Long, pi: PendingIntent): Boolean {
        val am = ctx.alarms()
        val exact = canScheduleExact(ctx)
        try {
            if (exact) {
                val show = PendingIntent.getActivity(ctx, 9, Intent(ctx, MainActivity::class.java), FLAGS)
                runCatching { am.setAlarmClock(AlarmManager.AlarmClockInfo(atMillis, show), pi) }
                    .getOrElse { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi) }
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
            }
        } catch (e: Exception) {
            try {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
                AlarmLog.add(ctx, "Exact alarm denied. Scheduled an approximate alert.")
            } catch (failure: Exception) {
                AlarmLog.add(ctx, "Android rejected the alarm (${failure.javaClass.simpleName})")
                return false
            }
        }
        AlarmLog.planned(ctx, atMillis)
        return true
    }

    internal fun backup(ctx: Context, at: Long, pi: PendingIntent) {
        if (canScheduleExact(ctx)) runCatching {
            ctx.alarms().setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at + AlarmPlan.BACKUP_DELAY, pi)
        }.onFailure { AlarmLog.add(ctx, "Backup route unavailable (${it.javaClass.simpleName})") }
    }

    fun testIn(ctx: Context, seconds: Int): Boolean {
        val at = System.currentTimeMillis() + seconds * 1000L
        return setAlarm(ctx, at, pendingIntent(ctx, ACTION_TEST, 777_100) { putExtra(EXTRA_AT, at) })
    }

    private fun pi(ctx: Context, id: Long, at: Long, backup: Boolean) =
        pendingIntent(ctx, ACTION_REMINDER, if (backup) 2 else 1) {
            data = Uri.parse("tampo://reminder/$id")
            putExtra(EXTRA_ID, id)
            putExtra(EXTRA_AT, at)
        }

    private fun schedule(ctx: Context, id: Long, at: Long): Boolean {
        val fire = maxOf(at, System.currentTimeMillis() + 500)
        val accepted = setAlarm(ctx, fire, pi(ctx, id, at, false))
        backup(ctx, fire, pi(ctx, id, at, true))
        return accepted
    }

    fun cancel(ctx: Context, id: Long) {
        ctx.alarms().cancel(pi(ctx, id, 0, false))
        ctx.alarms().cancel(pi(ctx, id, 0, true))
        Snoozes.cancel(ctx, false, id)
        NotificationHelper.cancel(ctx, id.toInt())
    }

    fun scheduleSnooze(ctx: Context, id: Long, minutes: Int) =
        Snoozes.arm(ctx, false, id, System.currentTimeMillis() + minutes * 60_000L)

    fun nextOccurrence(base: Long, repeat: Int, now: Long) = AlarmPlan.repeatAfter(base, repeat, now)

    suspend fun save(ctx: Context, r: ReminderEntity): Boolean = withContext(Dispatchers.IO) {
        lock.withLock {
            val inserted = AppDatabase.get(ctx).reminderDao().upsert(r)
            val id = if (r.id == 0L) inserted else r.id
            Snoozes.cancel(ctx, false, id)
            if (r.isEnabled) schedule(ctx, id, r.triggerAt) else { cancel(ctx, id); true }
        }
    }

    suspend fun delete(ctx: Context, r: ReminderEntity) = lock.withLock {
        AppDatabase.get(ctx).reminderDao().delete(r)
        cancel(ctx, r.id)
    }

    // A duplicate or stale intent cannot advance a repeat or revive a disabled reminder.
    suspend fun consume(ctx: Context, id: Long, at: Long, snoozed: Boolean, ring: suspend (ReminderEntity) -> Unit) =
        lock.withLock {
            val dao = AppDatabase.get(ctx).reminderDao()
            val r = dao.get(id) ?: return@withLock
            val now = System.currentTimeMillis()
            if (at > now + 250L) return@withLock
            if (snoozed) {
                if (Snoozes.take(ctx, false, id, at)) ring(r)
                return@withLock
            }
            if (!r.isEnabled || r.triggerAt != at) return@withLock
            ring(r)
            if (r.repeat == 0) dao.upsert(r.copy(isEnabled = false))
            else {
                val next = nextOccurrence(at, r.repeat, maxOf(now, at))
                dao.upsert(r.copy(triggerAt = next))
                schedule(ctx, id, next)
            }
            Unit
        }

    suspend fun rescheduleAll(ctx: Context) = lock.withLock {
        val dao = AppDatabase.get(ctx).reminderDao()
        val now = System.currentTimeMillis()
        dao.getEnabled().forEach { r ->
            // A cold launch or reboot close to the due time must not mark a ringing alarm missed.
            if (r.triggerAt >= now - AlarmPlan.GRACE) schedule(ctx, r.id, r.triggerAt)
            else {
                if (now - r.triggerAt < MISSED_WINDOW_MS) NotificationHelper.showReminder(ctx, r, missed = true)
                if (r.repeat == 0) dao.upsert(r.copy(isEnabled = false))
                else {
                    val next = nextOccurrence(r.triggerAt, r.repeat, now)
                    dao.upsert(r.copy(triggerAt = next))
                    schedule(ctx, r.id, next)
                }
            }
        }
    }
}

/** Keep a rolling window. Replace changed times without cancelling other alarms due now. */
internal object CalendarAlarms {
    private val lock = Mutex()
    private fun key(action: String, i: Int, at: Long) = "$action:$i:$at"

    private fun intent(ctx: Context, action: String, i: Int, at: Long, backup: Boolean) =
        ReminderScheduler.pendingIntent(ctx, action, if (backup) 2 else 1) {
            data = Uri.parse("tampo://calendar/$i/$at")
            putExtra("index", i)
            putExtra(ReminderScheduler.EXTRA_AT, at)
        }

    private fun update(ctx: Context, action: String, events: List<Pair<Int, Long>>) {
        val p = ctx.plans()
        val old = p.getStringSet(action, emptySet()).orEmpty()
        val next = mutableSetOf<String>()
        val jamat = action == JamatScheduler.ACTION_JAMAT
        val now = System.currentTimeMillis()
        for ((i, at) in events) {
            val id = key(action, i, at)
            if (at == p.getLong("sent.$action.$i", -1)) continue
            val fire = maxOf(at, now + 500)
            next.add(id)
            ReminderScheduler.setAlarm(ctx, fire, intent(ctx, action, i, at, false))
            if (jamat) ReminderScheduler.backup(ctx, fire, intent(ctx, action, i, at, true))
        }
        (old - next).forEach { id ->
            val i = id.substringBeforeLast(':').substringAfterLast(':').toIntOrNull() ?: return@forEach
            val at = id.substringAfterLast(':').toLongOrNull() ?: return@forEach
            ctx.alarms().cancel(intent(ctx, action, i, at, false))
            if (jamat) ctx.alarms().cancel(intent(ctx, action, i, at, true))
        }
        p.edit().putStringSet(action, next).apply()
    }

    suspend fun plan(ctx: Context, action: String) = withContext(Dispatchers.IO) {
        lock.withLock {
            val s = SettingsStore(ctx).flow.first()
            val from = System.currentTimeMillis() - AlarmPlan.GRACE
            if (action == JamatScheduler.ACTION_JAMAT) {
                Jamat.prayers.indices.filterNot(s::jamatOn).forEach { Snoozes.cancel(ctx, true, it.toLong()) }
                update(ctx, action, AlarmPlan.congregations(s, from).map { it.index to it.trigger })
            } else {
                val today = Instant.ofEpochMilli(from).atZone(PrayerService.zone(s)).toLocalDate()
                val events = if (!s.prayerNotify) emptyList() else (0L..2L).flatMap { shift ->
                    val day = PrayerService.day(s, today.plusDays(shift))
                    Jamat.prayers.map { it.ordinal to day.getValue(it).toInstant().toEpochMilli() }
                }.filter { it.second >= from }
                update(ctx, action, events)
            }
        }
    }

    suspend fun claim(ctx: Context, action: String, i: Int, at: Long): Boolean = lock.withLock {
        val p = ctx.plans()
        val sentKey = "sent.$action.$i"
        if (at <= 0 || at > System.currentTimeMillis() + 250 || p.getLong(sentKey, 0) == at ||
            key(action, i, at) !in p.getStringSet(action, emptySet()).orEmpty()) return@withLock false
        p.edit().putLong(sentKey, at).commit()
        true
    }
}

object PrayerScheduler {
    const val ACTION_PRAYER = "com.personal.assistant.action.PRAYER"
    const val EXTRA_INDEX = "index"
    suspend fun reschedule(ctx: Context) = CalendarAlarms.plan(ctx, ACTION_PRAYER)
}

object JamatScheduler {
    const val ACTION_JAMAT = "com.personal.assistant.action.JAMAT"
    const val EXTRA_INDEX = "index"
    const val EXTRA_SNOOZED = "snoozed"
    suspend fun reschedule(ctx: Context) = CalendarAlarms.plan(ctx, ACTION_JAMAT)
    fun snooze(ctx: Context, index: Int, minutes: Int) =
        Snoozes.arm(ctx, true, index.toLong(), System.currentTimeMillis() + minutes * 60_000L)
}

/**
 * Twice-a-day summary (morning and evening). Uses a relaxed, battery-friendly alarm: it may fire a few minutes late,
 * which is fine for a summary. Real alarms (jamat, reminders) keep their exact timing.
 */
object DigestScheduler {
    const val ACTION_DIGEST = "com.personal.assistant.action.DIGEST"
    private const val BASE = 7_000_000

    private fun pi(ctx: Context, slot: Int) = ReminderScheduler.pendingIntent(ctx, ACTION_DIGEST, BASE + slot) { putExtra("slot", slot) }

    suspend fun reschedule(ctx: Context) {
        val s = SettingsStore(ctx).flow.first()
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        for (slot in 0..1) am.cancel(pi(ctx, slot))
        if (!s.digestOn) return
        val zone = java.time.ZoneId.systemDefault()
        val now = java.time.ZonedDateTime.now(zone)
        listOf(s.digestMorning, s.digestEvening).forEachIndexed { slot, minutes ->
            var t = now.toLocalDate().atTime(minutes / 60, minutes % 60).atZone(zone)
            if (!t.isAfter(now)) t = t.plusDays(1)
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t.toInstant().toEpochMilli(), pi(ctx, slot))
        }
    }
}
