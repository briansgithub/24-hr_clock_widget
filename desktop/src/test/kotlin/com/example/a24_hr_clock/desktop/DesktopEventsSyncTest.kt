package com.example.a24_hr_clock.desktop

import com.example.a24_hr_clock.logic.CalendarEvent
import com.example.a24_hr_clock.logic.ClockDial
import com.example.a24_hr_clock.logic.PlannedTask
import com.example.a24_hr_clock.sync.EventsFetchResult
import com.example.a24_hr_clock.sync.EventsRelayClient
import com.example.a24_hr_clock.sync.SyncedCalendarEvent
import com.example.a24_hr_clock.sync.SyncedEventsSnapshot
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.ZoneId
import kotlin.math.cos
import kotlin.math.sin

class DesktopEventsSyncTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun configStoreRoundTripsPreferencesSyncConfigAndCache() {
        val store = DesktopConfigStore(tempFolder.root.toPath())
        val prefs = DesktopPreferences(windowX = 123, windowY = 456, windowSize = 360, alwaysOnTop = false)
        store.savePreferences(prefs)
        assertEquals(prefs, store.loadPreferences())

        val syncCfg = DesktopSyncConfig("https://example.workers.dev", "tok-123", 45)
        store.saveSyncConfig(syncCfg)
        assertEquals(syncCfg, store.loadSyncConfig())

        val envelope = CachedEventsEnvelope(
            etag = "rev-1",
            fetchedAtMillis = 5000L,
            snapshot = SyncedEventsSnapshot(
                revision = "rev-1",
                sourceDevice = "Pixel 9 Pro",
                timeZoneId = "America/New_York",
                calendarEvents = listOf(SyncedCalendarEvent("Standup", 10_000L, 20_000L)),
                plannedTasks = listOf(PlannedTask("t1", "Focus", 600, 90, 0xFF63C5DA.toInt()))
            )
        )
        store.saveCachedEvents(envelope)
        assertEquals(envelope, store.loadCachedEvents())
    }

    @Test
    fun syncManagerLoadsCachePollsUpdatesAndHandles304() = runTest {
        val store = DesktopConfigStore(tempFolder.root.toPath())
        val baseUrl = server.url("/").toString().trimEnd('/')
        store.saveSyncConfig(DesktopSyncConfig(relayUrl = baseUrl, syncToken = "tok-xyz", pollIntervalSeconds = 30))

        var fakeNow = 1_760_000_000_000L
        val manager = DesktopEventsSyncManager(
            store = store,
            scope = backgroundScope,
            client = EventsRelayClient(allowInsecureLocalhost = true),
            nowProvider = { fakeNow },
            zoneIdProvider = { ZoneId.of("America/New_York") }
        )

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .addHeader("ETag", "\"rev-1\"")
                .setBody(
                    """{
                    "schemaVersion": 1,
                    "revision": "rev-1",
                    "publishedAtMillis": 1760000000000,
                    "updatedAtMillis": 1760000000500,
                    "sourceDevice": "Pixel 9 Pro",
                    "timeZoneId": "America/New_York",
                    "calendarEvents": [{"title":"Sync Demo","beginMillis":1760000000000,"endMillis":1760003600000,"allDay":false,"color":0}],
                    "plannedTasks": [{"id":"p1","name":"Run","startMinute":960,"durationMinutes":45,"color":-10238502}]
                }"""
                )
        )

        val first = manager.pollOnce()
        assertTrue(first is EventsFetchResult.Updated)
        assertEquals(SyncConnectionStatus.CONNECTED, manager.state.value.status)
        assertEquals(1, manager.state.value.windowedEvents.size)
        assertEquals("Sync Demo", manager.state.value.windowedEvents.first().title)
        assertEquals(1, manager.state.value.plannedTasks.size)
        assertNotNull(store.loadCachedEvents())

        // Second poll sends If-None-Match and receives 304
        server.enqueue(MockResponse().setResponseCode(304).addHeader("ETag", "\"rev-1\""))
        val second = manager.pollOnce()
        assertEquals(EventsFetchResult.NotModified("rev-1"), second)

        // Advance time past the event end -> recomputeWindow removes ended event offline!
        fakeNow = 1_760_003_600_000L + 60_000L
        manager.recomputeWindow()
        assertEquals(0, manager.state.value.windowedEvents.size)
        assertEquals(1, manager.state.value.plannedTasks.size)
    }

    @Test
    fun hitTestingDetectsCalendarArcsAndTaskWedges() {
        val dial = ClockDial(centerX = 150f, centerY = 150f, radius = 120f)
        // Event at 12:00..14:00 (top of dial, angle -90°..-60°)
        val event = CalendarEvent("Lunch", startHour = 12.0, endHour = 14.0, isAllDay = false, color = 0)
        // Task at 18:00..20:00 (right side of dial, angle 0°..30°)
        val task = PlannedTask("t1", "Workout", startMinute = 18 * 60, durationMinutes = 120, color = 0xFF63C5DA.toInt())

        // Point on calendar arc band at 13:00 (-75°)
        val rArc = dial.radius * (1f - 0.145f)
        val radEvent = Math.toRadians(-75.0)
        val evHit = DesktopHitTesting.hitTest(
            x = dial.centerX + (rArc * cos(radEvent)).toFloat(),
            y = dial.centerY + (rArc * sin(radEvent)).toFloat(),
            dial = dial,
            events = listOf(event),
            tasks = listOf(task),
            showCalendar = true,
            showTasks = true
        )
        assertTrue(evHit is DialHoverTarget.EventTarget)
        assertEquals("Lunch", evHit?.label)

        // Point inside task wedge at 19:00 (+15°, r = 60)
        val radTask = Math.toRadians(15.0)
        val taskHit = DesktopHitTesting.hitTest(
            x = dial.centerX + (60f * cos(radTask)).toFloat(),
            y = dial.centerY + (60f * sin(radTask)).toFloat(),
            dial = dial,
            events = listOf(event),
            tasks = listOf(task),
            showCalendar = true,
            showTasks = true
        )
        assertTrue(taskHit is DialHoverTarget.TaskTarget)
        assertEquals("Workout", taskHit?.label)
    }
}
