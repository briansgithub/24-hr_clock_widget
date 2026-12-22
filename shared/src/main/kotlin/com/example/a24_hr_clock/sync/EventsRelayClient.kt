package com.example.a24_hr_clock.sync

import com.example.a24_hr_clock.logic.awaitResponse
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

sealed interface EventsPushResult {
    data class Synced(val revision: String, val updatedAtMillis: Long, val changed: Boolean) : EventsPushResult
    data object Unauthorized : EventsPushResult
    data object NotConfigured : EventsPushResult
    data class Error(val code: Int, val message: String) : EventsPushResult
}

sealed interface EventsFetchResult {
    data class Updated(val snapshot: SyncedEventsSnapshot, val etag: String) : EventsFetchResult
    data class NotModified(val etag: String) : EventsFetchResult
    data object Empty : EventsFetchResult
    data object Unauthorized : EventsFetchResult
    data object NotConfigured : EventsFetchResult
    data class Error(val code: Int, val message: String) : EventsFetchResult
}

/**
 * Shared HTTP client for the Cloudflare Worker `/v1/events/snapshot` endpoint.
 * Used by Android (PUT publisher) and Compose Desktop (conditional GET poller).
 */
class EventsRelayClient(
    private val client: OkHttpClient = defaultClient(),
    private val allowInsecureLocalhost: Boolean = false
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun pushSnapshot(
        baseUrl: String,
        bearerToken: String,
        snapshot: SyncedEventsSnapshot
    ): EventsPushResult {
        val url = snapshotUrl(baseUrl) ?: return EventsPushResult.Error(0, "Invalid relay URL")
        if (bearerToken.isBlank()) return EventsPushResult.NotConfigured

        val bodyJson = json.encodeToString(snapshot)
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer ${bearerToken.trim()}")
            .header("Accept", "application/json")
            .put(bodyJson.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        return try {
            client.newCall(request).awaitResponse().use { response ->
                val text = response.body?.string().orEmpty()
                when {
                    response.isSuccessful -> {
                        val parsed = json.decodeFromString<SyncPushResponse>(text)
                        EventsPushResult.Synced(parsed.revision, parsed.updatedAtMillis, parsed.changed)
                    }
                    response.code == 401 -> EventsPushResult.Unauthorized
                    response.code == 503 && text.contains("sync_not_configured") -> EventsPushResult.NotConfigured
                    else -> EventsPushResult.Error(response.code, text.ifBlank { "HTTP ${response.code}" })
                }
            }
        } catch (e: IOException) {
            EventsPushResult.Error(0, e.message ?: "Network error")
        } catch (e: Exception) {
            EventsPushResult.Error(0, e.message ?: "Decode error")
        }
    }

    suspend fun fetchSnapshot(
        baseUrl: String,
        bearerToken: String,
        ifNoneMatch: String? = null
    ): EventsFetchResult {
        val url = snapshotUrl(baseUrl) ?: return EventsFetchResult.Error(0, "Invalid relay URL")
        if (bearerToken.isBlank()) return EventsFetchResult.NotConfigured

        val builder = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer ${bearerToken.trim()}")
            .header("Accept", "application/json")
            .get()
        if (!ifNoneMatch.isNullOrBlank()) {
            val normalized = normalizeEtag(ifNoneMatch)
            if (normalized.isNotEmpty()) {
                builder.header("If-None-Match", "\"$normalized\"")
            }
        }

        return try {
            client.newCall(builder.build()).awaitResponse().use { response ->
                val etag = normalizeEtag(response.header("ETag").orEmpty())
                if (response.code == 304) {
                    return EventsFetchResult.NotModified(etag.ifBlank { normalizeEtag(ifNoneMatch.orEmpty()) })
                }
                val text = response.body?.string().orEmpty()
                when {
                    response.isSuccessful -> {
                        val parsed = json.decodeFromString<SyncedEventsSnapshot>(text)
                        EventsFetchResult.Updated(parsed, etag.ifBlank { parsed.revision })
                    }
                    response.code == 404 -> EventsFetchResult.Empty
                    response.code == 401 -> EventsFetchResult.Unauthorized
                    response.code == 503 && text.contains("sync_not_configured") -> EventsFetchResult.NotConfigured
                    else -> EventsFetchResult.Error(response.code, text.ifBlank { "HTTP ${response.code}" })
                }
            }
        } catch (e: IOException) {
            EventsFetchResult.Error(0, e.message ?: "Network error")
        } catch (e: Exception) {
            EventsFetchResult.Error(0, e.message ?: "Decode error")
        }
    }

    private fun normalizeEtag(raw: String): String =
        raw.trim().removePrefix("W/").trim().removeSurrounding("\"")

    private fun snapshotUrl(baseUrl: String): String? {
        val trimmed = baseUrl.trim().trimEnd('/')
        if (trimmed.isBlank()) return null
        val isHttps = trimmed.startsWith("https://")
        val isLocalHttp = allowInsecureLocalhost && (
            trimmed.startsWith("http://localhost:") ||
                trimmed.startsWith("http://127.0.0.1:")
            )
        if (!isHttps && !isLocalHttp) return null
        return "$trimmed$SNAPSHOT_PATH"
    }

    companion object {
        const val SNAPSHOT_PATH = "/v1/events/snapshot"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .callTimeout(20, TimeUnit.SECONDS)
            .build()
    }
}
