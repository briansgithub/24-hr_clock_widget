package com.example.a24_hr_clock.desktop

import com.example.a24_hr_clock.logic.CalendarEvent
import com.example.a24_hr_clock.logic.CalendarWindow
import com.example.a24_hr_clock.logic.PlannedTask
import com.example.a24_hr_clock.sync.EventsFetchResult
import com.example.a24_hr_clock.sync.EventsRelayClient
import com.example.a24_hr_clock.sync.SyncedEventsSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import java.time.ZoneId
import java.util.concurrent.TimeUnit

enum class SyncConnectionStatus {
    UNCONFIGURED,
    SYNCING,
    CONNECTED,
    EMPTY,
    UNAUTHORIZED,
    OFFLINE
}

data class DesktopSyncUiState(
    val config: DesktopSyncConfig = DesktopSyncConfig(),
    val snapshot: SyncedEventsSnapshot? = null,
    val windowedEvents: List<CalendarEvent> = emptyList(),
    val plannedTasks: List<PlannedTask> = emptyList(),
    val etag: String = "",
    val lastPollAtMillis: Long = 0L,
    val lastSyncedAtMillis: Long = 0L,
    val status: SyncConnectionStatus = SyncConnectionStatus.UNCONFIGURED,
    val statusMessage: String = "Configure Relay URL & Sync Token in Settings"
)

