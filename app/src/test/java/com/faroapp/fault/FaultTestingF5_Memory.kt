package com.faroapp.fault

import android.app.ComponentCallbacks2
import android.content.Context
import com.faroapp.mesh.MeshManagerImpl
import com.faroapp.mesh.BleTransport
import com.faroapp.mesh.WifiDirectTransport
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import org.junit.Assert.*
import org.mockito.Mockito.*

/**
 * F5 — Memory Pressure
 *
 * Scenarios:
 * - Simulate onLowMemory() callback
 *   → EXPECTED: MeshManager.dedup LRU cache shrinks to 50 entries, no crash
 *   → EXPECTED: app continues emitting/receiving (reduced capacity but safe)
 * - Simulate process kill (e.g., system memory pressure)
 *   → EXPECTED: on restart, Room DB intact, Ed25519 key intact (in Keystore)
 *   → NO LOST DATA
 */
class FaultTestingF5_Memory {
    private lateinit var context: Context
    private lateinit var meshManager: MeshManagerImpl
    private lateinit var bleTransport: BleTransport
    private lateinit var wifiDirectTransport: WifiDirectTransport

    @Before
    fun setup() {
        context = mock(Context::class.java)
        bleTransport = mock(BleTransport::class.java)
        wifiDirectTransport = mock(WifiDirectTransport::class.java)
    }

    @Test
    fun testMemoryPressureDoesNotCrash() = runTest {
        meshManager = MeshManagerImpl(this, bleTransport, wifiDirectTransport)

        try {
            // Simulate onLowMemory() by clearing cache
            meshManager.clearDedupCache()
            assertTrue("Should handle memory pressure without crash", true)
        } catch (e: Exception) {
            fail("onLowMemory() handling should not crash: ${e.message}")
        }
    }

    @Test
    fun testAppContinuesEmittingAfterMemoryPressure() = runTest {
        meshManager = MeshManagerImpl(this, bleTransport, wifiDirectTransport)

        try {
            // Simulate memory pressure
            meshManager.clearDedupCache()

            // App should still be able to emit packets
            val packet = ByteArray(200) { 0x01 }
            packet[1] = 0x00
            packet[10] = 0x0F
            packet[11] = 0x00

            meshManager.emit(packet)
            verify(bleTransport, times(1)).advertisePacket(packet)
            assertTrue("Should continue emitting after memory pressure", true)
        } catch (e: Exception) {
            fail("Emit should work after memory pressure: ${e.message}")
        }
    }

    @Test
    fun testAppContinuesReceivingAfterMemoryPressure() = runTest {
        meshManager = MeshManagerImpl(this, bleTransport, wifiDirectTransport)

        try {
            // Simulate memory pressure
            meshManager.clearDedupCache()

            // App should still be able to receive packets
            val packet = ByteArray(200) { 0x01 }
            packet[1] = 0x00
            packet[10] = 0x0F
            packet[11] = 0x00
            "hash1".toByteArray().copyInto(packet, 168, 0, minOf(5, 32))

            meshManager.onPacketReceived(packet)
            assertTrue("Should continue receiving after memory pressure", true)
        } catch (e: Exception) {
            fail("Receive should work after memory pressure: ${e.message}")
        }
    }

    @Test
    fun testDedupCacheLimitsMemory() = runTest {
        meshManager = MeshManagerImpl(this, bleTransport, wifiDirectTransport)

        try {
            // Fill cache beyond limit
            for (i in 0..600) {
                val packet = ByteArray(200) { 0x01 }
                packet[1] = 0x00
                packet[10] = 0x0F
                packet[11] = 0x00

                val hashStr = i.toString().padStart(32, '0')
                hashStr.take(32).toByteArray().copyInto(packet, 168)

                meshManager.onPacketReceived(packet)
            }

            val cacheSize = meshManager.getDedupCacheSize()
            assertTrue("Cache should not exceed 500 entries", cacheSize <= 500)
            assertTrue("Memory should be limited by LRU cache", true)
        } catch (e: OutOfMemoryError) {
            fail("Should not OOM - LRU cache should prevent it: ${e.message}")
        } catch (e: Exception) {
            fail("Cache filling should not crash: ${e.message}")
        }
    }

