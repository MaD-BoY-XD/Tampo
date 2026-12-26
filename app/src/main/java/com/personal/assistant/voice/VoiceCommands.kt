package com.personal.assistant.voice

import com.personal.assistant.prayer.Prayer
import com.personal.assistant.ui.Screen
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import java.util.Locale

sealed interface VoiceCommand {
    data class Navigate(val screen: Screen) : VoiceCommand
    data class AddTask(val title: String, val dueAt: Long? = null, val priority: Int = 1) : VoiceCommand
    data class AddNote(val body: String) : VoiceCommand
    data class AddReminder(val title: String, val at: Long, val repeat: Int = 0) : VoiceCommand
    data class AddHabit(val name: String) : VoiceCommand
    data class CompleteTask(val query: String) : VoiceCommand
    data class CompleteHabit(val query: String) : VoiceCommand
    data class SetJamat(val prayer: Prayer, val minutes: Int) : VoiceCommand
    data class PrayerTime(val prayer: Prayer) : VoiceCommand
    data class JamatTime(val prayer: Prayer) : VoiceCommand
    data object NextPrayer : VoiceCommand
    data class MarkPrayed(val prayer: Prayer) : VoiceCommand
    data object PrayedToday : VoiceCommand
    data object HijriDate : VoiceCommand
    data object Qibla : VoiceCommand
    data object NextJamat : VoiceCommand
    data object NextReminder : VoiceCommand
    data object TodayTasks : VoiceCommand
    data object HabitsStatus : VoiceCommand
    data object WhatTime : VoiceCommand
    data object WhatDate : VoiceCommand
    data object Greeting : VoiceCommand
    data object Help : VoiceCommand
    data class Unknown(val hint: String) : VoiceCommand
}

/**
 * Turns recognised speech into a command. Works on plain text so it can be tested without a phone.
 * Anything that CHANGES data (add / complete / set jamat) is returned as a command the UI must
 * show as a preview and wait for the user to confirm.
 */
object VoiceCommands {

    const val HELP = "Try: “add task call Ali tomorrow at 5 pm”, “remind me to drink water every day at 9 am”, " +
        "“set Fajr jamat at 5:30”, “what is my next jamat”, “what time is Asr”, “I prayed Dhuhr”, " +
        "“how many prayers today”, “which way is Qibla”, “what is the Hijri date”, “mark buy milk as done”, " +
        "“add habit read Quran”, “save note …”, “how many tasks do I have”, or “open prayer”. Urdu and Roman Urdu work too."

    private val screens = listOf(
        "habit" to Screen.Habits, "task" to Screen.Tasks, "to do" to Screen.Tasks, "note" to Screen.Notes,
        "idea" to Screen.Notes, "reminder" to Screen.Reminders, "alarm" to Screen.Reminders,
        "tasbih" to Screen.Tasbih, "prayer" to Screen.Prayer, "namaz" to Screen.Prayer, "jamat" to Screen.Prayer, "jamaat" to Screen.Prayer,
        "calendar" to Screen.Prayer, "compass" to Screen.Prayer, "setting" to Screen.Settings, "home" to Screen.Home
    )

    private val prayerNames = listOf(
        Regex("""\b(?:fajr|fajar|fajer|fujr)\b""") to Prayer.FAJR,
        Regex("""\b(?:dhuhr|zuhr|zohar|duhr|zuhur|dhuhur|zohr|dhur)\b""") to Prayer.DHUHR,
        Regex("""\b(?:asr|asar|aser)\b""") to Prayer.ASR,
        Regex("""\b(?:maghrib|magrib|maghreb|magreb|maghrab)\b""") to Prayer.MAGHRIB,
        Regex("""\b(?:isha|esha|ishaa|isha'a)\b""") to Prayer.ISHA
    )
    private val jamatWords = listOf("jamat", "jamaat", "jamaah", "jama'at", "jamath", "jammat", "jamat's", "congregation")

