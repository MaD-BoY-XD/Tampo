package com.personal.assistant.ui

import android.Manifest
import androidx.compose.ui.graphics.Brush
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.personal.assistant.data.AppSettings
import com.personal.assistant.data.Keys
import com.personal.assistant.prayer.Cities
import com.personal.assistant.prayer.Jamat
import com.personal.assistant.prayer.Prayer
import com.personal.assistant.prayer.PrayerMethod
import com.personal.assistant.prayer.PrayerService
import kotlinx.coroutines.delay
import java.time.LocalDate

private const val LAST_STEP = 5

/** First-run setup: welcome, prayer location, jamat times, permissions and background running, look, done. */
@Composable
fun OnboardingScreen(vm: AssistantViewModel, s: AppSettings, onFinish: () -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(0) }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 22.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(LAST_STEP + 1) { i ->
                    Box(
                        Modifier.size(width = if (i == step) 26.dp else 8.dp, height = 8.dp).clip(CircleShape)
                            .background(if (i <= step) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                    )
                }
            }
            if (step < LAST_STEP) TextButton(onClick = onFinish) { Text("Skip setup", color = Muted) }
        }

        val scroll = rememberScrollState()
        androidx.compose.runtime.LaunchedEffect(step) { scroll.scrollTo(0) }
        Column(Modifier.weight(1f).verticalScroll(scroll).padding(top = 12.dp)) {
            when (step) {
                0 -> WelcomeStep()
                1 -> PlaceStep(vm, s)
                2 -> JamatStep(vm, s)
                3 -> PermissionStep(vm)
                4 -> LookStep(vm, s)
                else -> DoneStep(s)
            }
            Spacer(Modifier.height(24.dp))
        }

        Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            if (step > 0) OutlinedButton(onClick = { step-- }) { Text("Back") }
            Spacer(Modifier.weight(1f))
            GradientButton(
                if (step == LAST_STEP) "Start using Tampo" else "Next",
                onClick = { if (step == LAST_STEP) onFinish() else step++ }
            )
        }
    }
}

@Composable
private fun StepTitle(title: String, subtitle: String) {
    Text(title, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.8).sp)
    Box(Modifier.padding(top = 8.dp).size(width = 38.dp, height = 4.dp).clip(CircleShape).background(ThemeGradient.bright))
    Text(subtitle, color = Muted, modifier = Modifier.padding(top = 10.dp, bottom = 16.dp))
}

@Composable
private fun FeatureRow(icon: ImageVector, title: String, text: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(46.dp).clip(RoundedCornerShape(15.dp)).background(ThemeGradient.hero), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Color.White)
        }
        Column(Modifier.padding(start = 14.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(text, color = Muted, fontSize = 13.sp)
        }
    }
}

