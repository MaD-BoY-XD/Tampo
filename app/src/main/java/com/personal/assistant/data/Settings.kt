package com.personal.assistant.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/** Default jamat clock times (minutes after midnight): Fajr, Dhuhr, Asr, Maghrib, Isha. Change them in the Prayer screen. */
val DefaultJamatMinutes = listOf(5 * 60 + 15, 13 * 60 + 15, 16 * 60 + 45, 18 * 60, 20 * 60 + 15)

data class AppSettings(
    val design: String = "Mihrab",
    val notesPrivate: Boolean = true,
    val accent: String = "Jade",          // name of the gradient theme
    val themeMode: String = "Light",        // Black, Dark, Light, System
    val appIcon: String = "Mihrab",         // which launcher icon is active
    val lockEnabled: Boolean = false,
    val lockTimeoutSec: Int = 30,
    val secureScreen: Boolean = false,
    val voiceReply: Boolean = true,
    val voiceLang: String = "en-US",
    val cityName: String = "Rawalpindi",
    val lat: Double = 33.5973,
    val lng: Double = 73.0479,
    val tzId: String = "Asia/Karachi",
    val method: String = "KARACHI",
    val hanafi: Boolean = true,
    val prayerNotify: Boolean = false,
    // alarms (reminders + jamat)
    val alarmSound: Boolean = true,
    val alarmVoice: Boolean = true,
    val alarmVibrate: Boolean = true,
    val vibePattern: String = "Pulse",
    val alarmSeconds: Int = 30,
    val reminderTone: String = "",                           // "" = phone default alarm tone
    val jamatTone: String = "",
    // jamat
    val jamatMask: Int = 0,                                  // bit 0..4 = Fajr..Isha alarm on/off
    val jamatMinutes: List<Int> = DefaultJamatMinutes,
    val jamatLeadMin: Int = 0,                               // 0 = at jamat time, else minutes before
    val jummahMinutes: Int = -1,                             // Friday jamat for Dhuhr, -1 = same as normal Dhuhr jamat
    val prayed: Set<String> = emptySet(),                    // "epochDay:index" for prayers marked as prayed
    val tasbihCount: Int = 0,
    val tasbihTarget: Int = 33,
    val onboarded: Boolean = false,
    val widgetStyle: String = "Paper",                 // Paper, Transparent, Glass, Gradient, Scene
    val widgetDark: Boolean = false,                         // dark text for light wallpapers
    val appLang: String = "en",                              // app + speech language code
    val azanUri: String = "",                                // audio file chosen by the user for jamat alarms
    val azanFajrUri: String = "",                            // optional different file for Fajr
    val digestOn: Boolean = false,                           // twice-a-day summary notification
    val digestMorning: Int = 8 * 60,
    val digestEvening: Int = 20 * 60,
    val prayerOffsets: List<Int> = listOf(0, 0, 0, 0, 0, 0),  // minutes added to each calculated time (Fajr, Sunrise, Dhuhr, Asr, Maghrib, Isha)
    val qazaSince: Long = -1L,                               // when missed-prayer tracking began (ms); earlier prayers are ignored
    val qazaDone: Set<String> = emptySet(),                  // "epochDay:index" of missed prayers that were made up
    val hijriAdjust: Int = 0                                 // days to shift the Hijri date (moon sighting differs by place)
) {
    fun jamatOn(i: Int) = (jamatMask and (1 shl i)) != 0
}

