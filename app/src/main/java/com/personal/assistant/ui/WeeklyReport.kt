package com.personal.assistant.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.assistant.data.AppSettings
import com.personal.assistant.data.HabitEntity
import com.personal.assistant.data.TaskEntity
import com.personal.assistant.data.isScheduled
import com.personal.assistant.prayer.Qaza
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/** Numbers for the last seven days. Everything is worked out on the phone from data that is already stored. */
class WeekStats(
    val prayerPerDay: List<Int>,      // oldest day first, 0..5 each
    val prayerTotal: Int,
    val habitPercent: Int?,           // null when no habit was scheduled
    val bestStreak: Int,
    val tasksDone: Int,
    val missedPending: Int,
    val madeUp: Int,
    val firstDay: Long                // epoch day of prayerPerDay[0]
)

private fun streakNow(h: HabitEntity, done: Set<Long>, today: Long): Int {
    var d = today
    var n = 0
    var guard = 0
    while (guard++ < 400) {
        if (h.isScheduled(d)) {
            if (done.contains(d)) n++ else if (d != today) break
        }
        d--
    }
    return n
}

fun weekStats(
    s: AppSettings, habits: List<HabitEntity>, logs: Map<Long, Set<Long>>, tasks: List<TaskEntity>,
    nowMs: Long, habitToday: Long, prayerToday: Long
): WeekStats {
    val perDay = (6 downTo 0).map { k -> (0..4).count { s.prayed.contains("${prayerToday - k}:$it") } }
    var scheduled = 0
    var done = 0
    for (h in habits) {
        val created = Instant.ofEpochMilli(h.createdAt).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
        for (d in (habitToday - 6)..habitToday) {
            if (d < created || !h.isScheduled(d)) continue
            scheduled++
            if (logs[h.id]?.contains(d) == true) done++
        }
    }
    val weekAgo = nowMs - 7 * 86_400_000L
    return WeekStats(
        prayerPerDay = perDay,
        prayerTotal = perDay.sum(),
        habitPercent = if (scheduled == 0) null else done * 100 / scheduled,
        bestStreak = habits.maxOfOrNull { streakNow(it, logs[it.id] ?: emptySet(), habitToday) } ?: 0,
        tasksDone = tasks.count { it.isDone && (it.completedAt ?: 0L) >= weekAgo },
        missedPending = Qaza.missed(s, nowMs).size,
        madeUp = s.qazaDone.count { (it.substringBefore(':').toLongOrNull() ?: 0L) >= prayerToday - 6 },
        firstDay = prayerToday - 6
    )
}

private fun reportText(w: WeekStats): String = buildString {
    appendLine("Tampo weekly report")
    appendLine("Prayers: ${w.prayerTotal} of 35")
    appendLine("Missed prayers still to make up: ${w.missedPending}")
    appendLine("Missed prayers made up this week: ${w.madeUp}")
    appendLine("Habits: " + (w.habitPercent?.let { "$it%" } ?: "none scheduled"))
    appendLine("Best habit streak: ${w.bestStreak} days")
    append("Tasks done: ${w.tasksDone}")
}

@Composable
fun WeeklyReportCard(w: WeekStats, lang: String) {
    val ctx = LocalContext.current
    var open by remember { mutableStateOf(false) }
    AppCard(onClick = { open = true }) {
        Text("Your week", fontWeight = FontWeight.Bold, fontSize = 17.sp)
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth().height(70.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
            w.prayerPerDay.forEachIndexed { idx, n ->
                val letter = LocalDate.ofEpochDay(w.firstDay + idx).dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.forLanguageTag(lang))
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.fillMaxWidth().height((6 + n * 8).dp).clip(RoundedCornerShape(6.dp))
                            .background(if (n > 0) ThemeGradient.bright else androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.surfaceVariant))
                    )
                    Text(letter, fontSize = 10.sp, color = Muted, modifier = Modifier.padding(top = 3.dp))
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth()) {
            Stat("${w.prayerTotal}/35", "Prayers", Modifier.weight(1f))
            Stat(w.habitPercent?.let { "$it%" } ?: "–", "Habits", Modifier.weight(1f))
            Stat(w.tasksDone.toString(), "Tasks done", Modifier.weight(1f))
        }
        if (w.missedPending > 0) {
            Text("${w.missedPending} to make up", color = MaterialTheme.colorScheme.error, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 8.dp))
        }
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text("Weekly report") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Prayers: ${w.prayerTotal} of 35")
                    Text("Missed prayers still to make up: ${w.missedPending}")
                    Text("Missed prayers made up this week: ${w.madeUp}")
                    Text("Habits: " + (w.habitPercent?.let { "$it%" } ?: "none scheduled"))
                    Text("Best habit streak: ${w.bestStreak} days")
                    Text("Tasks done: ${w.tasksDone}")
                }
            },
            confirmButton = { Button(onClick = { shareText(ctx, reportText(w)); open = false }) { Text("Share report") } },
            dismissButton = { TextButton(onClick = { open = false }) { Text("Close") } }
        )
    }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier) {
    Column(modifier) {
        Text(value, color = MaterialTheme.colorScheme.primary, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
        Text(label, color = Muted, fontSize = 12.sp)
    }
}
