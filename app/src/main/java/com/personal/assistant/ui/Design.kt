package com.personal.assistant.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.assistant.data.AppSettings
import com.personal.assistant.data.Keys
import kotlin.math.*

/** Layout, geometry and type are independent of the user's accent and light/dark choice. */
enum class Design(val radius: Int, val heading: FontFamily, val paper: Color, val ink: Color) {
    Mihrab(22, FontFamily.Serif, Color(0xFFF7F7F0), Color(0xFF112F2A)),
    Agenda(9, FontFamily.SansSerif, Color(0xFFFCF9F3), Color(0xFF33291F)),
    Orbit(30, FontFamily.SansSerif, Color(0xFFF1F3FC), Color(0xFF1C2549)),
    Mosaic(18, FontFamily.SansSerif, Color(0xFFF5F3FC), Color(0xFF2D2545));

    companion object {
        fun from(name: String) = entries.firstOrNull { it.name == name } ?: Mihrab
    }
}

val LocalDesign = staticCompositionLocalOf { Design.Mihrab }
val design: Design @Composable get() = LocalDesign.current

@Composable
fun LayoutChooser(vm: AssistantViewModel, s: AppSettings) {
    Text("Layout", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    Design.entries.chunked(2).forEach { pair ->
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (d in pair) {
                val chosen = s.design == d.name
                val shape = RoundedCornerShape(16.dp)
                val ink = if (chosen) MaterialTheme.colorScheme.primary else Muted
                Column(Modifier.weight(1f).clip(shape).background(MaterialTheme.colorScheme.surface)
                    .border(if (chosen) 2.dp else 1.dp, if (chosen) ink else MaterialTheme.colorScheme.outlineVariant, shape)
                    .clickable(role = Role.RadioButton) { vm.setSetting(Keys.DESIGN, d.name) }.padding(10.dp)) {
                    Canvas(Modifier.fillMaxWidth().height(66.dp).clip(RoundedCornerShape(9.dp)).background(d.paper)) {
                        scale(size.width / 120f, size.height / 66f, Offset.Zero) {
                            fun panel(x: Float, y: Float, w: Float, h: Float, col: Color) =
                                drawRoundRect(col, Offset(x,y),Size(w,h),CornerRadius(4f))
                            val pale = d.ink.copy(.13f)
                            when (d) {
                                Design.Mihrab -> {
                                    panel(6f,5f,108f,34f,Color(0xff115c51))
                                    drawCircle(Color(0xfff6d496),8f,Offset(91f,20f))
                                    panel(14f,14f,23f,3f,Color.White.copy(.65f))
                                    panel(14f,22f,36f,8f,Color.White)
                                    repeat(5) { drawCircle(Color(0xff467669), 5f, Offset(16f+22f*it,52f)) }
                                }
                                Design.Agenda -> {
                                    panel(8f,6f,47f,7f,d.ink)
                                    repeat(4) { i ->
                                        val y = 21f+11*i
                                        panel(8f,y,20f,4f,Color(0xffb77546))
                                        drawCircle(d.ink,2.5f,Offset(36f,y+2f))
                                        panel(45f,y,if (i%2==0) 66f else 44f,4f,pale)
                                    }
                                }
                                Design.Orbit -> {
                                    panel(0f,0f,120f,66f,Color(0xff182447))
                                    drawCircle(Color(0xff7788ba),24f,Offset(60f,33f),style=Stroke(2f))
                                    drawArc(Color(0xffb3efdb),-90f,220f,false,Offset(36f,9f),Size(48f,48f),style=Stroke(3f))
                                    panel(46f,30f,28f,6f,Color.White)
                                }
                                Design.Mosaic -> {
                                    panel(6f,5f,60f,56f,Color(0xffb3e7cf))
                                    panel(71f,5f,43f,25f,Color(0xffcfc3fa))
                                    panel(71f,35f,43f,26f,Color(0xfff6ccad))
                                    drawCircle(Color.White,10f,Offset(26f,25f))
                                    panel(15f,45f,34f,6f,d.ink)
                                }
                            }
                        }
                    }
                    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(d.name, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        if (chosen) Icon(Icons.Default.Check, "Selected", tint = ink, modifier = Modifier.size(17.dp))
                    }
                }
            }
        }
    }
    Spacer(Modifier.height(16.dp))
}

