package com.example.a24_hr_clock.sync

import com.example.a24_hr_clock.logic.CalendarWindow
import com.example.a24_hr_clock.logic.PlannedTask
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class EventsRelayClientTest {
    private lateinit var server: MockWebServer
    private lateinit var client: EventsRelayClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = EventsRelayClient(allowInsecureLocalhost = true)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun contentHashIgnoresVolatileMetadata() {
        val base = SyncedEventsSnapshot(
            publishedAtMillis = 1000L,
            sourceDevice = "Pixel 9 Pro",
            timeZoneId = "America/New_York",
            calendarEvents = listOf(
                SyncedCalendarEvent("Standup", 10_000L, 20_000L, false, 0xFF2EC4B6.toInt())
            ),
            plannedTasks = listOf(
                PlannedTask("t1", "Focus", 540, 90, 0xFF63C5DA.toInt())
            )
        )
        val sameContent = base.copy(publishedAtMillis = 999_999L, sourceDevice = "Pixel 9 Pro (2)")
        val changedContent = base.copy(plannedTasks = listOf(PlannedTask("t1", "Focus", 600, 90, 0xFF63C5DA.toInt())))

        assertEquals(base.computeContentHash(), sameContent.computeContentHash())
        assertNotEquals(base.computeContentHash(), changedContent.computeContentHash())
    }

    @Test
    fun pushAndConditionalFetchRoundTrip() = runTest {
        val snapshot = SyncedEventsSnapshot(
            publishedAtMillis = 1_760_000_000_000L,
            sourceDevice = "Pixel 9 Pro",
            timeZoneId = "America/New_York",
            calendarEvents = listOf(
                SyncedCalendarEvent("Meeting", 1_760_000_000_000L, 1_760_003_600_000L, false, 0xFFFF6B6B.toInt())
            ),
            plannedTasks = listOf(
                PlannedTask("task-1", "Workout", 1020, 60, 0xFF63C5DA.toInt())
            )
        )
        val baseUrl = server.url("/").toString().trimEnd('/')

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .addHeader("ETag", "\"rev-abc\"")
                .setBody("""{"revision":"rev-abc","updatedAtMillis":1760000001000,"changed":true}""")
        )
        val push = client.pushSnapshot(baseUrl, "secret-token", snapshot)
        assertTrue(push is EventsPushResult.Synced)
        push as EventsPushResult.Synced
        assertEquals("rev-abc", push.revision)
        assertTrue(push.changed)
        val pushReq = server.takeRequest()
        assertEquals("PUT", pushReq.method)
        assertEquals("/v1/events/snapshot", pushReq.path)
        assertEquals("Bearer secret-token", pushReq.getHeader("Authorization"))

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .addHeader("ETag", "\"rev-abc\"")
                .setBody(
                    """{
                    "schemaVersion": 1,
                    "revision": "rev-abc",
                    "publishedAtMillis": 1760000000000,
                    "updatedAtMillis": 1760000001000,
                    "sourceDevice": "Pixel 9 Pro",
                    "timeZoneId": "America/New_York",
                    "calendarEvents": [{"title":"Meeting","beginMillis":1760000000000,"endMillis":1760003600000,"allDay":false,"color":-38293}],
                    "plannedTasks": [{"id":"task-1","name":"Workout","startMinute":1020,"durationMinutes":60,"color":-10238502}]
                }"""
                )
        )
        val fetched = client.fetchSnapshot(baseUrl, "secret-token")
        assertTrue(fetched is EventsFetchResult.Updated)
        fetched as EventsFetchResult.Updated
        assertEquals("rev-abc", fetched.etag)
        assertEquals("Pixel 9 Pro", fetched.snapshot.sourceDevice)
        assertEquals(1, fetched.snapshot.calendarEvents.size)
        assertEquals(1, fetched.snapshot.plannedTasks.size)

        // Verify CalendarWindow consumes synced raw events identically
        val zone = ZoneId.of("America/New_York")
        val windowed = CalendarWindow.build(
            fetched.snapshot.toRawCalendarEvents(),
            Instant.ofEpochMilli(1_760_000_000_000L - 60_000L).toEpochMilli(),
            zone
        )
        assertEquals(1, windowed.size)
        assertEquals("Meeting", windowed.first().title)

        // Conditional GET returns 304 Not Modified
        server.enqueue(MockResponse().setResponseCode(304).addHeader("ETag", "\"rev-abc\""))
        val notMod = client.fetchSnapshot(baseUrl, "secret-token", ifNoneMatch = "rev-abc")
        assertEquals(EventsFetchResult.NotModified("rev-abc"), notMod)
        val getReq = server.takeRequest()
        assertEquals("GET", getReq.method)
        val condReq = server.takeRequest()
        assertEquals("GET", condReq.method)
        assertEquals("\"rev-abc\"", condReq.getHeader("If-None-Match"))
    }

    @Test
    fun handlesUnauthorizedAndEmptyResponses() = runTest {
        val baseUrl = server.url("/").toString().trimEnd('/')
        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"error":"authentication"}"""))
        assertEquals(EventsFetchResult.Unauthorized, client.fetchSnapshot(baseUrl, "bad-token"))

        server.enqueue(MockResponse().setResponseCode(404).setBody("""{"error":"no_snapshot"}"""))
        assertEquals(EventsFetchResult.Empty, client.fetchSnapshot(baseUrl, "good-token"))
    }
}
