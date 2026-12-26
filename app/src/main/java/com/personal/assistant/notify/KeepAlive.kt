package com.personal.assistant.notify

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.personal.assistant.R
import com.personal.assistant.data.Keys
import com.personal.assistant.data.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Optional "keep alarms alive" mode. Some phones (Infinix, Tecno, Xiaomi ...) freeze apps that have been in the
 * background while the screen is locked, and only wake them when you unlock. An app with a visible foreground
 * notification is normally left alone. The service does no work at all, so it costs almost no battery.
 */
object KeepAlive {
    private const val FILE = "alarm_log"

    fun isOn(ctx: Context): Boolean =
        ctx.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean("keepalive", false)

    fun set(ctx: Context, on: Boolean) {
        val app = ctx.applicationContext
        app.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean("keepalive", on).apply()
        CoroutineScope(Dispatchers.IO).launch { runCatching { SettingsStore(app).set(Keys.KEEP_ALIVE, on) } }
        AlarmLog.add(app, if (on) "keep-alarms-alive mode turned on" else "keep-alarms-alive mode turned off")
        if (on) start(app) else runCatching { app.stopService(Intent(app, KeepAliveService::class.java)) }
    }

    fun start(ctx: Context) {
        if (!isOn(ctx)) return
        runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, KeepAliveService::class.java)) }
    }
}

class KeepAliveService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel("keepalive", "Alarms ready", NotificationManager.IMPORTANCE_LOW).apply {
                description = "A quiet notice that helps Tampo stay active"
                setShowBadge(false)
            }
        )
        val n: Notification = NotificationCompat.Builder(this, "keepalive")
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Tampo")
            .setContentText("Your alarms are ready")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(NotificationHelper.openAppIntent(this))
            .build()
        try {
            if (Build.VERSION.SDK_INT >= 34) startForeground(7_770_09, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            else startForeground(7_770_09, n)
        } catch (e: Exception) {
            AlarmLog.add(this, "keep-alive could not start: ${e.javaClass.simpleName}")
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }
}
