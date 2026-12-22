package com.example.a24_hr_clock.render

import org.junit.Assert.assertEquals
import org.junit.Test

class ClockVisualStyleTest {
    @Test
    fun energyGradientAndPhaseColorsMatchAndroidRenderer() {
        assertEquals(0xFF00D2FF.toInt(), ClockVisualStyle.interpolateEnergyColor(0.0))
        assertEquals(0xFFFF4B2B.toInt(), ClockVisualStyle.interpolateEnergyColor(1.0))
        assertEquals(ClockVisualStyle.interpolateEnergyColor(0.0), ClockVisualStyle.BATHYPHASE_COLOR)
        assertEquals(ClockVisualStyle.interpolateEnergyColor(1.0), ClockVisualStyle.ACROPHASE_COLOR)
    }

    @Test
    fun sleepStageColorsMatchAndroidStops() {
        assertEquals(0xFF3F51B5.toInt(), ClockVisualStyle.stageColor(0.30))
        assertEquals(0xFF4FC3F7.toInt(), ClockVisualStyle.stageColor(0.50))
        assertEquals(0xFFBA68C8.toInt(), ClockVisualStyle.stageColor(0.65))
        assertEquals(0xFFFF5252.toInt(), ClockVisualStyle.stageColor(0.85))
    }
}
