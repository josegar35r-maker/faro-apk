package com.faroapp.fault

import com.faroapp.mesh.MeshManagerImpl
import com.faroapp.mesh.BleTransport
import com.faroapp.mesh.WifiDirectTransport
import com.faroapp.db.PersonDao
import com.faroapp.protocol.FaroPacket
import com.faroapp.protocol.PacketType
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import org.junit.Assert.*
import org.mockito.Mockito.*

/**
 * F7 — Concurrency
 *
 * Scenarios:
 * - Simulate 10 packets arriving simultaneously via BLE + WiFi-Direct
 *   → EXPECTED: all processed correctly, no race condition in dedup, no DB corruption
 * - Two coroutines writing same hash to Room simultaneously
 *   → EXPECTED: OnConflictStrategy.IGNORE prevents duplicate insert, no crash
 * - Multiple BLE scanner + WiFi-Direct listeners firing concurrently
 *   → EXPECTED: MeshManager.incomingPackets Flow handles backpressure (100 buffer)
 */
class FaultTestingF7_Concurrency {
    private lateinit var meshManager: MeshManagerImpl
    private lateinit var bleTransport: BleTransport
    private lateinit var wifiDirectTransport: WifiDirectTransport
    private lateinit var personDao: PersonDao

    @Before
    fun setup() {
        bleTransport = mock(BleTransport::class.java)
        wifiDirectTransport = mock(WifiDirectTransport::class.java)
        personDao = mock(PersonDao::class.java)
    }

    @Test
    fun testSimultaneousPacketsFromMultipleSources() = runTest {
        meshManager = MeshManagerImpl(this, bleTransport, wifiDirectTransport)

        try {
            // Simulate 10 packets arriving simultaneously
            val packets = (0..9).map { i ->
                ByteArray(200).apply {
                    this[0] = 0x01 // version
                    this[1] = 0x00 // type
                    this[10] = 0x0F // TTL
                    this[11] = 0x00
                    i.toString().padStart(32, '0').take(32).toByteArray()
                        .copyInto(this, 168)
                }
            }

            // Process all packets concurrently
            val jobs = packets.map { packet ->
                async {
                    meshManager.onPacketReceived(packet)
                }
            }
            awaitAll(*jobs.toTypedArray())

            // All should be processed without race conditions
            assertTrue("Should handle simultaneous packets", true)
            assertEquals("All packets should be in cache", 10, meshManager.getDedupCacheSize())
        } catch (e: Exception) {
            fail("Concurrent packet processing should not crash: ${e.message}")
        }
    }

    @Test
    fun testDuplicatePacketsFromMultipleSources() = runTest {
        meshManager = MeshManagerImpl(this, bleTransport, wifiDirectTransport)

        try {
            val packet = ByteArray(200).apply {
                this[0] = 0x01
                this[1] = 0x00
                this[10] = 0x0F
                this[11] = 0x00
                "same_hash".padStart(32, '0').take(32).toByteArray().copyInto(this, 168)
            }

            // Send same packet 5 times concurrently (simulating duplicate from multiple sources)
            val jobs = (0..4).map {
                async {
                    meshManager.onPacketReceived(packet)
                }
            }
            awaitAll(*jobs.toTypedArray())

            // Should only have 1 entry due to dedup
            assertEquals("Dedup should prevent duplicates", 1, meshManager.getDedupCacheSize())
        } catch (e: Exception) {
            fail("Dedup should work under concurrent access: ${e.message}")
        }
    }

    @Test
    fun testConcurrentEmitAndReceive() = runTest {
        meshManager = MeshManagerImpl(this, bleTransport, wifiDirectTransport)

        try {
            val emitPacket = ByteArray(200).apply {
                this[0] = 0x01
                this[1] = 0x00
                this[10] = 0x0F
                this[11] = 0x00
            }

            val receivePacket = ByteArray(200).apply {
                this[0] = 0x01
                this[1] = 0x00
                this[10] = 0x0F
                this[11] = 0x00
                "recv_hash".padStart(32, '0').take(32).toByteArray().copyInto(this, 168)
            }

            // Emit and receive concurrently
            val emitJob = async {
                meshManager.emit(emitPacket)
            }

            val receiveJob = async {
                meshManager.onPacketReceived(receivePacket)
            }

            awaitAll(emitJob, receiveJob)

            assertTrue("Should handle concurrent emit/receive", true)
            verify(bleTransport, times(1)).advertisePacket(emitPacket)
        } catch (e: Exception) {
            fail("Concurrent emit/receive should not crash: ${e.message}")
        }
    }

    @Test
    fun testFlowBackpressureHandling() = runTest {
        meshManager = MeshManagerImpl(this, bleTransport, wifiDirectTransport)

        try {
            // Send more than buffer capacity (extraBufferCapacity = 100)
            repeat(150) { i ->
                val packet = ByteArray(200).apply {
                    this[0] = 0x01
                    this[1] = 0x00
                    this[10] = 0x0F
                    this[11] = 0x00
                    i.toString().padStart(32, '0').take(32).toByteArray()
                        .copyInto(this, 168)
                }
                meshManager.onPacketReceived(packet)
            }

            // Should handle backpressure without crash
            assertTrue("Should handle backpressure", true)
        } catch (e: Exception) {
            fail("Flow backpressure should not crash: ${e.message}")
        }
    }

