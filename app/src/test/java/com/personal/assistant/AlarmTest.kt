package com.personal.assistant

import android.app.AlarmManager
import android.app.Application
import android.content.Context
import com.personal.assistant.data.*
import com.personal.assistant.notify.*
import com.personal.assistant.prayer.*
import com.personal.assistant.widget.WidgetUpdater
import java.time.*
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager

class AlarmPlanTest {
    @Test fun fridayLeadUsesActualJummahTime() {
        val s = AppSettings(jamatMask = 2, jummahMinutes = 14 * 60, jamatLeadMin = 15)
        val date = LocalDate.of(2026,1,16)
        val now = date.atTime(12,0).atZone(PrayerService.zone(s))
        val times = AlarmPlan.congregations(s, now.toInstant().toEpochMilli())
        assertEquals(3, times.size)
        assertEquals(now.plusMinutes(105).toInstant().toEpochMilli(), times[0].trigger)
        assertTrue(times[0].message(15, times[0].trigger).contains("Jummah"))
        assertEquals(now.plusDays(1).plusHours(1).toInstant().toEpochMilli(), times[1].trigger)
    }

    @Test fun midnightLeadNeverSchedulesInThePast() {
        val s = AppSettings(jamatMask = 1, jamatMinutes = listOf(5,60,120,180,240), jamatLeadMin = 15)
        val d = LocalDate.of(2026,1,15)
        val now = d.atTime(23,49).atZone(PrayerService.zone(s))
        val first = AlarmPlan.congregations(s, now.toInstant().toEpochMilli()).first()
        assertEquals(d.plusDays(1), first.date)
        assertEquals(now.plusMinutes(1).toInstant().toEpochMilli(), first.trigger)
        val after = AlarmPlan.congregations(s, now.plusMinutes(2).toInstant().toEpochMilli()).first()
        assertEquals(d.plusDays(2), after.date)
    }

    @Test fun disabledJamatHasNoRoutes() {
        assertTrue(AlarmPlan.congregations(AppSettings(), System.currentTimeMillis()).isEmpty())
    }

    @Test fun dailyAndWeeklyPreserveWallTimeAcrossDst() {
        val zone = ZoneId.of("Europe/London")
        for (d in listOf(LocalDate.of(2026,3,28), LocalDate.of(2026,10,24))) {
            val start = d.atTime(8,30).atZone(zone).toInstant().toEpochMilli()
            for (r in 1..2) {
                val next = AlarmPlan.repeatAfter(start, r, start, zone)
                val t = Instant.ofEpochMilli(next).atZone(zone)
                assertEquals(LocalTime.of(8,30), t.toLocalTime())
                assertEquals(d.plusDays(if (r == 1) 1 else 7), t.toLocalDate())
            }
        }
    }

