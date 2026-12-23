package com.example.a24_hr_clock.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Opacity
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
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

private val BgDark = Color(0xFF151820)
private val CardSurface = Color(0xFF1E222C)
private val CardBorder = Color(0xFF2D3342)
private val AccentTeal = Color(0xFF55D6BE)
private val TextPrimary = Color(0xFFF3F5F7)
private val TextMuted = Color(0xFF9CA6B5)

@Composable
fun DesktopSettingsContent(
    prefs: DesktopPreferences,
    syncState: DesktopSyncUiState,
    healthState: DesktopHealthState,
    onUpdatePrefs: (DesktopPreferences) -> Unit,
    onUpdateSyncConfig: (DesktopSyncConfig) -> Unit,
    onSyncNow: () -> Unit,
    onReloadHealth: () -> Unit,
    onResetPosition: () -> Unit = {}
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Display", "Sync", "Sleep Log", "Model")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
    ) {
        PrimaryTabRow(
            selectedTabIndex = selectedTab,
            containerColor = CardSurface,
            contentColor = AccentTeal
        ) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when (selectedTab) {
                0 -> DisplayTab(prefs, onUpdatePrefs, onResetPosition)
                1 -> SyncTab(syncState, onUpdateSyncConfig, onSyncNow)
                2 -> SleepLogTab(prefs, healthState, onUpdatePrefs, onReloadHealth)
                3 -> ModelTab(prefs, healthState, onUpdatePrefs, onReloadHealth)
            }
        }
    }
}

/**
 * Compact Display Settings mirroring Android's DisplaySettingsScreen organization & bespoke glyphs:
 * ELEMENTS -> SLEEP (with 4-item master group + indented sub-toggles) -> ENERGY -> CALENDAR -> WINDOW.
 */