    private fun prayerIn(t: String): Prayer? = prayerNames.firstOrNull { it.first.containsMatchIn(t) }?.second
    private fun hasJamat(t: String) = jamatWords.any { t.contains(it) }

    // ---------- number words (only in time-like places, so "buy one milk" stays as it is) ----------
    private val numberWords = mapOf(
        "zero" to 0, "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7,
        "eight" to 8, "nine" to 9, "ten" to 10, "eleven" to 11, "twelve" to 12, "thirteen" to 13, "fourteen" to 14,
        "fifteen" to 15, "sixteen" to 16, "seventeen" to 17, "eighteen" to 18, "nineteen" to 19, "twenty" to 20,
        "thirty" to 30, "forty" to 40, "fifty" to 50, "sixty" to 60
    )
    private val numAlt = numberWords.keys.joinToString("|")
    private val onesAlt = "one|two|three|four|five|six|seven|eight|nine"
    private val numCtx = Regex("""\b(in|after|at|for)\s+($numAlt)(?:[\s-]($onesAlt))?\b""")

    // ---------- Urdu (اردو) and Roman Urdu: translated into the English command words the parser knows ----------
    private fun rx(p: String) = Regex(p)
    private val urduRules: List<Pair<Regex, String>> = listOf(
        // times first
        rx("""(\d{1,2}(?::\d{2})?)\s*بجے""") to "at $1",
        rx("""(\d{1,2}(?::\d{2})?)\s*baj(?:e|ay)\b""") to "at $1",
        rx("""(\d+)\s*منٹ\s*(?:میں|بعد)""") to "in $1 minutes",
        rx("""(\d+)\s*(?:minute|min|mint)\w*\s*(?:mein|me|baad|bad)\b""") to "in $1 minutes",
        rx("""(\d+)\s*گھنٹ[ےہ]?\s*(?:میں|بعد)""") to "in $1 hours",
        rx("""(\d+)\s*ghant\w*\s*(?:mein|me|baad|bad)\b""") to "in $1 hours",
        rx("""آدھے\s*گھنٹے\s*(?:میں|بعد)""") to "in 30 minutes",
        rx("""ایک\s*گھنٹے\s*(?:میں|بعد)""") to "in 1 hour",
        // commands (markers are moved to the front afterwards)
        rx("""(?:مجھے\s*)?یاد\s*(?:دلاؤ|دلانا|دلادو|دلا\s*دو|دلائیں)|yaad\s*(?:dilao|dila\s*do|dilana|karwa\s*do|dilaana)""") to " §remind ",
        rx("""(?:ٹاسک|کام)\s*(?:شامل\s*کرو|جوڑو|بناؤ|لکھو|ایڈ\s*کرو)|نیا\s*(?:ٹاسک|کام)|(?:kaam|task)\s*(?:add|jodo|shamil)\s*(?:karo)?|naya\s*(?:kaam|task)""") to " §addtask ",
        rx("""نوٹ\s*(?:لکھو|محفوظ\s*کرو|سیو\s*کرو|بناؤ)|note\s*(?:likho|save\s*karo|add\s*karo)""") to " §note ",
        rx("""عادت\s*(?:شامل\s*کرو|بناؤ|جوڑو)|habit\s*(?:add|shamil)\s*karo""") to " §habit ",
        rx("""سیٹ\s*کرو|لگا\s*دو|لگاؤ|بدلو|تبدیل\s*کرو|set\s*karo|laga\s*do|lagao""") to " §set ",
        rx("""مکمل\s*کرو|ہو\s*گیا|مکمل""") to " §done ",
        // words
        rx("""پرسوں|\bparson\b""") to " day after tomorrow ",
        rx("""کل|\bkal\b""") to " tomorrow ",
        rx("""آج|\baaj\b""") to " today ",
        rx("""صبح|\bsubah\b""") to " morning ",
        rx("""دوپہر|\bdopahar\b""") to " afternoon ",
        rx("""شام|\bshaam\b""") to " evening ",
        rx("""رات|\braat\b""") to " night ",
        rx("""روزانہ|ہر\s*روز|\broz(?:ana)?\b""") to " daily ",
        rx("""ہر\s*ہفتے|ہفتہ\s*وار""") to " weekly ",
        rx("""فجر""") to " fajr ",
        rx("""ظہر""") to " dhuhr ",
        rx("""عصر""") to " asr ",
        rx("""مغرب""") to " maghrib ",
        rx("""عشاء|عشا""") to " isha ",
        rx("""جماعت""") to " jamat ",
        rx("""نماز""") to " namaz ",
        rx("""اگلی|اگلا|\bagl[ie]\b|\bagla\b""") to " next ",
        rx("""\bکب\b|\bkab\b""") to " when ",
        rx("""کیا\s*وقت|وقت\s*کیا|کتنے\s*بجے|kya\s*waqt|waqt\s*kya""") to " what time ",
        rx("""تاریخ""") to " date ",
        rx("""تسبیح""") to " tasbih ",
        rx("""عادات|عادت""") to " habit ",
        rx("""نوٹ""") to " note ",
        rx("""ٹاسک|کام""") to " task ",
        rx("""یاد\s*دہانی|ریمائنڈر""") to " reminder ",
        rx("""ترتیبات|سیٹنگ""") to " settings ",
        rx("""کھولو|کھولیں|دکھاؤ|دکھائیں|\bkholo\b|\bkhol\s*do\b|\bdikhao\b""") to " open ",
        rx("""مدد|\bmadad\b""") to " help ",
        rx("""قبلہ|\bq?ibla\b|\bkibla\b""") to " qibla ",
        rx("""ہجری|\bhijri\b""") to " hijri ",
        rx("""پڑھ\s*لی(?:\s*ہے)?|پڑھ\s*لیا|\bp(?:a|ah)rh\s*li(?:ya)?\b|\bpadh\s*li(?:ya)?\b""") to " prayed ",
        rx("""السلام\s*علیکم|سلام""") to " salam "
    )

