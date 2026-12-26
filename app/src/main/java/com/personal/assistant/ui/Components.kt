package com.personal.assistant.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.text.format.DateFormat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Calendar

val Muted: Color @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant

/** Standard card: a quiet raised surface with a hairline border. */
@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(design.radius.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .glassSurface(shape)
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(16.dp),
        content = content
    )
}

/** The one loud element on a screen: a card filled with the chosen gradient theme. */
@Composable
fun GradientCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(design.radius.dp)
    val g = ThemeGradient
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (g.name == "Jade") Brush.linearGradient(listOf(design.ink, lerp(design.ink, g.c2, .52f))) else g.hero)
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(20.dp),
        content = content
    )
}

@Composable
fun GradientButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true) {
    val shape = RoundedCornerShape(if (design == Design.Agenda) 9.dp else 24.dp)
    Row(
        modifier
            .clip(shape)
            .background(ThemeGradient.hero, shape)
            .let { if (enabled) it.clickable(onClick = onClick) else it }
            .heightIn(min = 46.dp)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, color = Color.White.copy(alpha = if (enabled) 1f else 0.5f), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    }
}

@Composable
fun GradientText(text: String, modifier: Modifier = Modifier, fontSize: Int = 22) {
    Text(text, modifier, fontFamily = design.heading, fontSize = fontSize.sp, fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface, letterSpacing = (-.6).sp)
}

@Composable
fun ScreenHeader(title: String, subtitle: String, action: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontFamily = design.heading, fontSize = 29.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp)
            Text(subtitle, color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
        }
        action?.invoke()
    }
}

@Composable
fun AddButton(onClick: () -> Unit) {
    GradientButton("Add", onClick, icon = Icons.Default.Add)
}

@Composable
fun SectionTitle(text: String, icon: ImageVector? = null) {
    val inCard = LocalInCard.current
    Row(Modifier.padding(top = if (inCard) 0.dp else 26.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) {
            Box(Modifier.size(32.dp).glassSurface(RoundedCornerShape(11.dp)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(10.dp))
        }
        Text(text, color = MaterialTheme.colorScheme.onSurface, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp)
    }
}

@Composable
fun EmptyState(title: String, subtitle: String) {
    Column(
        Modifier.fillMaxWidth().padding(top = 48.dp, start = 16.dp, end = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Text(subtitle, color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
    }
}

/** Selected chips are filled with the theme gradient and carry a check mark (never colour alone). */
@Composable
fun SelectChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(if (design == Design.Agenda) 9.dp else 24.dp)
    Row(
        modifier
            .clip(shape)
            .let {
                if (selected) it.background(ThemeGradient.hero)
                else it.glassSurface(shape)
            }
            .clickable(onClick = onClick)
            .heightIn(min = 42.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (selected) {
            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
            Spacer(Modifier.width(6.dp))
        }
        Text(label, fontSize = 13.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface)
    }
}

/** Round tick used for tasks and prayers: filled with the theme gradient when done. */
@Composable
fun RoundCheck(checked: Boolean, onClick: () -> Unit, size: androidx.compose.ui.unit.Dp = 28.dp) {
    Box(
        Modifier.size(size).clip(CircleShape)
            .let { if (checked) it.background(ThemeGradient.hero) else it.border(BorderStroke(2.dp, MaterialTheme.colorScheme.outline), CircleShape) }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (checked) Icon(Icons.Default.Check, "Done", tint = Color.White, modifier = Modifier.size(size * 0.6f))
    }
}

/** A circular progress ring with a label in the middle (used for habits). */
@Composable
fun ProgressRing(fraction: Float, label: String, modifier: Modifier = Modifier, size: androidx.compose.ui.unit.Dp = 84.dp) {
    val g = ThemeGradient
    val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val stroke = Stroke(width = this.size.minDimension * 0.13f, cap = StrokeCap.Round)
            val inset = stroke.width / 2
            val arcSize = Size(this.size.width - stroke.width, this.size.height - stroke.width)
            drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = stroke)
            if (fraction > 0f) drawArc(g.bright, -90f, 360f * fraction.coerceIn(0f, 1f), false, Offset(inset, inset), arcSize, style = stroke)
        }
        Text(label, fontWeight = FontWeight.Bold, fontSize = 16.sp)
    }
}

