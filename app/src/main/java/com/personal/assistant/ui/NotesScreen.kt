package com.personal.assistant.ui

import android.Manifest
import android.app.KeyguardManager
import android.provider.Settings
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.compose.material3.OutlinedButton
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.personal.assistant.data.AppSettings
import com.personal.assistant.data.NoteEntity
import com.personal.assistant.data.Secret

/** Sends plain text to any app (messages, mail, ...). */
fun shareText(ctx: Context, text: String) {
    runCatching {
        ctx.startActivity(
            Intent.createChooser(
                Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text),
                "Share"
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

@Composable
fun NotesScreen(vm: AssistantViewModel) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val s = settings ?: return
    val granted by vm.notesUnlocked.collectAsState()
    val check = rememberDeviceCheck()
    val ctx = LocalContext.current
    if (s.notesPrivate && !granted) {
        val km = ctx.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        val tick by rememberNow(1500)
        val secured = remember(tick) { km.isDeviceSecure }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Box(Modifier.size(76.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Lock, null, Modifier.size(31.dp), tint = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.height(20.dp))
            Text("Private notes", fontFamily = design.heading, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Text(if (secured) "Unlock with your phone. Notes lock again when you leave."
                else "Set a PIN, pattern or password in Android Settings to protect your notes.",
                textAlign = TextAlign.Center, color = Muted, fontSize = 15.sp)
            Spacer(Modifier.height(22.dp))
            if (secured) GradientButton("Unlock notes", onClick = { check("Unlock notes") { vm.openNotes() } })
            else Button(onClick = {
                runCatching { ctx.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) }
            }) { Text("Security settings") }
        }
    } else NotesContent(vm, s)
}

@Composable
private fun NotesContent(vm: AssistantViewModel, s: AppSettings) {
    val ctx = LocalContext.current
    val notes by vm.notes.collectAsStateWithLifecycle(initialValue = emptyList())
    val addReq by vm.addRequest.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var newestFirst by rememberSaveable { mutableStateOf(true) }
    var showAdd by remember { mutableStateOf(false) }
    var prefill by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<NoteEntity?>(null) }
    var sharing by remember { mutableStateOf<NoteEntity?>(null) }
    var deleting by remember { mutableStateOf<NoteEntity?>(null) }
    LaunchedEffect(addReq) {
        val draft = vm.noteDraft
        if (draft != null) {
            editing = draft
            vm.noteDraft = null
        } else if (addReq == "note") {
            prefill = ""
            showAdd = true
        }
        if (addReq == "note") vm.consumeAdd()
    }

    // ---- voice dictation (any language) ----
    var dictSink by remember { mutableStateOf<((String) -> Unit)?>(null) }
    var pendingSink by remember { mutableStateOf<((String) -> Unit)?>(null) }
    var micOk by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        micOk = granted
        dictSink = pendingSink
        pendingSink = null
    }
    fun startDictation(sink: (String) -> Unit) {
        if (micOk) dictSink = sink else { pendingSink = sink; micLauncher.launch(Manifest.permission.RECORD_AUDIO) }
    }

    // Notes are encrypted in the database, so search happens here, in memory, after decryption.
    val shown = remember(notes, query, newestFirst) {
        val q = query.trim().lowercase()
        notes.filter { q.isEmpty() || it.title.text.lowercase().contains(q) || it.body.text.lowercase().contains(q) }
            .sortedWith(
                compareByDescending<NoteEntity> { it.isPinned }
                    .thenBy { if (newestFirst) -it.updatedAt else it.updatedAt }
            )
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        ScreenHeader("Notes", if (s.notesPrivate) "Private notes" else "Encrypted on this device", action = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (s.notesPrivate) IconButton(onClick = { vm.lockNotes() }) {
                    Icon(Icons.Default.Lock, "Lock notes", tint = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = { startDictation { text -> prefill = text; showAdd = true } }) {
                    Icon(Icons.Default.Mic, "Speak a note", tint = MaterialTheme.colorScheme.primary)
                }
                AddButton { prefill = ""; showAdd = true }
            }
        })
        OutlinedTextField(
            query, { query = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp),
            placeholder = { Text("Search notes") }, colors = glassFieldColors(),
            leadingIcon = { Icon(Icons.Default.Search, null) },
            trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, "Clear search") } }
        )
        Spacer(Modifier.height(8.dp))
        ChipRow {
            SelectChip("Newest", newestFirst, { newestFirst = true })
            SelectChip("Oldest", !newestFirst, { newestFirst = false })
        }
        Spacer(Modifier.height(10.dp))
        if (shown.isEmpty()) {
            if (notes.isEmpty()) EmptyState("Your space for ideas", "Tap Add, or use the microphone to dictate one.")
            else EmptyState("No matching notes", "Try different words.")
        } else {
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Adaptive(170.dp),
                verticalItemSpacing = 10.dp,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 96.dp)
            ) {
                items(shown, key = { it.id }) { n ->
                    AppCard(onClick = { editing = n }) {
                        androidx.compose.material3.Text(n.title.text, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (n.body.text.isNotBlank()) androidx.compose.material3.Text(
                            n.body.text, color = Muted, fontSize = 13.sp, maxLines = 6, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                        Text(Fmt.dateTime(n.updatedAt), color = MaterialTheme.colorScheme.primary, fontSize = 11.sp, modifier = Modifier.padding(top = 10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { vm.togglePin(n) }) {
                                Icon(
                                    if (n.isPinned) Icons.Default.Star else Icons.Default.StarBorder,
                                    if (n.isPinned) "Unpin note" else "Pin note",
                                    tint = if (n.isPinned) MaterialTheme.colorScheme.primary else Muted
                                )
                            }
                            IconButton(onClick = { sharing = n }) { Icon(Icons.Default.Share, "Share", tint = Muted) }
                            Spacer(Modifier.weight(1f))
                            IconButton(onClick = { deleting = n }) { Icon(Icons.Default.Delete, "Delete note", tint = Muted) }
                        }
                    }
                }
            }
        }
    }

    sharing?.let { note ->
        ConfirmDialog("Share this note?", "The receiving app will get an unencrypted copy.",
            onConfirm = { sharing = null; shareText(ctx, note.title.text + "\n\n" + note.body.text) },
            onDismiss = { sharing = null })
    }
    if (showAdd) NoteDialog(vm, null, prefill, { showAdd = false }, { startDictation(it) }) { note -> vm.saveNote(note); showAdd = false }
    editing?.let { n -> NoteDialog(vm, n, "", { editing = null }, { startDictation(it) }) { note -> vm.saveNote(note); editing = null } }
    deleting?.let { n ->
        ConfirmDialog("Delete note?", "“${n.title.text}” will be permanently deleted.",
            onConfirm = { vm.deleteNote(n); deleting = null }, onDismiss = { deleting = null })
    }
    dictSink?.let { sink ->
        ListeningDialog(
            lang = Langs.speech(s.appLang), canListen = micOk, dictation = true,
            onResult = { text -> dictSink = null; sink(text) }, onDismiss = { dictSink = null }
        )
    }
}

