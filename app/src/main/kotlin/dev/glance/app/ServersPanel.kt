package dev.glance.app

import android.text.format.DateFormat
import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
            LazyColumn(
                Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
                contentPadding = PaddingValues(vertical = 14.dp),
            ) {
                item {
                    Box(Modifier.size(64.dp).background(Mint.copy(alpha = 0.1f), CircleShape),
                        contentAlignment = Alignment.Center) { Mark(Glyph.Server, Mint, 30.dp) }
                    Spacer(Modifier.height(18.dp))
                    Text(stringResource(R.string.no_servers), color = Paper, fontSize = 21.sp,
                        fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
                    Text(stringResource(R.string.no_servers_copy), color = Muted,
                        textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 350.dp).padding(14.dp))
                    AddButton { editId = "" }
                }
            }
        } else {
            LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(vertical = 8.dp)) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.servers), modifier = Modifier.weight(1f),
                            color = Paper, fontSize = 24.sp, fontWeight = FontWeight.Medium)
                        AddButton { editId = "" }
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
private fun AddButton(onClick: () -> Unit) {
    Button(onClick, modifier = Modifier.testTag("addServer").heightIn(min = 48.dp)) {
        Mark(Glyph.Plus, Ink, 19.dp)
        Spacer(Modifier.width(6.dp))
        Text(stringResource(R.string.add_server))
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
        latency != null -> Mint
        else -> Amber
    }
    Column(Modifier.fillMaxWidth().panel(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(profile.name, color = Paper, fontWeight = FontWeight.Medium, fontSize = 21.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${profile.host}:${profile.port}", color = Muted, fontSize = 14.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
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
            }, color = stateColor, fontSize = 15.sp)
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
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (profile.mac != null) {
                Button(onClick = {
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
                }, enabled = !waking, modifier = Modifier.testTag("wake").heightIn(min = 48.dp)) {
                    Mark(Glyph.Power, if (waking) Muted else Ink, 18.dp)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.wake))
                }
            }
            TextButton(onClick = { revision++ }, enabled = reading != null) {
                Mark(Glyph.Refresh, Mint, 18.dp)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.refresh))
            }
        }
    }
}

@Composable
private fun Measurements(metrics: Metrics, stale: Boolean) {
    HorizontalDivider(color = Border)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        for ((label, value) in listOf(
            R.string.cpu to metrics.cpuPercent?.let { "%.0f%%".format(it) },
            R.string.memory to metrics.memoryPercent?.let { "%.0f%%".format(it) },
            R.string.temperature to metrics.temperatureC?.let { "%.1f °C".format(it) },
        )) {
            Column {
                Text(stringResource(label), color = Muted, fontSize = 12.sp)
                Text(value ?: "—", color = Paper, fontSize = 20.sp)
            }
        }
    }
    ExtraMeasurements(metrics)
    val stamp = DateFormat.getTimeFormat(LocalContext.current).format(Date(metrics.sampledAtEpochMs))
    Text(if (stale) stringResource(R.string.stale) else stringResource(R.string.sampled, stamp),
        color = if (stale) Amber else Muted, fontSize = 13.sp)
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
        rows.forEach { (label, value) ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(label, color = Muted, modifier = Modifier.weight(1f))
                Text(value, color = Paper)
            }
        }
    }
}
