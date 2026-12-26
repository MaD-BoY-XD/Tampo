package com.personal.assistant.ui

import android.app.Activity
import android.provider.OpenableColumns
import androidx.activity.result.PickVisualMediaRequest
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableIntStateOf
import com.personal.assistant.widget.WidgetUpdater
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Share
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.assistant.data.AppSettings
import com.personal.assistant.data.Keys
import com.personal.assistant.notify.VibePatterns
import com.personal.assistant.prayer.Jamat

@Composable
fun SettingToggle(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, fontWeight = FontWeight.Medium)
            Text(subtitle, color = Muted, fontSize = 12.sp)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun AppearanceSection(vm: AssistantViewModel, s: AppSettings) {
    SectionTitle("Appearance", Icons.Default.Palette)
    LayoutChooser(vm, s)
    Text("Background", color = Muted, fontSize = 12.sp)
    Spacer(Modifier.height(6.dp))
    ChipRow {
        ThemeModes.forEach { m ->
            SelectChip(if (m == "Black") "Black (AMOLED)" else m, s.themeMode == m, { vm.setSetting(Keys.THEME, m) })
        }
    }
    Spacer(Modifier.height(14.dp))
    Text("Gradient theme", color = Muted, fontSize = 12.sp)
    Spacer(Modifier.height(8.dp))
    ChipRow {
        GradientThemes.forEach { g ->
            val selected = s.accent == g.name
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(64.dp).clip(RoundedCornerShape(20.dp)).background(g.bright)
                        .let { if (selected) it.border(BorderStroke(3.dp, MaterialTheme.colorScheme.onBackground), RoundedCornerShape(20.dp)) else it }
                        .clickable { vm.setSetting(Keys.ACCENT, g.name) },
                    contentAlignment = Alignment.Center
                ) {
                    if (selected) Icon(Icons.Default.Check, "${g.name} selected", tint = Color.Black)
                }
                Text(g.name, fontSize = 11.sp, color = if (selected) MaterialTheme.colorScheme.primary else Muted, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

@Composable
fun IconPickerSection(vm: AssistantViewModel, s: AppSettings) {
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) vm.setCustomLogo(uri) }
    SectionTitle("App icon", Icons.Default.Apps)
    Text("Pick the logo shown on your home screen. Some phones take a few seconds to refresh.", color = Muted, fontSize = 12.sp)
    Text("From photos: your picture becomes Tampo's logo inside the app and a shortcut on your home screen. Android does not allow a photo as the app-drawer icon.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
    Spacer(Modifier.height(10.dp))
    ChipRow {
        AppIcons.all.forEach { ic ->
            val selected = s.appIcon == ic.id
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { vm.setIcon(ic.id) }) {
                Box(
                    Modifier.size(72.dp).clip(RoundedCornerShape(22.dp))
                        .background(Brush.linearGradient(listOf(ic.c1, ic.c2)))
                        .border(BorderStroke(if (selected) 3.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant), RoundedCornerShape(22.dp)),
                    contentAlignment = Alignment.Center
                ) { Image(painterResource(ic.glyph), ic.label, Modifier.size(72.dp)) }
                Text(ic.label, fontSize = 11.sp, color = if (selected) MaterialTheme.colorScheme.primary else Muted, modifier = Modifier.padding(top = 4.dp))
            }
        }
        val customOn = s.appIcon.startsWith("Custom")
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable {
            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }) {
            Box(
                Modifier.size(72.dp).clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
                    .border(BorderStroke(if (customOn) 3.dp else 1.dp, if (customOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant), RoundedCornerShape(22.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (customOn) AppLogo(s.appIcon, 72.dp) else Icon(Icons.Default.AddPhotoAlternate, "From photos", tint = MaterialTheme.colorScheme.primary)
            }
            Text("From photos", fontSize = 11.sp, color = if (customOn) MaterialTheme.colorScheme.primary else Muted, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
fun AlarmSection(vm: AssistantViewModel, s: AppSettings) {
    val ctx = LocalContext.current
    var pickingJamat by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) {
            val uri: Uri? = if (Build.VERSION.SDK_INT >= 33) r.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            else @Suppress("DEPRECATION") r.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            vm.setSetting(if (pickingJamat) Keys.TONE_JAMAT else Keys.TONE_REMINDER, uri?.toString() ?: "")
        }
    }
    fun pickTone(jamat: Boolean) {
        pickingJamat = jamat
        val current = if (jamat) s.jamatTone else s.reminderTone
        picker.launch(Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
            putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, if (jamat) "Jamat sound" else "Reminder sound")
            if (current.isNotBlank()) putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(current))
        })
    }
    var azanSlot by remember { mutableIntStateOf(0) }
    val azanPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            runCatching { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            vm.setSetting(if (azanSlot == 0) Keys.AZAN else Keys.AZAN_FAJR, uri.toString())
        }
    }
    SectionTitle("Alarms", Icons.Default.Alarm)
    Text("How reminders and jamat alarms get your attention.", color = Muted, fontSize = 12.sp)
    SettingToggle("Alarm sound", "Plays your phone's alarm tone", s.alarmSound) { vm.setSetting(Keys.ALARM_SOUND, it) }
    SettingToggle("Voice", "Speaks the reminder aloud, for example “Asr jamat time”", s.alarmVoice) { vm.setSetting(Keys.ALARM_VOICE, it) }
    SettingToggle("Vibration", "Repeats a vibration pattern until you stop it", s.alarmVibrate) { vm.setSetting(Keys.ALARM_VIBRATE, it) }
    if (s.alarmVibrate) {
        Text("Vibration style (tap to feel it)", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp, bottom = 6.dp))
        ChipRow {
            VibePatterns.names.forEach { n ->
                SelectChip(n, s.vibePattern == n, { vm.setSetting(Keys.VIBE_PATTERN, n); VibePatterns.preview(ctx, n) })
            }
        }
    }
    Text("Ring for", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp))
    ChipRow {
        listOf(15 to "15 sec", 30 to "30 sec", 60 to "1 min", 120 to "2 min").forEach { (sec, label) ->
            SelectChip(label, s.alarmSeconds == sec, { vm.setSetting(Keys.ALARM_SECONDS, sec) })
        }
    }
    SectionTitle("Alarm sounds", Icons.Default.MusicNote)
    ToneRow("Reminder sound", s.reminderTone, onPick = { pickTone(false) })
    Spacer(Modifier.height(8.dp))
    ToneRow("Jamat sound", s.jamatTone, onPick = { pickTone(true) })
    Text("Choose any alarm tone on your phone. Each type can have its own sound.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
    Spacer(Modifier.height(12.dp))
    AzanRow("Azan sound", s.azanUri, onPick = { azanSlot = 0; azanPicker.launch(arrayOf("audio/*")) }, onClear = { vm.setSetting(Keys.AZAN, "") })
    Spacer(Modifier.height(8.dp))
    AzanRow("Fajr azan (optional)", s.azanFajrUri, onPick = { azanSlot = 1; azanPicker.launch(arrayOf("audio/*")) }, onClear = { vm.setSetting(Keys.AZAN_FAJR, "") })
    Text(
        "Download an Azan recording you like (MP3), then choose it here. At jamat time Tampo plays it instead of the normal alarm tone, until it ends or you swipe to dismiss.",
        color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)
    )

    Spacer(Modifier.height(14.dp))
    OutlinedButton(onClick = { vm.testAlarm() }) { Text("Test alarm now") }
    Text("If the phone does not vibrate: check Settings > Sound & vibration > Vibration, turn off Do Not Disturb and set battery to Unrestricted for Tampo.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
    Text("Opening the app or tapping Stop silences a ringing alarm.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
}

@Composable
fun ShareSection(vm: AssistantViewModel) {
    val ctx = LocalContext.current
    SectionTitle("Share Tampo", Icons.Default.Share)
    Text(
        "Send the app file to a friend. They open it and allow “Install unknown apps” when Android asks. " +
            "If WhatsApp refuses the file, use Nearby Share, Bluetooth, Telegram or Google Drive. Your own data is never included.",
        color = Muted, fontSize = 12.sp
    )
    Spacer(Modifier.height(10.dp))
    GradientButton("Share app with a friend", onClick = { if (!shareApp(ctx)) vm.toast("Could not prepare the app file") })
}

@Composable
private fun ToneRow(label: String, uri: String, onPick: () -> Unit) {
    val ctx = LocalContext.current
    val name = remember(uri) {
        if (uri.isBlank()) "Phone default alarm tone"
        else runCatching { RingtoneManager.getRingtone(ctx, Uri.parse(uri))?.getTitle(ctx) }.getOrNull() ?: "Custom sound"
    }
    AppCard(onClick = onPick) {
        Text(label, color = Muted, fontSize = 12.sp)
        Text(name, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
private fun PermissionRow(title: String, subtitle: String, granted: Boolean, onFix: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, fontWeight = FontWeight.Medium)
            Text(if (granted) "Allowed" else subtitle, color = if (granted) MaterialTheme.colorScheme.primary else Muted, fontSize = 12.sp)
        }
        if (!granted) GradientButton("Allow", onClick = onFix)
    }
}

@Composable
private fun AzanRow(label: String, uri: String, onPick: () -> Unit, onClear: () -> Unit) {
    val ctx = LocalContext.current
    val name = remember(uri) {
        if (uri.isBlank()) "Not set (normal alarm tone is used)"
        else runCatching {
            ctx.contentResolver.query(Uri.parse(uri), arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: "Your audio file"
    }
    AppCard(onClick = onPick) {
        Text(label, color = Muted, fontSize = 12.sp)
        Text(name, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 2.dp))
        if (uri.isNotBlank()) TextButton(onClick = onClear) { Text("Remove") }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LanguageSection(vm: AssistantViewModel, s: AppSettings) {
    SectionTitle("Language", Icons.Default.Language)
    Text("Changes the whole app and the voice assistant.", color = Muted, fontSize = 12.sp)
    Spacer(Modifier.height(8.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Langs.all.forEach { l -> SelectChip(l.native, s.appLang == l.code, { vm.setSetting(Keys.APP_LANG, l.code) }) }
    }
}

@Composable
fun BatterySection(vm: AssistantViewModel, s: AppSettings) {
    val ctx = LocalContext.current
    SectionTitle("Battery & notifications", Icons.Default.Notifications)
    Text(
        "Tampo does nothing in the background except ring the alarms you set. Keep other notifications to what you really need.",
        color = Muted, fontSize = 12.sp
    )
    Spacer(Modifier.height(10.dp))
    val alarmsOnly = !s.prayerNotify && !s.digestOn
    OutlinedButton(onClick = { vm.setAlarmsOnly() }) { Text(if (alarmsOnly) "Battery saver is on: alarms only" else "Battery saver: alarms only") }
    SettingToggle("Twice-a-day summary", "One short notification in the morning and one in the evening about your tasks and habits", s.digestOn) { vm.setDigest(it) }
    if (s.digestOn) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = { pickTime(ctx, s.digestMorning) { m -> vm.setDigestTime(true, m) } }) { Text("Morning " + Jamat.fmt(s.digestMorning)) }
            OutlinedButton(onClick = { pickTime(ctx, s.digestEvening) { m -> vm.setDigestTime(false, m) } }) { Text("Evening " + Jamat.fmt(s.digestEvening)) }
        }
    }
    Text("Alarms for jamat and reminders always work, whatever you choose here.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
}

@Composable
fun WidgetsSection(vm: AssistantViewModel, s: AppSettings) {
    val ctx = LocalContext.current
    SectionTitle("Home-screen widgets", Icons.Default.Widgets)
    Text("Add a widget to your phone's home screen. If your launcher does not offer the button, press and hold the home screen, choose Widgets and find Tampo.", color = Muted, fontSize = 12.sp)
    Spacer(Modifier.height(10.dp))
    Text("Widget look", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(bottom = 6.dp))
    ChipRow {
        listOf("Paper", "Transparent", "Glass", "Gradient", "Scene").forEach { v ->
            SelectChip(v, s.widgetStyle == v, { vm.setSetting(Keys.WIDGET_STYLE, v) })
        }
    }
    Text("Paper uses an ivory background. Transparent shows your wallpaper. Glass is a dim see-through card. Gradient uses your theme colours. Scene paints a sky that follows your prayers (sunrise, noon, sunset, night with stars and the moon) with a touch of the season.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
    if (s.widgetStyle in listOf("Transparent", "Glass")) {
        SettingToggle("Dark text (for light wallpapers)", "Use this if the white text is hard to read on your wallpaper", s.widgetDark) {
            vm.setSetting(Keys.WIDGET_DARK, it)
        }
    }
    Spacer(Modifier.height(8.dp))
    listOf(
        Triple("prayer", "Prayer times", "Next prayer with a live countdown"),
        Triple("square", "Prayer square", "Small card with the next prayer"),
        Triple("tower", "Prayer tower", "Tall card with the date and all prayers"),
        Triple("tick", "Prayer ticks", "Tick your five prayers each day"),
        Triple("tasbih", "Tasbih counter", "Tap to count from the home screen")
    ).forEach { (kind, title, text) ->
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 10.dp)) {
                Text(title, fontWeight = FontWeight.Medium)
                Text(text, color = Muted, fontSize = 12.sp)
            }
            GradientButton("Add", onClick = {
                if (!WidgetUpdater.requestPin(ctx, kind)) android.widget.Toast.makeText(ctx, "Press and hold your home screen, then choose Widgets → Tampo", android.widget.Toast.LENGTH_LONG).show()
            })
        }
    }
}
