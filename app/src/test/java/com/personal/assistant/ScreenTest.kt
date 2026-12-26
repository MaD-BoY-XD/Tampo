package com.personal.assistant

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import com.personal.assistant.data.*
import com.personal.assistant.ui.*
import com.personal.assistant.notify.AlarmInfo
import com.personal.assistant.notify.AlarmScreen
import com.personal.assistant.widget.*
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h892dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenTest {
    // Robolectric replaces its SQLite connection pool between test applications.
    @org.junit.Before fun isolateDatabase() {
        AppDatabase::class.java.getDeclaredField("INSTANCE").apply { isAccessible = true }.set(null, null)
    }

    @get:Rule val hostKeys = LocalKeyRule()
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val vm get() = ViewModelProvider(rule.activity)[AssistantViewModel::class.java]

    @Test fun screensOpen() {
        rule.waitUntil(30000) { vm.settings.value != null }
        rule.waitForIdle()
        capture("Setup", rule.activity.window.decorView)
        val context = rule.activity.application
        val db = AppDatabase.get(context)
        val store = SettingsStore(context)
        runBlocking {
            val now = System.currentTimeMillis()
            db.taskDao().upsert(TaskEntity(title = Secret("Review project milestones"), details = SecretBox(""), priority = 2, dueAt = now + 3_600_000))
            db.taskDao().upsert(TaskEntity(title = Secret("Plan tomorrow’s study session"), details = SecretBox(""), dueAt = now + 7_200_000))
            db.taskDao().upsert(TaskEntity(title = Secret("Pick up groceries"), details = SecretBox("")))
            db.habitDao().upsert(HabitEntity(name = Secret("Read Quran")))
            db.habitDao().upsert(HabitEntity(name = Secret("Evening walk")))
            db.reminderDao().upsert(ReminderEntity(title = Secret("Call home"), triggerAt = now + 5_400_000))
            store.set(Keys.JAMAT_MASK, 31)
            store.set(Keys.TASBIH_COUNT, 18)
            store.set(Keys.PRAYED, setOf("${java.time.LocalDate.now(java.time.ZoneId.of("Asia/Karachi")).toEpochDay()}:0"))
        }
        vm.finishOnboarding()
        rule.waitUntil(30000) { vm.settings.value?.onboarded == true }
        rule.waitUntil(30000) { vm.tasks.value.size == 3 && vm.reminders.value.size == 1 }
        for (d in Design.entries) {
            runBlocking { store.set(Keys.DESIGN, d.name) }
            rule.waitUntil(30000) { vm.settings.value?.design == d.name }
            rule.waitForIdle()
            rule.onAllNodesWithText("Next prayer", substring = true).onFirst().assertExists()
            capture(d.name, rule.activity.window.decorView)
        }
        runBlocking { store.set(Keys.DESIGN, Design.Mihrab.name) }
        rule.waitUntil(30000) { vm.settings.value?.design == Design.Mihrab.name }
        for ((mode, lang) in listOf("Dark" to "en", "Black" to "ur", "Light" to "ar", "Light" to "en")) {
            runBlocking { store.set(Keys.THEME, mode); store.set(Keys.APP_LANG, lang) }
            rule.waitUntil(30000) { vm.settings.value?.themeMode == mode && vm.settings.value?.appLang == lang }
            rule.waitForIdle()
            rule.onAllNodesWithText(Strings.tr(lang,"Next prayer"), substring = true).onFirst().assertExists()
            capture("Home-$mode-$lang", rule.activity.window.decorView)
        }
        for (screen in Screen.entries.sortedBy { it == Screen.Notes }) {
            rule.runOnIdle { vm.go(screen) }
            rule.waitForIdle()
            assertTrue(rule.onAllNodes(hasText("", substring = true)).fetchSemanticsNodes().isNotEmpty())
            capture(screen.name, rule.activity.window.decorView)
            if (screen == Screen.Tasbih) {
                runBlocking { WidgetUpdater.tasbihTap(context) }
                rule.waitUntil(30000) { vm.settings.value?.tasbihCount == 19 }
                rule.waitForIdle()
                rule.onNodeWithText("19").performClick()
                rule.waitUntil(30000) { vm.settings.value?.tasbihCount == 20 }
                rule.onNodeWithText("Undo one").performClick()
                rule.waitUntil(30000) { vm.settings.value?.tasbihCount == 19 }
                runBlocking { store.set(Keys.TASBIH_COUNT, 18) }
            }
            if (screen == Screen.Prayer) {
                rule.onNodeWithText("Jamat").performClick()
                rule.waitForIdle()
                rule.onNodeWithText("Friday (Jummah)").assertExists()
                capture("Jamat", rule.activity.window.decorView)
                rule.onNodeWithText("Tools").performClick()
                rule.waitForIdle()
                rule.onNodeWithText("Qibla direction").assertExists()
                capture("Tools", rule.activity.window.decorView)
            }
            if (screen == Screen.Settings) {
                for (page in SettingsPage.entries) {
                    rule.runOnIdle { vm.openSettings(page) }
                    rule.waitForIdle()
                    rule.onNodeWithText("All settings").assertExists()
                    capture("Settings-"+page.name, rule.activity.window.decorView)
                }
            }
        }
        rule.onNodeWithText("Private notes").assertExists()
        rule.onNodeWithText("Search notes").assertDoesNotExist()
        runBlocking {
            db.noteDao().upsert(NoteEntity(title = Secret("Private journal"), body = Secret("Synthetic note only")))
        }
        rule.onNodeWithText("Private journal").assertDoesNotExist()
        rule.runOnIdle { vm.openNotes() }
        rule.waitUntil(30000) { rule.onAllNodesWithText("Private journal").fetchSemanticsNodes().isNotEmpty() }
        rule.waitForIdle()
        rule.onNodeWithText("Search notes").assertExists()
        rule.runOnIdle { vm.onAppBackgrounded() }
        rule.waitForIdle()
        rule.onNodeWithText("Search notes").assertDoesNotExist()
        rule.onNodeWithText("Private journal").assertDoesNotExist()
        assertFalse(vm.notesUnlocked.value)
        rule.runOnIdle { vm.go(Screen.Home) }
        rule.waitForIdle()
    }

}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h892dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetTest {
    @Test fun widgetsInflate() {
        val ctx: Application = org.robolectric.RuntimeEnvironment.getApplication()
        val dims = mapOf("Prayer" to (340 to 164), "Square" to (160 to 160),
            "Tower" to (160 to 340), "Tick" to (340 to 112), "Tasbih" to (160 to 160))
        val host = FrameLayout(ctx)
        val compact = mapOf("Prayer" to (250 to 110), "Square" to (110 to 110),
            "Tower" to (110 to 250), "Tick" to (250 to 70), "Tasbih" to (110 to 110))
        val today = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Karachi")).toEpochDay()
        for (style in listOf("Paper", "Glass", "Gradient", "Scene", "Transparent")) {
          for ((index, sizes) in listOf(dims, compact).withIndex()) {
            for ((type, size) in sizes) {
                val settings = AppSettings(widgetStyle = style, jamatMask = 31, tasbihCount = 18,
                    prayed = setOf("$today:0", "$today:1", "$today:2"))
                val (cls, rv) = when (type) {
                    "Prayer" -> PrayerWidget::class.java to WidgetUpdater.buildPrayer(ctx, settings)
                    "Square" -> SquareWidget::class.java to WidgetUpdater.buildSquare(ctx, settings)
                    "Tower" -> TowerWidget::class.java to WidgetUpdater.buildTower(ctx, settings)
                    "Tick" -> TickWidget::class.java to WidgetUpdater.buildTick(ctx, settings)
                    else -> TasbihWidget::class.java to WidgetUpdater.buildTasbih(ctx, settings)
                }
                WidgetUpdater.compact(rv, cls, size.second, size.first, settings)
                val view = rv.apply(ctx, host)
                val d = ctx.resources.displayMetrics.density
                val w = (size.first * d).toInt()
                val h = (size.second * d).toInt()
                view.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
                view.layout(0, 0, w, h)
                assertNotNull(view.findViewById<View>(R.id.root))
                capture("widget-$type-$style" + if (index > 0) "-small" else "", view)
            }
          }
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h892dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AlarmScreenTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    @Test fun snoozeAndSwipe() {
        var stops = 0
        var snoozes = 0
        rule.setContent {
            AssistantTheme("Jade", "Black") {
                AlarmScreen(AlarmInfo("Jamat", "Dhuhr jamat in 5 minutes", -1L, "jamat", 1),
                    0, "en", { stops++ }, { snoozes++ })
            }
        }
        rule.waitForIdle()
        capture("Alarm", rule.activity.window.decorView)
        rule.onNodeWithText("Snooze 5 minutes").performClick()
        rule.runOnIdle { assertEquals(1, snoozes); assertEquals(0, stops) }
        rule.onNodeWithContentDescription("Swipe up to dismiss the alarm").performTouchInput {
            swipe(center, center.copy(y = center.y - 280f), durationMillis = 400)
        }
        rule.runOnIdle { assertEquals(1, stops) }
    }
}

private fun capture(name: String, view: View) {
        val output = System.getProperty("tampo.snapshots").orEmpty()
        if (output.isEmpty()) return
        val file = File(output, "$name.png")
        file.parentFile?.mkdirs()
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }

