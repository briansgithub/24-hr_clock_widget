package com.example.a24_hr_clock.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.Locale

@Composable
fun BedtimeCountdownWindow(
    bedtimeGoalHours: Double,
    manualWakeTime: String,
    alwaysOnTop: Boolean,
    anchorX: Int,
    anchorY: Int,
    anchorSize: Int = 300,
    onCloseRequest: () -> Unit
) {
    // Self-contained 1-second ticker isolated to this small window so the main clock dial
    // does not re-render at 1 Hz when Bedtime Countdown is visible.
    var now by remember { mutableStateOf(ZonedDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000L)
            now = ZonedDateTime.now()
        }
    }
    val wakeParts = manualWakeTime.split(":")
    val wakeH = wakeParts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 7
    val wakeM = wakeParts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
    val goalMinutes = (bedtimeGoalHours * 60.0).toLong().coerceIn(300L, 840L)
    val wakeToday = now.toLocalDate().atTime(LocalTime.of(wakeH, wakeM)).atZone(now.zone)
    var targetBedtime = wakeToday.plusDays(1).minusMinutes(goalMinutes)
    if (Duration.between(now, targetBedtime).toHours() > 20) {
        targetBedtime = targetBedtime.minusDays(1)
    }
    val remaining = Duration.between(now, targetBedtime)
    val totalSec = remaining.seconds
    val overdue = totalSec < 0
    val absSec = kotlin.math.abs(totalSec)
    val hrs = absSec / 3600
    val mins = (absSec % 3600) / 60
    val secs = absSec % 60
    val formatted = if (overdue) {
        String.format(Locale.US, "-%d:%02d:%02d", hrs, mins, secs)
    } else {
        String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs)
    }

    val (initialX, initialY) = remember(anchorX, anchorY, anchorSize) {
        val (screens, primary) = DesktopWindowBounds.currentWorkAreas()
        DesktopWindowBounds.ensureVisibleOnScreens(
            x = anchorX + (anchorSize - 176) / 2,
            y = anchorY + anchorSize + 8,
            width = 176,
            height = 68,
            screens = screens,
            primary = primary
        )
    }
    val state = rememberWindowState(
        position = WindowPosition(initialX.dp, initialY.dp),
        width = 176.dp,
        height = 68.dp
    )

    Window(
        onCloseRequest = onCloseRequest,
        state = state,
        undecorated = true,
        transparent = true,
        alwaysOnTop = alwaysOnTop,
        resizable = false,
        title = "Bedtime Countdown"
    ) {
        WindowDraggableArea {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xD8151A24), RoundedCornerShape(14.dp))
                    .border(
                        width = 1.dp,
                        color = if (overdue) Color(0xAAFF6B6B) else Color(0x6655D6BE),
                        shape = RoundedCornerShape(14.dp)
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (overdue) "PAST BEDTIME" else "BEDTIME IN",
                    color = if (overdue) Color(0xFFFF7B83) else Color(0xFF9CA6B5),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = formatted,
                    color = Color(0xFFF3F5F7),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
