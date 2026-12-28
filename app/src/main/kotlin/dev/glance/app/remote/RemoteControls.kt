package dev.glance.app.remote

import android.Manifest
import android.app.Activity
import android.app.KeyguardManager
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.glance.app.Amber
import dev.glance.app.DashboardModel
import dev.glance.app.Mint
import dev.glance.app.Muted
import dev.glance.app.R
import dev.glance.core.DeviceProfile
import dev.glance.protocol.Command
import kotlinx.coroutines.delay

private enum class Consent { CONNECT, PAIR, CAMERA, TARGET }

@Composable
internal fun RemoteControls(model: DashboardModel) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val session = remember(owner) { RemoteSession(context, owner, scope) }
    val guard = remember { requireNotNull(context.getSystemService(KeyguardManager::class.java)) }
    val profiles by model.profiles.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    var consent by remember { mutableStateOf<Consent?>(null) }
    var hours by remember { mutableIntStateOf(1) }
    var pending by remember { mutableStateOf<DeviceProfile?>(null) }
    var problem by remember { mutableIntStateOf(0) }

    LifecycleResumeEffect(session) {
        session.resume()
        onPauseOrDispose { session.pause() }
    }
    LaunchedEffect(session, session.enabled) {
        while (session.enabled) {
            session.tick()
            delay(750)
        }
    }
    LaunchedEffect(profiles, session.selected) {
        if (session.selected !in profiles) session.select(null)
    }

    val verify = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val action = consent
        consent = null
        if (it.resultCode == Activity.RESULT_OK && guard.isDeviceSecure && open) {
            when (action) {
                Consent.CONNECT -> session.enable(true)
                Consent.PAIR -> session.beginPairing()
                Consent.CAMERA -> session.arm(hours)
                Consent.TARGET -> if (!session.select(pending?.takeIf { target -> target in profiles })) {
                    problem = R.string.remote_local_error
                }
                null -> Unit
            }
        }
        pending = null
    }

    val title = stringResource(R.string.remote_title)
    val subtitle = stringResource(R.string.remote_verify)
    fun confirm(action: Consent) {
        problem = 0
        @Suppress("DEPRECATION")
        val prompt = guard.createConfirmDeviceCredentialIntent(
            title, subtitle,
        )
        if (prompt != null && guard.isDeviceSecure) {
            consent = action
            verify.launch(prompt)
        } else {
            problem = R.string.remote_lock
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it && open) confirm(Consent.CAMERA) else problem = R.string.remote_permission
    }
    fun allowCamera(duration: Int) {
        hours = duration
        if (context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            confirm(Consent.CAMERA)
        } else permission.launch(Manifest.permission.CAMERA)
    }
    fun close() {
        session.cancelPairing()
        open = false
        problem = 0
    }

    val status = when (session.lens) {
        Command.FRONT -> stringResource(R.string.remote_front)
        Command.BACK -> stringResource(R.string.remote_back)
        else -> if (session.minutes > 0) stringResource(R.string.remote_armed, session.minutes) else null
    }
    if (status != null) {
        val stop = stringResource(R.string.remote_stop)
        TextButton(
            onClick = session::disarm,
            modifier = Modifier.widthIn(max = 106.dp).semantics { contentDescription = "$status. $stop" },
            contentPadding = PaddingValues(horizontal = 4.dp),
        ) {
            val short = if (session.lens == null) stringResource(R.string.remote_remaining, session.minutes) else status
            Text("● $short ×", color = Amber, maxLines = 1, style = MaterialTheme.typography.labelSmall)
        }
    }
    val connection = stringResource(when {
        !session.enabled -> R.string.remote_off
        session.address == null -> R.string.remote_connecting
        else -> R.string.remote_ready
    })
    TextButton(
        onClick = { open = true },
        modifier = Modifier.testTag("remote").semantics {
            contentDescription = title
            stateDescription = connection
        },
        contentPadding = PaddingValues(horizontal = 6.dp),
    ) {
        if (session.enabled) {
            androidx.compose.foundation.Canvas(Modifier.size(7.dp)) {
                drawCircle(if (session.address == null) Amber else Mint)
            }
            Spacer(Modifier.width(6.dp))
        }
        Text(stringResource(R.string.remote_action), color = if (session.enabled) Mint else Muted, maxLines = 1)
    }

    if (open) AlertDialog(
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
        onDismissRequest = ::close,
        title = { Text(stringResource(R.string.remote_title)) },
        text = {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(stringResource(R.string.remote_intro), color = Muted)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.remote_enabled), Modifier.weight(1f))
                    Switch(checked = session.enabled, onCheckedChange = {
                        if (it) confirm(Consent.CONNECT) else session.enable(false)
                    })
                }
                if (!guard.isDeviceSecure && problem == 0) Text(stringResource(R.string.remote_lock), color = Amber)
                if (session.failed) Text(stringResource(R.string.remote_failed), color = Amber)
                if (problem != 0) Text(stringResource(problem), color = Amber)
                if (session.enabled && session.address == null) {
                    Text(stringResource(R.string.remote_vpn), color = Amber)
                }
                session.address?.let { Text(stringResource(R.string.remote_dashboard_address, it), color = Mint) }
                if (session.peer == null && session.address != null) {
                    val code = session.code
                    if (code == null) {
                        Button(onClick = { confirm(Consent.PAIR) }) { Text(stringResource(R.string.remote_pair)) }
                    } else {
                        Text(stringResource(R.string.remote_pair_help))
                        Text(stringResource(R.string.remote_fingerprint), color = Muted)
                        Text(session.fingerprint, fontFamily = FontFamily.Monospace, color = Mint)
                        Text(stringResource(R.string.remote_code), color = Muted)
                        Text(code, style = MaterialTheme.typography.headlineMedium, fontFamily = FontFamily.Monospace)
                        TextButton(onClick = session::cancelPairing) { Text(stringResource(R.string.remote_cancel)) }
                    }
                }
                session.peer?.let { peer ->
                    Text(stringResource(R.string.remote_client_address, peer), color = Mint)
                    if (session.address != null) {
                        HorizontalDivider()
                        Text(stringResource(R.string.remote_wake), style = MaterialTheme.typography.titleMedium)
                        val eligible = profiles.filter { it.mac != null }
                        if (eligible.isEmpty()) Text(stringResource(R.string.remote_profiles), color = Muted)
                        else Text(stringResource(R.string.remote_target), color = Muted)
                        eligible.forEach { profile ->
                            val current = session.selected == profile
                            OutlinedButton(onClick = {
                                if (current) session.select(null) else {
                                    pending = profile
                                    confirm(Consent.TARGET)
                                }
                            }) {
                                Text((if (current) "✓ " else "") + profile.name + " · " + profile.host)
                            }
                        }
                        HorizontalDivider()
                        Text(stringResource(R.string.remote_cameras), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.remote_privacy), color = Muted)
                        if (status != null) {
                            Text(status, color = Amber)
                            Button(onClick = session::disarm) { Text(stringResource(R.string.remote_stop)) }
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                for (duration in listOf(1, 8)) {
                                    OutlinedButton(onClick = { allowCamera(duration) }) {
                                        Text(stringResource(R.string.remote_hours, duration))
                                    }
                                }
                            }
                        }
                    }
                    TextButton(onClick = {
                        problem = if (session.revoke()) 0 else R.string.remote_failed
                    }) { Text(stringResource(R.string.remote_revoke), color = Amber) }
                }
            }
        },
        confirmButton = { TextButton(onClick = ::close) { Text(stringResource(R.string.done)) } },
    )
}
