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

    // Night shading & twilight horizon (matching Android ClockRenderer.drawNightShading)
    const val NIGHT_INNER: Int = 0xFF1D2A42.toInt()
    const val NIGHT_MID: Int = 0xFF111A2E.toInt()
    const val NIGHT_DEEP: Int = 0xFF0A101E.toInt()
    const val NIGHT_FILL: Int = 0xFF11192B.toInt()
    const val HORIZON_GLOW: Int = 0x4DFFBA69
    const val TWILIGHT_DUSK: Int = 0x48E88C55

    // Bezel, ticks, and typography
    const val BEZEL_OUTER: Int = 0xFF2B3447.toInt()
    const val BEZEL_INNER: Int = 0xFF475268.toInt()
    const val GUIDE_RING_OUTER: Int = 0x248899B0
    const val GUIDE_RING_INNER: Int = 0x168899B0
    const val TICK_DAY: Int = 0xFF1E2430.toInt()
    const val TICK_NIGHT: Int = 0xFFD8E0EC.toInt()

    // Sleep wedges (matching Android ClockRenderer.drawSleepArcs vibrant indigo-violet gradient)
    const val SLEEP_MAIN_INNER: Int = 0xFF3B3486.toInt()
    const val SLEEP_MAIN_MID: Int = 0xFF544CE0.toInt()
    const val SLEEP_MAIN_OUTER: Int = 0xFF6D66F2.toInt()
    const val SLEEP_NAP_INNER: Int = 0xFF5548B8.toInt()
    const val SLEEP_NAP_MID: Int = 0xFF776BE8.toInt()
    const val SLEEP_NAP_OUTER: Int = 0xFF9288F8.toInt()
    const val SLEEP_RIM_HIGHLIGHT: Int = 0x4DC4B5FD
    const val AWAKE_MARKER: Int = 0xFFFF453A.toInt()
    const val AWAKE_MARKER_BACKING: Int = 0xAA0A0E17.toInt()
    const val GROGGINESS_FILL: Int = 0x6094A3B8
    const val WIND_DOWN_FILL: Int = 0x604F46A8

    // Clock hand & celestial indicators
    const val HAND_FILL: Int = 0xFFFF9F1C.toInt()
    const val HAND_SHADOW: Int = 0x48000000
    const val ORBIT_TRACK: Int = 0x1CFFFFFF
    const val SUN_HIGHLIGHT: Int = 0xFFFFF8D2.toInt()
    const val SUN_FILL: Int = 0xFFFFD700.toInt()
    const val SUN_OUTLINE: Int = 0xFFFFA500.toInt()
    const val MOON_LIT: Int = 0xFFEEF2F7.toInt()
    const val MOON_SHADOW: Int = 0xFF1C2436.toInt()
    const val MOON_RIM: Int = 0x4564748B
    const val SOLAR_RIM: Int = 0x5594A3B8

    // Phase markers (exact match with Android ClockRenderer: Cyan 0.0 for Bathyphase, Red-Orange 1.0 for Acrophase)
    const val BATHYPHASE_COLOR: Int = 0xFF00D2FF.toInt()
    const val ACROPHASE_COLOR: Int = 0xFFFF4B2B.toInt()
    const val PHASE_OUTLINE: Int = 0xCC0A101E.toInt()

    // Manual wake GMT bezel index marker (matching Android ClockRenderer.drawWakeIndicator)
    const val WAKE_TICK_COLLAR: Int = 0xDD0A0E17.toInt()
    const val WAKE_TICK_CORE: Int = 0xFFF8FAFC.toInt()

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

    /**
     * Map energy (0.0..1.0) to ARGB matching Android ClockRenderer.interpolateEnergyColor 1:1:
     * 0.0 -> Cyan (#00D2FF), 1.0 -> Vivid Red-Orange (#FF4B2B).
     */
    fun interpolateEnergyColor(energy: Double): Int {
        val v = energy.coerceIn(0.0, 1.0)
        val r = (0 * (1.0 - v) + 255 * v).toInt()
        val g = (210 * (1.0 - v) + 75 * v).toInt()
        val b = (255 * (1.0 - v) + 43 * v).toInt()
        return (0xFF shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)
    }

    /** Deep indigo, light blue, REM violet, wake red along sleep-stage radii (0.30..0.85). */
    fun stageColor(fraction: Double): Int {
        val stops = listOf(
            0.30 to 0xFF3F51B5.toInt(),
            0.50 to 0xFF4FC3F7.toInt(),
            0.65 to 0xFFBA68C8.toInt(),
            0.85 to 0xFFFF5252.toInt()
        )
        val f = fraction.coerceIn(stops.first().first, stops.last().first)
        for (i in 1 until stops.size) {
            if (f <= stops[i].first) {
                val t = ((f - stops[i - 1].first) / (stops[i].first - stops[i - 1].first)).coerceIn(0.0, 1.0)
                return blendArgb(stops[i - 1].second, stops[i].second, t)
            }
        }
        return stops.last().second
    }

    /** Smooth Gaussian horizon-proximity envelope peaking across sunrise/sunset (-6°..+10°). */
    fun horizonBloomFactor(elevation: Double): Double {
        val d = (elevation - 0.5) / 5.5
        return kotlin.math.exp(-(d * d))
    }

    /** Balanced vermilion red-orange (#F2300C) at 0° easing smoothly to gold (#FFD700) by +20° day / -8° night. */
    fun interpolateSunColor(elevation: Double): Int {
        val t = if (elevation >= 0.0) (elevation / 20.0).coerceIn(0.0, 1.0)
        else (-elevation / 8.0).coerceIn(0.0, 1.0)
        return blendArgb(0xFFF2300C.toInt(), 0xFFFFD700.toInt(), t)
    }

    fun interpolateSunOutlineColor(elevation: Double): Int {
        val t = if (elevation >= 0.0) (elevation / 20.0).coerceIn(0.0, 1.0)
        else (-elevation / 8.0).coerceIn(0.0, 1.0)
        val target = if (elevation >= 0.0) 0xFFFFA500.toInt() else 0xFFFFD700.toInt()
        return blendArgb(0xFFD42006.toInt(), target, t)
    }

    fun interpolateSunHighlightColor(elevation: Double): Int {
        val t = if (elevation >= 0.0) (elevation / 20.0).coerceIn(0.0, 1.0)
        else (-elevation / 8.0).coerceIn(0.0, 1.0)
        return blendArgb(0xFFFFD6A5.toInt(), SUN_HIGHLIGHT, t)
    }

    private fun blendArgb(from: Int, to: Int, t: Double): Int {
        val a = (((from ushr 24) and 0xFF) * (1.0 - t) + ((to ushr 24) and 0xFF) * t).toInt()
        val r = (((from ushr 16) and 0xFF) * (1.0 - t) + ((to ushr 16) and 0xFF) * t).toInt()
        val g = (((from ushr 8) and 0xFF) * (1.0 - t) + ((to ushr 8) and 0xFF) * t).toInt()
        val b = ((from and 0xFF) * (1.0 - t) + (to and 0xFF) * t).toInt()
        return ((a and 0xFF) shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)
    }

    const val SLEEP_TRANSITION_RIM_RGB: Int = 0x00EBEBEB
    const val SLEEP_TRANSITION_RIM_MAX_ALPHA: Float = 0.44f
    const val SLEEP_TRANSITION_INNER_FADE: Float = 0.30f

    /**
     * Option 2 (Graphite & Silver Haze) canonical ARGB color for both Wind-down and Grogginess wedges.
     * [intensity] = 0.0 at the outer/open edge, 1.0 at the sleep-wedge seam.
     */
    fun sleepTransitionWedgeColor(intensity: Double): Int {
        val stops = listOf(
            0.00 to intArrayOf(245, 245, 245, 0),
            0.32 to intArrayOf(195, 195, 195, 56),
            0.68 to intArrayOf(74, 74, 74, 128),
            1.00 to intArrayOf(18, 18, 18, 199)
        )
        val u = intensity.coerceIn(0.0, 1.0)
        for (i in 1 until stops.size) {
            if (u <= stops[i].first) {
                val (t0, c0) = stops[i - 1]
                val (t1, c1) = stops[i]
                val f = ((u - t0) / (t1 - t0)).coerceIn(0.0, 1.0)
                val r = (c0[0] + (c1[0] - c0[0]) * f).toInt()
                val g = (c0[1] + (c1[1] - c0[1]) * f).toInt()
                val b = (c0[2] + (c1[2] - c0[2]) * f).toInt()
                val a = (c0[3] + (c1[3] - c0[3]) * f).toInt()
                return ((a and 0xFF) shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)
            }
        }
        val last = stops.last().second
        return ((last[3] and 0xFF) shl 24) or ((last[0] and 0xFF) shl 16) or ((last[1] and 0xFF) shl 8) or (last[2] and 0xFF)
    }

    /** Convert 24-hour clock hour (0.0 = bottom/midnight, 6.0 = left, 12.0 = top, 18.0 = right/0°) to canvas degrees. */
    fun hourToCanvasDegrees(hour: Double): Float = ((hour - 18.0) * 15.0).toFloat()
}