object Keys {
    val DESIGN = stringPreferencesKey("design")
    val NOTES_PRIVATE = booleanPreferencesKey("notes_private")
    val ACCENT = stringPreferencesKey("accent")
    val THEME = stringPreferencesKey("theme_mode")
    val APP_ICON = stringPreferencesKey("app_icon")
    val LOCK = booleanPreferencesKey("lock_enabled")
    val LOCK_TIMEOUT = intPreferencesKey("lock_timeout_sec")
    val SECURE_SCREEN = booleanPreferencesKey("secure_screen")
    val VOICE_REPLY = booleanPreferencesKey("voice_reply")
    val VOICE_LANG = stringPreferencesKey("voice_lang")
    val CITY = stringPreferencesKey("city_name")
    val LAT = doublePreferencesKey("lat")
    val LNG = doublePreferencesKey("lng")
    val TZ = stringPreferencesKey("tz_id")
    val METHOD = stringPreferencesKey("prayer_method")
    val HANAFI = booleanPreferencesKey("asr_hanafi")
    val PRAYER_NOTIFY = booleanPreferencesKey("prayer_notify")
    val ALARM_SOUND = booleanPreferencesKey("alarm_sound")
    val ALARM_VOICE = booleanPreferencesKey("alarm_voice")
    val ALARM_VIBRATE = booleanPreferencesKey("alarm_vibrate")
    val VIBE_PATTERN = stringPreferencesKey("vibe_pattern")
    val ALARM_SECONDS = intPreferencesKey("alarm_seconds")
    val TONE_REMINDER = stringPreferencesKey("tone_reminder")
    val TONE_JAMAT = stringPreferencesKey("tone_jamat")
    val JAMAT_MASK = intPreferencesKey("jamat_mask")
    val JAMAT_TIMES = stringPreferencesKey("jamat_times")
    val JAMAT_LEAD = intPreferencesKey("jamat_lead")
    val JUMMAH = intPreferencesKey("jummah_minutes")
    val PRAYED = stringSetPreferencesKey("prayed_log")
    val TASBIH_COUNT = intPreferencesKey("tasbih_count")
    val TASBIH_TARGET = intPreferencesKey("tasbih_target")
    val ONBOARDED = booleanPreferencesKey("onboarded")
    val KEEP_ALIVE = booleanPreferencesKey("keep_alive")
    val WIDGET_STYLE = stringPreferencesKey("widget_style")
    val WIDGET_DARK = booleanPreferencesKey("widget_dark")
    val QAZA_SINCE = longPreferencesKey("qaza_since")
    val QAZA_DONE = stringSetPreferencesKey("qaza_done")
    val HIJRI_ADJ = intPreferencesKey("hijri_adjust")
    val APP_LANG = stringPreferencesKey("app_lang")
    val AZAN = stringPreferencesKey("azan_uri")
    val AZAN_FAJR = stringPreferencesKey("azan_fajr_uri")
    val DIGEST_ON = booleanPreferencesKey("digest_on")
    val DIGEST_MORNING = intPreferencesKey("digest_morning")
    val DIGEST_EVENING = intPreferencesKey("digest_evening")
    val PRAYER_OFFSETS = stringPreferencesKey("prayer_offsets")
}

class SettingsStore(context: Context) {
    private val ctx = context.applicationContext
    private val d = AppSettings()

    val flow: Flow<AppSettings> = ctx.dataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { p ->
            AppSettings(
                design = p[Keys.DESIGN] ?: d.design,
                notesPrivate = p[Keys.NOTES_PRIVATE] ?: d.notesPrivate,
                accent = p[Keys.ACCENT] ?: d.accent,
                themeMode = p[Keys.THEME] ?: d.themeMode,
                appIcon = (p[Keys.APP_ICON] ?: d.appIcon).let { id ->
                    // icons from older versions no longer exist: fall back to the default
                    if (id.startsWith("Custom") || id in setOf("Mihrab", "Clock", "Nightdome", "Focus", "Qibla", "Checklist", "Khatam", "Calendar", "Fanous", "Hourglass", "Fajr", "Rings")) id else d.appIcon
                },
                lockEnabled = p[Keys.LOCK] ?: d.lockEnabled,
                lockTimeoutSec = p[Keys.LOCK_TIMEOUT] ?: d.lockTimeoutSec,
                secureScreen = p[Keys.SECURE_SCREEN] ?: d.secureScreen,
                voiceReply = p[Keys.VOICE_REPLY] ?: d.voiceReply,
                voiceLang = p[Keys.VOICE_LANG] ?: d.voiceLang,
                cityName = p[Keys.CITY] ?: d.cityName,
                lat = p[Keys.LAT] ?: d.lat,
                lng = p[Keys.LNG] ?: d.lng,
                tzId = p[Keys.TZ] ?: d.tzId,
                method = p[Keys.METHOD] ?: d.method,
                hanafi = p[Keys.HANAFI] ?: d.hanafi,
                prayerNotify = p[Keys.PRAYER_NOTIFY] ?: d.prayerNotify,
                alarmSound = p[Keys.ALARM_SOUND] ?: d.alarmSound,
                alarmVoice = p[Keys.ALARM_VOICE] ?: d.alarmVoice,
                alarmVibrate = p[Keys.ALARM_VIBRATE] ?: d.alarmVibrate,
                vibePattern = p[Keys.VIBE_PATTERN] ?: d.vibePattern,
                alarmSeconds = p[Keys.ALARM_SECONDS] ?: d.alarmSeconds,
                reminderTone = p[Keys.TONE_REMINDER] ?: d.reminderTone,
                jamatTone = p[Keys.TONE_JAMAT] ?: d.jamatTone,
                jamatMask = p[Keys.JAMAT_MASK] ?: d.jamatMask,
                jamatMinutes = parseJamat(p[Keys.JAMAT_TIMES]),
                jamatLeadMin = p[Keys.JAMAT_LEAD] ?: d.jamatLeadMin,
                jummahMinutes = p[Keys.JUMMAH] ?: d.jummahMinutes,
                prayed = p[Keys.PRAYED] ?: d.prayed,
                tasbihCount = p[Keys.TASBIH_COUNT] ?: d.tasbihCount,
                tasbihTarget = p[Keys.TASBIH_TARGET] ?: d.tasbihTarget,
                onboarded = p[Keys.ONBOARDED] ?: d.onboarded,
                widgetStyle = p[Keys.WIDGET_STYLE] ?: d.widgetStyle,
                widgetDark = p[Keys.WIDGET_DARK] ?: d.widgetDark,
                appLang = p[Keys.APP_LANG] ?: d.appLang,
                azanUri = p[Keys.AZAN] ?: d.azanUri,
                azanFajrUri = p[Keys.AZAN_FAJR] ?: d.azanFajrUri,
                digestOn = p[Keys.DIGEST_ON] ?: d.digestOn,
                digestMorning = p[Keys.DIGEST_MORNING] ?: d.digestMorning,
                digestEvening = p[Keys.DIGEST_EVENING] ?: d.digestEvening,
                prayerOffsets = parseOffsets(p[Keys.PRAYER_OFFSETS]),
                qazaSince = p[Keys.QAZA_SINCE] ?: d.qazaSince,
                qazaDone = p[Keys.QAZA_DONE] ?: d.qazaDone,
                hijriAdjust = p[Keys.HIJRI_ADJ] ?: d.hijriAdjust
            )
        }

