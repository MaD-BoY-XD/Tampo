package com.personal.assistant.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.personal.assistant.data.*
import com.personal.assistant.prayer.*
import java.time.*
import java.time.format.DateTimeFormatter
import kotlin.math.*

private data class DayPlan(
    val settings: AppSettings,
    val now: Long,
    val date: LocalDate,
    val next: Pair<Prayer, ZonedDateTime>,
    val jamat: Pair<Prayer, ZonedDateTime>?,
    val times: Map<Prayer, ZonedDateTime>,
    val tasks: List<TaskEntity>,
    val habits: List<HabitEntity>,
    val logs: Map<Long, Set<Long>>,
    val reminders: List<ReminderEntity>,
    val today: Long
) {
    val nextMs = next.second.toInstant().toEpochMilli()
    val checked = habits.count { today in logs[it.id].orEmpty() }
    val prayers = Jamat.prayers.indices.count { "${date.toEpochDay()}:$it" in settings.prayed }
    val nextJamat = jamat?.let { Strings.tr(settings.appLang, it.first.label) + "  " + Fmt.prayerTime(it.second) }
    val nextName = Strings.tr(settings.appLang, next.first.label)
    val nextLabel = if (next.second.toLocalDate() == date) "Next prayer" else "Next prayer · Tomorrow"
}

