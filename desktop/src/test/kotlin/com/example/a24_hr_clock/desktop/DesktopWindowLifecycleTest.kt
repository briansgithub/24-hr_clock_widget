package com.example.a24_hr_clock.desktop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class DesktopWindowLifecycleTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun clampsOffScreenSecondMonitorCoordinatesBackOntoSingleDisplay() {
        val single1080 = ScreenRect(0, 0, 1920, 1040)
        val (x1, y1) = DesktopWindowBounds.ensureVisibleOnScreens(
            x = 3120,
            y = 1,
            width = 674,
            height = 674,
            screens = listOf(single1080),
            primary = single1080
        )
        assertTrue("Expected x inside 0..1246, got $x1", x1 in 0..(1920 - 674))
        assertTrue("Expected y inside 0..366, got $y1", y1 in 0..(1040 - 674))
        assertTrue(DesktopWindowBounds.isVisibleOnScreens(x1, y1, 674, 674, listOf(single1080)))

        // 125% DPI logical work area on a 1920x1080 laptop display (1536x824)
        val single125Dpi = ScreenRect(0, 0, 1536, 824)
        val (x2, y2) = DesktopWindowBounds.ensureVisibleOnScreens(
            x = 3120,
            y = 1,
            width = 674,
            height = 674,
            screens = listOf(single125Dpi),
            primary = single125Dpi
        )
        assertTrue("Expected x inside 0..862, got $x2", x2 in 0..(1536 - 674))
        assertTrue("Expected y inside 0..150, got $y2", y2 in 0..(824 - 674))
    }

    @Test
    fun preservesValidMultiMonitorCoordinatesWhenSecondaryMonitorIsActive() {
        val primary = ScreenRect(0, 0, 1920, 1040)
        val secondary = ScreenRect(1920, -375, 1920, 1040)
        val screens = listOf(primary, secondary)

        val (x, y) = DesktopWindowBounds.ensureVisibleOnScreens(
            x = 3120,
            y = 1,
            width = 674,
            height = 674,
            screens = screens,
            primary = primary
        )
        assertEquals(3120, x)
        assertEquals(1, y)
    }

    @Test
    fun handlesNegativeOffScreenAndOversizedWindowGracefully() {
        val smallScreen = ScreenRect(0, 0, 640, 480)
        assertFalse(DesktopWindowBounds.isVisibleOnScreens(-1200, -900, 300, 300, listOf(smallScreen)))

        val (x, y) = DesktopWindowBounds.ensureVisibleOnScreens(
            x = -1200,
            y = -900,
            width = 800,
            height = 800,
            screens = listOf(smallScreen),
            primary = smallScreen
        )
        assertEquals(0, x)
        assertEquals(0, y)

        val (cx, cy) = DesktopWindowBounds.centeredPosition(300, 300, ScreenRect(0, 0, 1920, 1040))
        assertEquals(810, cx)
        assertEquals(370, cy)
    }

    @Test
    fun loadsLegacySettingsJsonWithRemovedPythonHealthStatePathKey() {
        val dir = tempFolder.root.toPath()
        val legacyJson = """
            {
                "alwaysOnTop": false,
                "idleTransparent": true,
                "windowX": 3120,
                "windowY": 1,
                "windowSize": 674,
                "pythonHealthStatePath": "C:\\Users\\user1\\Desktop\\Projects\\24-hr_clock_widget\\python\\health_state.json"
            }
        """.trimIndent()
        Files.writeString(dir.resolve("settings.json"), legacyJson)

        val store = DesktopConfigStore(dir)
        val loaded = store.loadPreferences()
        assertFalse(loaded.alwaysOnTop)
        assertEquals(3120, loaded.windowX)
        assertEquals(1, loaded.windowY)
        assertEquals(674, loaded.windowSize)
        assertEquals("", loaded.sleepCachePath)
    }

    @Test
    fun singleInstanceSignalsFirstInstanceOnSecondLaunch() {
        val dir = tempFolder.root.toPath()
        val first = DesktopSingleInstance.tryAcquireOrActivate(dir)
        assertNotNull("Primary instance should acquire lock", first)
        first!!.use { guard ->
            val activated = CountDownLatch(1)
            guard.setActivationHandler { activated.countDown() }

            val second = DesktopSingleInstance.tryAcquireOrActivate(dir)
            assertNull("Secondary launch should defer to primary instance", second)
            assertTrue("Primary instance should receive SHOW activation signal", activated.await(3, TimeUnit.SECONDS))
        }
    }

    @Test
    fun windowsPowerHelperInvokesSafelyAndDetectsDuplicateMutex() {
        // Must never throw on any OS; returns true on Windows 11, false elsewhere.
        DesktopWindowsPower.enableIgnoreTimerResolution()

        if (DesktopWindowsPower.isWindows()) {
            val name = DesktopSingleInstance.mutexNameFor(tempFolder.root.toPath())
            val first = DesktopWindowsPower.tryAcquireWindowsMutex(name)
            assertTrue("First mutex acquire should succeed, got $first", first is WindowsMutexResult.Acquired)
            (first as WindowsMutexResult.Acquired).handle.use {
                val second = DesktopWindowsPower.tryAcquireWindowsMutex(name)
                assertEquals(WindowsMutexResult.AlreadyExists, second)
            }
            val third = DesktopWindowsPower.tryAcquireWindowsMutex(name)
            assertTrue("Mutex should be re-acquirable after close, got $third", third is WindowsMutexResult.Acquired)
            (third as WindowsMutexResult.Acquired).handle.close()
        }
    }
}
