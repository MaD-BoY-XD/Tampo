package com.personal.assistant.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.personal.assistant.prayer.Jamat
import com.personal.assistant.prayer.Prayer
import com.personal.assistant.prayer.PrayerService
import kotlinx.coroutines.delay
import java.time.Instant

@Composable
fun PrayerScreen(vm: AssistantViewModel) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val s = settings ?: return
    val ctx = LocalContext.current
    val now by rememberNow(1000)

    val zone = PrayerService.zone(s)
    val date = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val times = remember(s.lat, s.lng, s.tzId, s.method, s.hanafi, s.prayerOffsets, date) { PrayerService.day(s, date) }
    val next = remember(s.lat, s.lng, s.tzId, s.method, s.hanafi, s.prayerOffsets, now / 60000) { PrayerService.next(s, now) }
    val nextJamat = remember(s.jamatMask, s.jamatMinutes, s.jummahMinutes, s.tzId, now / 60000) { Jamat.next(s, now) }
    val method = PrayerService.method(s)
    var exactOk by remember { mutableStateOf(vm.exactAlarmsOk()) }
    LaunchedEffect(now / 5000) { exactOk = vm.exactAlarmsOk() }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    val panel by vm.prayerPanel.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        ScreenHeader("Prayer & Jamat", "${s.cityName} · " + Fmt.prayerDate(now, s))
        ChipRow {
            listOf("Today", "Jamat", "Tools").forEachIndexed { i, label ->
                SelectChip(label, panel == i, { vm.prayerPanel.value = i })
            }
        }
        Spacer(Modifier.height(12.dp))
        androidx.compose.runtime.key(panel) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                if (panel == 0) {
                    GradientCard {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(if (next.second.toLocalDate() == date) "Next prayer" else "Next prayer · Tomorrow", color = Color.White.copy(alpha = 0.78f), fontSize = 13.sp)
                                Text(next.first.label, color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.8).sp, modifier = Modifier.padding(top = 2.dp))
                                Text(Fmt.prayerTime(next.second), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                                Text(Fmt.countdown(next.second.toInstant().toEpochMilli() - now), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Light, modifier = Modifier.padding(top = 4.dp))
                            }
                            // The mosque picture that used to sit on Home now lives here, in the Prayer section.
                            Skyline(Modifier.size(132.dp, 140.dp))
                        }
                        SoftProgress(prayerProgress(s, now, next.second.toInstant().toEpochMilli()), Modifier.padding(top = 14.dp))
                        Row(
                            Modifier.fillMaxWidth().padding(top = 14.dp).clickable { vm.openJamat() }.clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.14f)).padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                if (nextJamat == null) "No jamat alarm is on yet"
                                else "Next jamat · ${nextJamat.first.label} at ${Fmt.prayerTime(nextJamat.second)} (in ${Fmt.remaining(nextJamat.second.toInstant().toEpochMilli() - now)})",
                                color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))

                    AppCard {
                        Prayer.entries.forEachIndexed { i, p ->
                            val isNext = p == next.first && p != Prayer.SUNRISE && next.second.toLocalDate() == date
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                                    .let { if (isNext) it.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)) else it }
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    p.label + if (isNext) "  · next" else "",
                                    modifier = Modifier.weight(1f),
                                    color = if (isNext) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    fontWeight = if (isNext) FontWeight.Bold else FontWeight.Normal
                                )
                                Text(
                                    Fmt.prayerTime(times.getValue(p)),
                                    fontWeight = if (isNext) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isNext) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                            if (i < Prayer.entries.size - 1) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }

                    SectionTitle("Prayer tracker")
                    val todayEpoch = date.toEpochDay()
                    val doneToday = (0..4).count { s.prayed.contains("$todayEpoch:$it") }
                    val doneWeek = (0..6).sumOf { d -> (0..4).count { s.prayed.contains("${todayEpoch - d}:$it") } }
                    AppCard {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Jamat.prayers.forEachIndexed { i, p ->
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    RoundCheck(s.prayed.contains("$todayEpoch:$i"), { vm.togglePrayed(i, todayEpoch) }, size = 42.dp)
                                    Text(p.label, fontSize = 11.sp, color = Muted, modifier = Modifier.padding(top = 6.dp))
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Text("$doneToday of 5 prayed today  ·  $doneWeek of 35 this week", color = Muted, fontSize = 13.sp)
                    }

                    QazaSection(vm, s, now)
                } else if (panel == 1) {
                    Text(
                        "Tap a time to set your mosque’s jamat alarm. Use the switches to turn alarms on or off.",
                        color = Muted, fontSize = 13.sp
                    )
                    Spacer(Modifier.height(12.dp))

                    if (!exactOk && Build.VERSION.SDK_INT >= 31) {
                        AppCard {
                            Text("Allow exact alarms", fontWeight = FontWeight.SemiBold)
                            Text("Without this permission Android may delay jamat alarms by several minutes.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                            Spacer(Modifier.height(10.dp))
                            GradientButton("Open alarm settings", onClick = {
                                runCatching {
                                    ctx.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${ctx.packageName}")))
                                }
                            })
                        }
                        Spacer(Modifier.height(10.dp))
                    }

                    Jamat.prayers.forEachIndexed { i, p ->
                        val on = s.jamatOn(i)
                        AppCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(p.label, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                                    val prayerTime = times.getValue(p)
                                    Text("Prayer time ${Fmt.prayerTime(prayerTime)}", color = Muted, fontSize = 12.sp)
                                    val mosque = Jamat.minutesFor(s, i, date)
                                    if (on && mosque < prayerTime.hour * 60 + prayerTime.minute) {
                                        Text("Before prayer time", color = MaterialTheme.colorScheme.error, fontSize = 12.sp, lineHeight = 16.sp)
                                    }
                                    if (i == 1 && date.dayOfWeek == java.time.DayOfWeek.FRIDAY && s.jummahMinutes >= 0) {
                                        Text("Jummah · ${Jamat.fmt(s.jummahMinutes)}", color = MaterialTheme.colorScheme.primary, fontSize = 12.sp)
                                    }
                                }
                                Row(
                                    Modifier.clip(RoundedCornerShape(14.dp))
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = if (on) 0.18f else 0.08f))
                                        .clickable { pickTime(ctx, s.jamatMinutes[i]) { m ->
                                            if (!on && Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                            vm.updateJamat(i, m, true)
                                        } }
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(Jamat.fmt(s.jamatMinutes[i]), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                }
                                Spacer(Modifier.width(12.dp))
                                Switch(checked = on, onCheckedChange = { want ->
                                    if (want && Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    vm.updateJamat(i, null, want)
                                })
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                    }

                    AppCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Friday (Jummah)", fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                                Text(
                                    if (s.jummahMinutes < 0) "Uses the normal Dhuhr jamat time" else "Replaces Dhuhr jamat on Fridays",
                                    color = Muted, fontSize = 12.sp
                                )
                            }
                            Row(
                                Modifier.clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = if (s.jummahMinutes >= 0) 0.18f else 0.08f))
                                    .clickable { pickTime(ctx, if (s.jummahMinutes >= 0) s.jummahMinutes else 13 * 60 + 30) { m -> vm.setJummah(m) } }
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    if (s.jummahMinutes >= 0) Jamat.fmt(s.jummahMinutes) else "Set time",
                                    color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 16.sp
                                )
                            }
                        }
                        if (s.jummahMinutes >= 0) {
                            androidx.compose.material3.TextButton(onClick = { vm.setJummah(-1) }) { Text("Use normal Dhuhr time on Fridays") }
                        }
                    }
                    Spacer(Modifier.height(10.dp))

                    Text("Alert me", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp, bottom = 6.dp))
                    ChipRow {
                        listOf(0 to "At jamat time", 5 to "5 min before", 10 to "10 min before", 15 to "15 min before").forEach { (m, label) ->
                            SelectChip(label, s.jamatLeadMin == m, { vm.setJamatLead(m) })
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { vm.suggestJamat() }) { Text("Fill from prayer times") }
                        OutlinedButton(onClick = { vm.testAlarm() }) { Text("Test alarm") }
                    }
                    Text(
                        "Each alarm uses the sound, voice and vibration you chose in Settings → Alarms.",
                        color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp)
                    )

                    OutlinedButton(onClick = { vm.openSettings(SettingsPage.Alarms) }) { Text("Alarm health") }
                } else {
                    QiblaSection(s.lat, s.lng)
                    TimetableSection(vm, s, times)
                    HijriCalendarSection(s)
                    HijriAdjustRow(vm, s, now)
                    Spacer(Modifier.height(18.dp))
                    Text(
                        "Method: ${method.label}\nAsr: ${if (s.hanafi) "Hanafi (shadow = 2×)" else "Standard (shadow = 1×)"}\n" +
                            "Times are calculated on your phone with no internet. Compare with your local mosque timetable and change the method in Settings if needed.",
                        color = Muted, fontSize = 12.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = { vm.openSettings(SettingsPage.Prayer) }) { Text("Change location & method") }
                }
                Spacer(Modifier.height(32.dp))
            }
        }
    }
}

