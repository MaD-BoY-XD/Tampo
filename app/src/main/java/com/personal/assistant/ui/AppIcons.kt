package com.personal.assistant.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.FileProvider
import androidx.compose.ui.graphics.Color
import com.personal.assistant.R
import java.io.File
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat

/** One launcher icon the user can pick. Each has a matching <activity-alias> in the manifest. */
data class AppIcon(val id: String, val label: String, val aliasClass: String, val glyph: Int, val c1: Color, val c2: Color)

object AppIcons {
    val all = listOf(
        AppIcon("Mihrab", "Mihrab", "com.personal.assistant.IconAurora", R.drawable.ic_fg_mihrab, Color(0xFF12846E), Color(0xFF031F1D)),
        AppIcon("Clock", "Clock", "com.personal.assistant.IconClock", R.drawable.ic_fg_clock, Color(0xFF2250C8), Color(0xFF080D1E)),
        AppIcon("Nightdome", "Night dome", "com.personal.assistant.IconNightdome", R.drawable.ic_fg_nightdome, Color(0xFF43309A), Color(0xFF080C26)),
        AppIcon("Focus", "Focus timer", "com.personal.assistant.IconFocus", R.drawable.ic_fg_focus, Color(0xFF1F2937), Color(0xFF030712)),
        AppIcon("Qibla", "Qibla compass", "com.personal.assistant.IconQibla", R.drawable.ic_fg_qibla, Color(0xFF34343F), Color(0xFF09090D)),
        AppIcon("Checklist", "Checklist", "com.personal.assistant.IconChecklist", R.drawable.ic_fg_checklist, Color(0xFF14B8A6), Color(0xFF053D32)),
        AppIcon("Khatam", "Khatam star", "com.personal.assistant.IconKhatam", R.drawable.ic_fg_khatam, Color(0xFF7C3AED), Color(0xFFDB2777)),
        AppIcon("Calendar", "Planner", "com.personal.assistant.IconCalendar", R.drawable.ic_fg_calendar, Color(0xFFFB5E7E), Color(0xFFEA580C)),
        AppIcon("Fanous", "Lantern", "com.personal.assistant.IconFanous", R.drawable.ic_fg_fanous, Color(0xFFFB8A2E), Color(0xFF5E1B0A)),
        AppIcon("Hourglass", "Hourglass", "com.personal.assistant.IconHourglass", R.drawable.ic_fg_hourglass, Color(0xFF5145DC), Color(0xFF17143F)),
        AppIcon("Fajr", "Fajr sunrise", "com.personal.assistant.IconFajr", R.drawable.ic_fg_fajr, Color(0xFF2A1B6B), Color(0xFFFDBA4C)),
        AppIcon("Rings", "Habit rings", "com.personal.assistant.IconRings", R.drawable.ic_fg_rings, Color(0xFF23232E), Color(0xFF06060A))
    )

    /** Retired launcher entries. They stay in the manifest only as hidden stand-ins and are always switched off. */
    private val legacy = listOf("com.personal.assistant.IconMidnight", "com.personal.assistant.IconSunset", "com.personal.assistant.IconOcean", "com.personal.assistant.IconEmerald", "com.personal.assistant.IconRoyal", "com.personal.assistant.IconCrimson", "com.personal.assistant.IconGold", "com.personal.assistant.IconForest", "com.personal.assistant.IconSky", "com.personal.assistant.IconViolet", "com.personal.assistant.IconMono")


    /** Turns the chosen alias on and every other alias off. The launcher may need a few seconds to refresh. */
    fun apply(ctx: Context, id: String) {
        val pm = ctx.packageManager
        if (id.startsWith("Custom")) return // a photo cannot become the launcher icon; see CustomLogo
        val chosen = all.firstOrNull { it.id == id } ?: all.first()
        // enable the new one first so the app never has zero launcher entries
        pm.setComponentEnabledSetting(
            ComponentName(ctx.packageName, chosen.aliasClass),
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP
        )
        (all.filter { it.id != chosen.id }.map { it.aliasClass } + legacy).forEach { cls ->
            pm.setComponentEnabledSetting(
                ComponentName(ctx.packageName, cls),
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP
            )
        }
    }
}

/** Shares the installed Tampo APK with a friend (WhatsApp may block .apk files; Nearby Share, Bluetooth, Drive and Telegram work). */
fun shareApp(ctx: Context): Boolean = try {
    val src = File(ctx.applicationInfo.sourceDir)
    val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
    val out = File(dir, "Tampo.apk")
    src.copyTo(out, overwrite = true)
    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", out)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "application/vnd.android.package-archive"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TEXT, "Tampo – private tasks, habits, notes, reminders, prayer times and jamat alarms. Install this file (allow \"Install unknown apps\" when asked).")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    ctx.startActivity(Intent.createChooser(send, "Share Tampo").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    true
} catch (e: Exception) {
    false
}

/**
 * A photo from the gallery. Android does not let an app swap its launcher icon for any picture, so we do the two things
 * that are possible: use the photo as Tampo's logo inside the app, and add a home-screen shortcut that shows the photo.
 */
object CustomLogo {
    private fun file(ctx: Context) = File(ctx.filesDir, "custom_logo.png")

    fun save(ctx: Context, uri: Uri): Boolean = try {
        val src = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: return false
        val side = minOf(src.width, src.height)
        val square = Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side)
        val scaled = Bitmap.createScaledBitmap(square, 512, 512, true)
        file(ctx).outputStream().use { scaled.compress(Bitmap.CompressFormat.PNG, 100, it) }
        true
    } catch (e: Exception) {
        false
    }

    fun load(ctx: Context): Bitmap? = file(ctx).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }

    private fun circle(src: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
        Canvas(out).drawCircle(src.width / 2f, src.height / 2f, src.width / 2f, paint)
        return out
    }

    /** Asks the launcher to add a shortcut with the photo. Returns false if this launcher cannot do it. */
    fun pinShortcut(ctx: Context): Boolean {
        val bmp = load(ctx) ?: return false
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(ctx)) return false
        val info = ShortcutInfoCompat.Builder(ctx, "tampo_photo_" + System.currentTimeMillis())
            .setShortLabel("Tampo")
            .setIcon(IconCompat.createWithBitmap(circle(bmp)))
            .setIntent(Intent(ctx, com.personal.assistant.MainActivity::class.java).setAction(Intent.ACTION_MAIN))
            .build()
        return ShortcutManagerCompat.requestPinShortcut(ctx, info, null)
    }
}

/** The Tampo logo as the user picked it: a built-in icon or their own photo. Used in the side menu. */
@Composable
fun AppLogo(appIcon: String, size: Dp) {
    val ctx = LocalContext.current
    val shape = RoundedCornerShape(size * 0.3f)
    if (appIcon.startsWith("Custom")) {
        val bmp = remember(appIcon) { CustomLogo.load(ctx)?.asImageBitmap() }
        if (bmp != null) {
            Image(bmp, "Tampo logo", Modifier.size(size).clip(shape), contentScale = ContentScale.Crop)
            return
        }
    }
    val ic = AppIcons.all.firstOrNull { it.id == appIcon } ?: AppIcons.all.first()
    Box(Modifier.size(size).clip(shape).background(Brush.linearGradient(listOf(ic.c1, ic.c2))), contentAlignment = Alignment.Center) {
        Image(painterResource(ic.glyph), "Tampo logo", Modifier.size(size))
    }
}
