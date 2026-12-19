package com.example.a24_hr_clock.render

/**
 * Single source of truth for the Meridian Observatory 24-hour clock palette and geometry ratios.
 * Colors are ARGB ints so both Android [android.graphics.Color] and Compose [Color] consume them directly.
 */
object ClockVisualStyle {
    // Daylight porcelain face radial gradient stops (0.0, 0.72, 1.0)
    const val DIAL_DAY_INNER: Int = 0xFFFAF8F3.toInt()
    const val DIAL_DAY_MID: Int = 0xFFEFECE4.toInt()
    const val DIAL_DAY_OUTER: Int = 0xFFDFDBD0.toInt()

    // Night shading & twilight horizon
    const val NIGHT_FILL: Int = 0xFF11192B.toInt()
    const val NIGHT_DEEP: Int = 0xFF0B1120.toInt()
    const val HORIZON_GLOW: Int = 0x4DFFBA69
    const val TWILIGHT_DUSK: Int = 0x48E88C55

    // Bezel, ticks, and typography
    const val BEZEL_OUTER: Int = 0xFF2B3447.toInt()
    const val BEZEL_INNER: Int = 0xFF475268.toInt()
    const val GUIDE_RING_OUTER: Int = 0x248899B0
    const val GUIDE_RING_INNER: Int = 0x168899B0
    const val TICK_DAY: Int = 0xFF1E2430.toInt()
    const val TICK_NIGHT: Int = 0xFFD8E0EC.toInt()

    // Sleep, grogginess, wind-down, awake markers
    const val SLEEP_INNER: Int = 0xAA3A2E6F.toInt()
    const val SLEEP_OUTER: Int = 0xE6251D4A.toInt()
    const val SLEEP_RIM_HIGHLIGHT: Int = 0x4DC4B5FD
    const val AWAKE_MARKER: Int = 0xFFFF453A.toInt()
    const val AWAKE_MARKER_BACKING: Int = 0xAA0A0E17.toInt()
    const val GROGGINESS_FILL: Int = 0x6094A3B8
    const val WIND_DOWN_FILL: Int = 0x604F46A8

    // Clock hand & celestial indicators
    const val HAND_FILL: Int = 0xFFFF9F1C.toInt()
    const val HAND_SHADOW: Int = 0x48000000
    const val SUN_FILL: Int = 0xFFFFD700.toInt()
    const val SUN_OUTLINE: Int = 0xFFFFA500.toInt()
    const val MOON_LIT: Int = 0xFFEEF2F7.toInt()
    const val MOON_SHADOW: Int = 0xFF1C2436.toInt()
    const val MOON_RIM: Int = 0x4564748B
    const val SOLAR_RIM: Int = 0x5594A3B8

    // Phase markers
    const val BATHYPHASE_COLOR: Int = 0xFF38BDF8.toInt()
    const val ACROPHASE_COLOR: Int = 0xFFF59E0B.toInt()
    const val MANUAL_WAKE_COLOR: Int = 0xFF10B981.toInt()

    // Calendar event arcs (exact match with Android ClockRenderer.kt)
    const val EVENT_OUTLINE: Int = 0x660A101E
    const val EVENT_ALPHA: Int = 235
    const val EVENT_RADIUS_MARGIN_RATIO: Float = 0.145f
    const val EVENT_STROKE_RATIO: Float = 0.088f
    const val EVENT_MIN_STROKE_PX: Float = 5.5f

    val EVENT_COLORS_HEX: List<String> = listOf(
        "#FF6B6B", "#2EC4B6", "#4D96FF", "#F59E0B", "#A855F7", "#10B981",
        "#EC4899", "#0EA5E9", "#F97316", "#6366F1", "#14B8A6", "#EAB308",
        "#8B5CF6", "#22C55E", "#FB7185", "#38BDF8"
    )

    val EVENT_COLORS_ARGB: List<Int> = listOf(
        0xFFFF6B6B.toInt(), 0xFF2EC4B6.toInt(), 0xFF4D96FF.toInt(), 0xFFF59E0B.toInt(),
        0xFFA855F7.toInt(), 0xFF10B981.toInt(), 0xFFEC4899.toInt(), 0xFF0EA5E9.toInt(),
        0xFFF97316.toInt(), 0xFF6366F1.toInt(), 0xFF14B8A6.toInt(), 0xFFEAB308.toInt(),
        0xFF8B5CF6.toInt(), 0xFF22C55E.toInt(), 0xFFFB7185.toInt(), 0xFF38BDF8.toInt()
    )

    // Planned task wedges (exact match with Android ClockRenderer.drawTaskWedges)
    const val TASK_WEDGE_INNER_ALPHA: Int = 0x72
    const val TASK_WEDGE_OUTER_ALPHA: Int = 0xB8
    const val TASK_WEDGE_EDGE_ALPHA: Int = 235

    // Energy curve backing
    const val ENERGY_BACKING: Int = 0x520A101E

    /** Map normalized energy (0.0..1.0) to ARGB color matching Android ClockRenderer.interpolateEnergyColor. */
    fun interpolateEnergyColor(energy: Double): Int {
        val e = energy.coerceIn(0.0, 1.0)
        val r: Int
        val g: Int
        val b: Int
        if (e < 0.5) {
            val t = e * 2.0
            r = (239 + (245 - 239) * t).toInt()
            g = (68 + (158 - 68) * t).toInt()
            b = (68 + (11 - 68) * t).toInt()
        } else {
            val t = (e - 0.5) * 2.0
            r = (245 + (34 - 245) * t).toInt()
            g = (158 + (211 - 158) * t).toInt()
            b = (11 + (238 - 11) * t).toInt()
        }
        return (0xFF shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)
    }

    /** Convert 24-hour clock hour (0.0 = bottom/midnight, 6.0 = left, 12.0 = top, 18.0 = right/0°) to canvas degrees. */
    fun hourToCanvasDegrees(hour: Double): Float = ((hour - 18.0) * 15.0).toFloat()
}
