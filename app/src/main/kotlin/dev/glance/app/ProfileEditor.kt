package dev.glance.app

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.compose.ui.window.DialogProperties
import dev.glance.core.DeviceProfile
import dev.glance.core.Field
import dev.glance.core.LoginChange
import dev.glance.core.invalidFields
import dev.glance.core.validLogin
import java.util.UUID

@Composable
fun ProfileEditor(
    initial: DeviceProfile?,
    onDismiss: () -> Unit,
    onSave: (DeviceProfile, LoginChange) -> Unit,
    onDelete: () -> Unit,
) {
    val id = rememberSaveable(initial?.id) { initial?.id ?: UUID.randomUUID().toString() }
    var name by rememberSaveable(id) { mutableStateOf(initial?.name.orEmpty()) }
    var host by rememberSaveable(id) { mutableStateOf(initial?.host.orEmpty()) }
    var port by rememberSaveable(id) { mutableStateOf(initial?.port?.toString().orEmpty()) }
    var url by rememberSaveable(id) { mutableStateOf(initial?.metricsUrl.orEmpty()) }
    var username by remember(id, url) { mutableStateOf("") }
    var password by remember(id, url) { mutableStateOf("") }
    var clearLogin by remember(id, url) { mutableStateOf(false) }
    val hasStoredLogin = initial?.protectedLogin != null && initial.metricsUrl == url.trim()
    val replacing = username.isNotEmpty() || password.isNotEmpty()
    val invalidLogin = replacing && !validLogin(username.trim(), password)
    val loginFocus = remember { FocusRequester() }
    var mac by rememberSaveable(id) { mutableStateOf(initial?.mac.orEmpty()) }
    var broadcast by rememberSaveable(id) { mutableStateOf(initial?.broadcast.orEmpty()) }
    var submitted by rememberSaveable(id) { mutableStateOf(false) }
    var confirmRemoval by rememberSaveable(id) { mutableStateOf(false) }
    val draft = DeviceProfile(
        id = id,
        name = name.trim(),
        host = host.trim(),
        port = port.trim().toIntOrNull() ?: 0,
        metricsUrl = url.trim().ifEmpty { null },
        mac = mac.trim().ifEmpty { null },
        broadcast = broadcast.trim().ifEmpty { null },
    )
    val fields = listOf(
        Input(Field.NAME, "name", R.string.editor_name, R.string.editor_invalid_name, name, KeyboardType.Text) { name = it },
        Input(Field.HOST, "host", R.string.editor_host, R.string.editor_invalid_host, host, KeyboardType.Uri) { host = it },
        Input(Field.PORT, "port", R.string.editor_port, R.string.editor_invalid_port, port, KeyboardType.Number) { port = it },
        Input(Field.METRICS_URL, "metricsUrl", R.string.editor_metrics_url, R.string.editor_invalid_metrics, url, KeyboardType.Uri) { url = it },
        Input(Field.MAC, "mac", R.string.editor_mac, R.string.editor_invalid_mac, mac, KeyboardType.Ascii) { mac = it },
        Input(Field.BROADCAST, "broadcast", R.string.editor_broadcast, R.string.editor_invalid_broadcast, broadcast, KeyboardType.Uri) { broadcast = it },
    )
    val focus = remember { Field.entries.associateWith { FocusRequester() } }
    val errors = draft.invalidFields()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            securePolicy = if (url.isNotBlank()) SecureFlagPolicy.SecureOn else SecureFlagPolicy.Inherit,
        ),
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier.safeDrawingPadding().imePadding(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth().padding(12.dp, 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.editor_cancel)) }
                    Button(
                        modifier = Modifier.testTag("save").heightIn(min = 48.dp),
                        shape = RoundedCornerShape(16.dp),
                        onClick = {
                            submitted = true
                            val firstError = fields.firstOrNull { it.key in errors }
                            when {
                                firstError != null -> focus.getValue(firstError.key).requestFocus()
                                invalidLogin -> loginFocus.requestFocus()
                                replacing -> onSave(draft, LoginChange.Replace(username.trim(), password))
                                clearLogin -> onSave(draft, LoginChange.Remove)
                                else -> onSave(draft, LoginChange.Keep)
                            }
                        },
                    ) { Text(stringResource(R.string.editor_save)) }
                }
                HorizontalDivider(Modifier.widthIn(max = 600.dp), color = Border)
                Column(
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Mark(Glyph.Server, Sky, 25.dp)
                        Text(
                            stringResource(if (initial == null) R.string.editor_new else R.string.editor_edit),
                            fontSize = 24.sp, lineHeight = 29.sp, letterSpacing = (-0.6).sp,
                            fontWeight = FontWeight.SemiBold, color = Paper,
                        )
                    }
                    val entries = fields.associateBy { it.key }
                    ProfileField(entries.getValue(Field.NAME), focus, submitted, errors)
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val address = entries.getValue(Field.HOST)
                        val portNumber = entries.getValue(Field.PORT)
                        if (maxWidth >= 336.dp * LocalDensity.current.fontScale) {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                ProfileField(address, focus, submitted, errors, Modifier.weight(2f))
                                ProfileField(portNumber, focus, submitted, errors, Modifier.weight(1f))
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                ProfileField(address, focus, submitted, errors)
                                ProfileField(portNumber, focus, submitted, errors)
                            }
                        }
                    }
                    Hint(R.string.editor_connection_hint)
                    Section(R.string.editor_metrics, R.string.editor_metrics_hint, Glyph.Sliders)
                    ProfileField(entries.getValue(Field.METRICS_URL), focus, submitted, errors)
                    if (url.isNotBlank()) {
                        Hint(R.string.metrics_credentials_hint)
                        if (hasStoredLogin && !replacing) {
                            TextButton(onClick = { clearLogin = !clearLogin }) {
                                Text(stringResource(if (clearLogin) R.string.login_restore else R.string.login_clear))
                            }
                        }
                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it },
                            label = { Text(stringResource(R.string.metrics_username)) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = profileFieldColors(),
                            keyboardOptions = KeyboardOptions(
                                autoCorrectEnabled = false,
                                imeAction = ImeAction.Next,
                            ),
                            modifier = Modifier.fillMaxWidth().focusRequester(loginFocus).testTag("metricsUser"),
                        )
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text(stringResource(R.string.metrics_password)) },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            shape = RoundedCornerShape(14.dp),
                            colors = profileFieldColors(),
                            isError = submitted && invalidLogin,
                            supportingText = if (submitted && invalidLogin) {
                                { Text(stringResource(R.string.metrics_invalid_login)) }
                            } else null,
                            keyboardOptions = KeyboardOptions(
                                autoCorrectEnabled = false,
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Next,
                            ),
                            modifier = Modifier.fillMaxWidth().testTag("metricsPassword"),
                        )
                    }
                    Section(R.string.editor_wake, R.string.editor_wake_hint, Glyph.Bolt)
                    ProfileField(entries.getValue(Field.MAC), focus, submitted, errors)
                    ProfileField(entries.getValue(Field.BROADCAST), focus, submitted, errors)
                    Hint(R.string.editor_broadcast_hint)
                    if (initial != null) {
                        TextButton(onClick = { confirmRemoval = true }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                            Text(stringResource(R.string.editor_remove), color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
        if (confirmRemoval && initial != null) {
            AlertDialog(
                onDismissRequest = { confirmRemoval = false },
                title = { Text(stringResource(R.string.editor_remove)) },
                text = { Text(stringResource(R.string.editor_remove_confirm, initial.name)) },
                confirmButton = {
                    TextButton(onClick = {
                        confirmRemoval = false
                        onDelete()
                    }) {
                        Text(stringResource(R.string.editor_remove_action), color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { confirmRemoval = false }) { Text(stringResource(R.string.editor_cancel)) }
                },
            )
        }
    }
}

private data class Input(
    val key: Field,
    val tag: String,
    @param:StringRes val label: Int,
    @param:StringRes val error: Int,
    val value: String,
    val type: KeyboardType,
    val update: (String) -> Unit,
)

@Composable
private fun ProfileField(
    input: Input,
    focus: Map<Field, FocusRequester>,
    submitted: Boolean,
    errors: Set<Field>,
    modifier: Modifier = Modifier,
) {
    val invalid = submitted && input.key in errors
    OutlinedTextField(
        modifier = modifier
            .fillMaxWidth()
            .focusRequester(focus.getValue(input.key))
            .testTag(input.tag),
        value = input.value,
        onValueChange = input.update,
        label = { Text(stringResource(input.label)) },
        isError = invalid,
        supportingText = if (invalid) {
            { Text(stringResource(input.error)) }
        } else null,
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        colors = profileFieldColors(),
        keyboardOptions = KeyboardOptions(
            keyboardType = input.type,
            imeAction = if (input.key == Field.BROADCAST) ImeAction.Done else ImeAction.Next,
        ),
    )
}

@Composable
private fun profileFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = SurfaceColor,
    unfocusedContainerColor = SurfaceColor,
    errorContainerColor = SurfaceColor,
    unfocusedBorderColor = Border,
    focusedBorderColor = Sky,
    unfocusedLabelColor = Muted,
    focusedLabelColor = Sky,
)

@Composable
private fun Section(@StringRes title: Int, @StringRes hint: Int, glyph: Glyph) {
    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        HorizontalDivider(color = Border)
        Row(
            Modifier.padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Mark(glyph, Sky, 20.dp)
            Text(stringResource(title), color = Paper, fontSize = 20.sp, fontWeight = FontWeight.Medium)
        }
        Hint(hint)
    }
}

@Composable
private fun Hint(@StringRes text: Int) {
    Text(stringResource(text), color = Muted, fontSize = 13.sp, lineHeight = 18.sp)
}
