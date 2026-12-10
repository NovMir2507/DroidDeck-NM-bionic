package com.droiddeck.launcher

import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.nativeKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import coil.compose.AsyncImage
import com.droiddeck.launcher.core.AppLanguage
import com.droiddeck.launcher.frontend.GameLaunchIntent
import com.droiddeck.launcher.frontend.Library
import com.droiddeck.launcher.session.SessionService
import com.droiddeck.launcher.session.SessionState
import com.droiddeck.launcher.ui.DroidDeckTheme
import com.droiddeck.launcher.ui.EmulatorManagerDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val HOME_APP_ID = "app_id"
private const val HOME_GAME_SOURCE = "game_source"

class HomeActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(newBase)
        AppLanguage.applyTo(this, newBase)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = com.droiddeck.launcher.core.AppUiPrefs.orientation(this)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        hideSystemUi()
        if (HomeApp.isActiveSteamSession() && !SessionState.pipActive) {
            startActivity(Intent(this, SessionActivity::class.java).setAction(SessionService.ACTION_HOME_GUIDE)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
            finish()
            return
        }
        setContent {
            DroidDeckTheme { SwitchHomeScreen(
                onLaunchGame = { game -> startActivity(Intent(this, FrontEndActivity::class.java)
                    .setAction(GameLaunchIntent.ACTION).putExtra(HOME_APP_ID, game.appId).putExtra(HOME_GAME_SOURCE, game.source)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)) },
                onLaunchApp = { HomeApp.launch(this, it) },
                onOpenFrontEnd = { page ->
                    val intent = Intent(this, FrontEndActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    if (page != null) intent.putExtra(com.droiddeck.launcher.stores.download.StoreDownloadService.EXTRA_NAV, page)
                    startActivity(intent)
                },
                onDiscord = { openDiscord() },
            ) }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemUi()
    }

    private fun hideSystemUi() {
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
    }

    private fun openDiscord() {
        val intent = packageManager.getLaunchIntentForPackage("com.discord")
            ?: Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://discord.com/app"))
        runCatching { startActivity(intent) }
    }
}

private data class ShelfGame(val key: String, val title: String, val art: Any?, val game: Library.SteamGame? = null,
    val rom: HomeRomLibrary.Rom? = null, val app: HomeApp.LaunchableApp? = null, val platform: String = "")
private data class Platform(val key: String, val label: String)
private val homePlatforms = listOf(Platform("all", "ALL GAMES"), Platform("steam", "STEAM"), Platform("ps1", "PS1"),
    Platform("ps2", "PS2"), Platform("psp", "PSP"), Platform("switch", "SWITCH"), Platform("apps", "MY APPS"))

