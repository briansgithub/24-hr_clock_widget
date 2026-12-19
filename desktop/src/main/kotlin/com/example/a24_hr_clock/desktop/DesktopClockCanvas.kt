package com.example.a24_hr_clock.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.a24_hr_clock.logic.AwakePeriods
import com.example.a24_hr_clock.logic.CalendarEvent
import com.example.a24_hr_clock.logic.CelestialManager
import com.example.a24_hr_clock.logic.ClockDial
import com.example.a24_hr_clock.logic.ClockSettings
import com.example.a24_hr_clock.logic.EnergyCalculator
import com.example.a24_hr_clock.logic.ModelSettings
import com.example.a24_hr_clock.logic.PlannedTask
import com.example.a24_hr_clock.logic.SleepLogEntry
import com.example.a24_hr_clock.render.ClockVisualStyle
import java.time.LocalDateTime
import java.time.ZonedDateTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

data class DesktopClockRenderModel(
    val now: ZonedDateTime,
    val sunriseHour: Double,
    val sunsetHour: Double,
    val sunMoon: CelestialManager.SunMoonPosition,
    val solarIrradiance: Int,
    val calendarEvents: List<CalendarEvent>,
    val plannedTasks: List<PlannedTask>,
    val sleepLogs: List<SleepLogEntry>,
    val bathyphaseHour: Double?,
    val sleepDebt: Double,
    val clockSettings: ClockSettings,
    val modelSettings: ModelSettings
)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun DesktopClockCanvas(
    model: DesktopClockRenderModel,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    var hoverPoint by remember { mutableStateOf<Offset?>(null) }
    var hoverTarget by remember { mutableStateOf<DialHoverTarget?>(null) }
    var phantomHour by remember { mutableStateOf<Double?>(null) }
    var lastDial by remember { mutableStateOf<ClockDial?>(null) }

    val activeSleep = remember(model.sleepLogs) {
        DesktopHealthManager.activeSleepLogsForToday(model.sleepLogs)
    }
    val sleepContext = remember(activeSleep, model.modelSettings.includeNaps) {
        if (activeSleep.isEmpty()) null
        else EnergyCalculator.buildSleepModelContext(activeSleep, model.modelSettings.includeNaps)
    }
    val mainSleep = remember(activeSleep) {
        activeSleep.firstOrNull { it.isMainSleep } ?: activeSleep.firstOrNull()
    }
    val wakeHour = remember(mainSleep, model.modelSettings.manualWakeTime) {
        mainSleep?.let { parseHour(it.endTime) } ?: parseManualHour(model.modelSettings.manualWakeTime)
    }
    val sleepDurationHours = remember(activeSleep, mainSleep, model.modelSettings.includeNaps) {
        if (activeSleep.isEmpty()) 7.5
        else if (model.modelSettings.includeNaps) activeSleep.sumOf { it.minutesAsleep } / 60.0
        else (mainSleep?.minutesAsleep ?: 450) / 60.0
    }
    val sleepEfficiency = remember(mainSleep) {
        if (mainSleep != null && mainSleep.timeInBed > 0) {
            (mainSleep.minutesAsleep.toDouble() / mainSleep.timeInBed).coerceIn(0.5, 1.0)
        } else 0.92
    }

    fun energyAtHour(hour: Double): Double {
        val prediction = EnergyCalculator.predictEnergyFromSettings(
            hClock = hour,
            wakeHour = wakeHour,
            sleepDebtHours = model.sleepDebt,
            sleepDuration = sleepDurationHours,
            bathyphaseHour = model.bathyphaseHour,
            settings = model.modelSettings,
            useBathyphase = model.modelSettings.useBathyphase,
            sleepContext = sleepContext,
            clamp = false,
            sleepEfficiency = sleepEfficiency
        )
        return prediction.value ?: EnergyCalculator.getEnergyLevelFromSettings(
            hClock = hour,
            wakeHour = wakeHour,
            sleepDebtHours = model.sleepDebt,
            sleepDuration = sleepDurationHours,
            bathyphaseHour = model.bathyphaseHour,
            settings = model.modelSettings,
            useBathyphase = model.modelSettings.useBathyphase,
            clamp = false,
            sleepEfficiency = sleepEfficiency
        )
    }

    Box(
        modifier = modifier
            .onPointerEvent(PointerEventType.Move) { event ->
                val pos = event.changes.firstOrNull()?.position
                hoverPoint = pos
                val dial = lastDial
                if (pos != null && dial != null) {
                    if (phantomHour != null) {
                        phantomHour = dial.minuteAt(pos.x, pos.y)?.div(60.0)
                    } else {
                        hoverTarget = DesktopHitTesting.hitTest(
                            x = pos.x,
                            y = pos.y,
                            dial = dial,
                            events = model.calendarEvents,
                            tasks = model.plannedTasks,
                            showCalendar = model.clockSettings.showCalendar,
                            showTasks = model.clockSettings.showTasks,
                            zoneId = model.now.zone
                        )
                    }
                }
            }
            .onPointerEvent(PointerEventType.Exit) {
                hoverPoint = null
                hoverTarget = null
            }
            .onPointerEvent(PointerEventType.Press) { event ->
                if (event.button == PointerButton.Secondary) {
                    val pos = event.changes.firstOrNull()?.position
                    val dial = lastDial
                    if (pos != null && dial != null) {
                        hoverTarget = null
                        phantomHour = dial.minuteAt(pos.x, pos.y)?.div(60.0)
                    }
                }
            }
            .onPointerEvent(PointerEventType.Release) { event ->
                if (event.button == PointerButton.Secondary || phantomHour != null) {
                    phantomHour = null
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val minDim = min(size.width, size.height)
            val padding = max(14f, minDim * 0.08f)
            val radius = (minDim / 2f - padding).coerceAtLeast(24f)
            val center = Offset(size.width / 2f, size.height / 2f)
            val dial = ClockDial(center.x, center.y, radius)
            lastDial = dial

            val currentHour = model.now.hour + model.now.minute / 60.0 + model.now.second / 3600.0
            val settings = model.clockSettings

            // 1. Porcelain daylight face
            drawCircle(
                brush = Brush.radialGradient(
                    0f to Color(ClockVisualStyle.DIAL_DAY_INNER),
                    0.72f to Color(ClockVisualStyle.DIAL_DAY_MID),
                    1f to Color(ClockVisualStyle.DIAL_DAY_OUTER),
                    center = Offset(center.x, center.y - radius * 0.14f),
                    radius = radius * 1.18f
                ),
                radius = radius,
                center = center
            )

            // 2. Night shading & twilight horizon
            drawNightShading(center, radius, model.sunriseHour, model.sunsetHour)

            // 2.5 Architectural guide rings
            drawCircle(
                color = Color(ClockVisualStyle.GUIDE_RING_OUTER),
                radius = radius * 0.85f,
                center = center,
                style = Stroke(width = max(1f, radius * 0.004f))
            )
            drawCircle(
                color = Color(ClockVisualStyle.GUIDE_RING_INNER),
                radius = radius * 0.50f,
                center = center,
                style = Stroke(width = max(1f, radius * 0.004f))
            )

            // 3. Sleep, grogginess, and wind-down wedges
            if (settings.showSleep && activeSleep.isNotEmpty()) {
                drawSleepWedges(center, radius, activeSleep, settings.showTotalBedtime)
            }
            if (settings.showGrogginess && mainSleep != null) {
                drawHourWedge(
                    center = center,
                    radius = radius,
                    startHour = wakeHour,
                    durationHours = model.modelSettings.tauInertia,
                    color = Color(ClockVisualStyle.GROGGINESS_FILL)
                )
            }
            if (settings.showWindDown && mainSleep != null) {
                val sleepStart = parseHour(mainSleep.startTime)
                if (sleepStart != null) {
                    drawHourWedge(
                        center = center,
                        radius = radius,
                        startHour = (sleepStart - 1.5 + 24.0) % 24.0,
                        durationHours = 1.5,
                        color = Color(ClockVisualStyle.WIND_DOWN_FILL)
                    )
                }
            }

            // 4. Synced Planned Task wedges (matching Android ClockRenderer.drawTaskWedges 1:1)
            if (settings.showTasks && model.plannedTasks.isNotEmpty()) {
                drawTaskWedges(dial, model.plannedTasks, (hoverTarget as? DialHoverTarget.TaskTarget)?.task)
            }

            // 5. Synced Calendar Event arcs (matching Android ClockRenderer.drawCalendarEvents 1:1)
            if (settings.showCalendar && model.calendarEvents.isNotEmpty()) {
                drawCalendarEvents(center, radius, model.calendarEvents, (hoverTarget as? DialHoverTarget.EventTarget)?.event)
            }

            // 6. Energy Curve
            if (settings.showEnergy) {
                drawEnergyCurve(center, radius, settings.normalizeEnergy, ::energyAtHour)
            }

            // 7. Dial bezel, ticks, and optional hour numbers
            drawDialBezelAndTicks(
                center = center,
                radius = radius,
                sunriseHour = model.sunriseHour,
                sunsetHour = model.sunsetHour,
                showNumbers = settings.showNumbers,
                textMeasurer = textMeasurer
            )

            // 8. Phase indicators (manual wake, bathyphase, acrophase)
            if (settings.showManualWake) {
                val manualH = parseManualHour(model.modelSettings.manualWakeTime)
                drawPhaseTriangle(center, radius, manualH, Color(ClockVisualStyle.MANUAL_WAKE_COLOR))
            }
            if (settings.showBathyphase && model.bathyphaseHour != null) {
                drawPhaseTriangle(center, radius, model.bathyphaseHour, Color(ClockVisualStyle.BATHYPHASE_COLOR))
            }
            if (settings.showAcrophase && settings.showEnergy) {
                val acroHour = findAcrophaseHour(::energyAtHour)
                drawPhaseTriangle(center, radius, acroHour, Color(ClockVisualStyle.ACROPHASE_COLOR))
            }

            // 9. Sun & Moon markers
            if (settings.showSunMoon) {
                drawSunAndMoon(center, radius, model.sunMoon)
            }

            // 10. Solar irradiance center circle
            drawSolarCircle(center, radius, model.solarIrradiance)

            // 11. Sleep debt readout
            if (settings.showSleepDebtText && model.sleepLogs.isNotEmpty()) {
                val debtStr = if (model.sleepDebt >= 0.05) "+%.1fh".format(model.sleepDebt) else "%.1fh".format(model.sleepDebt)
                val layout = textMeasurer.measure(
                    text = debtStr,
                    style = TextStyle(
                        color = Color(0xFFDCE4F2),
                        fontSize = (radius * 0.11f).coerceIn(9f, 15f).sp,
                        fontWeight = FontWeight.SemiBold
                    )
                )
                drawText(
                    textLayoutResult = layout,
                    topLeft = Offset(center.x - layout.size.width / 2f, center.y + radius * 0.24f)
                )
            }

            // 12. 24-hour clock hand
            val handAngleDeg = ClockVisualStyle.hourToCanvasDegrees(currentHour)
            drawClockHand(center, radius, handAngleDeg, alpha = 1f)

            // 12.5 Optional current energy % near hand tip
            if (settings.showEnergyPct && settings.showEnergy) {
                val pct = (energyAtHour(currentHour).coerceIn(0.0, 1.0) * 100.0).roundToInt()
                val rad = Math.toRadians(handAngleDeg.toDouble())
                val tx = center.x + (radius * 0.68f * cos(rad)).toFloat()
                val ty = center.y + (radius * 0.68f * sin(rad)).toFloat()
                val layout = textMeasurer.measure(
                    text = "$pct%",
                    style = TextStyle(
                        color = Color.White,
                        fontSize = (radius * 0.11f).coerceIn(9f, 14f).sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                drawRoundRect(
                    color = Color(0xB80E1422),
                    topLeft = Offset(tx - layout.size.width / 2f - 4f, ty - layout.size.height / 2f - 2f),
                    size = Size(layout.size.width + 8f, layout.size.height + 4f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f, 6f)
                )
                drawText(
                    textLayoutResult = layout,
                    topLeft = Offset(tx - layout.size.width / 2f, ty - layout.size.height / 2f)
                )
            }

            // 13. Right-click phantom hand energy inspector
            val inspectHour = phantomHour
            if (inspectHour != null) {
                val inspectDeg = ClockVisualStyle.hourToCanvasDegrees(inspectHour)
                drawClockHand(center, radius, inspectDeg, alpha = 0.55f)
            }
        }

        // Hover Tooltip Pill (Calendar Event or Planned Task)
        val target = hoverTarget
        val pointer = hoverPoint
        if (target != null && pointer != null && phantomHour == null) {
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = (pointer.x + 12f).roundToInt().coerceAtLeast(8),
                            y = (pointer.y - 44f).roundToInt().coerceAtLeast(8)
                        )
                    }
                    .background(Color(0xEB151A24), RoundedCornerShape(8.dp))
                    .border(1.dp, Color(0x6655D6BE), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Column {
                    Text(
                        text = target.timeRange,
                        color = Color(0xFF9CA6B5),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = target.label,
                        color = Color(0xFFF3F5F7),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Right-click phantom inspector readout
        val inspectHour = phantomHour
        if (inspectHour != null && pointer != null) {
            val pct = (energyAtHour(inspectHour).coerceIn(0.0, 1.0) * 100.0).roundToInt()
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = (pointer.x + 12f).roundToInt().coerceAtLeast(8),
                            y = (pointer.y - 36f).roundToInt().coerceAtLeast(8)
                        )
                    }
                    .background(Color(0xEB151A24), RoundedCornerShape(8.dp))
                    .border(1.dp, Color(0x88FF9F1C), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = "${DesktopHitTesting.formatClockHour(inspectHour)} · $pct% energy",
                    color = Color(0xFFF3F5F7),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

private fun DrawScope.drawNightShading(center: Offset, radius: Float, sunriseHour: Double, sunsetHour: Double) {
    val startDeg = ClockVisualStyle.hourToCanvasDegrees(sunsetHour)
    val nightDuration = ((sunriseHour - sunsetHour) + 24.0) % 24.0
    val sweepDeg = (nightDuration * 15.0).toFloat()
    val topLeft = Offset(center.x - radius, center.y - radius)
    val arcSize = Size(radius * 2f, radius * 2f)

    // Soft twilight margins (~35 min each side)
    val twilightSweep = 9f
    drawArc(
        color = Color(ClockVisualStyle.TWILIGHT_DUSK),
        startAngle = startDeg - twilightSweep,
        sweepAngle = sweepDeg + twilightSweep * 2f,
        useCenter = true,
        topLeft = topLeft,
        size = arcSize
    )

    // Deep night wedge
    drawArc(
        brush = Brush.radialGradient(
            0f to Color(ClockVisualStyle.NIGHT_FILL),
            1f to Color(ClockVisualStyle.NIGHT_DEEP),
            center = center,
            radius = radius
        ),
        startAngle = startDeg,
        sweepAngle = sweepDeg,
        useCenter = true,
        topLeft = topLeft,
        size = arcSize
    )

    // Subtle warm horizon lines at sunrise and sunset
    for (deg in listOf(startDeg, startDeg + sweepDeg)) {
        val rad = Math.toRadians(deg.toDouble())
        drawLine(
            color = Color(ClockVisualStyle.HORIZON_GLOW),
            start = center,
            end = Offset(center.x + (radius * cos(rad)).toFloat(), center.y + (radius * sin(rad)).toFloat()),
            strokeWidth = max(1.2f, radius * 0.008f),
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawSleepWedges(
    center: Offset,
    radius: Float,
    logs: List<SleepLogEntry>,
    showTotalBedtime: Boolean
) {
    val topLeft = Offset(center.x - radius, center.y - radius)
    val arcSize = Size(radius * 2f, radius * 2f)
    for (log in logs) {
        val startH = parseHour(log.startTime) ?: continue
        val endH = parseHour(log.endTime) ?: continue
        val rawDuration = ((endH - startH) + 24.0) % 24.0
        val duration = if (showTotalBedtime) rawDuration else (log.minutesAsleep / 60.0).coerceAtMost(rawDuration)
        if (duration <= 0.05) continue

        val startDeg = ClockVisualStyle.hourToCanvasDegrees(startH)
        val sweepDeg = (duration * 15.0).toFloat()
        drawArc(
            brush = Brush.radialGradient(
                0.2f to Color(ClockVisualStyle.SLEEP_INNER),
                1f to Color(ClockVisualStyle.SLEEP_OUTER),
                center = center,
                radius = radius
            ),
            startAngle = startDeg,
            sweepAngle = sweepDeg,
            useCenter = true,
            topLeft = topLeft,
            size = arcSize
        )
        drawArc(
            color = Color(ClockVisualStyle.SLEEP_RIM_HIGHLIGHT),
            startAngle = startDeg,
            sweepAngle = sweepDeg,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = max(2f, radius * 0.015f))
        )

        val awakePeriods = log.awakePeriods.orEmpty()
        if (awakePeriods.isNotEmpty()) {
            val awakeArcs = AwakePeriods.arcs(startH, sweepDeg.toDouble(), awakePeriods)
            val rimStroke = max(3f, radius * 0.025f)
            for (arc in awakeArcs) {
                drawArc(
                    color = Color(ClockVisualStyle.AWAKE_MARKER_BACKING),
                    startAngle = arc.startDeg,
                    sweepAngle = arc.sweepDeg,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = rimStroke + 2f)
                )
                drawArc(
                    color = Color(ClockVisualStyle.AWAKE_MARKER),
                    startAngle = arc.startDeg,
                    sweepAngle = arc.sweepDeg,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = rimStroke)
                )
            }
        }
    }
}

private fun DrawScope.drawHourWedge(
    center: Offset,
    radius: Float,
    startHour: Double,
    durationHours: Double,
    color: Color
) {
    if (durationHours <= 0.05) return
    drawArc(
        color = color,
        startAngle = ClockVisualStyle.hourToCanvasDegrees(startHour),
        sweepAngle = (durationHours * 15.0).toFloat(),
        useCenter = true,
        topLeft = Offset(center.x - radius, center.y - radius),
        size = Size(radius * 2f, radius * 2f)
    )
}

private fun DrawScope.drawTaskWedges(
    dial: ClockDial,
    tasks: List<PlannedTask>,
    hoveredTask: PlannedTask?
) {
    val topLeft = Offset(dial.centerX - dial.radius, dial.centerY - dial.radius)
    val arcSize = Size(dial.radius * 2f, dial.radius * 2f)
    val strokeWidth = max(1.6f, dial.radius * 0.008f)

    for (task in tasks.filter { it.isValid }) {
        val rgb = task.color and 0x00FFFFFF
        val isHovered = hoveredTask?.id == task.id
        val innerAlpha = if (isHovered) 0x92 else ClockVisualStyle.TASK_WEDGE_INNER_ALPHA
        val outerAlpha = if (isHovered) 0xDC else ClockVisualStyle.TASK_WEDGE_OUTER_ALPHA
        val innerColor = Color((innerAlpha shl 24) or rgb)
        val outerColor = Color((outerAlpha shl 24) or rgb)
        val edgeColor = Color((ClockVisualStyle.TASK_WEDGE_EDGE_ALPHA shl 24) or rgb)

        val startAngle = task.startMinute / 4f - 270f
        val sweep = task.durationMinutes / 4f

        drawArc(
            brush = Brush.radialGradient(
                0.16f to innerColor,
                1f to outerColor,
                center = Offset(dial.centerX, dial.centerY),
                radius = dial.radius
            ),
            startAngle = startAngle,
            sweepAngle = sweep,
            useCenter = true,
            topLeft = topLeft,
            size = arcSize
        )
        drawArc(
            color = edgeColor,
            startAngle = startAngle,
            sweepAngle = sweep,
            useCenter = true,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = if (isHovered) strokeWidth * 1.6f else strokeWidth)
        )
    }
}

private fun DrawScope.drawCalendarEvents(
    center: Offset,
    radius: Float,
    events: List<CalendarEvent>,
    hoveredEvent: CalendarEvent?
) {
    val margin = radius * ClockVisualStyle.EVENT_RADIUS_MARGIN_RATIO
    val rArc = radius - margin
    val strokeWidth = max(ClockVisualStyle.EVENT_MIN_STROKE_PX, radius * ClockVisualStyle.EVENT_STROKE_RATIO)
    val outlineWidth = strokeWidth + max(2f, radius * 0.01f)
    val topLeft = Offset(center.x - rArc, center.y - rArc)
    val arcSize = Size(rArc * 2f, rArc * 2f)

    events.forEachIndexed { index, event ->
        if (event.isAllDay) return@forEachIndexed
        val duration = if (event.endHour >= event.startHour) {
            event.endHour - event.startHour
        } else {
            (event.endHour + 24.0) - event.startHour
        }
        if (duration < 0.05) return@forEachIndexed

        val rawStart = (event.startHour - 18.0) * 15.0
        val rawSweep = duration * 15.0
        val inset = if (rawSweep > 4.0) 0.55 else 0.0
        val startAngle = (rawStart + inset).toFloat()
        val sweepAngle = (rawSweep - inset * 2.0).coerceAtLeast(0.5).toFloat()
        val cap = if (rawSweep > 3.0) StrokeCap.Round else StrokeCap.Butt

        val isHovered = hoveredEvent == event
        val colorArgb = ClockVisualStyle.EVENT_COLORS_ARGB[index % ClockVisualStyle.EVENT_COLORS_ARGB.size]
        val fillColor = Color(colorArgb).copy(alpha = if (isHovered) 1f else ClockVisualStyle.EVENT_ALPHA / 255f)

        drawArc(
            color = Color(ClockVisualStyle.EVENT_OUTLINE),
            startAngle = startAngle,
            sweepAngle = sweepAngle,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = if (isHovered) outlineWidth + 2f else outlineWidth, cap = cap)
        )
        drawArc(
            color = fillColor,
            startAngle = startAngle,
            sweepAngle = sweepAngle,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = if (isHovered) strokeWidth + 1.5f else strokeWidth, cap = cap)
        )
    }
}

private fun DrawScope.drawEnergyCurve(
    center: Offset,
    radius: Float,
    normalize: Boolean,
    energyAtHour: (Double) -> Double
) {
    val steps = 144
    val values = DoubleArray(steps) { i -> energyAtHour(i * 24.0 / steps) }
    val minVal = if (normalize) values.minOrNull() ?: 0.0 else 0.0
    val maxVal = if (normalize) values.maxOrNull() ?: 1.0 else 1.0
    val span = (maxVal - minVal).takeIf { it > 0.02 } ?: 1.0

    val innerR = radius * 0.24f
    val outerR = radius * 0.78f
    val stroke = max(2.8f, radius * 0.024f)

    fun pointAt(idx: Int): Pair<Offset, Double> {
        val wrapped = idx % steps
        val hour = wrapped * 24.0 / steps
        val raw = values[wrapped].coerceIn(0.0, 1.0)
        val norm = if (normalize) ((raw - minVal) / span).coerceIn(0.0, 1.0) else raw
        val r = innerR + (outerR - innerR) * norm.toFloat()
        val rad = Math.toRadians(ClockVisualStyle.hourToCanvasDegrees(hour).toDouble())
        return Offset(center.x + (r * cos(rad)).toFloat(), center.y + (r * sin(rad)).toFloat()) to raw
    }

    for (i in 0 until steps) {
        val (p1, e1) = pointAt(i)
        val (p2, e2) = pointAt(i + 1)
        drawLine(
            color = Color(ClockVisualStyle.ENERGY_BACKING),
            start = p1,
            end = p2,
            strokeWidth = stroke + 2f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = Color(ClockVisualStyle.interpolateEnergyColor((e1 + e2) * 0.5)),
            start = p1,
            end = p2,
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawDialBezelAndTicks(
    center: Offset,
    radius: Float,
    sunriseHour: Double,
    sunsetHour: Double,
    showNumbers: Boolean,
    textMeasurer: TextMeasurer
) {
    // Bezel ring
    drawCircle(
        color = Color(ClockVisualStyle.BEZEL_OUTER),
        radius = radius,
        center = center,
        style = Stroke(width = max(2.2f, radius * 0.02f))
    )
    drawCircle(
        color = Color(ClockVisualStyle.BEZEL_INNER),
        radius = radius - max(1.5f, radius * 0.012f),
        center = center,
        style = Stroke(width = max(1f, radius * 0.008f))
    )

    for (h in 0 until 24) {
        val deg = ClockVisualStyle.hourToCanvasDegrees(h.toDouble())
        val rad = Math.toRadians(deg.toDouble())
        val isMajor = h % 6 == 0
        val tickLen = if (isMajor) radius * 0.095f else radius * 0.055f
        val isNight = isHourNight(h.toDouble(), sunriseHour, sunsetHour)
        val tickColor = Color(if (isNight) ClockVisualStyle.TICK_NIGHT else ClockVisualStyle.TICK_DAY)
        val outer = Offset(center.x + ((radius - 2f) * cos(rad)).toFloat(), center.y + ((radius - 2f) * sin(rad)).toFloat())
        val inner = Offset(center.x + ((radius - tickLen) * cos(rad)).toFloat(), center.y + ((radius - tickLen) * sin(rad)).toFloat())
        drawLine(
            color = tickColor,
            start = inner,
            end = outer,
            strokeWidth = if (isMajor) max(2.2f, radius * 0.018f) else max(1.2f, radius * 0.01f),
            cap = StrokeCap.Round
        )

        if (showNumbers && h % 2 == 0) {
            val labelNum = if (h % 12 == 0) 12 else h % 12
            val textR = radius * 0.77f
            val tx = center.x + (textR * cos(rad)).toFloat()
            val ty = center.y + (textR * sin(rad)).toFloat()
            val layout = textMeasurer.measure(
                text = labelNum.toString(),
                style = TextStyle(
                    color = tickColor,
                    fontSize = (radius * 0.095f).coerceIn(8f, 14f).sp,
                    fontWeight = FontWeight.Bold
                )
            )
            drawText(
                textLayoutResult = layout,
                topLeft = Offset(tx - layout.size.width / 2f, ty - layout.size.height / 2f)
            )
        }
    }
}

private fun DrawScope.drawPhaseTriangle(center: Offset, radius: Float, hour: Double, color: Color) {
    val rad = Math.toRadians(ClockVisualStyle.hourToCanvasDegrees(hour).toDouble())
    val tipR = radius * 0.84f
    val baseR = radius * 0.96f
    val spread = 0.055
    val path = Path().apply {
        moveTo(center.x + (tipR * cos(rad)).toFloat(), center.y + (tipR * sin(rad)).toFloat())
        lineTo(center.x + (baseR * cos(rad - spread)).toFloat(), center.y + (baseR * sin(rad - spread)).toFloat())
        lineTo(center.x + (baseR * cos(rad + spread)).toFloat(), center.y + (baseR * sin(rad + spread)).toFloat())
        close()
    }
    drawPath(path, color = color)
    drawPath(path, color = Color(0x880A0E17), style = Stroke(width = 1.2f))
}

private fun DrawScope.drawSunAndMoon(
    center: Offset,
    radius: Float,
    pos: CelestialManager.SunMoonPosition
) {
    val orbitR = radius * 0.89f
    val markerR = max(5.5f, radius * 0.058f)

    // Sun marker
    val sunCenter = Offset(
        center.x + (orbitR * cos(pos.sunRad)).toFloat(),
        center.y - (orbitR * sin(pos.sunRad)).toFloat()
    )
    drawCircle(
        brush = Brush.radialGradient(
            0f to Color(0x66FFD700),
            1f to Color.Transparent,
            center = sunCenter,
            radius = markerR * 2.1f
        ),
        radius = markerR * 2.1f,
        center = sunCenter
    )
    drawCircle(color = Color(ClockVisualStyle.SUN_FILL), radius = markerR, center = sunCenter)
    drawCircle(
        color = Color(ClockVisualStyle.SUN_OUTLINE),
        radius = markerR,
        center = sunCenter,
        style = Stroke(width = 1.5f)
    )

    // Moon marker
    val moonCenter = Offset(
        center.x + (orbitR * cos(pos.moonRad)).toFloat(),
        center.y - (orbitR * sin(pos.moonRad)).toFloat()
    )
    val moonR = markerR * 0.92f
    drawCircle(color = Color(ClockVisualStyle.MOON_SHADOW), radius = moonR, center = moonCenter)
    val phaseFraction = (pos.moonPhase / 29.530588).coerceIn(0.0, 1.0)
    val illum = (1.0 - cos(phaseFraction * 2.0 * PI)) / 2.0
    if (illum > 0.05) {
        val waxing = phaseFraction < 0.5
        val litSweep = (180.0 * illum.coerceIn(0.0, 1.0)).toFloat().coerceAtLeast(25f)
        drawArc(
            color = Color(ClockVisualStyle.MOON_LIT),
            startAngle = if (waxing) -90f else 90f,
            sweepAngle = if (illum > 0.92) 360f else 180f,
            useCenter = true,
            topLeft = Offset(moonCenter.x - moonR, moonCenter.y - moonR),
            size = Size(moonR * 2f, moonR * 2f)
        )
        if (illum < 0.85 && litSweep < 180f) {
            drawCircle(
                color = Color(ClockVisualStyle.MOON_LIT).copy(alpha = illum.toFloat()),
                radius = moonR * 0.65f,
                center = moonCenter
            )
        }
    }
    drawCircle(
        color = Color(ClockVisualStyle.MOON_RIM),
        radius = moonR,
        center = moonCenter,
        style = Stroke(width = 1.2f)
    )
}

private fun DrawScope.drawSolarCircle(center: Offset, radius: Float, brightness: Int) {
    val circleR = radius * (2f / 13f)
    val b = brightness.coerceIn(0, 255)
    val hiR = (b + 26).coerceAtMost(255)
    val hiG = (b + 22).coerceAtMost(255)
    val hiB = (b + 12).coerceAtMost(255)
    drawCircle(
        brush = Brush.radialGradient(
            0f to Color(hiR, hiG, hiB),
            1f to Color(b, b, b),
            center = Offset(center.x - circleR * 0.2f, center.y - circleR * 0.2f),
            radius = circleR * 1.2f
        ),
        radius = circleR,
        center = center
    )
    drawCircle(
        color = Color(ClockVisualStyle.SOLAR_RIM),
        radius = circleR,
        center = center,
        style = Stroke(width = 1.4f)
    )
}

private fun DrawScope.drawClockHand(center: Offset, radius: Float, angleDeg: Float, alpha: Float) {
    val rad = Math.toRadians(angleDeg.toDouble())
    val perp = rad + PI / 2.0
    val tipLen = radius * 0.90f
    val tailLen = radius * 0.14f
    val baseHalfW = max(2.2f, radius * 0.022f)
    val tipHalfW = max(0.8f, radius * 0.007f)

    fun buildHandPath(offsetX: Float, offsetY: Float): Path {
        val cx = center.x + offsetX
        val cy = center.y + offsetY
        val tipX = cx + (tipLen * cos(rad)).toFloat()
        val tipY = cy + (tipLen * sin(rad)).toFloat()
        val tailX = cx - (tailLen * cos(rad)).toFloat()
        val tailY = cy - (tailLen * sin(rad)).toFloat()
        val bx = (baseHalfW * cos(perp)).toFloat()
        val by = (baseHalfW * sin(perp)).toFloat()
        val tx = (tipHalfW * cos(perp)).toFloat()
        val ty = (tipHalfW * sin(perp)).toFloat()
        return Path().apply {
            moveTo(tailX - bx, tailY - by)
            lineTo(tipX - tx, tipY - ty)
            lineTo(tipX + tx, tipY + ty)
            lineTo(tailX + bx, tailY + by)
            close()
        }
    }

    drawPath(buildHandPath(1.5f, 2f), color = Color(ClockVisualStyle.HAND_SHADOW).copy(alpha = 0.28f * alpha))
    drawPath(buildHandPath(0f, 0f), color = Color(ClockVisualStyle.HAND_FILL).copy(alpha = alpha))
    drawCircle(
        color = Color(ClockVisualStyle.HAND_FILL).copy(alpha = alpha),
        radius = max(4f, radius * 0.036f),
        center = center
    )
    drawCircle(
        color = Color(0xFF141821).copy(alpha = alpha),
        radius = max(1.8f, radius * 0.016f),
        center = center
    )
}

private fun isHourNight(hour: Double, sunrise: Double, sunset: Double): Boolean {
    return if (sunset > sunrise) hour >= sunset || hour < sunrise else hour >= sunset && hour < sunrise
}

private fun findAcrophaseHour(energyAtHour: (Double) -> Double): Double {
    var bestHour = 14.0
    var bestVal = Double.NEGATIVE_INFINITY
    for (step in 0 until 96) {
        val h = step * 0.25
        val v = energyAtHour(h)
        if (v > bestVal) {
            bestVal = v
            bestHour = h
        }
    }
    return bestHour
}

private fun parseHour(iso: String): Double? {
    val dt = runCatching { LocalDateTime.parse(iso.removeSuffix("Z")) }.getOrNull()
        ?: runCatching { ZonedDateTime.parse(iso).toLocalDateTime() }.getOrNull()
        ?: return null
    return dt.hour + dt.minute / 60.0 + dt.second / 3600.0
}

private fun parseManualHour(text: String): Double {
    val parts = text.trim().split(":")
    val h = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 7
    val m = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
    return h + m / 60.0
}