    private fun translate(raw: String): String {
        val sb = StringBuilder()
        for (c in raw.trim()) sb.append(
            when (c) {
                in '۰'..'۹' -> '0' + (c - '۰')
                in '٠'..'٩' -> '0' + (c - '٠')
                else -> c
            }
        )
        var t = sb.toString().lowercase(Locale.ROOT)
        for ((re, rep) in urduRules) t = re.replace(t, rep)
        val markers = listOf("§remind" to "remind me to ", "§addtask" to "add task ", "§note" to "save note ", "§habit" to "add habit ", "§set" to "set ")
        for ((m, prefix) in markers) {
            if (t.contains(m)) { t = prefix + t.replace(m, " "); break }
        }
        if (t.contains("§done")) t = "mark " + t.replace("§done", " ") + " as done"
        return t.replace("§", " ")
    }

    private fun normalize(raw0: String): String {
        val raw = translate(raw0)
        var t = raw.trim().lowercase(Locale.ROOT).replace('’', '\'').replace('‘', '\'')
        t = t.trimEnd('.', '!', '?', ' ', ',')
        t = t.replace("a quarter of an hour", "15 minutes").replace("quarter of an hour", "15 minutes")
            .replace("half an hour", "30 minutes").replace("half hour", "30 minutes")
            .replace("an hour and a half", "90 minutes")
            .replace(Regex("""\ban hour\b"""), "1 hour").replace(Regex("""\ba minute\b"""), "1 minute")
            .replace("a couple of minutes", "2 minutes").replace("couple of hours", "2 hours")
        t = numCtx.replace(t) { m ->
            val a = numberWords.getValue(m.groupValues[2])
            val b = if (a >= 20) m.groupValues[3].takeIf { it.isNotEmpty() }?.let { numberWords.getValue(it) } ?: 0 else 0
            "${m.groupValues[1]} ${a + b}"
        }
        return t.replace("o'clock", " ").replace("oclock", " ").replace(Regex("\\s+"), " ").trim()
    }