@Composable
private fun SwitchHomeScreen(onLaunchGame: (Library.SteamGame) -> Unit, onLaunchApp: (HomeApp.LaunchableApp) -> Unit,
    onOpenFrontEnd: (String?) -> Unit, onDiscord: () -> Unit) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    var platform by remember { mutableStateOf("all") }
    var selectedIndex by remember { mutableIntStateOf(0) }
    var showManageApps by remember { mutableStateOf(false) }
    var showEmulators by remember { mutableStateOf(false) }
    var pendingRom by remember { mutableStateOf<HomeRomLibrary.Rom?>(null) }
    var showDetails by remember { mutableStateOf<ShelfGame?>(null) }
    var showSearch by remember { mutableStateOf(false) }
    var showPerformance by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    var battery by remember { mutableIntStateOf(-1) }
    var clock by remember { mutableStateOf("") }
    var preset by remember { mutableStateOf(HomeDeviceProfile.loadPreset(context)) }
    var thermal by remember { mutableIntStateOf(android.os.PowerManager.THERMAL_STATUS_NONE) }
    val device = remember(context) { HomeDeviceProfile.detect(context) }
    HomeShelf.load(context)
    HomeHidden.load(context)
    val roms by produceState(emptyList<HomeRomLibrary.Rom>(), HomeShelf.keys) {
        value = withContext(Dispatchers.IO) { HomeRomLibrary.scan() }
    }
    val games by produceState(emptyList<ShelfGame>(), platform, HomeShelf.keys, search, roms) {
        value = withContext(Dispatchers.IO) {
            val steam = runCatching { Library.launchableGames(context) }.getOrDefault(emptyList()).map { game ->
                ShelfGame("game:${game.gameIdString}", game.name, game.art ?: game.hero ?: game.icon, game = game, platform = "steam")
            }
            val romGames = roms.map { rom -> ShelfGame(rom.key, rom.title, null, rom = rom, platform = rom.platform) }
            val apps = runCatching { HomeApp.launchableApps(context) }.getOrDefault(emptyList())
                .filter { it.key in HomeShelf.keys && it.key !in HomeHidden.keys }
                .map { ShelfGame("app:${it.key}", it.label, it.icon, app = it, platform = "apps") }
            val list = when (platform) {
                "steam" -> steam
                "ps1", "ps2", "psp", "switch" -> romGames.filter { it.platform == platform }
                "apps" -> apps
                else -> (steam + romGames).distinctBy { it.key }
            }
            if (search.isBlank()) list else list.filter { it.title.contains(search, ignoreCase = true) }
        }
        selectedIndex = selectedIndex.coerceIn(0, (value.lastIndex).coerceAtLeast(0))
    }
    val rowState = rememberLazyListState()
    LaunchedEffect(platform, selectedIndex, games.size) {
        if (games.isNotEmpty()) rowState.animateScrollToItem((selectedIndex - 2).coerceIn(0, (games.size - 1).coerceAtLeast(0)))
    }
    val focusers = remember { List(homePlatforms.size) { FocusRequester() } }
    val selected = games.getOrNull(selectedIndex)
    val recommendation = HomeDeviceProfile.recommendation(device, preset, battery, thermal)
    val movePlatform: (Int) -> Unit = { delta ->
        val index = homePlatforms.indexOfFirst { it.key == platform }.let { if (it < 0) 0 else it }
        platform = homePlatforms[(index + delta + homePlatforms.size) % homePlatforms.size].key
        selectedIndex = 0
    }
    val moveGame: (Int) -> Unit = { delta -> if (games.isNotEmpty()) selectedIndex = (selectedIndex + delta).coerceIn(0, games.lastIndex) }
    val launch: (ShelfGame) -> Unit = { item ->
        when {
            item.game != null -> onLaunchGame(item.game)
            item.rom != null -> when (HomeRomLibrary.launch(context, item.rom)) {
                HomeRomLibrary.LaunchResult.Started -> Unit
                is HomeRomLibrary.LaunchResult.Missing, is HomeRomLibrary.LaunchResult.Failed -> { pendingRom = item.rom; showEmulators = true }
                HomeRomLibrary.LaunchResult.Unsupported -> Unit
            }
            item.app != null -> onLaunchApp(item.app)
        }
    }
    BackHandler(enabled = showDetails != null || showManageApps || showSearch || showEmulators || showPerformance) {
        when {
            showDetails != null -> showDetails = null
            showManageApps -> showManageApps = false
            showSearch -> showSearch = false
            showEmulators -> { showEmulators = false; pendingRom = null }
            else -> showPerformance = false
        }
    }
    DisposableEffect(context) {
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: android.content.Context?, intent: Intent?) {
                val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
                val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
                battery = if (level >= 0 && scale > 0) level * 100 / scale else -1
            }
        }
        context.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }
    DisposableEffect(context) {
        val power = context.getSystemService(android.content.Context.POWER_SERVICE) as? android.os.PowerManager
        if (android.os.Build.VERSION.SDK_INT >= 29) thermal = power?.currentThermalStatus ?: android.os.PowerManager.THERMAL_STATUS_NONE
        val listener = if (android.os.Build.VERSION.SDK_INT >= 29) android.os.PowerManager.OnThermalStatusChangedListener { thermal = it } else null
        if (listener != null) runCatching { power?.addThermalStatusListener(context.mainExecutor, listener) }
        onDispose { if (listener != null) runCatching { power?.removeThermalStatusListener(listener) } }
    }
    LaunchedEffect(Unit) { while (true) { clock = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()); delay(30_000) } }
    val insets = WindowInsets.displayCutout.asPaddingValues()
    Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF0C1721), Color(0xFF101722), Color(0xFF1E141D))))
        .padding(start = insets.calculateStartPadding(androidx.compose.ui.unit.LayoutDirection.Ltr), end = insets.calculateEndPadding(androidx.compose.ui.unit.LayoutDirection.Ltr),
            top = insets.calculateTopPadding(), bottom = insets.calculateBottomPadding())) {
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Text("◉", color = Color(0xFFE7F3FF), fontSize = 22.sp)
                Spacer(Modifier.weight(1f))
                Row(Modifier.focusGroup().onPreviewKeyEvent { event ->
                    val key = event.nativeKeyEvent.keyCode
                    if (key == android.view.KeyEvent.KEYCODE_BUTTON_L1 || key == android.view.KeyEvent.KEYCODE_BUTTON_R1) {
                        if (event.type == KeyEventType.KeyDown) movePlatform(if (key == android.view.KeyEvent.KEYCODE_BUTTON_L1) -1 else 1)
                        true
                    } else false
                }, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Bumper("L1") { movePlatform(-1) }
                    homePlatforms.forEachIndexed { index, item ->
                        val active = platform == item.key
                        val shape = RoundedCornerShape(12.dp)
                        Row(Modifier.focusRequester(focusers[index]).clip(shape).background(if (active) Color(0xFF13405A) else Color(0xAA202A34))
                            .border(if (active) 2.dp else 1.dp, if (active) Color(0xFF55DDF5) else Color(0x664A5B6A), shape)
                            .onFocusChanged { if (it.isFocused) { platform = item.key; selectedIndex = 0 } }
                            .clickable { platform = item.key; selectedIndex = 0 }.focusable().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(item.label, color = if (active) Color.White else Color(0xFFCAD3DC), fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1)
                        }
                    }
                    Bumper("R1") { movePlatform(1) }
                }
                Spacer(Modifier.weight(1f)); Spacer(Modifier.width(22.dp))
            }
            Spacer(Modifier.weight(1f))
            if (games.isEmpty()) {
                Column(Modifier.fillMaxWidth().height(220.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Text("No games found", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text("ROM folders: Roms/ps1, ps2, psp and switch", color = Color(0xFFABB8C4), modifier = Modifier.padding(top = 8.dp))
                }
            } else {
                LazyRow(state = rowState, modifier = Modifier.fillMaxWidth().focusGroup().onPreviewKeyEvent { event ->
                    val key = event.nativeKeyEvent.keyCode
                    when (key) {
                        android.view.KeyEvent.KEYCODE_DPAD_LEFT, android.view.KeyEvent.KEYCODE_DPAD_UP, android.view.KeyEvent.KEYCODE_BUTTON_L1 -> { if (event.type == KeyEventType.KeyDown) { if (key == android.view.KeyEvent.KEYCODE_BUTTON_L1) movePlatform(-1) else moveGame(-1) }; true }
                        android.view.KeyEvent.KEYCODE_DPAD_RIGHT, android.view.KeyEvent.KEYCODE_DPAD_DOWN, android.view.KeyEvent.KEYCODE_BUTTON_R1 -> { if (event.type == KeyEventType.KeyDown) { if (key == android.view.KeyEvent.KEYCODE_BUTTON_R1) movePlatform(1) else moveGame(1) }; true }
                        android.view.KeyEvent.KEYCODE_BUTTON_A, android.view.KeyEvent.KEYCODE_BUTTON_Y -> { if (event.type == KeyEventType.KeyDown && selected != null) { if (key == android.view.KeyEvent.KEYCODE_BUTTON_A) launch(selected) else showDetails = selected }; true }
                        android.view.KeyEvent.KEYCODE_BUTTON_X -> { if (event.type == KeyEventType.KeyDown) showSearch = true; true }
                        else -> false
                    }
                }, contentPadding = PaddingValues(horizontal = 32.dp), horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    items(games, key = { it.key }) { item ->
                        val index = games.indexOf(item)
                        val focused = selectedIndex == index
                        val shape = RoundedCornerShape(20.dp)
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(186.dp).onFocusChanged { if (it.isFocused) selectedIndex = index }
                            .focusable().clickable { selectedIndex = index; launch(item) }.onPreviewKeyEvent { event ->
                                when (event.nativeKeyEvent.keyCode) {
                                    android.view.KeyEvent.KEYCODE_DPAD_LEFT -> { if (event.type == KeyEventType.KeyDown) moveGame(-1); true }
                                    android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> { if (event.type == KeyEventType.KeyDown) moveGame(1); true }
                                    android.view.KeyEvent.KEYCODE_BUTTON_A -> { if (event.type == KeyEventType.KeyDown) launch(item); true }
                                    android.view.KeyEvent.KEYCODE_BUTTON_Y -> { if (event.type == KeyEventType.KeyDown) showDetails = item; true }
                                    android.view.KeyEvent.KEYCODE_BUTTON_X -> { if (event.type == KeyEventType.KeyDown) showSearch = true; true }
                                    else -> false
                                }
                            }) {
                            Box(Modifier.size(186.dp).clip(shape).background(Color(0xFF202A35)).border(if (focused) 3.dp else 1.dp, if (focused) Color(0xFF56E5F8) else Color(0x553D4C58), shape).padding(if (focused) 4.dp else 0.dp)) {
                                if (item.art != null) AsyncImage(item.art, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)))
                                else item.rom?.let { rom -> Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF263B50), Color(0xFF182532))))) {
                                    Text(rom.file.extension.uppercase(Locale.ROOT), Modifier.align(Alignment.TopStart).padding(10.dp), color = Color(0xFF7DEAFF), fontWeight = FontWeight.Bold)
                                    Text(rom.platform.uppercase(Locale.ROOT), Modifier.align(Alignment.BottomEnd).padding(10.dp), color = Color.White.copy(alpha = 0.75f), fontSize = 11.sp)
                                } }
                                if (focused) Box(Modifier.fillMaxSize().drawBehind { drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.18f)))) })
                            }
                            Text(item.title, Modifier.fillMaxWidth().padding(top = 10.dp), color = if (focused) Color.White else Color(0xFFD8E1E9), fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                QuickCircle("D", "Discord", onClick = onDiscord)
                QuickCircle("S", "Steam", onClick = { onOpenFrontEnd("steam") })
                QuickCircle(recommendation.preset.title.take(1), recommendation.preset.title, onClick = { showPerformance = true })
                QuickCircle(icon = Icons.Filled.Gamepad, label = "Emulators", onClick = { showEmulators = true })
                QuickCircle(icon = Icons.Filled.Settings, label = "Settings", onClick = { showEmulators = true })
                QuickCircle(icon = Icons.Filled.Add, label = "Add apps", onClick = { showManageApps = true })
            }
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xAA101820)).padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Ⓐ Launch    ⓧ Search    Ⓨ Details    + FPS/FSR    Ⓑ Back    L1/R1 Change platform", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${if (battery >= 0) "$battery%" else "—"}   ◉   ${clock.ifBlank { "--:--" }}", color = Color(0xFFD5E1EA), fontSize = 13.sp)
            }
        }
    }
    if (showManageApps) ManageShelfDialog(onDismiss = { showManageApps = false })
    if (showEmulators) EmulatorManagerDialog(onDismiss = { showEmulators = false }, pendingRom = pendingRom, onInstallDone = { pendingRom = null })
    if (showPerformance) HomePerformanceDialog(device, preset, battery, thermal, onSelect = { preset = it; HomeDeviceProfile.savePreset(context, it) }, onDismiss = { showPerformance = false })
    showDetails?.let { item -> AlertDialog(onDismissRequest = { showDetails = null }, title = { Text(item.title) }, text = { Text("Platform: ${item.platform}" + (item.rom?.let { "\n${it.file.path}" } ?: "")) }, confirmButton = { TextButton(onClick = { showDetails = null; launch(item) }) { Text("Launch") } }, dismissButton = { TextButton(onClick = { showDetails = null }) { Text("Close") } }) }
    if (showSearch) AlertDialog(onDismissRequest = { showSearch = false }, title = { Text("Search games") }, text = { OutlinedTextField(search, { search = it; selectedIndex = 0 }, singleLine = true, label = { Text("Title") }) }, confirmButton = { TextButton(onClick = { showSearch = false; focusManager.clearFocus() }) { Text("Done") } })
}