@Composable
private fun DisplayTab(
    prefs: DesktopPreferences,
    onUpdatePrefs: (DesktopPreferences) -> Unit,
    onResetPosition: () -> Unit
) {
    val cs = prefs.clockSettings
    var sleepGroupExpanded by remember { mutableStateOf(true) }

    fun updateClock(transform: (ClockSettings) -> ClockSettings) {
        onUpdatePrefs(prefs.copy(clockSettings = transform(cs)))
    }

    // Header bar with compact Reset Defaults button (mirrors Android Display tab)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Display Elements", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        OutlinedButton(
            onClick = { onUpdatePrefs(prefs.copy(clockSettings = DesktopPreferences().clockSettings)) },
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
            modifier = Modifier.height(28.dp)
        ) {
            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(4.dp))
            Text("Reset Defaults", fontSize = 11.sp)
        }
    }

    // 1. ELEMENTS
    SettingsCard("ELEMENTS") {
        CompactSettingToggle("Clock Face Numbers", cs.showNumbers, { DesktopGlyphNumbers() }) {
            updateClock { c -> c.copy(showNumbers = it) }
        }
        CompactSettingToggle("Sun & Moon Icons", cs.showSunMoon, { DesktopGlyphSunMoon() }) {
            updateClock { c -> c.copy(showSunMoon = it) }
        }
        CompactSettingToggle("Horizon Bloom", cs.showHorizonBloom, { DesktopGlyphHorizonBloom() }) {
            updateClock { c -> c.copy(showHorizonBloom = it) }
        }
        CompactSettingToggle("Show Planned Tasks", cs.showTasks, { DesktopGlyphPlannedTasks() }) {
            updateClock { c -> c.copy(showTasks = it) }
        }
    }

    // 2. SLEEP (matches Android's master Sleep group + indented 4-toggle block)
    SettingsCard("SLEEP") {
        val groupLabel = if (cs.sleepGroupMixed) {
            "Sleep · ${cs.sleepGroupOnCount} of 4 on"
        } else {
            "Sleep"
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .clickable { sleepGroupExpanded = !sleepGroupExpanded }
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DesktopGlyphSleepGroup()
            Spacer(Modifier.width(8.dp))
            Text(groupLabel, color = TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Icon(
                imageVector = if (sleepGroupExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = if (sleepGroupExpanded) "Collapse sleep layers" else "Expand sleep layers",
                tint = TextMuted,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(4.dp))
            Switch(
                checked = cs.sleepGroupAllOn,
                onCheckedChange = { updateClock { c -> c.withSleepGroup(it) } },
                modifier = Modifier.scale(0.76f).height(26.dp)
            )
        }

        if (sleepGroupExpanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, top = 2.dp, bottom = 2.dp),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                CompactSettingToggle("Show Sleep on Clock", cs.showSleep, { DesktopGlyphSleepArc(showTotalBedtime = cs.showTotalBedtime) }) {
                    updateClock { c -> c.copy(showSleep = it) }
                }
                CompactSettingToggle("Wind-down Wedge", cs.showWindDown, { DesktopGlyphWindDown() }) {
                    updateClock { c -> c.copy(showWindDown = it) }
                }
                CompactSettingToggle("Grogginess Wedge", cs.showGrogginess, { DesktopGlyphGrogginess() }) {
                    updateClock { c -> c.copy(showGrogginess = it) }
                }
                CompactSettingToggle("Show Sleep Stages", cs.showSleepStages, { DesktopGlyphSleepStages() }) {
                    updateClock { c -> c.copy(showSleepStages = it) }
                }
            }
        }

        HorizontalDivider(color = CardBorder, modifier = Modifier.padding(vertical = 3.dp))
        CompactSettingToggle("Show Sleep Debt Text", cs.showSleepDebtText, { DesktopGlyphSleepDebtText() }) {
            updateClock { c -> c.copy(showSleepDebtText = it) }
        }
        CompactSettingToggle("Subtract Awake", !cs.showTotalBedtime, { DesktopGlyphSubtractAwake() }) {
            updateClock { c -> c.copy(showTotalBedtime = !it) }
        }
        CompactSettingToggle("Awake Moments", cs.showAwakeMoments, { DesktopGlyphAwakeMoments() }) {
            updateClock { c -> c.copy(showAwakeMoments = it) }
        }
        CompactSettingToggle("Show Wake-up Indicator", cs.showManualWake, { DesktopGlyphWakeIndicator() }) {
            updateClock { c -> c.copy(showManualWake = it) }
        }
        CompactSettingToggle("Bathyphase Indicator", cs.showBathyphase, { DesktopGlyphBathyphase() }) {
            updateClock { c -> c.copy(showBathyphase = it) }
        }
        CompactSettingToggle("Acrophase Indicator", cs.showAcrophase, { DesktopGlyphAcrophase() }) {
            updateClock { c -> c.copy(showAcrophase = it) }
        }
        CompactSettingToggle("Bedtime Countdown", cs.showBedtimeCountdown, { DesktopGlyphBedtimeCountdown() }) {
            updateClock { c -> c.copy(showBedtimeCountdown = it) }
        }
    }

    // 3. ENERGY
    SettingsCard("ENERGY") {
        CompactSettingToggle("Show Energy Curve", cs.showEnergy, { DesktopGlyphEnergyCurve() }) {
            updateClock { c -> c.copy(showEnergy = it) }
        }
        CompactSettingToggle("Show Energy %", cs.showEnergyPct, { DesktopGlyphEnergyPct() }) {
            updateClock { c -> c.copy(showEnergyPct = it) }
        }
        CompactSettingToggle("Normalize Energy", cs.normalizeEnergy, { DesktopGlyphNormalizeEnergy() }) {
            updateClock { c -> c.copy(normalizeEnergy = it) }
        }
    }

    // 4. CALENDAR
    SettingsCard("CALENDAR") {
        CompactSettingToggle("Show Calendar Events", cs.showCalendar, { DesktopGlyphCalendarEvents() }) {
            updateClock { c -> c.copy(showCalendar = it) }
        }
    }

    // 5. WINDOW (Desktop-specific controls)
    SettingsCard("DESKTOP WINDOW") {
        CompactSettingToggle(
            label = "Always on Top",
            checked = prefs.alwaysOnTop,
            icon = {
                Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.PushPin, contentDescription = null, tint = Color(0xFFFF9F1C), modifier = Modifier.size(18.dp))
                }
            }
        ) {
            onUpdatePrefs(prefs.copy(alwaysOnTop = it))
        }
        CompactSettingToggle(
            label = "Transparent When Idle",
            checked = prefs.idleTransparent,
            icon = {
                Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Opacity, contentDescription = null, tint = AccentTeal, modifier = Modifier.size(18.dp))
                }
            }
        ) {
            onUpdatePrefs(prefs.copy(idleTransparent = it))
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp)
        ) {
            Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.AspectRatio, contentDescription = null, tint = TextMuted, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(8.dp))
            Text("Size ${prefs.windowSize}px", color = TextPrimary, fontSize = 12.sp, modifier = Modifier.width(74.dp))
            Slider(
                value = prefs.windowSize.toFloat(),
                onValueChange = { onUpdatePrefs(prefs.copy(windowSize = it.roundToInt().coerceIn(180, 960))) },
                valueRange = 180f..960f,
                modifier = Modifier.weight(1f).height(28.dp)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.End
        ) {
            OutlinedButton(
                onClick = onResetPosition,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                modifier = Modifier.height(28.dp)
            ) {
                Text("Center Window on Screen", fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(CardSurface, RoundedCornerShape(10.dp))
            .border(1.dp, CardBorder, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = title,
            color = AccentTeal,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            modifier = Modifier.padding(start = 4.dp, bottom = 3.dp)
        )
        content()
    }
}

@Composable
private fun CompactSettingToggle(
    label: String,
    checked: Boolean,
    icon: (@Composable () -> Unit)? = null,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            icon()
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = label,
            color = TextPrimary,
            fontSize = 12.5.sp,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.scale(0.76f).height(26.dp)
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

    SettingsCard("CLOUDFLARE RELAY CONNECTION") {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)) {
            val dotColor = when (syncState.status) {
                SyncConnectionStatus.CONNECTED -> Color(0xFF22C55E)
                SyncConnectionStatus.SYNCING, SyncConnectionStatus.EMPTY -> Color(0xFFF59E0B)
                SyncConnectionStatus.UNAUTHORIZED, SyncConnectionStatus.OFFLINE -> Color(0xFFFF6B6B)
                SyncConnectionStatus.UNCONFIGURED -> TextMuted
            }
            Box(modifier = Modifier.size(9.dp).background(dotColor, CircleShape))
            Spacer(Modifier.width(8.dp))
            Text(syncState.statusMessage, color = TextPrimary, fontSize = 12.sp)
        }

        Spacer(Modifier.height(4.dp))
        OutlinedTextField(
            value = relayUrl,
            onValueChange = { relayUrl = it },
            label = { Text("Relay URL", fontSize = 11.sp) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(4.dp))
        OutlinedTextField(
            value = syncToken,
            onValueChange = { syncToken = it },
            label = { Text("EVENTS_SYNC_TOKEN", fontSize = 11.sp) },
            singleLine = true,
            visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                TextButton(onClick = { showToken = !showToken }) {
                    Text(if (showToken) "Hide" else "Show", fontSize = 11.sp)
                }
            },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = pollSecs,
                onValueChange = { pollSecs = it.filter { ch -> ch.isDigit() } },
                label = { Text("Poll (s)", fontSize = 11.sp) },
                singleLine = true,
                modifier = Modifier.width(96.dp)
            )
            Button(onClick = {
                onUpdateSyncConfig(
                    DesktopSyncConfig(
                        relayUrl = relayUrl,
                        syncToken = syncToken,
                        pollIntervalSeconds = (pollSecs.toIntOrNull() ?: 30).coerceIn(10, 300)
                    )
                )
            }) {
                Text("Save", fontSize = 12.sp)
            }
            OutlinedButton(onClick = onSyncNow) {
                Text("Sync Now", fontSize = 12.sp)
            }
        }
    }

    SettingsCard("SYNCED CALENDAR EVENTS (${syncState.windowedEvents.size})") {
        if (syncState.windowedEvents.isEmpty()) {
            Text("No active/upcoming timed events in the next 24h.", color = TextMuted, fontSize = 11.5.sp, modifier = Modifier.padding(4.dp))
        } else {
            val zone = ZoneId.systemDefault()
            syncState.windowedEvents.forEach { ev ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(BgDark, RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(ev.title, color = TextPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Text(DesktopHitTesting.formatEventRange(ev, zone), color = TextMuted, fontSize = 11.sp)
                }
            }
        }
    }

    SettingsCard("SYNCED PLANNED TASKS (${syncState.plannedTasks.size})") {
        if (syncState.plannedTasks.isEmpty()) {
            Text("No planned tasks synced from Android Plan tab.", color = TextMuted, fontSize = 11.5.sp, modifier = Modifier.padding(4.dp))
        } else {
            syncState.plannedTasks.forEach { task ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(BgDark, RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.size(9.dp).background(Color(task.color), CircleShape))
                    Spacer(Modifier.width(8.dp))
                    Text(task.name, color = TextPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Text(DesktopHitTesting.formatTaskRange(task), color = TextMuted, fontSize = 11.sp)
                }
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
    SettingsCard("15-DAY SLEEP DEBT WINDOW") {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "${healthState.sourceLabel} · Debt: ${"%.2f".format(healthState.sleepDebt)}h",
                color = TextMuted,
                fontSize = 11.5.sp,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = onReloadHealth,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                modifier = Modifier.height(26.dp)
            ) {
                Text("Reload", fontSize = 11.sp)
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
            Text("No sleep logs synced or cached yet.", color = TextMuted, fontSize = 12.sp, modifier = Modifier.padding(4.dp))
        } else {
            grouped.forEach { (date, logs) ->
                val excluded = date in prefs.modelSettings.excludedDates
                val totalHrs = logs.sumOf { it.minutesAsleep } / 60.0
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(BgDark, RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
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
                        },
                        modifier = Modifier.scale(0.85f).size(26.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(date, color = TextPrimary, fontSize = 12.sp, modifier = Modifier.width(88.dp))
                    Text("${"%.2f".format(totalHrs)}h asleep (${logs.size})", color = TextMuted, fontSize = 11.5.sp)
                }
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

    SettingsCard("TWO-PROCESS ALERTNESS MODEL") {
        CompactSettingToggle("Use Personal Adaptive Model", ms.usePersonalModel) { updateModel { m -> m.copy(usePersonalModel = it) } }
        CompactSettingToggle("Use HR Bathyphase Anchor", ms.useBathyphase) { updateModel { m -> m.copy(useBathyphase = it) } }
        CompactSettingToggle("Include Naps in Debt", ms.includeNaps) { updateModel { m -> m.copy(includeNaps = it) } }

        CompactSliderRow("Bedtime Goal", ms.bedtimeGoal, 6.0..12.0, "h") { updateModel { m -> m.copy(bedtimeGoal = it) } }
        CompactSliderRow("Tau Wake", ms.tauWake, 10.0..36.0, "h") { updateModel { m -> m.copy(tauWake = it) } }
        CompactSliderRow("Tau Sleep", ms.tauSleep, 1.5..8.0, "h") { updateModel { m -> m.copy(tauSleep = it) } }
        CompactSliderRow("Sleep Inertia", ms.tauInertia, 0.0..4.0, "h") { updateModel { m -> m.copy(tauInertia = it) } }
        CompactSliderRow("Debt Factor", ms.debtFactor, 0.0..2.5, "x") { updateModel { m -> m.copy(debtFactor = it) } }
        CompactSliderRow("Circadian Offset", ms.circadianOffset, 6.0..18.0, "h") { updateModel { m -> m.copy(circadianOffset = it) } }
    }

    var manualWake by remember(ms.manualWakeTime) { mutableStateOf(ms.manualWakeTime) }
    var latText by remember(prefs.latitude) { mutableStateOf(prefs.latitude.toString()) }
    var lonText by remember(prefs.longitude) { mutableStateOf(prefs.longitude.toString()) }
    var healthPath by remember(prefs.sleepCachePath) { mutableStateOf(prefs.sleepCachePath) }

    SettingsCard("LOCATION & SLEEP CACHE") {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(value = latText, onValueChange = { latText = it }, label = { Text("Lat", fontSize = 11.sp) }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = lonText, onValueChange = { lonText = it }, label = { Text("Lon", fontSize = 11.sp) }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = manualWake, onValueChange = { manualWake = it }, label = { Text("Wake", fontSize = 11.sp) }, singleLine = true, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(4.dp))
        OutlinedTextField(
            value = healthPath,
            onValueChange = { healthPath = it },
            label = { Text("Optional Sleep Cache JSON Path (manual override)", fontSize = 11.sp) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Text(healthState.sourceLabel, color = TextMuted, fontSize = 11.sp, modifier = Modifier.padding(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                onUpdatePrefs(
                    prefs.copy(
                        latitude = latText.toDoubleOrNull() ?: prefs.latitude,
                        longitude = lonText.toDoubleOrNull() ?: prefs.longitude,
                        sleepCachePath = healthPath.trim(),
                        modelSettings = ms.copy(manualWakeTime = manualWake.trim())
                    )
                )
                onReloadHealth()
            }) {
                Text("Apply", fontSize = 12.sp)
            }
            OutlinedButton(onClick = { updateModel { ModelSettings() } }) {
                Text("Reset Model", fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun CompactSliderRow(
    label: String,
    value: Double,
    range: ClosedFloatingPointRange<Double>,
    unit: String,
    onValueChange: (Double) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        Text(
            "$label: ${"%.2f".format(value)}$unit",
            color = TextPrimary,
            fontSize = 11.5.sp,
            modifier = Modifier.width(142.dp)
        )
        Slider(
            value = value.toFloat(),
            onValueChange = { onValueChange(it.toDouble()) },
            valueRange = range.start.toFloat()..range.endInclusive.toFloat(),
            modifier = Modifier.weight(1f).height(26.dp)
        )
    }
}