@Composable
private fun WelcomeStep() {
    Box(Modifier.fillMaxWidth().height(162.dp).clip(RoundedCornerShape(24.dp))
        .background(Brush.linearGradient(listOf(Color(0xff073832),Color(0xff107369))))) {
        Skyline(Modifier.align(Alignment.BottomEnd).size(158.dp, 162.dp))
        Column(Modifier.align(Alignment.CenterStart).padding(18.dp)) {
            Text("Tampo", fontSize = 32.sp, fontWeight = FontWeight.Bold, fontFamily = design.heading, color = Color.White)
            Text("By UmerAsif", color = Color(0xffffdf9b), fontSize = 13.sp)
        }
    }
    Spacer(Modifier.height(22.dp))
    Text("Welcome to Tampo", fontSize = 27.sp, fontFamily = design.heading, fontWeight = FontWeight.Bold, letterSpacing = (-.6).sp)
    Spacer(Modifier.height(10.dp))
    FeatureRow(Icons.Default.TaskAlt, "One tick-list for your day", "Prayers, habits and tasks together, with a live count")
    FeatureRow(Icons.Default.Schedule, "Prayer times and jamat alarms", "Works offline, with your own mosque jamat times")
    FeatureRow(Icons.Default.Alarm, "Alarms", "Sound, voice and a full-screen swipe to dismiss")
    FeatureRow(Icons.Default.Mic, "Voice assistant", "Add tasks and set alarms by speaking, in English or Urdu")
    Text("About two minutes. Change anything later.", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 14.dp))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlaceStep(vm: AssistantViewModel, s: AppSettings) {
    StepTitle("Prayer times", "Choose your city and method.")
    Text("City", fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(8.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Cities.all.forEach { c -> SelectChip(c.name, s.cityName == c.name, { vm.setPlace(c.name, c.lat, c.lng, c.tz) }) }
    }
    Spacer(Modifier.height(16.dp))
    Text("Method", fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(8.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PrayerMethod.entries.forEach { m -> SelectChip(m.label, s.method == m.name, { vm.setPrayerSetting(Keys.METHOD, m.name) }) }
    }
    Spacer(Modifier.height(16.dp))
    Text("Asr", fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SelectChip("Hanafi", s.hanafi, { vm.setPrayerSetting(Keys.HANAFI, true) })
        SelectChip("Standard", !s.hanafi, { vm.setPrayerSetting(Keys.HANAFI, false) })
    }
    Spacer(Modifier.height(16.dp))
    val times = remember(s.lat, s.lng, s.tzId, s.method, s.hanafi) { PrayerService.day(s, LocalDate.now(PrayerService.zone(s))) }
    AppCard {
        Text("Today in ${s.cityName}", color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(6.dp))
        Prayer.entries.forEach { p ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Text(p.label, modifier = Modifier.weight(1f))
                Text(Fmt.prayerTime(times.getValue(p)), fontWeight = FontWeight.SemiBold)
            }
        }
        Text("Not matching your mosque? Try another method.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun JamatStep(vm: AssistantViewModel, s: AppSettings) {
    val ctx = LocalContext.current
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    StepTitle("Jamat alarms", "Set your mosque's jamat times. You can skip this.")
    Jamat.prayers.forEachIndexed { i, p ->
        val on = s.jamatOn(i)
        AppCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(p.label, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, modifier = Modifier.weight(1f))
                Row(
                    Modifier.clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = if (on) 0.18f else 0.08f))
                        .clickable { pickTime(ctx, s.jamatMinutes[i]) { m -> vm.updateJamat(i, m, true) } }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) { Text(Jamat.fmt(s.jamatMinutes[i]), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 16.sp) }
                Spacer(Modifier.width(12.dp))
                Switch(checked = on, onCheckedChange = { want ->
                    if (want && Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    vm.updateJamat(i, null, want)
                })
            }
        }
        Spacer(Modifier.height(10.dp))
    }
    OutlinedButton(onClick = { vm.suggestJamat() }) { Text("Fill from prayer times") }
    Text("Suggested: prayer time + 15 minutes.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun PermissionStep(vm: AssistantViewModel) {
    val ctx = LocalContext.current
    var bump by remember { mutableLongStateOf(0L) }
    val auto by rememberNow(1500)
    val tick = auto + bump
    val micOk = remember(tick) { ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { bump++ }

    StepTitle("Alarms", "Fix each item so alarms ring on time.")
    AppCard { AlarmHealthContent() }
    Spacer(Modifier.height(12.dp))
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 10.dp)) {
                Text("Microphone", fontWeight = FontWeight.Medium)
                Text(if (micOk) "Ready" else "Only for voice commands", fontSize = 12.sp, color = if (micOk) MaterialTheme.colorScheme.primary else Muted)
            }
            if (!micOk) GradientButton("Allow", onClick = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) })
        }
    }
}

@Composable
private fun LookStep(vm: AssistantViewModel, s: AppSettings) {
    StepTitle("Make it yours", "Pick a background, a gradient and an app icon.")
    AppearanceSection(vm, s)
    IconPickerSection(vm, s)
}

@Composable
private fun DoneStep(s: AppSettings) {
    Spacer(Modifier.height(16.dp))
    GradientCard {
        Text("You're all set", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
        Text(
            "Prayer city: ${s.cityName}\nJamat alarms on: ${(0..4).count { s.jamatOn(it) }} of 5\nTheme: ${s.accent}",
            color = Color.White.copy(alpha = 0.9f), modifier = Modifier.padding(top = 10.dp)
        )
    }
    Spacer(Modifier.height(16.dp))
    FeatureRow(Icons.Default.TaskAlt, "Your day on Home", "Prayers, habits and tasks in one list")
    FeatureRow(Icons.Default.Mic, "Talk to Tampo", "Tap the microphone and speak")
    FeatureRow(Icons.Default.Alarm, "Alarm health", "Settings shows anything blocking alarms")
    Text("You can run this setup again from Settings.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
}
