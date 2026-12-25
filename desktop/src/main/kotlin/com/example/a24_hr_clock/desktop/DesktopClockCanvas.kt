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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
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
import com.example.a24_hr_clock.logic.SleepModelContext
import com.example.a24_hr_clock.logic.SleepStages
import com.example.a24_hr_clock.render.ClockVisualStyle
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZonedDateTime
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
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

    fun awakeEnergyAtHour(hour: Double): Double? {
        if (sleepContext != null && sleepContext.available) {
            return EnergyCalculator.predictEnergyFromSettings(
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
            ).value
        }
        return EnergyCalculator.getEnergyLevelFromSettings(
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

    // Memoize heavy dial math & ISO timestamp parsing outside Canvas so ticks and hover moves
    // do not re-evaluate 240 circadian model points or re-parse sleep logs on every frame.
    val parsedSleepWedges = remember(
        activeSleep,
        model.modelSettings.includeNaps,
        model.clockSettings.showSleep,
        model.clockSettings.showTotalBedtime,
        model.clockSettings.showAwakeMoments
    ) {
        if (!model.clockSettings.showSleep || activeSleep.isEmpty()) emptyList()
        else buildParsedSleepWedges(
            logs = activeSleep,
            includeNaps = model.modelSettings.includeNaps,
            showTotalBedtime = model.clockSettings.showTotalBedtime,
            showAwakeMoments = model.clockSettings.showAwakeMoments
        )
    }

    val parsedSleepStages = remember(
        activeSleep,
        model.modelSettings.includeNaps,
        model.clockSettings.showSleepStages
    ) {
        if (!model.clockSettings.showSleepStages || activeSleep.isEmpty()) emptyList()
        else buildParsedSleepStages(activeSleep, model.modelSettings.includeNaps)
    }

    val mainSleepWindDownStart = remember(mainSleep, model.clockSettings.showTotalBedtime) {
        if (mainSleep == null) return@remember null
        var sleepStart = parseHour(mainSleep.startTime)
        if (!model.clockSettings.showTotalBedtime && sleepStart != null) {
            val endH = parseHour(mainSleep.endTime)
            if (endH != null) sleepStart = (endH - mainSleep.minutesAsleep / 60.0).mod(24.0)
        }
        sleepStart?.let { (it - 1.5 + 24.0) % 24.0 }
    }

    val computedEnergyCurve = remember(
        model.clockSettings.showEnergy,
        sleepContext,
        wakeHour,
        sleepDurationHours,
        sleepEfficiency,
        model.sleepDebt,
        model.bathyphaseHour,
        model.modelSettings
    ) {
        if (!model.clockSettings.showEnergy) null
        else computeEnergyCurveSamples(sleepContext, ::awakeEnergyAtHour)
    }

    val acrophaseHour = remember(
        model.clockSettings.showAcrophase,
        model.clockSettings.showEnergy,
        sleepContext,
        wakeHour,
        sleepDurationHours,
        sleepEfficiency,
        model.sleepDebt,
        model.bathyphaseHour,
        model.modelSettings
    ) {
        if (!model.clockSettings.showAcrophase || !model.clockSettings.showEnergy) null
        else findAcrophaseHour(::awakeEnergyAtHour)
    }

    val manualWakeHour = remember(model.modelSettings.manualWakeTime) {
        parseManualHour(model.modelSettings.manualWakeTime)
    }

    val currentEnergyPct = remember(
        model.clockSettings.showEnergyPct,
        model.clockSettings.showEnergy,
        model.now.hour,
        model.now.minute,
        sleepContext,
        wakeHour,
        sleepDurationHours,
        sleepEfficiency,
        model.sleepDebt,
        model.bathyphaseHour,
        model.modelSettings
    ) {
        if (!model.clockSettings.showEnergyPct || !model.clockSettings.showEnergy) null
        else {
            val h = model.now.hour + model.now.minute / 60.0
            awakeEnergyAtHour(h)?.let { (it.coerceIn(0.0, 1.0) * 100.0).roundToInt() }
        }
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
            // Reserve space outside the dial bezel for the outer Sun & Moon celestial orbit
            val outerMargin = if (model.clockSettings.showSunMoon) max(26f, minDim * 0.16f) else max(14f, minDim * 0.08f)
            val radius = (minDim / 2f - outerMargin).coerceAtLeast(24f)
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

            // 3. Sleep wedges (vibrant Android indigo-violet gradient at 0.85R), grogginess, wind-down, & sleep stage curve
            if (parsedSleepWedges.isNotEmpty()) {
                drawSleepWedges(center, radius, parsedSleepWedges)
            }
            if (parsedSleepStages.isNotEmpty()) {
                drawSleepStageCurve(center, radius, parsedSleepStages)
            }
            if (settings.showGrogginess && mainSleep != null) {
                drawSleepTransitionWedge(
                    center = center,
                    radius = radius * 0.85f,
                    startHour = wakeHour,
                    durationHours = model.modelSettings.tauInertia * 1.5,
                    rampIn = false
                )
            }
            if (settings.showWindDown && mainSleepWindDownStart != null) {
                drawSleepTransitionWedge(
                    center = center,
                    radius = radius * 0.85f,
                    startHour = mainSleepWindDownStart,
                    durationHours = 1.5,
                    rampIn = true
                )
            }

            // 4. Synced Planned Task wedges (matching Android ClockRenderer.drawTaskWedges 1:1)
            if (settings.showTasks && model.plannedTasks.isNotEmpty()) {
                drawTaskWedges(dial, model.plannedTasks, (hoverTarget as? DialHoverTarget.TaskTarget)?.task)
            }

            // 5. Synced Calendar Event arcs (matching Android ClockRenderer.drawCalendarEvents 1:1)
            if (settings.showCalendar && model.calendarEvents.isNotEmpty()) {
                drawCalendarEvents(center, radius, model.calendarEvents, (hoverTarget as? DialHoverTarget.EventTarget)?.event)
            }

            // 6. Energy Curve (Cyan -> Red-Orange along awake segments matching Android ClockRenderer 1:1)
            if (computedEnergyCurve != null) {
                drawEnergyCurve(center, radius, settings.normalizeEnergy, computedEnergyCurve)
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

            // 8. Manual wake GMT bezel index tick (NOT a triangle)
            if (settings.showManualWake) {
                drawWakeIndicator(center, radius, manualWakeHour)
            }

            // 8.5 Only TWO inward phase triangles: Bathyphase (Cyan) and Acrophase (Red-Orange)
            if (settings.showBathyphase && model.bathyphaseHour != null) {
                drawPhaseMarker(center, radius, model.bathyphaseHour, Color(ClockVisualStyle.BATHYPHASE_COLOR))
            }
            if (acrophaseHour != null) {
                drawPhaseMarker(center, radius, acrophaseHour, Color(ClockVisualStyle.ACROPHASE_COLOR))
            }

            // 9. Sun & Moon markers on outer celestial orbit (with optional Horizon Atmospheric Bloom)
            if (settings.showSunMoon) {
                drawSunAndMoon(center, radius, model.sunMoon, settings.showHorizonBloom)
            }

            // 10. Solar irradiance center circle
            drawSolarCircle(center, radius, model.solarIrradiance)

            // 11. Sleep debt readout
            if (settings.showSleepDebtText && model.sleepLogs.isNotEmpty()) {
                val debtStr = if (model.sleepDebt >= 0.05) "+%.1fh".format(model.sleepDebt) else "%.1fh".format(model.sleepDebt)
                val layout = textMeasurer.measure(
                    text = debtStr,
                    style = TextStyle(
                        color = Color(0xFFF1F5F9),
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
            if (currentEnergyPct != null) {
                val pct = currentEnergyPct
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
                    cornerRadius = CornerRadius(6f, 6f)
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
            val energyVal = awakeEnergyAtHour(inspectHour)
            val label = if (energyVal != null) {
                val pct = (energyVal.coerceIn(0.0, 1.0) * 100.0).roundToInt()
                "${DesktopHitTesting.formatClockHour(inspectHour)} · $pct% energy"
            } else {
                "${DesktopHitTesting.formatClockHour(inspectHour)} · Asleep"
            }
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
                    text = label,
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

    // Deep celestial midnight radial gradient
    drawArc(
        brush = Brush.radialGradient(
            0f to Color(ClockVisualStyle.NIGHT_INNER),
            0.62f to Color(ClockVisualStyle.NIGHT_MID),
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

    // Delicate horizon hairlines marking exact astronomical sunrise & sunset
    val innerR = radius * 0.16f
    val outerR = radius * 0.965f
    for (deg in listOf(startDeg, startDeg + sweepDeg)) {
        val rad = Math.toRadians(deg.toDouble())
        val c = cos(rad).toFloat()
        val s = sin(rad).toFloat()
        drawLine(
            color = Color(ClockVisualStyle.HORIZON_GLOW),
            start = Offset(center.x + innerR * c, center.y + innerR * s),
            end = Offset(center.x + outerR * c, center.y + outerR * s),
            strokeWidth = max(1.1f, radius * 0.005f),
            cap = StrokeCap.Round
        )
    }
}

private data class ParsedSleepWedge(
    val startDeg: Float,
    val sweepDeg: Float,
    val isMainSleep: Boolean,
    val awakeArcs: List<com.example.a24_hr_clock.logic.AwakeArc>
)

private data class ParsedStageSample(
    val cosRad: Float,
    val sinRad: Float,
    val fraction: Float,
    val colorArgb: Int
)

private data class ComputedEnergyCurve(
    val sampledSegments: List<List<Triple<Float, Float, Double>>>,
    val eMin: Double,
    val eMax: Double
)

private fun buildParsedSleepWedges(
    logs: List<SleepLogEntry>,
    includeNaps: Boolean,
    showTotalBedtime: Boolean,
    showAwakeMoments: Boolean
): List<ParsedSleepWedge> {
    val result = mutableListOf<ParsedSleepWedge>()
    for (log in logs) {
        if (!includeNaps && !log.isMainSleep) continue
        var startH = parseHour(log.startTime) ?: continue
        val endH = parseHour(log.endTime) ?: continue
        if (!showTotalBedtime) {
            val durHrs = log.minutesAsleep / 60.0
            startH = (endH - durHrs).mod(24.0)
        }
        val duration = ((endH - startH) + 24.0) % 24.0
        if (duration <= 0.05) continue
        val startDeg = ClockVisualStyle.hourToCanvasDegrees(startH)
        val sweepDeg = (duration * 15.0).toFloat()
        val awakeArcs = if (showTotalBedtime && showAwakeMoments) {
            log.awakePeriods?.let { AwakePeriods.arcs(startH, sweepDeg.toDouble(), it) }.orEmpty()
        } else {
            emptyList()
        }
        result += ParsedSleepWedge(startDeg, sweepDeg, log.isMainSleep, awakeArcs)
    }
    return result
}

private fun buildParsedSleepStages(
    logs: List<SleepLogEntry>,
    includeNaps: Boolean
): List<List<ParsedStageSample>> {
    val curves = mutableListOf<List<ParsedStageSample>>()
    for (log in logs) {
        if (!includeNaps && !log.isMainSleep) continue
        val segs = log.stages ?: continue
        val startDt = parseLocalDateTime(log.startTime) ?: continue
        val endDt = parseLocalDateTime(log.endTime) ?: continue
        val durSec = Duration.between(startDt, endDt).seconds.toInt()
        if (durSec <= 0) continue
        val startHour = startDt.hour + startDt.minute / 60.0 + startDt.second / 3600.0
        val pts = SleepStages.curve(segs, durSec).map { p ->
            val hour = startHour + p.offsetSec / 3600.0
            val rad = Math.toRadians((hour - 18.0) * 15.0)
            ParsedStageSample(
                cosRad = cos(rad).toFloat(),
                sinRad = sin(rad).toFloat(),
                fraction = p.fraction.toFloat(),
                colorArgb = ClockVisualStyle.stageColor(p.fraction)
            )
        }
        if (pts.size >= 2) curves += pts
    }
    return curves
}

private fun computeEnergyCurveSamples(
    sleepContext: SleepModelContext?,
    awakeEnergyAtHour: (Double) -> Double?
): ComputedEnergyCurve? {
    val segments = if (sleepContext != null && sleepContext.available) {
        EnergyCalculator.awakeClockSegments(sleepContext.allSleepIntervals)
    } else {
        listOf(com.example.a24_hr_clock.logic.AwakeClockSegment(0.0, 24.0))
    }

    val sampledSegments = segments.mapNotNull { seg ->
        val length = seg.endHour - seg.startHour
        if (length <= 1e-9) return@mapNotNull null
        val pointCount = max(2, ceil(length / (24.0 / 144.0)).toInt() + 1)
        val awakeEnd = Math.nextAfter(seg.endHour, seg.startHour)
        val samples = mutableListOf<Triple<Float, Float, Double>>()
        for (i in 0 until pointCount) {
            val fraction = i.toDouble() / (pointCount - 1)
            val hour = (seg.startHour + (awakeEnd - seg.startHour) * fraction).mod(24.0)
            val energy = awakeEnergyAtHour(hour) ?: continue
            val rad = Math.toRadians((hour - 18.0) * 15.0)
            samples.add(Triple(cos(rad).toFloat(), sin(rad).toFloat(), energy))
        }
        samples.takeIf { it.size >= 2 }
    }

    val levels = sampledSegments.flatten().map { it.third }
    val awakeRange = EnergyCalculator.awakeEnergyRange(levels) ?: return null
    return ComputedEnergyCurve(sampledSegments, awakeRange.minimum, awakeRange.maximum)
}

private fun DrawScope.drawSleepWedges(
    center: Offset,
    radius: Float,
    wedges: List<ParsedSleepWedge>
) {
    val rimR = radius * 0.85f
    val topLeft = Offset(center.x - rimR, center.y - rimR)
    val arcSize = Size(rimR * 2f, rimR * 2f)
    val markers = mutableListOf<com.example.a24_hr_clock.logic.AwakeArc>()

    for (wedge in wedges) {
        val c0 = Color(if (wedge.isMainSleep) ClockVisualStyle.SLEEP_MAIN_INNER else ClockVisualStyle.SLEEP_NAP_INNER).copy(alpha = 232f / 255f)
        val c1 = Color(if (wedge.isMainSleep) ClockVisualStyle.SLEEP_MAIN_MID else ClockVisualStyle.SLEEP_NAP_MID).copy(alpha = 232f / 255f)
        val c2 = Color(if (wedge.isMainSleep) ClockVisualStyle.SLEEP_MAIN_OUTER else ClockVisualStyle.SLEEP_NAP_OUTER).copy(alpha = 232f / 255f)

        drawArc(
            brush = Brush.radialGradient(
                0f to c0,
                0.58f to c1,
                1f to c2,
                center = center,
                radius = rimR
            ),
            startAngle = wedge.startDeg,
            sweepAngle = wedge.sweepDeg,
            useCenter = true,
            topLeft = topLeft,
            size = arcSize
        )
        drawArc(
            color = Color(ClockVisualStyle.SLEEP_RIM_HIGHLIGHT).copy(alpha = 90f / 255f),
            startAngle = wedge.startDeg,
            sweepAngle = wedge.sweepDeg,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = max(1.5f, radius * 0.008f))
        )

        if (wedge.awakeArcs.isNotEmpty()) {
            markers += wedge.awakeArcs
        }
    }

    if (markers.isNotEmpty()) {
        val rimStroke = max(4.5f, radius * 0.048f)
        for (arc in markers) {
            drawArc(
                color = Color(ClockVisualStyle.AWAKE_MARKER_BACKING),
                startAngle = arc.startDeg,
                sweepAngle = arc.sweepDeg,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = rimStroke + max(2.5f, radius * 0.01f))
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

private fun DrawScope.drawSleepStageCurve(
    center: Offset,
    radius: Float,
    curves: List<List<ParsedStageSample>>
) {
    val strokeW = max(2.5f, radius * 0.018f)
    for (pts in curves) {
        var prev: Offset? = null
        for (p in pts) {
            val r = radius * p.fraction
            val cur = Offset(center.x + r * p.cosRad, center.y + r * p.sinRad)
            prev?.let { last ->
                drawLine(
                    color = Color(p.colorArgb),
                    start = last,
                    end = cur,
                    strokeWidth = strokeW,
                    cap = StrokeCap.Round
                )
            }
            prev = cur
        }
    }
}

/**
 * Seamless GPU-shaded Graphite & Silver Haze gradient wedge shared symmetrically by
 * Wind-down (rampIn = true) and Grogginess (rampIn = false).
 * Uses a single continuous SweepGradient + DstIn RadialGradient mask inside saveLayer
 * so zero radial banding/fan lines ever appear at any window scale.
 */
private fun DrawScope.drawSleepTransitionWedge(
    center: Offset,
    radius: Float,
    startHour: Double,
    durationHours: Double,
    rampIn: Boolean
) {
    if (durationHours <= 0.05) return
    val totalSweep = (durationHours * 15.0).toFloat()
    val tEnd = (totalSweep / 360f).coerceIn(0.005f, 0.90f)
    val startDeg = ClockVisualStyle.hourToCanvasDegrees(startHour)
    val topLeft = Offset(center.x - radius, center.y - radius)
    val arcSize = Size(radius * 2f, radius * 2f)
    val layerRect = androidx.compose.ui.geometry.Rect(
        center.x - radius - 4f,
        center.y - radius - 4f,
        center.x + radius + 4f,
        center.y + radius + 4f
    )

    val c0 = Color(ClockVisualStyle.sleepTransitionWedgeColor(if (rampIn) 0.00 else 1.00))
    val c1 = Color(ClockVisualStyle.sleepTransitionWedgeColor(if (rampIn) 0.32 else 0.68))
    val c2 = Color(ClockVisualStyle.sleepTransitionWedgeColor(if (rampIn) 0.68 else 0.32))
    val c3 = Color(ClockVisualStyle.sleepTransitionWedgeColor(if (rampIn) 1.00 else 0.00))
    val guardStop = (tEnd + 0.03f).coerceAtMost(0.96f)

    // Pass 1: Continuous angular SweepGradient + continuous radial inner-pivot softness mask
    val canvas = drawContext.canvas
    canvas.saveLayer(layerRect, Paint())
    rotate(degrees = startDeg, pivot = center) {
        drawArc(
            brush = Brush.sweepGradient(
                0f to c0,
                (tEnd * 0.32f) to c1,
                (tEnd * 0.68f) to c2,
                tEnd to c3,
                guardStop to c3,
                1f to c0,
                center = center
            ),
            startAngle = 0f,
            sweepAngle = totalSweep,
            useCenter = true,
            topLeft = topLeft,
            size = arcSize
        )
    }
    drawCircle(
        brush = Brush.radialGradient(
            0.16f to Color.White.copy(alpha = ClockVisualStyle.SLEEP_TRANSITION_INNER_FADE),
            0.68f to Color.White.copy(alpha = 0.92f),
            1.00f to Color.White,
            center = center,
            radius = radius
        ),
        radius = radius,
        center = center,
        blendMode = BlendMode.DstIn
    )
    canvas.restore()

    // Pass 2: Single continuous tapered silver rim hairline along the 0.85R outer edge
    val rimBase = Color((0xFF shl 24) or ClockVisualStyle.SLEEP_TRANSITION_RIM_RGB)
    val maxA = ClockVisualStyle.SLEEP_TRANSITION_RIM_MAX_ALPHA
    val r0 = rimBase.copy(alpha = if (rampIn) 0f else maxA)
    val r1 = rimBase.copy(alpha = if (rampIn) maxA * 0.18f else maxA * 0.56f)
    val r2 = rimBase.copy(alpha = if (rampIn) maxA * 0.56f else maxA * 0.18f)
    val r3 = rimBase.copy(alpha = if (rampIn) maxA else 0f)
    val rimStroke = max(1.3f, radius * 0.014f)

    rotate(degrees = startDeg, pivot = center) {
        drawArc(
            brush = Brush.sweepGradient(
                0f to r0,
                (tEnd * 0.32f) to r1,
                (tEnd * 0.68f) to r2,
                tEnd to r3,
                guardStop to r3,
                1f to r0,
                center = center
            ),
            startAngle = 0f,
            sweepAngle = totalSweep,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = rimStroke, cap = StrokeCap.Butt)
        )
    }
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
    curve: ComputedEnergyCurve
) {
    val eMin = curve.eMin
    val eMax = curve.eMax
    val eRange = eMax - eMin

    val coreWidth = max(3.0f, radius * 0.022f)
    val backingWidth = coreWidth + max(2.5f, radius * 0.012f)

    val screenSegments = curve.sampledSegments.map { samples ->
        samples.map { (cosR, sinR, energy) ->
            val currentR = if (normalize && eRange > 0.01) {
                (0.10 + 0.80 * ((energy - eMin) / eRange)) * radius
            } else {
                energy.coerceIn(0.0, 1.0) * (radius * 0.95)
            }
            val px = center.x + currentR.toFloat() * cosR
            val py = center.y + currentR.toFloat() * sinR
            Triple(px, py, energy)
        }
    }

    // Pass 1: Contrast backing path
    for (pts in screenSegments) {
        val path = Path()
        pts.forEachIndexed { idx, (px, py, _) ->
            if (idx == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        drawPath(
            path = path,
            color = Color(ClockVisualStyle.ENERGY_BACKING),
            style = Stroke(width = backingWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }

    // Pass 2: Cyan -> Red-Orange graduated foreground stroke
    for (pts in screenSegments) {
        var prev: Offset? = null
        for ((px, py, energy) in pts) {
            val cur = Offset(px, py)
            prev?.let { last ->
                drawLine(
                    color = Color(ClockVisualStyle.interpolateEnergyColor(energy)),
                    start = last,
                    end = cur,
                    strokeWidth = coreWidth,
                    cap = StrokeCap.Round
                )
            }
            prev = cur
        }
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

/** Exact Android GMT-bezel index marker straddling the outer rim (NOT a triangle). */
private fun DrawScope.drawWakeIndicator(center: Offset, radius: Float, wakeHour: Double) {
    val rad = Math.toRadians((wakeHour - 18.0) * 15.0)
    val cosR = cos(rad).toFloat()
    val sinR = sin(rad).toFloat()
    val innerR = radius * 0.89f
    val outerR = radius * 1.07f
    val p1 = Offset(center.x + innerR * cosR, center.y + innerR * sinR)
    val p2 = Offset(center.x + outerR * cosR, center.y + outerR * sinR)
    drawLine(
        color = Color(ClockVisualStyle.WAKE_TICK_COLLAR),
        start = p1,
        end = p2,
        strokeWidth = max(4.5f, radius * 0.028f),
        cap = StrokeCap.Round
    )
    drawLine(
        color = Color(ClockVisualStyle.WAKE_TICK_CORE),
        start = p1,
        end = p2,
        strokeWidth = max(2.2f, radius * 0.015f),
        cap = StrokeCap.Round
    )
}

/** Exact Android inward triangle for Bathyphase (Cyan) and Acrophase (Red-Orange). */
private fun DrawScope.drawPhaseMarker(center: Offset, radius: Float, hour: Double, fillColor: Color) {
    val angleDegrees = ((hour - 18.0) * 15.0).toFloat()
    val triangleSize = radius * 0.088f
    val baseRadius = radius * 0.978f
    val tipRadius = baseRadius - triangleSize
    val baseWidth = triangleSize * 0.82f

    rotate(degrees = angleDegrees, pivot = center) {
        val path = Path().apply {
            moveTo(center.x + tipRadius, center.y)
            lineTo(center.x + baseRadius, center.y - baseWidth / 2f)
            lineTo(center.x + baseRadius, center.y + baseWidth / 2f)
            close()
        }
        drawPath(path, color = fillColor)
        drawPath(
            path,
            color = Color(ClockVisualStyle.PHASE_OUTLINE),
            style = Stroke(width = max(1.4f, radius * 0.006f), join = StrokeJoin.Round)
        )
    }
}

/** Exact Android outer-orbit Sun & Moon markers with vermilion horizon color, Horizon Bloom, and lunar phase geometry. */
private fun DrawScope.drawSunAndMoon(
    center: Offset,
    radius: Float,
    pos: CelestialManager.SunMoonPosition,
    showHorizonBloom: Boolean
) {
    if (pos.sunRad == 0.0 && pos.moonRad == 0.0) return

    val iconSize = max(10f, radius / 6.5f)
    val orbitRadius = radius + iconSize * 0.72f + max(4f, radius * 0.045f)
    val bloom = if (showHorizonBloom) ClockVisualStyle.horizonBloomFactor(pos.sunElevation).toFloat() else 0f

    // Horizon Atmospheric Bloom: directional warm rim wash clipped to the dial + illuminated bezel arc
    if (bloom > 0.02f) {
        val rimX = center.x + radius * cos(pos.sunRad).toFloat()
        val rimY = center.y + radius * sin(pos.sunRad).toFloat()
        val washR = radius * (0.42f + 0.18f * bloom)
        val dialClip = Path().apply {
            addOval(androidx.compose.ui.geometry.Rect(center.x - radius, center.y - radius, center.x + radius, center.y + radius))
        }
        clipPath(dialClip) {
            drawCircle(
                brush = Brush.radialGradient(
                    0f to Color(255, 118, 56, (255 * 0.40f * bloom).toInt().coerceIn(0, 255)),
                    0.45f to Color(255, 162, 92, (255 * 0.18f * bloom).toInt().coerceIn(0, 255)),
                    1f to Color.Transparent,
                    center = Offset(rimX, rimY),
                    radius = washR
                ),
                radius = washR,
                center = Offset(rimX, rimY)
            )
        }

        val sunDeg = Math.toDegrees(pos.sunRad).toFloat()
        val arcSpanDeg = Math.toDegrees(0.24 + 0.14 * bloom).toFloat()
        val steps = 16
        val bezelTopLeft = Offset(center.x - radius, center.y - radius)
        val bezelSize = Size(radius * 2f, radius * 2f)
        val bezelStroke = max(2.2f, radius * 0.024f)
        for (i in 0 until steps) {
            val u0 = (i.toFloat() / steps) * 2f - 1f
            val u1 = ((i + 1).toFloat() / steps) * 2f - 1f
            val um = (u0 + u1) * 0.5f
            val fade = (1f - um * um).coerceAtLeast(0f).toDouble().pow(1.4).toFloat()
            val a = (0.78f * bloom * fade).coerceIn(0f, 1f)
            if (a < 0.01f) continue
            drawArc(
                color = Color(255, 168, 96).copy(alpha = a),
                startAngle = sunDeg + u0 * arcSpanDeg,
                sweepAngle = (u1 - u0) * arcSpanDeg + 0.5f,
                useCenter = false,
                topLeft = bezelTopLeft,
                size = bezelSize,
                style = Stroke(width = bezelStroke, cap = StrokeCap.Butt)
            )
        }
    }

    // Faint orbital track connecting sun & moon
    drawCircle(
        color = Color(ClockVisualStyle.ORBIT_TRACK),
        radius = orbitRadius,
        center = center,
        style = Stroke(width = max(1f, radius * 0.004f))
    )

    val sx = center.x + orbitRadius * cos(pos.sunRad).toFloat()
    val sy = center.y + orbitRadius * sin(pos.sunRad).toFloat()
    val mx = center.x + orbitRadius * cos(pos.moonRad).toFloat()
    val my = center.y + orbitRadius * sin(pos.moonRad).toFloat()

    // Sun with dynamic vermilion->gold elevation color & tangential twilight corona elongation
    val sunR = iconSize / 1.92f
    val sunColorArgb = ClockVisualStyle.interpolateSunColor(pos.sunElevation)
    val sunOutlineArgb = ClockVisualStyle.interpolateSunOutlineColor(pos.sunElevation)
    val sunHighlightArgb = ClockVisualStyle.interpolateSunHighlightColor(pos.sunElevation)
    val sunRgb = sunColorArgb and 0x00FFFFFF
    val glowR = sunR * 2.15f
    val innerGlowA = ((0x5C / 255f) + 0.16f * bloom).coerceIn(0f, 1f)
    val midGlowA = ((0x1E / 255f) + 0.10f * bloom).coerceIn(0f, 1f)

    translate(left = sx, top = sy) {
        rotate(degrees = Math.toDegrees(pos.sunRad).toFloat(), pivot = Offset.Zero) {
            scale(scaleX = 1f - 0.08f * bloom, scaleY = 1f + 0.52f * bloom, pivot = Offset.Zero) {
                drawCircle(
                    brush = Brush.radialGradient(
                        0.24f to Color(sunRgb).copy(alpha = innerGlowA),
                        0.60f to Color(sunRgb).copy(alpha = midGlowA),
                        1f to Color.Transparent,
                        center = Offset.Zero,
                        radius = glowR
                    ),
                    radius = glowR,
                    center = Offset.Zero
                )
            }
        }
    }
    drawCircle(
        brush = Brush.radialGradient(
            0f to Color(sunHighlightArgb),
            0.62f to Color(sunColorArgb),
            1f to Color(sunOutlineArgb),
            center = Offset(sx - sunR * 0.25f, sy - sunR * 0.25f),
            radius = sunR * 1.25f
        ),
        radius = sunR,
        center = Offset(sx, sy)
    )
    drawCircle(
        color = Color(sunOutlineArgb).copy(alpha = 0.75f),
        radius = sunR,
        center = Offset(sx, sy),
        style = Stroke(width = max(1.1f, sunR * 0.09f))
    )

    // Moon with lunar glow & exact crescent/gibbous phase oval
    val p = (pos.moonPhase / 29.530588).mod(1.0)
    val mR = iconSize / 1.92f
    val moonGlowR = mR * 1.75f

    drawCircle(
        brush = Brush.radialGradient(
            0.45f to Color(0x2ACFE2FF),
            1f to Color(0x00CFE2FF),
            center = Offset(mx, my),
            radius = moonGlowR
        ),
        radius = moonGlowR,
        center = Offset(mx, my)
    )
    drawCircle(color = Color(ClockVisualStyle.MOON_SHADOW), radius = mR, center = Offset(mx, my))

    if (p in 0.01..0.99) {
        val topLeft = Offset(mx - mR, my - mR)
        val moonSize = Size(mR * 2f, mR * 2f)
        if (p <= 0.5) {
            drawArc(
                color = Color(ClockVisualStyle.MOON_LIT),
                startAngle = -90f,
                sweepAngle = 180f,
                useCenter = true,
                topLeft = topLeft,
                size = moonSize
            )
            val midP = (p * 4.0) - 1.0
            val eWidth = (abs(midP) * mR).toFloat()
            val eColor = Color(if (midP < 0) ClockVisualStyle.MOON_SHADOW else ClockVisualStyle.MOON_LIT)
            if (eWidth > 0.25f) {
                drawOval(
                    color = eColor,
                    topLeft = Offset(mx - eWidth, my - mR),
                    size = Size(eWidth * 2f, mR * 2f)
                )
            }
        } else {
            drawArc(
                color = Color(ClockVisualStyle.MOON_LIT),
                startAngle = 90f,
                sweepAngle = 180f,
                useCenter = true,
                topLeft = topLeft,
                size = moonSize
            )
            val midP = ((p - 0.5) * 4.0) - 1.0
            val eWidth = (abs(midP) * mR).toFloat()
            val eColor = Color(if (midP < 0) ClockVisualStyle.MOON_LIT else ClockVisualStyle.MOON_SHADOW)
            if (eWidth > 0.25f) {
                drawOval(
                    color = eColor,
                    topLeft = Offset(mx - eWidth, my - mR),
                    size = Size(eWidth * 2f, mR * 2f)
                )
            }
        }
    } else if (p > 0.49 && p < 0.51) {
        drawCircle(color = Color(ClockVisualStyle.MOON_LIT), radius = mR, center = Offset(mx, my))
    }

    drawCircle(
        color = Color(ClockVisualStyle.MOON_RIM),
        radius = mR,
        center = Offset(mx, my),
        style = Stroke(width = max(1f, mR * 0.07f))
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

private fun findAcrophaseHour(awakeEnergyAtHour: (Double) -> Double?): Double? {
    var bestHour: Double? = null
    var bestVal = Double.NEGATIVE_INFINITY
    for (step in 0 until 96) {
        val h = step * 0.25
        val v = awakeEnergyAtHour(h) ?: continue
        if (v > bestVal) {
            bestVal = v
            bestHour = h
        }
    }
    return bestHour
}

private fun parseLocalDateTime(iso: String): LocalDateTime? =
    runCatching { LocalDateTime.parse(iso.removeSuffix("Z")) }.getOrNull()
        ?: runCatching { ZonedDateTime.parse(iso).toLocalDateTime() }.getOrNull()

private fun parseHour(iso: String): Double? {
    val dt = parseLocalDateTime(iso) ?: return null
    return dt.hour + dt.minute / 60.0 + dt.second / 3600.0
}

private fun parseManualHour(text: String): Double {
    val parts = text.trim().split(":")
    val h = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 7
    val m = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
    return h + m / 60.0
}
