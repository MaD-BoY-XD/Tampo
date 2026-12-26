package com.personal.assistant.ui

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.personal.assistant.voice.VoiceCommand
import com.personal.assistant.voice.VoiceCommands

// ---------------- text to speech ----------------

class Speaker(context: Context) {
    private var ready = false
    private var tts: TextToSpeech? = null

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            ready = status == TextToSpeech.SUCCESS
            if (ready) tts?.setSpeechRate(0.97f)
        }
    }

    fun speak(text: String) {
        if (ready) tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "assistant")
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
    }
}

@Composable
fun rememberSpeaker(): Speaker {
    val ctx = LocalContext.current
    val speaker = remember { Speaker(ctx) }
    androidx.compose.runtime.DisposableEffect(speaker) { onDispose { speaker.shutdown() } }
    return speaker
}

private fun errorText(code: Int): String = when (code) {
    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "I didn't hear anything. Tap the mic and try again."
    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is needed. Allow it in App info, or type your command."
    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER ->
        "The speech service needs internet or an offline language pack. You can type instead."
    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "The speech service is busy. Tap the mic again in a moment."
    SpeechRecognizer.ERROR_AUDIO -> "There was a microphone problem. Tap the mic to try again."
    12, 13 -> "This speech language is not available on your phone. Pick English in Settings → Voice, or use the Google voice window below."
    11 -> "The speech service stopped. Tap the mic to try again."
    else -> "Something went wrong. Tap the mic to try again."
}

/** Live listening panel: shows what you say as you say it, with a pulsing mic and a typing fallback. */
@Composable
fun ListeningDialog(lang: String, canListen: Boolean, onResult: (String) -> Unit, onDismiss: () -> Unit, dictation: Boolean = false) {
    val ctx = LocalContext.current
    var partial by remember { mutableStateOf("") }
    var level by remember { mutableFloatStateOf(0f) }
    var status by remember { mutableStateOf(if (canListen) "Listening…" else "Microphone is off. Type your command below.") }
    var typed by remember { mutableStateOf("") }
    var curLang by remember { mutableStateOf(lang) }
    val currentOnResult by rememberUpdatedState(onResult)
    val recognizer = remember { mutableStateOf<SpeechRecognizer?>(null) }
    val systemSpeech = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val text = r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!text.isNullOrBlank()) currentOnResult(text)
    }
    fun openSystemSpeech() {
        recognizer.value?.destroy(); recognizer.value = null
        runCatching {
            systemSpeech.launch(
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, curLang)
                }
            )
        }.onFailure { status = "No speech service found on this phone. Please type your command." }
    }

    fun startListening() {
        if (!canListen) return
        if (!SpeechRecognizer.isRecognitionAvailable(ctx)) {
            status = "The built-in listener is not available. Use the Google voice window below, or type."
            return
        }
        recognizer.value?.destroy()
        val r = SpeechRecognizer.createSpeechRecognizer(ctx)
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { status = "Listening…" }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) { level = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f) }
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { status = "Thinking…"; level = 0f }
            override fun onError(error: Int) { level = 0f; status = errorText(error) }
            override fun onResults(results: Bundle?) {
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!text.isNullOrBlank()) currentOnResult(text) else status = "I didn't catch that. Tap the mic to try again."
            }
            override fun onPartialResults(partialResults: Bundle?) {
                partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: partial
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        partial = ""
        r.startListening(
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, curLang)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, ctx.packageName)
            }
        )
        recognizer.value = r
    }

    DisposableEffect(Unit) {
        startListening()
        onDispose { recognizer.value?.destroy(); recognizer.value = null }
    }

    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse), label = "pulse"
    )
    val smoothLevel by animateFloatAsState(level, label = "level")

    Dialog(onDismissRequest = onDismiss) {
        val shape = RoundedCornerShape(28.dp)
        Column(
            Modifier.fillMaxWidth().clip(shape).background(MaterialTheme.colorScheme.surface)
                .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), shape).padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(Modifier.size(150.dp), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(150.dp).graphicsLayer {
                        val sc = 0.68f + smoothLevel * 0.32f + pulse * 0.04f
                        scaleX = sc; scaleY = sc; alpha = 0.28f
                    }.clip(CircleShape).background(ThemeGradient.bright)
                )
                Box(
                    Modifier.size(92.dp).clip(CircleShape).background(ThemeGradient.hero).clickable(enabled = canListen) { startListening() },
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Default.Mic, "Listen again", tint = Color.White, modifier = Modifier.size(38.dp)) }
            }
            Text(status, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, textAlign = TextAlign.Center)
            if (partial.isNotBlank()) {
                Text("“$partial”", fontSize = 17.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp))
            } else {
                Text(
                    if (dictation) "Speak your idea in any language. Choose the language below." else "Try “add task call Ali tomorrow at 5 pm” or “what is my next jamat”",
                    color = Muted, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp)
                )
            }
            if (canListen) TextButton(onClick = { openSystemSpeech() }) { Text("Use Google voice window instead") }
            Spacer(Modifier.height(6.dp))
            if (dictation) {
                ChipRow {
                    Langs.all.forEach { l -> SelectChip(l.native, curLang == l.speech, { curLang = l.speech; startListening() }) }
                }
            } else ChipRow {
                listOf("Next jamat", "Next prayer", "Today's tasks", "Habits today").forEach { q ->
                    SelectChip(q, false, { onResult(q) })
                }
            }
            Spacer(Modifier.height(10.dp))
            if (!dictation) OutlinedTextField(
                typed, { typed = it }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                placeholder = { Text("Or type a command") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { if (typed.isNotBlank()) onResult(typed.trim()) }),
                trailingIcon = {
                    IconButton(enabled = typed.isNotBlank(), onClick = { onResult(typed.trim()) }) {
                        Icon(Icons.AutoMirrored.Filled.Send, "Send")
                    }
                }
            )
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    }
}

