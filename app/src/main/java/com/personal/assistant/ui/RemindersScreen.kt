package com.personal.assistant.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.personal.assistant.data.ReminderEntity
import com.personal.assistant.data.Secret
import com.personal.assistant.notify.NotificationHelper
import com.personal.assistant.notify.ReminderScheduler

@Composable
fun RemindersScreen(vm: AssistantViewModel) {
    val ctx = LocalContext.current
    val reminders by vm.reminders.collectAsStateWithLifecycle()
    val addReq by vm.addRequest.collectAsStateWithLifecycle()
    var showAdd by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<ReminderEntity?>(null) }
    var deleting by remember { mutableStateOf<ReminderEntity?>(null) }
    var notifOk by remember { mutableStateOf(NotificationHelper.canNotify(ctx)) }
    var exactOk by remember { mutableStateOf(ReminderScheduler.canScheduleExact(ctx)) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        notifOk = NotificationHelper.canNotify(ctx)
        exactOk = ReminderScheduler.canScheduleExact(ctx)
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        notifOk = NotificationHelper.canNotify(ctx)
    }
    LaunchedEffect(addReq) { if (addReq == "reminder") { showAdd = true; vm.consumeAdd() } }

    val sorted = remember(reminders) { reminders.sortedWith(compareBy({ !it.isEnabled }, { it.triggerAt })) }

    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        ScreenHeader("Reminders", "Alerts that survive restarts", action = { AddButton { showAdd = true } })

        if (!notifOk) {
            AppCard {
                Text("Notifications are off", fontWeight = FontWeight.SemiBold)
                Text("Reminders cannot alert you until notifications are allowed.", color = Muted, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                Button(onClick = {
                    if (Build.VERSION.SDK_INT >= 33) permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    else ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName))
                }) { Text("Allow notifications") }
            }
            Spacer(Modifier.height(10.dp))
        }
        if (!exactOk) {
            androidx.compose.material3.TextButton(onClick = { vm.openSettings(SettingsPage.Alarms) }) {
                Text("Allow exact alarms")
            }
        }
        if (sorted.isEmpty()) {
            EmptyState("No reminders", "Add one, or say “remind me to … in 10 minutes”.")
        } else {
            val t0 = Fmt.startOfTomorrow()
            val t1 = java.time.LocalDate.now().plusDays(2).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
            val groups = listOf(
                "Today" to sorted.filter { it.isEnabled && it.triggerAt < t0 },
                "Tomorrow" to sorted.filter { it.isEnabled && it.triggerAt >= t0 && it.triggerAt < t1 },
                "Later" to sorted.filter { it.isEnabled && it.triggerAt >= t1 },
                "Off or finished" to sorted.filter { !it.isEnabled }
            ).filter { it.second.isNotEmpty() }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 96.dp)) {
              groups.forEach { (label, list) ->
                item(key = "h_$label") {
                    GroupLabel(label)
                }
                items(list, key = { it.id }) { r ->
                    AppCard(onClick = { editing = r }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    Fmt.time(r.triggerAt), fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.6).sp,
                                    color = if (r.isEnabled) MaterialTheme.colorScheme.onSurface else Muted
                                )
                                Text(r.title.text, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 2.dp))
                                Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Pill(Fmt.date(r.triggerAt), if (r.isEnabled) MaterialTheme.colorScheme.primary else Muted)
                                    Pill(Fmt.repeatLabel(r.repeat), Muted)
                                    if (!r.isEnabled) Pill("Off", Muted)
                                }
                            }
                            Switch(checked = r.isEnabled, onCheckedChange = { vm.toggleReminder(r, it) })
                            IconButton(onClick = { deleting = r }) { Icon(Icons.Default.Delete, "Delete reminder", tint = Muted) }
                        }
                    }
                }
              }
            }
        }
    }

    val askPermissionIfNeeded = {
        if (Build.VERSION.SDK_INT >= 33 && !NotificationHelper.canNotify(ctx)) permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    if (showAdd) ReminderDialog(null, { showAdd = false }) { vm.saveReminder(it); showAdd = false; askPermissionIfNeeded() }
    editing?.let { r -> ReminderDialog(r, { editing = null }) { vm.saveReminder(it); editing = null } }
    deleting?.let { r ->
        ConfirmDialog("Delete reminder?", "“${r.title.text}” will be deleted.",
            onConfirm = { vm.deleteReminder(r); deleting = null }, onDismiss = { deleting = null })
    }
}

@Composable
private fun ReminderDialog(initial: ReminderEntity?, onDismiss: () -> Unit, onSave: (ReminderEntity) -> Unit) {
    val ctx = LocalContext.current
    var title by remember { mutableStateOf(initial?.title?.text ?: "") }
    var at by remember { mutableLongStateOf(initial?.triggerAt ?: (System.currentTimeMillis() + 60 * 60_000L)) }
    var repeat by remember { mutableIntStateOf(initial?.repeat ?: 0) }
    val inPast = repeat == 0 && at <= System.currentTimeMillis()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New reminder" else "Edit reminder") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("Remind me to…") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedButton(onClick = { pickDateTime(ctx, at) { at = it } }) { Text(Fmt.dateTime(at)) }
                if (inPast) Text("Pick a time in the future.", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                Text("Repeat", color = Muted, fontSize = 12.sp)
                ChipRow { listOf("Once", "Every day", "Every week").forEachIndexed { i, n -> SelectChip(n, repeat == i, { repeat = i }) } }
            }
        },
        confirmButton = {
            Button(enabled = title.isNotBlank() && !inPast, onClick = {
                var trigger = at
                if (repeat != 0 && trigger <= System.currentTimeMillis()) {
                    trigger = ReminderScheduler.nextOccurrence(trigger, repeat, System.currentTimeMillis())
                }
                val base = initial ?: ReminderEntity(title = Secret(""), triggerAt = trigger)
                onSave(base.copy(title = Secret(title.trim()), triggerAt = trigger, repeat = repeat, isEnabled = true))
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
