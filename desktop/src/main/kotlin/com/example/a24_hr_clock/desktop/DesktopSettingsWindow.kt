package com.example.a24_hr_clock.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.a24_hr_clock.logic.ClockSettings
import com.example.a24_hr_clock.logic.ModelSettings
import java.time.ZoneId
import kotlin.math.roundToInt

@Composable
fun DesktopSettingsContent(
    prefs: DesktopPreferences,
    syncState: DesktopSyncUiState,
    healthState: DesktopHealthState,
    onUpdatePrefs: (DesktopPreferences) -> Unit,
    onUpdateSyncConfig: (DesktopSyncConfig) -> Unit,
    onSyncNow: () -> Unit,
    onReloadHealth: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Display", "Sync", "Sleep Log", "Model")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF181B21))
    ) {
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = Color(0xFF22262F),
            contentColor = Color(0xFF55D6BE)
        ) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(title, fontSize = 13.sp) }
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (selectedTab) {
                0 -> DisplayTab(prefs, onUpdatePrefs)
                1 -> SyncTab(syncState, onUpdateSyncConfig, onSyncNow)
                2 -> SleepLogTab(prefs, healthState, onUpdatePrefs, onReloadHealth)
                3 -> ModelTab(prefs, healthState, onUpdatePrefs, onReloadHealth)
            }
        }
    }
}

