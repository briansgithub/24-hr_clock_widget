package com.example.a24_hr_clock.desktop

import com.example.a24_hr_clock.logic.CalendarEvent
import com.example.a24_hr_clock.logic.ClockDial
import com.example.a24_hr_clock.logic.PlannedTask
import com.example.a24_hr_clock.render.ClockVisualStyle
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

sealed interface DialHoverTarget {
    val label: String
    val timeRange: String

    data class EventTarget(val event: CalendarEvent, override val timeRange: String) : DialHoverTarget {
        override val label: String get() = event.title
    }

    data class TaskTarget(val task: PlannedTask, override val timeRange: String) : DialHoverTarget {
        override val label: String get() = task.name
    }
}

object DesktopHitTesting {
    private val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mma", Locale.US)

    fun hitTest(
        x: Float,
        y: Float,
        dial: ClockDial,
        events: List<CalendarEvent>,
        tasks: List<PlannedTask>,
        showCalendar: Boolean,
        showTasks: Boolean,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): DialHoverTarget? {
        val dist = hypot(x - dial.centerX, y - dial.centerY)
        if (dist > dial.radius) return null
        val minute = dial.minuteAt(x, y) ?: return null
        val hour = minute / 60.0

        // 1. Check calendar arc band first (drawn over tasks near the outer ring)
        if (showCalendar && events.isNotEmpty()) {
            val rArc = dial.radius * (1f - ClockVisualStyle.EVENT_RADIUS_MARGIN_RATIO)
            val stroke = max(ClockVisualStyle.EVENT_MIN_STROKE_PX, dial.radius * ClockVisualStyle.EVENT_STROKE_RATIO)
            if (abs(dist - rArc) <= stroke * 0.8f) {
                val hitEvent = events.lastOrNull { ev ->
                    !ev.isAllDay && hourInArc(hour, ev.startHour, ev.endHour)
                }
                if (hitEvent != null) {
                    return DialHoverTarget.EventTarget(hitEvent, formatEventRange(hitEvent, zoneId))
                }
            }
        }

        // 2. Check planned task wedges anywhere inside the dial
        if (showTasks && tasks.isNotEmpty()) {
            val hitTask = dial.taskAt(x, y, tasks)
            if (hitTask != null) {
                return DialHoverTarget.TaskTarget(hitTask, formatTaskRange(hitTask))
            }
        }

        return null
    }

    fun hourInArc(hour: Double, startHour: Double, endHour: Double): Boolean {
        val duration = if (endHour >= startHour) endHour - startHour else (endHour + 24.0) - startHour
        if (duration < 0.05) return false
        val delta = (hour - startHour + 24.0) % 24.0
        return delta <= duration
    }

    fun formatEventRange(event: CalendarEvent, zoneId: ZoneId): String {
        if (event.beginMillis > 0L && event.endMillis > 0L) {
            val start = Instant.ofEpochMilli(event.beginMillis).atZone(zoneId).format(timeFormatter).lowercase(Locale.US)
            val end = Instant.ofEpochMilli(event.endMillis).atZone(zoneId).format(timeFormatter).lowercase(Locale.US)
            return "$start – $end"
        }
        return "${formatClockHour(event.startHour)} – ${formatClockHour(event.endHour)}"
    }

    fun formatTaskRange(task: PlannedTask): String {
        val start = PlannedTask.formatStartTime(task.startMinute)
        val endMin = (task.startMinute + task.durationMinutes) % 1440
        val end = PlannedTask.formatStartTime(endMin)
        val hours = task.durationMinutes / 60
        val mins = task.durationMinutes % 60
        val dur = if (hours > 0 && mins > 0) "${hours}h ${mins}m" else if (hours > 0) "${hours}h" else "${mins}m"
        return "$start – $end ($dur)"
    }

    fun formatClockHour(hour: Double): String {
        val totalMinutes = ((hour % 24.0 + 24.0) % 24.0 * 60.0).toInt()
        val h24 = (totalMinutes / 60) % 24
        val m = totalMinutes % 60
        val ampm = if (h24 < 12) "am" else "pm"
        val h12 = when (h24 % 12) {
            0 -> 12
            else -> h24 % 12
        }
        return "%d:%02d%s".format(Locale.US, h12, m, ampm)
    }
}
