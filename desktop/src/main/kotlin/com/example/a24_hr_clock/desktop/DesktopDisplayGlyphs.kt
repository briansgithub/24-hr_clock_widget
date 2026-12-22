package com.example.a24_hr_clock.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.a24_hr_clock.render.ClockVisualStyle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

private val GlyphSize: Dp = 28.dp
private val FaceBlack = Color(0xFF475268)
private val SleepPurple = Color(0xFF544CE0)
private val SleepNap = Color(0xFF8378F0)
private val HandAmber = Color(0xFFFF9F1C)
private val SunGold = Color(0xFFFFD700)
private val SunOrange = Color(0xFFFFA500)
private val MoonLit = Color(0xFFEEF2F7)
private val MoonShadow = Color(0xFF1C2436)
private val EnergyMin = Color(ClockVisualStyle.BATHYPHASE_COLOR)
private val EnergyMax = Color(ClockVisualStyle.ACROPHASE_COLOR)

private fun hourDeg(hour: Double): Float = ClockVisualStyle.hourToCanvasDegrees(hour)

private fun DrawScope.clockPoint(cx: Float, cy: Float, radius: Float, hour: Double): Offset {
    val rad = Math.toRadians(hourDeg(hour).toDouble())
    return Offset(cx + radius * cos(rad).toFloat(), cy + radius * sin(rad).toFloat())
}

private fun DrawScope.drawPhaseTriangle(color: Color) {
    val height = min(size.width, size.height) * 0.52f
    val base = height * 0.82f
    val halfBase = base / 2f
    val tip = Offset(size.width / 2f, (size.height - height) / 2f)
    val baseY = tip.y + height
    val path = Path().apply {
        moveTo(tip.x, tip.y)
        lineTo(tip.x + halfBase, baseY)
        lineTo(tip.x - halfBase, baseY)
        close()
    }
    drawPath(path, color)
}

@Composable
fun DesktopGlyphNumbers(modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    Canvas(modifier.size(GlyphSize)) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val textRadius = min(size.width, size.height) * 0.37f
        val style = TextStyle(color = Color.White, fontSize = 6.5.sp, fontWeight = FontWeight.Bold)
        for (h in listOf(0, 6, 12, 18)) {
            val p = clockPoint(c.x, c.y, textRadius, h.toDouble())
            val layout = measurer.measure(h.toString(), style)
            drawText(layout, topLeft = Offset(p.x - layout.size.width / 2f, p.y - layout.size.height / 2f))
        }
    }
}

@Composable
fun DesktopGlyphSunMoon(modifier: Modifier = Modifier) {
    Canvas(modifier.size(GlyphSize)) {
        val sunR = size.minDimension * 0.17f
        val moonR = size.minDimension * 0.17f
        val sun = Offset(size.width * 0.26f, size.height * 0.5f)
        val moon = Offset(size.width * 0.74f, size.height * 0.5f)

        drawCircle(SunGold, sunR, sun)
        drawCircle(SunOrange, sunR, sun, style = Stroke(1.3f))

        drawCircle(MoonShadow, moonR, moon)
        val topLeft = Offset(moon.x - moonR, moon.y - moonR)
        val disc = Size(moonR * 2f, moonR * 2f)
        drawArc(MoonLit, -90f, 180f, true, topLeft, disc)
        val p = 0.15
        val midP = (p * 4.0) - 1.0
        val eWidth = (abs(midP) * moonR).toFloat()
        drawOval(
            color = if (midP < 0) MoonShadow else MoonLit,
            topLeft = Offset(moon.x - eWidth, moon.y - moonR),
            size = Size(eWidth * 2f, moonR * 2f)
        )
    }
}

