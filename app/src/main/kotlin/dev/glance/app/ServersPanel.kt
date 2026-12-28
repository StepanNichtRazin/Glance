package dev.glance.app

import android.text.format.DateFormat
import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.glance.core.DeviceProfile
import dev.glance.core.Metrics
import dev.glance.core.MetricsIssue
import java.io.IOException
import java.util.Date
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ServersPanel(model: DashboardModel) {
    val profiles by model.profiles.collectAsStateWithLifecycle()
    var editId by rememberSaveable { mutableStateOf<String?>(null) }
    var writing by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    fun write(operation: suspend () -> Unit) {
        if (writing) return
        writing = true
        scope.launch {
            try {
                operation()
                editId = null
            } catch (_: IOException) {
                Toast.makeText(context, R.string.store_failed, Toast.LENGTH_LONG).show()
            } finally {
                writing = false
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
        if (profiles.isEmpty()) {
            EmptyServers { editId = "" }
        } else {
            LazyVerticalGrid(
                columns = if (profiles.size == 1) GridCells.Fixed(1) else GridCells.Adaptive(336.dp),
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(vertical = 8.dp),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.servers),
                            modifier = Modifier.weight(1f),
                            color = Paper,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.6).sp,
                        )
                        AddButton(compact = true) { editId = "" }
                    }
                }
                items(profiles, key = { it.id }) { profile ->
                    ServerCard(profile, model, onEdit = { editId = profile.id }) { message ->
                        scope.launch {
                            snackbar.currentSnackbarData?.dismiss()
                            snackbar.showSnackbar(resources.getString(message))
                        }
                    }
                }
            }
        }
        SnackbarHost(snackbar, modifier = Modifier.align(Alignment.BottomCenter))
    }
    editId?.let { id ->
        val original = profiles.firstOrNull { it.id == id }
        if (id.isEmpty() || original != null) {
            ProfileEditor(
                initial = original,
                onDismiss = { if (!writing) editId = null },
                onSave = { profile, login -> write { model.save(profile, login) } },
                onDelete = { original?.let { write { model.remove(it) } } },
            )
        }
    }
}

@Composable
private fun EmptyServers(onAdd: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val wide = maxWidth >= 500.dp && maxHeight < maxWidth * 0.85f
        val artwork = if (wide) minOf(maxWidth * 0.38f, maxHeight * 1.25f, 332.dp)
            else minOf(maxWidth * 0.92f, maxHeight * 0.52f, 320.dp)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            if (wide) {
                Row(
                    Modifier.widthIn(max = 760.dp).fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    ServerOrbit(Modifier.width(artwork).aspectRatio(1.48f))
                    Spacer(Modifier.width(24.dp))
                    EmptyCopy(Modifier.weight(1f).widthIn(max = 390.dp), true, onAdd)
                }
            } else {
                ServerOrbit(Modifier.width(artwork).aspectRatio(1.48f))
                Spacer(Modifier.height(18.dp))
                EmptyCopy(Modifier.widthIn(max = 350.dp), false, onAdd)
            }
        }
    }
}

@Composable
private fun EmptyCopy(modifier: Modifier, wide: Boolean, onAdd: () -> Unit) {
    val align = if (wide) TextAlign.Start else TextAlign.Center
    Column(modifier, horizontalAlignment = if (wide) Alignment.Start else Alignment.CenterHorizontally) {
        Text(
            stringResource(R.string.no_servers), color = Paper, fontSize = 24.sp, lineHeight = 29.sp,
            fontWeight = FontWeight.SemiBold, letterSpacing = (-0.6).sp, textAlign = align,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            stringResource(R.string.no_servers_copy), color = Muted, fontSize = 15.sp,
            lineHeight = 21.sp, textAlign = align,
        )
        Spacer(Modifier.height(if (wide) 18.dp else 24.dp))
        AddButton(onClick = onAdd)
    }
}

