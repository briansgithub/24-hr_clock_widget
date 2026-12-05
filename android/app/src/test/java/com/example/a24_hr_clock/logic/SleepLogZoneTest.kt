package com.example.a24_hr_clock.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import java.time.ZoneId

class SleepLogZoneTest {
    // Recorded in New York (-05:00): 23:00-07:00 local.
    private val eastern = SleepLogEntry(
        "2026-12-04", 450, true, 480, "2026-12-03T23:00:00.000", "2026-12-04T07:00:00.000", 28_800_000,
        provider = "google_health", startInstant = "2026-12-04T04:00:00Z", endInstant = "2026-12-04T12:00:00Z",
        startUtcOffset = "-18000s", endUtcOffset = "-18000s"
    )

    @Test
    fun movesTimesToCurrentZone() {
        val shown = SleepLogZone.toZone(eastern, ZoneId.of("America/Phoenix"))
        assertEquals("2026-12-03T21:00:00.000", shown.startTime)
        assertEquals("2026-12-04T05:00:00.000", shown.endTime)
        assertEquals("2026-12-04", shown.dateOfSleep)
    }

    @Test
    fun sameZoneKeepsTimes() {
        assertEquals(eastern, SleepLogZone.toZone(eastern, ZoneId.of("America/New_York")))
    }

    @Test
    fun logsWithoutInstantsAreUnchanged() {
        val fitbit = eastern.copy(provider = "fitbit", startInstant = null, endInstant = null)
        assertSame(fitbit, SleepLogZone.toZone(fitbit, ZoneId.of("America/Phoenix")))
    }
}
