package com.faroapp.crypto

import com.faroapp.protocol.FaroPacket
import com.faroapp.protocol.PacketType
import org.junit.Assert.*
import org.junit.Test

class PacketSerializerTest {

    @Test
    fun testSerializeProducesExactly200Bytes() {
        val packet = FaroPacket(
            version = 0x01,
            type = PacketType.A_SALVO,
            timestamp = 1234567890L,
            ttl = 15,
            name = "Test User",
            zone = "Caracas",
            note = "Safe",
            publicKey = ByteArray(32) { it.toByte() },
            signature = ByteArray(64) { it.toByte() },
            hash = ByteArray(32) { it.toByte() }
        )

        val serialized = PacketSerializer.serialize(packet)
        assertEquals("Serialized packet should be exactly 200 bytes", 200, serialized.size)
    }

    @Test
    fun testDeserializeValidPacket() {
        val original = FaroPacket(
            version = 0x01,
            type = PacketType.HERIDO,
            timestamp = 9876543210L,
            ttl = 10,
            name = "Maria",
            zone = "La Guaira",
            note = "Injured",
            publicKey = ByteArray(32) { (it * 2).toByte() },
            signature = ByteArray(64) { (it * 3).toByte() },
            hash = ByteArray(32) { (it * 5).toByte() }
        )

        val serialized = PacketSerializer.serialize(original)
        val deserialized = PacketSerializer.deserialize(serialized)

        assertNotNull("Deserialized packet should not be null", deserialized)
        deserialized?.let {
            assertEquals("Version mismatch", original.version, it.version)
            assertEquals("Type mismatch", original.type, it.type)
            assertEquals("Timestamp mismatch", original.timestamp, it.timestamp)
            assertEquals("TTL mismatch", original.ttl, it.ttl)
            assertEquals("Name mismatch", original.name, it.name)
            assertEquals("Zone mismatch", original.zone, it.zone)
            assertEquals("Note mismatch", original.note, it.note)
            assertArrayEquals("PublicKey mismatch", original.publicKey, it.publicKey)
            assertArrayEquals("Signature mismatch", original.signature, it.signature)
            assertArrayEquals("Hash mismatch", original.hash, it.hash)
        }
    }

    @Test
    fun testNameTruncationTo20Bytes() {
        val longName = "This is a very long name that exceeds twenty bytes"
        val packet = FaroPacket(
            version = 0x01,
            type = PacketType.A_SALVO,
            timestamp = 100L,
            ttl = 15,
            name = longName,
            zone = "Zone",
            note = "",
            publicKey = ByteArray(32),
            signature = ByteArray(64),
            hash = ByteArray(32)
        )

        val serialized = PacketSerializer.serialize(packet)
        val deserialized = PacketSerializer.deserialize(serialized)

        assertNotNull(deserialized)
        deserialized?.let {
            assertTrue("Truncated name should be <= 20 bytes", it.name.toByteArray(Charsets.UTF_8).size <= 20)
        }
    }

    @Test
    fun testZoneTruncationTo20Bytes() {
        val longZone = "This zone name is definitely longer than twenty bytes total"
        val packet = FaroPacket(
            version = 0x01,
            type = PacketType.ATRAPADO,
            timestamp = 200L,
            ttl = 15,
            name = "User",
            zone = longZone,
            note = "",
            publicKey = ByteArray(32),
            signature = ByteArray(64),
            hash = ByteArray(32)
        )

        val serialized = PacketSerializer.serialize(packet)
        val deserialized = PacketSerializer.deserialize(serialized)

        assertNotNull(deserialized)
        deserialized?.let {
            assertTrue("Truncated zone should be <= 20 bytes", it.zone.toByteArray(Charsets.UTF_8).size <= 20)
        }
    }

    @Test
    fun testNoteTruncationTo20Bytes() {
        val longNote = "This is a very detailed note that is far too long to fit in the note field"
        val packet = FaroPacket(
            version = 0x01,
            type = PacketType.BUSQUEDA,
            timestamp = 300L,
            ttl = 15,
            name = "Searcher",
            zone = "Zone",
            note = longNote,
            publicKey = ByteArray(32),
            signature = ByteArray(64),
            hash = ByteArray(32)
        )

        val serialized = PacketSerializer.serialize(packet)
        val deserialized = PacketSerializer.deserialize(serialized)

        assertNotNull(deserialized)
        deserialized?.let {
            assertTrue("Truncated note should be <= 20 bytes", it.note.toByteArray(Charsets.UTF_8).size <= 20)
        }
    }

