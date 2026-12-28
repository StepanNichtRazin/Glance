package dev.glance.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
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
fun ClockPanel(health: DeviceHealth?, seconds: Boolean, artwork: Boolean) {
    val time by remember(seconds) { ticks(seconds) }.collectAsStateWithLifecycle(remember { ZonedDateTime.now() })
    val locale = LocalConfiguration.current.locales[0]
    val dateFormat = remember(locale) { DateTimeFormatter.ofPattern("EEEE, d MMMM", locale) }
    val date = time.format(dateFormat).replaceFirstChar { it.titlecase(locale) }
    val minute = remember(time.hour, time.minute) {
        buildAnnotatedString {
            append(time.hour.toString().padStart(2, '0'))
            withStyle(SpanStyle(color = Amber)) { append(":") }
            append(time.minute.toString().padStart(2, '0'))
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val wide = maxWidth > maxHeight * 1.14f
        val face = minOf(maxWidth, maxHeight * .95f, 550.dp)
        val compact = wide && maxHeight < 180.dp
        val digit = when {
            compact -> minOf(maxWidth * .195f, maxHeight * .71f)
            wide -> minOf(maxHeight * .58f, maxWidth * .235f)
            else -> face * .298f
        }
        val caption = if (wide) (digit.value * .14f).coerceIn(14f, 23f)
            else (face.value * .048f).coerceIn(14f, 21f)
        val second = time.second.toString().padStart(2, '0')
        val spokenTime = if (seconds) "${minute.text}:$second" else minute.text
        val index = if (seconds) time.second else time.minute
        val position = when {
            !artwork || compact -> 0f
            wide -> -.75f
            else -> -.25f
        }
        Box(
            modifier = Modifier.align(BiasAlignment(0f, position))
                .then(if (wide) Modifier.fillMaxWidth() else Modifier.size(face)),
            contentAlignment = Alignment.Center,
        ) {
            if (!wide) TickRing(index)
            val captionSize = with(density) { caption.dp.toSp() }
            val clock: @Composable () -> Unit = {
                Text(
                    minute,
                    modifier = Modifier.clearAndSetSemantics { contentDescription = spokenTime },
                    color = Paper, maxLines = 1,
                    style = TextStyle(
                        fontSize = with(density) { digit.toSp() }, lineHeight = with(density) { (digit * 1.06f).toSp() },
                        letterSpacing = with(density) { (digit * -.05f).toSp() },
                        fontWeight = FontWeight.Normal, fontFeatureSettings = "tnum",
                        shadow = Shadow(Ink.copy(alpha = .35f), Offset(0f, 3f), 18f),
                    ),
                )
            }
            val dateLine: @Composable () -> Unit = {
                Text(date, color = Paper.copy(alpha = .92f), fontSize = captionSize,
                    lineHeight = captionSize * 1.25f, fontWeight = FontWeight.Medium, maxLines = 1)
            }
            val scale: @Composable () -> Unit = {
                val offset = time.offset.id.removeSuffix(":00").takeUnless { it == "Z" }.orEmpty()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ProgressScale(index, if (compact) 125.dp else digit * 1.86f)
                    Spacer(Modifier.width(12.dp))
                    Text(if (seconds) second else "UTC$offset", color = Paper, fontSize = captionSize * .85f,
                        lineHeight = captionSize * 1.1f,
                        modifier = if (seconds) Modifier.clearAndSetSemantics {} else Modifier,
                        fontWeight = FontWeight.Medium, maxLines = 1)
                }
            }
            if (compact) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    clock()
                    Spacer(Modifier.width(24.dp))
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        dateLine()
                        scale()
                        if (this@BoxWithConstraints.maxHeight >= 82.dp) PowerLine(health, compact = true)
                    }
                }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        dateLine()
                        if (wide && health?.batteryPercent != null && this@BoxWithConstraints.maxWidth >= 500.dp) {
                            Spacer(Modifier.width(14.dp))
                            PowerLine(health, compact = true)
                        }
                    }
                    Spacer(Modifier.height(if (wide) 1.dp else face * .02f))
                    clock()
                    if (wide) scale() else {
                        Spacer(Modifier.height(face * .03f))
                        PowerLine(health)
                    }
                }
            }
        }
    }
}

@Composable
private fun PowerLine(health: DeviceHealth?, compact: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (health?.externallyPowered == true) Mark(Glyph.Bolt, Healthy, 16.dp)
        health?.batteryPercent?.let { Text("$it%", color = Paper, fontSize = 14.sp, fontWeight = FontWeight.Medium) }
        if (!compact) health?.charging?.let {
            Text(stringResource(health.chargeLabel()), color = Paper.copy(alpha = .87f), fontSize = 14.sp,
                style = TextStyle(shadow = Shadow(Ink, blurRadius = 9f)), maxLines = 1)
        }
    }
}

@Composable
private fun ProgressScale(value: Int, width: Dp) {
    Canvas(Modifier.width(width).height(20.dp)) {
        for (i in 0 until 60) {
            val x = i * size.width / 59f
            val h = (if (i % 5 == 0) 3.5.dp else 1.6.dp).toPx()
            if (i == value) drawCircle(Amber, 2.8.dp.toPx(), Offset(x,center.y))
            else drawLine(if (i < value) Paper else Sky.copy(alpha = .55f),
                Offset(x, center.y - h), Offset(x, center.y + h), 1.25.dp.toPx(), StrokeCap.Round)
        }
    }
}

@Composable
private fun TickRing(value: Int) {
    Canvas(Modifier.fillMaxSize()) {
        val r = size.minDimension * .475f
        drawCircle(Sky.copy(alpha = .16f), r, style = Stroke(1.dp.toPx()))
        drawArc(Sky, -90f, value * 6f, false, center - Offset(r,r),
            androidx.compose.ui.geometry.Size(r*2, r*2), style = Stroke(1.7.dp.toPx(), cap = StrokeCap.Round))
        for (i in 0 until 60) {
            rotate(i * 6f) {
                val major = i % 5 == 0
                val point = Offset(center.x, center.y - r)
                val color = if (major) Paper else Sky.copy(alpha = if (i < value) .88f else .38f)
                drawLine(color, point + Offset(0f, r * .058f),
                    point + Offset(0f, r * if (major) .13f else .087f),
                    if (major) 2.dp.toPx() else 1.3.dp.toPx(), StrokeCap.Round)
                if (i == value) {
                    drawCircle(Brush.radialGradient(listOf(Amber.copy(alpha = .5f),Color.Transparent),
                        point, 16.dp.toPx()), 16.dp.toPx(), point)
                    drawCircle(Amber, 5.dp.toPx(), point)
                }
            }
        }
    }
}
