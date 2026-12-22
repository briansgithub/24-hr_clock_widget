package com.example.a24_hr_clock.logic

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.ZoneId

/** One calendar observer for the process, shared by every wallpaper engine and the PC sync publisher. */
object SharedCalendarFeed {
    private const val TAG = "SharedCalendarFeed"
    private const val WINDOW_TICK_MS = 60_000L
    private const val FULL_QUERY_INTERVAL_MS = 15 * 60_000L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val rawEvents = MutableStateFlow<List<CalendarRawEvent>>(emptyList())
    private val events = MutableStateFlow<List<CalendarEvent>>(emptyList())

    val rawEventsFlow: StateFlow<List<CalendarRawEvent>> = rawEvents
    val eventsFlow: StateFlow<List<CalendarEvent>> = events

    @Volatile
    private var started = false
    @Volatile
    private var lastFullQueryAt = 0L

    fun ensureStarted(context: Context) {
        if (started) return
        synchronized(this) {
            if (started) return
            val app = context.applicationContext
            val manager = CalendarManager(app)
            val settings = SettingsManager(app)
            val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    scope.launch { refresh(app, manager, settings) }
                }
            }
            try {
                app.contentResolver.registerContentObserver(
                    CalendarContract.Events.CONTENT_URI,
                    true,
                    observer
                )
            } catch (e: Exception) {
                Log.e(TAG, "Failed to register calendar observer", e)
            }
            scope.launch {
                settings.calendarSettingsFlow.collect {
                    refresh(app, manager, settings)
                }
            }
            // Event arcs are placed relative to "now", so recompute them as time passes, not only
            // when calendar data changes. Re-query ContentResolver periodically to pull newly entering days.
            scope.launch {
                while (true) {
                    delay(WINDOW_TICK_MS - System.currentTimeMillis() % WINDOW_TICK_MS)
                    if (System.currentTimeMillis() - lastFullQueryAt >= FULL_QUERY_INTERVAL_MS) {
                        refresh(app, manager, settings)
                    } else {
                        recomputeWindow()
                    }
                }
            }
            started = true
        }
    }

    fun triggerRefresh(context: Context) {
        val app = context.applicationContext
        ensureStarted(app)
        scope.launch {
            refresh(app, CalendarManager(app), SettingsManager(app))
        }
    }

    private fun recomputeWindow() {
        events.value = CalendarWindow.build(rawEvents.value, System.currentTimeMillis(), ZoneId.systemDefault())
    }

    private suspend fun refresh(app: Context, manager: CalendarManager, settings: SettingsManager) {
        if (app.checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
            rawEvents.value = emptyList()
            events.value = emptyList()
            return
        }
        val ids = settings.calendarSettingsFlow.first().enabledIds
        try {
            val fetched = manager.getRawEvents(ids)
            lastFullQueryAt = System.currentTimeMillis()
            rawEvents.value = fetched
            events.value = CalendarWindow.build(fetched, lastFullQueryAt, ZoneId.systemDefault())
        } catch (e: Exception) {
            Log.e(TAG, "Calendar refresh failed", e)
        }
    }
}
