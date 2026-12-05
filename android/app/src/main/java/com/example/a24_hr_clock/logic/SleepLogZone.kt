package com.example.a24_hr_clock.logic

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * The cache keeps each log's civil times in the zone where it was recorded. For display,
 * logs with known instants are moved to the phone's current zone, so after travel last
 * night's sleep sits at the right hours on today's clock. dateOfSleep stays as recorded.
 */
object SleepLogZone {
    private val civilFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS")

    fun toZone(log: SleepLogEntry, zone: ZoneId): SleepLogEntry {
        val start = log.startInstant ?: return log
        val end = log.endInstant ?: return log
        return try {
            log.copy(
                startTime = Instant.parse(start).atZone(zone).format(civilFormat),
                endTime = Instant.parse(end).atZone(zone).format(civilFormat)
            )
        } catch (_: Exception) {
            log
        }
    }

    fun toZone(logs: List<SleepLogEntry>, zone: ZoneId): List<SleepLogEntry> = logs.map { toZone(it, zone) }

    /** The current zone, re-emitted when the phone's time zone changes. */
    fun zoneFlow(context: Context): Flow<ZoneId> = callbackFlow {
        trySend(ZoneId.systemDefault())
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                // The extra carries the new zone even if this process's default hasn't updated yet.
                val zone = intent?.getStringExtra(Intent.EXTRA_TIMEZONE)
                    ?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault()
                trySend(zone)
            }
        }
        val app = context.applicationContext
        app.registerReceiver(receiver, IntentFilter(Intent.ACTION_TIMEZONE_CHANGED))
        awaitClose { app.unregisterReceiver(receiver) }
    }.distinctUntilChanged()
}