@Composable
fun DesktopGlyphHorizonBloom(modifier: Modifier = Modifier) {
    Canvas(modifier.size(GlyphSize)) {
        val cy = size.height * 0.56f
        val sunCenter = Offset(size.width * 0.5f, cy - 2f)
        val glowR = size.minDimension * 0.44f
        drawCircle(
            brush = Brush.radialGradient(
                0f to Color(0x99F2300C),
                0.55f to Color(0x44FF9850),
                1f to Color.Transparent,
                center = sunCenter,
                radius = glowR
            ),
            radius = glowR,
            center = sunCenter
        )
        drawCircle(Color(0xFFF2300C), size.minDimension * 0.17f, sunCenter)
        drawLine(
            color = Color(0xCCFFA860),
            start = Offset(size.width * 0.12f, cy + 4f),
            end = Offset(size.width * 0.88f, cy + 4f),
            strokeWidth = 2.0f,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun DesktopGlyphPlannedTasks(modifier: Modifier = Modifier) {
    Canvas(modifier.size(GlyphSize)) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val r = min(size.width, size.height) * 0.44f
        val topLeft = Offset(c.x - r, c.y - r)
        val arcSize = Size(r * 2f, r * 2f)
        drawCircle(FaceBlack, r, c, style = Stroke(1.2f))

        // Two translucent radial task wedges matching Android Plan wedges
        drawArc(
            brush = Brush.radialGradient(
                0.2f to Color(0x7263C5DA),
                1f to Color(0xC863C5DA),
                center = c,
                radius = r
            ),
            startAngle = hourDeg(10.0),
            sweepAngle = 52f,
            useCenter = true,
            topLeft = topLeft,
            size = arcSize
        )
        drawArc(
            brush = Brush.radialGradient(
                0.2f to Color(0x72FFB86B),
                1f to Color(0xC8FFB86B),
                center = c,
                radius = r
            ),
            startAngle = hourDeg(15.0),
            sweepAngle = 45f,
            useCenter = true,
            topLeft = topLeft,
            size = arcSize
        )
    }
}

@Composable
fun DesktopGlyphCalendarEvents(modifier: Modifier = Modifier) {
    Canvas(modifier.size(GlyphSize)) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val r = min(size.width, size.height) * 0.43f
        drawCircle(FaceBlack, r, c, style = Stroke(1.3f))
        val arcR = r * 0.85f
        val stroke = r * 0.24f
        val topLeft = Offset(c.x - arcR, c.y - arcR)
        val arcSize = Size(arcR * 2f, arcR * 2f)
        drawArc(Color(0xFF4D96FF), hourDeg(9.0), 45f, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
        drawArc(Color(0xFFFF6B6B), hourDeg(14.0), 30f, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
        drawArc(Color(0xFF2EC4B6), hourDeg(18.0), 50f, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
    }
}

@Composable
fun DesktopGlyphSleepGroup(modifier: Modifier = Modifier) {
    Canvas(modifier.size(GlyphSize)) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val r = min(size.width, size.height) * 0.44f
        val topLeft = Offset(c.x - r, c.y - r)
        val arcSize = Size(r * 2f, r * 2f)
        drawArc(Color(0x99303030), hourDeg(21.5), 22.5f, true, topLeft, arcSize)
        drawArc(SleepPurple, hourDeg(23.0), 115f, true, topLeft, arcSize)
        drawArc(Color(0x99303030), hourDeg(6.6), 22.5f, true, topLeft, arcSize)
    }
}

@Composable
fun DesktopGlyphSleepArc(modifier: Modifier = Modifier, showTotalBedtime: Boolean = true) {
    Canvas(modifier.size(GlyphSize)) {
        val r = min(size.width, size.height) * 0.45f
        val c = Offset(size.width / 2f, size.height / 2f)
        drawArc(
            color = if (showTotalBedtime) SleepPurple else SleepNap,
            startAngle = hourDeg(23.0),
            sweepAngle = 120f,
            useCenter = true,
            topLeft = Offset(c.x - r, c.y - r),
            size = Size(r * 2f, r * 2f)
        )
    }
}

@Composable
fun DesktopGlyphSubtractAwake(modifier: Modifier = Modifier) {
    Canvas(modifier.size(GlyphSize)) {
        val r = min(size.width, size.height) * 0.45f
        val c = Offset(size.width / 2f, size.height / 2f)
        val start = hourDeg(23.0)
        val sleepSweep = 120f
        val topLeft = Offset(c.x - r, c.y - r)
        val arcSize = Size(r * 2f, r * 2f)
        drawArc(SleepPurple, start, sleepSweep, true, topLeft, arcSize)
        drawArc(Color(0xFFFF6B6B), start, sleepSweep * 0.18f, true, topLeft, arcSize)
    }
}

@Composable
fun DesktopGlyphSleepDebtText(modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    Canvas(modifier.size(GlyphSize)) {
        val layout = measurer.measure(
            "+1.2h",
            TextStyle(color = Color(0xFFFF6B6B), fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
        )
        drawText(
            layout,
            topLeft = Offset((size.width - layout.size.width) / 2f, (size.height - layout.size.height) / 2f)
        )
    }
}

@Composable
fun DesktopGlyphWakeIndicator(modifier: Modifier = Modifier) {
    Canvas(modifier.size(GlyphSize)) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val radius = min(size.width, size.height) * 0.36f
        val wakeHour = 9.0
        val rad = Math.toRadians(hourDeg(wakeHour).toDouble())
        val halfLen = radius * 0.28f
        fun pt(d: Float) = Offset(c.x + d * cos(rad).toFloat(), c.y + d * sin(rad).toFloat())
        drawArc(
            color = Color(0x558899B0),
            startAngle = hourDeg(wakeHour) - 30f,
            sweepAngle = 60f,
            useCenter = false,
            topLeft = Offset(c.x - radius, c.y - radius),
            size = Size(radius * 2f, radius * 2f),
            style = Stroke(1.3f)
        )
        drawLine(FaceBlack, pt(radius - halfLen - 1.5f), pt(radius + halfLen + 1.5f), strokeWidth = 5.5f)
        drawLine(Color.White, pt(radius - halfLen), pt(radius + halfLen), strokeWidth = 3f)
    }
}

@Composable
fun DesktopGlyphAwakeMoments(modifier: Modifier = Modifier) {
    Canvas(modifier.size(GlyphSize)) {
        val r = min(size.width, size.height) * 0.44f
        val c = Offset(size.width / 2f, size.height / 2f)
        val tl = Offset(c.x - r, c.y - r)
        val sz = Size(r * 2f, r * 2f)
        drawArc(Color(0xE8544CE0), startAngle = 125f, sweepAngle = 110f, useCenter = true, topLeft = tl, size = sz)
        drawArc(Color(0xB4000000), startAngle = 148f, sweepAngle = 16f, useCenter = false, topLeft = tl, size = sz, style = Stroke(4.5f))
        drawArc(Color(0xFFFF453A), startAngle = 148f, sweepAngle = 16f, useCenter = false, topLeft = tl, size = sz, style = Stroke(2.8f))
        drawArc(Color(0xB4000000), startAngle = 194f, sweepAngle = 14f, useCenter = false, topLeft = tl, size = sz, style = Stroke(4.5f))
        drawArc(Color(0xFFFF453A), startAngle = 194f, sweepAngle = 14f, useCenter = false, topLeft = tl, size = sz, style = Stroke(2.8f))
    }
}

@Composable
fun DesktopGlyphBathyphase(modifier: Modifier = Modifier) {
    Canvas(modifier.size(GlyphSize)) { drawPhaseTriangle(EnergyMin) }
}

@Composable
fun DesktopGlyphAcrophase(modifier: Modifier = Modifier) {
    Canvas(modifier.size(GlyphSize)) { drawPhaseTriangle(EnergyMax) }
}

@Composable
fun DesktopGlyphGrogginess(modifier: Modifier = Modifier) {
    Canvas(modifier.size(GlyphSize)) {
        val r = min(size.width, size.height) * 0.45f
        val c = Offset(size.width / 2f, size.height / 2f)
        val start = hourDeg(6.0)
        val sweep = 28f
        val tl = Offset(c.x - r, c.y - r)
        val sz = Size(r * 2f, r * 2f)
        drawArc(Color(0xC7121212), start, sweep * 0.40f, true, tl, sz)
        drawArc(Color(0x804A4A4A), start + sweep * 0.36f, sweep * 0.36f, true, tl, sz)
        drawArc(Color(0x38C3C3C3), start + sweep * 0.68f, sweep * 0.32f, true, tl, sz)
        drawArc(Color(0x70EBEBEB), start, sweep * 0.7f, false, tl, sz, style = Stroke(1.3f))
    }
}

@Composable
fun DesktopGlyphWindDown(modifier: Modifier = Modifier) {
    Canvas(modifier.size(GlyphSize)) {
        val r = min(size.width, size.height) * 0.45f
        val c = Offset(size.width / 2f, size.height / 2f)
        val start = hourDeg(20.0)
        val sweep = 28f
        val tl = Offset(c.x - r, c.y - r)
        val sz = Size(r * 2f, r * 2f)
        drawArc(Color(0x38C3C3C3), start, sweep * 0.32f, true, tl, sz)
        drawArc(Color(0x804A4A4A), start + sweep * 0.28f, sweep * 0.36f, true, tl, sz)
        drawArc(Color(0xC7121212), start + sweep * 0.60f, sweep * 0.40f, true, tl, sz)
        drawArc(Color(0x70EBEBEB), start + sweep * 0.3f, sweep * 0.7f, false, tl, sz, style = Stroke(1.3f))
    }
}

@Composable
fun DesktopGlyphBedtimeCountdown(modifier: Modifier = Modifier) {
    Canvas(modifier.size(GlyphSize)) {
        val ink = Color(0xFFE8EEF2)
        val bedLeft = size.width * 0.08f
        val bedTop = size.height * 0.52f
        val bedW = size.width * 0.55f
        val bedH = size.height * 0.28f
        drawRect(ink, Offset(bedLeft, bedTop), Size(bedW * 0.14f, bedH))
        drawRoundRect(
            color = ink,
            topLeft = Offset(bedLeft + bedW * 0.12f, bedTop + bedH * 0.35f),
            size = Size(bedW * 0.88f, bedH * 0.55f),
            cornerRadius = CornerRadius(2f, 2f)
        )
        drawCircle(ink, bedH * 0.22f, Offset(bedLeft + bedW * 0.30f, bedTop + bedH * 0.22f))

        val swCx = size.width * 0.72f
        val swCy = size.height * 0.38f
        val swR = size.minDimension * 0.22f
        drawCircle(ink, swR, Offset(swCx, swCy), style = Stroke(1.8f))
        drawLine(ink, Offset(swCx, swCy - swR - 1f), Offset(swCx, swCy - swR - 3.5f), strokeWidth = 1.6f, cap = StrokeCap.Round)
        drawLine(ink, Offset(swCx - 3f, swCy - swR - 3.5f), Offset(swCx + 3f, swCy - swR - 3.5f), strokeWidth = 1.6f, cap = StrokeCap.Round)
        drawLine(HandAmber, Offset(swCx, swCy), Offset(swCx + swR * 0.45f, swCy - swR * 0.35f), strokeWidth = 1.8f, cap = StrokeCap.Round)
    }
}

@Composable
fun DesktopGlyphEnergyCurve(modifier: Modifier = Modifier) {
    Canvas(modifier.size(GlyphSize)) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val r0 = min(size.width, size.height) * 0.32f
        val amp = min(size.width, size.height) * 0.12f
        val steps = 72
        var last: Offset? = null
        for (i in 0..steps) {
            val t = i.toDouble() / steps
            val theta = t * 2.0 * PI
            val rad = Math.toRadians(Math.toDegrees(theta) - 90.0)
            val r = (r0 + amp * sin(3.0 * theta)).toFloat()
            val p = Offset(c.x + r * cos(rad).toFloat(), c.y + r * sin(rad).toFloat())
            val e = ((r - (r0 - amp)) / (2f * amp)).toDouble().coerceIn(0.0, 1.0)
            if (last != null) {
                drawLine(Color(ClockVisualStyle.interpolateEnergyColor(e)), last, p, strokeWidth = 2.0f, cap = StrokeCap.Round)
            }
            last = p
        }
    }
}

@Composable
fun DesktopGlyphEnergyPct(modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    Canvas(modifier.size(GlyphSize)) {
        val layout = measurer.measure(
            "72%",
            TextStyle(color = HandAmber, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
        )
        drawText(
            layout,
            topLeft = Offset((size.width - layout.size.width) / 2f, (size.height - layout.size.height) / 2f)
        )
    }
}

@Composable
fun DesktopGlyphNormalizeEnergy(modifier: Modifier = Modifier) {
    Canvas(modifier.size(GlyphSize)) {
        val padX = 2.5f
        val baseY = size.height * 0.80f
        val peakY = size.height * 0.20f
        val midX = size.width / 2f
        val sigma = size.width * 0.18f
        val steps = 36
        var last: Offset? = null
        for (i in 0..steps) {
            val x = padX + (size.width - 2f * padX) * (i.toFloat() / steps)
            val dx = x - midX
            val g = exp(-(dx * dx) / (2f * sigma * sigma))
            val p = Offset(x, baseY - (baseY - peakY) * g)
            if (last != null) drawLine(Color(0xFF22C55E), last, p, strokeWidth = 2.0f, cap = StrokeCap.Round)
            last = p
        }
        drawLine(Color(0x6622C55E), Offset(padX, baseY), Offset(size.width - padX, baseY), strokeWidth = 1.1f)
    }
}

@Composable
fun DesktopGlyphSleepStages(modifier: Modifier = Modifier) {
    Canvas(modifier.size(GlyphSize)) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val m = min(size.width, size.height)
        val levels = listOf(0.30f, 0.50f, 0.30f, 0.38f, 0.50f, 0.42f, 0.30f, 0.50f)
        val cols = listOf(
            Color(0xFF3F51B5), Color(0xFF4FC3F7), Color(0xFF3F51B5), Color(0xFFBA68C8),
            Color(0xFF4FC3F7), Color(0xFFBA68C8), Color(0xFF3F51B5), Color(0xFFFF5252)
        )
        val steps = 40
        var last: Offset? = null
        for (i in 0..steps) {
            val t = i.toDouble() / steps
            val k = (t * levels.size).toInt().coerceAtMost(levels.size - 1)
            val rad = Math.toRadians(t * 360.0 - 90.0)
            val r = m * (0.24f + 0.5f * levels[k] * 0.9f)
            val p = Offset(c.x + r * cos(rad).toFloat(), c.y + r * sin(rad).toFloat())
            if (last != null) drawLine(cols[k], last, p, strokeWidth = 2.0f, cap = StrokeCap.Round)
            last = p
        }
    }
}