@Composable
fun HomeScreen(vm: AssistantViewModel, settings: AppSettings) {
    val tasks by vm.tasks.collectAsStateWithLifecycle()
    val habits by vm.habits.collectAsStateWithLifecycle()
    val logs by vm.habitLogs.collectAsStateWithLifecycle()
    val reminders by vm.reminders.collectAsStateWithLifecycle()
    val now by rememberNow(10_000)
    val ctx = LocalContext.current
    val missing = remember(now) { alarmHealthMissing(ctx) }
    val p = remember(now, settings, tasks, habits, logs, reminders) {
        val date = Instant.ofEpochMilli(now).atZone(PrayerService.zone(settings)).toLocalDate()
        val today = vm.todayEpochDay()
        DayPlan(settings, now, date, PrayerService.next(settings, now), Jamat.next(settings, now),
            PrayerService.day(settings, date),
            tasks.filterNot { it.isDone }.sortedWith(compareBy({ it.dueAt ?: Long.MAX_VALUE }, { -it.priority })),
            habits.filter { it.isScheduled(today) }, logs,
            reminders.filter { it.isEnabled && it.triggerAt > now }.sortedBy { it.triggerAt }, today)
    }
    val week = remember(settings, tasks, habits, logs, p.today, p.date, now / 60000) {
        weekStats(settings, habits, logs, tasks, now, p.today, p.date.toEpochDay())
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        TodayTitle(p, vm)
        Spacer(Modifier.height(16.dp))
        when (design) {
            Design.Mihrab -> PrayerCard(p, vm)
            Design.Agenda -> Agenda(p, vm)
            Design.Orbit -> {
                Orbit(p, vm)
                PrayerStrip(p, vm)
            }
            Design.Mosaic -> Mosaic(p, vm)
        }
        if (missing > 0 && (settings.jamatMask != 0 || settings.prayerNotify || p.reminders.isNotEmpty())) {
            Row(Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(14.dp))
                .background(if (isDarkTheme) Color(0xff453318) else Color(0xffffeed2))
                .clickable { vm.openSettings(SettingsPage.Alarms) }.heightIn(min = 48.dp)
                .padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Alarm, null, Modifier.size(20.dp))
                Text("Alarm health · " + if (missing == 1) "1 check" else "$missing checks", Modifier.weight(1f).padding(horizontal = 10.dp), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(20.dp))
            }
        }
        WorkList(p, vm)
        if (design != Design.Mosaic) {
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SmallLink(Screen.Habits, "${p.checked} / ${p.habits.size}", vm)
                SmallLink(Screen.Tasbih, settings.tasbihCount.toString(), vm)
            }
        }
        if (design != Design.Agenda && design != Design.Mosaic) {
            Spacer(Modifier.height(12.dp))
            val alarm = p.reminders.firstOrNull()
            Row(Modifier.fillMaxWidth().glassSurface().clickable { vm.go(Screen.Reminders) }
                .padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Alarm, null, tint = MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text("Next reminder", color = Muted, fontSize = 12.sp, lineHeight = 17.sp)
                    Text(alarm?.title?.text ?: "Nothing scheduled", fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (alarm != null) Text(Fmt.dateTime(alarm.triggerAt), color = Muted, fontSize = 13.sp)
                }
                IconButton(onClick = { vm.requestAdd("reminder", Screen.Reminders) }) {
                    Icon(Icons.Default.Add, "Add reminder", tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
        SectionTitle("Quick add")
        ChipRow {
            SelectChip("+ Task", false, { vm.requestAdd("task", Screen.Tasks) })
            SelectChip("+ Habit", false, { vm.requestAdd("habit", Screen.Habits) })
            SelectChip("+ Note", false, { vm.requestAdd("note", Screen.Notes) })
            SelectChip("+ Reminder", false, { vm.requestAdd("reminder", Screen.Reminders) })
        }
        Spacer(Modifier.height(16.dp))
        WeeklyReportCard(week, settings.appLang)
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun TodayTitle(p: DayPlan, vm: AssistantViewModel) {
    val s = p.settings
    val locale = Langs.locale(s.appLang)
    val pattern = if (design == Design.Agenda) "EEEE, d MMM" else "EEE, d MMMM"
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(p.date.format(DateTimeFormatter.ofPattern(pattern, locale)), fontSize = 25.sp, lineHeight = 31.sp,
                fontFamily = design.heading, fontWeight = FontWeight.Bold, letterSpacing = (-.6).sp)
            Text(Fmt.hijriDate(p.date, s.hijriAdjust, s.appLang), color = Muted, fontSize = 13.sp, lineHeight = 20.sp)
        }
        Row(Modifier.widthIn(max = 136.dp).clip(CircleShape).clickable { vm.openSettings(SettingsPage.Prayer) }
            .padding(horizontal = 6.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Place, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
            Text(s.cityName, Modifier.padding(start = 5.dp), color = MaterialTheme.colorScheme.primary,
                fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun PrayerCard(p: DayPlan, vm: AssistantViewModel) {
    val g = ThemeGradient
    val colors = if (g.name == "Jade") listOf(Color(0xff063a35), Color(0xff0e5b50), Color(0xff12766b))
        else listOf(lerp(g.deep1, Color.Black, .32f), g.deep1, g.deep2)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val gold = Color(0xffffdf9b)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(25.dp)).background(Brush.linearGradient(colors))) {
        Row(Modifier.fillMaxWidth().clickable { vm.go(Screen.Prayer) }
            .padding(start = 20.dp, end = 16.dp, top = 18.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(p.nextLabel, color = gold, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold)
                Text(p.nextName, fontFamily = if (rtl) FontFamily.SansSerif else FontFamily.Serif,
                    fontSize = if (rtl) 30.sp else 34.sp, lineHeight = 42.sp, color = Color.White,
                    maxLines = 1, softWrap = false, letterSpacing = if (rtl) 0.sp else (-.7).sp, fontWeight = FontWeight.Bold)
                Text(Fmt.prayerTime(p.next.second), fontSize = 22.sp, color = Color.White, lineHeight = 29.sp, fontWeight = FontWeight.Medium)
            }
            Row(Modifier.clip(CircleShape).background(Color.White.copy(.14f)).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Schedule, null, tint = Color.White, modifier = Modifier.size(16.dp))
                Countdown(p.nextMs, Modifier.padding(start = 6.dp), 15, Color.White)
            }
        }
        // The five prayers of the day, tap one to mark it prayed.
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Jamat.prayers.forEachIndexed { i, prayer ->
                val day = p.date.toEpochDay()
                val done = "$day:$i" in p.settings.prayed
                val next = p.next.first == prayer && p.next.second.toLocalDate() == p.date
                val tint = if (next || done) Color.White else Color.White.copy(.64f)
                Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                    .background(if (next) Color.White.copy(.16f) else Color.Transparent)
                    .toggleable(done, role = Role.Checkbox) { vm.togglePrayed(i, day) }.padding(vertical = 9.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    val icon = when (prayer) {
                        Prayer.FAJR -> Icons.Default.WbTwilight
                        Prayer.DHUHR -> Icons.Default.LightMode
                        Prayer.ASR -> Icons.Default.WbSunny
                        Prayer.MAGHRIB -> Icons.Default.NightsStay
                        else -> Icons.Default.DarkMode
                    }
                    Icon(if (done) Icons.Default.CheckCircle else icon, null, modifier = Modifier.size(20.dp), tint = if (done) gold else tint)
                    Text(prayer.label, fontWeight = if (next) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 12.sp, color = tint, lineHeight = 18.sp, modifier = Modifier.padding(top = 4.dp))
                    Text(Fmt.prayerTime(p.times.getValue(prayer)), fontSize = 11.sp, color = tint,
                        fontWeight = FontWeight.SemiBold, lineHeight = 16.sp, maxLines = 1)
                }
            }
        }
        HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), color = Color.White.copy(.14f))
        Row(Modifier.fillMaxWidth().clickable { vm.openJamat() }.heightIn(min = 46.dp)
            .padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Mosque, null, tint = gold, modifier = Modifier.size(18.dp))
            Text(if (p.nextJamat == null) "Jamat alarms" else "Next jamat", color = Color.White.copy(.72f),
                fontSize = 13.sp, modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
            Text(p.nextJamat ?: "Set up", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = Color.White)
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(18.dp), tint = Color.White)
        }
    }
}

