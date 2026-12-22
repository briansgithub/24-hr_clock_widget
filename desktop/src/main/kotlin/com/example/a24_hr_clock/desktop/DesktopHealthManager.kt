package com.example.a24_hr_clock.desktop

import com.example.a24_hr_clock.logic.AwakePeriod
import com.example.a24_hr_clock.logic.EnergyCalculator
import com.example.a24_hr_clock.logic.ModelSettings
import com.example.a24_hr_clock.logic.SleepLog
import com.example.a24_hr_clock.logic.SleepLogEntry
import com.example.a24_hr_clock.logic.StageSeg
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDate

data class DesktopHealthState(
    val sleepLogs: List<SleepLogEntry> = emptyList(),
    val bathyphaseHour: Double? = null,
    val sleepDebt: Double = 0.0,
    val sourceLabel: String = "No sleep cache loaded"
)

/**
 * Loads sleep logs + bathyphase (including read-only bridge from python/health_state.json or
 * python/fitbit_sleep_logs.json during transition) and computes debt/energy using :shared's
 * EnergyCalculator so desktop matches Android math 1:1.
 */
class DesktopHealthManager {
    private val json = Json { ignoreUnknownKeys = true }
    private val _state = MutableStateFlow(DesktopHealthState())
    val state: StateFlow<DesktopHealthState> = _state.asStateFlow()

    fun reload(modelSettings: ModelSettings, configuredPath: String = "") {
        val (logs, bathy, label) = loadSleepSource(configuredPath)
        val debt = computeDebt(logs, modelSettings)
        _state.value = DesktopHealthState(
            sleepLogs = logs,
            bathyphaseHour = bathy,
            sleepDebt = debt,
            sourceLabel = label
        )
    }

    fun applySyncedSleep(
        sleepLogs: List<SleepLogEntry>,
        bathyphaseHour: Double?,
        sourceDevice: String,
        modelSettings: ModelSettings
    ) {
        if (sleepLogs.isEmpty() && bathyphaseHour == null) return
        val sorted = sleepLogs.sortedByDescending { it.dateOfSleep }
        val effectiveLogs = if (sorted.isNotEmpty()) sorted else _state.value.sleepLogs
        val effectiveBathy = bathyphaseHour ?: _state.value.bathyphaseHour
        val debt = computeDebt(effectiveLogs, modelSettings)
        val device = sourceDevice.ifBlank { "Android" }
        _state.value = DesktopHealthState(
            sleepLogs = effectiveLogs,
            bathyphaseHour = effectiveBathy,
            sleepDebt = debt,
            sourceLabel = "Synced ${effectiveLogs.size} sleep logs from $device"
        )
    }

    fun recalculate(modelSettings: ModelSettings) {
        val current = _state.value
        _state.value = current.copy(sleepDebt = computeDebt(current.sleepLogs, modelSettings))
    }

    private fun computeDebt(logs: List<SleepLogEntry>, modelSettings: ModelSettings): Double {
        if (logs.isEmpty()) return 0.0
        val mainSleeps = logs.filter { it.isMainSleep && it.dateOfSleep !in modelSettings.excludedDates }
        val efficiency = if (mainSleeps.isNotEmpty()) {
            mainSleeps.map { if (it.timeInBed > 0) it.minutesAsleep.toDouble() / it.timeInBed else 0.92 }.average()
        } else {
            0.92
        }
        val sleepNeed = modelSettings.bedtimeGoal * efficiency
        return EnergyCalculator.computeSleepDebt(
            sleepLogs = logs.map { SleepLog(it.dateOfSleep, it.minutesAsleep, it.isMainSleep, it.timeInBed) },
            sleepNeedHours = sleepNeed,
            includeNaps = modelSettings.includeNaps,
            excludedDates = modelSettings.excludedDates
        )
    }

    private fun loadSleepSource(configuredPath: String): Triple<List<SleepLogEntry>, Double?, String> {
        val candidates = buildList {
            if (configuredPath.isNotBlank()) add(File(configuredPath))
            add(File("python/health_state.json"))
            add(File("../python/health_state.json"))
            add(File("python/fitbit_sleep_logs.json"))
            add(File("../python/fitbit_sleep_logs.json"))
        }
        for (file in candidates) {
            if (!file.isFile) continue
            val parsed = runCatching { parseHealthJson(file.toPath()) }.getOrNull()
            if (parsed != null && parsed.first.isNotEmpty()) {
                return Triple(parsed.first, parsed.second, "Loaded ${parsed.first.size} logs from ${file.name}")
            }
        }
        return Triple(emptyList(), null, "No local sleep cache found")
    }

    private fun parseHealthJson(path: Path): Pair<List<SleepLogEntry>, Double?> {
        val root = json.parseToJsonElement(Files.readString(path)).jsonObject
        val logsArray = (root["logs"] as? JsonArray) ?: (root["sleep_logs"] as? JsonArray) ?: JsonArray(emptyList())
        val bathy = root["bathyphase"]?.jsonPrimitive?.doubleOrNull
        val logs = logsArray.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val date = obj["dateOfSleep"]?.jsonPrimitive?.content ?: return@mapNotNull null
            val start = obj["startTime"]?.jsonPrimitive?.content ?: return@mapNotNull null
            val end = obj["endTime"]?.jsonPrimitive?.content ?: return@mapNotNull null
            val minutesAsleep = obj["minutesAsleep"]?.jsonPrimitive?.intOrNull ?: 0
            val timeInBed = obj["timeInBed"]?.jsonPrimitive?.intOrNull ?: minutesAsleep
            val isMain = obj["isMainSleep"]?.jsonPrimitive?.booleanOrNull ?: true
            val awakePeriods = (obj["awakePeriods"] as? JsonArray)?.mapNotNull { item ->
                val aObj = item as? JsonObject ?: return@mapNotNull null
                val o = aObj["o"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
                val d = aObj["d"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
                AwakePeriod(o, d)
            }?.takeIf { it.isNotEmpty() }
            val stages = (obj["stages"] as? JsonArray)?.mapNotNull { item ->
                val sObj = item as? JsonObject ?: return@mapNotNull null
                val o = sObj["o"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
                val d = sObj["d"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
                val s = sObj["s"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
                StageSeg(o, d, s)
            }?.takeIf { it.isNotEmpty() }
            SleepLogEntry(
                dateOfSleep = date,
                startTime = start,
                endTime = end,
                minutesAsleep = minutesAsleep,
                timeInBed = timeInBed,
                isMainSleep = isMain,
                awakePeriods = awakePeriods,
                stages = stages
            )
        }.sortedByDescending { it.dateOfSleep }
        return logs to bathy
    }

    companion object {
        fun activeSleepLogsForToday(sleepLogs: List<SleepLogEntry>): List<SleepLogEntry> {
            val today = LocalDate.now().toString()
            val todayLogs = sleepLogs.filter { it.dateOfSleep == today }
            if (todayLogs.isNotEmpty()) return todayLogs
            val latestDate = sleepLogs.maxByOrNull { it.dateOfSleep }?.dateOfSleep ?: return emptyList()
            return sleepLogs.filter { it.dateOfSleep == latestDate }
        }
    }
}