@Composable
private fun DisplayTab(
    prefs: DesktopPreferences,
    onUpdatePrefs: (DesktopPreferences) -> Unit
) {
    val cs = prefs.clockSettings
    fun updateClock(transform: (ClockSettings) -> ClockSettings) {
        onUpdatePrefs(prefs.copy(clockSettings = transform(cs)))
    }

    SectionTitle("Events & Plan (Synced from Pixel 9 Pro)")
    ToggleRow("Show Calendar Events", cs.showCalendar) { updateClock { c -> c.copy(showCalendar = it) } }
    ToggleRow("Show Planned Task Wedges", cs.showTasks) { updateClock { c -> c.copy(showTasks = it) } }

    HorizontalDivider(color = Color(0xFF373E4B))
    SectionTitle("Dial & Circadian Layers")
    ToggleRow("Show Sun & Moon", cs.showSunMoon) { updateClock { c -> c.copy(showSunMoon = it) } }
    ToggleRow("Show Hour Numbers", cs.showNumbers) { updateClock { c -> c.copy(showNumbers = it) } }
    ToggleRow("Show Sleep Arcs", cs.showSleep) { updateClock { c -> c.copy(showSleep = it) } }
    ToggleRow("Show Sleep Stage Curve", cs.showSleepStages) { updateClock { c -> c.copy(showSleepStages = it) } }
    ToggleRow("Total Time in Bed (vs. Actual Sleep)", cs.showTotalBedtime) { updateClock { c -> c.copy(showTotalBedtime = it) } }
    ToggleRow("Show Energy Curve", cs.showEnergy) { updateClock { c -> c.copy(showEnergy = it) } }
    ToggleRow("Show Energy % at Hand Tip", cs.showEnergyPct) { updateClock { c -> c.copy(showEnergyPct = it) } }
    ToggleRow("Normalize Energy Curve", cs.normalizeEnergy) { updateClock { c -> c.copy(normalizeEnergy = it) } }
    ToggleRow("Show Sleep Debt Readout", cs.showSleepDebtText) { updateClock { c -> c.copy(showSleepDebtText = it) } }
    ToggleRow("Show Bathyphase Marker", cs.showBathyphase) { updateClock { c -> c.copy(showBathyphase = it) } }
    ToggleRow("Show Acrophase Marker", cs.showAcrophase) { updateClock { c -> c.copy(showAcrophase = it) } }
    ToggleRow("Show Manual Wake Marker", cs.showManualWake) { updateClock { c -> c.copy(showManualWake = it) } }
    ToggleRow("Show Grogginess Wedge", cs.showGrogginess) { updateClock { c -> c.copy(showGrogginess = it) } }
    ToggleRow("Show Wind-Down Wedge", cs.showWindDown) { updateClock { c -> c.copy(showWindDown = it) } }
    ToggleRow("Floating Bedtime Countdown", cs.showBedtimeCountdown) { updateClock { c -> c.copy(showBedtimeCountdown = it) } }

    HorizontalDivider(color = Color(0xFF373E4B))
    SectionTitle("Window Behavior")
    ToggleRow("Always on Top", prefs.alwaysOnTop) { onUpdatePrefs(prefs.copy(alwaysOnTop = it)) }
    ToggleRow("Transparent Background When Idle", prefs.idleTransparent) { onUpdatePrefs(prefs.copy(idleTransparent = it)) }

    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text("Widget Size: ${prefs.windowSize}px", color = Color(0xFFF3F5F7), fontSize = 13.sp, modifier = Modifier.width(130.dp))
        Slider(
            value = prefs.windowSize.toFloat(),
            onValueChange = { onUpdatePrefs(prefs.copy(windowSize = it.roundToInt().coerceIn(180, 640))) },
            valueRange = 180f..640f,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun SyncTab(
    syncState: DesktopSyncUiState,
    onUpdateSyncConfig: (DesktopSyncConfig) -> Unit,
    onSyncNow: () -> Unit
) {
    var relayUrl by remember(syncState.config.relayUrl) { mutableStateOf(syncState.config.relayUrl) }
    var syncToken by remember(syncState.config.syncToken) { mutableStateOf(syncState.config.syncToken) }
    var pollSecs by remember(syncState.config.pollIntervalSeconds) { mutableStateOf(syncState.config.pollIntervalSeconds.toString()) }
    var showToken by remember { mutableStateOf(false) }

    SectionTitle("Cloudflare Relay Connection")
    Row(verticalAlignment = Alignment.CenterVertically) {
        val dotColor = when (syncState.status) {
            SyncConnectionStatus.CONNECTED -> Color(0xFF22C55E)
            SyncConnectionStatus.SYNCING, SyncConnectionStatus.EMPTY -> Color(0xFFF59E0B)
            SyncConnectionStatus.UNAUTHORIZED, SyncConnectionStatus.OFFLINE -> Color(0xFFFF6B6B)
            SyncConnectionStatus.UNCONFIGURED -> Color(0xFF9CA6B5)
        }
        Box(modifier = Modifier.size(10.dp).background(dotColor, CircleShape))
        Spacer(Modifier.width(8.dp))
        Text(syncState.statusMessage, color = Color(0xFFF3F5F7), fontSize = 13.sp)
    }

    OutlinedTextField(
        value = relayUrl,
        onValueChange = { relayUrl = it },
        label = { Text("Relay URL (https://...workers.dev)") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )

    OutlinedTextField(
        value = syncToken,
        onValueChange = { syncToken = it },
        label = { Text("EVENTS_SYNC_TOKEN") },
        singleLine = true,
        visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            TextButton(onClick = { showToken = !showToken }) {
                Text(if (showToken) "Hide" else "Show", fontSize = 12.sp)
            }
        },
        modifier = Modifier.fillMaxWidth()
    )

    OutlinedTextField(
        value = pollSecs,
        onValueChange = { pollSecs = it.filter { ch -> ch.isDigit() } },
        label = { Text("Poll Interval (seconds, 10–300)") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )

    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(onClick = {
            onUpdateSyncConfig(
                DesktopSyncConfig(
                    relayUrl = relayUrl,
                    syncToken = syncToken,
                    pollIntervalSeconds = (pollSecs.toIntOrNull() ?: 30).coerceIn(10, 300)
                )
            )
        }) {
            Text("Save & Connect")
        }
        OutlinedButton(onClick = onSyncNow) {
            Text("Sync Now")
        }
    }

    HorizontalDivider(color = Color(0xFF373E4B))
    SectionTitle("Synced Calendar Events (${syncState.windowedEvents.size})")
    if (syncState.windowedEvents.isEmpty()) {
        Text("No active/upcoming timed calendar events in the next 24h.", color = Color(0xFF9CA6B5), fontSize = 12.sp)
    } else {
        val zone = ZoneId.systemDefault()
        syncState.windowedEvents.forEach { ev ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF22262F), RoundedCornerShape(6.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(ev.title, color = Color(0xFFF3F5F7), fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text(
                    DesktopHitTesting.formatEventRange(ev, zone),
                    color = Color(0xFF9CA6B5),
                    fontSize = 12.sp
                )
            }
        }
    }

    HorizontalDivider(color = Color(0xFF373E4B))
    SectionTitle("Synced Planned Tasks (${syncState.plannedTasks.size})")
    if (syncState.plannedTasks.isEmpty()) {
        Text("No planned tasks synced from Android Plan tab.", color = Color(0xFF9CA6B5), fontSize = 12.sp)
    } else {
        syncState.plannedTasks.forEach { task ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF22262F), RoundedCornerShape(6.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.size(10.dp).background(Color(task.color), CircleShape))
                Spacer(Modifier.width(8.dp))
                Text(task.name, color = Color(0xFFF3F5F7), fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text(DesktopHitTesting.formatTaskRange(task), color = Color(0xFF9CA6B5), fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun SleepLogTab(
    prefs: DesktopPreferences,
    healthState: DesktopHealthState,
    onUpdatePrefs: (DesktopPreferences) -> Unit,
    onReloadHealth: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            SectionTitle("Sleep Log (15-Day Debt Window)")
            Text(
                "${healthState.sourceLabel} · Weighted Debt: ${"%.2f".format(healthState.sleepDebt)}h",
                color = Color(0xFF9CA6B5),
                fontSize = 12.sp
            )
        }
        OutlinedButton(onClick = onReloadHealth) {
            Text("Reload")
        }
    }

    val grouped = remember(healthState.sleepLogs) {
        healthState.sleepLogs
            .groupBy { it.dateOfSleep }
            .entries
            .sortedByDescending { it.key }
            .take(15)
    }
    if (grouped.isEmpty()) {
        Text(
            "No sleep logs loaded yet. Point Model → Sleep Cache Path to python/health_state.json or fitbit_sleep_logs.json.",
            color = Color(0xFF9CA6B5),
            fontSize = 12.sp
        )
    } else {
        grouped.forEach { (date, logs) ->
            val excluded = date in prefs.modelSettings.excludedDates
            val totalHrs = logs.sumOf { it.minutesAsleep } / 60.0
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF22262F), RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = !excluded,
                    onCheckedChange = { include ->
                        val nextExcluded = if (include) {
                            prefs.modelSettings.excludedDates - date
                        } else {
                            (prefs.modelSettings.excludedDates + date).distinct()
                        }
                        onUpdatePrefs(prefs.copy(modelSettings = prefs.modelSettings.copy(excludedDates = nextExcluded)))
                    }
                )
                Text(date, color = Color(0xFFF3F5F7), fontSize = 13.sp, modifier = Modifier.width(100.dp))
                Text("${"%.2f".format(totalHrs)}h asleep (${logs.size} rec)", color = Color(0xFF9CA6B5), fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun ModelTab(
    prefs: DesktopPreferences,
    healthState: DesktopHealthState,
    onUpdatePrefs: (DesktopPreferences) -> Unit,
    onReloadHealth: () -> Unit
) {
    val ms = prefs.modelSettings
    fun updateModel(transform: (ModelSettings) -> ModelSettings) {
        onUpdatePrefs(prefs.copy(modelSettings = transform(ms)))
    }

    SectionTitle("Two-Process Alertness Model")
    ToggleRow("Use Personal Adaptive Model", ms.usePersonalModel) { updateModel { m -> m.copy(usePersonalModel = it) } }
    ToggleRow("Use HR Bathyphase Anchor", ms.useBathyphase) { updateModel { m -> m.copy(useBathyphase = it) } }
    ToggleRow("Include Naps in Debt", ms.includeNaps) { updateModel { m -> m.copy(includeNaps = it) } }

    SliderRow("Bedtime Goal", ms.bedtimeGoal, 6.0..12.0, "h") { updateModel { m -> m.copy(bedtimeGoal = it) } }
    SliderRow("Tau Wake", ms.tauWake, 10.0..36.0, "h") { updateModel { m -> m.copy(tauWake = it) } }
    SliderRow("Tau Sleep", ms.tauSleep, 1.5..8.0, "h") { updateModel { m -> m.copy(tauSleep = it) } }
    SliderRow("Sleep Inertia", ms.tauInertia, 0.0..4.0, "h") { updateModel { m -> m.copy(tauInertia = it) } }
    SliderRow("Debt Factor", ms.debtFactor, 0.0..2.5, "x") { updateModel { m -> m.copy(debtFactor = it) } }
    SliderRow("Circadian Offset", ms.circadianOffset, 6.0..18.0, "h") { updateModel { m -> m.copy(circadianOffset = it) } }

    var manualWake by remember(ms.manualWakeTime) { mutableStateOf(ms.manualWakeTime) }
    var latText by remember(prefs.latitude) { mutableStateOf(prefs.latitude.toString()) }
    var lonText by remember(prefs.longitude) { mutableStateOf(prefs.longitude.toString()) }
    var healthPath by remember(prefs.pythonHealthStatePath) { mutableStateOf(prefs.pythonHealthStatePath) }

    HorizontalDivider(color = Color(0xFF373E4B))
    SectionTitle("Location & Local Sleep Cache Bridge")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = latText,
            onValueChange = { latText = it },
            label = { Text("Latitude") },
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
        OutlinedTextField(
            value = lonText,
            onValueChange = { lonText = it },
            label = { Text("Longitude") },
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
        OutlinedTextField(
            value = manualWake,
            onValueChange = { manualWake = it },
            label = { Text("Manual Wake (HH:mm)") },
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
    }

    OutlinedTextField(
        value = healthPath,
        onValueChange = { healthPath = it },
        label = { Text("Optional Sleep Cache JSON Path (auto-detects python/health_state.json)") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    Text(healthState.sourceLabel, color = Color(0xFF9CA6B5), fontSize = 12.sp)

    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(onClick = {
            val lat = latText.toDoubleOrNull() ?: prefs.latitude
            val lon = lonText.toDoubleOrNull() ?: prefs.longitude
            onUpdatePrefs(
                prefs.copy(
                    latitude = lat,
                    longitude = lon,
                    pythonHealthStatePath = healthPath.trim(),
                    modelSettings = ms.copy(manualWakeTime = manualWake.trim())
                )
            )
            onReloadHealth()
        }) {
            Text("Apply Location & Cache")
        }
        OutlinedButton(onClick = { updateModel { ModelSettings() } }) {
            Text("Reset Model Defaults")
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        color = Color(0xFF55D6BE),
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold
    )
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = Color(0xFFF3F5F7), fontSize = 13.sp)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SliderRow(
    label: String,
    value: Double,
    range: ClosedFloatingPointRange<Double>,
    unit: String,
    onValueChange: (Double) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(
            "$label: ${"%.2f".format(value)}$unit",
            color = Color(0xFFF3F5F7),
            fontSize = 12.sp,
            modifier = Modifier.width(155.dp)
        )
        Slider(
            value = value.toFloat(),
            onValueChange = { onValueChange(it.toDouble()) },
            valueRange = range.start.toFloat()..range.endInclusive.toFloat(),
            modifier = Modifier.weight(1f)
        )
    }
}
