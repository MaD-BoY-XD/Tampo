package com.personal.assistant.ui

import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

object Qibla {
    private const val KAABA_LAT = 21.4225
    private const val KAABA_LNG = 39.8262

    /** Direction to the Kaaba in degrees, clockwise from true north. */
    fun bearing(lat: Double, lng: Double): Float {
        val p1 = Math.toRadians(lat)
        val p2 = Math.toRadians(KAABA_LAT)
        val dl = Math.toRadians(KAABA_LNG - lng)
        val y = sin(dl) * cos(p2)
        val x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dl)
        return ((Math.toDegrees(atan2(y, x)) + 360.0) % 360.0).toFloat()
    }
}

/** A live compass card. The sensor only runs while this screen is visible, so it costs no battery in the background. */
@Composable
fun QiblaSection(lat: Double, lng: Double) {
    SectionTitle("Qibla direction")
    AppCard { QiblaCompass(lat, lng) }
}

@Composable
private fun QiblaCompass(lat: Double, lng: Double) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val bearing = remember(lat, lng) { Qibla.bearing(lat, lng) }
    var heading by remember { mutableFloatStateOf(0f) }
    var available by remember { mutableStateOf(true) }

    DisposableEffect(owner, lat, lng) {
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        if (sensor == null) {
            available = false
            onDispose { }
        } else {
            val declination = GeomagneticField(lat.toFloat(), lng.toFloat(), 0f, System.currentTimeMillis()).declination
            val rot = FloatArray(9)
            val ori = FloatArray(3)
            var smooth = 0f
            var first = true
            val listener = object : SensorEventListener {
                override fun onSensorChanged(e: SensorEvent) {
                    SensorManager.getRotationMatrixFromVector(rot, e.values)
                    SensorManager.getOrientation(rot, ori)
                    val az = ((Math.toDegrees(ori[0].toDouble()) + declination + 360.0) % 360.0).toFloat()
                    if (first) { smooth = az; first = false } else {
                        var d = az - smooth
                        if (d > 180f) d -= 360f
                        if (d < -180f) d += 360f
                        smooth = (smooth + d * 0.15f + 360f) % 360f
                    }
                    heading = smooth
                }
                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
            }
            fun on() { sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI) }
            fun off() { sm.unregisterListener(listener) }
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_START) on() else if (event == Lifecycle.Event.ON_STOP) off()
            }
            owner.lifecycle.addObserver(observer)
            if (owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) on()
            onDispose { owner.lifecycle.removeObserver(observer); off() }
        }
    }

    val diff = ((bearing - heading + 540f) % 360f) - 180f
    val aligned = available && abs(diff) <= 4f
    val primary = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.outlineVariant
    val ink = MaterialTheme.colorScheme.onSurface
    val gold = Color(0xFFFFC857)
    val green = Color(0xFF34D399)
    val north = Color(0xFFEF4444)

    val measurer = rememberTextMeasurer()
    val g = ThemeGradient
    val ring = if (aligned) green else primary
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Canvas(Modifier.size(280.dp)) {
            val c = center
            val r = size.minDimension / 2f - 6.dp.toPx()
            // soft glow and a double ring
            drawCircle(Brush.radialGradient(listOf(ring.copy(alpha = if (aligned) .30f else .14f), Color.Transparent), c, r * 1.12f), r * 1.12f, c)
            drawCircle(ring.copy(alpha = .85f), r, c, style = Stroke(3.dp.toPx()))
            drawCircle(track, r - 22.dp.toPx(), c, style = Stroke(1.dp.toPx()))
            rotate(-heading, c) {
                for (i in 0 until 72) {
                    val a = Math.toRadians(i * 5.0)
                    val major = i % 18 == 0
                    val len = if (major) 14.dp.toPx() else if (i % 6 == 0) 9.dp.toPx() else 5.dp.toPx()
                    val dx = sin(a).toFloat()
                    val dy = -cos(a).toFloat()
                    drawLine(
                        ink.copy(alpha = if (major) 0.85f else 0.30f),
                        Offset(c.x + dx * (r - 6.dp.toPx()), c.y + dy * (r - 6.dp.toPx())),
                        Offset(c.x + dx * (r - 6.dp.toPx() - len), c.y + dy * (r - 6.dp.toPx() - len)),
                        strokeWidth = 2.dp.toPx()
                    )
                }
                // N, E, S, W stay upright while the dial turns
                listOf("N" to 0.0, "E" to 90.0, "S" to 180.0, "W" to 270.0).forEach { (label, deg) ->
                    val a = Math.toRadians(deg)
                    val pos = Offset(c.x + sin(a).toFloat() * (r - 38.dp.toPx()), c.y - cos(a).toFloat() * (r - 38.dp.toPx()))
                    val layout = measurer.measure(label, TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Bold, color = if (label == "N") north else ink.copy(alpha = .75f)))
                    rotate(heading, pos) {
                        drawText(layout, topLeft = Offset(pos.x - layout.size.width / 2f, pos.y - layout.size.height / 2f))
                    }
                }
                // line towards the Kaaba and the Kaaba itself, kept upright
                val qa = Math.toRadians(bearing.toDouble())
                val kaabaAt = Offset(c.x + sin(qa).toFloat() * (r - 62.dp.toPx()), c.y - cos(qa).toFloat() * (r - 62.dp.toPx()))
                drawLine(
                    (if (aligned) green else gold).copy(alpha = .8f), c, kaabaAt, strokeWidth = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f)), cap = StrokeCap.Round
                )
                rotate(heading, kaabaAt) { kaaba(kaabaAt, 15.dp.toPx(), aligned) }
            }
            // fixed pointer at the top and a hub in the middle
            val pointer = Path().apply {
                moveTo(c.x, c.y - r - 3.dp.toPx())
                lineTo(c.x - 10.dp.toPx(), c.y - r + 15.dp.toPx())
                lineTo(c.x + 10.dp.toPx(), c.y - r + 15.dp.toPx())
                close()
            }
            drawPath(pointer, ring)
            drawCircle(Brush.linearGradient(listOf(g.c1, g.c2)), 9.dp.toPx(), c)
            drawCircle(Color.White.copy(alpha = .9f), 3.dp.toPx(), c)
        }
        Spacer(Modifier.height(10.dp))
        Text(
            when {
                !available -> "Qibla is ${bearing.toInt()}° from north"
                aligned -> "You are facing the Qibla"
                diff > 0 -> "Turn ${abs(diff).toInt()}° to the right"
                else -> "Turn ${abs(diff).toInt()}° to the left"
            },
            fontWeight = FontWeight.Bold, fontSize = 17.sp, textAlign = TextAlign.Center,
            color = if (aligned) green else MaterialTheme.colorScheme.onSurface
        )
        Text(
            if (available) "Hold the phone flat. If the arrow looks wrong, move it in a figure 8 to calibrate."
            else "No compass sensor on this phone.",
            color = Muted, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp)
        )
    }
}


/** A small Kaaba: black cube, gold band and door. Drawn at [center] with half-size [s]. */
private fun DrawScope.kaaba(center: Offset, s: Float, glow: Boolean) {
    if (glow) drawCircle(Color(0xFF34D399).copy(alpha = .35f), s * 1.5f, center)
    val half = s * .70f
    val top = Offset(center.x - half, center.y - half)
    drawRoundRect(Color(0xFF14141A), top, Size(half * 2, half * 2), CornerRadius(s * .12f))
    drawRect(Color.White.copy(alpha = .10f), top, Size(half * 2, half * .20f))
    drawRect(Color(0xFFE5B84B), Offset(center.x - half, center.y - half * .46f), Size(half * 2, half * .26f))
    drawRoundRect(Color(0xFFE5B84B), Offset(center.x + half * .10f, center.y + half * .02f), Size(half * .36f, half * .66f), CornerRadius(s * .05f))
}
