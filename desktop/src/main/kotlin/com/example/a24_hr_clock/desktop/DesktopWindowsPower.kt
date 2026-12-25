package com.example.a24_hr_clock.desktop

import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.win32.W32APIOptions
import java.io.Closeable

sealed interface WindowsMutexResult {
    data class Acquired(val handle: Closeable) : WindowsMutexResult
    data object AlreadyExists : WindowsMutexResult
    data object Unavailable : WindowsMutexResult
}

/**
 * Windows-only power and process-lifecycle interop:
 * 1. Opts into Windows 11's PROCESS_POWER_THROTTLING_IGNORE_TIMER_RESOLUTION so
 *    jvm.dll / library timeBeginPeriod(1) calls cannot force the OS global interrupt
 *    tick from 15.6 ms down to 1.0 ms while the always-on-top clock window is visible.
 * 2. Provides an OS-kernel Named Mutex for atomic, crash-safe single-instance enforcement.
 */
object DesktopWindowsPower {
    private const val PROCESS_POWER_THROTTLING = 4
    private const val PROCESS_POWER_THROTTLING_CURRENT_VERSION = 1
    private const val PROCESS_POWER_THROTTLING_IGNORE_TIMER_RESOLUTION = 0x4
    private const val ERROR_ALREADY_EXISTS = 183

    fun isWindows(): Boolean =
        System.getProperty("os.name").orEmpty().lowercase().contains("win")

    @Structure.FieldOrder("Version", "ControlMask", "StateMask")
    open class ProcessPowerThrottlingState : Structure() {
        @JvmField var Version: Int = PROCESS_POWER_THROTTLING_CURRENT_VERSION
        @JvmField var ControlMask: Int = 0
        @JvmField var StateMask: Int = 0
    }

    private interface Kernel32Ext : Library {
        fun GetCurrentProcess(): Pointer
        fun SetProcessInformation(
            hProcess: Pointer,
            processInformationClass: Int,
            processInformation: ProcessPowerThrottlingState,
            processInformationSize: Int
        ): Boolean
        fun CreateMutexW(
            lpMutexAttributes: Pointer?,
            bInitialOwner: Boolean,
            lpName: String
        ): Pointer?
        fun CloseHandle(hObject: Pointer): Boolean

        companion object {
            val INSTANCE: Kernel32Ext by lazy {
                Native.load("kernel32", Kernel32Ext::class.java, W32APIOptions.UNICODE_OPTIONS)
            }
        }
    }

    /**
     * Tells Windows 11 to ignore any high-resolution (1 ms) timer requests made by this process.
     * Safe no-op returning false on macOS, Linux, and Windows 10.
     */
    fun enableIgnoreTimerResolution(): Boolean {
        if (!isWindows()) return false
        return runCatching {
            val state = ProcessPowerThrottlingState().apply {
                Version = PROCESS_POWER_THROTTLING_CURRENT_VERSION
                ControlMask = PROCESS_POWER_THROTTLING_IGNORE_TIMER_RESOLUTION
                StateMask = PROCESS_POWER_THROTTLING_IGNORE_TIMER_RESOLUTION
            }
            Kernel32Ext.INSTANCE.SetProcessInformation(
                Kernel32Ext.INSTANCE.GetCurrentProcess(),
                PROCESS_POWER_THROTTLING,
                state,
                state.size()
            )
        }.getOrDefault(false)
    }

    /**
     * Atomically creates or opens a per-session Windows Named Mutex.
     * Returns [WindowsMutexResult.AlreadyExists] if another process already holds [name].
     */
    fun tryAcquireWindowsMutex(name: String): WindowsMutexResult {
        if (!isWindows()) return WindowsMutexResult.Unavailable
        return runCatching {
            val handle = Kernel32Ext.INSTANCE.CreateMutexW(null, false, name)
            val err = Native.getLastError()
            if (handle == null || Pointer.nativeValue(handle) == 0L) {
                return@runCatching WindowsMutexResult.Unavailable
            }
            if (err == ERROR_ALREADY_EXISTS) {
                runCatching { Kernel32Ext.INSTANCE.CloseHandle(handle) }
                return@runCatching WindowsMutexResult.AlreadyExists
            }
            var closed = false
            WindowsMutexResult.Acquired(Closeable {
                if (!closed) {
                    closed = true
                    runCatching { Kernel32Ext.INSTANCE.CloseHandle(handle) }
                }
            })
        }.getOrDefault(WindowsMutexResult.Unavailable)
    }
}