@Composable
private fun HomePerformanceDialog(device: HomeDeviceProfile.Device, selected: HomeDeviceProfile.Preset, battery: Int, thermal: Int,
    onSelect: (HomeDeviceProfile.Preset) -> Unit, onDismiss: () -> Unit) {
    val recommendation = HomeDeviceProfile.recommendation(device, selected, battery, thermal)
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Performance presets") }, text = {
        Column {
            Text("${device.modelLabel} · ${device.totalMemoryGb} GB RAM · ${device.safeGameMemoryGb} GB estimated available for games")
            Text("Detected: ${device.family.name}", modifier = Modifier.padding(top = 4.dp))
            Text("Suggested: up to ${recommendation.maxFps} FPS / ${recommendation.resolutionLongEdge} px", modifier = Modifier.padding(top = 8.dp))
            Text(recommendation.note, modifier = Modifier.padding(top = 4.dp))
            HomeDeviceProfile.Preset.entries.forEach { preset ->
                TextButton(onClick = { onSelect(preset) }) { Text((if (preset == selected) "✓ " else "") + preset.title) }
            }
        }
    }, confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } })
}

@Composable
private fun Bumper(label: String, onClick: () -> Unit) {
    Text(label, Modifier.clip(CircleShape).background(Color(0xFF303A43)).clickable(onClick = onClick).padding(horizontal = 9.dp, vertical = 5.dp), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
}

@Composable
private fun QuickCircle(label: String? = null, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, labelText: String, onClick: () -> Unit) {
    val shape: Shape = CircleShape
    var focused by remember { mutableStateOf(false) }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 10.dp)) {
        Box(Modifier.size(68.dp).clip(shape).background(Color(0xFF252F3A)).border(if (focused) 2.dp else 1.dp, if (focused) Color(0xFF58DFF5) else Color(0x66505C68), shape).onFocusChanged { focused = it.isFocused }.clickable(onClick = onClick).focusable(), contentAlignment = Alignment.Center) {
            if (icon != null) Icon(icon, contentDescription = labelText, tint = Color.White, modifier = Modifier.size(28.dp))
            else Text(label.orEmpty(), color = if (labelText == "Discord") Color(0xFF7289DA) else Color.White, fontSize = 25.sp, fontWeight = FontWeight.Black)
        }
        Text(labelText, color = Color(0xFFCBD5DE), fontSize = 11.sp, modifier = Modifier.padding(top = 5.dp), maxLines = 1)
    }
}

