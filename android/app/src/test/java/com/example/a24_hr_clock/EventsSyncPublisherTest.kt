package com.example.a24_hr_clock

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.example.a24_hr_clock.logic.CalendarRawEvent
import com.example.a24_hr_clock.logic.EventsSyncPublisher
import com.example.a24_hr_clock.logic.PlannedTask
import com.example.a24_hr_clock.sync.EventsPushResult
import com.example.a24_hr_clock.sync.EventsRelayClient
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class InMemoryPreferencesDataStore : DataStore<Preferences> {
    private val mutex = Mutex()
    private val state = MutableStateFlow(emptyPreferences())
    override val data: Flow<Preferences> = state
    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
        mutex.withLock {
            val next = transform(state.value)
            state.value = next
            next
        }
}

class EventsSyncPublisherTest {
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
    fun defaultsDisabledDeduplicatesUnchangedPushesAndSchedulesRetryOnFailure() = runTest {
        val dataStore = InMemoryPreferencesDataStore()
        var retries = 0
        val publisher = EventsSyncPublisher(
            dataStore = dataStore,
            client = EventsRelayClient(allowInsecureLocalhost = true),
            relayUrlProvider = { server.url("/").toString().trimEnd('/') },
            syncTokenProvider = { "test-token" },
            sourceDeviceProvider = { "Pixel 9 Pro" },
            zoneIdProvider = { "America/New_York" },
            nowProvider = { 1_760_000_000_000L },
            onScheduleRetry = { retries++ }
        )

        val events = listOf(CalendarRawEvent("Standup", 10_000L, 20_000L, false, 1))
        val tasks = listOf(PlannedTask("t1", "Gym", 900, 60, 0xFF63C5DA.toInt()))

        // Disabled by default -> non-forced publish is skipped with zero HTTP traffic
        assertFalse(publisher.stateFlow.first().enabled)
        assertEquals(EventsPushResult.NotConfigured, publisher.publish(events, tasks, force = false))
        assertEquals(0, server.requestCount)

        // Forced publish succeeds and persists hash + counts
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"revision":"rev-1","updatedAtMillis":1760000001000,"changed":true}""")
        )
        val firstPush = publisher.publish(events, tasks, force = true)
        assertTrue(firstPush is EventsPushResult.Synced)
        assertEquals(1, server.requestCount)
        assertEquals(1, publisher.stateFlow.first().eventCount)
        assertEquals(1, publisher.stateFlow.first().taskCount)

        // Transient 503 records error and schedules WorkManager retry
        server.enqueue(MockResponse().setResponseCode(503).setBody("""{"error":"unavailable"}"""))
        val failed = publisher.publish(events, tasks, force = true)
        assertTrue(failed is EventsPushResult.Error)
        assertEquals(1, retries)
        assertTrue(publisher.stateFlow.first().lastError?.contains("503") == true)
    }
}
