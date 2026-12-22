package com.example.a24_hr_clock.wallpaper

import android.content.res.Resources
import android.graphics.*
import android.text.TextPaint
import com.example.a24_hr_clock.R
import com.example.a24_hr_clock.logic.EnergyCalculator
import com.example.a24_hr_clock.logic.EnergyPrediction
import com.example.a24_hr_clock.logic.ModelSettings
import com.example.a24_hr_clock.logic.SleepLogEntry
import com.example.a24_hr_clock.logic.SleepModelContext
import com.example.a24_hr_clock.logic.ClockDial
import com.example.a24_hr_clock.logic.PlannedTask
import com.example.a24_hr_clock.logic.TimeZoneUtils
import java.util.*
import kotlin.math.*

class ClockRenderer {

    private fun parseSleepDateTime(value: String): java.time.LocalDateTime? =
        runCatching {
            java.time.LocalDateTime.parse(value.removeSuffix("Z"))
        }.getOrNull() ?: runCatching {
            java.time.OffsetDateTime.parse(value).toLocalDateTime()
        }.getOrNull()

    private var timezoneMapBitmap: Bitmap? = null

    private fun energyAt(
        h: Double,
        wakeHour: Double,
        sleepDebt: Double,
        sleepDuration: Double,
        bathyphaseHour: Double?,
        modelSettings: ModelSettings?,
        tauWake: Double,
        tauSleep: Double,
        tauInertia: Double,
        debtFactor: Double,
        circadianOffset: Double,
        useBathyphase: Boolean,
        sleepEfficiency: Double = 0.9,
        sleepContext: SleepModelContext?,
        clamp: Boolean = false
    ): EnergyPrediction {
        return if (modelSettings != null) {
            EnergyCalculator.predictEnergyFromSettings(
                hClock = h,
                wakeHour = wakeHour,
                sleepDebtHours = sleepDebt,
                sleepDuration = sleepDuration,
                bathyphaseHour = bathyphaseHour,
                settings = modelSettings,
                useBathyphase = useBathyphase,
                sleepContext = sleepContext,
                clamp = clamp,
                sleepEfficiency = sleepEfficiency
            )
        } else {
            EnergyCalculator.predictEnergy(
                hClock = h,
                wakeHour = wakeHour,
                sleepContext = sleepContext,
                sleepDebtHours = sleepDebt,
                sleepDuration = sleepDuration,
                bathyphaseHour = if (useBathyphase) bathyphaseHour else null,
                clamp = clamp,
                tauWake = tauWake,
                tauSleep = tauSleep,
                tauInertia = tauInertia,
                debtFactor = debtFactor,
                circadianPeakOffset = if (useBathyphase) null else circadianOffset
            )
        }
    }

    /** Last countdown bounds from a full [draw] pass; used by the wallpaper 1 Hz dirty path. */
    var lastCountdownDrawResult: CountdownDrawResult? = null
        private set

    private val mediumTypeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    private val boldTypeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
    private val regularTypeface = Typeface.create("sans-serif", Typeface.NORMAL)

    private val mapPaint = Paint().apply {
        isAntiAlias = true
        isFilterBitmap = true
        alpha = 185
        colorFilter = PorterDuffColorFilter(Color.parseColor("#B8C7DC"), PorterDuff.Mode.SRC_IN)
    }

