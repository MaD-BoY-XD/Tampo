package com.personal.assistant.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import com.personal.assistant.data.Keys
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** A simple tasbih counter. Tap the big circle to count; the number is remembered. Target 0 means no target. */
@Composable
fun TasbihScreen(vm: AssistantViewModel) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val saved = settings ?: return
    val count = saved.tasbihCount
    val target = saved.tasbihTarget
    val haptic = LocalHapticFeedback.current

    val inRound = if (target > 0) count % target else count
    val rounds = if (target > 0) count / target else 0
    val fraction = if (target > 0) inRound.toFloat() / target else 0f

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        ScreenHeader("Tasbih", "Tap the circle to count. Your count is saved.")
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            Box(Modifier.size(300.dp), contentAlignment = Alignment.Center) {
                ProgressRing(fraction, "", size = 300.dp)
                Box(
                    Modifier.size(228.dp).clip(CircleShape).background(ThemeGradient.hero)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            vm.countTasbih()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(inRound.toString(), color = Color.White, fontSize = 72.sp, fontWeight = FontWeight.ExtraBold)
                        Text(if (target > 0) "of $target" else "no target", color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp)
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "Total $count" + if (target > 0) " · $rounds round${if (rounds == 1) "" else "s"}" else "",
            color = Muted, modifier = Modifier.fillMaxWidth(), fontSize = 14.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        SectionTitle("Target")
        ChipRow {
            listOf(33 to "33", 99 to "99", 100 to "100", 313 to "313", 0 to "No target").forEach { (t, label) ->
                SelectChip(label, target == t, { vm.setSetting(Keys.TASBIH_TARGET, t) })
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = { vm.countTasbih(-1) }) { Text("Undo one") }
            OutlinedButton(onClick = { vm.setSetting(Keys.TASBIH_COUNT, 0) }) { Text("Reset") }
        }
        Spacer(Modifier.height(100.dp))
    }
}