    @Test fun repeatAcrossSpringGapKeepsOriginalHourWhenCatchingUp() {
        val zone = ZoneId.of("America/New_York")
        val start = LocalDate.of(2026,3,7).atTime(2,30).atZone(zone).toInstant().toEpochMilli()
        val result = AlarmPlan.repeatAfter(start, 1, start + 48 * 3600_000, zone)
        assertEquals(2, Instant.ofEpochMilli(result).atZone(zone).hour)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AlarmDeliveryTest {
    // Robolectric replaces its SQLite connection pool between test applications.
    @org.junit.Before fun isolateDatabase() {
        AppDatabase::class.java.getDeclaredField("INSTANCE").apply { isAccessible = true }.set(null, null)
    }

    private val app: Application get() = RuntimeEnvironment.getApplication()
    private val manager get() = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    private val alarms get() = shadowOf(manager).scheduledAlarms

    @Test fun ringingServiceIgnoresDuplicatesAndRespondsToStop() {
        val controller = org.robolectric.Robolectric.buildService(AlarmService::class.java).create()
        try {
            val service = controller.get()
            val start = AlarmService.startIntent(app, "Jamat", "Example alert", 555, -1, "jamat", 1)
            service.onStartCommand(start, 0, 1)
            val first = AlarmService.state.value
            assertNotNull(first)
            val duplicate = AlarmService.startIntent(app, "Jamat", "Late backup", 555, -1, "jamat", 1)
            service.onStartCommand(duplicate, 0, 2)
            assertSame(first, AlarmService.state.value)
            service.onStartCommand(android.content.Intent(app, AlarmService::class.java).setAction(AlarmService.ACTION_STOP), 0, 3)
            assertNull(AlarmService.state.value)
        } finally {
            controller.destroy()
        }
    }

    @Test fun exactClockAndRestrictedFallback() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        assertTrue(ReminderScheduler.testIn(app,60))
        assertNotNull(alarms.single().alarmClockInfo)
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        assertTrue(ReminderScheduler.testIn(app,60))
        assertTrue(alarms.single().isAllowWhileIdle)
        assertNull(alarms.single().alarmClockInfo)
    }

    @Test fun scheduleRestoreDisableAndSnooze() = runBlocking {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        val store = SettingsStore(app)
        store.set(Keys.JAMAT_MASK, 31)
        JamatScheduler.reschedule(app)
        assertEquals(30, alarms.size)
        assertEquals(15, alarms.count { it.alarmClockInfo != null })
        JamatScheduler.reschedule(app)
        assertEquals(30, alarms.size)
        store.set(Keys.JAMAT_MASK, 1)
        JamatScheduler.reschedule(app)
        assertEquals(6, alarms.size)
        val alarmTimes = alarms.map { it.triggerAtMs }.sorted()
        assertEquals(3000L, alarmTimes[1] - alarmTimes[0])
        JamatScheduler.snooze(app, 0, 5)
        assertEquals(7, alarms.size)
        assertNotNull(Snoozes.next(app, System.currentTimeMillis()))
        store.set(Keys.JAMAT_MASK, 0)
        JamatScheduler.reschedule(app)
        assertTrue(alarms.isEmpty())
        store.set(Keys.PRAYER_NOTIFY, true)
        PrayerScheduler.reschedule(app)
        assertTrue(alarms.size in 10..15)
        store.set(Keys.PRAYER_NOTIFY, false)
        PrayerScheduler.reschedule(app)
        assertTrue(alarms.isEmpty())
    }

    @Test fun duplicateJamatDeliveryIsIgnoredEvenAfterDismiss() = runBlocking {
        val at = System.currentTimeMillis() - 200
        val action = JamatScheduler.ACTION_JAMAT
        app.getSharedPreferences("tampo_plans",0).edit().putStringSet(action,setOf("$action:2:$at")).commit()
        assertFalse(CalendarAlarms.claim(app, action, 1, at))
        assertTrue(CalendarAlarms.claim(app, action, 2, at))
        assertFalse(CalendarAlarms.claim(app, action, 2, at))
    }

    @Test fun scheduledJamatIntentsReachRingingOnlyOnce() = runBlocking {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        val store = SettingsStore(app)
        val now = ZonedDateTime.now(PrayerService.zone(store.flow.first()))
        store.updateJamat(2, now.hour * 60 + now.minute, true)
        JamatScheduler.reschedule(app)
        val firstTwo = alarms.sortedBy { it.triggerAtMs }.take(2)
        assertEquals(2, firstTwo.size)
        val receiver = ReminderReceiver()
        for (alarm in firstTwo) {
            val intent = shadowOf(alarm.operation!!).savedIntent
            assertEquals(JamatScheduler.ACTION_JAMAT, intent.action)
            assertEquals(2, intent.getIntExtra(JamatScheduler.EXTRA_INDEX, -1))
            receiver.handle(app, intent)
        }
        val service = shadowOf(app).nextStartedService
        assertEquals(AlarmService.ACTION_START, service?.action)
        assertEquals(AlarmService::class.java.name, service?.component?.className)
        assertNull(shadowOf(app).nextStartedService)
    }

    @Test fun notificationOnlyReminderUsesFallbackAndRedactsIt() = runBlocking {
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val store = SettingsStore(app)
        for (key in listOf(Keys.ALARM_SOUND, Keys.ALARM_VIBRATE, Keys.ALARM_VOICE)) store.set(key, false)
        val once = ReminderEntity(42, SecretBox(""), System.currentTimeMillis() - 1000)
        assertTrue(ReminderScheduler.save(app, once))
        val event = shadowOf(alarms.minBy { it.triggerAtMs }.operation!!).savedIntent
        ReminderReceiver().handle(app, event)
        val nm = app.getSystemService(android.app.NotificationManager::class.java)
        val n = shadowOf(nm).getNotification(42)
        assertNotNull(n)
        assertEquals(NotificationHelper.CH_REMINDERS, n.channelId)
        assertEquals(android.app.Notification.VISIBILITY_PRIVATE, n.visibility)
        assertEquals("You have a reminder", n.publicVersion.extras.getString(android.app.Notification.EXTRA_TEXT))
        assertFalse(AppDatabase.get(app).reminderDao().get(42)!!.isEnabled)
        assertNull(shadowOf(app).nextStartedService)
    }

    @Test fun snoozeIsRestoredAndConsumedOnlyOnce() {
        val at = System.currentTimeMillis()+30_000
        Snoozes.arm(app,false,42,at)
        assertEquals(1, alarms.size)
        manager.cancel(alarms.single().operation!!)
        assertEquals(0, alarms.size)
        Snoozes.restore(app)
        assertEquals(1, alarms.size)
        assertFalse(Snoozes.take(app, false, 42, at - 1))
        assertTrue(Snoozes.take(app, false, 42, at))
        assertFalse(Snoozes.take(app, false, 42, at))
    }

    @Test fun rapidWidgetAndJamatTapsAreAtomic() = runBlocking {
        val store = SettingsStore(app)
        coroutineScope {
            repeat(20) { launch(Dispatchers.IO) { WidgetUpdater.tasbihTap(app) } }
            repeat(5) { i -> launch(Dispatchers.IO) { WidgetUpdater.togglePrayer(app, i) } }
            repeat(5) { i -> launch(Dispatchers.IO) { store.updateJamat(i, 555 + i, true) } }
        }
        val s = store.flow.first()
        assertEquals(20,s.tasbihCount)
        assertEquals(5,s.prayed.size)
        assertEquals(31,s.jamatMask)
        assertEquals(listOf(555,556,557,558,559),s.jamatMinutes)
    }

    @Test fun reminderDeliveryRaceAndBackup() = runBlocking {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        val db = AppDatabase.get(app)
        val dao = db.reminderDao()
        val at = System.currentTimeMillis()-1_000
        val once = ReminderEntity(1,SecretBox(""),at)
        ReminderScheduler.save(app,once)
        ReminderScheduler.rescheduleAll(app)
        assertTrue(dao.get(1)!!.isEnabled)
        assertEquals(2,alarms.size)
        val count = AtomicInteger()
        suspend fun deliver() {
            ReminderScheduler.consume(app,1,at,false) { count.incrementAndGet() }
        }
        coroutineScope { repeat(2) { launch(Dispatchers.IO) { deliver() } } }
        assertEquals(1,count.get())
        assertFalse(dao.get(1)!!.isEnabled)
        ReminderScheduler.save(app,once.copy(repeat=1))
        deliver()
        deliver()
        assertEquals(2,count.get())
        val future = dao.get(1)!!
        assertTrue(future.triggerAt > System.currentTimeMillis())
        ReminderScheduler.consume(app,1,future.triggerAt,false) { fail("future event") }
        ReminderScheduler.save(app,future.copy(isEnabled=false))
        assertTrue(alarms.isEmpty())
        ReminderScheduler.delete(app, future)
        assertNull(dao.get(1))
        val file = withContext(Dispatchers.Default) { BackupManager.export(db, "Test password".toCharArray()) }
        assertTrue(file.size > 32)
        val bad = runCatching { BackupManager.importData(db,file,"Another password".toCharArray()) }.exceptionOrNull()
        assertTrue(bad is BackupManager.BadPasswordException)
        assertEquals(0, BackupManager.importData(db,file,"Test password".toCharArray()).count)
    }
}
