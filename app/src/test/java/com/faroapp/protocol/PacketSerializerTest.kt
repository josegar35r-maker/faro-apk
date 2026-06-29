package com.faroapp.protocol

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class PacketSerializerTest {

    private fun createTestPacket(
        type: PacketType = PacketType.A_SALVO,
        ttl: Short = 15
    ): FaroPacket {
        return FaroPacket(
            version = 0x01,
            type = type,
            timestamp = 1234567890L,
            ttl = ttl,
            name = "Test User",
            zone = "Test Zone",
            note = "Test Note",
            publicKey = ByteArray(32) { it.toByte() },
            signature = ByteArray(64) { (it + 1).toByte() },
            hash = ByteArray(32) { (it + 2).toByte() }
        )
    }

    @Test
    fun testSerializeProducesExactly200Bytes() {
        val packet = createTestPacket()
        val serialized = PacketSerializer.serialize(packet)
        assertEquals(200, serialized.size)
    }

    @Test
    fun testSerializeVersion() {
        val packet = createTestPacket()
        val serialized = PacketSerializer.serialize(packet)
        assertEquals(0x01, serialized[0])
    }

    @Test
    fun testSerializeType() {
        val packet = createTestPacket(type = PacketType.ATRAPADO)
        val serialized = PacketSerializer.serialize(packet)
        assertEquals(PacketType.ATRAPADO.byte, serialized[1])
    }

    @Test
    fun testSerializeTimestamp() {
        val packet = createTestPacket()
        val serialized = PacketSerializer.serialize(packet)

        // Extract timestamp (little-endian at offset 2-9)
        var ts = 0L
        for (i in 0..7) {
            ts = ts or ((serialized[2 + i].toLong() and 0xFF) shl (i * 8))
        }
        assertEquals(1234567890L, ts)
    }

    @Test
    fun testSerializeTtl() {
        val packet = createTestPacket(ttl = 7)
        val serialized = PacketSerializer.serialize(packet)

        // Extract TTL (big-endian at offset 10-11)
        val ttl = (((serialized[10].toInt() and 0xFF) shl 8) or
                (serialized[11].toInt() and 0xFF)).toShort()
        assertEquals(7, ttl)
    }

    @Test
    fun testSerializeName() {
        val packet = createTestPacket()
        val serialized = PacketSerializer.serialize(packet)

        val nameBytesRaw = serialized.sliceArray(12..31)
        val name = nameBytesRaw.takeWhile { it != 0.toByte() }.toByteArray().toString(Charsets.UTF_8)
        assertEquals("Test User", name)
    }

    @Test
    fun testDeserializeValidPacket() {
        val original = createTestPacket()
        val serialized = PacketSerializer.serialize(original)

        val deserialized = PacketSerializer.deserialize(serialized)

        assertNotNull(deserialized)
        assertEquals(original.version, deserialized.version)
        assertEquals(original.type, deserialized.type)
        assertEquals(original.timestamp, deserialized.timestamp)
        assertEquals(original.ttl, deserialized.ttl)
        assertEquals(original.name, deserialized.name)
        assertEquals(original.zone, deserialized.zone)
    }

    @Test
    fun testDeserializeInvalidSize() {
        val tooSmallPacket = ByteArray(100)
        val deserialized = PacketSerializer.deserialize(tooSmallPacket)

        assertNull(deserialized)
    }

    @Test
    fun testDeserializeInvalidType() {
        val packet = ByteArray(200)
        packet[1] = 0xFF.toByte() // Invalid type

        val deserialized = PacketSerializer.deserialize(packet)

        assertNull(deserialized)
    }

    @Test
    fun testDedupKeyExtraction() {
        val packet = createTestPacket()
        val serialized = PacketSerializer.serialize(packet)

        val dedupKey = PacketSerializer.dedupKey(serialized)

        assertNotNull(dedupKey)
        // Hash is at offset 168-199 (32 bytes)
        // Dedup key should be hex representation
        assertEquals(64, dedupKey.length) // 32 bytes * 2 hex chars per byte
    }

    @Test
    fun testDedupKeyInvalidSize() {
        val tooSmallPacket = ByteArray(100)

        val dedupKey = PacketSerializer.dedupKey(tooSmallPacket)

        assertNull(dedupKey)
    }

    @Test
    fun testRoundTripSerialization() {
        val original = createTestPacket(type = PacketType.HERIDO, ttl = 12)
        val serialized = PacketSerializer.serialize(original)
        val deserialized = PacketSerializer.deserialize(serialized)

        assertNotNull(deserialized)
        assertEquals(original.version, deserialized.version)
        assertEquals(original.type, deserialized.type)
        assertEquals(original.ttl, deserialized.ttl)
        assertEquals(original.name, deserialized.name)
        assertEquals(original.zone, deserialized.zone)
        assertEquals(original.note, deserialized.note)
    }

    @Test
    fun testSerializeWithLongName() {
        val longName = "A".repeat(50) // Longer than 20 bytes
        val packet = createTestPacket().copy(name = longName)
        val serialized = PacketSerializer.serialize(packet)

        val nameBytesRaw = serialized.sliceArray(12..31)
        val name = nameBytesRaw.takeWhile { it != 0.toByte() }.toByteArray().toString(Charsets.UTF_8)

        // Should be truncated to 20 bytes
        assertEquals("A".repeat(20), name)
    }

    @Test
    fun testAllPacketTypes() {
        for (type in PacketType.values()) {
            val packet = createTestPacket(type = type)
            val serialized = PacketSerializer.serialize(packet)
            val deserialized = PacketSerializer.deserialize(serialized)

            assertNotNull(deserialized)
            assertEquals(type, deserialized.type)
        }
    }
}