/** Static illustration. All geometry is in a 296 × 200 viewport. */
@Composable
private fun ServerOrbit(modifier: Modifier) {
    Canvas(modifier) {
        scale(size.width / 296f, pivot = Offset.Zero) {
            val origin = Offset(148f, 100f)
            drawCircle(
                Brush.radialGradient(listOf(Sky.copy(alpha = 0.21f), Color.Transparent), origin, 100f),
                radius = 100f, center = origin,
            )
            fun orbit(angle: Float, span: Float, node: Color) {
                rotate(angle, origin) {
                    drawOval(
                        Sky.copy(alpha = 0.28f), Offset(148f - span, 52f), Size(2 * span, 96f),
                        style = Stroke(width = 1f),
                    )
                    val point = Offset(148f + span, 100f)
                    drawCircle(node.copy(alpha = 0.12f), 10f, point)
                    drawCircle(node, 4f, point)
                }
            }
            orbit(-22f, 133f, Amber)
            orbit(201f, 113f, Lilac)
            fun star(x: Float, y: Float, r: Float) {
                drawLine(Sky, Offset(x, y - r), Offset(x, y + r), 1.5f, StrokeCap.Round)
                drawLine(Sky, Offset(x - r, y), Offset(x + r, y), 1.5f, StrokeCap.Round)
            }
            star(92f, 28f, 3f)
            star(236f, 113f, 5f)
            star(62f, 164f, 4f)
            drawCircle(Lilac, 1.8f, Offset(174f, 177f))
            drawCircle(Amber, 2.2f, Offset(42f, 109f))
            drawCircle(Sky, 1.8f, Offset(216f, 33f))

            fun facet(brush: Brush, a: Offset, b: Offset, c: Offset, d: Offset) {
                val path = Path().apply {
                    moveTo(a.x, a.y)
                    lineTo(b.x, b.y)
                    lineTo(c.x, c.y)
                    lineTo(d.x, d.y)
                    close()
                }
                drawPath(path, brush)
                drawPath(path, Sky.copy(alpha = 0.5f), style = Stroke(width = 0.8f))
            }
            for (deck in 2 downTo 0) {
                val y = 63f + deck * 30f
                val left = Offset(88f, y)
                val right = Offset(208f, y)
                val ridge = Offset(148f, y + 23f)
                val depth = Offset(0f, 20f)
                facet(
                    Brush.horizontalGradient(listOf(Color(0xFF3B5884), Color(0xFF233755)), 88f, 148f),
                    left, ridge, ridge + depth, left + depth,
                )
                facet(
                    Brush.horizontalGradient(listOf(SurfaceColor, Color(0xFF293F68)), 148f, 208f),
                    ridge, right, right + depth, ridge + depth,
                )
                facet(
                    Brush.linearGradient(listOf(Sky, Color(0xFF4E70AA)), left, right),
                    left, Offset(148f, y - 23f), right, ridge,
                )
                drawCircle(if (deck == 0) Amber else Paper, 2.1f, Offset(98f, y + 14f))
                drawLine(Sky, Offset(108f, y + 17.5f), Offset(132f, y + 27f), 2f, StrokeCap.Round)
                repeat(6) { i ->
                    val p = Offset(169f + 5.2f * i, y + 21f - 2f * i)
                    drawLine(Sky.copy(alpha = 0.6f), p, p + Offset(0f, 8f), 1.4f, StrokeCap.Round)
                }
            }
        }
    }
}

