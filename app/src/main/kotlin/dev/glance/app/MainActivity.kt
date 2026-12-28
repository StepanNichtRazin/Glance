package dev.glance.app

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.activity.viewModels
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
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
        val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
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
    val select: (Int) -> Unit = { index -> scope.launch { pager.animateScrollToPage(index) } }
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    val inset = maxOf(insets.calculateLeftPadding(androidx.compose.ui.unit.LayoutDirection.Ltr),
        insets.calculateRightPadding(androidx.compose.ui.unit.LayoutDirection.Ltr))
    BoxWithConstraints(Modifier.fillMaxSize().background(Ink)) {
        val topTabs = maxWidth - inset * 2 > 768.dp && maxWidth > maxHeight &&
            LocalDensity.current.fontScale <= 1.15f
        if (prefs.art && pager.currentPage <= 1) {
            ClockBackdrop { 1f - (pager.currentPage + pager.currentPageOffsetFraction).coerceIn(0f, 1f) }
        }
        Column(
            Modifier.fillMaxSize().padding(top = insets.calculateTopPadding(), bottom = insets.calculateBottomPadding())
                .padding(horizontal = inset + 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth().height(if (topTabs) 68.dp else 56.dp), verticalAlignment = Alignment.CenterVertically) {
                Mark(Glyph.Brand, Sky, 29.dp)
                if (topTabs) {
                    BrandName()
                    Box(Modifier.weight(1f).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                        Navigation(pager.currentPage, select)
                    }
                } else {
                    BoxWithConstraints(Modifier.weight(1f)) {
                        if (maxWidth >= 96.dp * LocalDensity.current.fontScale) BrandName()
                    }
                }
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
                    Page.Clock -> ClockPanel(health, prefs.seconds, prefs.art)
                    Page.Servers -> ServersPanel(model)
                    Page.Device -> DevicePanel(health)
                }
            }
            if (!topTabs) Navigation(pager.currentPage, select)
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
                    Option(R.string.landscape_art, prefs.art, prefs::setArtwork)
                    Option(R.string.dim, prefs.dim, prefs::setDimming)
                }
            },
            confirmButton = { TextButton({ options = false }) { Text(stringResource(R.string.done)) } },
        )
    }
}

@Composable
private fun BrandName() {
    Text(stringResource(R.string.app_name), modifier = Modifier.padding(start = 8.dp),
        fontSize = 22.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.8).sp,
        color = Paper, maxLines = 1)
}

@Composable
private fun Option(label: Int, value: Boolean, change: (Boolean) -> Unit, detail: Int? = null) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(stringResource(label), color = Paper)
            detail?.let { Text(stringResource(it), fontSize = 13.sp, color = Muted) }
        }
        Switch(value, change, modifier = Modifier.testTag(stringResource(label)))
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
    var art by mutableStateOf(storage.getBoolean("twilight", true))
        private set
    var dim by mutableStateOf(storage.getBoolean("dim", false))
        private set

    fun setStayAwake(enabled: Boolean) { awake = enabled; persist("awake", enabled) }
    fun setShowSeconds(enabled: Boolean) { seconds = enabled; persist("seconds", enabled) }
    fun setArtwork(enabled: Boolean) { art = enabled; persist("twilight", enabled) }
    fun setDimming(enabled: Boolean) { dim = enabled; persist("dim", enabled) }

    private fun persist(key: String, enabled: Boolean) {
        storage.edit { putBoolean(key, enabled) }
    }
}

@Composable
private fun ClockBackdrop(opacity: () -> Float) {
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = opacity() }) {
        Image(
            painterResource(R.drawable.blue_hour), contentDescription = null,
            modifier = Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds,
        )
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            0f to Ink.copy(alpha = 0.1f), 0.56f to Ink.copy(alpha = 0.12f),
            0.68f to Ink.copy(alpha = 0.32f),
            0.76f to Color.Transparent, 1f to Ink.copy(alpha = 0.6f),
        )))
    }
}

@Composable
private fun Navigation(current: Int, select: (Int) -> Unit) {
    BoxWithConstraints(Modifier.widthIn(max = 446.dp).fillMaxWidth().padding(vertical = 8.dp)) {
        val stack = maxWidth < 326.dp || maxWidth.value / LocalDensity.current.fontScale < 326
        Row(
            Modifier.background(Color(0xE610192D), RoundedCornerShape(26.dp)).padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Page.entries.forEachIndexed { index, page ->
                val selected = index == current
                val fill by animateColorAsState(
                    if (selected) Color(0xFF2A4063) else Color.Transparent, tween(180), label = "Tab",
                )
                val color = if (selected) Paper else Muted
                Surface(
                    selected = selected, onClick = { select(index) }, shape = RoundedCornerShape(22.dp),
                    color = fill, modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("tab${page.name}"),
                ) {
                    if (stack) {
                        Column(Modifier.padding(vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Mark(page.glyph, if (selected) Sky else color, 18.dp)
                            Text(stringResource(page.label), color = color, fontSize = 13.sp, lineHeight = 18.sp,
                                fontWeight = FontWeight.Medium, maxLines = 1)
                        }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                            Mark(page.glyph, if (selected) Sky else color, 19.dp)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(page.label), color = color, fontSize = 13.sp,
                                fontWeight = FontWeight.Medium, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}