@Composable
private fun Countdown(at: Long, modifier: Modifier, size: Int, color: Color) {
    val now by rememberNow(1000)
    Text(Fmt.countdown(at - now), modifier, fontSize = size.sp, color = color, fontWeight = FontWeight.Medium,
        fontFamily = FontFamily.Monospace, lineHeight = (size + 5).sp)
}

@Composable
private fun PrayerStrip(p: DayPlan, vm: AssistantViewModel) {
    val c = MaterialTheme.colorScheme
    Spacer(Modifier.height(12.dp))
    Column(Modifier.fillMaxWidth().glassSurface().padding(horizontal = 10.dp, vertical = 6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Jamat.prayers.forEachIndexed { i, prayer ->
                val day = p.date.toEpochDay()
                val done = "$day:$i" in p.settings.prayed
                val next = p.next.first == prayer && p.next.second.toLocalDate() == p.date
                val tint = if (next || done) c.primary else Muted
                Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                    .background(if (next) c.primaryContainer.copy(alpha = .12f) else Color.Transparent)
                    .toggleable(done, role = Role.Checkbox) { vm.togglePrayed(i, day) }.padding(vertical = 9.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    val icon = when (prayer) {
                        Prayer.FAJR -> Icons.Default.WbTwilight
                        Prayer.DHUHR -> Icons.Default.LightMode
                        Prayer.ASR -> Icons.Default.WbSunny
                        Prayer.MAGHRIB -> Icons.Default.NightsStay
                        else -> Icons.Default.DarkMode
                    }
                    Icon(if (done) Icons.Default.CheckCircle else icon, null, modifier = Modifier.size(21.dp), tint = tint)
                    Text(prayer.label, fontWeight = if (next) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 12.sp, color = tint, lineHeight = 19.sp, modifier = Modifier.padding(top = 4.dp))
                    Text(p.times.getValue(prayer).format(DateTimeFormatter.ofPattern("HH:mm")), fontSize = 12.sp,
                        color = if (next) c.primary else c.onSurface, fontWeight = FontWeight.SemiBold, lineHeight = 17.sp)
                }
            }
        }
        HorizontalDivider(Modifier.padding(horizontal = 7.dp, vertical = 4.dp), color = c.outlineVariant)
        Row(Modifier.fillMaxWidth().clickable { vm.openJamat() }.heightIn(min = 44.dp)
            .padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Mosque, null, tint = c.primary, modifier = Modifier.size(18.dp))
            Text(if (p.nextJamat == null) "Jamat alarms" else "Next jamat", color = Muted,
                fontSize = 13.sp, modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
            Text(p.nextJamat ?: "Set up", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = c.primary)
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(18.dp), tint = c.primary)
        }
    }
}

