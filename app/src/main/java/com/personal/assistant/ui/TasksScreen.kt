package com.personal.assistant.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.personal.assistant.data.Secret
import com.personal.assistant.data.TaskEntity

private val priorityNames = listOf("Low", "Normal", "High")

@Composable
fun TasksScreen(vm: AssistantViewModel) {
    val tasks by vm.tasks.collectAsStateWithLifecycle()
    val addReq by vm.addRequest.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf("All") }
    var sort by rememberSaveable { mutableStateOf("Due date") }
    var editing by remember { mutableStateOf<TaskEntity?>(null) }
    var showAdd by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<TaskEntity?>(null) }

    LaunchedEffect(addReq) { if (addReq == "task") { showAdd = true; vm.consumeAdd() } }

    val startToday = Fmt.startOfToday()
    val startTomorrow = Fmt.startOfTomorrow()
    val shown = remember(tasks, filter, sort, startToday) {
        val filtered = when (filter) {
            "Today" -> tasks.filter { !it.isDone && it.dueAt != null && it.dueAt < startTomorrow }
            "Upcoming" -> tasks.filter { !it.isDone && it.dueAt != null && it.dueAt >= startTomorrow }
            "Done" -> tasks.filter { it.isDone }
            else -> tasks
        }
        val byDue = compareBy<TaskEntity>({ it.isDone }, { it.dueAt ?: Long.MAX_VALUE }, { -it.priority })
        val byPriority = compareBy<TaskEntity>({ it.isDone }, { -it.priority }, { it.dueAt ?: Long.MAX_VALUE })
        filtered.sortedWith(if (sort == "Priority") byPriority else byDue)
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        ScreenHeader("Tasks", "${tasks.count { !it.isDone }} open · ${tasks.count { it.isDone }} done", action = { AddButton { showAdd = true } })
        if (tasks.isNotEmpty()) {
            val doneCount = tasks.count { it.isDone }
            SummaryCard("Progress", "$doneCount of ${tasks.size} done", "${tasks.size - doneCount} still open", doneCount.toFloat() / tasks.size)
            Spacer(Modifier.height(14.dp))
        }
        ChipRow { listOf("All", "Today", "Upcoming", "Done").forEach { SelectChip(it, filter == it, { filter = it }) } }
        Spacer(Modifier.height(8.dp))
        ChipRow {
            Text("Sort:", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(end = 2.dp).align(Alignment.CenterVertically))
            listOf("Due date", "Priority").forEach { SelectChip(it, sort == it, { sort = it }) }
        }
        Spacer(Modifier.height(10.dp))
        if (shown.isEmpty()) {
            EmptyState(
                if (tasks.isEmpty()) "No tasks yet" else "Nothing here",
                if (tasks.isEmpty()) "Tap Add to create your first task." else "Try a different filter."
            )
        } else {
            val groups: List<Pair<String, List<TaskEntity>>> = if (filter == "All" && sort == "Due date") {
                val open = shown.filter { !it.isDone }
                listOf(
                    "Overdue" to open.filter { it.dueAt != null && it.dueAt < startToday },
                    "Today" to open.filter { it.dueAt != null && it.dueAt >= startToday && it.dueAt < startTomorrow },
                    "Upcoming" to open.filter { it.dueAt != null && it.dueAt >= startTomorrow },
                    "No date" to open.filter { it.dueAt == null },
                    "Done" to shown.filter { it.isDone }
                ).filter { it.second.isNotEmpty() }
            } else listOf("" to shown)
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 96.dp)) {
                groups.forEach { (label, list) ->
                    if (label.isNotEmpty()) item(key = "h_$label") {
                        GroupLabel("$label · ${list.size}", if (label == "Overdue") MaterialTheme.colorScheme.error else Color.Unspecified)
                    }
                    items(list, key = { it.id }) { task ->
                        TaskRow(task, onToggle = { vm.toggleTask(it) }, onClick = { editing = task }, onDelete = { deleting = task })
                    }
                }
            }
        }
    }

    if (showAdd) TaskDialog(null, { showAdd = false }) { vm.saveTask(it); showAdd = false }
    editing?.let { t -> TaskDialog(t, { editing = null }) { vm.saveTask(it); editing = null } }
    deleting?.let { t ->
        ConfirmDialog("Delete task?", "“${t.title.text}” will be permanently deleted.",
            onConfirm = { vm.deleteTask(t); deleting = null }, onDismiss = { deleting = null })
    }
}

@Composable
fun TaskRow(task: TaskEntity, onToggle: (TaskEntity) -> Unit, onClick: (() -> Unit)?, onDelete: (() -> Unit)?) {
    val now = System.currentTimeMillis()
    val overdue = !task.isDone && task.dueAt != null && task.dueAt < now
    AppCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundCheck(task.isDone, { onToggle(task) })
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
                Text(
                    task.title.text,
                    color = if (task.isDone) Muted else MaterialTheme.colorScheme.onSurface,
                    textDecoration = if (task.isDone) TextDecoration.LineThrough else TextDecoration.None,
                    fontWeight = FontWeight.Medium
                )
                if (task.details.text.isNotBlank()) Text(task.details.text, color = Muted, fontSize = 12.sp, maxLines = 2)
                if (task.dueAt != null || task.priority != 1) {
                    Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (task.dueAt != null) Pill(
                            (if (overdue) "Overdue • " else "Due ") +
                                (if (task.dueAt in Fmt.startOfToday() until Fmt.startOfTomorrow()) Fmt.time(task.dueAt) else Fmt.date(task.dueAt)),
                            if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                        if (task.priority == 2) Pill("High priority", MaterialTheme.colorScheme.error)
                        else if (task.priority == 0) Pill("Low priority", Muted)
                    }
                }
            }
            if (onDelete != null) {
                IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, "Delete task", tint = Muted) }
            }
        }
    }
}

@Composable
private fun TaskDialog(initial: TaskEntity?, onDismiss: () -> Unit, onSave: (TaskEntity) -> Unit) {
    val ctx = LocalContext.current
    var title by remember { mutableStateOf(initial?.title?.text ?: "") }
    var details by remember { mutableStateOf(initial?.details?.text ?: "") }
    var due by remember { mutableStateOf(initial?.dueAt) }
    var priority by remember { androidx.compose.runtime.mutableIntStateOf(initial?.priority ?: 1) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New task" else "Edit task") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("Task title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(details, { details = it }, label = { Text("Details (optional)") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { pickDateTime(ctx, due) { due = it } }) {
                        Text(due?.let { Fmt.dateTime(it) } ?: "Set due date & time")
                    }
                    if (due != null) TextButton(onClick = { due = null }) { Text("Clear") }
                }
                Text("Priority", color = Muted, fontSize = 12.sp)
                ChipRow { priorityNames.forEachIndexed { i, n -> SelectChip(n, priority == i, { priority = i }) } }
            }
        },
        confirmButton = {
            Button(
                enabled = title.isNotBlank(),
                onClick = {
                    val base = initial ?: TaskEntity(title = Secret(""))
                    onSave(base.copy(title = Secret(title.trim()), details = Secret(details.trim()), dueAt = due, priority = priority))
                }
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
