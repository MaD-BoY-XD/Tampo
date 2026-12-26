package com.personal.assistant.ui

import android.app.Application
import android.net.Uri
import android.os.SystemClock
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.personal.assistant.data.AppDatabase
import com.personal.assistant.data.AppSettings
import com.personal.assistant.data.BackupManager
import com.personal.assistant.data.HabitEntity
import com.personal.assistant.data.HabitLogEntity
import com.personal.assistant.data.Keys
import com.personal.assistant.data.NoteEntity
import com.personal.assistant.data.ReminderEntity
import com.personal.assistant.data.Secret
import com.personal.assistant.data.SettingsStore
import com.personal.assistant.data.TaskEntity
import com.personal.assistant.data.isScheduled
import com.personal.assistant.notify.AlarmService
import com.personal.assistant.notify.DigestScheduler
import com.personal.assistant.notify.JamatScheduler
import com.personal.assistant.notify.NotificationHelper
import com.personal.assistant.notify.PrayerScheduler
import com.personal.assistant.notify.ReminderScheduler
import com.personal.assistant.prayer.Jamat
import com.personal.assistant.widget.WidgetUpdater
import com.personal.assistant.prayer.Prayer
import com.personal.assistant.prayer.PrayerService
import com.personal.assistant.voice.VoiceCommand
import com.personal.assistant.voice.VoiceCommands
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

data class VoicePending(val heard: String, val command: VoiceCommand, val answer: String? = null, val ref: Long? = null)

class AssistantViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx: Application get() = getApplication()
    private val db = AppDatabase.get(ctx)
    private val store = SettingsStore(ctx)

    // ---------- state ----------
    val settings: StateFlow<AppSettings?> = store.flow.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    /** Decrypts rows on a background thread so the screen never stutters. */
    private fun <T> Flow<List<T>>.warm(touch: (T) -> Unit): Flow<List<T>> =
        map { list -> list.onEach(touch) }.flowOn(Dispatchers.IO)

    val tasks: StateFlow<List<TaskEntity>> =
        db.taskDao().observeAll().warm { it.title.text; it.details.text }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val habits: StateFlow<List<HabitEntity>> =
        db.habitDao().observeHabits().warm { it.name.text }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val habitLogs: StateFlow<Map<Long, Set<Long>>> = db.habitDao().observeLogs()
        .map { list -> list.groupBy({ it.habitId }, { it.epochDay }).mapValues { it.value.toSet() } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())
    // Only the unlocked screen subscribes. Do not pre-decrypt private notes on launch.
    val notes = db.noteDao().observeAll()
    val notesUnlocked = MutableStateFlow(false)
    internal var noteDraft: NoteEntity? = null
    fun lockNotes() {
        notesUnlocked.value = false
        com.personal.assistant.data.Crypto.clearPlaintextCache()
    }
    fun openNotes() {
        if (screen.value == Screen.Notes) notesUnlocked.value = true
    }
    val reminders: StateFlow<List<ReminderEntity>> =
        db.reminderDao().observeAll().warm { it.title.text }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val screen = MutableStateFlow(Screen.Home)
    val prayerPanel = MutableStateFlow(0)
    fun openJamat() {
        go(Screen.Prayer)
        prayerPanel.value = 1
    }
    val settingsPage = MutableStateFlow<SettingsPage?>(null)
    fun openSettings(page: SettingsPage) {
        go(Screen.Settings)
        settingsPage.value = page
    }
    val addRequest = MutableStateFlow<String?>(null)
    val voice = MutableStateFlow<VoicePending?>(null)
    val unlocked = MutableStateFlow(false)
    val messages = MutableSharedFlow<String>(extraBufferCapacity = 8)

    private var stoppedAt = 0L

    // ---------- navigation / ui helpers ----------
    fun go(s: Screen) {
        prayerPanel.value = 0
        settingsPage.value = null
        if (s != Screen.Notes && screen.value == Screen.Notes) lockNotes()
        if (s != screen.value) addRequest.value = null
        screen.value = s
    }
    fun requestAdd(kind: String, target: Screen) { go(target); addRequest.value = kind }
    fun consumeAdd() { addRequest.value = null }
    fun toast(message: String) { messages.tryEmit(message) }

    // ---------- app lock ----------
    fun onAppBackgrounded() {
        if (settings.value?.notesPrivate != false) {
            lockNotes()
            if (voice.value?.command is VoiceCommand.AddNote) voice.value = null
        }
        stoppedAt = SystemClock.elapsedRealtime()
        WidgetUpdater.refreshAll(ctx) // keeps home-screen widgets in step with what you changed
    }
    fun onAppForegrounded() {
        ensureQazaSince()
        com.personal.assistant.notify.AlarmMaintenance.rescheduleAsync(ctx) // repairs alarms the phone may have cleared
        val s = settings.value ?: return
        if (stoppedAt != 0L && unlocked.value &&
            SystemClock.elapsedRealtime() - stoppedAt > s.lockTimeoutSec * 1000L
        ) unlocked.value = false
    }
    fun unlock() { unlocked.value = true }
    fun setLock(enabled: Boolean) {
        if (enabled) unlocked.value = true // the user is already inside, so do not lock them out instantly
        viewModelScope.launch { store.set(Keys.LOCK, enabled) }
    }

    // ---------- settings ----------
    fun <T> setSetting(key: Preferences.Key<T>, value: T) {
        viewModelScope.launch {
            store.set(key, value)
            if (key.name in setOf(Keys.ACCENT.name, Keys.APP_LANG.name, Keys.WIDGET_STYLE.name, Keys.WIDGET_DARK.name)) {
                WidgetUpdater.refreshAll(ctx)
            }
        }
    }
    fun setPlace(name: String, lat: Double, lng: Double, tz: String) {
        viewModelScope.launch {
            store.setPlace(name, lat, lng, tz)
            PrayerScheduler.reschedule(ctx)
            JamatScheduler.reschedule(ctx)
            WidgetUpdater.refreshAll(ctx)
        }
    }
    fun <T> setPrayerSetting(key: Preferences.Key<T>, value: T) {
        viewModelScope.launch {
            store.set(key, value)
            PrayerScheduler.reschedule(ctx)
            WidgetUpdater.refreshAll(ctx)
        }
    }

    // ---------- tasks ----------
    fun addTask(title: String) {
        if (title.isBlank()) return
        viewModelScope.launch { db.taskDao().upsert(TaskEntity(title = Secret(title.trim()))) }
    }
    fun saveTask(task: TaskEntity) {
        if (task.title.text.isBlank()) return
        viewModelScope.launch { db.taskDao().upsert(task) }
    }
    fun toggleTask(task: TaskEntity) {
        val done = !task.isDone
        viewModelScope.launch {
            db.taskDao().upsert(task.copy(isDone = done, completedAt = if (done) System.currentTimeMillis() else null))
        }
    }
    fun deleteTask(task: TaskEntity) { viewModelScope.launch { db.taskDao().delete(task) } }

    // ---------- habits ----------
    fun saveHabit(h: HabitEntity) {
        if (h.name.text.isBlank() || h.daysMask == 0) return
        viewModelScope.launch { db.habitDao().upsert(h) }
    }
    fun deleteHabit(h: HabitEntity) { viewModelScope.launch { db.habitDao().delete(h) } }
    fun toggleHabitDay(habitId: Long, epochDay: Long) {
        viewModelScope.launch {
            val removed = db.habitDao().deleteLog(habitId, epochDay)
            if (removed == 0) db.habitDao().insertLog(HabitLogEntity(habitId = habitId, epochDay = epochDay))
        }
    }

    // ---------- notes ----------
    fun addNote(title: String, body: String) {
        val t = title.trim().ifBlank { body.trim().take(40) }
        if (t.isBlank()) return
        viewModelScope.launch { db.noteDao().upsert(NoteEntity(title = Secret(t), body = Secret(body.trim()))) }
    }
    fun saveNote(note: NoteEntity) {
        if (note.title.text.isBlank()) return
        viewModelScope.launch { db.noteDao().upsert(note.copy(updatedAt = System.currentTimeMillis())) }
    }
    fun togglePin(note: NoteEntity) { viewModelScope.launch { db.noteDao().upsert(note.copy(isPinned = !note.isPinned)) } }
    fun deleteNote(note: NoteEntity) { viewModelScope.launch { db.noteDao().delete(note) } }

    // ---------- reminders ----------
    fun saveReminder(r: ReminderEntity) {
        if (r.title.text.isBlank()) return
        viewModelScope.launch {
            if (!ReminderScheduler.save(ctx, r)) toast("Could not schedule. Check Alarm health.")
        }
    }
    fun toggleReminder(r: ReminderEntity, enabled: Boolean) {
        viewModelScope.launch {
            var trigger = r.triggerAt
            if (enabled && trigger <= System.currentTimeMillis()) {
                if (r.repeat == 0) { toast("Pick a future time first (tap the reminder to edit)"); return@launch }
                trigger = ReminderScheduler.nextOccurrence(trigger, r.repeat, System.currentTimeMillis())
            }
            if (!ReminderScheduler.save(ctx, r.copy(isEnabled = enabled, triggerAt = trigger))) {
                toast("Could not schedule. Check Alarm health.")
            }
        }
    }
    fun deleteReminder(r: ReminderEntity) {
        viewModelScope.launch { ReminderScheduler.delete(ctx, r) }
    }

    // ---------- jamat ----------
    /** Changes the jamat time and/or switches its alarm on or off, then re-plans the alarms. */
    fun updateJamat(index: Int, minutes: Int? = null, enable: Boolean? = null) {
        if (index !in 0..4) return
        viewModelScope.launch {
            store.updateJamat(index, minutes, enable)
            JamatScheduler.reschedule(ctx)
            WidgetUpdater.refreshAll(ctx)
        }
    }

    fun setJamatLead(minutes: Int) {
        viewModelScope.launch {
            store.set(Keys.JAMAT_LEAD, minutes)
            JamatScheduler.reschedule(ctx)
            WidgetUpdater.refreshAll(ctx)
        }
    }

    fun setDigest(on: Boolean) { viewModelScope.launch { store.set(Keys.DIGEST_ON, on); DigestScheduler.reschedule(ctx) } }

    fun setDigestTime(morning: Boolean, minutes: Int) {
        viewModelScope.launch {
            store.set(if (morning) Keys.DIGEST_MORNING else Keys.DIGEST_EVENING, minutes)
            DigestScheduler.reschedule(ctx)
        }
    }

    /** Only real alarms (jamat and reminders) stay on: no prayer-time notifications, no daily summary. */
    fun setAlarmsOnly() {
        viewModelScope.launch {
            store.set(Keys.PRAYER_NOTIFY, false)
            store.set(Keys.DIGEST_ON, false)
            PrayerScheduler.reschedule(ctx)
            DigestScheduler.reschedule(ctx)
            toast("Battery saver on: only alarms will notify you")
        }
    }

    /** Sets how many minutes to add to a calculated prayer time so it matches the local mosque timetable. */
    fun setPrayerOffset(prayerOrdinal: Int, minutes: Int) {
        viewModelScope.launch {
            val list = store.flow.first().prayerOffsets.toMutableList()
            if (prayerOrdinal !in list.indices) return@launch
            list[prayerOrdinal] = minutes.coerceIn(-120, 120)
            store.set(Keys.PRAYER_OFFSETS, list.joinToString(","))
            PrayerScheduler.reschedule(ctx)
            WidgetUpdater.refreshAll(ctx)
        }
    }

    fun resetPrayerOffsets() {
        viewModelScope.launch {
            store.set(Keys.PRAYER_OFFSETS, "0,0,0,0,0,0")
            PrayerScheduler.reschedule(ctx)
            WidgetUpdater.refreshAll(ctx)
        }
    }

    /** Missed-prayer tracking starts the first time this version runs; earlier prayers are never counted. */
    private fun ensureQazaSince() {
        viewModelScope.launch {
            if (store.flow.first().qazaSince < 0) store.set(Keys.QAZA_SINCE, System.currentTimeMillis())
        }
    }

    /** Marks a missed prayer as made up (qaza prayed). */
    fun markQazaDone(epochDay: Long, index: Int) {
        viewModelScope.launch {
            val cur = store.flow.first().qazaDone.toMutableSet()
            cur.add("$epochDay:$index")
            store.set(Keys.QAZA_DONE, cur.filter { (it.substringBefore(':').toLongOrNull() ?: 0L) >= epochDay - 150 }.toSet())
        }
    }

    fun setHijriAdjust(days: Int) {
        viewModelScope.launch {
            store.set(Keys.HIJRI_ADJ, days.coerceIn(-2, 2))
            WidgetUpdater.refreshAll(ctx)
        }
    }

    fun finishOnboarding() {
        viewModelScope.launch {
            store.set(Keys.ONBOARDED, true)
            JamatScheduler.reschedule(ctx)
            PrayerScheduler.reschedule(ctx)
        }
    }

    fun rerunSetup() { viewModelScope.launch { store.set(Keys.ONBOARDED, false) }; go(Screen.Home) }

    fun setJummah(minutes: Int) {
        viewModelScope.launch {
            store.set(Keys.JUMMAH, minutes)
            JamatScheduler.reschedule(ctx)
            WidgetUpdater.refreshAll(ctx)
        }
    }

    /** Marks a prayer as prayed (or undoes it) for a day. Entries older than 4 months are dropped. */
    fun togglePrayed(index: Int, epochDay: Long) {
        viewModelScope.launch {
            store.togglePrayer(epochDay, index)
            WidgetUpdater.refreshAll(ctx)
        }
    }

    fun countTasbih(delta: Int = 1) {
        viewModelScope.launch {
            val (count, target) = store.countTasbih(delta)
            if (delta > 0 && target > 0 && count % target == 0) {
                toast("Round ${count / target} complete — $target done")
            }
        }
    }

    /** Fills every jamat time with today's prayer time plus a typical wait (15 min, Maghrib 5 min), rounded up to 5 minutes. */
    fun suggestJamat() {
        viewModelScope.launch {
            val cur = store.flow.first()
            val day = PrayerService.day(cur, java.time.LocalDate.now(PrayerService.zone(cur)))
            val list = Jamat.prayers.map { p ->
                val at = day.getValue(p)
                val wait = if (p == Prayer.MAGHRIB) 5 else 15
                val raw = at.hour * 60 + at.minute + wait
                (((raw + 4) / 5) * 5).coerceAtMost(1439)
            }
            store.setJamat(list, cur.jamatMask)
            WidgetUpdater.refreshAll(ctx)
            JamatScheduler.reschedule(ctx)
            toast("Jamat times filled in. Adjust each one to match your mosque.")
        }
    }

    // ---------- alarms / icon ----------
    fun testAlarm() {
        if (!AlarmService.start(ctx, "Tampo", "This is a test alarm. Tap Stop to end it.", 777_002)) {
            toast("Android did not allow the alarm to start. Check notification and battery settings.")
        }
    }

    fun setIcon(id: String) {
        AppIcons.apply(ctx, id)
        viewModelScope.launch { store.set(Keys.APP_ICON, id) }
        toast("Icon changed. Your launcher may take a few seconds to update.")
    }

    /** Uses a gallery photo as the in-app logo and asks the launcher for a home-screen shortcut with it. */
    fun setCustomLogo(uri: android.net.Uri) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { CustomLogo.save(ctx, uri) }
            if (!ok) { toast("Could not read that picture"); return@launch }
            store.set(Keys.APP_ICON, "Custom:" + System.currentTimeMillis())
            toast(if (CustomLogo.pinShortcut(ctx)) "Photo logo set. Confirm the home-screen shortcut if your phone asks."
                  else "Photo logo set inside the app. Your launcher does not allow photo shortcuts.")
        }
    }

    fun exactAlarmsOk(): Boolean = ReminderScheduler.canScheduleExact(ctx)

    // ---------- voice ----------
    private fun info(heard: String, message: String) = VoicePending(heard, VoiceCommand.Unknown(message), message)

    fun onSpeech(text: String) {
        val s = settings.value ?: AppSettings()
        val cmd = VoiceCommands.parse(text)
        voice.value = when (cmd) {
            is VoiceCommand.Navigate -> { go(cmd.screen); null }
            VoiceCommand.NextPrayer -> VoicePending(text, cmd, nextPrayerSentence(s))
            VoiceCommand.NextJamat -> VoicePending(text, cmd, nextJamatSentence(s))
            is VoiceCommand.PrayerTime -> VoicePending(text, cmd, prayerTimeSentence(s, cmd.prayer))
            is VoiceCommand.JamatTime -> VoicePending(text, cmd, jamatTimeSentence(s, cmd.prayer))
            VoiceCommand.NextReminder -> VoicePending(text, cmd, nextReminderSentence())
            VoiceCommand.TodayTasks -> VoicePending(text, cmd, todayTasksSentence())
            VoiceCommand.HabitsStatus -> VoicePending(text, cmd, habitsSentence())
            VoiceCommand.WhatTime -> VoicePending(text, cmd, "It is ${Fmt.time(System.currentTimeMillis())}.")
            VoiceCommand.WhatDate -> VoicePending(text, cmd, "Today is ${Fmt.date(System.currentTimeMillis())}.")
            VoiceCommand.HijriDate -> VoicePending(text, cmd, "Today is ${Fmt.hijri(System.currentTimeMillis(), s.hijriAdjust, s.appLang)}.")
            VoiceCommand.Qibla -> { go(Screen.Prayer); VoicePending(text, cmd, "Qibla is ${Qibla.bearing(s.lat, s.lng).toInt()} degrees from north in ${s.cityName}. I opened the compass for you.") }
            VoiceCommand.PrayedToday -> VoicePending(text, cmd, prayedSentence(s))
            is VoiceCommand.MarkPrayed -> VoicePending(text, cmd, "Mark ${cmd.prayer.label} as prayed today?")
            VoiceCommand.Greeting -> {
                val hour = java.time.LocalTime.now().hour
                val part = when { hour < 12 -> "Good morning"; hour < 17 -> "Good afternoon"; else -> "Good evening" }
                VoicePending(text, cmd, "Assalamu alaikum! $part. How can I help you?")
            }
            VoiceCommand.Help -> VoicePending(text, cmd, VoiceCommands.HELP)
            is VoiceCommand.Unknown -> VoicePending(text, cmd, cmd.hint)
            is VoiceCommand.CompleteTask -> resolveTask(text, cmd)
            is VoiceCommand.CompleteHabit -> resolveHabit(text, cmd)
            is VoiceCommand.SetJamat ->
                VoicePending(text, cmd, "Set ${cmd.prayer.label} jamat to ${Jamat.fmt(cmd.minutes)} and turn its alarm on?")
            else -> VoicePending(text, cmd) // add task / note / reminder / habit: needs confirmation
        }
    }

    private fun prayedSentence(s: AppSettings): String {
        val day = java.time.Instant.now().atZone(PrayerService.zone(s)).toLocalDate().toEpochDay()
        val done = Jamat.prayers.filterIndexed { i, _ -> "$day:$i" in s.prayed }
        return if (done.isEmpty()) "You have not marked any prayer today."
        else "You prayed ${done.size} of 5 today: ${done.joinToString { it.label }}."
    }

    private fun resolveTask(heard: String, c: VoiceCommand.CompleteTask): VoicePending {
        val q = c.query.lowercase()
        val words = q.split(" ").filter { it.length > 1 }
        val hits = tasks.value.filter { !it.isDone }.filter { t ->
            val title = t.title.text.lowercase()
            title.contains(q) || (words.isNotEmpty() && words.all { title.contains(it) })
        }
        return when {
            hits.size == 1 -> VoicePending(heard, c, "Mark “${hits[0].title.text}” as done?", ref = hits[0].id)
            hits.size > 1 -> info(heard, "More than one task matches “${c.query}”. Say a little more of its name.")
            else -> {
                val h = habitMatch(q)
                if (h != null) VoicePending(heard, VoiceCommand.CompleteHabit(c.query), "Mark habit “${h.name.text}” done for today?", ref = h.id)
                else info(heard, "I could not find an open task or habit called “${c.query}”.")
            }
        }
    }

    private fun resolveHabit(heard: String, c: VoiceCommand.CompleteHabit): VoicePending {
        val h = habitMatch(c.query.lowercase())
            ?: return info(heard, "I could not find a habit called “${c.query}”.")
        return VoicePending(heard, c, "Mark habit “${h.name.text}” done for today?", ref = h.id)
    }

    private fun habitMatch(q: String): HabitEntity? {
        val words = q.split(" ").filter { it.length > 1 }
        val hits = habits.value.filter { h ->
            val n = h.name.text.lowercase()
            n.contains(q) || (words.isNotEmpty() && words.all { n.contains(it) })
        }
        return hits.singleOrNull()
    }

    fun dismissVoice() { voice.value = null }

    fun confirmVoice(text: String) {
        val p = voice.value ?: return
        voice.value = null
        when (val c = p.command) {
            is VoiceCommand.AddTask -> {
                saveTask(TaskEntity(title = Secret(text.trim()), dueAt = c.dueAt, priority = c.priority))
                toast("Task added")
            }
            is VoiceCommand.AddNote -> { addNote("", text); toast("Note saved") }
            is VoiceCommand.AddReminder -> {
                saveReminder(ReminderEntity(title = Secret(text.trim()), triggerAt = c.at, repeat = c.repeat))
                toast("Reminder set for ${Fmt.dateTime(c.at)}")
            }
            is VoiceCommand.AddHabit -> { saveHabit(HabitEntity(name = Secret(text.trim()))); toast("Habit added") }
            is VoiceCommand.CompleteTask -> {
                tasks.value.firstOrNull { it.id == p.ref && !it.isDone }?.let { toggleTask(it); toast("Task done") }
            }
            is VoiceCommand.CompleteHabit -> {
                val id = p.ref ?: return
                val today = todayEpochDay()
                if (habitLogs.value[id]?.contains(today) == true) toast("Already done today")
                else { toggleHabitDay(id, today); toast("Habit done for today") }
            }
            is VoiceCommand.MarkPrayed -> {
                val s = settings.value ?: AppSettings()
                val day = java.time.Instant.now().atZone(PrayerService.zone(s)).toLocalDate().toEpochDay()
                val i = Jamat.index(c.prayer)
                if ("$day:$i" in s.prayed) toast("${c.prayer.label} is already marked")
                else { togglePrayed(i, day); toast("${c.prayer.label} marked as prayed") }
            }
            is VoiceCommand.SetJamat -> {
                updateJamat(Jamat.index(c.prayer), c.minutes, true)
                toast("${c.prayer.label} jamat set for ${Jamat.fmt(c.minutes)}")
            }
            else -> Unit
        }
    }

    private fun nextPrayerSentence(s: AppSettings): String {
        val (prayer, at) = PrayerService.next(s)
        val ms = at.toInstant().toEpochMilli() - System.currentTimeMillis()
        return "Next prayer is ${prayer.label} at ${Fmt.prayerTime(at)}, in ${Fmt.remaining(ms)}."
    }

    private fun prayerTimeSentence(s: AppSettings, p: Prayer): String {
        val zone = PrayerService.zone(s)
        val at = PrayerService.day(s, java.time.LocalDate.now(zone)).getValue(p)
        val past = at.toInstant().toEpochMilli() < System.currentTimeMillis()
        return "${p.label} ${if (past) "was" else "is"} at ${Fmt.prayerTime(at)} today."
    }

    private fun nextJamatSentence(s: AppSettings): String {
        val (p, at) = Jamat.next(s) ?: return "No jamat alarms are switched on. Turn them on in the Prayer screen."
        val ms = at.toInstant().toEpochMilli() - System.currentTimeMillis()
        return "Next jamat is ${p.label} at ${Fmt.prayerTime(at)}, in ${Fmt.remaining(ms)}."
    }

    private fun jamatTimeSentence(s: AppSettings, p: Prayer): String {
        val i = Jamat.index(p)
        val state = if (s.jamatOn(i)) "" else " The alarm is off."
        return "Your ${p.label} jamat is set for ${Jamat.fmt(s.jamatMinutes[i])}.$state"
    }

    private fun habitsSentence(): String {
        val today = todayEpochDay()
        val scheduled = habits.value.filter { it.isScheduled(today) }
        if (scheduled.isEmpty()) return "You have no habits scheduled today."
        val done = scheduled.count { habitLogs.value[it.id]?.contains(today) == true }
        val left = scheduled.filter { habitLogs.value[it.id]?.contains(today) != true }.take(3).joinToString(", ") { it.name.text }
        return if (done == scheduled.size) "All ${scheduled.size} habits are done today. Well done."
        else "$done of ${scheduled.size} habits done today. Still to do: $left."
    }

    private fun nextReminderSentence(): String {
        val now = System.currentTimeMillis()
        val next = reminders.value.filter { it.isEnabled && it.triggerAt > now }.minByOrNull { it.triggerAt }
            ?: return "You have no upcoming reminders."
        return "Your next reminder is ${next.title.text}, on ${Fmt.dateTime(next.triggerAt)}."
    }

    private fun todayTasksSentence(): String {
        val open = tasks.value.filter { !it.isDone }
        if (open.isEmpty()) return "You have no open tasks. Nice work."
        val end = Fmt.startOfTomorrow()
        val dueToday = open.count { it.dueAt != null && it.dueAt < end }
        val names = open.take(3).joinToString(", ") { it.title.text }
        return "You have ${open.size} open tasks, $dueToday due today or overdue. Top tasks: $names."
    }

    // ---------- backup / restore / wipe ----------
    fun exportBackup(uri: Uri, password: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val pass = password.toCharArray()
                val bytes = try { BackupManager.export(db, pass) } finally {
                    pass.fill('\u0000')
                    com.personal.assistant.data.Crypto.clearPlaintextCache()
                }
                val out = ctx.contentResolver.openOutputStream(uri, "wt") ?: error("Cannot write file")
                out.use { it.write(bytes) }
                toast("Encrypted backup saved")
            } catch (e: Exception) {
                toast("Backup failed")
            }
        }
    }

    fun importBackup(uri: Uri, password: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("Cannot read file")
                val pass = password.toCharArray()
                val result = try { BackupManager.importData(db, bytes, pass) } finally {
                    pass.fill('\u0000')
                    com.personal.assistant.data.Crypto.clearPlaintextCache()
                }
                ReminderScheduler.rescheduleAll(ctx)
                toast("Imported ${result.count} items")
            } catch (e: BackupManager.BadPasswordException) {
                toast("Wrong password, or the file is damaged")
            } catch (e: IllegalArgumentException) {
                toast("That is not a Tampo backup")
            } catch (e: Exception) {
                toast("Import failed")
            }
        }
    }

    fun clearAllData() {
        viewModelScope.launch(Dispatchers.IO) {
            db.reminderDao().getAll().forEach { ReminderScheduler.cancel(ctx, it.id) }
            db.clearAllTables()
            noteDraft = null
            lockNotes()
            toast("All data deleted")
        }
    }

    fun notificationsOk(): Boolean = NotificationHelper.canNotify(ctx)
    fun todayEpochDay(): Long = LocalDate.now().toEpochDay()
}
