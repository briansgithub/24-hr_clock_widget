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
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicReference

/**
 * Ensures only one desktop clock instance runs per config directory.
 * On Windows, acquires an atomic kernel Named Mutex first (auto-released on crash) before
 * taking the cross-platform FileLock. When a second launch occurs, it signals the existing
 * instance over loopback to show/raise its window and exits cleanly instead of spawning
 * a duplicate JVM process.
 */
class DesktopSingleInstance private constructor(
    private val windowsMutex: Closeable?,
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
        runCatching { windowsMutex?.close() }
    }

    companion object {
        private const val LOCK_FILE = "instance.lock"
        private const val PORT_FILE = "instance.port"
        private const val ACTIVATE_CMD = "SHOW"

        /**
         * Attempts to claim the single-instance lock for [configDir].
         * Returns a [DesktopSingleInstance] handle if this process is the primary instance,
         * or `null` if an existing primary instance was detected and signaled to come to front.
         */
        fun tryAcquireOrActivate(configDir: Path): DesktopSingleInstance? {
            runCatching { Files.createDirectories(configDir) }
            val lockPath = configDir.resolve(LOCK_FILE)
            val portPath = configDir.resolve(PORT_FILE)

            // 1. Atomic Windows kernel mutex (prevents startup races & stale locks after crashes).
            val mutexHandle: Closeable? = when (val res = DesktopWindowsPower.tryAcquireWindowsMutex(mutexNameFor(configDir))) {
                is WindowsMutexResult.AlreadyExists -> {
                    signalExistingInstanceWithRetry(portPath)
                    return null
                }
                is WindowsMutexResult.Acquired -> res.handle
                WindowsMutexResult.Unavailable -> null
            }

            // 2. Cross-platform FileLock (with brief retry; fail-closed if another instance responds).
            var channel: FileChannel? = null
            for (attempt in 0 until 3) {
                channel = runCatching {
                    FileChannel.open(
                        lockPath,
                        StandardOpenOption.CREATE,
                        StandardOpenOption.WRITE
                    )
                }.getOrNull()
                if (channel != null) break
                runCatching { Thread.sleep(50L) }
            }

            if (channel == null) {
                if (signalExistingInstanceWithRetry(portPath)) {
                    runCatching { mutexHandle?.close() }
                    return null
                }
                return DesktopSingleInstance(mutexHandle, null, null, null, AtomicReference(null))
            }

            val lock = runCatching { channel.tryLock() }.getOrNull()
            if (lock == null) {
                runCatching { channel.close() }
                runCatching { mutexHandle?.close() }
                signalExistingInstanceWithRetry(portPath)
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

            return DesktopSingleInstance(mutexHandle, channel, lock, server, callbackRef)
        }

        internal fun mutexNameFor(configDir: Path): String {
            val normalized = runCatching { configDir.toAbsolutePath().normalize().toString().lowercase() }
                .getOrElse { configDir.toString().lowercase() }
            val digest = MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray(Charsets.UTF_8))
            val hex = digest.take(8).joinToString("") { "%02x".format(it) }
            return "Local\\24HourClock_$hex"
        }

        private fun signalExistingInstanceWithRetry(portPath: Path): Boolean {
            for (attempt in 0 until 5) {
                if (signalExistingInstance(portPath)) return true
                if (attempt < 4) runCatching { Thread.sleep(100L) }
            }
            return false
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
