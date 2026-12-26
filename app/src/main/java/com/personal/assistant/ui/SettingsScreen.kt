package com.personal.assistant.ui

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.runtime.key
import androidx.compose.ui.graphics.vector.ImageVector
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.personal.assistant.data.AppSettings
import com.personal.assistant.data.Keys
import com.personal.assistant.prayer.City
import com.personal.assistant.prayer.Cities
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Storage
import com.personal.assistant.prayer.PrayerMethod
import java.time.LocalDate
import java.time.ZoneId

enum class SettingsPage(val title: String, val icon: ImageVector) {
    Appearance("Appearance", Icons.Default.Palette),
    Prayer("Prayer times", Icons.Default.Mosque),
    Alarms("Alarms", Icons.Default.Alarm),
    Widgets("Home-screen widgets", Icons.Default.Widgets),
    Privacy("Security", Icons.Default.Lock),
    Data("Your data", Icons.Default.Storage),
    More("Setup", Icons.Default.Tune)
}

@Composable
fun SettingsScreen(vm: AssistantViewModel) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val s = settings ?: return
    val ctx = LocalContext.current

    val page by vm.settingsPage.collectAsStateWithLifecycle()
    val check = rememberDeviceCheck()
    BackHandler(enabled = page != null) { vm.settingsPage.value = null }

    var showCity by remember { mutableStateOf(false) }
    var showCustom by remember { mutableStateOf(false) }
    var showMethod by remember { mutableStateOf(false) }
    var exportDialog by remember { mutableStateOf(false) }
    var importUri by remember { mutableStateOf<Uri?>(null) }
    var pendingExportPw by remember { mutableStateOf<String?>(null) }
    var showWipe by remember { mutableStateOf(false) }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val createLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val pw = pendingExportPw
        pendingExportPw = null
        if (uri != null && pw != null) {
            if (s.notesPrivate) check("Export backup") { vm.exportBackup(uri, pw) }
            else vm.exportBackup(uri, pw)
        }
    }
    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importUri = uri
    }

    key(page) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
            if (page == null) {
                ScreenHeader("Settings", "Privacy, look and prayer options")
                SettingsPage.entries.forEach { item ->
                    val summary = when (item) {
                        SettingsPage.Appearance -> s.design + "  ·  " + s.themeMode
                        SettingsPage.Prayer -> s.cityName
                        SettingsPage.Alarms -> "Alarm health"
                        SettingsPage.Widgets -> s.widgetStyle
                        SettingsPage.Privacy -> if (s.notesPrivate) "Private notes" else "App lock"
                        SettingsPage.Data -> "Export backup"
                        SettingsPage.More -> Langs.of(s.appLang).native + "  ·  Tampo 4.0"
                    }
                    Row(Modifier.fillMaxWidth().padding(bottom = 9.dp).glassSurface()
                        .clickable { vm.settingsPage.value = item }.padding(15.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(43.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center) {
                            Icon(item.icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                        }
                        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                            Text(item.title, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                            Text(summary, fontSize = 13.sp, color = Muted)
                        }
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Muted)
                    }
                }
            } else {
                TextButton(onClick = { vm.settingsPage.value = null }) { Text("All settings") }
            }
            if (page == SettingsPage.Appearance) {
                SettingsCard { AppearanceSection(vm, s) }
                SettingsCard { IconPickerSection(vm, s) }
            }
            if (page == SettingsPage.Widgets) SettingsCard { WidgetsSection(vm, s) }
            if (page == SettingsPage.Alarms) {
                AlarmHealthSection()
                SettingsCard { AlarmSection(vm, s) }
                SettingsCard { BatterySection(vm, s) }
            }

            if (page == SettingsPage.Privacy) SettingsCard {
                SectionTitle("Security", Icons.Default.Lock)
                ToggleRow("Private notes", "Require your phone lock to open Notes and export backups.", s.notesPrivate) { on ->
                    check(if (on) "Protect notes" else "Turn off private notes") {
                        vm.lockNotes()
                        vm.setSetting(Keys.NOTES_PRIVATE, on)
                    }
                }
                Text("Titles, notes and details are encrypted locally with a key in Android Keystore.", color = Muted, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                ToggleRow("App lock", "Ask for your phone PIN / pattern / fingerprint to open the app", s.lockEnabled) { on ->
                    val km = ctx.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
                    if (on && !km.isDeviceSecure) vm.toast("Set a screen lock (PIN, pattern or fingerprint) in Android Settings first")
                    else check("Change app lock") { vm.setLock(on) }
                }
                if (s.lockEnabled) {
                    Text("Lock after leaving the app for", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                    ChipRow {
                        listOf(10 to "10 sec", 30 to "30 sec", 60 to "1 min", 300 to "5 min").forEach { (sec, label) ->
                            SelectChip(label, s.lockTimeoutSec == sec, { vm.setSetting(Keys.LOCK_TIMEOUT, sec) })
                        }
                    }
                }
                ToggleRow("Hide app contents", "Blocks screenshots and hides the app in the recent-apps view", s.secureScreen) {
                    vm.setSetting(Keys.SECURE_SCREEN, it)
                }
            }

            if (page == SettingsPage.More) SettingsCard { LanguageSection(vm, s) }
            if (page == SettingsPage.More) SettingsCard {
                SectionTitle("Voice", Icons.Default.RecordVoiceOver)
                ToggleRow("Speak answers aloud", "The assistant reads its answers using your phone's voice", s.voiceReply) {
                    vm.setSetting(Keys.VOICE_REPLY, it)
                }
                Text(
                    "Note: turning speech into text is done by your phone's speech service (usually Google). " +
                        "It may use the internet unless an offline language pack is installed. Tampo itself never sends anything.",
                    color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp)
                )
            }

            if (page == SettingsPage.Prayer) SettingsCard {
                SectionTitle("Prayer times", Icons.Default.Schedule)
                SettingRow("Location", s.cityName) { showCity = true }
                SettingRow("Calculation method", PrayerMethod.entries.firstOrNull { it.name == s.method }?.label ?: "") { showMethod = true }
                Text("Asr calculation", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                ChipRow {
                    SelectChip("Hanafi", s.hanafi, { vm.setPrayerSetting(Keys.HANAFI, true) })
                    SelectChip("Standard (Shafi/Maliki/Hanbali)", !s.hanafi, { vm.setPrayerSetting(Keys.HANAFI, false) })
                }
                ToggleRow("Prayer time alerts", "Notify when each prayer time begins", s.prayerNotify) { on ->
                    if (on && Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    vm.setPrayerSetting(Keys.PRAYER_NOTIFY, on)
                }
            }

            if (page == SettingsPage.Data) SettingsCard {
                SectionTitle("Your data", Icons.Default.Storage)
                Text(
                    "Save tasks, habits, notes and reminders in a password-protected file. Import adds records to this phone. Prayer history and settings stay on the device. Keep your password safe.",
                    color = Muted, fontSize = 12.sp
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { exportDialog = true }) { Text("Export backup") }
                    OutlinedButton(onClick = { openLauncher.launch(arrayOf("*/*")) }) { Text("Import backup") }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { showWipe = true }) { Text("Delete all my data", color = MaterialTheme.colorScheme.error) }
            }

            if (page == SettingsPage.More) SettingsCard {
                SectionTitle("Setup")
                OutlinedButton(onClick = { vm.rerunSetup() }) { Text("Run the setup guide again") }
                ShareSection(vm)
            }

            Spacer(Modifier.height(32.dp))
        }
    }

    if (showCity) CityDialog(s.cityName, onPick = { c ->
        vm.setPlace(c.name, c.lat, c.lng, c.tz); showCity = false
    }, onCustom = { showCity = false; showCustom = true }, onDismiss = { showCity = false })
    if (showCustom) CustomPlaceDialog(onDismiss = { showCustom = false }) { name, lat, lng ->
        vm.setPlace(name, lat, lng, ZoneId.systemDefault().id); showCustom = false
    }
    if (showMethod) MethodDialog(s, onPick = { vm.setPrayerSetting(Keys.METHOD, it.name); showMethod = false }, onDismiss = { showMethod = false })

    if (exportDialog) PasswordDialog("Protect your backup", confirmField = true, onDismiss = { exportDialog = false }) { pw ->
        exportDialog = false
        pendingExportPw = pw
        createLauncher.launch("Tampo-${LocalDate.now()}.mabackup")
    }
    importUri?.let { uri ->
        PasswordDialog("Backup password", confirmField = false, onDismiss = { importUri = null }) { pw ->
            importUri = null
            vm.importBackup(uri, pw)
        }
    }
    if (showWipe) WipeDialog(onDismiss = { showWipe = false }) {
        showWipe = false
        if (s.notesPrivate) check("Delete all my data") { vm.clearAllData() } else vm.clearAllData()
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, fontWeight = FontWeight.Medium)
            Text(subtitle, color = Muted, fontSize = 12.sp)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun SettingRow(title: String, value: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 52.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Medium)
            Text(value, color = MaterialTheme.colorScheme.primary, fontSize = 13.sp)
        }
        Text("Change", color = Muted, fontSize = 13.sp)
    }
}

