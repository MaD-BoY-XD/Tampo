package com.personal.assistant

import android.Manifest
import android.app.Activity
import android.content.Intent
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.Role
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicNone
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.TextButton
import androidx.compose.material3.HorizontalDivider
import com.personal.assistant.ui.design
import com.personal.assistant.ui.Design
import com.personal.assistant.ui.SettingsPage
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.material.icons.filled.Close
import com.personal.assistant.ui.CrescentBadge
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import com.personal.assistant.ui.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.personal.assistant.data.AppSettings
import com.personal.assistant.notify.AlarmService
import com.personal.assistant.notify.NotificationHelper
import com.personal.assistant.ui.AppLogo
import com.personal.assistant.ui.AssistantTheme
import com.personal.assistant.ui.Langs
import com.personal.assistant.ui.AssistantViewModel
import com.personal.assistant.ui.GradientText
import com.personal.assistant.ui.GlassBackdrop
import com.personal.assistant.ui.glassSurface
import com.personal.assistant.ui.HabitsScreen
import com.personal.assistant.ui.HomeScreen
import com.personal.assistant.ui.ListeningDialog
import com.personal.assistant.ui.LockScreen
import com.personal.assistant.ui.Muted
import com.personal.assistant.ui.NotesScreen
import com.personal.assistant.ui.OnboardingScreen
import com.personal.assistant.ui.PrayerScreen
import com.personal.assistant.ui.RemindersScreen
import com.personal.assistant.ui.Screen
import com.personal.assistant.ui.Strings
import com.personal.assistant.ui.SettingsScreen
import com.personal.assistant.ui.TasbihScreen
import com.personal.assistant.ui.TasksScreen
import com.personal.assistant.ui.ThemeGradient
import com.personal.assistant.ui.VoiceDialog
import com.personal.assistant.ui.rememberSpeaker
import com.personal.assistant.voice.VoiceCommand
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val vm: AssistantViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        NotificationHelper.ensureChannels(this)
        if (savedInstanceState == null) handleWidget(intent)
        setContent { AssistantRoot(vm) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleWidget(intent)
    }

    private fun handleWidget(intent: Intent?) {
        when (intent?.getStringExtra("widget_page")) {
            "prayer" -> vm.go(Screen.Prayer)
            "tasbih" -> vm.go(Screen.Tasbih)
        }
    }

    override fun onStart() {
        super.onStart()
        vm.onAppForegrounded()
    }

    override fun onStop() {
        super.onStop()
        vm.onAppBackgrounded()
    }
}

@Composable
fun AssistantRoot(vm: AssistantViewModel) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val unlocked by vm.unlocked.collectAsStateWithLifecycle()
    val s = settings

    // FLAG_SECURE blocks screenshots / screen recording and blanks the recent-apps preview.
    val ctx = LocalContext.current
    val currentScreen by vm.screen.collectAsStateWithLifecycle()
    val voice by vm.voice.collectAsStateWithLifecycle()
    val secure = s == null || s.secureScreen || currentScreen == Screen.Notes ||
        (s.notesPrivate && (voice?.command is VoiceCommand.AddNote))
    androidx.compose.runtime.SideEffect {
        val window = (ctx as? Activity)?.window ?: return@SideEffect
        if (secure) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    AssistantTheme(accentName = s?.accent ?: "Aurora", mode = s?.themeMode ?: "Black", lang = s?.appLang ?: "en", layout = s?.design ?: "Mihrab") {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            when {
                s == null -> Unit
                s.lockEnabled && !unlocked -> GlassBackdrop { LockScreen { vm.unlock() } }
                !s.onboarded -> GlassBackdrop { OnboardingScreen(vm, s) { vm.finishOnboarding() } }
                else -> MainShell(vm, s)
            }
        }
    }
}

