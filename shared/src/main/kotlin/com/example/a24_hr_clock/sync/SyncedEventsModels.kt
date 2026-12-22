package com.example.a24_hr_clock.sync

import com.example.a24_hr_clock.logic.CalendarRawEvent
import com.example.a24_hr_clock.logic.PlannedTask
import com.example.a24_hr_clock.logic.SleepLogEntry
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.MessageDigest

@Serializable
data class SyncedCalendarEvent(
    val title: String,
    val beginMillis: Long,
    val endMillis: Long,
    val allDay: Boolean = false,
    val color: Int = 0
) {
    fun toRawEvent(): CalendarRawEvent = CalendarRawEvent(
        title = title,
        begin = beginMillis,
        end = endMillis,
        allDay = allDay,
        color = color
    )

    companion object {
        fun fromRawEvent(raw: CalendarRawEvent): SyncedCalendarEvent = SyncedCalendarEvent(
            title = raw.title,
            beginMillis = raw.begin,
            endMillis = raw.end,
            allDay = raw.allDay,
            color = raw.color
        )
    }
}

@Serializable
private data class CanonicalSnapshotContent(
    val schemaVersion: Int,
    val timeZoneId: String,
    val calendarEvents: List<SyncedCalendarEvent>,
    val plannedTasks: List<PlannedTask>,
    val sleepLogs: List<SleepLogEntry> = emptyList(),
    val bathyphaseHour: Double? = null
)

@Serializable
data class SyncedEventsSnapshot(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val revision: String = "",
    val publishedAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L,
    val sourceDevice: String = "",
    val timeZoneId: String = "UTC",
    val calendarEvents: List<SyncedCalendarEvent> = emptyList(),
    val plannedTasks: List<PlannedTask> = emptyList(),
    val sleepLogs: List<SleepLogEntry> = emptyList(),
    val bathyphaseHour: Double? = null
) {
    /**
     * Deterministic SHA-256 hex digest over the synced schedule + sleep content, matching the
     * Cloudflare Worker's revision computation (ignoring volatile timestamps/device name).
     */
    fun computeContentHash(): String {
        val canonical = canonicalJson.encodeToString(
            CanonicalSnapshotContent(
                schemaVersion = schemaVersion,
                timeZoneId = timeZoneId,
                calendarEvents = calendarEvents,
                plannedTasks = plannedTasks.filter { it.isValid },
                sleepLogs = sleepLogs,
                bathyphaseHour = bathyphaseHour
            )
        )
        val digest = MessageDigest.getInstance("SHA-256").digest(canonical.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun toRawCalendarEvents(): List<CalendarRawEvent> = calendarEvents.map { it.toRawEvent() }

    companion object {
        const val CURRENT_SCHEMA_VERSION = 1

        private val canonicalJson = Json {
            encodeDefaults = true
            explicitNulls = false
        }
    }
}

@Serializable
data class SyncPushResponse(
    val revision: String,
    val updatedAtMillis: Long,
    val changed: Boolean
)
