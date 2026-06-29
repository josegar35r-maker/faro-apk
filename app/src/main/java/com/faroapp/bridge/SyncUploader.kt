package com.faroapp.bridge

import android.util.Log
import androidx.lifecycle.LifecycleCoroutineScope
import com.faroapp.db.PersonDao
import com.faroapp.db.PersonRecord
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

/**
 * Syncs pending (unsynced) person records to the Faro bridge.
 *
 * Observes BridgeDetector.hasInternet.
 * When internet is available: fetches pending records from PersonDao and uploads to endpoint.
 *
 * Endpoint: POST https://maritimexus.com/faro/api/batch
 * Payload: JSON {"records": [PersonRecord, ...]}
 * Timeouts: 10s connect + 10s read
 *
 * Success (HTTP 200): marks records as synced in DB.
 * Failure: logs silently, retries in next cycle (no infinite retry).
 *
 * Uses HttpURLConnection (native Android, NO OkHttp).
 */
class SyncUploader(
    private val personDao: PersonDao,
    private val bridgeDetector: BridgeDetector,
    private val lifecycleScope: LifecycleCoroutineScope
) {
    private val endpoint = "https://maritimexus.com/faro/api/batch"
    private val connectTimeout = 10_000  // 10 seconds
    private val readTimeout = 10_000     // 10 seconds

    // FAULT FIX H2: Add exponential backoff tracking
    private var lastSyncTime = 0L
    private var syncRetryDelayMs = 2_000L  // Start at 2 seconds
    private val maxSyncRetryDelayMs = 60_000L  // Max 60 seconds

    init {
        // Observe internet connectivity changes
        lifecycleScope.launch {
            bridgeDetector.hasInternet.collect { hasConnection ->
                if (hasConnection) {
                    // FAULT FIX H2: Check if enough time has passed for retry
                    val now = System.currentTimeMillis()
                    if (now - lastSyncTime >= syncRetryDelayMs) {
                        triggerSync()
                    }
                }
            }
        }
    }

    /**
     * Trigger a sync attempt.
     * Fetches pending records and uploads to bridge.
     * Runs in a coroutine to avoid blocking the UI thread.
     * FAULT FIX H2: Track sync time and implement backoff
     */
    fun triggerSync() {
        lifecycleScope.launch {
            try {
                val pendingRecords = personDao.getPendingSync()
                if (pendingRecords.isEmpty()) {
                    Log.d("SyncUploader", "No pending records to sync")
                    return@launch
                }

                val success = uploadBatch(pendingRecords)
                if (success) {
                    val hashes = pendingRecords.map { it.hash }
                    personDao.markSynced(hashes)
                    Log.d("SyncUploader", "Synced ${hashes.size} records")
                    // FAULT FIX H2: Reset backoff on success
                    lastSyncTime = System.currentTimeMillis()
                    syncRetryDelayMs = 2_000L
                } else {
                    Log.w("SyncUploader", "Upload failed, will retry with exponential backoff")
                    // FAULT FIX H2: Increase backoff delay
                    lastSyncTime = System.currentTimeMillis()
                    syncRetryDelayMs = minOf(syncRetryDelayMs * 2, maxSyncRetryDelayMs)
                }
            } catch (e: Exception) {
                // FAULT FIX M6: Structured error logging
                Log.w("SyncUploader", "Sync error: ${e.message}", e)
                // FAULT FIX H2: Also update backoff on exception
                lastSyncTime = System.currentTimeMillis()
                syncRetryDelayMs = minOf(syncRetryDelayMs * 2, maxSyncRetryDelayMs)
                // No crash, silently log and let next cycle retry
            }
        }
    }

    /**
     * Upload a batch of records to the bridge endpoint.
     * Constructs JSON payload and sends via HttpURLConnection.
     * Returns true on HTTP 200, false otherwise.
     * FAULT FIX M1: Ensure connection is always closed
     */
    private fun uploadBatch(records: List<PersonRecord>): Boolean {
        var connection: HttpURLConnection? = null
        return try {
            val json = buildPayload(records)
            connection = URL(endpoint).openConnection() as HttpURLConnection

            connection.apply {
                requestMethod = "POST"
                connectTimeout = this@SyncUploader.connectTimeout
                readTimeout = this@SyncUploader.readTimeout
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("User-Agent", "FaroAPK/1.0")
                doOutput = true
            }

            // Write JSON payload
            OutputStreamWriter(connection.outputStream).use { writer ->
                writer.write(json)
                writer.flush()
            }

            // Check response code
            val responseCode = connection.responseCode
            val success = (responseCode == HttpURLConnection.HTTP_OK)

            if (success) {
                Log.d("SyncUploader", "Upload success: HTTP $responseCode")
            } else {
                Log.w("SyncUploader", "Upload failed: HTTP $responseCode")
            }

            success
        } catch (e: Exception) {
            Log.w("SyncUploader", "Network error during upload: ${e.message}", e)
            false
        } finally {
            // FAULT FIX M1: Always disconnect in finally block
            try {
                connection?.disconnect()
            } catch (e: Exception) {
                Log.w("SyncUploader", "Error disconnecting: ${e.message}")
            }
        }
    }

    /**
     * Build JSON payload: {"records": [PersonRecord objects]}
     */
    private fun buildPayload(records: List<PersonRecord>): String {
        val payload = JSONObject()
        val recordsArray = JSONArray()

        for (record in records) {
            val recordJson = JSONObject().apply {
                put("hash", record.hash)
                put("type", record.type)
                put("name", record.name)
                put("zone", record.zone)
                put("note", record.note)
                put("timestamp", record.timestamp)
                put("publicKey", record.publicKey)
                put("hopCount", record.hopCount)
                put("synced", record.synced)
            }
            recordsArray.put(recordJson)
        }

        payload.put("records", recordsArray)
        return payload.toString()
    }
}