/** Lets anyone match the app to their own mosque timetable: nudge a time by minutes, or type the exact time. */
@Composable
private fun TimetableSection(vm: AssistantViewModel, s: com.personal.assistant.data.AppSettings, times: Map<Prayer, java.time.ZonedDateTime>) {
    val ctx = LocalContext.current
    SectionTitle("Correct your timetable")
    Text(
        "If your mosque's times are different from the calculated ones, fix them here. Alerts, widgets and the Home screen all use the corrected times.",
        color = Muted, fontSize = 12.sp
    )
    Spacer(Modifier.height(10.dp))
    AppCard {
        Prayer.entries.forEach { p ->
            val off = s.prayerOffsets.getOrElse(p.ordinal) { 0 }
            val t = times.getValue(p)
            val minutes = t.hour * 60 + t.minute
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(p.label, fontWeight = FontWeight.Medium)
                    if (off != 0) Text((if (off > 0) "+" else "") + "$off min", color = MaterialTheme.colorScheme.primary, fontSize = 12.sp)
                }
                OutlinedButton(onClick = { vm.setPrayerOffset(p.ordinal, off - 1) }, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp), modifier = Modifier.size(40.dp)) { Text("−") }
                Row(
                    Modifier.padding(horizontal = 8.dp).clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                        .clickable {
                            pickTime(ctx, minutes) { m ->
                                val diff = (((m - minutes + 720) % 1440) + 1440) % 1440 - 720
                                vm.setPrayerOffset(p.ordinal, off + diff)
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) { Text(Fmt.prayerTime(t), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold) }
                OutlinedButton(onClick = { vm.setPrayerOffset(p.ordinal, off + 1) }, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp), modifier = Modifier.size(40.dp)) { Text("+") }
            }
        }
        Text("Tap a time to type your mosque's exact time.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
        if (s.prayerOffsets.any { it != 0 }) {
            androidx.compose.material3.TextButton(onClick = { vm.resetPrayerOffsets() }) { Text("Reset to calculated times") }
        }
    }
}
