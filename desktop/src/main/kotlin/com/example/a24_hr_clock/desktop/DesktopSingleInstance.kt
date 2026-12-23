package com.example.a24_hr_clock.desktop

import java.io.Closeable
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.util.concurrent.atomic.AtomicReference

/**
 * Ensures only one desktop clock instance runs per config directory.
 * When a second launch occurs (e.g., user clicks the taskbar shortcut while Startup already
 * launched the widget), it signals the existing instance over loopback to show/raise its window
 * and exits cleanly instead of spawning a duplicate tray icon and process.
 */
class DesktopSingleInstance private constructor(
    private val channel: FileChannel?,
    private val lock: FileLock?,
    private val serverSocket: ServerSocket?,
    private val activationCallback: AtomicReference<(() -> Unit)?>
) : Closeable {

    fun setActivationHandler(handler: () -> Unit) {
        activationCallback.set(handler)
    }

    override fun close() {
        activationCallback.set(null)
        runCatching { serverSocket?.close() }
        runCatching { lock?.release() }
        runCatching { channel?.close() }
    }

    companion object {
        private const val LOCK_FILE = "instance.lock"
        private const val PORT_FILE = "instance.port"
        private const val ACTIVATE_CMD = "SHOW"

        /**
         * Attempts to claim the single-instance lock for [configDir].
         * Returns a [DesktopSingleInstance] handle if this process is the primary instance,
         * or `null` if an existing primary instance was successfully signaled to come to front.
         */
        fun tryAcquireOrActivate(configDir: Path): DesktopSingleInstance? {
            runCatching { Files.createDirectories(configDir) }
            val lockPath = configDir.resolve(LOCK_FILE)
            val portPath = configDir.resolve(PORT_FILE)

            val channel = runCatching {
                FileChannel.open(
                    lockPath,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.WRITE
                )
            }.getOrNull() ?: return DesktopSingleInstance(null, null, null, AtomicReference(null))

            val lock = runCatching { channel.tryLock() }.getOrNull()
            if (lock == null) {
                runCatching { channel.close() }
                signalExistingInstance(portPath)
                return null
            }

            val callbackRef = AtomicReference<(() -> Unit)?>(null)
            val server = runCatching {
                ServerSocket(0, 4, InetAddress.getLoopbackAddress()).also { sock ->
                    Files.writeString(portPath, sock.localPort.toString())
                    Thread({
                        while (!sock.isClosed) {
                            val client = runCatching { sock.accept() }.getOrNull() ?: break
                            runCatching {
                                client.use { c ->
                                    c.soTimeout = 1000
                                    val line = c.getInputStream().bufferedReader().readLine()?.trim()
                                    if (line == ACTIVATE_CMD) {
                                        callbackRef.get()?.invoke()
                                    }
                                }
                            }
                        }
                    }, "clock-single-instance").apply {
                        isDaemon = true
                        start()
                    }
                }
            }.getOrNull()

            return DesktopSingleInstance(channel, lock, server, callbackRef)
        }

        private fun signalExistingInstance(portPath: Path): Boolean {
            val port = runCatching {
                if (!Files.exists(portPath)) return false
                Files.readString(portPath).trim().toIntOrNull()
            }.getOrNull() ?: return false
            if (port !in 1..65535) return false

            return runCatching {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(InetAddress.getLoopbackAddress(), port), 750)
                    socket.getOutputStream().write("$ACTIVATE_CMD\n".toByteArray(Charsets.UTF_8))
                    socket.getOutputStream().flush()
                }
                true
            }.getOrDefault(false)
        }
    }
}