@Composable
private fun NoteDialog(
    vm: AssistantViewModel, initial: NoteEntity?, prefill: String, onDismiss: () -> Unit,
    dictate: ((String) -> Unit) -> Unit, onSave: (NoteEntity) -> Unit
) {
    var title by remember { mutableStateOf(initial?.title?.text ?: prefill.split(" ").take(6).joinToString(" ")) }
    var body by remember { mutableStateOf(initial?.body?.text ?: prefill) }
    var closed by remember { mutableStateOf(false) }
    fun discard() { closed = true; onDismiss() }
    // Keep interrupted edits encrypted in memory, never in the saved activity bundle.
    DisposableEffect(Unit) {
        onDispose {
            if (!closed && (title.isNotBlank() || body.isNotBlank())) {
                vm.noteDraft = (initial ?: NoteEntity(title = Secret(""))).copy(title = Secret(title), body = Secret(body))
                com.personal.assistant.data.Crypto.clearPlaintextCache()
            }
        }
    }
    AlertDialog(
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
        onDismissRequest = { discard() },
        title = { Text(if (initial == null) "New note" else "Edit note") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    body, { body = it }, label = { Text("Write your idea here") }, minLines = 4, maxLines = 10, modifier = Modifier.fillMaxWidth(),
                    trailingIcon = {
                        IconButton(onClick = {
                            dictate { text ->
                                body = if (body.isBlank()) text else body.trimEnd() + " " + text
                                if (title.isBlank()) title = text.split(" ").take(6).joinToString(" ")
                            }
                        }) { Icon(Icons.Default.Mic, "Dictate", tint = MaterialTheme.colorScheme.primary) }
                    }
                )
                Text("${body.trim().split(Regex("\\s+")).count { it.isNotEmpty() }} words", color = Muted, fontSize = 12.sp)
            }
        },
        confirmButton = {
            Button(enabled = title.isNotBlank() || body.isNotBlank(), onClick = {
                val base = initial ?: NoteEntity(title = Secret(""))
                val finalTitle = title.trim().ifBlank { body.trim().split(" ").take(6).joinToString(" ") }
                closed = true
                onSave(base.copy(title = Secret(finalTitle), body = Secret(body.trim())))
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = { discard() }) { Text("Cancel") } }
    )
}