    // ---------- clock times ----------
    private class Clock(val range: IntRange, val hour: Int, val minute: Int, val ap: String)

    private val clockWithWord = Regex("""\b(?:at|by|around|for) (\d{1,2})(?:[:.](\d{2}))? ?(?:([ap])\.? ?m\.?)?(?=\s|$|,)""")
    private val clockWithAmPm = Regex("""\b(\d{1,2})(?:[:.](\d{2}))? ?([ap])\.? ?m\.?(?=\s|$|,)""")
    private val clockColon = Regex("""\b(\d{1,2}):(\d{2})()(?=\s|$|,)""")

    private fun findClock(s: String): Clock? {
        for (re in listOf(clockWithWord, clockWithAmPm, clockColon)) {
            val m = re.find(s) ?: continue
            val h = m.groupValues[1].toInt()
            val min = m.groupValues[2].ifEmpty { "0" }.toInt()
            if (min > 59 || h > 24) continue
            return Clock(m.range, h, min, m.groupValues[3])
        }
        return null
    }

    // ---------- "when" parsing for reminders and task due dates ----------
    class When(val at: Long, val rest: String, val repeat: Int)

    private fun clean(s: String): String {
        var r = s.replace(Regex("\\s+"), " ").trim().trim(',', '.')
        val edge = "to|on|at|for|and|by|in|about|that|then|every|this|next"
        r = r.replace(Regex("^($edge)\\s+"), "").replace(Regex("\\s+($edge)$"), "")
        return r.trim()
    }

    private val weekdays = mapOf(
        "monday" to DayOfWeek.MONDAY, "tuesday" to DayOfWeek.TUESDAY, "wednesday" to DayOfWeek.WEDNESDAY,
        "thursday" to DayOfWeek.THURSDAY, "friday" to DayOfWeek.FRIDAY, "saturday" to DayOfWeek.SATURDAY,
        "sunday" to DayOfWeek.SUNDAY
    )

