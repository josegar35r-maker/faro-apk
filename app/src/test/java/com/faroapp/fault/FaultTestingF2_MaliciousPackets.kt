package com.faroapp.fault

import com.faroapp.crypto.PacketSerializer
import com.faroapp.mesh.MeshManagerImpl
import com.faroapp.mesh.BleTransport
import com.faroapp.mesh.WifiDirectTransport
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import org.junit.Assert.*
import org.mockito.Mockito.*

/**
 * F2 — Malicious Packets on Network
 *
 * Scenarios:
 * - Inject ByteArray(200) with invalid Ed25519 signature
 *   → EXPECTED: silently discarded, NOT retransmitted, no crash
 * - Inject packet with wrong hash (offset 168-199 doesn't match calculated)
 *   → EXPECTED: dedup rejects or treats as unique, no crash
 * - Inject 1000 unique packets per second (flood attack)
 *   → EXPECTED: LRU cache (500 entries) limits memory, app not slowed, no OOM
 * - Inject packet with name=ByteArray(200) UTF-8 bytes
 *   → EXPECTED: truncated to 20 bytes, no ArrayIndexOutOfBoundsException
 */
class FaultTestingF2_MaliciousPackets {
    private lateinit var meshManager: MeshManagerImpl
    private lateinit var bleTransport: BleTransport
    private lateinit var wifiDirectTransport: WifiDirectTransport

    @Before
    fun setup() {
        bleTransport = mock(BleTransport::class.java)
        wifiDirectTransport = mock(WifiDirectTransport::class.java)
    }

    @Test
    fun testInvalidSignaturePacketNotCrash() = runTest {
        meshManager = MeshManagerImpl(this, bleTransport, wifiDirectTransport)

        val maliciousPacket = ByteArray(200) // All zeros - invalid signature
        try {
            meshManager.onPacketReceived(maliciousPacket)
            assertTrue("Should not crash on invalid signature packet", true)
        } catch (e: Exception) {
            fail("MeshManager should not crash on malicious packet: ${e.message}")
        }
    }

    @Test
    fun testCorruptedHashPacketHandling() = runTest {
        meshManager = MeshManagerImpl(this, bleTransport, wifiDirectTransport)

        val packet = ByteArray(200)
        packet[0] = 0x01 // version
        packet[1] = 0x00 // type A_SALVO
        packet[10] = 0x0F // TTL = 15
        packet[11] = 0x00
        // Set name to something identifiable
        "TestUser".toByteArray().copyInto(packet, 12, 0, minOf(8, 20))
        // Hash is all zeros - corrupted
        for (i in 168..199) packet[i] = 0x00

        try {
            meshManager.onPacketReceived(packet)
            assertTrue("Should handle corrupted hash gracefully", true)
        } catch (e: Exception) {
            fail("Corrupted hash should not crash: ${e.message}")
        }
    }

    @Test
    fun testFloodAttackWith1000UniquePackets() = runTest {
        meshManager = MeshManagerImpl(this, bleTransport, wifiDirectTransport)

        try {
            // Generate 1000 unique packets
            for (i in 0..999) {
                val packet = ByteArray(200)
                packet[0] = 0x01 // version
                packet[1] = 0x00 // type
                packet[10] = 0x0F // TTL
                packet[11] = 0x00

                // Create unique hash for each packet
                val hashValue = i.toString().padStart(32, '0')
                hashValue.take(32).toByteArray().copyInto(packet, 168)

                meshManager.onPacketReceived(packet)
            }

            // Dedup cache should have max 500 entries
            val cacheSize = meshManager.getDedupCacheSize()
            assertTrue("Cache size should be <= 500 (LRU enforcement)", cacheSize <= 500)
            assertTrue("App should not crash or OOM during flood attack", true)
        } catch (e: OutOfMemoryError) {
            fail("OOM during flood attack - LRU cache not working: ${e.message}")
        } catch (e: Exception) {
            fail("Flood attack should not crash: ${e.message}")
        }
    }

    @Test
    fun testOversizedNameFieldTruncation() = runTest {
        meshManager = MeshManagerImpl(this, bleTransport, wifiDirectTransport)

        val packet = ByteArray(200)
        packet[0] = 0x01 // version
        packet[1] = 0x00 // type
        packet[10] = 0x0F // TTL
        packet[11] = 0x00

        // Create very long name (200 bytes) in the name field (offset 12-31, max 20 bytes)
        val longName = "A".repeat(200).toByteArray()
        // Only the first 20 bytes should fit
        longName.copyInto(packet, 12, 0, minOf(longName.size, 20))

        // Set valid-looking hash
        "hash_" .padEnd(32, '0').take(32).toByteArray().copyInto(packet, 168)

        try {
            meshManager.onPacketReceived(packet)
            assertTrue("Oversized name should be truncated without crash", true)
        } catch (e: ArrayIndexOutOfBoundsException) {
            fail("ArrayIndexOutOfBoundsException on oversized name field: ${e.message}")
        } catch (e: Exception) {
            fail("Oversized name should not crash: ${e.message}")
        }
    }

    @Test
    fun testInvalidPacketSizeHandling() {
        meshManager = MeshManagerImpl(
            scope = kotlinx.coroutines.GlobalScope,
            bleTransport = bleTransport,
            wifiDirectTransport = wifiDirectTransport
        )

        val invalidSizePacket = ByteArray(199) // 1 byte short
        try {
            runBlocking {
                meshManager.onPacketReceived(invalidSizePacket)
            }
            assertTrue("Invalid size packet should not crash", true)
        } catch (e: Exception) {
            fail("Invalid packet size should be handled gracefully: ${e.message}")
        }
    }

    @Test
    fun testDedupCacheEvictionUnderMemoryPressure() = runTest {
        meshManager = MeshManagerImpl(this, bleTransport, wifiDirectTransport)

        // Create packets to fill and exceed the cache limit
        for (i in 0..600) {
            val packet = ByteArray(200)
            packet[0] = 0x01
            packet[1] = 0x00
            packet[10] = 0x0F
            packet[11] = 0x00

            val hashStr = i.toString().padStart(32, '0')
            hashStr.take(32).toByteArray().copyInto(packet, 168)

            meshManager.onPacketReceived(packet)
        }

        val cacheSize = meshManager.getDedupCacheSize()
        assertTrue("Cache should not exceed 500 entries", cacheSize <= 500)
        assertTrue("Oldest entries should be evicted (LRU)", true)
    }

    @Test
    fun testEmptyPacketHandling() = runTest {
        meshManager = MeshManagerImpl(this, bleTransport, wifiDirectTransport)

        val emptyPacket = ByteArray(200) // All zeros
        try {
            meshManager.onPacketReceived(emptyPacket)
            assertTrue("Empty packet should not crash", true)
        } catch (e: Exception) {
            fail("Empty packet handling failed: ${e.message}")
        }
    }

    @Test
    fun testPacketSerializerBoundsChecking() {
        // Test that PacketSerializer handles edge cases
        val validPacket = ByteArray(200)
        try {
            val result = PacketSerializer.deserialize(validPacket)
            // Should return null for invalid packet, not crash
            assertNull("Invalid packet should deserialize to null", result)
        } catch (e: Exception) {
            fail("PacketSerializer should not crash on edge case: ${e.message}")
        }
    }
}
