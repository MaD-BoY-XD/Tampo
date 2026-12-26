package com.personal.assistant.notify

import android.os.Build
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.platform.LocalConfiguration
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.personal.assistant.ui.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.assistant.data.AppSettings
import com.personal.assistant.data.SettingsStore
import com.personal.assistant.ui.AssistantTheme
import com.personal.assistant.ui.Fmt
import com.personal.assistant.ui.ThemeGradient
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * The full-screen alarm: shows over the lock screen, turns the screen on, keeps it awake,
 * and can only be closed by swiping up (or Snooze). Back is disabled on purpose.
 */
class AlarmActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge()
        if (AlarmService.state.value == null) { finish(); return }

        setContent {
            val settings by remember { SettingsStore(applicationContext).flow }.collectAsState(initial = AppSettings())
            val info by AlarmService.state.collectAsState()
            LaunchedEffect(info) { if (info == null) finish() } // alarm stopped elsewhere (timeout, notification Stop)
            BackHandler { /* the alarm must be dismissed with the swipe */ }
            AssistantTheme(accentName = settings.accent, mode = "Black", lang = settings.appLang, layout = settings.design) {
                info?.let { i ->
                    AlarmScreen(
                        info = i,
                        hijriAdjust = settings.hijriAdjust,
                        lang = settings.appLang,
                        onDismiss = { AlarmService.stop(applicationContext); finish() },
                        onSnooze = { AlarmService.snooze(applicationContext, i.reminderId, i.index); finish() }
                    )
                }
            }
        }
    }
}

@Composable
internal fun AlarmScreen(info: AlarmInfo, hijriAdjust: Int, lang: String, onDismiss: () -> Unit, onSnooze: () -> Unit) {
    val now by com.personal.assistant.ui.rememberNow(1000)

    val pulse by rememberInfiniteTransition(label = "ring").animateFloat(
        0f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "ring"
    )
    val g = ThemeGradient
    val compact = LocalConfiguration.current.screenHeightDp < 680
    val trackHeight = if (compact) 114.dp else 150.dp
    val maxPx = with(LocalDensity.current) { (trackHeight - 64.dp).toPx() }
    var offsetY by remember { mutableFloatStateOf(0f) }

    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .background(Brush.verticalGradient(listOf(g.deep1.copy(alpha = 0.55f), Color.Transparent, g.deep2.copy(alpha = 0.35f))))
    ) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(if (compact) 14.dp else 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(if (compact) 4.dp else 24.dp))
            Text(Fmt.time(now), color = Color.White, fontSize = if (compact) 38.sp else 52.sp, fontWeight = FontWeight.Light, letterSpacing = (-2).sp)
            Text(Fmt.fullDate(now, hijriAdjust, lang), color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp, textAlign = TextAlign.Center)

            Spacer(Modifier.weight(1f))
            if (!compact) Box(Modifier.size(150.dp), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(150.dp).graphicsLayer { val sc = 0.8f + pulse * 0.2f; scaleX = sc; scaleY = sc; alpha = 0.3f }
                        .clip(CircleShape).background(g.bright)
                )
                Box(Modifier.size(96.dp).clip(CircleShape).background(g.hero), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Alarm, null, tint = Color.White, modifier = Modifier.size(46.dp))
                }
            }
            Spacer(Modifier.height(if (compact) 6.dp else 26.dp))
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Color.White.copy(alpha = 0.08f))
                    .border(BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)), RoundedCornerShape(28.dp)).padding(horizontal = 20.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(info.title, color = Color.White.copy(alpha = 0.75f), fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Text(
                    info.text, color = Color.White, fontSize = if (compact) 18.sp else 24.sp, fontWeight = FontWeight.Bold,
                    maxLines = if (compact) 2 else 4, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp)
                )
            }
            Spacer(Modifier.weight(1f))

            if (info.reminderId >= 0 || info.index >= 0) {
                Box(
                    Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.12f))
                        .border(BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)), RoundedCornerShape(50))
                        .clickable(onClick = onSnooze).padding(horizontal = 28.dp, vertical = 14.dp)
                ) { Text(if (info.reminderId >= 0) "Snooze 10 minutes" else "Snooze 5 minutes", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium) }
                Spacer(Modifier.height(8.dp))
            }

            // swipe-up track
            Box(
                Modifier.fillMaxWidth().height(trackHeight).clip(RoundedCornerShape(40.dp))
                    .background(Color.White.copy(alpha = 0.10f))
                    .border(BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)), RoundedCornerShape(40.dp)),
                contentAlignment = Alignment.BottomCenter
            ) {
                Column(Modifier.align(Alignment.TopCenter).padding(top = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Swipe up to dismiss", color = Color.White.copy(alpha = 0.75f), fontSize = 13.sp)
                    Icon(Icons.Default.KeyboardArrowUp, null, tint = Color.White.copy(alpha = 0.5f))
                }
                Box(
                    Modifier.padding(bottom = 10.dp)
                        .offset { IntOffset(0, offsetY.roundToInt()) }
                        .size(64.dp).clip(CircleShape).background(g.hero)
                        .semantics { onClick("Stop") { onDismiss(); true } }
                        .draggable(
                            orientation = Orientation.Vertical,
                            state = rememberDraggableState { d -> offsetY = (offsetY + d).coerceIn(-maxPx, 0f) },
                            onDragStopped = { if (offsetY <= -maxPx * 0.7f) onDismiss() else offsetY = 0f }
                        ),
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Default.KeyboardArrowUp, "Swipe up to dismiss the alarm", tint = Color.White, modifier = Modifier.size(34.dp)) }
            }
        }
    }
}
