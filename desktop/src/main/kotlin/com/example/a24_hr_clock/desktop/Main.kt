package com.example.a24_hr_clock.desktop

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import java.awt.Cursor
import java.awt.MouseInfo
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.example.a24_hr_clock.logic.CelestialManager
import kotlinx.coroutines.delay
import java.time.ZonedDateTime
import javax.imageio.ImageIO
import kotlin.math.roundToInt

private val MeridianDarkScheme = darkColorScheme(
    primary = Color(0xFF55D6BE),
    secondary = Color(0xFFFF9F1C),
    background = Color(0xFF181B21),
    surface = Color(0xFF22262F),
    onPrimary = Color(0xFF0E1420),
    onBackground = Color(0xFFF3F5F7),
    onSurface = Color(0xFFF3F5F7)
)

@OptIn(ExperimentalComposeUiApi::class)
fun main() = application {
    val store = remember { DesktopConfigStore() }
    val appScope = rememberCoroutineScope()
    val syncManager = remember { DesktopEventsSyncManager(store, appScope) }
    val healthManager = remember { DesktopHealthManager() }

    var prefs by remember { mutableStateOf(store.loadPreferences()) }
    var isClockVisible by remember { mutableStateOf(true) }
    var isSettingsOpen by remember { mutableStateOf(false) }
    var isHovered by remember { mutableStateOf(false) }
    var isResizing by remember { mutableStateOf(false) }
    var now by remember { mutableStateOf(ZonedDateTime.now()) }

    val syncState by syncManager.state.collectAsState()
    val healthState by healthManager.state.collectAsState()

    val appIconPainter = remember { loadAppIconPainter() }

    LaunchedEffect(Unit) {
        syncManager.start()
        healthManager.reload(prefs.modelSettings, prefs.pythonHealthStatePath)
    }

    LaunchedEffect(prefs.modelSettings) {
        healthManager.recalculate(prefs.modelSettings)
    }

    LaunchedEffect(syncState.snapshot) {
        val snap = syncState.snapshot
        if (snap != null && (snap.sleepLogs.isNotEmpty() || snap.bathyphaseHour != null)) {
            healthManager.applySyncedSleep(
                sleepLogs = snap.sleepLogs,
                bathyphaseHour = snap.bathyphaseHour,
                sourceDevice = snap.sourceDevice,
                modelSettings = prefs.modelSettings
            )
        }
    }

    // 1-second tick when bedtime countdown is shown, 5-second smooth clock tick otherwise
    LaunchedEffect(prefs.clockSettings.showBedtimeCountdown) {
        while (true) {
            now = ZonedDateTime.now()
            delay(if (prefs.clockSettings.showBedtimeCountdown) 1_000L else 5_000L)
        }
    }

    val celestialManager = remember(prefs.latitude, prefs.longitude) {
        CelestialManager(prefs.latitude, prefs.longitude)
    }
    val (sunriseHour, sunsetHour) = remember(celestialManager, now.toLocalDate()) {
        runCatching { celestialManager.getSunTimes() }.getOrElse { 6.5 to 18.5 }
    }
    val sunMoon = remember(celestialManager, now.hour, now.minute) {
        runCatching { celestialManager.getCelestialPositions() }
            .getOrElse { CelestialManager.SunMoonPosition(0.0, Math.PI, 14.0, 0.0) }
    }
    val solarIrradiance = remember(celestialManager, now.hour, now.minute) {
        runCatching { celestialManager.getSolarIrradiance() }.getOrElse { 128 }
    }

    fun persistPrefs(updated: DesktopPreferences) {
        prefs = updated
        runCatching { store.savePreferences(updated) }
    }

    // Native cross-platform system tray icon: live day/night segments + real-time orange hand (updated every minute)
    val trayIconPainter = remember(now.hour, now.minute, sunriseHour, sunsetHour) {
        val trayHour = now.hour + now.minute / 60.0
        DesktopTrayIcon.renderPainter(trayHour, sunriseHour, sunsetHour)
    }
    Tray(
        icon = trayIconPainter,
        tooltip = "24-Hour Clock · ${syncState.statusMessage}",
        onAction = { isClockVisible = !isClockVisible }
    ) {
        Item(if (isClockVisible) "Hide Clock" else "Show Clock") { isClockVisible = !isClockVisible }
        Item("Sync Events Now") { syncManager.syncNow() }
        Item("Settings") { isSettingsOpen = true }
        Separator()
        Item("Exit") { exitApplication() }
    }

    val widgetState = rememberWindowState(
        position = WindowPosition(prefs.windowX.dp, prefs.windowY.dp),
        size = DpSize(prefs.windowSize.dp, prefs.windowSize.dp)
    )

    // Keep window size synced when changed from Settings slider
    LaunchedEffect(prefs.windowSize, isResizing) {
        if (isResizing) return@LaunchedEffect
        val target = DpSize(prefs.windowSize.dp, prefs.windowSize.dp)
        if (widgetState.size != target) {
            widgetState.size = target
        }
    }

    // Persist window position & size when moved or OS-resized
    LaunchedEffect(widgetState.position, widgetState.size, isResizing) {
        if (isResizing) return@LaunchedEffect
        val pos = widgetState.position
        val nx = if (pos is WindowPosition.Absolute) pos.x.value.roundToInt() else prefs.windowX
        val ny = if (pos is WindowPosition.Absolute) pos.y.value.roundToInt() else prefs.windowY
        val ns = minOf(widgetState.size.width.value, widgetState.size.height.value).roundToInt().coerceIn(180, 720)
        if (nx != prefs.windowX || ny != prefs.windowY || ns != prefs.windowSize) {
            delay(350L)
            persistPrefs(prefs.copy(windowX = nx, windowY = ny, windowSize = ns))
        }
    }

    if (isClockVisible) {
        Window(
            onCloseRequest = { exitApplication() },
            state = widgetState,
            title = "24-Hour Clock",
            icon = appIconPainter,
            undecorated = true,
            transparent = true,
            alwaysOnTop = prefs.alwaysOnTop,
            resizable = true
        ) {
            MaterialTheme(colorScheme = MeridianDarkScheme) {
                val latestPrefs by rememberUpdatedState(prefs)
                val chromeAlpha by animateFloatAsState(
                    targetValue = if (!prefs.idleTransparent || isHovered) 1f else 0f
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .onPointerEvent(PointerEventType.Enter) {
                            isHovered = true
                            syncManager.triggerPollIfStale()
                        }
                        .onPointerEvent(PointerEventType.Exit) {
                            isHovered = false
                        }
                        .background(
                            color = Color(0xE0181B21).copy(alpha = 0.92f * chromeAlpha),
                            shape = RoundedCornerShape(20.dp)
                        )
                        .border(
                            width = 1.dp,
                            color = Color(0xFF373E4B).copy(alpha = chromeAlpha),
                            shape = RoundedCornerShape(20.dp)
                        )
                ) {
                    WindowDraggableArea(modifier = Modifier.fillMaxSize()) {
                        DesktopClockCanvas(
                            model = DesktopClockRenderModel(
                                now = now,
                                sunriseHour = sunriseHour,
                                sunsetHour = sunsetHour,
                                sunMoon = sunMoon,
                                solarIrradiance = solarIrradiance,
                                calendarEvents = syncState.windowedEvents,
                                plannedTasks = syncState.plannedTasks,
                                sleepLogs = healthState.sleepLogs,
                                bathyphaseHour = healthState.bathyphaseHour,
                                sleepDebt = healthState.sleepDebt,
                                clockSettings = prefs.clockSettings,
                                modelSettings = prefs.modelSettings
                            ),
                            modifier = Modifier.fillMaxSize().padding(4.dp)
                        )
                    }

                    // Subtle sync health dot in top-left corner when offline/unconfigured
                    if (syncState.status != SyncConnectionStatus.CONNECTED) {
                        val dotColor = when (syncState.status) {
                            SyncConnectionStatus.SYNCING, SyncConnectionStatus.EMPTY -> Color(0xFFF59E0B)
                            SyncConnectionStatus.UNAUTHORIZED, SyncConnectionStatus.OFFLINE -> Color(0xFFFF6B6B)
                            else -> Color(0xFF9CA6B5)
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(10.dp)
                                .size(8.dp)
                                .background(dotColor, CircleShape)
                        )
                    }

                    // Hover-revealed quick controls
                    if (chromeAlpha > 0.05f) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                                .alpha(chromeAlpha)
                                .background(Color(0xCC22262F), RoundedCornerShape(10.dp)),
                            horizontalArrangement = Arrangement.spacedBy(0.dp)
                        ) {
                            IconButton(onClick = { syncManager.syncNow() }, modifier = Modifier.size(26.dp)) {
                                Icon(Icons.Default.Refresh, contentDescription = "Sync Now", tint = Color(0xFF55D6BE), modifier = Modifier.size(15.dp))
                            }
                            IconButton(
                                onClick = { persistPrefs(prefs.copy(alwaysOnTop = !prefs.alwaysOnTop)) },
                                modifier = Modifier.size(26.dp)
                            ) {
                                Icon(
                                    Icons.Default.PushPin,
                                    contentDescription = "Pin Always on Top",
                                    tint = if (prefs.alwaysOnTop) Color(0xFFFF9F1C) else Color(0xFF9CA6B5),
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            IconButton(onClick = { isSettingsOpen = true }, modifier = Modifier.size(26.dp)) {
                                Icon(Icons.Default.Settings, contentDescription = "Settings", tint = Color(0xFFF3F5F7), modifier = Modifier.size(15.dp))
                            }
                            IconButton(onClick = { exitApplication() }, modifier = Modifier.size(26.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "Exit", tint = Color(0xFFFF7B83), modifier = Modifier.size(15.dp))
                            }
                        }

                        // Bottom-right drag-to-resize grip (absolute screen pointer delta -> jitter-free smooth resize)
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(4.dp)
                                .size(24.dp)
                                .alpha(chromeAlpha)
                                .pointerHoverIcon(PointerIcon(Cursor.getPredefinedCursor(Cursor.SE_RESIZE_CURSOR)))
                                .pointerInput(Unit) {
                                    var startScreenX = 0
                                    var startScreenY = 0
                                    var startSize = 300
                                    detectDragGestures(
                                        onDragStart = {
                                            isResizing = true
                                            val loc = MouseInfo.getPointerInfo().location
                                            startScreenX = loc.x
                                            startScreenY = loc.y
                                            startSize = latestPrefs.windowSize
                                        },
                                        onDragEnd = {
                                            isResizing = false
                                            val finalSize = minOf(widgetState.size.width.value, widgetState.size.height.value)
                                                .roundToInt()
                                                .coerceIn(180, 720)
                                            persistPrefs(latestPrefs.copy(windowSize = finalSize))
                                        },
                                        onDragCancel = {
                                            isResizing = false
                                        }
                                    ) { change, _ ->
                                        change.consume()
                                        val loc = MouseInfo.getPointerInfo().location
                                        val delta = ((loc.x - startScreenX) + (loc.y - startScreenY)) / 2
                                        val nextSize = (startSize + delta).coerceIn(180, 720)
                                        widgetState.size = DpSize(nextSize.dp, nextSize.dp)
                                    }
                                },
                            contentAlignment = Alignment.BottomEnd
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .background(Color(0xCC55D6BE), RoundedCornerShape(topStart = 6.dp, bottomEnd = 6.dp))
                            )
                        }
                    }
                }
            }
        }
    }

    if (isClockVisible && prefs.clockSettings.showBedtimeCountdown) {
        BedtimeCountdownWindow(
            now = now,
            bedtimeGoalHours = prefs.modelSettings.bedtimeGoal,
            manualWakeTime = prefs.modelSettings.manualWakeTime,
            alwaysOnTop = prefs.alwaysOnTop,
            anchorX = prefs.windowX,
            anchorY = prefs.windowY,
            onCloseRequest = {
                persistPrefs(prefs.copy(clockSettings = prefs.clockSettings.copy(showBedtimeCountdown = false)))
            }
        )
    }

    if (isSettingsOpen) {
        Window(
            onCloseRequest = { isSettingsOpen = false },
            title = "24-Hour Clock Settings",
            icon = appIconPainter,
            state = rememberWindowState(width = 520.dp, height = 640.dp)
        ) {
            MaterialTheme(colorScheme = MeridianDarkScheme) {
                DesktopSettingsContent(
                    prefs = prefs,
                    syncState = syncState,
                    healthState = healthState,
                    onUpdatePrefs = ::persistPrefs,
                    onUpdateSyncConfig = { syncManager.updateConfig(it) },
                    onSyncNow = { syncManager.syncNow() },
                    onReloadHealth = { healthManager.reload(prefs.modelSettings, prefs.pythonHealthStatePath) }
                )
            }
        }
    }
}

private fun loadAppIconPainter(): BitmapPainter? {
    val stream = Thread.currentThread().contextClassLoader.getResourceAsStream("app_icon.png") ?: return null
    return runCatching {
        stream.use { input ->
            val buffered = ImageIO.read(input) ?: return null
            BitmapPainter(buffered.toComposeImageBitmap())
        }
    }.getOrNull()
}
