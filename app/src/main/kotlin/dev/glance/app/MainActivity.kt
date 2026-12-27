package dev.glance.app

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.core.content.edit
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.glance.app.remote.RemoteControls
import dev.glance.data.AndroidDeviceMonitor
import dev.glance.data.AndroidProfileStore
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val model by viewModels<DashboardModel> {
        viewModelFactory {
            initializer {
                DashboardModel(AndroidProfileStore(application), AndroidDeviceMonitor(application))
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { MaterialTheme(colorScheme = GlanceColors) { Dashboard(model, window) } }
    }
}

private enum class Page(val label: Int, val glyph: Glyph) {
    Clock(R.string.clock, Glyph.Clock),
    Servers(R.string.servers, Glyph.Server),
    Device(R.string.device, Glyph.Device),
}

@Composable
private fun Dashboard(model: DashboardModel, window: android.view.Window) {
    val pager = rememberPagerState { Page.entries.size }
    val scope = rememberCoroutineScope()
    val health by model.health.collectAsStateWithLifecycle()
    val prefs = rememberPreferences()
    var options by rememberSaveable { mutableStateOf(false) }
    val view = LocalView.current
    DisposableEffect(prefs.dim, prefs.awake, health?.externallyPowered, view) {
        view.keepScreenOn = prefs.awake && health?.externallyPowered == true
        window.attributes = window.attributes.apply {
            screenBrightness = if (prefs.dim) 0.06f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        }
        onDispose {
            view.keepScreenOn = false
            window.attributes = window.attributes.apply {
                screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            }
        }
    }

    BackHandler(enabled = pager.currentPage != 0 && !options) {
        scope.launch { pager.animateScrollToPage(0) }
    }
    Column(
        Modifier.fillMaxSize().background(Ink).safeDrawingPadding()
            .padding(horizontal = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth().height(54.dp), verticalAlignment = Alignment.CenterVertically) {
            Mark(Glyph.Brand, Mint, 28.dp)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.app_name), fontSize = 21.sp, fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.6).sp, color = Paper)
            Spacer(Modifier.weight(1f))
            RemoteControls(model)
            IconButton(onClick = { options = true }, modifier = Modifier.testTag("display")) {
                Mark(Glyph.Sliders, Paper, 23.dp, stringResource(R.string.options))
            }
        }
        HorizontalPager(
            state = pager, modifier = Modifier.fillMaxWidth().weight(1f).testTag("panels"),
            pageSpacing = 24.dp,
        ) { index ->
            when (Page.entries[index]) {
                Page.Clock -> ClockPanel(health, prefs.seconds)
                Page.Servers -> ServersPanel(model)
                Page.Device -> DevicePanel(health)
            }
        }
        Row(
            Modifier.padding(vertical = 10.dp).widthIn(max = 440.dp).fillMaxWidth()
                .background(SurfaceColor, CircleShape).padding(5.dp),
        ) {
            Page.entries.forEachIndexed { index, page ->
                val selected = index == pager.currentPage
                val color = if (selected) Ink else Muted
                Surface(
                    selected = selected,
                    onClick = { scope.launch { pager.animateScrollToPage(index) } },
                    shape = CircleShape,
                    color = if (selected) Mint else SurfaceColor,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("tab${page.name}"),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                        Mark(page.glyph, color, 18.dp)
                        Spacer(Modifier.width(5.dp))
                        Text(stringResource(page.label), color = color, fontSize = 12.sp,
                            fontWeight = FontWeight.Medium, maxLines = 1)
                    }
                }
            }
        }
    }
    if (options) {
        AlertDialog(
            onDismissRequest = { options = false },
            title = { Text(stringResource(R.string.display_prefs)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Option(R.string.stay, prefs.awake, prefs::setStayAwake, R.string.stay_detail)
                    Option(R.string.seconds, prefs.seconds, prefs::setShowSeconds)
                    Option(R.string.dim, prefs.dim, prefs::setDimming)
                }
            },
            confirmButton = { TextButton({ options = false }) { Text(stringResource(R.string.done)) } },
        )
    }
}

@Composable
private fun Option(label: Int, value: Boolean, change: (Boolean) -> Unit, detail: Int? = null) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(stringResource(label), color = Paper)
            detail?.let { Text(stringResource(it), fontSize = 12.sp, color = Muted) }
        }
        Switch(value, change)
    }
}

@Composable
private fun rememberPreferences(): DisplayPreferences {
    val context = LocalContext.current
    return remember(context) { DisplayPreferences(context.getSharedPreferences("display", 0)) }
}

private class DisplayPreferences(private val storage: android.content.SharedPreferences) {
    var awake by mutableStateOf(storage.getBoolean("awake", true))
        private set
    var seconds by mutableStateOf(storage.getBoolean("seconds", true))
        private set
    var dim by mutableStateOf(storage.getBoolean("dim", false))
        private set

    fun setStayAwake(enabled: Boolean) { awake = enabled; persist("awake", enabled) }
    fun setShowSeconds(enabled: Boolean) { seconds = enabled; persist("seconds", enabled) }
    fun setDimming(enabled: Boolean) { dim = enabled; persist("dim", enabled) }

    private fun persist(key: String, enabled: Boolean) {
        storage.edit { putBoolean(key, enabled) }
    }
}
