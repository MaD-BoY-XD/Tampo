package com.personal.assistant.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.personal.assistant.data.HabitEntity
import com.personal.assistant.data.Secret
import com.personal.assistant.data.isScheduled
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

private fun dayName(i: Int): String = DayOfWeek.of(i).getDisplayName(TextStyle.SHORT, Locale.getDefault())

private fun scheduleText(mask: Int): String = when (mask) {
    127 -> "Every day"
    else -> (1..7).filter { (mask and (1 shl (it - 1))) != 0 }.joinToString(", ") { dayName(it) }
}

/** Counts back through scheduled days. Today never breaks a streak until the day is over. */
private fun streak(h: HabitEntity, done: Set<Long>, today: Long): Int {
    var d = today
    var count = 0
    var guard = 0
    while (guard++ < 3650) {
        if (h.isScheduled(d)) {
            if (d in done) count++ else if (d != today) break
        }
        d--
    }
    return count
}

@Composable
fun HabitsScreen(vm: AssistantViewModel) {
    val habits by vm.habits.collectAsStateWithLifecycle()
    val logs by vm.habitLogs.collectAsStateWithLifecycle()
    val addReq by vm.addRequest.collectAsStateWithLifecycle()
    var showAdd by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<HabitEntity?>(null) }
    var deleting by remember { mutableStateOf<HabitEntity?>(null) }
    LaunchedEffect(addReq) { if (addReq == "habit") { showAdd = true; vm.consumeAdd() } }

    val today = LocalDate.now().toEpochDay()
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        ScreenHeader("Habits", "Small steps, every day", action = { AddButton { showAdd = true } })
        if (habits.isNotEmpty()) {
            val scheduledToday = habits.filter { it.isScheduled(today) }
            val doneToday = scheduledToday.count { logs[it.id]?.contains(today) == true }
            val best = habits.maxOfOrNull { streak(it, logs[it.id] ?: emptySet(), today) } ?: 0
            SummaryCard(
                "Today",
                if (scheduledToday.isEmpty()) "Rest day" else "$doneToday of ${scheduledToday.size} done",
                "Best streak: $best day${if (best == 1) "" else "s"}",
                if (scheduledToday.isEmpty()) 0f else doneToday.toFloat() / scheduledToday.size
            )
            Spacer(Modifier.height(14.dp))
        }
        if (habits.isEmpty()) {
            EmptyState("No habits yet", "Add one, like “Read 10 pages” or “Walk after Asr”.")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 96.dp)) {
                items(habits, key = { it.id }) { h ->
                    HabitCard(
                        h, logs[h.id] ?: emptySet(), today,
                        onToggleDay = { vm.toggleHabitDay(h.id, it) },
                        onEdit = { editing = h }, onDelete = { deleting = h }
                    )
                }
            }
        }
    }
    if (showAdd) HabitDialog(null, { showAdd = false }) { vm.saveHabit(it); showAdd = false }
    editing?.let { h -> HabitDialog(h, { editing = null }) { vm.saveHabit(it); editing = null } }
    deleting?.let { h ->
        ConfirmDialog("Delete habit?", "“${h.name.text}” and its history will be deleted.",
            onConfirm = { vm.deleteHabit(h); deleting = null }, onDismiss = { deleting = null })
    }
}

@Composable
private fun HabitCard(
    h: HabitEntity, done: Set<Long>, today: Long,
    onToggleDay: (Long) -> Unit, onEdit: () -> Unit, onDelete: () -> Unit
) {
    val s = streak(h, done, today)
    val scheduledToday = h.isScheduled(today)
    val doneToday = today in done
    AppCard(onClick = onEdit) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(h.name.text, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                Text(scheduleText(h.daysMask), color = Muted, fontSize = 12.sp)
            }
            IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, "Delete habit", tint = Muted) }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            (6 downTo 0).map { LocalDate.now().minusDays(it.toLong()) }.forEach { date ->
                DayDot(date, h.isScheduled(date.toEpochDay()), date.toEpochDay() in done) { onToggleDay(date.toEpochDay()) }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (s > 0) "🔥 $s-day streak" else "Start your streak today",
                color = Muted, fontSize = 13.sp, modifier = Modifier.weight(1f)
            )
            if (scheduledToday) {
                if (doneToday) OutlinedButton(onClick = { onToggleDay(today) }) { Text("Done today ✓ (undo)") }
                else GradientButton("Mark done", { onToggleDay(today) })
            } else {
                Text("Rest day", color = Muted, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun DayDot(date: LocalDate, scheduled: Boolean, done: Boolean, onClick: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable(onClick = onClick).padding(2.dp)) {
        Text(dayName(date.dayOfWeek.value).take(2), color = Muted, fontSize = 11.sp)
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier.size(32.dp)
                .let { if (done) it.background(ThemeGradient.hero, CircleShape) else it }
                .border(BorderStroke(if (done) 0.dp else 1.dp, if (done) androidx.compose.ui.graphics.Color.Transparent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f)), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (done) Icon(Icons.Default.Check, "Done", tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(18.dp))
            else if (!scheduled) Text("–", color = Muted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun HabitDialog(initial: HabitEntity?, onDismiss: () -> Unit, onSave: (HabitEntity) -> Unit) {
    var name by remember { mutableStateOf(initial?.name?.text ?: "") }
    var mask by remember { mutableIntStateOf(initial?.daysMask ?: 127) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New habit" else "Edit habit") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Habit name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Repeat on", color = Muted, fontSize = 12.sp)
                ChipRow {
                    SelectChip("Every day", mask == 127, { mask = 127 })
                    (1..7).forEach { d ->
                        val bit = 1 shl (d - 1)
                        SelectChip(dayName(d), (mask and bit) != 0, { mask = mask xor bit })
                    }
                }
                if (mask == 0) Text("Choose at least one day.", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
            }
        },
        confirmButton = {
            Button(enabled = name.isNotBlank() && mask != 0, onClick = {
                val base = initial ?: HabitEntity(name = Secret(""))
                onSave(base.copy(name = Secret(name.trim()), daysMask = mask))
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
