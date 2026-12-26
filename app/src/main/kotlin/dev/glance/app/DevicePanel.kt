package dev.glance.app

import android.os.Build
import android.text.format.Formatter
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.glance.core.DeviceHealth

@Composable
fun DevicePanel(health: DeviceHealth?) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth > 620.dp
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(Build.MODEL, color = Paper, fontSize = 24.sp, fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f))
                Text(stringResource(R.string.os_version, Build.VERSION.RELEASE), color = Muted)
            }
            if (health == null) {
                LinearProgressIndicator()
                return@Column
            }
            if (wide) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    PowerPanel(health, Modifier.weight(1f))
                    ResourcePanel(health, Modifier.weight(1f))
                }
            } else {
                PowerPanel(health, Modifier.fillMaxWidth())
                ResourcePanel(health, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun PowerPanel(health: DeviceHealth, modifier: Modifier) {
    Column(modifier.panel(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Mark(Glyph.Bolt, Mint, 20.dp)
            Text(stringResource(R.string.battery), color = Paper, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            health.charging?.let {
                Text(stringResource(health.chargeLabel()),
                    color = Muted, fontSize = 13.sp)
            }
        }
        Text(health.batteryPercent?.let { "$it%" } ?: "—", color = Mint,
            fontSize = 46.sp, lineHeight = 48.sp, fontWeight = FontWeight.Light)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            repeat(30) { i ->
                val color = if (i * 100 < (health.batteryPercent ?: 0) * 30) Mint else Border
                Spacer(Modifier.height(18.dp).weight(1f).background(color, CircleShape))
            }
        }
        Row {
            Text(stringResource(R.string.battery_temperature), color = Muted, fontSize = 14.sp,
                modifier = Modifier.weight(1f))
            Text(health.batteryTempC?.let { "%.1f °C".format(it) } ?: "—", color = Paper)
        }
    }
}

@Composable
private fun ResourcePanel(health: DeviceHealth, modifier: Modifier) {
    Column(modifier.panel(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Usage(R.string.memory, health.memoryAvailableBytes, health.memoryTotalBytes, Lilac)
        Usage(R.string.storage, health.storageFreeBytes, health.storageTotalBytes, Mint)
    }
}

@Composable
private fun Usage(label: Int, available: Long, total: Long, color: Color) {
    val context = LocalContext.current
    val used = (total - available).coerceIn(0, total.coerceAtLeast(0))
    val ratio = used.toFloat() / total.coerceAtLeast(1)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(stringResource(label), color = Paper, fontWeight = FontWeight.Medium)
            Text("%.0f%%".format(ratio * 100), color = color)
        }
        Box(Modifier.fillMaxWidth().height(7.dp).background(Border, CircleShape)) {
            Spacer(Modifier.fillMaxHeight().fillMaxWidth(ratio).background(color, CircleShape))
        }
        Text(stringResource(R.string.usage, Formatter.formatShortFileSize(context, used),
            Formatter.formatShortFileSize(context, total)), color = Muted, fontSize = 13.sp)
    }
}

fun Modifier.panel() = background(SurfaceColor, RoundedCornerShape(24.dp)).padding(20.dp)

fun DeviceHealth.chargeLabel() = when {
    charging == true && batteryPercent == 100 -> R.string.charged
    charging == true -> R.string.charging
    externallyPowered -> R.string.plugged
    else -> R.string.discharging
}
