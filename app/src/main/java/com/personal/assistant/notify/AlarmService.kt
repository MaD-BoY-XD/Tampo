package com.personal.assistant.notify

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.net.Uri
import android.media.AudioManager
import android.provider.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.personal.assistant.R
import com.personal.assistant.data.AppSettings
import com.personal.assistant.data.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Vibration styles. Each list is: wait, buzz, wait, buzz ... (milliseconds). */
object VibePatterns {
    val all: Map<String, LongArray> = linkedMapOf(
        "Gentle" to longArrayOf(0, 250, 450),
        "Pulse" to longArrayOf(0, 500, 350, 500, 350),
        "Strong" to longArrayOf(0, 900, 250, 900, 250),
        "SOS" to longArrayOf(0, 150, 120, 150, 120, 150, 350, 400, 120, 400, 120, 400, 350, 150, 120, 150, 120, 150, 900)
    )
    val names get() = all.keys.toList()
    fun get(name: String): LongArray = all[name] ?: all.getValue("Pulse")

    fun vibrator(ctx: Context): Vibrator? =
        if (Build.VERSION.SDK_INT >= 31) (ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        else @Suppress("DEPRECATION") (ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator)

    private val alarmAttrs: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()

    /** Vibrates with ALARM usage. Without it Android silently drops vibration requested from a background service. */
    @Suppress("DEPRECATION")
    fun vibrate(v: Vibrator, name: String, repeat: Int) {
        val effect = VibrationEffect.createWaveform(get(name), repeat)
        v.vibrate(effect, alarmAttrs)
    }

    /** One-time buzz so the user can feel a pattern while choosing it. */
    fun preview(ctx: Context, name: String) {
        runCatching { vibrator(ctx)?.let { vibrate(it, name, -1) } }
    }
}

/** What is ringing right now (null in [AlarmService.state] when nothing rings). */
data class AlarmInfo(val title: String, val text: String, val reminderId: Long, val kind: String, val index: Int = -1)

/**
 * Rings an alarm: looping alarm sound, repeating vibration and a spoken message, all switchable in Settings.
 * It runs as a foreground service so Android keeps it alive while the screen is off.
 */
class AlarmService : Service() {