    private fun parseOffsets(raw: String?): List<Int> {
        val parsed = raw?.split(",")?.mapNotNull { it.trim().toIntOrNull() }?.map { it.coerceIn(-120, 120) }
        return if (parsed != null && parsed.size == 6) parsed else d.prayerOffsets
    }

    private fun parseJamat(raw: String?): List<Int> {
        val parsed = raw?.split(",")?.mapNotNull { it.trim().toIntOrNull() }?.map { it.coerceIn(0, 1439) }
        return if (parsed != null && parsed.size == 5) parsed else DefaultJamatMinutes
    }

    suspend fun <T> set(key: Preferences.Key<T>, value: T) {
        ctx.dataStore.edit { it[key] = value }
    }

    suspend fun setPlace(name: String, lat: Double, lng: Double, tz: String) {
        ctx.dataStore.edit {
            it[Keys.CITY] = name
            it[Keys.LAT] = lat
            it[Keys.LNG] = lng
            it[Keys.TZ] = tz
        }
    }

    suspend fun updateJamat(index: Int, minutes: Int?, enable: Boolean?) {
        if (index !in 0..4) return
        ctx.dataStore.edit { prefs ->
            val list = parseJamat(prefs[Keys.JAMAT_TIMES]).toMutableList()
            if (minutes != null) list[index] = minutes.coerceIn(0, 1439)
            val mask = prefs[Keys.JAMAT_MASK] ?: 0
            val bit = 1 shl index
            prefs[Keys.JAMAT_TIMES] = list.joinToString(",")
            prefs[Keys.JAMAT_MASK] = when (enable) {
                true -> mask or bit
                false -> mask and bit.inv()
                null -> mask
            }
        }
    }

    suspend fun togglePrayer(day: Long, index: Int) {
        if (index !in 0..4) return
        ctx.dataStore.edit { prefs ->
            val check = "$day:$index"
            val logged = prefs[Keys.PRAYED].orEmpty().toMutableSet()
            if (!logged.add(check)) logged.remove(check)
            prefs[Keys.PRAYED] = logged.filter { (it.substringBefore(':').toLongOrNull() ?: 0) >= day - 120 }.toSet()
        }
    }

    /** Always update the latest stored value, including taps made in the launcher. */
    suspend fun countTasbih(delta: Int = 1): Pair<Int, Int> {
        val saved = ctx.dataStore.edit { prefs ->
            val before = (prefs[Keys.TASBIH_COUNT] ?: 0).toLong()
            prefs[Keys.TASBIH_COUNT] = (before + delta).coerceIn(0, Int.MAX_VALUE.toLong()).toInt()
        }
        return (saved[Keys.TASBIH_COUNT] ?: 0) to (saved[Keys.TASBIH_TARGET] ?: d.tasbihTarget)
    }

    suspend fun setJamat(minutes: List<Int>, mask: Int) {
        ctx.dataStore.edit {
            it[Keys.JAMAT_TIMES] = minutes.joinToString(",")
            it[Keys.JAMAT_MASK] = mask
        }
    }
}
