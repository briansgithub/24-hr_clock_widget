package com.example.a24_hr_clock.desktop

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import java.awt.Frame
import java.awt.MouseInfo
import javax.swing.SwingUtilities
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
fun main() {
    val singleInstance = DesktopSingleInstance.tryAcquireOrActivate(DesktopConfigStore.defaultConfigDir())
        ?: return
    Runtime.getRuntime().addShutdownHook(Thread { singleInstance.close() })

    // Opt out of 1 ms OS timer resolution contention on Windows 11 and disable GPU context creation.
    DesktopWindowsPower.enableIgnoreTimerResolution()
    if (System.getProperty("sun.java2d.d3d").isNullOrBlank()) {
        System.setProperty("sun.java2d.d3d", "false")
    }
    if (System.getProperty("sun.java2d.opengl").isNullOrBlank()) {
        System.setProperty("sun.java2d.opengl", "false")
    }
    if (System.getProperty("skiko.renderApi").isNullOrBlank()) {
        System.setProperty("skiko.renderApi", "SOFTWARE_FAST")
    }

    application {
    val store = remember { DesktopConfigStore() }
    val appScope = rememberCoroutineScope()
    val syncManager = remember { DesktopEventsSyncManager(store, appScope) }
    val healthManager = remember { DesktopHealthManager() }

    val initialPrefs = remember {
        val loaded = store.loadPreferences()
        val (screens, primary) = DesktopWindowBounds.currentWorkAreas()
        val (safeX, safeY) = DesktopWindowBounds.ensureVisibleOnScreens(
            x = loaded.windowX,
            y = loaded.windowY,
            width = loaded.windowSize,
            height = loaded.windowSize,
            screens = screens,
            primary = primary
        )
        if (safeX != loaded.windowX || safeY != loaded.windowY) {
            loaded.copy(windowX = safeX, windowY = safeY).also { clamped ->
                runCatching { store.savePreferences(clamped) }
            }
        } else {
            loaded
        }
    }

    var prefs by remember { mutableStateOf(initialPrefs) }
    var isClockVisible by remember { mutableStateOf(true) }
    var isSettingsOpen by remember { mutableStateOf(false) }
    var isHovered by remember { mutableStateOf(false) }
    var isResizing by remember { mutableStateOf(false) }
    var bringToFrontToken by remember { mutableStateOf(0) }
    var clockWindowRef by remember { mutableStateOf<java.awt.Window?>(null) }
    var now by remember { mutableStateOf(ZonedDateTime.now()) }

    val syncState by syncManager.state.collectAsState()
    val healthState by healthManager.state.collectAsState()

    val appIconPainter = remember { loadAppIconPainter() }

    LaunchedEffect(Unit) {
        syncManager.start()
        healthManager.reload(prefs.modelSettings, prefs.sleepCachePath)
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

    // 30-second dial tick: a 24-hour hand moves only ~0.125° (~0.3 px at 300 px) in 30 s,
    // staying sub-pixel smooth up to 960 px while cutting idle redraws 6x (30x with countdown).
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            now = ZonedDateTime.now()
        }
    }

    // Drive minute-accurate calendar event windowing from the main clock tick instead of a separate timer.
    LaunchedEffect(now.hour, now.minute) {
        syncManager.recomputeWindow()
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

    val widgetState = rememberWindowState(
        position = WindowPosition(prefs.windowX.dp, prefs.windowY.dp),
        size = DpSize(prefs.windowSize.dp, prefs.windowSize.dp)
    )

    fun showAndBringToFront(recenter: Boolean = false) {
        val (screens, primary) = DesktopWindowBounds.currentWorkAreas()
        val size = prefs.windowSize
        val (targetX, targetY) = if (recenter) {
            DesktopWindowBounds.centeredPosition(size, size, primary)
        } else {
            DesktopWindowBounds.ensureVisibleOnScreens(
                x = prefs.windowX,
                y = prefs.windowY,
                width = size,
                height = size,
                screens = screens,
                primary = primary
            )
        }
        if (targetX != prefs.windowX || targetY != prefs.windowY) {
            widgetState.position = WindowPosition(targetX.dp, targetY.dp)
            clockWindowRef?.setLocation(targetX, targetY)
            persistPrefs(prefs.copy(windowX = targetX, windowY = targetY))
        }
        isClockVisible = true
        bringToFrontToken += 1
    }

    DisposableEffect(Unit) {
        singleInstance.setActivationHandler {
            SwingUtilities.invokeLater { showAndBringToFront(recenter = false) }
        }
        onDispose {
            singleInstance.close()
        }
    }

    // Native cross-platform system tray icon: live day/night segments + real-time orange hand (updated every minute)
    val trayIconPainter = remember(now.hour, now.minute, sunriseHour, sunsetHour) {
        val trayHour = now.hour + now.minute / 60.0
        DesktopTrayIcon.renderPainter(trayHour, sunriseHour, sunsetHour)
    }
    Tray(
        icon = trayIconPainter,
        tooltip = "24-Hour Clock · ${syncState.statusMessage}",
        onAction = { showAndBringToFront(recenter = false) }
    ) {
        Item(if (isClockVisible) "Bring to Front" else "Show Clock") {
            showAndBringToFront(recenter = false)
        }
        if (isClockVisible) {
            Item("Hide Clock") { isClockVisible = false }
        }
        Item("Reset Position (Center)") {
            showAndBringToFront(recenter = true)
        }
        Separator()
        Item("Sync Events Now") { syncManager.syncNow() }
        Item("Settings") { isSettingsOpen = true }
        Separator()
        Item("Exit") {
            singleInstance.close()
            exitApplication()
        }
    }

    // Persist window position when dragged via WindowDraggableArea (never snaps size back)
    LaunchedEffect(widgetState.position, isResizing) {
        if (isResizing) return@LaunchedEffect
        val pos = widgetState.position
        if (pos is WindowPosition.Absolute) {
            val nx = pos.x.value.roundToInt()
            val ny = pos.y.value.roundToInt()
            if (nx != prefs.windowX || ny != prefs.windowY) {
                delay(350L)
                persistPrefs(prefs.copy(windowX = nx, windowY = ny))
            }
        }
    }

    if (isClockVisible) {
        Window(
            onCloseRequest = {
                singleInstance.close()
                exitApplication()
            },
            state = widgetState,
            title = "24-Hour Clock",
            icon = appIconPainter,
            undecorated = true,
            transparent = true,
            alwaysOnTop = prefs.alwaysOnTop,
            resizable = false
        ) {
            DisposableEffect(window) {
                clockWindowRef = window
                onDispose {
                    if (clockWindowRef === window) clockWindowRef = null
                }
            }
            LaunchedEffect(window, bringToFrontToken) {
                if (window is Frame && (window.extendedState and Frame.ICONIFIED) != 0) {
                    window.extendedState = Frame.NORMAL
                }
                if (!prefs.alwaysOnTop) {
                    window.isAlwaysOnTop = true
                    window.toFront()
                    window.requestFocus()
                    window.isAlwaysOnTop = false
                } else {
                    window.toFront()
                    window.requestFocus()
                }
            }
            MaterialTheme(colorScheme = MeridianDarkScheme) {
                val latestPrefs by rememberUpdatedState(prefs)
                val chromeAlpha by animateFloatAsState(
                    targetValue = if (!prefs.idleTransparent || isHovered || isResizing) 1f else 0f
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .onPointerEvent(PointerEventType.Enter) {
                            isHovered = true
                            syncManager.triggerPollIfStale()
                        }
                        .onPointerEvent(PointerEventType.Exit) {
                            if (!isResizing) isHovered = false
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

                    // Always-mounted 8-direction edge & corner resize zones (never unmounted mid-drag!)
                    val edgeThickness = 10.dp
                    val cornerSize = 20.dp
                    fun startResizeDrag(edgeX: Int, edgeY: Int): Modifier = Modifier
                        .pointerHoverIcon(
                            PointerIcon(
                                Cursor.getPredefinedCursor(
                                    when {
                                        edgeX < 0 && edgeY < 0 -> Cursor.NW_RESIZE_CURSOR
                                        edgeX > 0 && edgeY < 0 -> Cursor.NE_RESIZE_CURSOR
                                        edgeX < 0 && edgeY > 0 -> Cursor.SW_RESIZE_CURSOR
                                        edgeX > 0 && edgeY > 0 -> Cursor.SE_RESIZE_CURSOR
                                        edgeX != 0 -> Cursor.E_RESIZE_CURSOR
                                        else -> Cursor.S_RESIZE_CURSOR
                                    }
                                )
                            )
                        )
                        .pointerInput(edgeX, edgeY) {
                            var startMouseX = 0
                            var startMouseY = 0
                            var startWinX = 0
                            var startWinY = 0
                            var startSize = 300
                            var lastAppliedX = 0
                            var lastAppliedY = 0
                            var lastAppliedSize = 300

                            fun finishResize() {
                                isResizing = false
                                persistPrefs(
                                    latestPrefs.copy(
                                        windowX = lastAppliedX,
                                        windowY = lastAppliedY,
                                        windowSize = lastAppliedSize
                                    )
                                )
                            }

                            detectDragGestures(
                                onDragStart = {
                                    isResizing = true
                                    val loc = MouseInfo.getPointerInfo().location
                                    startMouseX = loc.x
                                    startMouseY = loc.y
                                    startWinX = window.x
                                    startWinY = window.y
                                    startSize = minOf(window.width, window.height).coerceIn(180, 960)
                                    lastAppliedX = startWinX
                                    lastAppliedY = startWinY
                                    lastAppliedSize = startSize
                                },
                                onDragEnd = { finishResize() },
                                onDragCancel = { finishResize() }
                            ) { change, _ ->
                                change.consume()
                                val loc = MouseInfo.getPointerInfo().location
                                val dx = loc.x - startMouseX
                                val dy = loc.y - startMouseY
                                val delta = when {
                                    edgeX != 0 && edgeY != 0 -> ((dx * edgeX) + (dy * edgeY)) / 2
                                    edgeX != 0 -> dx * edgeX
                                    else -> dy * edgeY
                                }
                                val nextSize = (startSize + delta).coerceIn(180, 960)
                                val sizeDiff = nextSize - startSize
                                val nextX = if (edgeX < 0) startWinX - sizeDiff else startWinX
                                val nextY = if (edgeY < 0) startWinY - sizeDiff else startWinY
                                if (nextSize != lastAppliedSize || nextX != lastAppliedX || nextY != lastAppliedY) {
                                    lastAppliedX = nextX
                                    lastAppliedY = nextY
                                    lastAppliedSize = nextSize
                                    window.setBounds(nextX, nextY, nextSize, nextSize)
                                    widgetState.position = WindowPosition(nextX.dp, nextY.dp)
                                    widgetState.size = DpSize(nextSize.dp, nextSize.dp)
                                }
                            }
                        }

                    // 4 edges
                    Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(edgeThickness).then(startResizeDrag(0, -1)))
                    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(edgeThickness).then(startResizeDrag(0, 1)))
                    Box(Modifier.align(Alignment.CenterStart).fillMaxHeight().width(edgeThickness).then(startResizeDrag(-1, 0)))
                    Box(Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(edgeThickness).then(startResizeDrag(1, 0)))
                    // 4 corners
                    Box(Modifier.align(Alignment.TopStart).size(cornerSize).then(startResizeDrag(-1, -1)))
                    Box(Modifier.align(Alignment.TopEnd).size(cornerSize).then(startResizeDrag(1, -1)))
                    Box(Modifier.align(Alignment.BottomStart).size(cornerSize).then(startResizeDrag(-1, 1)))
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(cornerSize)
                            .then(startResizeDrag(1, 1)),
                        contentAlignment = Alignment.BottomEnd
                    ) {
                        if (chromeAlpha > 0.05f) {
                            Box(
                                modifier = Modifier
                                    .padding(4.dp)
                                    .size(11.dp)
                                    .alpha(chromeAlpha)
                                    .background(Color(0xCC55D6BE), RoundedCornerShape(topStart = 5.dp, bottomEnd = 5.dp))
                            )
                        }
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

                    // Hover-revealed quick controls (above top-right corner hit zone so icons stay clickable)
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
                                Icon(DesktopIcons.Refresh, contentDescription = "Sync Now", tint = Color(0xFF55D6BE), modifier = Modifier.size(15.dp))
                            }
                            IconButton(
                                onClick = { persistPrefs(prefs.copy(alwaysOnTop = !prefs.alwaysOnTop)) },
                                modifier = Modifier.size(26.dp)
                            ) {
                                Icon(
                                    DesktopIcons.PushPin,
                                    contentDescription = "Pin Always on Top",
                                    tint = if (prefs.alwaysOnTop) Color(0xFFFF9F1C) else Color(0xFF9CA6B5),
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            IconButton(onClick = { isSettingsOpen = true }, modifier = Modifier.size(26.dp)) {
                                Icon(DesktopIcons.Settings, contentDescription = "Settings", tint = Color(0xFFF3F5F7), modifier = Modifier.size(15.dp))
                            }
                            IconButton(onClick = {
                                singleInstance.close()
                                exitApplication()
                            }, modifier = Modifier.size(26.dp)) {
                                Icon(DesktopIcons.Close, contentDescription = "Exit", tint = Color(0xFFFF7B83), modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (isClockVisible && prefs.clockSettings.showBedtimeCountdown) {
        BedtimeCountdownWindow(
            bedtimeGoalHours = prefs.modelSettings.bedtimeGoal,
            manualWakeTime = prefs.modelSettings.manualWakeTime,
            alwaysOnTop = prefs.alwaysOnTop,
            anchorX = prefs.windowX,
            anchorY = prefs.windowY,
            anchorSize = prefs.windowSize,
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
            state = rememberWindowState(width = 430.dp, height = 660.dp)
        ) {
            MaterialTheme(colorScheme = MeridianDarkScheme) {
                DesktopSettingsContent(
                    prefs = prefs,
                    syncState = syncState,
                    healthState = healthState,
                    onUpdatePrefs = { updated ->
                        if (updated.windowSize != prefs.windowSize) {
                            widgetState.size = DpSize(updated.windowSize.dp, updated.windowSize.dp)
                        }
                        persistPrefs(updated)
                    },
                    onUpdateSyncConfig = { syncManager.updateConfig(it) },
                    onSyncNow = { syncManager.syncNow() },
                    onReloadHealth = { healthManager.reload(prefs.modelSettings, prefs.sleepCachePath) },
                    onResetPosition = { showAndBringToFront(recenter = true) }
                )
            }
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