// ---------------- confirmation / answer dialog ----------------

@Composable
fun VoiceDialog(
    p: VoicePending, notificationsOk: Boolean,
    onConfirm: (String) -> Unit, onAskAgain: () -> Unit, onDismiss: () -> Unit
) {
    val cmd = p.command
    val editable = cmd is VoiceCommand.AddTask || cmd is VoiceCommand.AddNote ||
        cmd is VoiceCommand.AddReminder || cmd is VoiceCommand.AddHabit
    val confirmOnly = cmd is VoiceCommand.CompleteTask || cmd is VoiceCommand.CompleteHabit || cmd is VoiceCommand.SetJamat || cmd is VoiceCommand.MarkPrayed
    var text by remember(p) {
        mutableStateOf(
            when (cmd) {
                is VoiceCommand.AddTask -> cmd.title
                is VoiceCommand.AddNote -> cmd.body
                is VoiceCommand.AddReminder -> cmd.title
                is VoiceCommand.AddHabit -> cmd.name
                else -> ""
            }
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                when (cmd) {
                    is VoiceCommand.AddTask -> "Add this task?"
                    is VoiceCommand.AddNote -> "Save this note?"
                    is VoiceCommand.AddReminder -> "Set this reminder?"
                    is VoiceCommand.AddHabit -> "Add this habit?"
                    is VoiceCommand.CompleteTask, is VoiceCommand.CompleteHabit -> "Mark as done?"
                    is VoiceCommand.SetJamat -> "Set jamat time?"
                    is VoiceCommand.MarkPrayed -> "Mark as prayed?"
                    else -> "Tampo"
                }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("You said: “${p.heard}”", color = Muted, fontSize = 13.sp)
                if (p.answer != null) Text(p.answer, fontSize = 16.sp)
                if (editable) {
                    OutlinedTextField(
                        text, { text = it }, modifier = Modifier.fillMaxWidth(),
                        label = { Text("Check and edit if needed") }, minLines = if (cmd is VoiceCommand.AddNote) 3 else 1
                    )
                }
                if (cmd is VoiceCommand.AddTask && cmd.dueAt != null) {
                    Text("Due: ${Fmt.dateTime(cmd.dueAt)}" + if (cmd.priority == 2) " · High priority" else if (cmd.priority == 0) " · Low priority" else "", fontWeight = FontWeight.Medium)
                } else if (cmd is VoiceCommand.AddTask && cmd.priority != 1) {
                    Text(if (cmd.priority == 2) "High priority" else "Low priority", fontWeight = FontWeight.Medium)
                }
                if (cmd is VoiceCommand.AddReminder) {
                    Text("When: ${Fmt.dateTime(cmd.at)}" + Fmt.repeatLabel(cmd.repeat).let { if (cmd.repeat == 0) "" else " · $it" }, fontWeight = FontWeight.Medium)
                    if (!notificationsOk) Text("Notifications are off, so this reminder cannot alert you yet. Allow them on the Reminders screen.", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                }
                if (cmd is VoiceCommand.Unknown && cmd.hint.startsWith("I heard")) Text(VoiceCommands.HELP, color = Muted, fontSize = 12.sp)
                if (cmd is VoiceCommand.Help) Text("Tip: you can also type commands.", color = Muted, fontSize = 12.sp)
            }
        },
        confirmButton = {
            if (editable) Button(enabled = text.isNotBlank(), onClick = { onConfirm(text) }) { Text("Confirm") }
            else if (confirmOnly) Button(onClick = { onConfirm("") }) { Text("Yes, do it") }
            else TextButton(onClick = onDismiss) { Text("OK") }
        },
        dismissButton = {
            if (editable || confirmOnly) TextButton(onClick = onDismiss) { Text("Cancel") }
            else TextButton(onClick = onAskAgain) { Text("Ask again") }
        }
    )
}

// ---------------- lock screen ----------------

@Composable
fun LockScreen(onUnlocked: () -> Unit) {
    val check = rememberDeviceCheck()
    fun prompt() = check("Unlock Tampo", onUnlocked)
    LaunchedEffect(Unit) { prompt() }

    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(84.dp).clip(CircleShape).background(ThemeGradient.hero), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.Lock, null, Modifier.size(38.dp), tint = Color.White)
        }
        Spacer(Modifier.height(20.dp))
        GradientText("Tampo", fontSize = 34)
        Text("Locked", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp))
        Text("Your data is encrypted and hidden until you unlock.", color = Muted, modifier = Modifier.padding(top = 6.dp), textAlign = TextAlign.Center)
        Spacer(Modifier.height(22.dp))
        GradientButton("Unlock", onClick = { prompt() })
    }
}