@Composable
private fun Orbit(p: DayPlan, vm: AssistantViewModel) {
    val mint = tints.mint
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp))
        .background(Brush.linearGradient(listOf(tints.orbitA, tints.orbitB)))
        .clickable { vm.go(Screen.Prayer) }.padding(vertical = 16.dp),
        contentAlignment = Alignment.Center) {
        val progress = prayerProgress(p.settings, p.now, p.nextMs)
        Canvas(Modifier.matchParentSize()) {
            repeat(66) { i ->
                val x = size.width * ((i*197 % 129) / 129f)
                val y = size.height * ((i*157 % 109) / 109f)
                if (abs(x-center.x) > size.height*.45f) drawCircle(Color.White.copy(.3f), (if (i%3 == 0) 1.2f else .6f).dp.toPx(), Offset(x,y))
            }
        }
        Box(Modifier.size(242.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension/2f
                val track = r - 17.dp.toPx()
                val arc = androidx.compose.ui.geometry.Size(track*2,track*2)
                val start = Offset(r-track,r-track)
                drawCircle(Color.White.copy(.06f),track*.91f)
                for (i in 0 until 60) {
                    val angle = (i / 60f * 2 * PI - PI / 2)
                    val axis = Offset(cos(angle).toFloat(), sin(angle).toFloat())
                    drawLine(if (i%5 == 0) mint else Color.White.copy(.36f), center + axis*(r-1.dp.toPx()),
                        center + axis*(r-(if (i%5 == 0) 9 else 5).dp.toPx()), 1.dp.toPx(), StrokeCap.Round)
                }
                val stroke = Stroke(4.dp.toPx(),cap=StrokeCap.Round)
                drawCircle(Color.White.copy(.13f),track,style=stroke)
                drawArc(mint,-90f,360f*progress,false,start,arc,style=stroke)
                val angle = progress*2*PI - PI/2
                val dot = center + Offset(cos(angle).toFloat(),sin(angle).toFloat())*track
                drawCircle(mint.copy(.25f),13.dp.toPx(),dot)
                drawCircle(mint,6.dp.toPx(),dot)
            }
            Column(Modifier.widthIn(max = 179.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(p.nextLabel, color = mint, fontSize = 13.sp)
                Text(p.nextName, color = Color.White, fontSize = 30.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold)
                Countdown(p.nextMs, Modifier.padding(vertical = 2.dp), 25, Color.White)
                Text(Fmt.prayerTime(p.next.second), color = mint, fontSize = 15.sp)
            }
        }
    }
}

private data class Event(val time: Long, val title: String, val screen: Screen)

