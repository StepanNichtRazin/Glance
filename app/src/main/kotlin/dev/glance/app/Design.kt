package dev.glance.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp

val Ink = Color(0xFF090F1E)
val SurfaceColor = Color(0xFF141E33)
val Border = Color(0xFF2C3B55)
val Paper = Color(0xFFF4F7FF)
val Muted = Color(0xFFABBAD4)
val Sky = Color(0xFFAAC5FF)
val Lilac = Color(0xFFBFAFFF)
val Amber = Color(0xFFFFBC91)

val Healthy = Color(0xFF82E2C3)

val GlanceColors = darkColorScheme(
    primary = Sky, onPrimary = Ink, secondary = Lilac, onSecondary = Ink,
    surface = SurfaceColor, background = Ink, onSurface = Paper, onBackground = Paper,
    surfaceContainerHigh = Color(0xFF18253D), surfaceContainer = SurfaceColor,
    onSurfaceVariant = Muted, outline = Color(0xFF7286A5), outlineVariant = Border,
    surfaceContainerLow = Color(0xFF101A2D), surfaceContainerHighest = Border,
    secondaryContainer = Border, onSecondaryContainer = Paper, surfaceTint = Sky,
    primaryContainer = Color(0xFF24395E), onPrimaryContainer = Sky,
)

enum class Glyph { Brand, Clock, Device, Server, Sliders, Bolt, Plus, Edit, Refresh, Power }

@Composable
fun Mark(glyph: Glyph, color: Color, dimension: Dp, label: String? = null) {
    Canvas(Modifier.size(dimension).semantics { if (label != null) contentDescription = label }) {
        scale(size.width / 24f, pivot = Offset.Zero) {
            val stroke = Stroke(width = 1.8f, cap = StrokeCap.Round)
            fun line(x: Int, y: Int, a: Int, b: Int, width: Float = 1.8f) {
                drawLine(color, Offset(x.toFloat(), y.toFloat()), Offset(a.toFloat(), b.toFloat()), width, StrokeCap.Round)
            }
            fun arc(start: Float, sweep: Float, width: Float) {
                drawArc(color, start, sweep, false, Offset(3f,3f), Size(18f,18f),
                    style = Stroke(width, cap = StrokeCap.Round))
            }
            when (glyph) {
                Glyph.Brand -> {
                    arc(0f, 315f, 3.2f)
                    line(21,12,14,12,3.2f)
                    drawCircle(Amber,1.8f,Offset(8.8f,12f))
                }
                Glyph.Clock -> {
                    drawCircle(color,9.5f,Offset(12f,12f), style = stroke)
                    line(12,7,12,12)
                    line(12,12,16,14)
                }
                Glyph.Server -> for (y in listOf(3f,14f)) {
                    drawRoundRect(color, Offset(2f,y),Size(20f,7f),CornerRadius(2f),style = stroke)
                    drawCircle(color,1f,Offset(6f,y+3.5f))
                }
                Glyph.Device -> {
                    drawRoundRect(color, Offset(5f,2f),Size(14f,20f),CornerRadius(3f),style = stroke)
                    line(11,19,13,19)
                }
                Glyph.Sliders -> for ((x,y) in listOf(8 to 7,16 to 17)) {
                    line(3,y,x-3,y)
                    line(x+3,y,21,y)
                    drawCircle(color,2.7f,Offset(x.toFloat(),y.toFloat()),style = stroke)
                }
                Glyph.Bolt -> {
                    line(14,2,5,13,2.5f)
                    line(5,13,18,11,2.5f)
                    line(18,11,10,22,2.5f)
                }
                Glyph.Plus -> { line(12,4,12,20); line(4,12,20,12) }
                Glyph.Edit -> for (x in listOf(5f,12f,19f)) drawCircle(color,1.65f,Offset(x,12f))
                Glyph.Refresh -> {
                    arc(-40f,300f,1.9f)
                    line(19,3,19,8)
                    line(14,8,19,8)
                }
                Glyph.Power -> { arc(-53f,286f,2f); line(12,2,12,11,2f) }
            }
        }
    }
}
