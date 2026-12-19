package com.example.a24_hr_clock.logic

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.a24_hr_clock.BuildConfig
import com.example.a24_hr_clock.sync.EventsPushResult
import com.example.a24_hr_clock.sync.EventsRelayClient
import com.example.a24_hr_clock.sync.SyncedCalendarEvent
import com.example.a24_hr_clock.sync.SyncedEventsSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.ZoneId
import java.util.concurrent.TimeUnit

private val Context.eventsSyncDataStore by preferencesDataStore(name = "events_sync_state")

@Serializable
data class EventsSyncState(
    val enabled: Boolean = false,
    val lastHash: String = "",
    val lastSyncedAtMillis: Long = 0L,
    val eventCount: Int = 0,
    val taskCount: Int = 0,
    val lastError: String? = null
)

class EventsSyncPublisher internal constructor(
    private val dataStore: DataStore<Preferences>,
    private val client: EventsRelayClient = EventsRelayClient(),
    private val relayUrlProvider: () -> String = { BuildConfig.SLEEP_RELAY_URL },
    private val syncTokenProvider: () -> String = { BuildConfig.EVENTS_SYNC_TOKEN },
    private val sourceDeviceProvider: () -> String = { Build.MODEL ?: "Android" },
    private val zoneIdProvider: () -> String = { ZoneId.systemDefault().id },
    private val nowProvider: () -> Long = System::currentTimeMillis,
    private val onScheduleRetry: (() -> Unit)? = null,
    private val onSchedulePeriodic: ((Boolean) -> Unit)? = null
) {
    private val key = stringPreferencesKey("events_sync_state_json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val mutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var started = false

    val stateFlow: Flow<EventsSyncState> = dataStore.data.map { prefs ->
        prefs[key]?.let {
            runCatching { json.decodeFromString<EventsSyncState>(it) }.getOrNull()
        } ?: EventsSyncState()
    }

    val isConfigured: Boolean
        get() = relayUrlProvider().isNotBlank() && syncTokenProvider().isNotBlank()

    private suspend fun updateState(transform: (EventsSyncState) -> EventsSyncState) {
        dataStore.edit { prefs ->
            val current = prefs[key]?.let {
                runCatching { json.decodeFromString<EventsSyncState>(it) }.getOrNull()
            } ?: EventsSyncState()
            prefs[key] = json.encodeToString(transform(current))
        }
    }

    @OptIn(FlowPreview::class)
    fun ensureStarted(context: Context) {
        if (started) return
        synchronized(this) {
            if (started) return
            val app = context.applicationContext
            SharedCalendarFeed.ensureStarted(app)
            val settings = SettingsManager(app)
            scope.launch {
                val enabled = stateFlow.first().enabled
                onSchedulePeriodic?.invoke(enabled)
            }
            scope.launch {
                combine(
                    SharedCalendarFeed.rawEventsFlow,
                    settings.plannedTasksFlow,
                    stateFlow.map { it.enabled }.distinctUntilChanged()
                ) { rawEvents, tasks, enabled ->
                    Triple(rawEvents, tasks, enabled)
                }
                    .debounce(DEBOUNCE_MS)
                    .collect { (rawEvents, tasks, enabled) ->
                        if (enabled) {
                            publish(rawEvents, tasks, force = false)
                        }
                    }
            }
            started = true
        }
    }

    suspend fun setEnabled(context: Context, enabled: Boolean) {
        updateState { it.copy(enabled = enabled, lastError = if (enabled) it.lastError else null) }
        onSchedulePeriodic?.invoke(enabled)
        if (enabled) {
            ensureStarted(context)
            syncNow(context, force = true)
        }
    }

    suspend fun syncNow(context: Context, force: Boolean = true): EventsPushResult {
        val app = context.applicationContext
        val settings = SettingsManager(app)
        val rawEvents = if (app.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED) {
            val ids = settings.calendarSettingsFlow.first().enabledIds
            runCatching { CalendarManager(app).getRawEvents(ids) }.getOrElse { SharedCalendarFeed.rawEventsFlow.value }
        } else {
            emptyList()
        }
        val tasks = settings.plannedTasksFlow.first()
        return publish(rawEvents, tasks, force = force)
    }

    suspend fun publish(
        rawEvents: List<CalendarRawEvent>,
        tasks: List<PlannedTask>,
        force: Boolean = false
    ): EventsPushResult = mutex.withLock {
        val state = stateFlow.first()
        if (!state.enabled && !force) {
            return@withLock EventsPushResult.NotConfigured
        }
        val baseUrl = relayUrlProvider().trim()
        val token = syncTokenProvider().trim()
        if (baseUrl.isBlank() || token.isBlank()) {
            updateState { it.copy(lastError = "Relay URL or sync token not configured") }
            return@withLock EventsPushResult.NotConfigured
        }

        val timedEvents = rawEvents
            .filter { !it.allDay && it.end >= it.begin }
            .sortedWith(compareBy({ it.begin }, { it.end }, { it.title }))
            .map { SyncedCalendarEvent.fromRawEvent(it) }
        val validTasks = tasks.filter { it.isValid }
        val snapshot = SyncedEventsSnapshot(
            publishedAtMillis = nowProvider(),
            sourceDevice = sourceDeviceProvider(),
            timeZoneId = zoneIdProvider(),
            calendarEvents = timedEvents,
            plannedTasks = validTasks
        )
        val contentHash = snapshot.computeContentHash()
        if (!force && state.lastHash == contentHash && state.lastError == null) {
            return@withLock EventsPushResult.Synced(contentHash, state.lastSyncedAtMillis, changed = false)
        }

        return@withLock when (val result = client.pushSnapshot(baseUrl, token, snapshot)) {
            is EventsPushResult.Synced -> {
                updateState {
                    it.copy(
                        lastHash = contentHash,
                        lastSyncedAtMillis = result.updatedAtMillis,
                        eventCount = timedEvents.size,
                        taskCount = validTasks.size,
                        lastError = null
                    )
                }
                result
            }
            EventsPushResult.Unauthorized -> {
                updateState { it.copy(lastError = "Sync token rejected (401)") }
                result
            }
            EventsPushResult.NotConfigured -> {
                updateState { it.copy(lastError = "Relay sync secret not configured on server") }
                result
            }
            is EventsPushResult.Error -> {
                runCatching { Log.w(TAG, "Events sync push failed (${result.code}): ${result.message}") }
                updateState { it.copy(lastError = "Offline or relay error (${result.code})") }
                onScheduleRetry?.invoke()
                result
            }
        }
    }

    companion object {
        private const val TAG = "EventsSyncPublisher"
        private const val DEBOUNCE_MS = 2_000L
        private const val RETRY_WORK_NAME = "events_sync_retry"
        private const val PERIODIC_WORK_NAME = "events_sync_periodic"

        @Volatile
        private var instance: EventsSyncPublisher? = null

        fun get(context: Context): EventsSyncPublisher = instance ?: synchronized(this) {
            val app = context.applicationContext
            instance ?: EventsSyncPublisher(
                dataStore = app.eventsSyncDataStore,
                onScheduleRetry = { enqueueRetry(app) },
                onSchedulePeriodic = { enabled -> configurePeriodic(app, enabled) }
            ).also { instance = it }
        }

        private fun enqueueRetry(context: Context) {
            val request = OneTimeWorkRequestBuilder<EventsSyncWorker>()
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                RETRY_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }

        private fun configurePeriodic(context: Context, enabled: Boolean) {
            val wm = WorkManager.getInstance(context)
            if (!enabled) {
                wm.cancelUniqueWork(PERIODIC_WORK_NAME)
                wm.cancelUniqueWork(RETRY_WORK_NAME)
                return
            }
            val request = PeriodicWorkRequestBuilder<EventsSyncWorker>(30, TimeUnit.MINUTES)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .build()
            wm.enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}

class EventsSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val publisher = EventsSyncPublisher.get(applicationContext)
        val state = publisher.stateFlow.first()
        if (!state.enabled) return Result.success()
        return when (publisher.syncNow(applicationContext, force = false)) {
            is EventsPushResult.Synced -> Result.success()
            EventsPushResult.Unauthorized, EventsPushResult.NotConfigured -> Result.failure()
            is EventsPushResult.Error -> Result.retry()
        }
    }
}