    private val mapCardFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E60A0F1A")
        style = Paint.Style.FILL
    }

    private val mapCardBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#28FFFFFF")
        style = Paint.Style.STROKE
        strokeWidth = 1.5f
    }

    private val meridianPaint = Paint().apply {
        color = Color.parseColor("#FF9F1C")
        style = Paint.Style.STROKE
        strokeWidth = 4f
        strokeCap = Paint.Cap.ROUND
        isAntiAlias = true
    }

    private val meridianGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#44FF9F1C")
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val locationDotPaint = Paint().apply {
        color = Color.argb(255, 255, 255, 255)
        style = Paint.Style.FILL
        isAntiAlias = true
        alpha = 255
    }

    private val locationHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(72, 255, 255, 255)
        style = Paint.Style.FILL
    }

    private val backgroundPaint = Paint().apply {
        color = Color.parseColor("#F4F1EA")
        style = Paint.Style.FILL
        isAntiAlias = true
    }

    fun ensureMapBitmap(resources: Resources) {
        if (timezoneMapBitmap != null) return
        timezoneMapBitmap = BitmapFactory.decodeResource(resources, R.drawable.world_map_equirectangular)
    }

    private val faceOutlinePaint = Paint().apply {
        color = Color.parseColor("#475268")
        style = Paint.Style.STROKE
        strokeWidth = 4f
        isAntiAlias = true
    }

    private val dialGuidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }

    private val tickPaint = Paint().apply {
        color = Color.parseColor("#1E2430")
        style = Paint.Style.STROKE
        strokeWidth = 4f
        strokeCap = Paint.Cap.ROUND
        isAntiAlias = true
    }

    private val textPaint = TextPaint().apply {
        color = Color.parseColor("#1E2430")
        textSize = 40f
        textAlign = Paint.Align.CENTER
        typeface = boldTypeface
        isAntiAlias = true
    }

    private val nightShadingPaint = Paint().apply {
        color = Color.parseColor("#11192B")
        style = Paint.Style.FILL
        isAntiAlias = true
    }

    private val twilightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val horizonLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#4DFFBA69")
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val sleepArcPaint = Paint().apply {
        style = Paint.Style.FILL
        isAntiAlias = true
    }

    private val sleepRimHighlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#4DC4B5FD")
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.BUTT
    }

    /** Awake periods: crisp coral-red line on the sleep wedge's rim. Width scales with the dial. */
    private val awakeMarkerPaint = Paint().apply {
        color = Color.parseColor("#FF453A")
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.BUTT
        isAntiAlias = true
    }

    private val awakeMarkerBackingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#AA0A0E17")
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.BUTT
    }

    private val grogginessArcPaint = Paint().apply {
        color = Color.parseColor("#6094A3B8")
        style = Paint.Style.FILL
        isAntiAlias = true
    }

    private val windDownArcPaint = Paint().apply {
        color = Color.parseColor("#604F46A8")
        style = Paint.Style.FILL
        isAntiAlias = true
    }

    private val handPaint = Paint().apply {
        color = Color.parseColor("#FF9F1C")
        style = Paint.Style.FILL
        isAntiAlias = true
    }

    private val handShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#48000000")
        style = Paint.Style.FILL
    }

    private val sunPaint = Paint().apply {
        color = Color.parseColor("#FFD700")
        style = Paint.Style.FILL
        isAntiAlias = true
    }

    private val sunOutlinePaint = Paint().apply {
        color = Color.parseColor("#FFA500")
        style = Paint.Style.STROKE
        strokeWidth = 2f
        isAntiAlias = true
    }

    private val sunGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val orbitTrackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1CFFFFFF")
        style = Paint.Style.STROKE
    }

    private val moonLitPaint = Paint().apply {
        color = Color.parseColor("#EEF2F7")
        style = Paint.Style.FILL
        isAntiAlias = true
    }

    private val moonShadowPaint = Paint().apply {
        color = Color.parseColor("#1C2436")
        style = Paint.Style.FILL
        isAntiAlias = true
    }

    private val moonRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#4564748B")
        style = Paint.Style.STROKE
    }

    private val eventColors = listOf(
        "#FF6B6B", "#2EC4B6", "#4D96FF", "#F59E0B", "#A855F7", "#10B981",
        "#EC4899", "#0EA5E9", "#F97316", "#6366F1", "#14B8A6", "#EAB308",
        "#8B5CF6", "#22C55E", "#FB7185", "#38BDF8"
    )

    private val eventOutlinePaint = Paint().apply {
        color = Color.parseColor("#660A101E")
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        isAntiAlias = true
    }

    private val eventPaint = Paint().apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        isAntiAlias = true
    }

    private val stageCurvePaint = Paint().apply {
        style = Paint.Style.STROKE
        isAntiAlias = true
        strokeCap = Paint.Cap.ROUND
    }

    private val energyCurvePaint = Paint().apply {
        style = Paint.Style.STROKE
        strokeWidth = 8f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        isAntiAlias = true
    }

    private val energyBackingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#520A101E")
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val solarCirclePaint = Paint().apply {
        style = Paint.Style.FILL
        isAntiAlias = true
    }

    private val solarRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#5594A3B8")
        style = Paint.Style.STROKE
    }

    private val lifeCalendarRenderer = com.example.a24_hr_clock.logic.LifeCalendarRenderer()

    private var lastSleepSavedAt = 0L

    fun draw(
        canvas: Canvas,
        width: Int,
        height: Int,
        now: Calendar,
        sunriseHour: Double,
        sunsetHour: Double,
        sleepLogs: List<com.example.a24_hr_clock.logic.SleepLogEntry> = emptyList(),
        sunRad: Double,
        moonRad: Double,
        moonPhaseValue: Double,
        sunElevation: Double,
        solarIrradiance: Int,
        sleepDebt: Double,
        bathyphaseHour: Double?,
        calendarEvents: List<com.example.a24_hr_clock.logic.CalendarEvent> = emptyList(),
        showNumbers: Boolean = true,
        showSleep: Boolean = true,
        sleepOpacity: Float = 1f,
        sleepSavedAt: Long = 0,
        showSunMoon: Boolean = true,
        showHorizonBloom: Boolean = true,
        showSleepDebtText: Boolean = true,
        showEnergy: Boolean = false,
        showSleepStages: Boolean = false,
        showCalendar: Boolean = true,
        smallTopRight: Boolean = false,
        showLifeCalendar: Boolean = false,
        showTotalBedtime: Boolean = true,
        showAwakeMoments: Boolean = true,
        showEnergyPct: Boolean = false,
        normalizeEnergy: Boolean = true,
        includeNaps: Boolean = true,
        tauWake: Double = 23.0,
        tauSleep: Double = 4.0,
        tauInertia: Double = 1.5,
        debtFactor: Double = 1.0,
        circadianOffset: Double = 12.0,
        useBathyphase: Boolean = true,
        bedtimeGoal: Double = 9.75,
        showManualWake: Boolean = false,
        manualWakeTime: String = "09:00",
        showWakeSunriseInfo: Boolean = true,
        showTimezoneMap: Boolean = false,
        userLatitude: Double? = null,
        userLongitude: Double? = null,
        showBathyphase: Boolean = false,
        showAcrophase: Boolean = false,
        showGrogginess: Boolean = false,
        showWindDown: Boolean = false,
        showBedtimeCountdown: Boolean = false,
        isPreview: Boolean = false,
        previewIsLockScreen: Boolean = false,
        modelSettings: ModelSettings? = null,
        topInsetPx: Float = 150f,
        sideInsetPx: Float = 80f,
        dialMarginPx: Float = 150f,
        plannedTasks: List<PlannedTask> = emptyList(),
        showTasks: Boolean = true,
        centerDial: Boolean = false
    ) {
        // Clear background to OLED black
        canvas.drawColor(Color.BLACK)
        lastCountdownDrawResult = null

        if (showLifeCalendar) {
            lifeCalendarRenderer.draw(canvas, width, height)
        }

        val dial = ClockDial.create(width, height, smallTopRight, topInsetPx, sideInsetPx, dialMarginPx, centerDial)
        val (centerX, centerY, radius) = dial

        if (radius < 20) return

        // 1. Draw luminous porcelain daylight dial surface
        backgroundPaint.shader = RadialGradient(
            centerX, centerY - radius * 0.14f, radius * 1.18f,
            intArrayOf(
                Color.parseColor("#FAF8F3"),
                Color.parseColor("#EFECE4"),
                Color.parseColor("#DFDBD0")
            ),
            floatArrayOf(0f, 0.72f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(centerX, centerY, radius, backgroundPaint)

        // Identify Active Sleep Date Logs (Today or Fallback)
        val todayStr = java.time.LocalDate.now().toString()
        var activeLogs = sleepLogs.filter { it.dateOfSleep == todayStr }
        if (activeLogs.isEmpty()) {
            val lastLog = sleepLogs.maxByOrNull { it.dateOfSleep }
            if (lastLog != null) {
                activeLogs = sleepLogs.filter { it.dateOfSleep == lastLog.dateOfSleep }
            }
        }

        // 2. Draw Night Shading + Atmospheric Twilight Horizon
        drawNightShading(canvas, centerX, centerY, radius, sunriseHour, sunsetHour)

        // 2.5 Subtle architectural dial guide rings (chapter ring & mid-dial reference)
        dialGuidePaint.color = Color.parseColor("#248899B0")
        dialGuidePaint.strokeWidth = max(1f, radius * 0.0035f)
        canvas.drawCircle(centerX, centerY, radius * 0.85f, dialGuidePaint)
        dialGuidePaint.color = Color.parseColor("#168899B0")
        canvas.drawCircle(centerX, centerY, radius * 0.50f, dialGuidePaint)

        // 3. Draw Sleep Arc
        if (showSleep && activeLogs.isNotEmpty()) {
            drawSleepArcs(canvas, centerX, centerY, radius, activeLogs, includeNaps, showTotalBedtime, showAwakeMoments, sleepOpacity)
            if (sleepSavedAt > 0 && sleepSavedAt != lastSleepSavedAt) {
                lastSleepSavedAt = sleepSavedAt
                android.util.Log.i("SleepRender", "savedAt=$sleepSavedAt drawLatencyMs=${System.currentTimeMillis() - sleepSavedAt}")
            }
        }

        if (showSleepStages && showTotalBedtime) {
            drawSleepStageCurve(canvas, centerX, centerY, radius, activeLogs, includeNaps, sleepOpacity)
        }

        // 3.5 Draw Wind-down Arc (90 min before asleep)
        if (showWindDown && activeLogs.isNotEmpty()) {
            drawWindDownArc(canvas, centerX, centerY, radius, activeLogs, showTotalBedtime)
        }

        // 3.6 Draw Grogginess Arc
        if (showGrogginess && activeLogs.isNotEmpty()) {
            drawGrogginessArc(canvas, centerX, centerY, radius, activeLogs)
        }

        // 4. Draw Calendar Events
        if (showCalendar) {
            drawCalendarEvents(canvas, centerX, centerY, radius, calendarEvents)
        }

        // 5. Draw Energy Curve
        val mainSleep = activeLogs.find { it.isMainSleep }
        val sleepEfficiency = mainSleep?.let {
            if (it.timeInBed > 0) it.minutesAsleep.toDouble() / it.timeInBed else 0.92
        } ?: 0.92
        val mainWakeDateTime = mainSleep?.let { parseSleepDateTime(it.endTime) }
        val wakeHour: Double? = mainWakeDateTime?.let {
            it.hour + it.minute / 60.0 + it.second / 3600.0
        }
        val sleepContext = EnergyCalculator.buildSleepModelContext(activeLogs, includeNaps)
        val mainSleepDuration = sleepContext.mainSleepDuration ?: 0.0

        var manualWakeHour: Double? = null
        if (showManualWake) {
            val parts = manualWakeTime.split(":")
            if (parts.size == 2) {
                val h = parts[0].toDoubleOrNull()
                val m = parts[1].toDoubleOrNull()
                if (h != null && m != null) {
                    manualWakeHour = h + m / 60.0
                }
            }
        }

        if (showEnergy && wakeHour != null && sleepContext.available) {
            drawEnergyCurve(
                canvas, centerX, centerY, radius, wakeHour, sleepDebt, mainSleepDuration,
                bathyphaseHour, tauWake, tauSleep, tauInertia, debtFactor, circadianOffset, useBathyphase, normalizeEnergy, bedtimeGoal,
                modelSettings, sleepEfficiency, sleepContext
            )
        }

        // 6. Draw precision brushed titanium bezel & subtle crystal edge
        drawDialBezel(canvas, centerX, centerY, radius)

        // 6.5 Draw Wake Indicator
        if (showManualWake && manualWakeHour != null) {
            drawWakeIndicator(canvas, centerX, centerY, radius, manualWakeHour)
        }

        // 7. Draw Solar Circle
        drawSolarCircle(canvas, centerX, centerY, radius, solarIrradiance)

        // 8. Draw Sleep Debt Text
        if (showSleepDebtText) {
            drawSleepDebtText(canvas, centerX, centerY, radius, sleepDebt)
        }

        // 9. Draw 24-Hour Precision Ticks and Numbers
        val tickOuterR = radius * 0.968f
        for (h in 0 until 24) {
            val angleDegrees = (h - 18) * 15.0
            val rad = Math.toRadians(angleDegrees)
            val cosR = cos(rad).toFloat()
            val sinR = sin(rad).toFloat()

            val isCardinal = h % 6 == 0
            val isEven = h % 2 == 0
            val tickLen = when {
                isCardinal -> radius * 0.112f
                isEven -> radius * 0.068f
                else -> radius * 0.036f
            }
            tickPaint.strokeWidth = when {
                isCardinal -> max(2.4f, radius * 0.014f)
                isEven -> max(1.5f, radius * 0.0085f)
                else -> max(1.0f, radius * 0.0048f)
            }

            // Determine if the tick is in the nighttime region
            val isNightTick = if (sunsetHour > sunriseHour) {
                h >= sunsetHour || h < sunriseHour
            } else {
                h >= sunsetHour && h < sunriseHour
            }

            tickPaint.color = if (isNightTick) Color.parseColor("#E8EEF7") else Color.parseColor("#1F2937")
            tickPaint.alpha = when {
                isCardinal -> 245
                isEven -> 205
                else -> 125
            }

            val x1 = centerX + (tickOuterR - tickLen) * cosR
            val y1 = centerY + (tickOuterR - tickLen) * sinR
            val x2 = centerX + tickOuterR * cosR
            val y2 = centerY + tickOuterR * sinR
            canvas.drawLine(x1, y1, x2, y2, tickPaint)

            if (showNumbers && isEven) {
                val textRadius = radius * 0.74f
                val tx = centerX + textRadius * cosR
                val ty = centerY + textRadius * sinR
                val displayNum = if (h % 12 == 0) 12 else h % 12
                textPaint.typeface = if (isCardinal) boldTypeface else mediumTypeface
                textPaint.textSize = if (isCardinal) radius * 0.084f else radius * 0.068f
                textPaint.color = if (isNightTick) Color.parseColor("#EEF2F8") else Color.parseColor("#1E2430")
                textPaint.alpha = if (isCardinal) 245 else 195
                val baseline = ty - (textPaint.descent() + textPaint.ascent()) / 2f
                canvas.drawText(displayNum.toString(), tx, baseline, textPaint)
            }
        }
        textPaint.alpha = 255
        tickPaint.alpha = 255

        // 9.5 Draw Bathyphase Indicator
        if (showBathyphase && bathyphaseHour != null) {
            drawBathyphaseIndicator(canvas, centerX, centerY, radius, bathyphaseHour)
        }

        // 9.6 Draw Acrophase Indicator
        var peakHourToday: Double? = null

        if (wakeHour != null && sleepContext.available) {
            var peakEnergyToday = -Double.MAX_VALUE
            for (i in 0..144) {
                val h = (i.toDouble() / 144) * 24.0

                // Today's curve (with debt and actual sleep)
                val eToday = energyAt(
                    h, wakeHour, sleepDebt, mainSleepDuration, bathyphaseHour,
                    modelSettings, tauWake, tauSleep, tauInertia, debtFactor, circadianOffset,
                    useBathyphase, sleepEfficiency, sleepContext
                ).value ?: continue
                if (eToday > peakEnergyToday) {
                    peakEnergyToday = eToday
                    peakHourToday = h
                }
            }

            if (showAcrophase && peakHourToday != null) {
                drawAcrophaseIndicator(canvas, centerX, centerY, radius, peakHourToday)
            }
        }

        // 10. Draw Sun and Moon
        if (showSunMoon) {
            drawSunAndMoon(canvas, centerX, centerY, radius, sunRad, moonRad, moonPhaseValue, sunElevation, showHorizonBloom)
        }

        // Tasks cover the clock, sleep, wind-down and grogginess, but the now hand stays above them.
        if (showTasks) drawTaskWedges(canvas, dial, plannedTasks)

        // 11. Draw Tapered Horological Clock Hand
        val hour = now.get(Calendar.HOUR_OF_DAY)
        val minute = now.get(Calendar.MINUTE)
        val second = now.get(Calendar.SECOND)
        val exactHour = hour + minute / 60.0 + second / 3600.0

        val handAngle = (exactHour - 18.0) * 15.0
        val handRad = Math.toRadians(handAngle)
        drawClockHand(canvas, centerX, centerY, radius, handAngle.toFloat())

        if (showEnergyPct && wakeHour != null && sleepContext.available) {
            drawEnergyPct(
                canvas, centerX, centerY, radius, exactHour, handRad, wakeHour,
                sleepDebt, mainSleepDuration, bathyphaseHour, tauWake, tauSleep,
                tauInertia, debtFactor, circadianOffset, useBathyphase,
                modelSettings, sleepEfficiency, sleepContext,
                avoidAngles = if (showSunMoon && (sunRad != 0.0 || moonRad != 0.0)) listOf(sunRad, moonRad) else emptyList()
            )
        }

        // 11.5 Timezone equirectangular map — fixed lock-screen (large centered) anchor
        // so home/lock and smallTopRight on/off share the same map position.
        if (wakeHour != null && showTimezoneMap) {
            drawTimezoneMap(
                canvas, width, height, wakeHour, sunriseHour,
                userLatitude, userLongitude, dialMarginPx
            )
        }

        // 11.6 Draw Wake-Sunrise Info
        if (wakeHour != null && showWakeSunriseInfo) {
            drawWakeSunriseInfo(canvas, height, wakeHour, sunriseHour, sunsetHour, smallTopRight)
        }

        // 11.7 Draw Bedtime Countdown (home: right-justified left of small clock; lock: top-right)
        if (showBedtimeCountdown) {
            val bedtimeMillis = com.example.a24_hr_clock.logic.BedtimeNotificationManager.resolveBedtimeMillis(sleepLogs)
            lastCountdownDrawResult = drawBedtimeCountdown(
                canvas, width, height, bedtimeMillis, smallTopRight,
                clockCenterX = centerX, clockCenterY = centerY, clockRadius = radius
            )
        }

        // 12. Draw Preview Overlay
        if (isPreview) {
            val text = if (previewIsLockScreen) "Previewing: Lock Screen (Tap to toggle)" else "Previewing: Home Screen (Tap to toggle)"
            textPaint.typeface = mediumTypeface
            textPaint.textSize = 36f
            textPaint.color = Color.parseColor("#F1F5F9")
            val textWidth = textPaint.measureText(text)
            val padH = 28f
            val padV = 16f
            val pillCenterY = topInsetPx
            val rect = RectF(
                centerX - textWidth / 2f - padH,
                pillCenterY - textPaint.textSize * 0.65f - padV,
                centerX + textWidth / 2f + padH,
                pillCenterY + textPaint.textSize * 0.65f + padV
            )
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#CC0D1321")
                style = Paint.Style.FILL
            }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#33FFFFFF")
                style = Paint.Style.STROKE
                strokeWidth = 1.5f
            }
            val cornerR = rect.height() / 2f
            canvas.drawRoundRect(rect, cornerR, cornerR, bgPaint)
            canvas.drawRoundRect(rect, cornerR, cornerR, borderPaint)

            val textY = pillCenterY - (textPaint.descent() + textPaint.ascent()) / 2f
            canvas.drawText(text, centerX, textY, textPaint)
        }
    }

    private fun drawDialBezel(canvas: Canvas, cx: Float, cy: Float, radius: Float) {
        val bezelWidth = max(2.5f, radius * 0.015f)
        faceOutlinePaint.strokeWidth = bezelWidth

        // Subtle outer ambient separation ring on OLED black
        val outerHalo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2A4A6382")
            style = Paint.Style.STROKE
            strokeWidth = max(2f, radius * 0.012f)
        }
        canvas.drawCircle(cx, cy, radius + bezelWidth * 0.65f, outerHalo)

        // Brushed dark titanium metallic bezel
        faceOutlinePaint.shader = LinearGradient(
            cx - radius, cy - radius, cx + radius, cy + radius,
            intArrayOf(
                Color.parseColor("#738199"),
                Color.parseColor("#2A3345"),
                Color.parseColor("#546178")
            ),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, radius, faceOutlinePaint)
        faceOutlinePaint.shader = null

        // Crisp inner crystal specular hairline
        val innerHighlight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = max(1f, radius * 0.004f)
            shader = LinearGradient(
                cx - radius, cy - radius, cx + radius, cy + radius,
                Color.parseColor("#44FFFFFF"),
                Color.parseColor("#10000000"),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(cx, cy, radius - bezelWidth * 0.7f, innerHighlight)
    }

    private fun drawClockHand(canvas: Canvas, cx: Float, cy: Float, radius: Float, angleDegrees: Float) {
        val tailLen = radius * 0.14f
        val tipLen = radius * 0.985f
        val headBaseLen = radius * 0.855f
        val tailHalfW = max(2.4f, radius * 0.014f)
        val pivotHalfW = max(3.2f, radius * 0.018f)
        val neckHalfW = max(1.6f, radius * 0.009f)
        val headHalfW = max(4.2f, radius * 0.028f)

        val handPath = Path().apply {
            moveTo(-tailLen, -tailHalfW)
            lineTo(0f, -pivotHalfW)
            lineTo(headBaseLen, -neckHalfW)
            lineTo(headBaseLen - radius * 0.018f, -headHalfW)
            lineTo(tipLen, 0f)
            lineTo(headBaseLen - radius * 0.018f, headHalfW)
            lineTo(headBaseLen, neckHalfW)
            lineTo(0f, pivotHalfW)
            lineTo(-tailLen, tailHalfW)
            close()
        }

        // Soft cast shadow for 3D depth over all dial layers
        val shadowOffset = max(1.5f, radius * 0.009f)
        canvas.save()
        canvas.translate(cx + shadowOffset, cy + shadowOffset * 1.3f)
        canvas.rotate(angleDegrees)
        canvas.drawPath(handPath, handShadowPaint)
        canvas.restore()

        // Solid opaque #FF9F1C amber needle + spearhead
        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(angleDegrees)
        handPaint.color = Color.parseColor("#FF9F1C")
        handPaint.style = Paint.Style.FILL
        canvas.drawPath(handPath, handPaint)
        canvas.restore()

        // Precision center pinion cap
        val outerCapR = max(5.5f, radius * 0.030f)
        val innerCapR = max(2.8f, radius * 0.015f)
        val jewelR = max(1.1f, radius * 0.006f)

        canvas.drawCircle(cx + shadowOffset * 0.5f, cy + shadowOffset * 0.7f, outerCapR, handShadowPaint)
        canvas.drawCircle(cx, cy, outerCapR, handPaint)

        val hubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#131926")
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx, cy, innerCapR, hubPaint)

        hubPaint.color = Color.parseColor("#FFF3DC")
        canvas.drawCircle(cx, cy, jewelR, hubPaint)
    }

    private fun drawTimezoneMap(
        canvas: Canvas,
        width: Int,
        height: Int,
        wakeHour: Double,
        sunriseHour: Double,
        userLatitude: Double?,
        userLongitude: Double?,
        dialMarginPx: Float
    ) {
        val bitmap = timezoneMapBitmap ?: return

        // Anchor to the large centered clock layout (lock default), not the active dial.
        val clockRadius = min(width, height) / 2f - dialMarginPx
        if (clockRadius < 20f) return
        val moonDiameter = max(12f, clockRadius / 7f)
        val clockCenterY = height / 2f - (1.75f * moonDiameter)

        val sidePad = 40f
        val maxMapHeight = height * 0.28f
        // Clear the sun/moon orbit (radius + icon + padding) so icons sit above the map.
        val iconSize = max(12f, clockRadius / 7f)
        val orbitOuter = clockRadius + iconSize + 20f + iconSize / 1.6f
        val mapTop = clockCenterY + orbitOuter + 16f
        val availBottom = height - 36f
        if (mapTop >= availBottom - 40f) return

        val availHeight = (availBottom - mapTop).coerceAtMost(maxMapHeight).coerceAtLeast(40f)
        val availWidth = (width - sidePad * 2).coerceAtLeast(80f)

        val bmpW = bitmap.width.toFloat()
        val bmpH = bitmap.height.toFloat()
        val scale = min(availWidth / bmpW, availHeight / bmpH)
        val drawW = bmpW * scale
        val drawH = bmpH * scale
        val left = (width - drawW) / 2f
        val top = mapTop

        val dst = RectF(left, top, left + drawW, top + drawH)
        val cardPad = 8f
        val cardRect = RectF(left - cardPad, top - cardPad, left + drawW + cardPad, top + drawH + cardPad)
        val cornerR = 16f

        canvas.drawRoundRect(cardRect, cornerR, cornerR, mapCardFillPaint)

        canvas.save()
        val clipPath = Path().apply { addRoundRect(cardRect, cornerR, cornerR, Path.Direction.CW) }
        canvas.clipPath(clipPath)
        canvas.drawBitmap(bitmap, null, dst, mapPaint)

        val offsetHours = TimeZoneUtils.correlatedTimezoneOffsetHoursPrecise(wakeHour, sunriseHour)
        val lon = TimeZoneUtils.longitudeForUtcOffsetHours(offsetHours)
        val meridianX = left + ((lon + 180.0) / 360.0).toFloat() * drawW
        val meridianW = max(2.5f, drawW * 0.0035f)
        meridianGlowPaint.strokeWidth = meridianW * 3.2f
        canvas.drawLine(meridianX, top - cardPad, meridianX, top + drawH + cardPad, meridianGlowPaint)
        meridianPaint.strokeWidth = meridianW
        canvas.drawLine(meridianX, top - cardPad, meridianX, top + drawH + cardPad, meridianPaint)

        if (userLatitude != null && userLongitude != null) {
            val (dotX, dotY) = latLonToMapPoint(userLatitude, userLongitude, left, top, drawW, drawH)
            val dotR = max(2.5f, min(drawW, drawH) * 0.0045f)
            canvas.drawCircle(dotX, dotY, dotR * 2.6f, locationHaloPaint)
            locationDotPaint.color = Color.argb(255, 255, 255, 255)
            locationDotPaint.alpha = 255
            canvas.drawCircle(dotX, dotY, dotR, locationDotPaint)
        }
        canvas.restore()

        canvas.drawRoundRect(cardRect, cornerR, cornerR, mapCardBorderPaint)
    }

    /** Map lon/lat onto the drawn equirectangular bitmap (lon −180…180, lat −90…90). */
    private fun latLonToMapPoint(
        lat: Double,
        lon: Double,
        left: Float,
        top: Float,
        drawW: Float,
        drawH: Float
    ): Pair<Float, Float> {
        var wrappedLon = lon
        while (wrappedLon > 180.0) wrappedLon -= 360.0
        while (wrappedLon < -180.0) wrappedLon += 360.0
        val clampedLat = lat.coerceIn(-90.0, 90.0)
        val x = left + ((wrappedLon + 180.0) / 360.0).toFloat() * drawW
        val y = top + ((90.0 - clampedLat) / 180.0).toFloat() * drawH
        return x to y
    }

    private fun drawEnergyPct(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        exactHour: Double,
        handRad: Double,
        wakeHour: Double,
        sleepDebt: Double,
        sleepDuration: Double,
        bathyphaseHour: Double?,
        tauWake: Double,
        tauSleep: Double,
        tauInertia: Double,
        debtFactor: Double,
        circadianOffset: Double,
        useBathyphase: Boolean,
        modelSettings: ModelSettings?,
        sleepEfficiency: Double,
        sleepContext: SleepModelContext,
        avoidAngles: List<Double> = emptyList()
    ) {
        val currentE = energyAt(
            exactHour, wakeHour, sleepDebt, sleepDuration, bathyphaseHour,
            modelSettings, tauWake, tauSleep, tauInertia, debtFactor, circadianOffset,
            useBathyphase, sleepEfficiency, sleepContext
        ).value ?: return

        val pct = (currentE * 100).roundToInt().coerceIn(0, 100)
        val label = "${pct}%"
        val energyColor = interpolateEnergyColor(currentE)

        // Sidestep slightly along the rim if the sun or moon sits right on the hand ray
        var drawRad = handRad
        val minClearance = 0.28
        for (bodyRad in avoidAngles) {
            val delta = atan2(sin(drawRad - bodyRad), cos(drawRad - bodyRad))
            if (abs(delta) < minClearance) {
                val sign = if (delta >= 0.0) 1.0 else -1.0
                drawRad = bodyRad + sign * minClearance
            }
        }

        val textRadius = radius + max(34f, radius * 0.16f)
        val tx = cx + textRadius * cos(drawRad).toFloat()
        val ty = cy + textRadius * sin(drawRad).toFloat()

        textPaint.typeface = boldTypeface
        textPaint.textSize = max(18f, radius * 0.082f)
        val textW = textPaint.measureText(label)
        val padH = textPaint.textSize * 0.45f
        val padV = textPaint.textSize * 0.28f
        val pillRect = RectF(
            tx - textW / 2f - padH,
            ty - textPaint.textSize * 0.55f - padV,
            tx + textW / 2f + padH,
            ty + textPaint.textSize * 0.55f + padV
        )
        val pillFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D90C1220")
            style = Paint.Style.FILL
        }
        val pillBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = energyColor
            alpha = 140
            style = Paint.Style.STROKE
            strokeWidth = max(1.2f, radius * 0.0045f)
        }
        val cornerR = pillRect.height() / 2f
        canvas.drawRoundRect(pillRect, cornerR, cornerR, pillFill)
        canvas.drawRoundRect(pillRect, cornerR, cornerR, pillBorder)

        textPaint.color = energyColor
        val baseline = ty - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(label, tx, baseline, textPaint)
    }

    private fun drawCalendarEvents(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        events: List<com.example.a24_hr_clock.logic.CalendarEvent>
    ) {
        val margin = radius * 0.145f
        val rArc = radius - margin
        val strokeWidth = max(5.5f, radius * 0.088f)
        val rect = RectF(cx - rArc, cy - rArc, cx + rArc, cy + rArc)

        eventOutlinePaint.strokeWidth = strokeWidth + max(2f, radius * 0.009f)
        eventPaint.strokeWidth = strokeWidth

        events.forEachIndexed { i, event ->
            if (event.isAllDay) return@forEachIndexed

            val duration = if (event.endHour >= event.startHour) event.endHour - event.startHour else (event.endHour + 24.0) - event.startHour
            if (duration < 0.05) return@forEachIndexed

            val rawStart = (event.startHour - 18.0) * 15.0
            val rawSweep = duration * 15.0
            // Slight visual breathing gap when back-to-back events have room for rounded pill caps
            val inset = if (rawSweep > 4.0) 0.55 else 0.0
            val startAngle = (rawStart + inset).toFloat()
            val sweepAngle = (rawSweep - inset * 2.0).coerceAtLeast(0.5).toFloat()
            val cap = if (rawSweep > 3.0) Paint.Cap.ROUND else Paint.Cap.BUTT
            eventOutlinePaint.strokeCap = cap
            eventPaint.strokeCap = cap

            // Subtle dark outline for contrast over ivory day face
            canvas.drawArc(rect, startAngle, sweepAngle, false, eventOutlinePaint)

            // Curated modern color fill
            val colorStr = eventColors[i % eventColors.size]
            eventPaint.color = Color.parseColor(colorStr)
            eventPaint.alpha = 235
            canvas.drawArc(rect, startAngle, sweepAngle, false, eventPaint)
        }
    }

    private fun drawTaskWedges(canvas: Canvas, dial: ClockDial, tasks: List<PlannedTask>) {
        val bounds = RectF(dial.centerX - dial.radius, dial.centerY - dial.radius,
            dial.centerX + dial.radius, dial.centerY + dial.radius)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = max(1.6f, dial.radius * 0.006f)
        }
        for (task in tasks.filter { it.isValid }) {
            val rgb = task.color and 0x00FFFFFF
            val innerColor = (0x72 shl 24) or rgb
            val outerColor = (0xB8 shl 24) or rgb
            fill.shader = RadialGradient(
                dial.centerX, dial.centerY, dial.radius,
                intArrayOf(innerColor, outerColor),
                floatArrayOf(0.16f, 1f),
                Shader.TileMode.CLAMP
            )
            edge.color = task.color
            edge.alpha = 235
            val startAngle = task.startMinute / 4f - 270f
            val sweep = task.durationMinutes / 4f
            // useCenter pins both radial edges to the clock's center.
            canvas.drawArc(bounds, startAngle, sweep, true, fill)
            canvas.drawArc(bounds, startAngle, sweep, true, edge)
        }
    }

    private fun drawSolarCircle(canvas: Canvas, cx: Float, cy: Float, radius: Float, brightness: Int) {
        val circleR = radius * (2f / 13f)
        val b = brightness.coerceIn(0, 255)
        val hiR = (b + 26).coerceAtMost(255)
        val hiG = (b + 22).coerceAtMost(255)
        val hiB = (b + 14).coerceAtMost(255)
        val loR = (b * 0.72f + 10f).toInt().coerceIn(8, 255)
        val loG = (b * 0.74f + 12f).toInt().coerceIn(10, 255)
        val loB = (b * 0.80f + 18f).toInt().coerceIn(14, 255)

        solarCirclePaint.shader = RadialGradient(
            cx - circleR * 0.25f, cy - circleR * 0.25f, circleR * 1.25f,
            intArrayOf(Color.rgb(hiR, hiG, hiB), Color.rgb(b, b, b), Color.rgb(loR, loG, loB)),
            floatArrayOf(0f, 0.58f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, circleR, solarCirclePaint)
        solarCirclePaint.shader = null

        solarRimPaint.strokeWidth = max(1.4f, radius * 0.005f)
        canvas.drawCircle(cx, cy, circleR, solarRimPaint)
    }

    private fun drawEnergyCurve(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        wakeHour: Double,
        sleepDebt: Double,
        sleepDuration: Double,
        bathyphaseHour: Double?,
        tauWake: Double,
        tauSleep: Double,
        tauInertia: Double,
        debtFactor: Double,
        circadianOffset: Double,
        useBathyphase: Boolean,
        normalize: Boolean,
        bedtimeGoal: Double,
        modelSettings: ModelSettings?,
        sleepEfficiency: Double,
        sleepContext: SleepModelContext
    ) {
        val sampledSegments = EnergyCalculator.awakeClockSegments(
            sleepContext.allSleepIntervals
        ).mapNotNull { segment ->
            val length = segment.endHour - segment.startHour
            if (length <= 1e-9) return@mapNotNull null
            val pointCount = max(2, ceil(length / (24.0 / 144.0)).toInt() + 1)
            val awakeEnd = Math.nextAfter(segment.endHour, segment.startHour)
            val samples = mutableListOf<Pair<Double, Double>>()
            for (pointIndex in 0 until pointCount) {
                val fraction = pointIndex.toDouble() / (pointCount - 1)
                val hour = (
                    segment.startHour + (awakeEnd - segment.startHour) * fraction
                    ).mod(24.0)
                val energy = energyAt(
                    hour, wakeHour, sleepDebt, sleepDuration, bathyphaseHour,
                    modelSettings, tauWake, tauSleep, tauInertia, debtFactor,
                    circadianOffset, useBathyphase, sleepEfficiency, sleepContext
                ).value ?: continue
                samples.add(hour to energy)
            }
            samples.takeIf { it.size >= 2 }
        }
        val levels = sampledSegments.flatten().map { it.second }
        val awakeRange = EnergyCalculator.awakeEnergyRange(levels) ?: return
        val eMin = awakeRange.minimum
        val eMax = awakeRange.maximum
        val eRange = eMax - eMin

        val coreWidth = max(3.5f, radius * 0.019f)
        energyCurvePaint.strokeWidth = coreWidth
        energyBackingPaint.strokeWidth = coreWidth + max(3f, radius * 0.012f)

        // Precompute screen points for smooth backing + luminous foreground strokes
        val screenSegments = sampledSegments.map { samples ->
            samples.map { (hour, energy) ->
                val currentR = if (normalize && eRange > 0.01) {
                    (0.10 + 0.80 * ((energy - eMin) / eRange)) * radius
                } else {
                    energy.coerceIn(0.0, 1.0) * (radius * 0.95)
                }
                val angleDegrees = (hour - 18.0) * 15.0
                val rad = Math.toRadians(angleDegrees)
                val px = cx + currentR.toFloat() * cos(rad).toFloat()
                val py = cy + currentR.toFloat() * sin(rad).toFloat()
                Triple(px, py, energy)
            }
        }

        // Pass 1: Subtle dark contrast backing so curve stays crisp over ivory daylight face
        for (pts in screenSegments) {
            val backingPath = Path()
            pts.forEachIndexed { idx, (px, py, _) ->
                if (idx == 0) backingPath.moveTo(px, py) else backingPath.lineTo(px, py)
            }
            canvas.drawPath(backingPath, energyBackingPaint)
        }

        // Pass 2: Luminous perceptually-graduated energy stroke
        for (pts in screenSegments) {
            var previous: Pair<Float, Float>? = null
            for ((px, py, energy) in pts) {
                previous?.let { (lastX, lastY) ->
                    energyCurvePaint.color = interpolateEnergyColor(energy)
                    canvas.drawLine(lastX, lastY, px, py, energyCurvePaint)
                }
                previous = px to py
            }
        }
    }

    private fun interpolateEnergyColor(energy: Double): Int {
        val v = energy.coerceIn(0.0, 1.0)
        val r = (0 * (1 - v) + 255 * v).toInt()
        val g = (210 * (1 - v) + 75 * v).toInt()
        val b = (255 * (1 - v) + 43 * v).toInt()
        return Color.rgb(r, g, b)
    }

    /** Result of drawing or laying out the bedtime countdown overlay. */
    data class CountdownDrawResult(
        /** Axis-aligned bounds of the current countdown stack (content, not including prior frame). */
        val contentDirty: Rect,
        val isOverdue: Boolean,
        /** True when [contentDirty] overlaps the clock face — partial black clears are unsafe. */
        val intersectsClock: Boolean
    )

    /**
     * Layout + draw bedtime countdown. Returns dirty bounds for partial (1 Hz) updates.
     * When [clearRect] is non-null, fills that rect with black before drawing (dirty-rect path).
     */
    fun drawBedtimeCountdown(
        canvas: Canvas,
        width: Int,
        height: Int,
        bedtimeMillis: Long,
        smallTopRight: Boolean,
        clockCenterX: Float,
        clockCenterY: Float,
        clockRadius: Float,
        clearRect: Rect? = null
    ): CountdownDrawResult {
        val layout = layoutBedtimeCountdown(
            width, height, bedtimeMillis, smallTopRight,
            clockCenterX, clockCenterY, clockRadius
        )
        if (clearRect != null) {
            canvas.drawRect(clearRect, countdownClearPaint)
        }
        canvas.drawText("BEDTIME", layout.x, layout.labelBaseline, layout.labelPaint)
        canvas.drawText(layout.countdownStr, layout.x, layout.countdownBaseline, layout.countdownPaint)
        if (!layout.isOverdue) {
            canvas.drawText(layout.targetStr, layout.x, layout.targetBaseline, layout.targetPaint)
        }
        return CountdownDrawResult(layout.contentDirty, layout.isOverdue, layout.intersectsClock)
    }

    /** Measure countdown bounds without drawing (for dirty-rect lock planning). */
    fun measureBedtimeCountdown(
        width: Int,
        height: Int,
        bedtimeMillis: Long,
        smallTopRight: Boolean,
        clockCenterX: Float,
        clockCenterY: Float,
        clockRadius: Float
    ): CountdownDrawResult {
        val layout = layoutBedtimeCountdown(
            width, height, bedtimeMillis, smallTopRight,
            clockCenterX, clockCenterY, clockRadius
        )
        return CountdownDrawResult(layout.contentDirty, layout.isOverdue, layout.intersectsClock)
    }

    /** Whether a 1 Hz dirty-rect tick is useful (active countdown, not static overdue text). */
    fun isBedtimeCountdownTicking(bedtimeMillis: Long): Boolean {
        val now = System.currentTimeMillis()
        var targetMillis = bedtimeMillis
        if (now >= targetMillis) {
            targetMillis += 24L * 60L * 60L * 1000L
        }
        val lastBedtimeMillis = targetMillis - (24L * 60L * 60L * 1000L)
        return !(now >= lastBedtimeMillis && now < lastBedtimeMillis + (6L * 60L * 60L * 1000L))
    }

    private data class CountdownLayout(
        val x: Float,
        val labelBaseline: Float,
        val countdownBaseline: Float,
        val targetBaseline: Float,
        val countdownStr: String,
        val targetStr: String,
        val isOverdue: Boolean,
        val labelPaint: TextPaint,
        val countdownPaint: TextPaint,
        val targetPaint: TextPaint,
        val contentDirty: Rect,
        val intersectsClock: Boolean
    )

    private val countdownClearPaint = Paint().apply {
        color = Color.BLACK
        style = Paint.Style.FILL
    }

    private fun layoutBedtimeCountdown(
        width: Int,
        height: Int,
        bedtimeMillis: Long,
        smallTopRight: Boolean,
        clockCenterX: Float,
        clockCenterY: Float,
        clockRadius: Float
    ): CountdownLayout {
        val now = System.currentTimeMillis()
        var targetMillis = bedtimeMillis
        // Keep target in the future if it just passed during rendering.
        if (now >= targetMillis) {
            targetMillis += 24L * 60L * 60L * 1000L
        }

        val lastBedtimeMillis = targetMillis - (24L * 60L * 60L * 1000L)
        val isOverdue = now >= lastBedtimeMillis && now < lastBedtimeMillis + (6L * 60L * 60L * 1000L)
        val minutesRemaining = (targetMillis - now) / 60000.0

        val color = when {
            isOverdue -> Color.parseColor("#94A3B8")
            minutesRemaining > 90 -> Color.parseColor("#F8FAFC")
            else -> {
                val progress = ((90 - minutesRemaining) / 90.0).coerceIn(0.0, 1.0).toFloat()
                androidx.core.graphics.ColorUtils.blendARGB(
                    Color.parseColor("#F8FAFC"),
                    Color.parseColor("#D99B52"),
                    progress
                )
            }
        }

        val bedtime = java.time.LocalDateTime.ofInstant(
            java.time.Instant.ofEpochMilli(targetMillis),
            java.time.ZoneId.systemDefault()
        )
        val targetStr = bedtime.format(java.time.format.DateTimeFormatter.ofPattern("h:mm a", Locale.US))

        val countdownStr = if (isOverdue) {
            "GO TO BED!"
        } else {
            val totalSeconds = ((targetMillis - now) / 1000L).coerceAtLeast(0L)
            val hours = totalSeconds / 3600
            val minutes = (totalSeconds % 3600) / 60
            val seconds = totalSeconds % 60
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        }

        // Home (small clock top-right): right-justified clear of sun/moon orbit;
        // countdown glyph bottoms flush with the dial's outer circumference.
        // Lock (large centered clock): top-right, opposite the system clock.
        val paddingX = 48f
        val alignRight: Boolean
        val x: Float
        if (smallTopRight) {
            // Match drawSunAndMoon orbit so text stays left of sun/moon at any angle.
            val iconSize = max(12f, clockRadius / 7f)
            val orbitRadius = clockRadius + iconSize + 20f
            val celestialRadius = iconSize / 1.6f
            val leftmostCelestial = clockCenterX - orbitRadius - celestialRadius
            alignRight = true
            x = leftmostCelestial - 20f
        } else {
            alignRight = true
            x = width - paddingX
        }

        val labelPaint = TextPaint().apply {
            this.color = Color.parseColor("#8E9AAF")
            textSize = 28f
            letterSpacing = 0.14f
            textAlign = if (alignRight) Paint.Align.RIGHT else Paint.Align.LEFT
            typeface = mediumTypeface
            isAntiAlias = true
        }
        val countdownPaint = TextPaint().apply {
            this.color = color
            textSize = 62f
            fontFeatureSettings = "tnum"
            textAlign = if (alignRight) Paint.Align.RIGHT else Paint.Align.LEFT
            typeface = boldTypeface
            isAntiAlias = true
        }
        val targetPaint = TextPaint().apply {
            this.color = Color.parseColor("#B0BFD4")
            textSize = 34f
            textAlign = if (alignRight) Paint.Align.RIGHT else Paint.Align.LEFT
            typeface = regularTypeface
            isAntiAlias = true
        }

        val countdownBaseline: Float
        val labelBaseline: Float
        if (smallTopRight) {
            // Outer edge of the stroked circumference, then bottom-align via this string's bounds.
            val clockBottom = clockCenterY + clockRadius + faceOutlinePaint.strokeWidth / 2f
            val glyphBounds = Rect()
            countdownPaint.getTextBounds(countdownStr, 0, countdownStr.length, glyphBounds)
            countdownBaseline = clockBottom - glyphBounds.bottom
            val labelGap = 10f
            labelBaseline = countdownBaseline + countdownPaint.ascent() - labelGap - labelPaint.descent()
        } else {
            val topY = (height * 0.20f).coerceIn(260f, height * 0.40f)
            labelBaseline = topY
            countdownBaseline = topY + countdownPaint.textSize + 8f
        }
        val targetBaseline = countdownBaseline + targetPaint.textSize + 10f

        // Widen clear region for longest plausible countdown / overdue string so shrinking text
        // does not leave ghosts even before union with the previous frame.
        val measureCountdown = if (isOverdue) countdownStr else maxOf(
            countdownStr,
            "23:59:59",
            "GO TO BED!"
        )
        val measureTarget = if (isOverdue) "" else targetStr
        val labelWidth = labelPaint.measureText("BEDTIME")
        val countdownWidth = countdownPaint.measureText(measureCountdown)
        val targetWidth = if (measureTarget.isEmpty()) 0f else targetPaint.measureText(measureTarget)
        val stackWidth = maxOf(labelWidth, countdownWidth, targetWidth)

        val aaPad = 8
        val left: Int
        val right: Int
        if (alignRight) {
            right = (x + aaPad).toInt().coerceAtMost(width)
            left = (x - stackWidth - aaPad).toInt().coerceAtLeast(0)
        } else {
            left = (x - aaPad).toInt().coerceAtLeast(0)
            right = (x + stackWidth + aaPad).toInt().coerceAtMost(width)
        }

        val top = (labelBaseline + labelPaint.ascent() - aaPad).toInt().coerceAtLeast(0)
        val bottomY = if (isOverdue) {
            countdownBaseline + countdownPaint.descent()
        } else {
            targetBaseline + targetPaint.descent()
        }
        val bottom = (bottomY + aaPad).toInt().coerceAtMost(height)
        val contentDirty = Rect(left, top, right, bottom)

        val clockOuter = clockRadius + faceOutlinePaint.strokeWidth / 2f
        val intersectsClock = rectIntersectsCircle(
            contentDirty, clockCenterX, clockCenterY, clockOuter
        )

        return CountdownLayout(
            x = x,
            labelBaseline = labelBaseline,
            countdownBaseline = countdownBaseline,
            targetBaseline = targetBaseline,
            countdownStr = countdownStr,
            targetStr = targetStr,
            isOverdue = isOverdue,
            labelPaint = labelPaint,
            countdownPaint = countdownPaint,
            targetPaint = targetPaint,
            contentDirty = contentDirty,
            intersectsClock = intersectsClock
        )
    }

    private fun rectIntersectsCircle(rect: Rect, cx: Float, cy: Float, radius: Float): Boolean {
        val nearestX = cx.coerceIn(rect.left.toFloat(), rect.right.toFloat())
        val nearestY = cy.coerceIn(rect.top.toFloat(), rect.bottom.toFloat())
        val dx = nearestX - cx
        val dy = nearestY - cy
        return dx * dx + dy * dy <= radius * radius
    }

    private fun drawWakeSunriseInfo(
        canvas: Canvas,
        height: Int,
        wakeHour: Double,
        sunriseHour: Double,
        sunsetHour: Double,
        smallTopRight: Boolean
    ) {
        val offset = wakeHour - sunriseHour
        val prefix = if (offset > 0) "-" else "+"
        val offsetVal = String.format(Locale.US, "%s%.1f hrs", prefix, abs(offset))

        val timezoneOffset = TimeZoneUtils.correlatedTimezoneOffsetHours(wakeHour, sunriseHour)

        val utcZone = TimeZoneUtils.getUtcTimeZoneStringForOffset(timezoneOffset)
        val tzName = TimeZoneUtils.getTimeZoneNameForOffset(timezoneOffset)
        val tzVal = "$utcZone, '$tzName'"

        val timeFormatter = java.time.format.DateTimeFormatter.ofPattern("h:mm a", Locale.US)

        val sunriseH = sunriseHour.toInt()
        val sunriseM = ((sunriseHour - sunriseH) * 60).toInt()
        val sunriseTime = java.time.LocalTime.of(sunriseH % 24, sunriseM)
        val sunriseVal = sunriseTime.format(timeFormatter).lowercase()

        val sunsetH = sunsetHour.toInt()
        val sunsetM = ((sunsetHour - sunsetH) * 60).toInt()
        val sunsetTime = java.time.LocalTime.of(sunsetH % 24, sunsetM)
        val sunsetVal = sunsetTime.format(timeFormatter).lowercase()

        val location = TimeZoneUtils.getMostPopulousLocationForOffset(timezoneOffset)

        val labelPaint = TextPaint().apply {
            color = Color.parseColor("#8A99B3")
            textSize = 31f
            letterSpacing = 0.08f
            textAlign = Paint.Align.LEFT
            typeface = mediumTypeface
            isAntiAlias = true
        }
        val valuePaint = TextPaint().apply {
            color = Color.parseColor("#F1F5F9")
            textSize = 42f
            textAlign = Paint.Align.LEFT
            typeface = boldTypeface
            isAntiAlias = true
        }
        val cityPaint = TextPaint().apply {
            color = Color.parseColor("#B8C5D9")
            textSize = 35f
            textAlign = Paint.Align.LEFT
            typeface = regularTypeface
            isAntiAlias = true
        }

        val padding = 44f
        val barOffset = 18f
        val lineStep = valuePaint.textSize + 16f
        val x = padding + barOffset
        var y = height - padding

        if (smallTopRight) {
            y -= 5 * lineStep
        }

        val bottomY = y + valuePaint.descent()
        val topY = y - 4 * lineStep + valuePaint.ascent()

        // Subtle left accent hairline framing the telemetry block
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            strokeCap = Paint.Cap.ROUND
            shader = LinearGradient(
                padding, topY, padding, bottomY,
                Color.parseColor("#AAFF9F1C"),
                Color.parseColor("#4464748B"),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawLine(padding, topY + 6f, padding, bottomY - 4f, accentPaint)

        // Vertical alignment calculation
        val labelWidth = labelPaint.measureText("TIMEZONE") + 32f

        // Draw from bottom up
        // Line 5: Sunset
        canvas.drawText("SUNSET", x, y, labelPaint)
        valuePaint.color = Color.parseColor("#FDBA74")
        canvas.drawText(sunsetVal, x + labelWidth, y, valuePaint)
        y -= lineStep

        // Line 4: Sunrise
        canvas.drawText("SUNRISE", x, y, labelPaint)
        valuePaint.color = Color.parseColor("#FDE68A")
        canvas.drawText(sunriseVal, x + labelWidth, y, valuePaint)
        y -= lineStep

        // Line 3: Location (City)
        canvas.drawText(location, x + labelWidth, y, cityPaint)
        y -= lineStep

        // Line 2: Timezone
        canvas.drawText("TIMEZONE", x, y, labelPaint)
        valuePaint.color = Color.parseColor("#F1F5F9")
        canvas.drawText(tzVal, x + labelWidth, y, valuePaint)
        y -= lineStep

        // Line 1: Offset
        canvas.drawText("OFFSET", x, y, labelPaint)
        canvas.drawText(offsetVal, x + labelWidth, y, valuePaint)
    }

    private fun drawSleepDebtText(canvas: Canvas, cx: Float, cy: Float, radius: Float, debt: Double) {
        val textDist = radius * 0.5f
        // Midnight (0h) is at the bottom (90 degrees in Android coordinate system)
        val rad = Math.toRadians(90.0)
        val tx = cx + textDist * cos(rad).toFloat()
        val ty = cy + textDist * sin(rad).toFloat()

        val debtVal = String.format(Locale.US, "%.1fh", debt)
        textPaint.typeface = mediumTypeface
        textPaint.textSize = max(14f, radius * 0.095f)
        val textW = textPaint.measureText(debtVal)
        val padH = textPaint.textSize * 0.42f
        val padV = textPaint.textSize * 0.24f

        val pillRect = RectF(
            tx - textW / 2f - padH,
            ty - textPaint.textSize * 0.52f - padV,
            tx + textW / 2f + padH,
            ty + textPaint.textSize * 0.52f + padV
        )
        val pillBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#990B111E")
            style = Paint.Style.FILL
        }
        val pillBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2EFFFFFF")
            style = Paint.Style.STROKE
            strokeWidth = max(1f, radius * 0.0035f)
        }
        val cornerR = pillRect.height() / 2f
        canvas.drawRoundRect(pillRect, cornerR, cornerR, pillBg)
        canvas.drawRoundRect(pillRect, cornerR, cornerR, pillBorder)

        textPaint.color = Color.parseColor("#F1F5F9")
        val baseline = ty - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(debtVal, tx, baseline, textPaint)
    }

    private fun drawPhaseMarker(canvas: Canvas, cx: Float, cy: Float, radius: Float, hour: Double, fillColor: Int) {
        val angleDegrees = (hour - 18.0) * 15.0
        val triangleSize = radius * 0.088f
        val baseRadius = radius * 0.978f
        val tipRadius = baseRadius - triangleSize
        val baseWidth = triangleSize * 0.82f

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fillColor
            style = Paint.Style.FILL
        }
        val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CC0A101E")
            style = Paint.Style.STROKE
            strokeWidth = max(1.5f, radius * 0.0055f)
            strokeJoin = Paint.Join.ROUND
        }

        canvas.save()
        canvas.rotate(angleDegrees.toFloat(), cx, cy)

        val path = Path().apply {
            moveTo(cx + tipRadius, cy)
            lineTo(cx + baseRadius, cy - baseWidth / 2f)
            lineTo(cx + baseRadius, cy + baseWidth / 2f)
            close()
        }

        canvas.drawPath(path, fillPaint)
        canvas.drawPath(path, outlinePaint)
        canvas.restore()
    }

    private fun drawBathyphaseIndicator(canvas: Canvas, cx: Float, cy: Float, radius: Float, bathyHour: Double) {
        drawPhaseMarker(canvas, cx, cy, radius, bathyHour, interpolateEnergyColor(0.0))
    }

    private fun drawAcrophaseIndicator(canvas: Canvas, cx: Float, cy: Float, radius: Float, acroHour: Double) {
        drawPhaseMarker(canvas, cx, cy, radius, acroHour, interpolateEnergyColor(1.0))
    }

    private fun drawNightShading(canvas: Canvas, cx: Float, cy: Float, radius: Float, sunrise: Double, sunset: Double) {
        var nightHours = sunrise - sunset
        if (nightHours < 0) nightHours += 24.0
        val sunsetAngle = (sunset - 18.0) * 15.0
        val sweepAngle = nightHours * 15.0
        val rect = RectF(cx - radius, cy - radius, cx + radius, cy + radius)

        // Rich deep celestial midnight radial gradient
        nightShadingPaint.shader = RadialGradient(
            cx, cy, radius,
            intArrayOf(
                Color.parseColor("#1D2A42"),
                Color.parseColor("#111A2E"),
                Color.parseColor("#0A101E")
            ),
            floatArrayOf(0f, 0.62f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawArc(rect, sunsetAngle.toFloat(), sweepAngle.toFloat(), true, nightShadingPaint)
        nightShadingPaint.shader = null

        // Subtle atmospheric twilight glow right inside the dusk and dawn borders
        val twilightSweep = min(14.0, sweepAngle * 0.28).toFloat()
        if (twilightSweep > 1f) {
            val tEnd = (twilightSweep / 360f).coerceIn(0.005f, 0.4f)

            // Dusk glow immediately after sunset
            val duskShader = SweepGradient(
                cx, cy,
                intArrayOf(
                    Color.parseColor("#5CFF9B54"),
                    Color.parseColor("#2E8B5CF6"),
                    Color.parseColor("#00111A2E"),
                    Color.parseColor("#00111A2E"),
                    Color.parseColor("#5CFF9B54")
                ),
                floatArrayOf(0f, tEnd * 0.45f, tEnd, 0.96f, 1f)
            )
            val duskMatrix = Matrix().apply { postRotate(sunsetAngle.toFloat(), cx, cy) }
            duskShader.setLocalMatrix(duskMatrix)
            twilightPaint.shader = duskShader
            canvas.drawArc(rect, sunsetAngle.toFloat(), twilightSweep, true, twilightPaint)

            // Dawn glow immediately before sunrise
            val dawnStart = (sunsetAngle + sweepAngle - twilightSweep).toFloat()
            val dawnShader = SweepGradient(
                cx, cy,
                intArrayOf(
                    Color.parseColor("#00111A2E"),
                    Color.parseColor("#2E8B5CF6"),
                    Color.parseColor("#60FFB86C"),
                    Color.parseColor("#60FFB86C"),
                    Color.parseColor("#00111A2E")
                ),
                floatArrayOf(0f, tEnd * 0.55f, tEnd, (tEnd + 0.04f).coerceAtMost(0.96f), 1f)
            )
            val dawnMatrix = Matrix().apply { postRotate(dawnStart, cx, cy) }
            dawnShader.setLocalMatrix(dawnMatrix)
            twilightPaint.shader = dawnShader
            canvas.drawArc(rect, dawnStart, twilightSweep, true, twilightPaint)
            twilightPaint.shader = null
        }

        // Delicate horizon hairlines marking exact astronomical sunrise & sunset
        horizonLinePaint.strokeWidth = max(1.1f, radius * 0.0038f)
        val innerR = radius * 0.16f
        val outerR = radius * 0.965f
        for (deg in listOf(sunsetAngle, sunsetAngle + sweepAngle)) {
            val rRad = Math.toRadians(deg)
            val cosR = cos(rRad).toFloat()
            val sinR = sin(rRad).toFloat()
            canvas.drawLine(
                cx + innerR * cosR, cy + innerR * sinR,
                cx + outerR * cosR, cy + outerR * sinR,
                horizonLinePaint
            )
        }
    }

    private fun drawSleepArcs(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        targetLogs: List<com.example.a24_hr_clock.logic.SleepLogEntry>,
        includeNaps: Boolean,
        showTotalBedtime: Boolean,
        showAwakeMoments: Boolean,
        opacity: Float
    ) {
        val markers = mutableListOf<com.example.a24_hr_clock.logic.AwakeArc>()
        val clampedOpacity = opacity.coerceIn(0f, 1f)
        val rimR = radius * 0.85f
        val rect = RectF(cx - rimR, cy - rimR, cx + rimR, cy + rimR)

        targetLogs.forEach { log ->
            if (!includeNaps && !log.isMainSleep) return@forEach

            try {
                val startDt = java.time.LocalDateTime.parse(log.startTime.replace("Z", ""))
                val endDt = java.time.LocalDateTime.parse(log.endTime.replace("Z", ""))

                var sH = startDt.hour + startDt.minute / 60.0 + startDt.second / 3600.0
                val eH = endDt.hour + endDt.minute / 60.0 + endDt.second / 3600.0

                if (!showTotalBedtime) {
                    val durHrs = log.minutesAsleep / 60.0
                    sH = (eH - durHrs).mod(24.0)
                }

                var displayDur = eH - sH
                if (displayDur < 0) displayDur += 24.0

                val sleepStartAngle = (sH - 18.0) * 15.0
                val sleepSweep = displayDur * 15.0

                val gradientColors = if (log.isMainSleep) {
                    intArrayOf(
                        Color.parseColor("#3B3486"),
                        Color.parseColor("#544CE0"),
                        Color.parseColor("#6D66F2")
                    )
                } else {
                    intArrayOf(
                        Color.parseColor("#5548B8"),
                        Color.parseColor("#776BE8"),
                        Color.parseColor("#9288F8")
                    )
                }

                sleepArcPaint.shader = RadialGradient(
                    cx, cy, rimR,
                    gradientColors,
                    floatArrayOf(0f, 0.58f, 1f),
                    Shader.TileMode.CLAMP
                )
                sleepArcPaint.alpha = (232 * clampedOpacity).toInt()
                canvas.drawArc(rect, sleepStartAngle.toFloat(), sleepSweep.toFloat(), true, sleepArcPaint)
                sleepArcPaint.shader = null

                // Crisp glass-like rim highlight along the outer sleep arc
                sleepRimHighlightPaint.strokeWidth = max(1.5f, radius * 0.0055f)
                sleepRimHighlightPaint.alpha = (90 * clampedOpacity).toInt()
                canvas.drawArc(rect, sleepStartAngle.toFloat(), sleepSweep.toFloat(), false, sleepRimHighlightPaint)

                // In time-asleep mode the wedge slides off the clock times, so awake times would land wrong: skip them.
                if (showTotalBedtime && showAwakeMoments) log.awakePeriods?.let {
                    markers += com.example.a24_hr_clock.logic.AwakePeriods.arcs(sH, sleepSweep, it)
                }
            } catch (e: Exception) {}
        }
        if (markers.isEmpty()) return
        // Drawn after every wedge so a nap wedge never covers a marker; the stroke straddles the rim.
        val markerStroke = maxOf(4.5f, radius * 0.048f)
        awakeMarkerBackingPaint.strokeWidth = markerStroke + max(2.5f, radius * 0.01f)
        awakeMarkerBackingPaint.alpha = (180 * clampedOpacity).toInt()
        awakeMarkerPaint.strokeWidth = markerStroke
        awakeMarkerPaint.alpha = (255 * clampedOpacity).toInt()
        markers.forEach {
            canvas.drawArc(rect, it.startDeg, it.sweepDeg, false, awakeMarkerBackingPaint)
            canvas.drawArc(rect, it.startDeg, it.sweepDeg, false, awakeMarkerPaint)
        }
    }

    private fun drawSleepStageCurve(
        canvas: Canvas, cx: Float, cy: Float, radius: Float,
        logs: List<com.example.a24_hr_clock.logic.SleepLogEntry>, includeNaps: Boolean, opacity: Float
    ) {
        stageCurvePaint.strokeWidth = maxOf(2.5f, radius * 0.018f)
        stageCurvePaint.alpha = (255 * opacity.coerceIn(0f, 1f)).toInt().coerceAtLeast(160)
        logs.forEach { log ->
            if (!includeNaps && !log.isMainSleep) return@forEach
            val segs = log.stages ?: return@forEach
            try {
                val startDt = java.time.LocalDateTime.parse(log.startTime.replace("Z", ""))
                val endDt = java.time.LocalDateTime.parse(log.endTime.replace("Z", ""))
                val durSec = java.time.Duration.between(startDt, endDt).seconds.toInt()
                val startHour = startDt.hour + startDt.minute / 60.0 + startDt.second / 3600.0
                var prev: Pair<Float, Float>? = null
                for (p in com.example.a24_hr_clock.logic.SleepStages.curve(segs, durSec)) {
                    val hour = startHour + p.offsetSec / 3600.0
                    val rad = Math.toRadians((hour - 18.0) * 15.0)
                    val r = (radius * p.fraction).toFloat()
                    val x = cx + r * cos(rad).toFloat()
                    val y = cy + r * sin(rad).toFloat()
                    prev?.let { (lx, ly) ->
                        stageCurvePaint.color = stageColor(p.fraction)
                        canvas.drawLine(lx, ly, x, y, stageCurvePaint)
                    }
                    prev = x to y
                }
            } catch (e: Exception) {}
        }
    }

    /** Deep indigo, light blue, REM violet, wake red along the stage radii (0.30 to 0.85). */
    private fun stageColor(fraction: Double): Int {
        val stops = listOf(0.30 to 0xFF3F51B5.toInt(), 0.50 to 0xFF4FC3F7.toInt(), 0.65 to 0xFFBA68C8.toInt(), 0.85 to 0xFFFF5252.toInt())
        val f = fraction.coerceIn(stops.first().first, stops.last().first)
        for (i in 1 until stops.size) {
            if (f <= stops[i].first) {
                val t = ((f - stops[i - 1].first) / (stops[i].first - stops[i - 1].first)).toFloat()
                return androidx.core.graphics.ColorUtils.blendARGB(stops[i - 1].second, stops[i].second, t)
            }
        }
        return stops.last().second
    }

    private fun drawSleepTransitionWedge(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        startAngleDeg: Float,
        sweepAngleDeg: Float,
        rampIn: Boolean,
        paint: Paint
    ) {
        val rimR = radius * 0.85f
        val rect = RectF(cx - rimR, cy - rimR, cx + rimR, cy + rimR)
        val tEnd = (sweepAngleDeg / 360f).coerceIn(0.005f, 0.90f)
        val guardStop = (tEnd + 0.03f).coerceAtMost(0.96f)

        val c0 = com.example.a24_hr_clock.render.ClockVisualStyle.sleepTransitionWedgeColor(if (rampIn) 0.00 else 1.00)
        val c1 = com.example.a24_hr_clock.render.ClockVisualStyle.sleepTransitionWedgeColor(if (rampIn) 0.32 else 0.68)
        val c2 = com.example.a24_hr_clock.render.ClockVisualStyle.sleepTransitionWedgeColor(if (rampIn) 0.68 else 0.32)
        val c3 = com.example.a24_hr_clock.render.ClockVisualStyle.sleepTransitionWedgeColor(if (rampIn) 1.00 else 0.00)

        // Pass 1: Continuous SweepGradient + DstIn RadialGradient mask in a single offscreen layer (zero stripes)
        val layerBounds = RectF(cx - rimR - 4f, cy - rimR - 4f, cx + rimR + 4f, cy + rimR + 4f)
        val saveCount = canvas.saveLayer(layerBounds, null)
        val sweepShader = SweepGradient(
            cx, cy,
            intArrayOf(c0, c1, c2, c3, c3, c0),
            floatArrayOf(0f, tEnd * 0.32f, tEnd * 0.68f, tEnd, guardStop, 1f)
        )
        val matrix = Matrix().apply { postRotate(startAngleDeg, cx, cy) }
        sweepShader.setLocalMatrix(matrix)
        paint.shader = sweepShader
        paint.alpha = 255
        canvas.drawArc(rect, startAngleDeg, sweepAngleDeg, true, paint)
        paint.shader = null

        val innerAlpha = (255f * com.example.a24_hr_clock.render.ClockVisualStyle.SLEEP_TRANSITION_INNER_FADE).toInt()
        val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
            shader = RadialGradient(
                cx, cy, rimR,
                intArrayOf((innerAlpha shl 24) or 0x00FFFFFF, (235 shl 24) or 0x00FFFFFF, 0xFFFFFFFF.toInt()),
                floatArrayOf(0.16f, 0.68f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(cx, cy, rimR, maskPaint)
        canvas.restoreToCount(saveCount)

        // Pass 2: Single continuous tapered silver rim hairline along the 0.85R outer edge
        val rimRgb = com.example.a24_hr_clock.render.ClockVisualStyle.SLEEP_TRANSITION_RIM_RGB
        val maxA = 255f * com.example.a24_hr_clock.render.ClockVisualStyle.SLEEP_TRANSITION_RIM_MAX_ALPHA
        val r0 = ((if (rampIn) 0 else maxA.toInt()) shl 24) or rimRgb
        val r1 = (((if (rampIn) maxA * 0.18f else maxA * 0.56f).toInt()) shl 24) or rimRgb
        val r2 = (((if (rampIn) maxA * 0.56f else maxA * 0.18f).toInt()) shl 24) or rimRgb
        val r3 = ((if (rampIn) maxA.toInt() else 0) shl 24) or rimRgb
        val rimShader = SweepGradient(
            cx, cy,
            intArrayOf(r0, r1, r2, r3, r3, r0),
            floatArrayOf(0f, tEnd * 0.32f, tEnd * 0.68f, tEnd, guardStop, 1f)
        ).apply { setLocalMatrix(matrix) }
        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = max(1.4f, rimR * 0.014f)
            strokeCap = Paint.Cap.BUTT
            shader = rimShader
        }
        canvas.drawArc(rect, startAngleDeg, sweepAngleDeg, false, rimPaint)
    }

    private fun drawGrogginessArc(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        targetLogs: List<com.example.a24_hr_clock.logic.SleepLogEntry>
    ) {
        val mainSleep = targetLogs.filter { it.isMainSleep }.maxByOrNull { it.dateOfSleep } ?: return
        try {
            val endDt = java.time.LocalDateTime.parse(mainSleep.endTime.replace("Z", ""))
            val wakeHour = endDt.hour + endDt.minute / 60.0 + endDt.second / 3600.0
            val startAngle = ((wakeHour - 18.0) * 15.0 - 0.5).toFloat()
            val sweepAngle = (1.5 * 1.5 * 15.0 + 0.5).toFloat()
            drawSleepTransitionWedge(canvas, cx, cy, radius, startAngle, sweepAngle, rampIn = false, paint = grogginessArcPaint)
        } catch (e: Exception) {}
    }

    private fun drawWindDownArc(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        targetLogs: List<com.example.a24_hr_clock.logic.SleepLogEntry>,
        showTotalBedtime: Boolean
    ) {
        val mainSleep = targetLogs.filter { it.isMainSleep }.maxByOrNull { it.dateOfSleep } ?: return
        try {
            val startDt = java.time.LocalDateTime.parse(mainSleep.startTime.replace("Z", ""))
            val endDt = java.time.LocalDateTime.parse(mainSleep.endTime.replace("Z", ""))
            var asleepHour = startDt.hour + startDt.minute / 60.0 + startDt.second / 3600.0
            if (!showTotalBedtime) {
                val eH = endDt.hour + endDt.minute / 60.0 + endDt.second / 3600.0
                asleepHour = (eH - mainSleep.minutesAsleep / 60.0).mod(24.0)
            }
            val startAngle = ((asleepHour - 18.0) * 15.0 - 1.5 * 15.0).toFloat()
            val sweepAngle = (1.5 * 15.0 + 0.5).toFloat()
            drawSleepTransitionWedge(canvas, cx, cy, radius, startAngle, sweepAngle, rampIn = true, paint = windDownArcPaint)
        } catch (e: Exception) {}
    }

    private fun drawWakeIndicator(canvas: Canvas, cx: Float, cy: Float, radius: Float, wakeHour: Double) {
        val angleDegrees = (wakeHour - 18.0) * 15.0
        val rad = Math.toRadians(angleDegrees)
        val cosR = cos(rad).toFloat()
        val sinR = sin(rad).toFloat()

        // Sleek GMT-bezel index marker straddling the outer rim
        val innerR = radius * 0.89f
        val outerR = radius * 1.07f

        val x1 = cx + innerR * cosR
        val y1 = cy + innerR * sinR
        val x2 = cx + outerR * cosR
        val y2 = cy + outerR * sinR

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeCap = Paint.Cap.ROUND
        }

        // 1. Dark collar for contrast on both daylight and OLED space
        paint.color = Color.parseColor("#DD0A0E17")
        paint.strokeWidth = max(6f, radius * 0.028f)
        canvas.drawLine(x1, y1, x2, y2, paint)

        // 2. Crisp ivory-white index core
        paint.color = Color.parseColor("#F8FAFC")
        paint.strokeWidth = max(3f, radius * 0.015f)
        canvas.drawLine(x1, y1, x2, y2, paint)
    }

    private fun drawSunAndMoon(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        sunRad: Double,
        moonRad: Double,
        moonPhase: Double,
        sunElevation: Double,
        showHorizonBloom: Boolean = true
    ) {
        // Guard: If orbit logic results in default 0 coordinates at center, don't draw
        if (sunRad == 0.0 && moonRad == 0.0) return

        val iconSize = max(12f, radius / 7f)
        val orbitRadius = radius + iconSize + 20f
        val bloom = if (showHorizonBloom) {
            com.example.a24_hr_clock.render.ClockVisualStyle.horizonBloomFactor(sunElevation).toFloat()
        } else 0f

        // Horizon Atmospheric Bloom: directional warm rim wash clipped to the dial + illuminated bezel arc
        if (bloom > 0.02f) {
            val rimX = cx + radius * cos(sunRad).toFloat()
            val rimY = cy + radius * sin(sunRad).toFloat()
            val washR = radius * (0.42f + 0.18f * bloom)
            val dialClip = Path().apply { addCircle(cx, cy, radius, Path.Direction.CW) }
            canvas.save()
            canvas.clipPath(dialClip)
            sunGlowPaint.shader = RadialGradient(
                rimX, rimY, washR,
                intArrayOf(
                    Color.argb((255 * 0.40f * bloom).toInt().coerceIn(0, 255), 255, 118, 56),
                    Color.argb((255 * 0.18f * bloom).toInt().coerceIn(0, 255), 255, 162, 92),
                    0x00000000
                ),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(rimX, rimY, washR, sunGlowPaint)
            sunGlowPaint.shader = null
            canvas.restore()

            val bezelRect = RectF(cx - radius, cy - radius, cx + radius, cy + radius)
            val bezelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = max(2.2f, radius * 0.024f)
                strokeCap = Paint.Cap.BUTT
            }
            val sunDeg = Math.toDegrees(sunRad).toFloat()
            val arcSpanDeg = Math.toDegrees(0.24 + 0.14 * bloom).toFloat()
            val steps = 16
            for (i in 0 until steps) {
                val u0 = (i.toFloat() / steps) * 2f - 1f
                val u1 = ((i + 1).toFloat() / steps) * 2f - 1f
                val um = (u0 + u1) * 0.5f
                val fade = (1f - um * um).coerceAtLeast(0f).toDouble().pow(1.4).toFloat()
                val a = (255 * 0.78f * bloom * fade).toInt().coerceIn(0, 255)
                if (a < 3) continue
                bezelPaint.color = Color.argb(a, 255, 168, 96)
                canvas.drawArc(bezelRect, sunDeg + u0 * arcSpanDeg, (u1 - u0) * arcSpanDeg + 0.5f, false, bezelPaint)
            }
        }

        // Whisper-faint celestial orbital track connecting sun & moon
        orbitTrackPaint.strokeWidth = max(1f, radius * 0.0035f)
        canvas.drawCircle(cx, cy, orbitRadius, orbitTrackPaint)

        val sx = cx + orbitRadius * cos(sunRad).toFloat()
        val sy = cy + orbitRadius * sin(sunRad).toFloat()
        val mx = cx + orbitRadius * cos(moonRad).toFloat()
        val my = cy + orbitRadius * sin(moonRad).toFloat()

        // Sun with vermilion->gold elevation color & tangential twilight corona elongation
        val sunR = iconSize / 1.92f
        val sunColor = com.example.a24_hr_clock.render.ClockVisualStyle.interpolateSunColor(sunElevation)
        val sunOutlineColor = com.example.a24_hr_clock.render.ClockVisualStyle.interpolateSunOutlineColor(sunElevation)
        val sunHighlightColor = com.example.a24_hr_clock.render.ClockVisualStyle.interpolateSunHighlightColor(sunElevation)
        val sunAlpha = 255

        val glowR = sunR * 2.15f
        val sunRgb = sunColor and 0x00FFFFFF
        val innerA = ((0x5C + 255 * 0.16f * bloom).toInt()).coerceIn(0, 255)
        val midA = ((0x1E + 255 * 0.10f * bloom).toInt()).coerceIn(0, 255)
        canvas.save()
        canvas.translate(sx, sy)
        canvas.rotate(Math.toDegrees(sunRad).toFloat())
        canvas.scale(1f - 0.08f * bloom, 1f + 0.52f * bloom)
        sunGlowPaint.shader = RadialGradient(
            0f, 0f, glowR,
            intArrayOf(
                (innerA shl 24) or sunRgb,
                (midA shl 24) or sunRgb,
                0x00000000
            ),
            floatArrayOf(0.24f, 0.60f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(0f, 0f, glowR, sunGlowPaint)
        sunGlowPaint.shader = null
        canvas.restore()

        sunPaint.shader = RadialGradient(
            sx - sunR * 0.25f, sy - sunR * 0.25f, sunR * 1.25f,
            intArrayOf(sunHighlightColor, sunColor, sunOutlineColor),
            floatArrayOf(0f, 0.62f, 1f),
            Shader.TileMode.CLAMP
        )
        sunPaint.alpha = sunAlpha
        canvas.drawCircle(sx, sy, sunR, sunPaint)
        sunPaint.shader = null

        sunOutlinePaint.color = sunOutlineColor
        sunOutlinePaint.alpha = (sunAlpha * 0.75f).toInt()
        sunOutlinePaint.strokeWidth = max(1.2f, sunR * 0.09f)
        canvas.drawCircle(sx, sy, sunR, sunOutlinePaint)

        // Moon with soft lunar rim glow & subtle earthshine contour
        val p = (moonPhase / 29.530588) % 1.0
        val mR = iconSize / 1.92f

        val moonGlowR = mR * 1.75f
        sunGlowPaint.shader = RadialGradient(
            mx, my, moonGlowR,
            intArrayOf(Color.parseColor("#2ACFE2FF"), Color.parseColor("#00CFE2FF")),
            floatArrayOf(0.45f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(mx, my, moonGlowR, sunGlowPaint)
        sunGlowPaint.shader = null

        canvas.drawCircle(mx, my, mR, moonShadowPaint)

        if (p in 0.01..0.99) {
            if (p <= 0.5) {
                val rect = RectF(mx - mR, my - mR, mx + mR, my + mR)
                canvas.drawArc(rect, -90f, 180f, true, moonLitPaint)
                val midP = (p * 4) - 1
                val eWidth = abs(midP).toFloat() * mR
                val ePaint = if (midP < 0) moonShadowPaint else moonLitPaint
                val eRect = RectF(mx - eWidth, my - mR, mx + eWidth, my + mR)
                canvas.drawOval(eRect, ePaint)
            } else {
                val rect = RectF(mx - mR, my - mR, mx + mR, my + mR)
                canvas.drawArc(rect, 90f, 180f, true, moonLitPaint)
                val midP = ((p - 0.5) * 4) - 1
                val eWidth = abs(midP).toFloat() * mR
                val ePaint = if (midP < 0) moonLitPaint else moonShadowPaint
                val eRect = RectF(mx - eWidth, my - mR, mx + eWidth, my + mR)
                canvas.drawOval(eRect, ePaint)
            }
        } else if (p > 0.49 && p < 0.51) {
            canvas.drawCircle(mx, my, mR, moonLitPaint)
        }

        moonRimPaint.strokeWidth = max(1f, mR * 0.07f)
        canvas.drawCircle(mx, my, mR, moonRimPaint)
    }
    private fun interpolateSunColor(elevation: Double): Pair<Int, Int> {
        val darkestElev = -8.0
        
        if (elevation >= 0) {
            // Day/Golden Hour: Fully opaque
            val t = (elevation / 20.0).coerceIn(0.0, 1.0)
            
            // Transition from Deep Orange (#FF4500) at horizon to Bright Yellow (#FFD700) at 20+ deg
            val r = 255
            val g = (69 * (1 - t) + 215 * t).toInt()
            val b = 0
            
            return Color.rgb(r, g, b) to 255
        } else {
            // Twilight/Night: Keep alpha fully visible (255) so the sun is clearly yellow and visible.
            val ratio = ((elevation - darkestElev) / (0.0 - darkestElev)).coerceIn(0.0, 1.0)
            val alpha = 255 // Opaque yellow/gold sun at night
            
            // Transition from Deep Orange (#FF4500) at horizon to Gold/Yellow (#FFD700) at night
            val r = 255
            val g = (215 * (1 - ratio) + 69 * ratio).toInt()
            val b = 0
            
            return Color.rgb(r, g, b) to alpha
        }
    }

    private fun interpolateSunOutlineColor(elevation: Double): Int {
        val darkestElev = -8.0
        if (elevation >= 0) {
            val t = (elevation / 20.0).coerceIn(0.0, 1.0)
            // Outline stays a bit more orange/red than the fill for contrast
            val r = 255
            val g = (40 * (1 - t) + 165 * t).toInt() 
            val b = 0
            return Color.rgb(r, g, b)
        } else {
            // At night, the outline matches the fill to prevent the "ring" look
            val ratio = ((elevation - darkestElev) / (0.0 - darkestElev)).coerceIn(0.0, 1.0)
            val r = 255
            val g = (215 * (1 - ratio) + 40 * ratio).toInt()
            val b = 0
            return Color.rgb(r, g, b)
        }
    }
}