@Composable
private fun MainShell(vm: AssistantViewModel, s: AppSettings) {
    val screen by vm.screen.collectAsStateWithLifecycle()
    val voice by vm.voice.collectAsStateWithLifecycle()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val speaker = rememberSpeaker()
    val active by AlarmService.state.collectAsStateWithLifecycle()
    val ctx = LocalContext.current

    var listening by remember { mutableStateOf(false) }
    var canListen by remember { mutableStateOf(true) }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        canListen = granted
        listening = true
        if (!granted) vm.toast("Microphone is off, so you can type commands instead.")
    }
    fun openAssistant() {
        val ok = ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (ok) { canListen = true; listening = true } else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    LaunchedEffect(s.appLang) { vm.messages.collect { snackbar.showSnackbar(Strings.tr(s.appLang, it)) } }
    BackHandler(enabled = screen != Screen.Home && drawerState.isClosed) { vm.go(Screen.Home) }

    // Read the assistant's answer aloud (if enabled).
    val answer = voice?.answer
    LaunchedEffect(answer) {
        if (answer != null && s.voiceReply && voice?.command !is VoiceCommand.Help) speaker.speak(answer)
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            // The menu fills the whole screen: a calm gradient, the round crescent emblem and big tiles.
            val screenWidth = LocalConfiguration.current.screenWidthDp.dp
            val g = ThemeGradient
            ModalDrawerSheet(
                modifier = Modifier.requiredWidth(screenWidth).fillMaxHeight(),
                drawerShape = RectangleShape, drawerContainerColor = Color.Transparent, windowInsets = WindowInsets(0, 0, 0, 0)
            ) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
                    .background(Brush.verticalGradient(listOf(g.c1.copy(alpha = .22f), Color.Transparent, g.c2.copy(alpha = .16f))))) {
                    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                        .verticalScroll(rememberScrollState()).padding(horizontal = 22.dp)) {
                        Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 22.dp), verticalAlignment = Alignment.CenterVertically) {
                            CrescentBadge(58.dp)
                            Column(Modifier.padding(start = 14.dp).weight(1f)) {
                                GradientText("Tampo", fontSize = 28)
                                Text("By UmerAsif", color = MaterialTheme.colorScheme.primary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                            IconButton(onClick = { scope.launch { drawerState.close() } }) {
                                Icon(Icons.Default.Close, "Close menu", modifier = Modifier.size(26.dp))
                            }
                        }
                        Screen.entries.chunked(2).forEach { pair ->
                            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                pair.forEach { sc ->
                                    val selected = sc == screen
                                    Column(
                                        Modifier.weight(1f).clip(RoundedCornerShape(22.dp))
                                            .background(if (selected) Brush.linearGradient(listOf(g.deep1, g.deep2))
                                                else Brush.linearGradient(listOf(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.surface)))
                                            .clickable { vm.go(sc); scope.launch { drawerState.close() } }
                                            .heightIn(min = 104.dp).padding(16.dp),
                                        verticalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Icon(sc.icon, null, modifier = Modifier.size(28.dp),
                                            tint = if (selected) Color.White else MaterialTheme.colorScheme.primary)
                                        Text(sc.label, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                                            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface)
                                    }
                                }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                        Spacer(Modifier.height(24.dp))
                    }
                }
            }
        }
    ) {
        GlassBackdrop {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
                Column(Modifier.fillMaxWidth().statusBarsPadding()) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(Icons.Default.Menu, "Open menu", modifier = Modifier.size(23.dp))
                        }
                        Spacer(Modifier.width(4.dp))
                        GradientText("Tampo", fontSize = 25, modifier = Modifier.weight(1f))
                        if (screen != Screen.Notes) Box(
                            Modifier.padding(horizontal = 6.dp).size(40.dp).clip(CircleShape)
                                .background(Brush.linearGradient(listOf(ThemeGradient.c1, ThemeGradient.c2)))
                                .clickable(role = Role.Button, onClickLabel = "Talk to Tampo") { openAssistant() },
                            contentAlignment = Alignment.Center
                        ) { Icon(Icons.Default.Mic, "Voice commands", tint = Color.White, modifier = Modifier.size(22.dp)) }
                        IconButton(onClick = { vm.go(Screen.Settings) }) {
                            Icon(Icons.Default.Tune, "Settings", modifier = Modifier.size(23.dp))
                        }
                    }
                    active?.let { alarm ->
                        Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.primaryContainer)
                            .clickable { ctx.startActivity(Intent(ctx, com.personal.assistant.notify.AlarmActivity::class.java)) }
                            .padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Screen.Reminders.icon, null)
                            Text(alarm.title, Modifier.padding(start = 12.dp).weight(1f), fontWeight = FontWeight.SemiBold)
                            TextButton(onClick = { AlarmService.stop(ctx) }) { Text("Stop") }
                        }
                    }
                }
            },
            bottomBar = {
                val orbit = design == Design.Orbit
                val shape = RoundedCornerShape(if (orbit) 32.dp else 0.dp)
                Column(Modifier.fillMaxWidth().navigationBarsPadding()
                    .padding(horizontal = if (orbit) 14.dp else 0.dp, vertical = if (orbit) 8.dp else 0.dp)
                    .clip(shape).background(MaterialTheme.colorScheme.surface)) {
                    if (!orbit) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(Modifier.fillMaxWidth().padding(horizontal = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        listOf(Screen.Home, Screen.Prayer, Screen.Tasks, Screen.Reminders, Screen.Notes).forEach { sc ->
                            val selected = sc == screen
                            val tint = if (selected) MaterialTheme.colorScheme.primary else Muted
                            Column(Modifier.weight(1f).selectable(selected = selected, role = Role.Tab, onClick = { vm.go(sc) })
                                .padding(vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(Modifier.size(49.dp, 30.dp)
                                    .clip(RoundedCornerShape(if (design == Design.Agenda) 8.dp else 18.dp))
                                    .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent),
                                    contentAlignment = Alignment.Center) {
                                    Icon(sc.icon, null, tint = tint, modifier = Modifier.size(21.dp))
                                }
                                Text(sc.short, color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    fontSize = 11.sp, lineHeight = 15.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
                            }
                        }
                    }
                }
            }
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
                Box(Modifier.widthIn(max = 760.dp).fillMaxSize()) {
                when (screen) {
                    Screen.Home -> HomeScreen(vm, s)
                    Screen.Tasks -> TasksScreen(vm)
                    Screen.Habits -> HabitsScreen(vm)
                    Screen.Notes -> NotesScreen(vm)
                    Screen.Reminders -> RemindersScreen(vm)
                    Screen.Prayer -> PrayerScreen(vm)
                    Screen.Tasbih -> TasbihScreen(vm)
                    Screen.Settings -> SettingsScreen(vm)
                }
                }
            }
        }
        } // GlassBackdrop
    }

    if (listening) {
        ListeningDialog(
            lang = Langs.speech(s.appLang), canListen = canListen,
            onResult = { text -> listening = false; vm.onSpeech(text) },
            onDismiss = { listening = false }
        )
    }

    voice?.let { p ->
        VoiceDialog(
            p, notificationsOk = vm.notificationsOk(),
            onConfirm = { text -> vm.confirmVoice(text); if (s.voiceReply) speaker.speak("Done") },
            onAskAgain = { vm.dismissVoice(); openAssistant() },
            onDismiss = { vm.dismissVoice() }
        )
    }
}
