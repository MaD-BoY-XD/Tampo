package com.personal.assistant.ui

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

/**
 * A gradient colour theme. [c1] is the bright accent used for text/icons on black,
 * [c2] is the second colour of the gradient. Big gradient surfaces use deeper versions so white text stays readable.
 */
data class GradientTheme(val name: String, val c1: Color, val c2: Color) {
    val deep1: Color get() = lerp(c1, Color.Black, 0.45f)
    val deep2: Color get() = lerp(c2, Color.Black, 0.35f)
    val bright: Brush get() = Brush.linearGradient(listOf(c1, c2))
    val hero: Brush get() = Brush.linearGradient(listOf(deep1, deep2))
}

val GradientThemes = listOf(
    GradientTheme("Jade", Color(0xFF40C6A2), Color(0xFF268C87)),
    GradientTheme("Aurora", Color(0xFF2DD4BF), Color(0xFF8B5CF6)),
    GradientTheme("Sunset", Color(0xFFFF9A3D), Color(0xFFEC4899)),
    GradientTheme("Ocean", Color(0xFF38BDF8), Color(0xFF3B5BDB)),
    GradientTheme("Emerald", Color(0xFF4ADE80), Color(0xFF0D9488)),
    GradientTheme("Royal", Color(0xFF818CF8), Color(0xFFD946EF)),
    GradientTheme("Ember", Color(0xFFFACC15), Color(0xFFEF4444)),
    GradientTheme("Rose", Color(0xFFFB7185), Color(0xFFA855F7)),
    GradientTheme("Mono", Color(0xFFF4F4F5), Color(0xFF71717A)),
    GradientTheme("Forest", Color(0xFF86EFAC), Color(0xFF15803D)),
    GradientTheme("Sky", Color(0xFF7DD3FC), Color(0xFF6366F1)),
    GradientTheme("Candy", Color(0xFFF9A8D4), Color(0xFF60A5FA)),
    GradientTheme("Gold", Color(0xFFFDE047), Color(0xFFD97706)),
    GradientTheme("Neon", Color(0xFF22D3EE), Color(0xFFA3E635)),
    GradientTheme("Peach", Color(0xFFFDBA74), Color(0xFFF472B6)),
    GradientTheme("Violet", Color(0xFFC084FC), Color(0xFF4F46E5)),
    GradientTheme("Crimson", Color(0xFFFB7185), Color(0xFFB91C1C))
)

fun gradientByName(name: String): GradientTheme = GradientThemes.firstOrNull { it.name == name } ?: GradientThemes.first()

val LocalGradient = staticCompositionLocalOf { GradientThemes.first() }
val ThemeGradient: GradientTheme @androidx.compose.runtime.Composable get() = LocalGradient.current

val ThemeModes = listOf("Black", "Dark", "Light", "System")

private val TampoTypography = Typography().let { t ->
    t.copy(
        titleLarge = t.titleLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
        titleMedium = t.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = t.labelLarge.copy(fontWeight = FontWeight.SemiBold),
        bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp)
    )
}

@Composable
fun AssistantTheme(accentName: String, mode: String, lang: String = "en", layout: String = "Mihrab", content: @Composable () -> Unit) {
    val dark = when (mode) {
        "Light" -> false
        "System" -> isSystemInDarkTheme()
        else -> true
    }
    val d = Design.from(layout)
    val g = gradientByName(accentName)
    // On light backgrounds the bright accent is too pale, so use a darker mix of it.
    val accent = when {
        dark -> lerp(g.c1, Color.White, .13f)
        g.name != "Jade" -> lerp(g.c1, Color.Black, .51f)
        d == Design.Agenda -> Color(0xFF954817)
        d == Design.Orbit -> Color(0xFF394E9F)
        d == Design.Mosaic -> Color(0xFF6243A6)
        else -> Color(0xFF096653)
    }
    val pureBlack = mode == "Black"
    // Paper and ink take a hint of the chosen colour, so every layout looks right in every colour.
    val paper = if (g.name == "Jade") d.paper else lerp(d.paper, g.c1, .08f)
    val ink = if (g.name == "Jade") d.ink else lerp(d.ink, lerp(g.c2, Color.Black, .72f), .9f)

    val scheme = if (dark) {
        darkColorScheme(
            primary = accent, onPrimary = Color.Black,
            secondary = g.c2, onSecondary = Color.White,
            secondaryContainer = accent.copy(alpha = 0.18f), onSecondaryContainer = accent,
            primaryContainer = accent.copy(alpha = 0.20f), onPrimaryContainer = Color.White,
            background = if (pureBlack) Color.Black else lerp(ink, Color.Black, .57f),
            onBackground = Color(0xFFF5F5F7),
            surface = if (pureBlack) Color(0xFF101013) else lerp(ink, Color.Black, .16f),
            onSurface = Color(0xFFF5F5F7),
            surfaceVariant = if (pureBlack) Color(0xFF16161C) else Color(0xFF20242C),
            onSurfaceVariant = Color(0xFFB2BBC0),
            surfaceContainer = if (pureBlack) Color(0xFF0E0E10) else Color(0xFF171A20),
            surfaceContainerHigh = if (pureBlack) Color(0xFF18181B) else Color(0xFF20242C),
            outline = Color(0xFF4A4A52),
            outlineVariant = if (pureBlack) Color(0xFF24242C) else Color(0xFF2C313A)
        )
    } else {
        lightColorScheme(
            primary = accent, onPrimary = Color.White,
            secondary = lerp(g.c2, Color.Black, 0.2f), onSecondary = Color.White,
            secondaryContainer = accent.copy(alpha = 0.14f), onSecondaryContainer = accent,
            primaryContainer = accent.copy(alpha = 0.16f), onPrimaryContainer = Color(0xFF111111),
            background = paper, onBackground = ink,
            surface = Color.White, onSurface = ink,
            surfaceVariant = lerp(ink, paper, .93f), onSurfaceVariant = lerp(ink, Color.White, .30f),
            surfaceContainer = Color.White, surfaceContainerHigh = Color(0xFFF0F0F4),
            outline = Color(0xFF9A9AA5), outlineVariant = lerp(ink, paper, .88f)
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !dark
                controller.isAppearanceLightNavigationBars = !dark
            }
        }
    }
    CompositionLocalProvider(
        LocalDesign provides d,
        LocalGradient provides g,
        LocalLang provides lang,
        androidx.compose.ui.platform.LocalLayoutDirection provides
            if (Langs.of(lang).rtl) androidx.compose.ui.unit.LayoutDirection.Rtl else androidx.compose.ui.unit.LayoutDirection.Ltr
    ) {
        MaterialTheme(colorScheme = scheme, typography = TampoTypography, content = content)
    }
}
