package com.example.a24_hr_clock.desktop

import com.example.a24_hr_clock.logic.ClockSettings
import com.example.a24_hr_clock.logic.ModelSettings
import com.example.a24_hr_clock.sync.SyncedEventsSnapshot
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.StandardCopyOption
import java.util.Properties

@Serializable
data class DesktopPreferences(
    val clockSettings: ClockSettings = ClockSettings(
        showNumbers = false,
        showSleep = true,
        showEnergy = true,
        showSleepStages = true,
        showSunMoon = true,
        showSleepDebtText = true,
        showCalendar = true,
        showTasks = true,
        showManualWake = false,
        showBathyphase = true,
        showAcrophase = true,
        showGrogginess = false,
        showWindDown = false,
        showBedtimeCountdown = false
    ),
    val modelSettings: ModelSettings = ModelSettings(),
    val alwaysOnTop: Boolean = true,
    val idleTransparent: Boolean = true,
    val windowX: Int = 24,
    val windowY: Int = 110,
    val windowSize: Int = 300,
    val latitude: Double = 40.7128,
    val longitude: Double = -74.0060,
    val pythonHealthStatePath: String = ""
)

@Serializable
data class DesktopSyncConfig(
    val relayUrl: String = "",
    val syncToken: String = "",
    val pollIntervalSeconds: Int = 30
) {
    val isConfigured: Boolean
        get() = relayUrl.isNotBlank() && syncToken.isNotBlank()
}

@Serializable
data class CachedEventsEnvelope(
    val etag: String = "",
    val fetchedAtMillis: Long = 0L,
    val snapshot: SyncedEventsSnapshot
)

class DesktopConfigStore(
    val configDir: Path = defaultConfigDir()
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    private val settingsFile: Path = configDir.resolve("settings.json")
    private val syncFile: Path = configDir.resolve("sync.json")
    private val cacheFile: Path = configDir.resolve("events_cache.json")

    init {
        Files.createDirectories(configDir)
    }

    fun loadPreferences(): DesktopPreferences {
        if (!Files.exists(settingsFile)) return DesktopPreferences()
        return runCatching {
            json.decodeFromString<DesktopPreferences>(Files.readString(settingsFile))
        }.getOrElse { DesktopPreferences() }
    }

    fun savePreferences(prefs: DesktopPreferences) {
        writeAtomic(settingsFile, json.encodeToString(prefs))
    }

    fun loadSyncConfig(): DesktopSyncConfig {
        if (Files.exists(syncFile)) {
            runCatching {
                return json.decodeFromString<DesktopSyncConfig>(Files.readString(syncFile))
            }
        }
        // Convenience bootstrap for local development: seed from repo local.properties if present.
        val seeded = seedFromLocalProperties()
        if (seeded.isConfigured) {
            return seeded
        }
        return DesktopSyncConfig()
    }

    fun saveSyncConfig(config: DesktopSyncConfig) {
        writeAtomic(syncFile, json.encodeToString(config))
    }

    fun loadCachedEvents(): CachedEventsEnvelope? {
        if (!Files.exists(cacheFile)) return null
        return runCatching {
            json.decodeFromString<CachedEventsEnvelope>(Files.readString(cacheFile))
        }.getOrNull()
    }

    fun saveCachedEvents(envelope: CachedEventsEnvelope) {
        writeAtomic(cacheFile, json.encodeToString(envelope))
    }

    private fun seedFromLocalProperties(): DesktopSyncConfig {
        val candidates = listOf(
            File("local.properties"),
            File("../local.properties")
        )
        val propFile = candidates.firstOrNull { it.isFile } ?: return DesktopSyncConfig()
        val props = Properties()
        runCatching { propFile.inputStream().use { props.load(it) } }
        val url = props.getProperty("SLEEP_RELAY_URL", "").trim()
        val token = props.getProperty("EVENTS_SYNC_TOKEN", "").trim()
        return DesktopSyncConfig(relayUrl = url, syncToken = token)
    }

    private fun writeAtomic(target: Path, content: String) {
        Files.createDirectories(target.parent)
        val tmp = target.resolveSibling("${target.fileName}.tmp")
        Files.writeString(tmp, content)
        Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING)
    }

    companion object {
        fun defaultConfigDir(): Path {
            val envOverride = System.getenv("DESKTOP_CLOCK_CONFIG_DIR")?.trim()
            if (!envOverride.isNullOrEmpty()) return Paths.get(envOverride)
            val os = System.getProperty("os.name").orEmpty().lowercase()
            val home = System.getProperty("user.home")
            return when {
                os.contains("win") -> {
                    val appData = System.getenv("APPDATA")?.takeIf { it.isNotBlank() } ?: home
                    Paths.get(appData, "24hr-clock")
                }
                os.contains("mac") -> Paths.get(home, "Library", "Application Support", "24hr-clock")
                else -> {
                    val xdg = System.getenv("XDG_CONFIG_HOME")?.takeIf { it.isNotBlank() }
                    if (xdg != null) Paths.get(xdg, "24hr-clock") else Paths.get(home, ".config", "24hr-clock")
                }
            }
        }
    }
}
