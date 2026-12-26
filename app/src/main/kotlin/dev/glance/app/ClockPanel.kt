package dev.glance.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.glance.core.DeviceHealth
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow

private fun ticks(seconds: Boolean) = flow {
    val interval = if (seconds) 1_000L else 60_000L
    while (true) {
        emit(ZonedDateTime.now())
        delay(interval - System.currentTimeMillis() % interval)
    }
}

@Composable
fun ClockPanel(health: DeviceHealth?, seconds: Boolean) {
    val time by remember(seconds) { ticks(seconds) }.collectAsStateWithLifecycle(remember { ZonedDateTime.now() })
    val locale = LocalConfiguration.current.locales[0]
    val dateFormat = remember(locale) { DateTimeFormatter.ofPattern("EEEE, d MMMM", locale) }
    val date = time.format(dateFormat).replaceFirstChar { it.titlecase(locale) }
    val minute = time.format(DateTimeFormatter.ofPattern("HH:mm"))
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val wide = maxWidth > maxHeight * 1.25f
        val diameter = if (wide) minOf(maxHeight * 0.94f, maxWidth * 0.33f)
            else minOf(maxWidth * 0.98f, maxHeight * 0.93f)
        if (wide) {
            Row(
                Modifier.fillMaxWidth(0.94f), horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ClockFace(minute, date, minOf(this@BoxWithConstraints.maxWidth * 0.58f, this@BoxWithConstraints.maxHeight * 1.75f).value, health)
                Box(Modifier.size(diameter), contentAlignment = Alignment.Center) {
                    TickRing(if (seconds) time.second else time.minute)
                    val value = if (seconds) "%02d".format(time.second) else "UTC" + time.offset.id.replace(":00", "")
                    Text(value, color = Mint, fontWeight = FontWeight.Light,
                        fontSize = with(LocalDensity.current) { (diameter * if (seconds) 0.37f else 0.15f).toSp() })
                }
            }
        } else {
            Box(Modifier.size(diameter), contentAlignment = Alignment.Center) {
                TickRing(if (seconds) time.second else time.minute)
                ClockFace(minute, date, diameter.value * 0.78f, health)
            }
        }
    }
}

@Composable
private fun ClockFace(value: String, date: String, width: Float, health: DeviceHealth?) {
    val digit = with(LocalDensity.current) { (width * 0.398f).dp.toSp() }
    val small = (width / 17).coerceIn(11f, 20f)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(date, color = Muted, fontSize = small.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        Text(value, color = Paper, fontSize = digit, lineHeight = digit * 1.13f,
            letterSpacing = (-0.045).sp * digit.value, fontWeight = FontWeight.Light, maxLines = 1)
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (health?.charging == true) Mark(Glyph.Bolt, Mint, (small + 3).dp)
            health?.batteryPercent?.let { Text("$it%", color = Mint, fontSize = small.sp) }
            if (health?.charging != null) {
                Spacer(Modifier.width(8.dp))
                Text(stringResource(health.chargeLabel()),
                    color = Muted, fontSize = small.sp)
            }
        }
    }
}

@Composable
private fun TickRing(value: Int) {
    Canvas(Modifier.fillMaxSize()) {
        val radius = size.minDimension / 2f - 6.dp.toPx()
        drawCircle(Border, radius * 0.845f, style = Stroke(0.65.dp.toPx()))
        for (i in 0 until 60) {
            rotate(i * 6f) {
                val major = i % 5 == 0
                val point = Offset(center.x, center.y - radius)
                if (i == value) {
                    drawCircle(Mint, 4.dp.toPx(), point + Offset(0f, 4.dp.toPx()))
                } else {
                    val length = radius * if (major) 0.11f else 0.05f
                    val color = if (i < value) Mint else if (major) Muted else Border
                    drawLine(color, point, point + Offset(0f, length),
                        if (major) 2.4.dp.toPx() else 1.5.dp.toPx(), StrokeCap.Round)
                }
            }
        }
    }
}
