package dev.glance.app

import android.os.Build
import android.text.format.Formatter
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.glance.core.DeviceHealth
import kotlin.math.roundToInt

@Composable
fun DevicePanel(health: DeviceHealth?) {
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val wide = maxWidth > 610.dp * LocalDensity.current.fontScale
        val compact = wide && maxHeight < 320.dp
        Column(
            Modifier.widthIn(max = if (wide) 1040.dp else 560.dp).fillMaxWidth()
                .verticalScroll(rememberScrollState()).padding(vertical = if (compact) 6.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(Build.MODEL, color = Paper, fontSize = 24.sp, lineHeight = 29.sp, fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.6).sp, modifier = Modifier.weight(1f))
                Text(stringResource(R.string.os_version, Build.VERSION.RELEASE), color = Muted, fontSize = 13.sp)
            }
            if (health == null) {
                LinearProgressIndicator()
            } else if (wide) {
                Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    PowerPanel(health, Modifier.weight(1f).fillMaxHeight(), compact)
                    ResourcePanel(health, Modifier.weight(1f).fillMaxHeight(), compact)
                }
            } else {
                PowerPanel(health, Modifier.fillMaxWidth(), false)
                ResourcePanel(health, Modifier.fillMaxWidth(), false)
            }
        }
    }
}

@Composable
private fun PowerPanel(health: DeviceHealth, modifier: Modifier, compact: Boolean) {
    val percent = health.batteryPercent
    val accent = if (percent != null && percent < 20 && !health.externallyPowered) Amber else Healthy
    Column(
        modifier.background(Brush.verticalGradient(listOf(Color(0xFF1B2F4A), SurfaceColor)), RoundedCornerShape(24.dp))
            .padding(horizontal = 20.dp, vertical = if (compact) 14.dp else 20.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 14.dp, Alignment.CenterVertically),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Mark(Glyph.Bolt, accent, 20.dp)
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.battery), color = Paper, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            Spacer(Modifier.weight(1f))
            health.charging?.let { Text(stringResource(health.chargeLabel()), color = Muted, fontSize = 13.sp) }
        }
        val height = if (compact) 110.dp else 164.dp
        Box(Modifier.fillMaxWidth().height(height), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val r = minOf(size.width / 2.15f, size.height * .57f)
                val pivot = Offset(center.x, size.height * .61f)
                for (i in 0 until 60) {
                    rotate(-128f + i * (256f / 59), pivot) {
                        val color = if (i < ((percent ?: 0) * .6f).roundToInt()) lerp(Sky, accent, i / 59f)
                            else Border
                        drawLine(color, pivot - Offset(0f, r), pivot - Offset(0f, r * .82f),
                            r * .034f, StrokeCap.Round)
                    }
                }
            }
            Text(percent?.let { "$it%" } ?: "—", color = Paper,
                fontSize = with(LocalDensity.current) { (height * .32f).toSp() },
                fontWeight = FontWeight.Medium, letterSpacing = (-1.5).sp,
                modifier = Modifier.offset(y = height * .09f))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.battery_temperature), color = Muted, fontSize = 14.sp,
                modifier = Modifier.weight(1f))
            Text(health.batteryTempC?.let { "%.1f °C".format(it) } ?: "—", color = Paper, fontSize = 16.sp)
        }
    }
}

@Composable
private fun ResourcePanel(health: DeviceHealth, modifier: Modifier, compact: Boolean) {
    Column(
        modifier.background(SurfaceColor, RoundedCornerShape(24.dp)).padding(20.dp),
        verticalArrangement = Arrangement.SpaceEvenly,
    ) {
        Usage(R.string.memory, health.memoryAvailableBytes, health.memoryTotalBytes, Sky)
        HorizontalDivider(Modifier.padding(vertical = if (compact) 10.dp else 18.dp), color = Border)
        Usage(R.string.storage, health.storageFreeBytes, health.storageTotalBytes, Lilac)
    }
}

@Composable
private fun Usage(label: Int, available: Long, total: Long, color: Color) {
    val context = LocalContext.current
    val used = (total - available).coerceIn(0, total.coerceAtLeast(0))
    val ratio = used.toFloat() / total.coerceAtLeast(1)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(label), color = Paper, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            Text(if (total > 0) "%.0f%%".format(ratio * 100) else "—", color = color, fontSize = 20.sp,
                fontWeight = FontWeight.Medium)
        }
        Box(Modifier.fillMaxWidth().height(7.dp).background(Border, CircleShape)) {
            Spacer(Modifier.fillMaxHeight().fillMaxWidth(ratio)
                .background(Brush.horizontalGradient(listOf(color.copy(alpha = .66f), color)), CircleShape))
        }
        Text(if (total > 0) stringResource(R.string.usage, Formatter.formatShortFileSize(context, used),
            Formatter.formatShortFileSize(context, total)) else "—", color = Muted, fontSize = 13.sp)
    }
}

fun DeviceHealth.chargeLabel() = when {
    charging == true && batteryPercent == 100 -> R.string.charged
    charging == true -> R.string.charging
    externallyPowered -> R.string.plugged
    else -> R.string.discharging
}
