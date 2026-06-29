package com.faroapp.mesh

import android.util.Log
import com.faroapp.crypto.PacketSigner
import com.faroapp.crypto.PacketSerializer
import com.faroapp.protocol.FaroPacket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

class PacketRouter(
    private val scope: CoroutineScope,
    private val meshManager: MeshManager,
    private val bleTransport: BleTransport,
    private val wifiDirectTransport: WifiDirectTransport
) {
    companion object {
        private const val TAG = "PacketRouter"
    }

    private val _verifiedPackets = MutableSharedFlow<FaroPacket>(replay = 0, extraBufferCapacity = 100)
    val verifiedPackets: Flow<FaroPacket> = _verifiedPackets.asSharedFlow()

    /**
     * Start listening to incoming raw packets from MeshManager and route them.
     */
    fun start() {
        scope.launch {
            meshManager.incomingPackets.collect { raw ->
                try {
                    processIncomingPacket(raw)
                } catch (e: Exception) {
                    Log.w(TAG, "Error processing packet: ${e.message}")
                }
            }
        }
    }

    /**
     * Process a raw incoming packet:
     * 1. Verify Ed25519 signature (discard if invalid)
     * 2. Deserialize to FaroPacket
     * 3. Always emit to verified flow (→ DB storage)
     * 4. Retransmit only if TTL > 0
     */
    private suspend fun processIncomingPacket(raw: ByteArray) {
        try {
            if (raw.size != 200) {
                Log.w(TAG, "Invalid packet size: ${raw.size}")
                return
            }

            // Step 1: Verify signature
            if (!PacketSigner.verify(raw)) {
                Log.d(TAG, "Signature verification failed — packet discarded")
                return
            }

            // Step 2: Deserialize
            val packet = PacketSerializer.deserialize(raw) ?: run {
                Log.w(TAG, "Failed to deserialize packet")
                return
            }

            // Step 3: Always store in DB (even TTL=0 — this is the last hop)
            _verifiedPackets.emit(packet)
            Log.d(TAG, "Packet verified and stored: ${packet.type} from '${packet.name}' TTL=${packet.ttl}")

            // Step 4: Only relay if TTL > 0
            if (packet.ttl > 0) {
                retransmitPacket(raw)
            } else {
                Log.d(TAG, "TTL=0 — stored but not relayed")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error processing incoming packet: ${e.message}")
        }
    }

    /**
     * Retransmit a verified packet via both BLE and WiFi-Direct transports in parallel.
     */
    private fun retransmitPacket(packet: ByteArray) {
        try {
            // Retransmit via BLE
            bleTransport.advertisePacket(packet)

            // Retransmit via WiFi-Direct
            wifiDirectTransport.broadcastPacket(packet)

            Log.d(TAG, "Packet retransmitted via BLE and WiFi-Direct")
        } catch (e: Exception) {
            Log.w(TAG, "Error retransmitting packet: ${e.message}")
        }
    }
}