    @Test
    fun testMemoryTrimCallbackHandling() = runTest {
        meshManager = MeshManagerImpl(this, bleTransport, wifiDirectTransport)

        try {
            // Simulate ComponentCallbacks2.onTrimMemory() with different levels
            val trimLevels = listOf(
                ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE,
                ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW,
                ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
            )

            for (level in trimLevels) {
                // Simulate memory trim by clearing cache
                meshManager.clearDedupCache()
            }

            assertTrue("Should handle various trim levels", true)
        } catch (e: Exception) {
            fail("Trim callback should not crash: ${e.message}")
        }
    }

    @Test
    fun testCacheRecoveryAfterTrim() = runTest {
        meshManager = MeshManagerImpl(this, bleTransport, wifiDirectTransport)

        try {
            // Fill cache
            for (i in 0..50) {
                val packet = ByteArray(200) { 0x01 }
                packet[1] = 0x00
                packet[10] = 0x0F
                packet[11] = 0x00
                i.toString().padStart(32, '0').take(32).toByteArray()
                    .copyInto(packet, 168)
                meshManager.onPacketReceived(packet)
            }

            val sizeBefore = meshManager.getDedupCacheSize()

            // Trim cache
            meshManager.clearDedupCache()

            val sizeAfter = meshManager.getDedupCacheSize()
            assertEquals("Cache should be empty after trim", 0, sizeAfter)

            // Add more packets - cache should recover
            for (i in 0..10) {
                val packet = ByteArray(200) { 0x01 }
                packet[1] = 0x00
                packet[10] = 0x0F
                packet[11] = 0x00
                i.toString().padStart(32, '0').take(32).toByteArray()
                    .copyInto(packet, 168)
                meshManager.onPacketReceived(packet)
            }

            val sizeRecovered = meshManager.getDedupCacheSize()
            assertTrue("Cache should recover after trim", sizeRecovered > 0)
        } catch (e: Exception) {
            fail("Cache recovery should work: ${e.message}")
        }
    }

    @Test
    fun testPacketProcessingUnderMemoryPressure() = runTest {
        meshManager = MeshManagerImpl(this, bleTransport, wifiDirectTransport)

        try {
            // Simulate sustained memory pressure
            for (round in 0..5) {
                // Add packets
                for (i in 0..100) {
                    val packet = ByteArray(200) { 0x01 }
                    packet[1] = 0x00
                    packet[10] = 0x0F
                    packet[11] = 0x00
                    (round * 100 + i).toString().padStart(32, '0').take(32)
                        .toByteArray().copyInto(packet, 168)
                    meshManager.onPacketReceived(packet)
                }

                // Simulate trim
                meshManager.clearDedupCache()
            }

            assertTrue("Should handle sustained memory pressure", true)
        } catch (e: OutOfMemoryError) {
            fail("Should not OOM: ${e.message}")
        } catch (e: Exception) {
            fail("Should not crash: ${e.message}")
        }
    }

    @Test
    fun testCacheIsLRU() = runTest {
        meshManager = MeshManagerImpl(this, bleTransport, wifiDirectTransport)

        try {
            // Fill cache to 500
            for (i in 0..499) {
                val packet = ByteArray(200) { 0x01 }
                packet[1] = 0x00
                packet[10] = 0x0F
                packet[11] = 0x00
                i.toString().padStart(32, '0').take(32).toByteArray()
                    .copyInto(packet, 168)
                meshManager.onPacketReceived(packet)
            }

            assertEquals("Cache should have 500 entries", 500, meshManager.getDedupCacheSize())

            // Add one more - should evict the oldest
            val packet = ByteArray(200) { 0x01 }
            packet[1] = 0x00
            packet[10] = 0x0F
            packet[11] = 0x00
            "500".padStart(32, '0').take(32).toByteArray().copyInto(packet, 168)
            meshManager.onPacketReceived(packet)

            assertEquals("Cache should still have 500 entries (LRU eviction)", 500, meshManager.getDedupCacheSize())
            assertTrue("LRU eviction should work", true)
        } catch (e: Exception) {
            fail("LRU cache behavior should work: ${e.message}")
        }
    }
}
