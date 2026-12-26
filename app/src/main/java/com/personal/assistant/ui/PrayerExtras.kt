package com.personal.assistant.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.assistant.data.AppSettings
import com.personal.assistant.prayer.Jamat
import com.personal.assistant.prayer.Qaza
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Missed prayers: a prayer counts as missed when its time has ended and it was never ticked. */
@Composable
fun QazaSection(vm: AssistantViewModel, s: AppSettings, now: Long) {
    val missed = remember(
        s.prayed, s.qazaDone, s.qazaSince, s.lat, s.lng, s.tzId, s.method, s.hanafi, s.prayerOffsets, now / 60_000
    ) { Qaza.missed(s, now) }
    val fmt = remember(s.appLang) { DateTimeFormatter.ofPattern("EEE, d MMM", Langs.locale(s.appLang)) }

    SectionTitle("Missed prayers (Qaza)")
    AppCard {
        if (missed.isEmpty()) {
            Text("No missed prayers", fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
            Text(
                "A prayer counts as missed when its time ends and it was not ticked. Tick each prayer on time and nothing appears here.",
                color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp)
            )
        } else {
            Text("${missed.size} to make up", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = MaterialTheme.colorScheme.error)
            Text("Tap Done after you pray each one.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
            Spacer(Modifier.height(6.dp))
            missed.take(12).forEach { (day, idx) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(Jamat.prayers[idx].label, fontWeight = FontWeight.SemiBold)
                        Text(LocalDate.ofEpochDay(day).format(fmt), color = Muted, fontSize = 12.sp)
                    }
                    OutlinedButton(onClick = { vm.markQazaDone(day, idx) }) { Text("Done") }
                }
            }
            if (missed.size > 12) Text("and ${missed.size - 12} more", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
            Text(
                "Prayed it on time but forgot to tick? Tap Done and it is cleared.",
                color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}

/** Moon sighting differs from place to place, so the Hijri date can be moved by a day. */
@Composable
fun HijriAdjustRow(vm: AssistantViewModel, s: AppSettings, now: Long) {
    SectionTitle("Hijri date")
    AppCard {
        Text(Fmt.prayerDate(now, s), fontWeight = FontWeight.SemiBold)
        Text(
            "Moon sighting can differ by a day between countries. Shift the Hijri date to match your local announcement.",
            color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp, bottom = 10.dp)
        )
        ChipRow {
            listOf(-1 to "1 day earlier", 0 to "As calculated", 1 to "1 day later", 2 to "2 days later").forEach { (v, label) ->
                SelectChip(label, s.hijriAdjust == v, { vm.setHijriAdjust(v) })
            }
        }
    }
}