@Composable
private fun AddButton(compact: Boolean = false, onClick: () -> Unit) {
    val label = stringResource(R.string.add_server)
    val action = Modifier.testTag("addServer")
    if (compact) {
        FilledIconButton(onClick, modifier = action.size(48.dp)) {
            Mark(Glyph.Plus, Ink, 21.dp, label)
        }
    } else {
        Button(
            onClick, modifier = action.heightIn(min = 48.dp),
            shape = RoundedCornerShape(16.dp),
        ) {
            Mark(Glyph.Plus, Ink, 19.dp)
            Spacer(Modifier.width(8.dp))
            Text(label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun ServerCard(
    profile: DeviceProfile,
    model: DashboardModel,
    onEdit: () -> Unit,
    notify: (Int) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var revision by remember(profile) { mutableIntStateOf(0) }
    var waking by remember(profile) { mutableStateOf(false) }
    val reading by key(profile, revision) {
        remember { model.latency(profile) }.collectAsStateWithLifecycle(initialValue = null)
    }
    val latency = reading?.value
    val stateColor = when {
        reading == null -> Muted
        latency != null -> Healthy
        else -> Amber
    }
    Column(
        Modifier.fillMaxWidth().background(SurfaceColor, RoundedCornerShape(22.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Mark(Glyph.Server, Sky, 25.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(profile.name, color = Paper, fontWeight = FontWeight.SemiBold, fontSize = 20.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${profile.host}:${profile.port}", color = Muted, fontSize = 13.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = { revision++ }, enabled = reading != null) {
                Mark(Glyph.Refresh, if (reading == null) Muted else Sky, 19.dp, stringResource(R.string.refresh))
            }
            IconButton(onClick = onEdit, modifier = Modifier.testTag("editServer")) {
                Mark(Glyph.Edit, Muted, 24.dp, stringResource(R.string.edit_server))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.size(8.dp).background(stateColor, CircleShape))
            Spacer(Modifier.width(8.dp))
            Text(when {
                reading == null -> stringResource(R.string.checking)
                latency != null -> stringResource(R.string.online, latency)
                else -> stringResource(R.string.port_down)
            }, color = stateColor, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
        if (profile.metricsUrl != null) {
            key(profile, revision) {
                val sample by remember { model.measurements(profile) }
                    .collectAsStateWithLifecycle(initialValue = null)
                if (sample == null) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                } else {
                    val reading = requireNotNull(sample)
                    if (reading.value != null) {
                        Measurements(reading.value, reading.isStale())
                    } else {
                        val label = when (reading.issue) {
                            MetricsIssue.SIGN_IN -> R.string.metrics_sign_in
                            MetricsIssue.FORBIDDEN -> R.string.metrics_denied
                            MetricsIssue.KEY_UNAVAILABLE -> R.string.metrics_reenter
                            null -> R.string.metrics_failed
                        }
                        Text(stringResource(label), color = Amber)
                    }
                }
            }
        }
        if (profile.mac != null) {
            Button(
                onClick = {
                    waking = true
                    scope.launch {
                        try {
                            if (model.wake(profile)) {
                                notify(R.string.wake_sent)
                                delay(6_000)
                                revision++
                            } else notify(R.string.wake_failed)
                        } finally {
                            waking = false
                        }
                    }
                },
                enabled = !waking,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.testTag("wake").heightIn(min = 48.dp),
            ) {
                Mark(Glyph.Power, if (waking) Muted else Ink, 18.dp)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.wake))
            }
        }
    }
}

@Composable
private fun Measurements(metrics: Metrics, stale: Boolean) {
    HorizontalDivider(color = Border)
    val cells = listOf(
        R.string.cpu to metrics.cpuPercent?.let { "%.0f%%".format(it) },
        R.string.memory to metrics.memoryPercent?.let { "%.0f%%".format(it) },
        R.string.temperature to metrics.temperatureC?.let { "%.1f °C".format(it) },
    )
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val compact = maxWidth < 296.dp * LocalDensity.current.fontScale
        if (compact) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                cells.forEach { (label, value) -> DetailRow(stringResource(label), value ?: "—") }
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                cells.forEach { (label, value) ->
                    val tint = when (label) {
                        R.string.cpu -> Sky
                        R.string.memory -> Lilac
                        else -> Paper
                    }
                    Column(Modifier.weight(if (label == R.string.temperature) 1.22f else 1f)) {
                        Text(stringResource(label), color = Muted, fontSize = 13.sp)
                        Text(
                            value ?: "—", color = if (stale || value == null) Muted else tint,
                            fontSize = 20.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.4).sp,
                        )
                    }
                }
            }
        }
    }
    val stamp = DateFormat.getTimeFormat(LocalContext.current).format(Date(metrics.sampledAtEpochMs))
    Text(
        if (stale) stringResource(R.string.stale) else stringResource(R.string.sampled, stamp),
        color = if (stale) Amber else Muted, fontSize = 13.sp,
    )
    ExtraMeasurements(metrics)
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Text(value, color = Paper, fontSize = 15.sp, textAlign = TextAlign.End,
            modifier = Modifier.weight(1f))
    }
}

@Composable
private fun ExtraMeasurements(metrics: Metrics) {
    val context = LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current
    val rows = buildList {
        fun percent(label: Int, value: Double?) {
            value?.let { add(resources.getString(label) to "%.1f%%".format(it)) }
        }
        fun rate(label: Int, value: Double?) {
            value?.let {
                val formatted = Formatter.formatShortFileSize(context, it.toLong())
                add(resources.getString(label) to resources.getString(R.string.per_second, formatted))
            }
        }
        percent(R.string.disk_used, metrics.diskPercent)
        percent(R.string.swap_used, metrics.swapPercent)
        percent(R.string.battery, metrics.batteryPercent)
        rate(R.string.download_rate, metrics.rxBytesPerSec)
        rate(R.string.upload_rate, metrics.txBytesPerSec)
        metrics.load1?.let { add(resources.getString(R.string.load_one) to "%.2f".format(it)) }
        metrics.uptimeSeconds?.toLong()?.let { seconds ->
            val duration = resources.getString(
                R.string.uptime_format, seconds / 86_400, seconds / 3_600 % 24, seconds / 60 % 60,
            )
            add(resources.getString(R.string.uptime) to duration)
        }
        metrics.gpuTemperatureC?.let { add("GPU" to "%.1f °C".format(it)) }
        metrics.nvme0TemperatureC?.let { add("NVMe 0" to "%.1f °C".format(it)) }
        metrics.nvme1TemperatureC?.let { add("NVMe 1" to "%.1f °C".format(it)) }
    }
    if (rows.isEmpty()) return
    var expanded by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { expanded = !expanded }) {
        Text(stringResource(if (expanded) R.string.less_metrics else R.string.more_metrics))
    }
    if (expanded) {
        HorizontalDivider(color = Border)
        rows.forEach { (label, value) -> DetailRow(label, value) }
    }
}