    @Test
    fun testRoundTripPreservesAllFields() {
        val packets = listOf(
            FaroPacket(
                version = 0x01,
                type = PacketType.A_SALVO,
                timestamp = 1000L,
                ttl = 15,
                name = "Alice",
                zone = "North",
                note = "OK",
                publicKey = ByteArray(32) { 1 },
                signature = ByteArray(64) { 2 },
                hash = ByteArray(32) { 3 }
            ),
            FaroPacket(
                version = 0x01,
                type = PacketType.HERIDO,
                timestamp = 2000L,
                ttl = 10,
                name = "Bob",
                zone = "South",
                note = "Hurt",
                publicKey = ByteArray(32) { 4 },
                signature = ByteArray(64) { 5 },
                hash = ByteArray(32) { 6 }
            ),
            FaroPacket(
                version = 0x01,
                type = PacketType.ATRAPADO,
                timestamp = 3000L,
                ttl = 5,
                name = "Charlie",
                zone = "East",
                note = "Trapped",
                publicKey = ByteArray(32) { 7 },
                signature = ByteArray(64) { 8 },
                hash = ByteArray(32) { 9 }
            )
        )

        for (original in packets) {
            val serialized = PacketSerializer.serialize(original)
            val deserialized = PacketSerializer.deserialize(serialized)

            assertEquals("Packet mismatch for ${original.name}", original, deserialized)
        }
    }

    @Test
    fun testDedupKeyExtractsHashCorrectly() {
        val packet = FaroPacket(
            version = 0x01,
            type = PacketType.A_SALVO,
            timestamp = 100L,
            ttl = 15,
            name = "User",
            zone = "Zone",
            note = "",
            publicKey = ByteArray(32),
            signature = ByteArray(64),
            hash = ByteArray(32) { (it * 2).toByte() }
        )

        val serialized = PacketSerializer.serialize(packet)
        val dedupKey = PacketSerializer.dedupKey(serialized)

        assertFalse("Dedup key should not be empty", dedupKey.isEmpty())
        assertEquals("Dedup key should be 64 hex chars (32 bytes)", 64, dedupKey.length)
        assertTrue("Dedup key should be lowercase hex", dedupKey.matches(Regex("[0-9a-f]{64}")))
    }

    @Test
    fun testDeserializeInvalidSizeReturnsNull() {
        val invalidSizes = listOf(0, 50, 199, 201, 500)

        for (size in invalidSizes) {
            val invalid = ByteArray(size)
            val result = PacketSerializer.deserialize(invalid)
            assertNull("Should return null for size $size", result)
        }
    }

    @Test
    fun testDeserializeInvalidTypeReturnsNull() {
        val packet = ByteArray(200)
        packet[0] = 0x01  // valid version
        packet[1] = 0xFF  // invalid type

        val result = PacketSerializer.deserialize(packet)
        assertNull("Should return null for invalid packet type", result)
    }

    @Test
    fun testCorruptBytesAreDetected() {
        val original = FaroPacket(
            version = 0x01,
            type = PacketType.A_SALVO,
            timestamp = 100L,
            ttl = 15,
            name = "Original",
            zone = "Zone",
            note = "Note",
            publicKey = ByteArray(32) { 1 },
            signature = ByteArray(64) { 2 },
            hash = ByteArray(32) { 3 }
        )

        val serialized = PacketSerializer.serialize(original).copyOf()
        serialized[50] = (serialized[50] + 1).toByte()  // corrupt a byte in the zone field

        val deserialized = PacketSerializer.deserialize(serialized)
        assertNotNull(deserialized)
        deserialized?.let {
            assertNotEquals("Zone should differ after corruption", original.zone, it.zone)
        }
    }

    @Test
    fun testEmptyStringsAreHandledCorrectly() {
        val packet = FaroPacket(
            version = 0x01,
            type = PacketType.A_SALVO,
            timestamp = 100L,
            ttl = 15,
            name = "",
            zone = "",
            note = "",
            publicKey = ByteArray(32),
            signature = ByteArray(64),
            hash = ByteArray(32)
        )

        val serialized = PacketSerializer.serialize(packet)
        val deserialized = PacketSerializer.deserialize(serialized)

        assertNotNull(deserialized)
        deserialized?.let {
            assertEquals("Empty name", "", it.name)
            assertEquals("Empty zone", "", it.zone)
            assertEquals("Empty note", "", it.note)
        }
    }

    @Test
    fun testAllPacketTypesSerializeCorrectly() {
        val types = listOf(
            PacketType.A_SALVO,
            PacketType.HERIDO,
            PacketType.ATRAPADO,
            PacketType.BUSQUEDA
        )

        for (type in types) {
            val packet = FaroPacket(
                version = 0x01,
                type = type,
                timestamp = 100L,
                ttl = 15,
                name = "Test",
                zone = "Zone",
                note = "Note",
                publicKey = ByteArray(32),
                signature = ByteArray(64),
                hash = ByteArray(32)
            )

            val serialized = PacketSerializer.serialize(packet)
            val deserialized = PacketSerializer.deserialize(serialized)

            assertNotNull("Should deserialize type ${type.name}", deserialized)
            assertEquals("Type mismatch for ${type.name}", type, deserialized?.type)
        }
    }
}