@Composable
private fun CityDialog(current: String, onPick: (City) -> Unit, onCustom: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose location") },
        text = {
            LazyColumn(Modifier.heightIn(max = 380.dp)) {
                items(Cities.all, key = { it.name }) { c ->
                    Row(Modifier.fillMaxWidth().clickable { onPick(c) }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(c.name, Modifier.weight(1f))
                        if (c.name == current) Icon(Icons.Default.Check, "Selected", tint = MaterialTheme.colorScheme.primary)
                    }
                }
                item { TextButton(onClick = onCustom) { Text("Custom coordinates…") } }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
private fun CustomPlaceDialog(onDismiss: () -> Unit, onSave: (String, Double, Double) -> Unit) {
    var name by remember { mutableStateOf("") }
    var lat by remember { mutableStateOf("") }
    var lng by remember { mutableStateOf("") }
    val la = lat.toDoubleOrNull()
    val lo = lng.toDoubleOrNull()
    val valid = la != null && lo != null && la in -66.0..66.0 && lo in -180.0..180.0
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Custom location") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
                OutlinedTextField(lat, { lat = it }, label = { Text("Latitude (e.g. 33.60)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(lng, { lng = it }, label = { Text("Longitude (e.g. 73.05)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                Text("Uses your phone's current time zone. Latitude must be between -66 and 66.", color = Muted, fontSize = 12.sp)
            }
        },
        confirmButton = { Button(enabled = valid, onClick = { onSave(name.ifBlank { "Custom" }, la!!, lo!!) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun MethodDialog(s: AppSettings, onPick: (PrayerMethod) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Calculation method") },
        text = {
            Column {
                PrayerMethod.entries.forEach { m ->
                    Row(Modifier.fillMaxWidth().clickable { onPick(m) }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = s.method == m.name, onClick = { onPick(m) })
                        Text(m.label)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
private fun PasswordDialog(title: String, confirmField: Boolean, onDismiss: () -> Unit, onSubmit: (String) -> Unit) {
    var pw by remember { mutableStateOf("") }
    var pw2 by remember { mutableStateOf("") }
    val tooShort = confirmField && pw.length < 8
    val mismatch = confirmField && pw != pw2
    AlertDialog(
        properties = androidx.compose.ui.window.DialogProperties(securePolicy = androidx.compose.ui.window.SecureFlagPolicy.SecureOn),
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(pw, { pw = it }, label = { Text("Password") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                if (confirmField) {
                    OutlinedTextField(pw2, { pw2 = it }, label = { Text("Repeat password") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                    Text("At least 8 characters. If you forget it, the backup cannot be recovered.", color = Muted, fontSize = 12.sp)
                }
            }
        },
        confirmButton = { Button(enabled = pw.isNotEmpty() && !tooShort && !mismatch, onClick = { onSubmit(pw) }) { Text("Continue") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun WipeDialog(onDismiss: () -> Unit, onConfirm: () -> Unit) {
    var typed by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete everything?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("This permanently deletes all tasks, habits, notes and reminders. Export a backup first if unsure.")
                OutlinedTextField(typed, { typed = it }, label = { Text("Type DELETE to confirm") }, singleLine = true)
            }
        },
        confirmButton = { Button(enabled = typed == "DELETE", onClick = onConfirm) { Text("Delete all") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