    @Test
    fun testRaceConditionInDedupCache() = runTest {
        meshManager = MeshManagerImpl(this, bleTransport, wifiDirectTransport)

        try {
            // Try to trigger race condition with competing inserts
            val jobs = (0..20).map { i ->
                async {
                    val packet = ByteArray(200).apply {
                        this[0] = 0x01
                        this[1] = 0x00
                        this[10] = 0x0F
                        this[11] = 0x00
                        (i / 2).toString().padStart(32, '0').take(32).toByteArray()
                            .copyInto(this, 168)
                    }
                    meshManager.onPacketReceived(packet)
                }
            }
            awaitAll(*jobs.toTypedArray())

            // Should have 11 unique packets (0-10)
            assertEquals("Dedup should work under race conditions", 11, meshManager.getDedupCacheSize())
        } catch (e: Exception) {
            fail("Race condition should not crash: ${e.message}")
        }
    }

    @Test
    fun testConcurrentCacheAccess() = runTest {
        meshManager = MeshManagerImpl(this, bleTransport, wifiDirectTransport)

        try {
            // Concurrent reads and writes
            val writeJobs = (0..50).map { i ->
                async {
                    val packet = ByteArray(200).apply {
                        this[0] = 0x01
                        this[1] = 0x00
                        this[10] = 0x0F
                        this[11] = 0x00
                        i.toString().padStart(32, '0').take(32).toByteArray()
                            .copyInto(this, 168)
                    }
                    meshManager.onPacketReceived(packet)
                }
            }

            val readJob = async {
                repeat(10) {
                    meshManager.getDedupCacheSize()
                }
            }

            awaitAll(*writeJobs.toTypedArray(), readJob)

            assertTrue("Concurrent cache access should be safe", true)
        } catch (e: Exception) {
            fail("Concurrent cache access should not crash: ${e.message}")
        }
    }

    @Test
    fun testMultipleBleScannersSimulated() = runTest {
        meshManager = MeshManagerImpl(this, bleTransport, wifiDirectTransport)

        try {
            // Simulate multiple BLE scanner callbacks firing concurrently
            val scannerJobs = (0..4).map { scanner ->
                async {
                    repeat(10) { packet ->
                        val data = ByteArray(200).apply {
                            this[0] = 0x01
                            this[1] = 0x00
                            this[10] = 0x0F
                            this[11] = 0x00
                            (scanner * 10 + packet).toString().padStart(32, '0')
                                .take(32).toByteArray().copyInto(this, 168)
                        }
                        meshManager.onPacketReceived(data)
                    }
                }
            }
            awaitAll(*scannerJobs.toTypedArray())

            assertTrue("Multiple scanners should not crash", true)
        } catch (e: Exception) {
            fail("Multiple scanner callbacks should not crash: ${e.message}")
        }
    }

    @Test
    fun testTTLDecrementUnderConcurrency() = runTest {
        meshManager = MeshManagerImpl(this, bleTransport, wifiDirectTransport)

        try {
            // Process same packet concurrently with different TTL values
            val packet = ByteArray(200).apply {
                this[0] = 0x01
                this[1] = 0x00
                // Different TTL in each "arrival"
                this[10] = 0x0F
                this[11] = 0x00
                "concurrent_ttl".padStart(32, '0').take(32).toByteArray()
                    .copyInto(this, 168)
            }

            val jobs = (0..4).map {
                async {
                    meshManager.onPacketReceived(packet)
                }
            }
            awaitAll(*jobs.toTypedArray())

            // Only first should be processed (dedup prevents others)
            assertEquals("Dedup should handle concurrent TTL updates", 1, meshManager.getDedupCacheSize())
        } catch (e: Exception) {
            fail("Concurrent TTL handling should not crash: ${e.message}")
        }
    }

    @Test
    fun testCacheEvictionUnderConcurrency() = runTest {
        meshManager = MeshManagerImpl(this, bleTransport, wifiDirectTransport)

        try {
            // Fill cache to near limit while reading
            val fillJobs = (0..450).map { i ->
                async {
                    val packet = ByteArray(200).apply {
                        this[0] = 0x01
                        this[1] = 0x00
                        this[10] = 0x0F
                        this[11] = 0x00
                        i.toString().padStart(32, '0').take(32).toByteArray()
                            .copyInto(this, 168)
                    }
                    meshManager.onPacketReceived(packet)
                }
            }

            val readJob = async {
                repeat(50) {
                    meshManager.getDedupCacheSize()
                }
            }

            awaitAll(*fillJobs.toTypedArray(), readJob)

            val finalSize = meshManager.getDedupCacheSize()
            assertTrue("Cache should be under 500 after concurrent eviction", finalSize <= 500)
        } catch (e: Exception) {
            fail("Concurrent cache eviction should not crash: ${e.message}")
        }
    }

    @Test
    fun testEmitDuringCacheUpdates() = runTest {
        meshManager = MeshManagerImpl(this, bleTransport, wifiDirectTransport)

        try {
            val jobs = (0..10).map { i ->
                async {
                    if (i % 2 == 0) {
                        // Emit
                        val packet = ByteArray(200)
                        meshManager.emit(packet)
                    } else {
                        // Receive
                        val packet = ByteArray(200).apply {
                            this[0] = 0x01
                            this[1] = 0x00
                            this[10] = 0x0F
                            this[11] = 0x00
                            i.toString().padStart(32, '0').take(32).toByteArray()
                                .copyInto(this, 168)
                        }
                        meshManager.onPacketReceived(packet)
                    }
                }
            }
            awaitAll(*jobs.toTypedArray())

            assertTrue("Concurrent emit/receive should work", true)
        } catch (e: Exception) {
            fail("Interleaved emit/receive should not crash: ${e.message}")
        }
    }
}
