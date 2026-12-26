package com.personal.assistant.notify

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.personal.assistant.MainActivity
import com.personal.assistant.R
import com.personal.assistant.data.ReminderEntity

object NotificationHelper {
    /** Brand colour for notification accents (the small icon and action buttons take it). */
    private val BRAND = 0xFF1FA588.toInt()
    private var emblem: android.graphics.Bitmap? = null

    /** The round crescent emblem, drawn once and used as the large notification icon. */
    private fun brandIcon(): android.graphics.Bitmap = emblem ?: android.graphics.Bitmap.createBitmap(128, 128, android.graphics.Bitmap.Config.ARGB_8888).also { bmp ->
        val c = android.graphics.Canvas(bmp)
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        p.shader = android.graphics.LinearGradient(0f, 0f, 128f, 128f, 0xFF40C6A2.toInt(), 0xFF268C87.toInt(), android.graphics.Shader.TileMode.CLAMP)
        c.drawCircle(64f, 64f, 64f, p)
        p.shader = null
        p.color = android.graphics.Color.WHITE
        val moon = android.graphics.Path().apply { addCircle(62f, 66f, 34f, android.graphics.Path.Direction.CW) }
        val cut = android.graphics.Path().apply { addCircle(80f, 58f, 30f, android.graphics.Path.Direction.CW) }
        moon.op(cut, android.graphics.Path.Op.DIFFERENCE)
        c.drawPath(moon, p)
        c.drawCircle(90f, 42f, 5f, p)
        emblem = bmp
    }

    const val CH_REMINDERS = "reminders"
    const val CH_PRAYER = "prayer"
    const val CH_ALARM = "alarm_v2"
    const val CH_JAMAT = "jamat_v2"
    const val CH_DIGEST = "digest_v1"
    private const val PRAYER_NOTIF_BASE = 900_000

    fun ensureChannels(ctx: Context) {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CH_REMINDERS, "Reminders", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Your scheduled reminders"
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            }
        )
        // The alarm channel is silent on purpose: AlarmService plays the sound, voice and vibration itself.
        nm.createNotificationChannel(
            NotificationChannel(CH_ALARM, "Alarms (sound, voice, vibration)", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Shown while a reminder or jamat alarm is ringing"
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_DIGEST, "Daily summary", NotificationManager.IMPORTANCE_LOW).apply {
                description = "A short morning and evening note about your tasks and habits"
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_JAMAT, "Jamat alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Used when a jamat alarm cannot ring and a normal notification is shown instead"
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_PRAYER, "Prayer times", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Alerts when a prayer time begins"
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
        )
    }

    fun canNotify(ctx: Context): Boolean {
        val permitted = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        return permitted && NotificationManagerCompat.from(ctx).areNotificationsEnabled()
    }

    internal fun openAppIntent(ctx: Context): PendingIntent = PendingIntent.getActivity(
        ctx, 0,
        Intent(ctx, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    @SuppressLint("MissingPermission")
    fun showReminder(ctx: Context, r: ReminderEntity, missed: Boolean = false) {
        if (!canNotify(ctx)) return
        ensureChannels(ctx)
        val text = if (missed) "Missed: ${r.title.text}" else r.title.text
        // On the lock screen only a generic message is shown, so a stranger cannot read your reminder.
        val publicVersion = NotificationCompat.Builder(ctx, CH_REMINDERS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Tampo")
            .setContentText("You have a reminder")
            .build()
        val snooze = PendingIntent.getBroadcast(
            ctx, 3_000_000 + r.id.toInt(),
            Intent(ctx, ReminderReceiver::class.java).setAction(ReminderScheduler.ACTION_SNOOZE)
                .putExtra(ReminderScheduler.EXTRA_ID, r.id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(ctx, CH_REMINDERS)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(BRAND).setLargeIcon(brandIcon())
            .setContentTitle(if (missed) "Missed reminder" else "Reminder")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent(ctx))
            .addAction(0, "Snooze 10 min", snooze)
            .build()
        NotificationManagerCompat.from(ctx).notify(r.id.toInt(), n)
    }

    @SuppressLint("MissingPermission")
    fun showPrayer(ctx: Context, prayerName: String, index: Int, city: String) {
        if (!canNotify(ctx)) return
        ensureChannels(ctx)
        val n = NotificationCompat.Builder(ctx, CH_PRAYER)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(BRAND).setLargeIcon(brandIcon())
            .setContentTitle("Time for $prayerName")
            .setContentText("It is time to pray")
            .setSubText(city)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent(ctx))
            .build()
        NotificationManagerCompat.from(ctx).notify(PRAYER_NOTIF_BASE + index, n)
    }

    /** A normal (quiet-ish) notification, used for jamat when the ringing alarm is not possible, and as a record after an alarm times out. */
    @SuppressLint("MissingPermission")
    fun showSimple(ctx: Context, notifId: Int, title: String, text: String, channel: String = CH_JAMAT) {
        if (!canNotify(ctx)) return
        ensureChannels(ctx)
        val redacted = NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(R.drawable.ic_notification).setContentTitle("Tampo")
            .setContentText("You have an alert").build()
        val n = NotificationCompat.Builder(ctx, channel)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(redacted)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(BRAND).setLargeIcon(brandIcon())
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent(ctx))
            .build()
        NotificationManagerCompat.from(ctx).notify(notifId, n)
    }

    fun cancel(ctx: Context, id: Int) = NotificationManagerCompat.from(ctx).cancel(id)
}