@Composable
fun ChipRow(content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        content = content
    )
}

@Composable
fun ConfirmDialog(
    title: String, text: String, confirmLabel: String = "Delete",
    onConfirm: () -> Unit, onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { Button(onClick = onConfirm) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/** Opens the system date picker followed by the time picker. */
fun pickDateTime(ctx: Context, initial: Long?, onPicked: (Long) -> Unit) {
    val c = Calendar.getInstance().apply { if (initial != null) timeInMillis = initial }
    DatePickerDialog(ctx, { _, y, m, d ->
        TimePickerDialog(ctx, { _, h, min ->
            val result = Calendar.getInstance().apply {
                set(y, m, d, h, min, 0)
                set(Calendar.MILLISECOND, 0)
            }
            onPicked(result.timeInMillis)
        }, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), DateFormat.is24HourFormat(ctx)).show()
    }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
}

/** Opens only the time picker. [minutes] = minutes after midnight. */
fun pickTime(ctx: Context, minutes: Int, onPicked: (Int) -> Unit) {
    TimePickerDialog(ctx, { _, h, m -> onPicked(h * 60 + m) }, minutes / 60, minutes % 60, DateFormat.is24HourFormat(ctx)).show()
}

fun Modifier.fullWidth(): Modifier = this.fillMaxWidth()


// ---------------------------------------------------------------------------------------------
// Glass look
// ---------------------------------------------------------------------------------------------

val isDarkTheme: Boolean @Composable get() = MaterialTheme.colorScheme.background.luminance() < 0.5f

/** Shared surface across task cards, note tiles, prayer sections and settings. */
@Composable
fun Modifier.glassSurface(shape: Shape = RoundedCornerShape(design.radius.dp)): Modifier {
    val c = MaterialTheme.colorScheme
    return this.clip(shape).background(c.surface).border(1.dp, c.outlineVariant, shape)
}

@Composable
fun GlassBackdrop(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() }
}

/** Thin rounded progress bar used on the hero cards. */
@Composable
fun SoftProgress(fraction: Float, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.22f))) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0.02f, 1f)).height(5.dp).clip(CircleShape).background(Color.White))
    }
}

/** A small number-and-label tile for the Home summary row. */
@Composable
fun StatTile(value: String, label: String, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    Column(
        modifier.glassSurface(RoundedCornerShape(20.dp))
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(horizontal = 14.dp, vertical = 14.dp)
    ) {
        Text(value, fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp)
        Text(label, color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
    }
}

/** A small tinted label, used for due dates, priority and repeat info on list rows. */
@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier) {
    Box(modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.14f)).padding(horizontal = 10.dp, vertical = 4.dp)) {
        Text(text, color = color, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** Big number plus progress ring: the summary card at the top of Tasks and Habits. */
@Composable
fun SummaryCard(label: String, headline: String, caption: String, fraction: Float) {
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label, color = Muted, fontSize = 13.sp)
                Text(headline, fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp, modifier = Modifier.padding(top = 2.dp))
                Text(caption, color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
            }
            ProgressRing(fraction.coerceIn(0f, 1f), "${(fraction.coerceIn(0f, 1f) * 100).toInt()}%", size = 66.dp)
        }
    }
}

/** Header above a group of list rows (Overdue, Today, Later ...). */
@Composable
fun GroupLabel(text: String, color: Color = Color.Unspecified) {
    Text(
        text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.3.sp,
        color = if (color == Color.Unspecified) Muted else color,
        modifier = Modifier.padding(top = 14.dp, bottom = 4.dp, start = 4.dp)
    )
}

/** Text fields that match the glass cards. */
@Composable
fun glassFieldColors(): TextFieldColors {
    val on = MaterialTheme.colorScheme.onSurface
    return OutlinedTextFieldDefaults.colors(
        focusedContainerColor = on.copy(alpha = 0.06f),
        unfocusedContainerColor = on.copy(alpha = 0.05f),
        unfocusedBorderColor = on.copy(alpha = 0.14f),
        focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.75f)
    )
}

val LocalInCard = compositionLocalOf { false }

/** One glass card per settings group; section titles inside it drop their big top margin. */
@Composable
fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    Spacer(Modifier.height(14.dp))
    AppCard {
        CompositionLocalProvider(LocalInCard provides true) { content() }
    }
}
