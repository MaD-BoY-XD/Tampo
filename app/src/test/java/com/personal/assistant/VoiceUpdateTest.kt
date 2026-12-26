package com.personal.assistant

import com.personal.assistant.prayer.Prayer
import com.personal.assistant.voice.VoiceCommand
import com.personal.assistant.voice.VoiceCommands
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The voice commands added in 4.1: prayed, Qibla, Hijri date and today's prayers. */
class VoiceUpdateTest {
    @Test fun markPrayed() {
        assertEquals(VoiceCommand.MarkPrayed(Prayer.FAJR), VoiceCommands.parse("I prayed Fajr"))
        assertEquals(VoiceCommand.MarkPrayed(Prayer.ASR), VoiceCommands.parse("mark Asr as prayed"))
        assertEquals(VoiceCommand.MarkPrayed(Prayer.FAJR), VoiceCommands.parse("فجر کی نماز پڑھ لی"))
    }

    @Test fun qiblaAndHijri() {
        assertEquals(VoiceCommand.Qibla, VoiceCommands.parse("which way is Qibla"))
        assertEquals(VoiceCommand.Qibla, VoiceCommands.parse("قبلہ کدھر ہے"))
        assertEquals(VoiceCommand.HijriDate, VoiceCommands.parse("what is the Hijri date"))
        assertEquals(VoiceCommand.WhatDate, VoiceCommands.parse("what is the date"))
    }

    @Test fun prayersToday() {
        assertEquals(VoiceCommand.PrayedToday, VoiceCommands.parse("how many prayers did I pray today"))
        // asking for the next prayer must still work
        assertEquals(VoiceCommand.NextPrayer, VoiceCommands.parse("what is my next prayer"))
        assertTrue(VoiceCommands.parse("what time is Asr") is VoiceCommand.PrayerTime)
    }
}
