package com.faroapp.mesh

import android.util.Log
import com.faroapp.crypto.PacketSerializer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.util.LinkedHashMap

class MeshManagerImpl(
    private val scope: CoroutineScope,
    private val bleTransport: BleTransport,
    private val wifiDirectTransport: WifiDirectTransport
) : MeshManager {
    companion object {
        private const val TAG = "MeshManagerImpl"
        private const val DEDUP_CACHE_SIZE = 500
    }

    // LRU Cache for deduplication: hash hex string -> timestamp
    private val dedupCache = object : LinkedHashMap<String, Long>(DEDUP_CACHE_SIZE, 0.75f, false) {
        override fun removeEldestEntry(eldest: Map.Entry<String, Long>?): Boolean {
            return size > DEDUP_CACHE_SIZE
        }
    }

    private val _incomingPackets = MutableSharedFlow<ByteArray>(replay = 0, extraBufferCapacity = 100)
    override val incomingPackets: Flow<ByteArray> = _incomingPackets.asSharedFlow()

    private var peerCount = 0
    private var reachableCount = 0

    /**
     * Handle an incoming raw packet.
     * - Dedup check (always cache, even TTL=0, to prevent re-processing)
     * - Decrement TTL
     * - Emit to PacketRouter (which decides whether to retransmit based on TTL)
     */
    suspend fun onPacketReceived(raw: ByteArray) {
        try {
            if (raw.size != 200) return

            val dedupKey = PacketSerializer.dedupKey(raw) ?: return

            if (dedupCache.containsKey(dedupKey)) {
                Log.d(TAG, "Duplicate packet dropped: $dedupKey")
                return
            }
            // Cache BEFORE acting so re-entrant calls are deduplicated
            dedupCache[dedupKey] = System.currentTimeMillis()

            // Extract TTL from offset 10-11 (big-endian short)
            val ttlRaw = ((raw[10].toInt() and 0xFF) shl 8) or (raw[11].toInt() and 0xFF)
            var ttl = ttlRaw.toShort()

            // ATRAPADO (0x03) priority: reset TTL to max for wider propagation
            val packetType = raw[1]
            if (packetType == 0x03.toByte() && ttl < 15) {
                ttl = 15
                Log.d(TAG, "ATRAPADO packet — TTL reset to 15")
            }

            // Decrement TTL; floor at 0 (PacketRouter will store but not relay)
            val newTtl = maxOf((ttl - 1).toShort(), 0.toShort())

            val updatedPacket = raw.copyOf()
            updatedPacket[10] = ((newTtl.toInt() shr 8) and 0xFF).toByte()
            updatedPacket[11] = (newTtl.toInt() and 0xFF).toByte()

            // Always emit — PacketRouter stores in DB regardless of TTL
            _incomingPackets.emit(updatedPacket)

            Log.d(TAG, "Packet accepted: $dedupKey (TTL $ttl → $newTtl)")
        } catch (e: Exception) {
            Log.w(TAG, "Error processing incoming packet: ${e.message}")
        }
    }

    /**
     * Emit a locally-created packet to the mesh.
     * Also caches dedup key so the originating device doesn't re-process its own echo.
     */
    override fun emit(packet: ByteArray) {
        if (packet.size != 200) return

        try {
            // Prevent our own packet from re-entering when it echoes back via BLE/WiFi
            val key = PacketSerializer.dedupKey(packet)
            if (key != null) dedupCache[key] = System.currentTimeMillis()

            bleTransport.advertisePacket(packet)
            wifiDirectTransport.broadcastPacket(packet)
            Log.d(TAG, "Packet emitted via BLE and WiFi-Direct")
        } catch (e: Exception) {
            Log.w(TAG, "Error emitting packet: ${e.message}")
        }
    }

    override fun getPeerCount(): Int = peerCount

    override fun getReachableCount(): Int = reachableCount

    /**
     * Update peer count (called by framework when peer status changes).
     */
    fun updatePeerCount(count: Int) {
        peerCount = count
        Log.d(TAG, "Peer count updated: $peerCount")
    }

    /**
     * Update reachable count (called by framework when reachability changes).
     */
    fun updateReachableCount(count: Int) {
        reachableCount = count
        Log.d(TAG, "Reachable count updated: $reachableCount")
    }

    /**
     * Clear dedup cache (useful for testing or resetting state).
     */
    fun clearDedupCache() {
        dedupCache.clear()
        Log.d(TAG, "Dedup cache cleared")
    }

    /**
     * Get current dedup cache size.
     */
    fun getDedupCacheSize(): Int = dedupCache.size
}