    fun extractWhen(input: String, nowMs: Long): When? {
        val zone = ZoneId.systemDefault()
        val now = LocalDateTime.ofInstant(Instant.ofEpochMilli(nowMs), zone)
        var s = " $input "
        var repeat = 0
        var matched = false

        // repeat words
        Regex("""\b(?:every ?day|daily|each day)\b""").find(s)?.let { repeat = 1; matched = true; s = s.replaceFirst(it.value, " ") }
        Regex("""\b(?:every ?week|weekly|each week)\b""").find(s)?.let { repeat = 2; matched = true; s = s.replaceFirst(it.value, " ") }

        // relative: in 10 minutes / after 2 hours / in 3 days
        Regex("""\b(?:in|after|within) (\d{1,3}) ?(minutes?|mins?|hours?|hrs?|days?)\b""").find(s)?.let { m ->
            val n = m.groupValues[1].toLong()
            val unit = m.groupValues[2]
            val ms = when {
                unit.startsWith("m") -> n * 60_000L
                unit.startsWith("h") -> n * 3_600_000L
                else -> n * 86_400_000L
            }
            return When(nowMs + ms, clean(s.replaceFirst(m.value, " ")), repeat)
        }

        // day words
        var date: LocalDate = now.toLocalDate()
        var dayGiven = false
        var weekdayGiven: DayOfWeek? = null
        when {
            Regex("""\bday after tomorrow\b""").containsMatchIn(s) -> {
                date = date.plusDays(2); dayGiven = true; matched = true; s = s.replaceFirst("day after tomorrow", " ")
            }
            Regex("""\btomorrow\b""").containsMatchIn(s) -> {
                date = date.plusDays(1); dayGiven = true; matched = true; s = s.replaceFirst("tomorrow", " ")
            }
            Regex("""\b(?:today|tonight)\b""").containsMatchIn(s) -> matched = true
        }
        val tonight = Regex("""\btonight\b""").containsMatchIn(s)
        s = s.replace(Regex("""\b(?:today|tonight)\b"""), " ")
        if (!dayGiven) {
            Regex("""\b(?:on |next |this |every )?(monday|tuesday|wednesday|thursday|friday|saturday|sunday)\b""").find(s)?.let { m ->
                weekdayGiven = weekdays.getValue(m.groupValues[1])
                date = date.with(TemporalAdjusters.nextOrSame(weekdayGiven!!))
                if (m.value.trim().startsWith("every")) repeat = 2
                dayGiven = true; matched = true
                s = s.replaceFirst(m.value, " ")
            }
        }

        // part of day
        var partHour: Int? = null
        var pm = tonight
        Regex("""\b(?:in the |this )?(morning|afternoon|evening|night|noon)\b""").find(s)?.let { m ->
            partHour = when (m.groupValues[1]) { "morning" -> 8; "afternoon" -> 15; "evening" -> 18; "night" -> 21; else -> 12 }
            if (m.groupValues[1] in listOf("afternoon", "evening", "night")) pm = true
            matched = true
            s = s.replaceFirst(m.value, " ")
        }
        if (tonight && partHour == null) partHour = 21

        // clock
        val clock = findClock(s)
        val resultMillis: Long
        if (clock != null) {
            matched = true
            val h = clock.hour
            val hours: List<Int> = when {
                clock.ap == "a" -> listOf(if (h == 12) 0 else h)
                clock.ap == "p" -> listOf(if (h == 12) 12 else h % 12 + 12)
                h > 12 || h == 0 -> listOf(h % 24)
                pm -> listOf(if (h == 12) 12 else h + 12)
                else -> listOf(if (h == 12) 0 else h, if (h == 12) 12 else h + 12)
            }
            val millis = hours.map { date.atTime(it, clock.minute).atZone(zone).toInstant().toEpochMilli() }
            resultMillis = if (!dayGiven) {
                millis.filter { it > nowMs }.minOrNull()
                    ?: date.plusDays(1).atTime(hours.min(), clock.minute).atZone(zone).toInstant().toEpochMilli()
            } else if (hours.size == 2 && !pm) {
                // "tomorrow at 5": 1..6 usually means afternoon, 7..11 morning
                millis[if (h in 1..6) 1 else 0]
            } else millis.first()
            s = s.removeRange(clock.range)
        } else if (matched || partHour != null) {
            val h = partHour ?: 9
            var at = date.atTime(h, 0).atZone(zone).toInstant().toEpochMilli()
            if (at <= nowMs) at = if (weekdayGiven != null) at + 7 * 86_400_000L else at + 86_400_000L
            resultMillis = at
        } else return null

        var at = resultMillis
        if (at <= nowMs && weekdayGiven != null) at += 7 * 86_400_000L
        return When(at, clean(s), repeat)
    }

    private fun cap(s: String) = s.trim().replaceFirstChar { it.uppercase() }