@Composable
private fun Agenda(p: DayPlan, vm: AssistantViewModel) {
    val c = MaterialTheme.colorScheme
    val timeline = remember(p) {
        val events = mutableListOf<Event>()
        val end = p.date.plusDays(1).atStartOfDay(PrayerService.zone(p.settings)).toInstant().toEpochMilli()
        Jamat.prayers.forEach { prayer ->
            val time = p.times.getValue(prayer).toInstant().toEpochMilli()
            if (time >= p.now) events += Event(time, prayer.label, Screen.Prayer)
        }
        if (p.next.second.toLocalDate() != p.date) events += Event(p.nextMs, "Tomorrow · ${p.nextName}", Screen.Prayer)
        p.jamat?.let { (name, time) ->
            if (time.toLocalDate() == p.date) events += Event(time.toInstant().toEpochMilli(), "Jamat · ${name.label}", Screen.Prayer)
        }
        for (task in p.tasks) task.dueAt?.let { if (it in p.now until end) events += Event(it,task.title.text,Screen.Tasks) }
        for (alarm in p.reminders) if (alarm.triggerAt < end) events += Event(alarm.triggerAt,alarm.title.text,Screen.Reminders)
        events.sortedBy { it.time }.take(8)
    }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0xff3f3029))
        .clickable { vm.go(Screen.Prayer) }.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(p.nextLabel, fontSize = 12.sp, color = Color(0xfff4cb95))
            Text(p.nextName, fontSize = 29.sp, lineHeight = 37.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, color = Color.White)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(Fmt.prayerTime(p.next.second), fontSize = 20.sp, color = Color.White, fontWeight = FontWeight.SemiBold)
            Countdown(p.nextMs, Modifier.padding(top = 4.dp), 15, Color(0xfff4cb95))
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 15.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Agenda", Modifier.weight(1f), fontFamily = FontFamily.Serif, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        TextButton(onClick = { vm.requestAdd("reminder", Screen.Reminders) }) { Text("+ Reminder") }
    }
    for (event in timeline) {
        val prayer = event.screen == Screen.Prayer
        val at = Fmt.prayerTime(Instant.ofEpochMilli(event.time).atZone(PrayerService.zone(p.settings)))
        Row(Modifier.fillMaxWidth().clickable { vm.go(event.screen) }.heightIn(min = 54.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(at, Modifier.width(88.dp), color = if (prayer) c.primary else Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Box(Modifier.width(26.dp).height(54.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.width(1.dp).fillMaxHeight().background(c.outlineVariant))
                Box(Modifier.size(11.dp).clip(CircleShape).background(if (prayer) c.primary else c.onSurface))
            }
            Text(event.title, Modifier.weight(1f).padding(horizontal = 10.dp), fontWeight = if (prayer) FontWeight.Bold else FontWeight.Medium,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            Icon(event.screen.icon, event.screen.short, Modifier.size(18.dp), tint = Muted)
        }
    }
    if (PrayerService.zone(p.settings).rules != ZoneId.systemDefault().rules) {
        Text("All times in ${p.settings.cityName}", fontSize = 12.sp, color = Muted)
    }
    HorizontalDivider(color = c.outlineVariant)
}

@Composable
private fun Mosaic(p: DayPlan, vm: AssistantViewModel) {
    val ink = tints.ink
    val violet = tints.violet
    val green = tints.green
    val peach = tints.peach
    val blue = tints.blue
    @Composable fun Tile(screen: Screen, color: Color, value: String, modifier: Modifier) {
        Column(modifier.clip(RoundedCornerShape(21.dp)).background(color).clickable { vm.go(screen) }
            .heightIn(min = 107.dp).padding(15.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(screen.icon, null, Modifier.size(19.dp), tint = ink)
                Text(screen.short, Modifier.padding(start = 8.dp), fontSize = 14.sp, color = ink, fontWeight = FontWeight.SemiBold)
            }
            Text(value, fontSize = 23.sp, lineHeight = 27.sp, letterSpacing = (-.6).sp, color = ink, fontWeight = FontWeight.Bold, maxLines = 2)
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1.17f).fillMaxHeight().clip(RoundedCornerShape(22.dp)).background(green)
                .clickable { vm.go(Screen.Prayer) }.padding(17.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Icon(Icons.Default.Mosque, null, Modifier.size(32.dp), tint = ink)
                Column {
                    Text(p.nextLabel, color = ink, fontSize = 13.sp)
                    Text(p.nextName, color = ink, fontSize = 28.sp, lineHeight = 35.sp, fontWeight = FontWeight.Bold)
                    Text(Fmt.prayerTime(p.next.second), color = ink, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                }
                Countdown(p.nextMs, Modifier.padding(top = 8.dp), 15, ink)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Tile(Screen.Tasks, violet, p.tasks.size.toString(), Modifier.fillMaxWidth())
                Tile(Screen.Habits, peach, "${p.checked} / ${p.habits.size}", Modifier.fillMaxWidth())
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Tile(Screen.Reminders,blue,p.reminders.firstOrNull()?.let { Fmt.time(it.triggerAt) } ?: "Set up",Modifier.weight(1.17f))
            Tile(Screen.Tasbih,tints.sand,p.settings.tasbihCount.toString(),Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth().glassSurface().clickable { vm.go(Screen.Prayer) }
            .padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Prayers today", Modifier.weight(1f), fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            repeat(5) { i ->
                Box(Modifier.padding(horizontal = 2.dp).size(19.dp,8.dp).clip(CircleShape)
                    .background(if (i < p.prayers) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant))
            }
            Text("${p.prayers}/5", Modifier.padding(start = 8.dp), fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun RowScope.SmallLink(sc: Screen, value: String, vm: AssistantViewModel) {
    Row(Modifier.weight(1f).glassSurface().clickable { vm.go(sc) }.heightIn(min = 72.dp).padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(sc.icon, null, Modifier.size(21.dp), tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.padding(start = 11.dp)) {
            Text(sc.short, fontSize = 13.sp, color = Muted, lineHeight = 18.sp)
            Text(value, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        }
    }
}

@Composable
private fun WorkList(p: DayPlan, vm: AssistantViewModel) {
    val c = MaterialTheme.colorScheme
    var showHabits by rememberSaveable { mutableStateOf(false) }
    val tasksToday = p.tasks.filter { it.dueAt == null || it.dueAt < Fmt.startOfTomorrow() }
    val tasks = tasksToday.take(5)
    val section = if (showHabits) Screen.Habits else Screen.Tasks
    val count = if (showHabits) "${p.checked}/${p.habits.size}" else tasksToday.size.toString()
    Row(Modifier.fillMaxWidth().padding(top = 13.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Today's checklist", Modifier.weight(1f), fontSize = 21.sp, fontWeight = FontWeight.Bold,
            fontFamily = design.heading, lineHeight = 26.sp, letterSpacing = (-.35).sp)
        IconButton(onClick = { vm.requestAdd(if (showHabits) "habit" else "task",section) }) {
            Box(Modifier.size(36.dp).clip(CircleShape).background(c.primary), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Add, "Add", tint = c.onPrimary, modifier = Modifier.size(21.dp))
            }
        }
    }
    Column(Modifier.fillMaxWidth().glassSurface().padding(horizontal = 15.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf(Screen.Tasks, Screen.Habits).forEach { sc ->
                val active = sc == section
                Column(Modifier.clip(RoundedCornerShape(8.dp)).clickable { showHabits = sc == Screen.Habits }
                    .padding(start = 5.dp, end = 16.dp, top = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(sc.short, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium, fontSize = 14.sp,
                        color = if (active) c.primary else Muted)
                    Box(Modifier.padding(top = 8.dp).width(28.dp).height(3.dp).clip(CircleShape)
                        .background(if (active) c.primary else Color.Transparent))
                }
            }
            Spacer(Modifier.weight(1f))
            Row(Modifier.clickable { vm.go(section) }.heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(count, color = Muted, fontSize = 13.sp)
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Open", Modifier.size(19.dp), tint = Muted)
            }
        }
        HorizontalDivider(color = c.outlineVariant)
        @Composable fun Item(label: String, checked: Boolean, due: Long? = null, toggle: () -> Unit) {
            Row(Modifier.fillMaxWidth().toggleable(checked,role=Role.Checkbox) { toggle() }
                .heightIn(min = 53.dp).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(if (checked) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                    null, Modifier.size(23.dp), tint = if (checked) c.primary else Muted)
                Text(label, Modifier.weight(1f).padding(horizontal = 11.dp), fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    color = if (checked) Muted else c.onSurface,
                    textDecoration = if (checked) TextDecoration.LineThrough else null)
                if (due != null) Text(if (due in Fmt.startOfToday() until Fmt.startOfTomorrow()) Fmt.time(due) else Fmt.date(due),
                    fontSize = 12.sp, color = if (due < p.now) c.error else Muted)
            }
        }
        if (showHabits) {
            for (habit in p.habits) Item(habit.name.text,p.today in p.logs[habit.id].orEmpty()) {
                vm.toggleHabitDay(habit.id,p.today)
            }
        } else for (task in tasks) Item(task.title.text,false,task.dueAt) { vm.toggleTask(task) }
        if ((showHabits && p.habits.isEmpty()) || (!showHabits && tasks.isEmpty())) {
            Row(Modifier.fillMaxWidth().clickable { vm.requestAdd(if (showHabits) "habit" else "task",section) }
                .padding(vertical = 19.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(if (showHabits) Screen.Habits.icon else Screen.Tasks.icon,null,Modifier.size(23.dp),tint = c.primary)
                Text(if (showHabits) "Add a habit" else "Add a task", Modifier.padding(start = 12.dp), color = c.primary,
                    fontSize = 15.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

/** Fraction of the interval between the previous solar event and the next prayer. */
internal fun prayerProgress(s: AppSettings, now: Long, nextAt: Long): Float {
    val date = Instant.ofEpochMilli(now).atZone(PrayerService.zone(s)).toLocalDate()
    val all = PrayerService.day(s, date.minusDays(1)).values + PrayerService.day(s, date).values
    val prev = all.map { it.toInstant().toEpochMilli() }.filter { it <= now }.maxOrNull() ?: return 0f
    return ((now - prev).toFloat() / (nextAt - prev).coerceAtLeast(1L)).coerceIn(0f, 1f)
}