/** A small architectural illustration, drawn directly at display resolution. */
@Composable
internal fun Skyline(modifier: Modifier, mirrored: Boolean = false) {
    val g = ThemeGradient
    val jade = g.name == "Jade"
    val mint = if (jade) Color(0xff91dfc4) else lerp(g.c1, Color.White, .45f)
    val deep = if (jade) Color(0xff073b37) else lerp(g.deep1, Color.Black, .45f)
    val dark = if (jade) Color(0xff052e2e) else lerp(g.deep1, Color.Black, .62f)
    val ocean = if (jade) Color(0xff286b60) else lerp(g.c2, Color.Black, .35f)
    val skyTop = if (jade) Color(0xff317e73) else lerp(g.c2, Color.Black, .10f)
    val skyMid = if (jade) Color(0xff78baa0) else lerp(g.c1, Color.White, .35f)
    Canvas(modifier) {
        // Coordinates are in a 182 x 196 artboard. Anchor the minarets to the lower edge.
        val factor = min(size.height / 196f, size.width / 182f)
        val gold = Color(0xFFFFDF9B)
        fun star(x: Float, y: Float, r: Float) {
            val star = Path()
            repeat(8) {
                val a = it * PI / 4
                val radius = if (it%2 == 0) r else r*.26f
                val px = x + cos(a).toFloat()*radius
                val py = y + sin(a).toFloat()*radius
                if (it == 0) star.moveTo(px,py) else star.lineTo(px,py)
            }
            star.close()
            drawPath(star,gold)
        }
        fun arch(x: Float, top: Float, half: Float, h: Float) = Path().apply {
            moveTo(x-half,top+h)
            lineTo(x-half,top+half*.98f)
            cubicTo(x-half,top+half*.58f,x-half*.56f,top+half*.22f,x,top)
            cubicTo(x+half*.56f,top+half*.22f,x+half,top+half*.58f,x+half,top+half*.98f)
            lineTo(x+half,top+h)
            close()
        }
        fun tower(x: Float, y: Float, k: Float, col: Color) {
            translate(x,y) {
                scale(k,k, Offset.Zero) {
                    drawRect(col, Offset(-4f,32f), Size(8f,135f))
                    drawRect(col, Offset(-3f,17f), Size(6f,16f))
                    drawRect(col, Offset(-5.5f,18f), Size(11f,2f))
                    drawRect(col, Offset(-6f,30f), Size(12f,3f))
                    drawRect(gold.copy(.7f),Offset(-4f,34f),Size(8f,1f))
                    drawRect(gold, Offset(-.7f,22f), Size(1.4f,5f))
                    drawPath(Path().apply { moveTo(-4f,17f); lineTo(0f,3f); lineTo(4f,17f); close() },col)
                    drawLine(gold,Offset(0f,0f),Offset(0f,5f),.8f)
                    drawCircle(gold,1f,Offset(0f,1f))
                }
            }
        }
        fun dome(x: Float, y: Float, r: Float, col: Color) {
            drawPath(Path().apply {
                moveTo(x-r,y)
                cubicTo(x-r*1.24f,y-r*.75f,x-r*.42f,y-r*.87f,x,y-r*1.37f)
                cubicTo(x+r*.42f,y-r*.87f,x+r*1.24f,y-r*.75f,x+r,y)
                close()
            },col)
            drawLine(gold,Offset(x,y-r*1.35f),Offset(x,y-r*1.35f-8f),.9f)
            drawCircle(gold,1.45f,Offset(x,y-r*1.35f-3.2f))
            drawRect(col,Offset(x-r-1f,y),Size(r*2+2,80f))
            drawLine(gold.copy(.55f),Offset(x-r-1,y),Offset(x+r+1,y),1f)
        }
        scale(if (mirrored) -1f else 1f,1f) {
            translate(size.width-182*factor,size.height-196*factor) {
                scale(factor,factor,Offset.Zero) {
                    val portal = arch(108f,17f,67f,184f)
                    drawPath(arch(108f,9f,74f,194f),gold.copy(.42f),style=Stroke(.7f))
                    drawPath(arch(108f,13f,70f,188f),gold.copy(.20f),style=Stroke(.7f))
                    clipPath(portal) {
                        drawRect(Brush.verticalGradient(listOf(skyTop,skyMid,Color(0xfff0bd79)),30f,171f),size=Size(186f,202f))
                        drawCircle(gold.copy(.14f),31f,Offset(113f,64f))
                        drawCircle(gold.copy(.23f),24f,Offset(113f,64f))
                        drawCircle(Color(0xffffe4aa),18f,Offset(113f,64f))
                        drawPath(Path().apply {
                            moveTo(15f,124f); lineTo(60f,99f); lineTo(110f,133f); lineTo(165f,90f); lineTo(193f,111f); lineTo(193f,210f); lineTo(15f,210f); close()
                        },ocean.copy(.45f))
                        drawPath(Path().apply {
                            moveTo(10f,141f); quadraticTo(45f,102f,108f,143f); quadraticTo(159f,114f,185f,118f); lineTo(188f,202f); lineTo(10f,202f); close()
                        },ocean)
                    }
                    drawPath(portal,gold.copy(.73f),style=Stroke(.85f))
                    star(28f,54f,4f); star(55f,31f,2f); star(136f,23f,2f); star(71f,66f,2.5f)
                    star(160f,39f,4f); star(143f,55f,2f); star(11f,113f,2f); star(100f,40f,1.4f)
                    tower(62f,71f,.94f,deep)
                    tower(157f,56f,1.10f,deep)
                    dome(72f,147f,17f,deep)
                    dome(148f,147f,16f,deep)
                    dome(111f,134f,30f,dark)
                    drawRect(dark,Offset(48f,152f),Size(130f,50f))
                    for (i in 0..8) {
                        val x = 55f + i*14f
                        drawPath(arch(x,159f,4.1f,21f),if (i%3 == 1) gold.copy(.88f) else mint.copy(.36f))
                    }
                    drawPath(arch(111f,141f,13f,48f),ocean)
                    drawPath(arch(111f,145f,10f,42f),gold)
                    drawPath(Path().apply {
                        moveTo(-10f,196f); quadraticTo(47f,162f,103f,179f); quadraticTo(149f,189f,202f,149f)
                        lineTo(202f,199f); close()
                    },deep)
                    drawPath(Path().apply {
                        moveTo(21f,196f); quadraticTo(141f,163f,192f,179f); lineTo(192f,199f); close()
                    },dark)
                }
            }
        }
    }
}