class DesktopEventsSyncManager(
    private val store: DesktopConfigStore,
    private val scope: CoroutineScope,
    private val client: EventsRelayClient = desktopRelayClient(),
    private val nowProvider: () -> Long = System::currentTimeMillis,
    private val zoneIdProvider: () -> ZoneId = ZoneId::systemDefault
) {
    private val pollMutex = Mutex()
    private val _state = MutableStateFlow(initialState())
    val state: StateFlow<DesktopSyncUiState> = _state.asStateFlow()

    private var pollJob: Job? = null
    private var lastWindowMinute: Long = Long.MIN_VALUE

    private fun initialState(): DesktopSyncUiState {
        val config = store.loadSyncConfig()
        val cached = store.loadCachedEvents()
        val snapshot = cached?.snapshot
        val now = nowProvider()
        val windowed = snapshot?.let {
            lastWindowMinute = now / 60_000L
            CalendarWindow.build(it.toRawCalendarEvents(), now, zoneIdProvider())
        }.orEmpty()
        val status = when {
            !config.isConfigured -> SyncConnectionStatus.UNCONFIGURED
            snapshot != null -> SyncConnectionStatus.CONNECTED
            else -> SyncConnectionStatus.SYNCING
        }
        val msg = when {
            !config.isConfigured -> "Configure Relay URL & Sync Token in Settings → Sync"
            snapshot != null -> "Loaded cached snapshot (${snapshot.sourceDevice})"
            else -> "Connecting to relay..."
        }
        return DesktopSyncUiState(
            config = config,
            snapshot = snapshot,
            windowedEvents = windowed,
            plannedTasks = snapshot?.plannedTasks?.filter { it.isValid }.orEmpty(),
            etag = cached?.etag.orEmpty(),
            lastSyncedAtMillis = cached?.fetchedAtMillis ?: 0L,
            status = status,
            statusMessage = msg
        )
    }

    fun start() {
        restartPollingLoop()
    }

    fun updateConfig(newConfig: DesktopSyncConfig) {
        val cleaned = newConfig.copy(
            relayUrl = newConfig.relayUrl.trim().trimEnd('/'),
            syncToken = newConfig.syncToken.trim(),
            pollIntervalSeconds = newConfig.pollIntervalSeconds.coerceIn(10, 300)
        )
        store.saveSyncConfig(cleaned)
        _state.value = _state.value.copy(
            config = cleaned,
            etag = "",
            status = if (cleaned.isConfigured) SyncConnectionStatus.SYNCING else SyncConnectionStatus.UNCONFIGURED,
            statusMessage = if (cleaned.isConfigured) "Syncing..." else "Configure Relay URL & Sync Token in Settings → Sync"
        )
        restartPollingLoop()
    }

    fun triggerPollIfStale(maxAgeMillis: Long = 10_000L) {
        val current = _state.value
        if (!current.config.isConfigured) return
        if (nowProvider() - current.lastPollAtMillis < maxAgeMillis) return
        scope.launch(Dispatchers.IO) { pollOnce(forceFull = false) }
    }

    fun syncNow() {
        scope.launch(Dispatchers.IO) { pollOnce(forceFull = true) }
    }

    fun recomputeWindow() {
        val current = _state.value
        val snapshot = current.snapshot ?: return
        val now = nowProvider()
        lastWindowMinute = now / 60_000L
        val windowed = CalendarWindow.build(snapshot.toRawCalendarEvents(), now, zoneIdProvider())
        if (windowed != current.windowedEvents) {
            _state.value = current.copy(windowedEvents = windowed)
        }
    }

    private fun restartPollingLoop() {
        pollJob?.cancel()
        val cfg = _state.value.config
        if (!cfg.isConfigured) return
        pollJob = scope.launch(Dispatchers.IO) {
            while (isActive) {
                pollOnce(forceFull = false)
                delay(_state.value.config.pollIntervalSeconds.coerceIn(10, 300) * 1_000L)
            }
        }
    }

    suspend fun pollOnce(forceFull: Boolean = false): EventsFetchResult = pollMutex.withLock {
        val current = _state.value
        val cfg = current.config
        if (!cfg.isConfigured) {
            _state.value = current.copy(
                status = SyncConnectionStatus.UNCONFIGURED,
                statusMessage = "Configure Relay URL & Sync Token in Settings → Sync"
            )
            return@withLock EventsFetchResult.NotConfigured
        }

        val now = nowProvider()
        val ifNoneMatch = if (forceFull) null else current.etag.takeIf { it.isNotBlank() }
        val result = client.fetchSnapshot(cfg.relayUrl, cfg.syncToken, ifNoneMatch)

        when (result) {
            is EventsFetchResult.Updated -> {
                val snap = result.snapshot
                lastWindowMinute = now / 60_000L
                val windowed = CalendarWindow.build(snap.toRawCalendarEvents(), now, zoneIdProvider())
                val tasks = snap.plannedTasks.filter { it.isValid }
                runCatching {
                    store.saveCachedEvents(CachedEventsEnvelope(result.etag, now, snap))
                }
                _state.value = current.copy(
                    snapshot = snap,
                    windowedEvents = windowed,
                    plannedTasks = tasks,
                    etag = result.etag,
                    lastPollAtMillis = now,
                    lastSyncedAtMillis = now,
                    status = SyncConnectionStatus.CONNECTED,
                    statusMessage = "Synced from ${snap.sourceDevice.ifBlank { "Android" }} · ${windowed.size} events · ${tasks.size} tasks"
                )
            }
            is EventsFetchResult.NotModified -> {
                val snap = current.snapshot
                val minute = now / 60_000L
                val windowed = if (snap != null && minute != lastWindowMinute) {
                    lastWindowMinute = minute
                    CalendarWindow.build(snap.toRawCalendarEvents(), now, zoneIdProvider())
                } else {
                    current.windowedEvents
                }
                val tasks = current.plannedTasks
                _state.value = current.copy(
                    windowedEvents = windowed,
                    plannedTasks = tasks,
                    etag = result.etag.ifBlank { current.etag },
                    lastPollAtMillis = now,
                    lastSyncedAtMillis = now,
                    status = SyncConnectionStatus.CONNECTED,
                    statusMessage = "Up to date (${snap?.sourceDevice?.ifBlank { "Android" } ?: "Android"}) · ${windowed.size} events · ${tasks.size} tasks"
                )
            }
            EventsFetchResult.Empty -> {
                _state.value = current.copy(
                    lastPollAtMillis = now,
                    status = SyncConnectionStatus.EMPTY,
                    statusMessage = "Relay ready — waiting for first sync from Pixel 9 Pro"
                )
            }
            EventsFetchResult.Unauthorized -> {
                _state.value = current.copy(
                    lastPollAtMillis = now,
                    status = SyncConnectionStatus.UNAUTHORIZED,
                    statusMessage = "Sync token rejected (401) — verify token in Settings → Sync"
                )
            }
            EventsFetchResult.NotConfigured -> {
                _state.value = current.copy(
                    lastPollAtMillis = now,
                    status = SyncConnectionStatus.UNCONFIGURED,
                    statusMessage = "Relay secret EVENTS_SYNC_TOKEN is not set on server"
                )
            }
            is EventsFetchResult.Error -> {
                val cachedNote = if (current.snapshot != null) " (showing cached)" else ""
                _state.value = current.copy(
                    lastPollAtMillis = now,
                    status = SyncConnectionStatus.OFFLINE,
                    statusMessage = "Offline / relay error: ${result.message}$cachedNote"
                )
            }
        }
        return@withLock result
    }

    companion object {
        /**
         * Uses a zero-idle ConnectionPool so OkHttp's TaskRunner does not park a background
         * thread for 5 minutes with a non-10 ms wait timeout (which triggers jvm.dll 1 ms timer).
         */
        fun desktopRelayClient(): EventsRelayClient = EventsRelayClient(
            client = OkHttpClient.Builder()
                .connectionPool(ConnectionPool(0, 1, TimeUnit.SECONDS))
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .callTimeout(20, TimeUnit.SECONDS)
                .build()
        )
    }
}
