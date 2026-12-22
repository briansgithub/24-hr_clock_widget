package com.example.a24_hr_clock.logic

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

data class CalendarInfo(
    val id: Long,
    val name: String,
    val account: String,
    val isPrimary: Boolean,
    val color: Int,
    val isVisible: Boolean
)

data class CalendarEvent(
    val title: String,
    val startHour: Double,
    val endHour: Double,
    val isAllDay: Boolean,
    val color: Int,
    val isCurrent: Boolean = false,
    val beginMillis: Long = 0L,
    val endMillis: Long = 0L
)

data class CalendarRawEvent(
    val title: String,
    val begin: Long,
    val end: Long,
    val allDay: Boolean,
    val color: Int
)

/** Which events to draw on the 24-hour dial at a given moment. Pure, so it can be tested. */
object CalendarWindow {
    private const val DAY = 24 * 60 * 60 * 1000L

    fun build(rawEvents: List<CalendarRawEvent>, nowMilli: Long, zoneId: ZoneId): List<CalendarEvent> {
        val timed = rawEvents.filter { !it.allDay }
        // An event running now pushes the window out so the next day's events still fit after it.
        val currentEventEnd = timed.filter { it.begin <= nowMilli && it.end > nowMilli }.maxOfOrNull { it.end } ?: nowMilli
        val windowEnd = currentEventEnd + DAY
        val truncationLimit = nowMilli + DAY
        val events = mutableListOf<CalendarEvent>()
        for (raw in timed) {
            val isCurrent = raw.begin <= nowMilli && raw.end > nowMilli
            if (!isCurrent && !(raw.begin >= nowMilli && raw.begin < windowEnd)) continue
            // A current event is drawn from the clock hand to its end.
            val displayStart = if (isCurrent) nowMilli else raw.begin
            // A future event that runs past now+24h is drawn from its start up to the clock hand.
            val displayEnd = if (!isCurrent && raw.begin < truncationLimit && raw.end > truncationLimit) nowMilli else raw.end
            events.add(
                CalendarEvent(
                    title = raw.title,
                    startHour = hourOf(displayStart, zoneId),
                    endHour = hourOf(displayEnd, zoneId),
                    isAllDay = false,
                    color = raw.color,
                    isCurrent = isCurrent,
                    beginMillis = raw.begin,
                    endMillis = raw.end
                )
            )
        }
        // Current events last, so they are drawn on top.
        return events.sortedWith(compareBy({ it.isCurrent }, { it.startHour }))
    }

    private fun hourOf(milli: Long, zoneId: ZoneId): Double {
        val t = LocalDateTime.ofInstant(Instant.ofEpochMilli(milli), zoneId)
        return t.hour + t.minute / 60.0 + t.second / 3600.0
    }
}

object CalendarSelection {
    /**
     * Calendar row IDs are local to one device. After a backup restore onto a new phone, or after
     * an account is removed and added again, the saved IDs can point at calendars that no longer
     * exist, or at a different calendar that is hidden and not synced here, which hides every
     * event. Keep the saved IDs that still exist. If none of them is a visible calendar, the
     * choice can never show anything, so fall back to the primary calendars, as on first run.
     * An empty choice stays empty.
     */
    fun reconcile(enabled: Set<Long>, calendars: List<CalendarInfo>): Set<Long> {
        if (enabled.isEmpty() || calendars.isEmpty()) return enabled
        val kept = calendars.filter { it.id in enabled }
        if (kept.any { it.isVisible }) return kept.map { it.id }.toSet()
        return calendars.filter { it.isPrimary }.map { it.id }.toSet().ifEmpty { kept.map { it.id }.toSet() }
    }
}