/** Colours for Orbit and Mosaic that follow the chosen accent. Jade keeps each layout's original palette. */
class Tints(
    val mint: Color, val orbitA: Color, val orbitB: Color,
    val violet: Color, val green: Color, val peach: Color, val blue: Color, val sand: Color, val ink: Color
)

val tints: Tints
    @Composable get() {
        val g = ThemeGradient
        if (g.name == "Jade") return Tints(
            Color(0xffaeefd7), Color(0xff141d3d), Color(0xff263d69),
            Color(0xffded4fb), Color(0xffbae7d2), Color(0xffffd6b4), Color(0xffc6dfef), Color(0xfff4e7b8), Color(0xff262839)
        )
        val mid = lerp(g.c1, g.c2, .5f)
        return Tints(
            mint = lerp(g.c1, Color.White, .55f),
            orbitA = lerp(g.deep1, Color.Black, .55f),
            orbitB = lerp(g.deep1, g.c2, .35f),
            violet = lerp(g.c2, Color.White, .72f),
            green = lerp(g.c1, Color.White, .72f),
            peach = lerp(lerp(mid, Color(0xFFFFB27A), .55f), Color.White, .70f),
            blue = lerp(mid, Color.White, .78f),
            sand = lerp(lerp(g.c1, Color(0xFFF4D87A), .5f), Color.White, .65f),
            ink = lerp(Color(0xff262839), g.deep2, .35f)
        )
    }


/** Round emblem: a crescent (a "C") inside a gradient circle, with a small star. */
@Composable
fun CrescentBadge(size: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) {
    val g = ThemeGradient
    Canvas(modifier.size(size)) {
        val r = this.size.minDimension / 2f
        val c = center
        drawCircle(Brush.linearGradient(listOf(g.c1, g.c2)), r)
        drawCircle(Color.White.copy(.30f), r - r * .03f, style = Stroke(r * .06f))
        val moon = Path().apply { addOval(Rect(c, r * .52f)) }
        val cut = Path().apply { addOval(Rect(Offset(c.x + r * .26f, c.y - r * .08f), r * .46f)) }
        drawPath(Path.combine(PathOperation.Difference, moon, cut), Color.White)
        drawCircle(Color.White, r * .075f, Offset(c.x + r * .36f, c.y - r * .30f))
    }
}