    fun parse(raw: String, nowMs: Long = System.currentTimeMillis()): VoiceCommand {
        val t = normalize(raw)
        if (t.isEmpty()) return VoiceCommand.Unknown("I did not hear anything.")

        // 0) help / greeting
        if (Regex("""^(?:help|what can you do|what can i say|commands|how do you work)\b""").containsMatchIn(t)) return VoiceCommand.Help
        if (Regex("""^(?:hi|hello|hey|salam|assalam\S*(?: \S+)?|as-salam\S*(?: \S+)?)$""").matches(t)) return VoiceCommand.Greeting

        // 1) reminders and alarms
        Regex("""^(?:please )?(remind me|set (?:a |an |my )?(?:reminder|alarm)|create (?:a )?reminder|add (?:a )?reminder|wake me up)(?: to| about| for| that)? ?(.*)$""")
            .find(t)?.let { m ->
                val isAlarm = m.groupValues[1].contains("alarm") || m.groupValues[1].contains("wake")
                val w = extractWhen(m.groupValues[2], nowMs)
                    ?: return VoiceCommand.Unknown("Say when, for example: “remind me to call mom in 10 minutes”.")
                val title = w.rest.ifBlank { if (isAlarm) "Alarm" else "Reminder" }
                return VoiceCommand.AddReminder(cap(title), w.at, w.repeat)
            }

        // 2) jamat time: "set fajr jamat at 5:30"
        val prayer = prayerIn(t)
        if (prayer != null && hasJamat(t) && Regex("""\b(?:set|change|update|make|put|move|fix)\b""").containsMatchIn(t) && prayer != Prayer.SUNRISE) {
            val c = findClock(t) ?: return VoiceCommand.Unknown("Say the time too, for example: “set ${prayer.label} jamat at 5:30”.")
            return VoiceCommand.SetJamat(prayer, jamatMinutes(prayer, c))
        }

        // 3) add habit
        Regex("""^(?:please )?(?:add|create|new|start|make)(?: a| an)?(?: new)? habit(?: called| named| to| of| for)?:? ?(.*)$""")
            .find(t)?.let { m ->
                val name = m.groupValues[1].trim()
                if (name.isNotEmpty()) return VoiceCommand.AddHabit(cap(name))
            }

        // 4) add task (with optional due date and priority)
        val taskBody: String? =
            Regex("""^(?:please )?(?:add|create|new|make|put)(?: a| an| me a)?(?: new)? (?:task|to-do|todo|to do)(?: to| called| named| for| that| about)?:? ?(.*)$""")
                .find(t)?.groupValues?.get(1)
                ?: Regex("""^(?:please )?add (.+?) (?:to|in|on) (?:my )?(?:tasks?|to-?do(?: list)?|to do list)$""").find(t)?.groupValues?.get(1)
                ?: Regex("""^(?:i need to|i have to|i must|i should|don't let me forget to|dont forget to) (.+)$""").find(t)?.groupValues?.get(1)
        if (taskBody != null) {
            var body: String = taskBody
            var priority = 1
            Regex("""\b(?:high|top) priority\b|\burgent(?:ly)?\b""").find(body)?.let { priority = 2; body = body.replaceFirst(it.value, " ") }
            Regex("""\blow priority\b""").find(body)?.let { priority = 0; body = body.replaceFirst(it.value, " ") }
            val w = extractWhen(body, nowMs)
            val title = clean(w?.rest ?: body)
            return VoiceCommand.AddTask(cap(title), w?.at, priority)
        }

        // 4b) "I prayed Dhuhr", "mark Asr as prayed"
        if (prayer != null && !hasJamat(t) && Regex("""\b(?:prayed|offered|performed)\b""").containsMatchIn(t)) return VoiceCommand.MarkPrayed(prayer)

        // 5) complete a task or habit
        Regex("""^(?:please )?(?:mark|complete|finish|tick off|tick|check off|done with|i (?:have )?(?:finished|completed|did|done))\b ?(.*)$""")
            .find(t)?.let { m ->
                var q = m.groupValues[1]
                val isHabit = q.contains("habit")
                q = q.replace(Regex("""\b(?:as )?(?:done|completed|complete|finished)\b"""), " ")
                    .replace(Regex("""\b(?:habit|task|the|my|off|that)\b"""), " ")
                    .replace(Regex("\\s+"), " ").trim()
                if (q.isNotEmpty()) return if (isHabit) VoiceCommand.CompleteHabit(q) else VoiceCommand.CompleteTask(q)
            }

        // 6) notes
        Regex("""^(?:please )?(?:save|add|create|write|make|take a)\b.*?\b(?:notes?|idea)\b(?: that| saying| to| about)?:? ?(.*)$""")
            .find(t)?.let { m -> if (m.groupValues[1].isNotBlank()) return VoiceCommand.AddNote(cap(m.groupValues[1])) }
        Regex("""^(?:note:? |write down |remember that |remember to )(.+)$""").find(t)?.let { m ->
            return VoiceCommand.AddNote(cap(m.groupValues[1]))
        }

        // 6b) Qibla, Hijri date and today's prayers
        if (Regex("""\bqibla\b|\bqiblah\b|\bkibla\b|\bkaaba\b|\bkabah\b""").containsMatchIn(t)) return VoiceCommand.Qibla
        if (Regex("""\bhijri\b|\bislamic (?:date|calendar)\b""").containsMatchIn(t)) return VoiceCommand.HijriDate
        if (Regex("""\bhow many (?:prayers|namaz)\b|\bwhich prayers?\b.*\b(?:prayed|offered|done|completed)\b|\bprayers? (?:done|status|progress)\b""").containsMatchIn(t)) return VoiceCommand.PrayedToday

        // 7) questions the app can answer
        if (Regex("""\bwhat(?:'s| is)? (?:the )?time\b|\bwhat time is it\b|\bcurrent time\b""").containsMatchIn(t) && prayer == null) return VoiceCommand.WhatTime
        if (Regex("""\bwhat(?:'s| is)? (?:the |today'?s? )?date\b|\bwhat day is (?:it|today)\b|\btoday'?s date\b""").containsMatchIn(t)) return VoiceCommand.WhatDate

        val asking = Regex("""\b(?:next|what|when|which|how long|how much|time|tell me|read)\b""").containsMatchIn(t)
        if (hasJamat(t) && asking) return if (prayer != null && !t.contains("next")) VoiceCommand.JamatTime(prayer) else VoiceCommand.NextJamat
        if (prayer != null && Regex("""\b(?:what|when|time|at|tell|how long|how much|read)\b""").containsMatchIn(t)) return VoiceCommand.PrayerTime(prayer)
        if (Regex("""\b(?:prayer|namaz|salah|salat)\b""").containsMatchIn(t) && asking) return VoiceCommand.NextPrayer
        if (t.contains("reminder") && Regex("""\b(?:next|read|upcoming|what|do i have)\b""").containsMatchIn(t)) return VoiceCommand.NextReminder
        if (t.contains("habit") && Regex("""\b(?:today|status|progress|how|what|done|streak)\b""").containsMatchIn(t)) return VoiceCommand.HabitsStatus
        if ((t.contains("task") || t.contains("to do")) &&
            Regex("""\b(?:today|what|how many|read|list|pending|left|remaining|do i have)\b""").containsMatchIn(t)
        ) return VoiceCommand.TodayTasks

        // 8) open a screen
        if (Regex("""\b(?:open|go to|show|take me to|launch|switch to)\b""").containsMatchIn(t)) {
            screens.firstOrNull { t.contains(it.first) }?.let { return VoiceCommand.Navigate(it.second) }
        }
        if (hasJamat(t)) return VoiceCommand.Navigate(Screen.Prayer)

        return VoiceCommand.Unknown("I heard “$raw”, but that is not a command I know yet.")
    }

    /** Picks am/pm by prayer when the user did not say it: Fajr is morning, Asr/Maghrib/Isha are afternoon/evening. */
    private fun jamatMinutes(p: Prayer, c: Clock): Int {
        val h = c.hour
        val hour24 = when {
            c.ap == "a" -> if (h == 12) 0 else h
            c.ap == "p" -> if (h == 12) 12 else h % 12 + 12
            h > 12 -> h
            else -> when (p) {
                Prayer.FAJR -> if (h == 12) 0 else h
                Prayer.DHUHR -> if (h in 10..11) h else if (h == 12) 12 else h + 12
                else -> if (h == 12) 0 else h + 12
            }
        }
        return (hour24 % 24) * 60 + c.minute
    }
}