    companion object {
        const val ACTION_START = "com.personal.assistant.action.ALARM_START"
        const val ACTION_STOP = "com.personal.assistant.action.ALARM_STOP"
        const val ACTION_SNOOZE = "com.personal.assistant.action.ALARM_SNOOZE"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_TEXT = "text"
        private const val EXTRA_NOTIF_ID = "notif_id"
        private const val EXTRA_REMINDER_ID = "reminder_id"
        private const val EXTRA_KIND = "kind"
        private const val EXTRA_INDEX = "jamat_index"
        private const val FG_ID = 777_001

        private val _state = MutableStateFlow<AlarmInfo?>(null)
        /** Observed by the full-screen alarm screen so it closes itself when the alarm stops. */
        val state: StateFlow<AlarmInfo?> = _state

        /** Returns false if Android refused to start the service (the caller then shows a normal notification). */
        fun startIntent(ctx: Context, title: String, text: String, notifId: Int, reminderId: Long, kind: String, index: Int): Intent =
            Intent(ctx, AlarmService::class.java).setAction(ACTION_START)
                .putExtra(EXTRA_TITLE, title).putExtra(EXTRA_TEXT, text)
                .putExtra(EXTRA_NOTIF_ID, notifId).putExtra(EXTRA_REMINDER_ID, reminderId).putExtra(EXTRA_KIND, kind).putExtra(EXTRA_INDEX, index)

        fun start(ctx: Context, title: String, text: String, notifId: Int, reminderId: Long = -1L, kind: String = "reminder", index: Int = -1): Boolean = try {
            ContextCompat.startForegroundService(ctx, startIntent(ctx, title, text, notifId, reminderId, kind, index))
            true
        } catch (e: Exception) {
            false
        }

        fun snooze(ctx: Context, reminderId: Long, index: Int = -1) {
            runCatching {
                ctx.startService(
                    Intent(ctx, AlarmService::class.java).setAction(ACTION_SNOOZE)
                        .putExtra(EXTRA_REMINDER_ID, reminderId).putExtra(EXTRA_INDEX, index)
                )
            }
        }

        fun stop(ctx: Context) {
            runCatching { ctx.stopService(Intent(ctx, AlarmService::class.java)) }
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var tts: TextToSpeech? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var title = "Tampo"
    private var text = ""
    private var notifId = FG_ID
    private var reminderId = -1L
    private var kind = "reminder"
    private var jamatIndex = -1
    private var sequence = 0L
    private var ringing = false
    private var ringKey = ""
    private var ringStartedAt = 0L
    private var voiceRepeats = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> { finish(timedOut = false); return START_NOT_STICKY }
            ACTION_SNOOZE -> {
                val id = intent.getLongExtra(EXTRA_REMINDER_ID, -1L)
                val idx = intent.getIntExtra(EXTRA_INDEX, -1)
                if (id >= 0) ReminderScheduler.scheduleSnooze(this, id, 10)
                else if (idx in 0..4) JamatScheduler.snooze(this, idx, 5)
                finish(timedOut = false)
                return START_NOT_STICKY
            }
        }
        if (intent == null) { stopSelf(); return START_NOT_STICKY }

        // Hold the CPU awake straight away. Without this the phone can fall asleep again right after the alarm
        // wakes it, and the alarm only starts when the screen is next switched on.
        holdCpu(180_000L)
        val newKey = (intent.getStringExtra(EXTRA_KIND) ?: "reminder") + ":" + intent.getIntExtra(EXTRA_INDEX, -1) + ":" + intent.getLongExtra(EXTRA_REMINDER_ID, -1L)
        if (ringing && newKey == ringKey && SystemClock.elapsedRealtime() - ringStartedAt < 120_000L) {
            // The same alarm arrived twice (a backup is planned on purpose). Keep ringing; do not restart the sound.
            AlarmLog.add(this, "same alarm arrived a second time: ignored")
            runCatching { goForeground(buildNotification()) }
            return START_NOT_STICKY
        }
        if (ringing && newKey != ringKey) {
            // Leave a record if a simultaneous alarm takes over the speaker.
            NotificationHelper.showSimple(this, notifId, title, text, NotificationHelper.CH_REMINDERS)
        }
        ringKey = newKey
        ringStartedAt = SystemClock.elapsedRealtime()
        stopEffects()
        holdCpu(180_000L)
        title = intent.getStringExtra(EXTRA_TITLE) ?: "Tampo"
        text = intent.getStringExtra(EXTRA_TEXT) ?: ""
        notifId = intent.getIntExtra(EXTRA_NOTIF_ID, FG_ID)
        reminderId = intent.getLongExtra(EXTRA_REMINDER_ID, -1L)
        kind = intent.getStringExtra(EXTRA_KIND) ?: "reminder"
        jamatIndex = intent.getIntExtra(EXTRA_INDEX, -1)

        NotificationHelper.ensureChannels(this)
        val notification = buildNotification()
        try {
            goForeground(notification)
        } catch (e: Exception) {
            // Android refused a ringing service: still make sure the alert is seen and heard as a loud notification.
            AlarmLog.add(this, "could not start the ringing service (${e.javaClass.simpleName}); showing a notification instead")
            NotificationHelper.showSimple(this, notifId, title, text, if (kind == "jamat") NotificationHelper.CH_JAMAT else NotificationHelper.CH_REMINDERS)
            stopEffects()
            stopSelf()
            return START_NOT_STICKY
        }
        AlarmLog.add(this, "$kind alarm started " + AlarmLog.lateness(this))
        ringing = true
        _state.value = AlarmInfo(title, text, reminderId, kind, jamatIndex)
        openAlarmScreenIfAllowed()
        val generation = ++sequence
        scope.launch {
            val s = runCatching { withContext(Dispatchers.IO) { SettingsStore(applicationContext).flow.first() } }
                .getOrElse { AppSettings() }
            if (ringing && sequence == generation) startEffects(s)
        }
        return START_NOT_STICKY
    }

