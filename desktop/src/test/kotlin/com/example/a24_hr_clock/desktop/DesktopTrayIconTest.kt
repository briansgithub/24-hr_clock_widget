package com.example.a24_hr_clock.desktop

import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.Color

class DesktopTrayIconTest {
    @Test
    fun rendersWhiteDayDarkNightAndOrangeHandAtExpectedPositions() {
        // Sunrise 6:00 (left), Sunset 18:00 (right) -> top half is day (white), bottom half is night (dark).
        // Current hour 18:00 -> orange hand points straight right along +X from (32, 32) to (55, 32).
        val img = DesktopTrayIcon.renderImage(currentHour = 18.0, sunriseHour = 6.0, sunsetHour = 18.0)

        val dayPixel = Color(img.getRGB(32, 14), true) // top half -> white day
        assertTrue("Expected bright white day pixel, got $dayPixel", dayPixel.red > 240 && dayPixel.green > 240 && dayPixel.blue > 240)

        val nightPixel = Color(img.getRGB(32, 50), true) // bottom half -> dark night
        assertTrue("Expected dark night pixel, got $nightPixel", nightPixel.red < 40 && nightPixel.green < 50 && nightPixel.blue < 70)

        val handPixel = Color(img.getRGB(46, 32), true) // right side -> orange hand (#FF9F1C)
        assertTrue("Expected orange hand pixel, got $handPixel", handPixel.red > 230 && handPixel.green in 130..180 && handPixel.blue < 60)
    }
}
