package com.example.a24_hr_clock.desktop

import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.example.a24_hr_clock.render.ClockVisualStyle
import java.awt.BasicStroke
import java.awt.Color
import java.awt.RenderingHints
import java.awt.geom.Arc2D
import java.awt.geom.Ellipse2D
import java.awt.geom.Line2D
import java.awt.image.BufferedImage
import kotlin.math.cos
import kotlin.math.sin

object DesktopTrayIcon {
    private const val SIZE = 64
    private const val PAD = 4.0
    private const val DIAMETER = SIZE - PAD * 2.0
    private const val CENTER = SIZE / 2.0
    private const val HAND_LEN = 23.0

    fun renderImage(
        currentHour: Double,
        sunriseHour: Double,
        sunsetHour: Double
    ): BufferedImage {
        val img = BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB)
        val g = img.createGraphics()
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)

            // 1. White day circle
            val circle = Ellipse2D.Double(PAD, PAD, DIAMETER, DIAMETER)
            g.color = Color.WHITE
            g.fill(circle)

            // 2. Dark night pie segment (sunset -> sunrise, clockwise)
            val nightHours = ((sunriseHour - sunsetHour) + 24.0) % 24.0
            if (nightHours > 0.01) {
                // Java2D Arc2D: 0° = 3 o'clock (18:00), positive = counter-clockwise, so negate for clockwise 24h dial.
                val startDeg = -(sunsetHour - 18.0) * 15.0
                val extentDeg = -(nightHours * 15.0)
                val nightArc = Arc2D.Double(PAD, PAD, DIAMETER, DIAMETER, startDeg, extentDeg, Arc2D.PIE)
                g.color = Color(ClockVisualStyle.NIGHT_MID, false)
                g.fill(nightArc)
            }

            // 3. Crisp dark rim outline
            g.color = Color(0x1E, 0x24, 0x30)
            g.stroke = BasicStroke(2.0f)
            g.draw(circle)

            // 4. Real-time orange 24-hour clock hand
            val handRad = Math.toRadians((currentHour - 18.0) * 15.0)
            val hx = CENTER + HAND_LEN * cos(handRad)
            val hy = CENTER + HAND_LEN * sin(handRad)
            g.color = Color(ClockVisualStyle.HAND_FILL, false)
            g.stroke = BasicStroke(4.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
            g.draw(Line2D.Double(CENTER, CENTER, hx, hy))

            // Subtle center pivot dot
            val pivotR = 2.6
            g.fill(Ellipse2D.Double(CENTER - pivotR, CENTER - pivotR, pivotR * 2.0, pivotR * 2.0))
        } finally {
            g.dispose()
        }
        return img
    }

    fun renderPainter(
        currentHour: Double,
        sunriseHour: Double,
        sunsetHour: Double
    ): BitmapPainter = BitmapPainter(renderImage(currentHour, sunriseHour, sunsetHour).toComposeImageBitmap())
}
