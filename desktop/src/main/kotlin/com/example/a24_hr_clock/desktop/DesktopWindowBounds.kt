package com.example.a24_hr_clock.desktop

import java.awt.GraphicsConfiguration
import java.awt.GraphicsEnvironment
import java.awt.Toolkit
import kotlin.math.max
import kotlin.math.min

data class ScreenRect(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int
) {
    val right: Int get() = x + width
    val bottom: Int get() = y + height
}

/**
 * Computes usable desktop screen rectangles (in AWT/Compose logical dp coordinates) and
 * ensures saved widget coordinates remain visible when monitor topology or DPI scaling changes.
 */
object DesktopWindowBounds {
    private const val MIN_VISIBLE_OVERLAP = 64
    private const val DEFAULT_EDGE_MARGIN = 16

    fun currentWorkAreas(): Pair<List<ScreenRect>, ScreenRect?> {
        if (GraphicsEnvironment.isHeadless()) return emptyList<ScreenRect>() to null
        return runCatching {
            val ge = GraphicsEnvironment.getLocalGraphicsEnvironment()
            val toolkit = Toolkit.getDefaultToolkit()
            val primaryConfig = ge.defaultScreenDevice?.defaultConfiguration
            val primary = primaryConfig?.let { workAreaFor(it, toolkit) }
            val screens = ge.screenDevices.mapNotNull { device ->
                device.defaultConfiguration?.let { workAreaFor(it, toolkit) }
            }
            screens to (primary ?: screens.firstOrNull())
        }.getOrElse { emptyList<ScreenRect>() to null }
    }

    private fun workAreaFor(gc: GraphicsConfiguration, toolkit: Toolkit): ScreenRect? {
        val bounds = gc.bounds
        if (bounds.width <= 0 || bounds.height <= 0) return null
        val insets = runCatching { toolkit.getScreenInsets(gc) }.getOrNull()
        val left = insets?.left ?: 0
        val top = insets?.top ?: 0
        val right = insets?.right ?: 0
        val bottom = insets?.bottom ?: 0
        val usableW = (bounds.width - left - right).coerceAtLeast(1)
        val usableH = (bounds.height - top - bottom).coerceAtLeast(1)
        return ScreenRect(
            x = bounds.x + left,
            y = bounds.y + top,
            width = usableW,
            height = usableH
        )
    }

    /**
     * Returns true if at least a grabbable portion of the window overlaps any active screen.
     */
    fun isVisibleOnScreens(
        x: Int,
        y: Int,
        width: Int,
        height: Int,
        screens: List<ScreenRect>
    ): Boolean {
        if (screens.isEmpty()) return true
        val reqW = min(MIN_VISIBLE_OVERLAP, max(1, width / 2))
        val reqH = min(MIN_VISIBLE_OVERLAP, max(1, height / 2))
        val winRight = x + width
        val winBottom = y + height
        return screens.any { s ->
            val overlapW = min(winRight, s.right) - max(x, s.x)
            val overlapH = min(winBottom, s.bottom) - max(y, s.y)
            overlapW >= reqW && overlapH >= reqH
        }
    }

    /**
     * Keeps [x]/[y] untouched when already adequately visible on an active screen; otherwise clamps
     * the window onto [primary] (or the first available screen) while preserving the user's
     * nearest edge/corner preference.
     */
    fun ensureVisibleOnScreens(
        x: Int,
        y: Int,
        width: Int,
        height: Int,
        screens: List<ScreenRect>,
        primary: ScreenRect? = screens.firstOrNull()
    ): Pair<Int, Int> {
        if (screens.isEmpty()) return x to y
        if (isVisibleOnScreens(x, y, width, height, screens)) return x to y
        val target = primary ?: screens.first()
        val marginX = if (target.width >= width + DEFAULT_EDGE_MARGIN * 2) DEFAULT_EDGE_MARGIN else 0
        val marginY = if (target.height >= height + DEFAULT_EDGE_MARGIN * 2) DEFAULT_EDGE_MARGIN else 0
        val minX = target.x + marginX
        val maxX = (target.right - width - marginX).coerceAtLeast(target.x)
        val minY = target.y + marginY
        val maxY = (target.bottom - height - marginY).coerceAtLeast(target.y)
        val clampedX = x.coerceIn(minOf(minX, maxX), maxOf(minX, maxX))
        val clampedY = y.coerceIn(minOf(minY, maxY), maxOf(minY, maxY))
        return clampedX to clampedY
    }

    /**
     * Centers a window of [width]x[height] inside [primary] (falling back to (24, 110) if headless).
     */
    fun centeredPosition(
        width: Int,
        height: Int,
        primary: ScreenRect?
    ): Pair<Int, Int> {
        if (primary == null) return 24 to 110
        val cx = (primary.x + (primary.width - width) / 2).coerceAtLeast(primary.x)
        val cy = (primary.y + (primary.height - height) / 2).coerceAtLeast(primary.y)
        return cx to cy
    }
}