@Composable
private fun QuickCircle(label: String, labelText: String, onClick: () -> Unit) = QuickCircle(label, null, labelText, onClick)
@Composable
private fun QuickCircle(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) = QuickCircle(null, icon, label, onClick)

@Composable
private fun ManageShelfDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val apps by produceState(emptyList<HomeApp.LaunchableApp>()) { value = withContext(Dispatchers.IO) { HomeApp.launchableApps(context) } }
    var hiddenSection by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(if (hiddenSection) "Hidden Android apps" else "Add apps to My Apps") }, text = {
        Column {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton(onClick = { hiddenSection = false }) { Text("Available") }
                TextButton(onClick = { hiddenSection = true }) { Text("Hidden") }
            }
            LazyColumn(Modifier.height(360.dp)) {
                items(apps.filter { (it.key in HomeHidden.keys) == hiddenSection }, key = { it.key }) { app ->
                    Row(Modifier.fillMaxWidth().clickable {
                        if (hiddenSection) HomeHidden.set(context, app.key, false)
                        else if (app.key in HomeShelf.keys) HomeShelf.remove(context, app.key) else HomeShelf.add(context, app.key)
                    }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(app.label, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(when { hiddenSection -> "Show"; app.key in HomeShelf.keys -> "On shelf"; else -> "Add" }, color = Color(0xFF58DFF5))
                    }
                }
            }
        }
    }, confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } })
}
