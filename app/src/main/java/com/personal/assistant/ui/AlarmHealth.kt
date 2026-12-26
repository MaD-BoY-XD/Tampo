package com.personal.assistant.ui

import android.Manifest
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import android.media.AudioManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.assistant.notify.AlarmLog
import com.personal.assistant.notify.AlarmMaintenance
import com.personal.assistant.notify.NotificationHelper
import com.personal.assistant.notify.ReminderScheduler
import kotlinx.coroutines.delay

private class HealthItem(val title: String, val why: String, val ok: Boolean, val fix: () -> Unit)

private fun open(ctx: Context, intent: Intent) {
    runCatching { ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .onFailure {
            runCatching {
                ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
}

private fun healthItems(ctx: Context, notifFix: () -> Unit): List<HealthItem> {
    val pkg = Uri.parse("package:${ctx.packageName}")
    val list = mutableListOf<HealthItem>()
    list += HealthItem("Notifications", "Needed to show alarms", NotificationHelper.canNotify(ctx), notifFix)
    if (Build.VERSION.SDK_INT >= 31) {
        list += HealthItem("Alarms & reminders", "Lets alarms ring on the exact minute", ReminderScheduler.canScheduleExact(ctx)) {
            open(ctx, Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkg))
        }
    }
    val manager = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    val channel = manager.getNotificationChannel(NotificationHelper.CH_ALARM)
    list += HealthItem("Alarm notifications", "Allow the ringing alert",
        (channel?.importance ?: 0) > NotificationManager.IMPORTANCE_NONE) {
        open(ctx, Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
            .putExtra(Settings.EXTRA_CHANNEL_ID, NotificationHelper.CH_ALARM))
    }
    val audio = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    list += HealthItem("Alarm volume", "Alarm volume is muted", audio.getStreamVolume(AudioManager.STREAM_ALARM) > 0) {
        open(ctx, Intent(Settings.ACTION_SOUND_SETTINGS))
    }
    return list
}

private fun optionalItems(ctx: Context): List<HealthItem> {
    val list = mutableListOf<HealthItem>()
    val pkg = Uri.parse("package:${ctx.packageName}")
    val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
    list += HealthItem("Keep alarms alive", "Stops the phone from freezing Tampo", com.personal.assistant.notify.KeepAlive.isOn(ctx)) {
        com.personal.assistant.notify.KeepAlive.set(ctx, true)
    }
    list += HealthItem("Battery restrictions", "Helps if alarms come late when locked", pm.isIgnoringBatteryOptimizations(ctx.packageName)) {
        open(ctx, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    }
    list += HealthItem("Show over other apps", "Lets the alarm screen open over an app", Settings.canDrawOverlays(ctx)) {
        open(ctx, Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkg))
    }
    if (Build.VERSION.SDK_INT >= 34) {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        list += HealthItem("Full-screen alerts", "Wakes the screen when locked", nm.canUseFullScreenIntent()) {
            open(ctx, Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, pkg))
        }
    }
    return list
}

/** How many reliability steps are still missing (used by the Home banner). */
fun alarmHealthMissing(ctx: Context): Int = runCatching { healthItems(ctx) {}.count { !it.ok } }.getOrDefault(0)

/** One checklist row: a status circle, the name, a short reason only when something is missing, and a button. */
@Composable
private fun HealthRow(item: HealthItem, optional: Boolean, onSwitch: ((Boolean) -> Unit)?) {
    val primary = MaterialTheme.colorScheme.primary
    val warn = Color(0xFFD97706)
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(32.dp).clip(CircleShape).background((if (item.ok) primary else warn).copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(if (item.ok) Icons.Default.Check else Icons.Default.PriorityHigh, null,
                tint = if (item.ok) primary else warn, modifier = Modifier.size(18.dp))
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(item.title, fontWeight = FontWeight.Medium, fontSize = 15.sp)
            if (!item.ok || optional) Text(item.why, color = Muted, fontSize = 12.sp, lineHeight = 16.sp)
        }
        if (onSwitch != null) Switch(item.ok, onCheckedChange = onSwitch)
        else if (!item.ok) FilledTonalButton(
            onClick = item.fix, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp), modifier = Modifier.height(36.dp)
        ) { Text(if (optional) "Open" else "Fix") }
    }
}

