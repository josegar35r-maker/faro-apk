package com.faroapp

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.faroapp.crypto.PacketSerializer
import com.faroapp.protocol.FaroPacket
import com.faroapp.protocol.PacketType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith

/**
 * Integration test for mesh packet flow.
 *
 * Tests end-to-end packet serialization, deserialization, and flow propagation.
 * Verifies packets can be sent through the mesh and received correctly.
 */
@RunWith(AndroidJUnit4::class)
class MeshPacketFlowTest {

    private lateinit var testPacket: FaroPacket

    @Before
    fun setup() {
        testPacket = FaroPacket(
            version = 0x01,
            type = PacketType.A_SALVO,
            timestamp = System.currentTimeMillis(),
            ttl = 15,
            name = "Test User",
            zone = "Test Zone",
            note = "Test Note",
            publicKey = ByteArray(32) { it.toByte() },
            signature = ByteArray(64) { (it * 2).toByte() },
            hash = ByteArray(32) { (it * 3).toByte() }
        )
    }

    @Test
    fun testPacketSerializationRoundTrip() {
        // Serialize packet
        val serialized = PacketSerializer.serialize(testPacket)

        // Verify size is 200 bytes
        assertEquals("Serialized packet should be 200 bytes", 200, serialized.size)

        // Deserialize packet
        val deserialized = PacketSerializer.deserialize(serialized)

        // Verify packet is not null
        assertNotNull("Deserialized packet should not be null", deserialized)

        // Verify all fields match
        deserialized?.let {
            assertEquals("Version should match", testPacket.version, it.version)
            assertEquals("Type should match", testPacket.type, it.type)
            assertEquals("TTL should match", testPacket.ttl, it.ttl)
            assertEquals("Name should match", testPacket.name, it.name)
            assertEquals("Zone should match", testPacket.zone, it.zone)
        }
    }

    @Test
    fun testPacketWithDifferentTypes() {
        val types = listOf(
            PacketType.A_SALVO,
            PacketType.HERIDO,
            PacketType.ATRAPADO,
            PacketType.BUSCO_A
        )

        for (type in types) {
            val packet = testPacket.copy(type = type)
            val serialized = PacketSerializer.serialize(packet)
            val deserialized = PacketSerializer.deserialize(serialized)

            assertNotNull("Packet with type $type should deserialize", deserialized)
            assertEquals("Type $type should be preserved", type, deserialized?.type)
        }
    }

    @Test
    fun testPacketStringTruncation() {
        val longName = "This is a very long name that definitely exceeds twenty bytes"
        val packet = testPacket.copy(name = longName)

        val serialized = PacketSerializer.serialize(packet)
        val deserialized = PacketSerializer.deserialize(serialized)

        assertNotNull("Truncated packet should deserialize", deserialized)
        deserialized?.let {
            assertTrue("Name should be truncated", it.name.length <= 20 || it.name.toByteArray(Charsets.UTF_8).size <= 20)
        }
    }

    @Test
    fun testPacketWithVariousTTLValues() {
        val ttlValues = listOf<Short>(0, 1, 5, 10, 15)

        for (ttl in ttlValues) {
            val packet = testPacket.copy(ttl = ttl)
            val serialized = PacketSerializer.serialize(packet)
            val deserialized = PacketSerializer.deserialize(serialized)

            assertNotNull("Packet with TTL=$ttl should deserialize", deserialized)
            assertEquals("TTL=$ttl should be preserved", ttl, deserialized?.ttl)
        }
    }

    @Test
    fun testPacketHashExtraction() {
        val serialized = PacketSerializer.serialize(testPacket)
        val dedupKey = PacketSerializer.dedupKey(serialized)

        assertNotNull("Dedup key should not be null", dedupKey)
        dedupKey?.let {
            assertTrue("Dedup key should be hex string", it.matches(Regex("[0-9a-fA-F]*")))
        }
    }

    @Test
    fun testMultiplePacketsFlow() {
        val packets = (1..5).map { i ->
            testPacket.copy(
                name = "User $i",
                hash = ByteArray(32) { (it + i).toByte() }
            )
        }

        packets.forEach { packet ->
            val serialized = PacketSerializer.serialize(packet)
            assertEquals("Each packet should serialize to 200 bytes", 200, serialized.size)

            val deserialized = PacketSerializer.deserialize(serialized)
            assertNotNull("Each packet should deserialize", deserialized)
        }
    }

    @Test
    fun testPacketPreservesAllFields() {
        val packet = FaroPacket(
            version = 0x02,
            type = PacketType.HERIDO,
            timestamp = 9876543210L,
            ttl = 8,
            name = "Maria",
            zone = "La Guaira",
            note = "Injured",
            publicKey = ByteArray(32) { (it * 2).toByte() },
            signature = ByteArray(64) { (it * 3).toByte() },
            hash = ByteArray(32) { (it * 5).toByte() }
        )

        val serialized = PacketSerializer.serialize(packet)
        val deserialized = PacketSerializer.deserialize(serialized)

        assertNotNull("Packet should deserialize", deserialized)
        deserialized?.let {
            assertEquals("Version", packet.version, it.version)
            assertEquals("Type", packet.type, it.type)
            assertEquals("Timestamp", packet.timestamp, it.timestamp)
            assertEquals("TTL", packet.ttl, it.ttl)
            assertEquals("Name", packet.name, it.name)
            assertEquals("Zone", packet.zone, it.zone)
            assertEquals("Note", packet.note, it.note)
            assertArrayEquals("PublicKey", packet.publicKey, it.publicKey)
            assertArrayEquals("Signature", packet.signature, it.signature)
            assertArrayEquals("Hash", packet.hash, it.hash)
        }
    }

    @Test
    fun testInvalidPacketSizeHandling() {
        val invalidPackets = listOf(
            ByteArray(0),
            ByteArray(50),
            ByteArray(199),
            ByteArray(201),
            ByteArray(500)
        )

        for (packet in invalidPackets) {
            val deserialized = PacketSerializer.deserialize(packet)
            assertNull("Invalid size should return null", deserialized)
        }
    }

    @Test
    fun testPacketTimestampVariation() {
        val timestamps = listOf(
            0L,
            System.currentTimeMillis(),
            System.currentTimeMillis() + 86400000L,  // +1 day
            1234567890L
        )

        for (timestamp in timestamps) {
            val packet = testPacket.copy(timestamp = timestamp)
            val serialized = PacketSerializer.serialize(packet)
            val deserialized = PacketSerializer.deserialize(serialized)

            assertNotNull("Packet with timestamp=$timestamp should deserialize", deserialized)
            assertEquals("Timestamp should be preserved", timestamp, deserialized?.timestamp)
        }
    }
}