    private fun goForeground(n: Notification) {
        if (Build.VERSION.SDK_INT >= 29) startForeground(FG_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        else startForeground(FG_ID, n)
    }

    private fun buildNotification(): Notification {
        val stop = PendingIntent.getService(
            this, 1, Intent(this, AlarmService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val publicVersion = NotificationCompat.Builder(this, NotificationHelper.CH_ALARM)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Tampo")
            .setContentText("Alarm")
            .build()
        val b = NotificationCompat.Builder(this, NotificationHelper.CH_ALARM)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .setOngoing(true)
            .setContentIntent(alarmScreenIntent())
            .setFullScreenIntent(alarmScreenIntent(), true)
            .addAction(0, "Stop", stop)
        if (reminderId >= 0) {
            val snooze = PendingIntent.getService(
                this, 2,
                Intent(this, AlarmService::class.java).setAction(ACTION_SNOOZE).putExtra(EXTRA_REMINDER_ID, reminderId),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            b.addAction(0, "Snooze 10 min", snooze)
        } else if (jamatIndex in 0..4) {
            val snooze = PendingIntent.getService(
                this, 4,
                Intent(this, AlarmService::class.java).setAction(ACTION_SNOOZE).putExtra(EXTRA_INDEX, jamatIndex),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            b.addAction(0, "Snooze 5 min", snooze)
        }
        return b.build()
    }

    private fun alarmScreenIntent(): PendingIntent = PendingIntent.getActivity(
        this, 3, Intent(this, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    /** With "Display over other apps" allowed, the alarm screen can cover whatever is running, even when the phone is in use. */
    private fun openAlarmScreenIfAllowed() {
        if (Settings.canDrawOverlays(this)) {
            runCatching {
                startActivity(Intent(this, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION))
            }
        }
    }

    private fun startEffects(s: AppSettings) {
        // At jamat the user may have chosen their own Azan recording (a separate one for Fajr is allowed).
        val azan = if (kind == "jamat") (if (jamatIndex == 0 && s.azanFajrUri.isNotBlank()) s.azanFajrUri else s.azanUri) else ""
        val useAzan = azan.isNotBlank()
        if (!useAzan && !s.alarmSound && !s.alarmVoice && !s.alarmVibrate) { finish(timedOut = true); return }
        val seconds = if (useAzan) 420 else s.alarmSeconds.coerceIn(10, 180)
        holdCpu((seconds + 15) * 1000L)
        if (useAzan) startSound(1f, azan, loop = false)
        else if (s.alarmSound) startSound(if (s.alarmVoice) 0.45f else 1f, if (kind == "jamat") s.jamatTone else s.reminderTone)
        if (s.alarmVibrate) startVibration(s.vibePattern)
        if (s.alarmVoice && !useAzan) startVoice()
        handler.postDelayed({ finish(timedOut = true) }, seconds * 1000L)
        AlarmLog.add(this, "sound " + (if (useAzan || s.alarmSound) "on" else "off") + ", vibration " + (if (s.alarmVibrate) "on" else "off") + ", voice " + (if (s.alarmVoice && !useAzan) "on" else "off") + ", rings for ${seconds}s")
    }

    private fun holdCpu(ms: Long) {
        runCatching {
            val wl = wakeLock ?: (getSystemService(Context.POWER_SERVICE) as PowerManager)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Tampo:alarm").apply { setReferenceCounted(false) }.also { wakeLock = it }
            wl.acquire(ms)
        }
    }

    private fun defaultTone(): Uri =
        RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

    private fun startSound(volume: Float, chosen: String, loop: Boolean = true) {
        // Respect a muted device. Alarm health directs the owner to the volume control.
        runCatching {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            if (am.getStreamVolume(AudioManager.STREAM_ALARM) == 0) AlarmLog.add(this, "Alarm volume is muted")
        }
        fun play(uri: Uri, looping: Boolean) {
            player = MediaPlayer()
            player!!.apply {
                setAudioAttributes(
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
                )
                setDataSource(this@AlarmService, uri)
                isLooping = looping
                if (!looping) setOnCompletionListener { finish(timedOut = false) }
                setVolume(volume, volume)
                prepare()
                start()
            }
        }
        val picked = chosen.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
        // If the chosen sound cannot be played any more (file deleted), fall back to the default alarm tone.
        if (picked == null || runCatching { play(picked, loop) }.isFailure) {
            runCatching { player?.release(); player = null }
            runCatching { play(defaultTone(), true) }.onFailure {
                AlarmLog.add(this, "Tone unavailable. Check alarm sound in Settings.")
                NotificationHelper.showSimple(this, notifId, title, text, NotificationHelper.CH_REMINDERS)
            }
        }
    }

    private fun startVibration(pattern: String) {
        runCatching {
            val v = VibePatterns.vibrator(this)
            vibrator = v
            if (v != null && v.hasVibrator()) VibePatterns.vibrate(v, pattern, 0)
        }
    }

    private fun startVoice() {
        voiceRepeats = 3
        tts = TextToSpeech(applicationContext) { status ->
            val engine = tts
            if (status != TextToSpeech.SUCCESS || engine == null || !ringing) return@TextToSpeech
            engine.setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
            )
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) {
                    if (ringing && --voiceRepeats > 0) handler.postDelayed({ speakOnce() }, 2500)
                }
            })
            handler.postDelayed({ speakOnce() }, 1200)
        }
    }

    private fun speakOnce() {
        if (!ringing) return
        val phrase = if (text.isBlank()) title else "$title. $text"
        tts?.speak(phrase, TextToSpeech.QUEUE_FLUSH, null, "alarm")
    }

    private fun stopEffects() {
        handler.removeCallbacksAndMessages(null)
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        runCatching { vibrator?.cancel() }
        vibrator = null
        runCatching { tts?.stop(); tts?.shutdown() }
        tts = null
        runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
        wakeLock = null
    }

    private fun finish(timedOut: Boolean) {
        AlarmLog.add(this, if (timedOut) "alarm ended without being stopped" else "alarm stopped or snoozed by you")
        val wasRinging = ringing
        ringing = false
        _state.value = null
        stopEffects()
        stopForeground(STOP_FOREGROUND_REMOVE)
        // If nobody stopped it, leave a normal notification behind so the alert is not lost.
        if (timedOut && wasRinging) NotificationHelper.showSimple(this, notifId, title, text, NotificationHelper.CH_REMINDERS)
        stopSelf()
    }

    override fun onDestroy() {
        ringing = false
        _state.value = null
        stopEffects()
        scope.cancel()
        super.onDestroy()
    }
}
