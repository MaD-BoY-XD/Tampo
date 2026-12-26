package com.personal.assistant

import com.personal.assistant.data.*
import com.personal.assistant.notify.ReminderScheduler
import com.personal.assistant.prayer.*
import com.personal.assistant.voice.VoiceCommand
import com.personal.assistant.voice.VoiceCommands
import java.time.*
import org.junit.Assert.*
import org.junit.Test

class PlannerTest {
    private val s = AppSettings()
    private val date = LocalDate.of(2026, 1, 16)
    private fun ms(hour: Int, minute: Int) = date.atTime(hour, minute).atZone(PrayerService.zone(s)).toInstant().toEpochMilli()

    @Test fun fivePrayersInOrder() {
        PrayerMethod.entries.forEach { method ->
            val day = PrayerService.day(s.copy(method = method.name), date)
            assertEquals(6, day.size)
            assertTrue(day.values.zipWithNext().all { (a,b) -> a < b })
        }
    }

    @Test fun sunriseIsNotAnAlarm() {
        assertEquals(Prayer.DHUHR, PrayerService.next(s, ms(6, 45)).first)
        assertEquals(date.plusDays(1), PrayerService.next(s, ms(23, 59)).second.toLocalDate())
    }

    @Test fun correctionsAndAsr() {
        val day = PrayerService.day(s, date)
        assertEquals(day.getValue(Prayer.FAJR).minusMinutes(7),
            PrayerService.day(s.copy(prayerOffsets = listOf(-7,0,0,0,0,0)), date)[Prayer.FAJR])
        assertTrue(day.getValue(Prayer.ASR) > PrayerService.day(s.copy(hanafi = false), date).getValue(Prayer.ASR))
    }

    @Test fun localPrayerTimeSurvivesClockChange() {
        val london = s.copy(lat = 51.5072, lng = -0.1276, tzId = "Europe/London")
        for (day in listOf(LocalDate.of(2026,3,29), LocalDate.of(2026,10,25))) {
            fun noon(d: LocalDate) = PrayerService.day(london, d).getValue(Prayer.DHUHR).toLocalTime()
            assertTrue(Duration.between(noon(day), noon(day.plusDays(1))).abs().toMinutes() <= 2)
        }
    }

    @Test fun jummahReplacesFridayOnly() {
        val settings = s.copy(jamatMask = 2, jummahMinutes = 14 * 60)
        assertEquals(14, Jamat.next(settings, ms(13, 59))!!.second.hour)
        assertEquals(13, Jamat.next(settings, ms(14, 0))!!.second.hour)
        assertNull(Jamat.next(s, ms(0, 0)))
    }

    @Test fun missedPrayerWindowAndMakeup() {
        val track = s.copy(qazaSince = ms(6, 30))
        val key = date.toEpochDay() to 0
        assertTrue(Qaza.missed(track, ms(6, 31)).isEmpty())
        assertEquals(listOf(key), Qaza.missed(track, ms(10, 0)))
        assertTrue(Qaza.missed(track.copy(qazaDone = setOf("${date.toEpochDay()}:0")), ms(10,0)).isEmpty())
    }

    @Test fun repeatIsStrictlyInFuture() {
        val start = ms(9, 0)
        assertEquals(start + 7 * 86_400_000L, ReminderScheduler.nextOccurrence(start, 2, start))
        assertEquals(start + 4 * 86_400_000L, ReminderScheduler.nextOccurrence(start, 1, start + 3 * 86_400_000L))
    }

    @Test fun veryOldRestoredReminderCannotLoop() {
        val start = ms(9, 0)
        assertTrue(ReminderScheduler.nextOccurrence(0, 1, start) > start)
    }

    @Test fun habitWeekdayMask() {
        val habit = HabitEntity(name = SecretBox(""), daysMask = 16)
        assertTrue(habit.isScheduled(date.toEpochDay()))
        assertFalse(habit.isScheduled(date.plusDays(1).toEpochDay()))
    }

    @Test fun voiceRequestPreviews() {
        assertTrue(VoiceCommands.parse("add task call Ali tomorrow at 5 pm") is VoiceCommand.AddTask)
        assertTrue(VoiceCommands.parse("remind me to drink water every day at 9 am") is VoiceCommand.AddReminder)
        assertTrue(VoiceCommands.parse("add habit read Quran") is VoiceCommand.AddHabit)
        assertTrue(VoiceCommands.parse("save note read chapter four") is VoiceCommand.AddNote)
        assertEquals(VoiceCommand.SetJamat(Prayer.FAJR, 330), VoiceCommands.parse("set Fajr jamat at 5:30"))
    }
}