/** Live checklist of what Tampo needs to ring on time. Used in Settings and in the first-run setup. */
@Composable
fun ColumnScope.AlarmHealthContent() {
    val ctx = LocalContext.current
    var bump by remember { mutableLongStateOf(0L) }
    val auto by rememberNow(5000)
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) { bump++ }
    val tick = auto + bump
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { bump++ }
    var asked by remember { mutableStateOf(false) }
    val notifFix = {
        if (Build.VERSION.SDK_INT >= 33 && !asked) {
            asked = true
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        else open(ctx, Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName))
    }
    val list = remember(tick, asked) { healthItems(ctx, notifFix) }
    val missing = list.count { !it.ok }
    val done = list.size - missing
    val primary = MaterialTheme.colorScheme.primary
    var more by remember { mutableStateOf(false) }

    // 1. one glance: how many are ready
    Row(verticalAlignment = Alignment.CenterVertically) {
        ProgressRing(if (list.isEmpty()) 1f else done.toFloat() / list.size, "$done/${list.size}", size = 60.dp)
        Column(Modifier.padding(start = 14.dp)) {
            Text(if (missing == 0) "All set" else "$missing to fix", fontWeight = FontWeight.Bold, fontSize = 19.sp,
                color = if (missing == 0) primary else MaterialTheme.colorScheme.onSurface)
            Text(if (missing == 0) "Alarms will ring on time." else "Tap Fix on each item.", color = Muted, fontSize = 13.sp)
        }
    }
    Spacer(Modifier.height(10.dp))

    // 2. the checklist: one short row each
    list.forEach { HealthRow(it, false, null) }

    // 3. what is planned next, and the two things you can do about it
    var next by remember { mutableStateOf<Pair<String, Long>?>(null) }
    LaunchedEffect(tick) {
        next = withContext(Dispatchers.IO) { runCatching { AlarmMaintenance.nextPlanned(ctx) }.getOrNull() }
    }
    Row(
        Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Default.Notifications, null, tint = primary, modifier = Modifier.size(20.dp))
        Column(Modifier.padding(start = 10.dp)) {
            Text("Next alarm", color = Muted, fontSize = 12.sp)
            Text(next?.let { it.first + " · " + Fmt.dateTime(it.second) } ?: "Nothing planned yet", fontWeight = FontWeight.Medium, fontSize = 14.sp)
        }
    }
    Spacer(Modifier.height(10.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(modifier = Modifier.weight(1f), onClick = {
            val ok = ReminderScheduler.testIn(ctx, 60)
            val message = when {
                !ok -> "Test could not be scheduled. Check the log."
                !ReminderScheduler.canScheduleExact(ctx) -> "Approximate test scheduled. Android may delay it."
                else -> "Test in 60 seconds. Lock your phone now."
            }
            android.widget.Toast.makeText(ctx, message, android.widget.Toast.LENGTH_LONG).show()
        }) { Text("Test in 60 s") }
        OutlinedButton(modifier = Modifier.weight(1f), onClick = {
            AlarmMaintenance.rescheduleAsync(ctx)
            android.widget.Toast.makeText(ctx, "Checking schedules…", android.widget.Toast.LENGTH_SHORT).show()
        }) { Text("Re-plan") }
    }

    // 4. everything else stays out of the way
    Row(
        Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(12.dp)).clickable { more = !more }.padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("More options", fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        Icon(if (more) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, null, tint = Muted)
    }
    if (more) {
        optionalItems(ctx).forEach { item ->
            if (item.title == "Keep alarms alive") HealthRow(item, true) {
                com.personal.assistant.notify.KeepAlive.set(ctx, it)
                bump++
            } else HealthRow(item, true, null)
        }
        Text("Tecno, Infinix and itel phones: also allow Auto-start for Tampo.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
        var showLog by remember { mutableStateOf(false) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { open(ctx, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))) }) { Text("App settings") }
            TextButton(onClick = { showLog = !showLog }) { Text(if (showLog) "Hide log" else "Alarm log") }
            if (showLog) TextButton(onClick = { shareText(ctx, "Tampo alarm log\n" + AlarmLog.all(ctx).joinToString("\n")) }) { Text("Share") }
            if (showLog) TextButton(onClick = { AlarmLog.clear(ctx) }) { Text("Clear") }
        }
        val lines = remember(tick) { AlarmLog.all(ctx).takeLast(8) }
        if (showLog && lines.isNotEmpty()) Text(lines.joinToString("\n"), fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = Muted)
    }
}

@Composable
fun AlarmHealthSection() {
    SectionTitle("Alarm health", Icons.Default.Notifications)
    AppCard { AlarmHealthContent() }
}
