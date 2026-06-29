package com.faroapp.crypto

import com.faroapp.protocol.FaroPacket
import com.faroapp.protocol.PacketType
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest

/**
 * PacketSerializer handles binary serialization/deserialization of FaroPacket.
 * Produces exactly 200 bytes per packet.
 *
 * Binary format (200 bytes total):
 * 0-0:       version (1 byte)
 * 1-1:       type (1 byte)
 * 2-9:       timestamp (8 bytes, big-endian long)
 * 10-11:     ttl (2 bytes, big-endian short)
 * 12-31:     name (20 bytes, UTF-8, zero-padded)
 * 32-51:     zone (20 bytes, UTF-8, zero-padded)
 * 52-71:     note (20 bytes, UTF-8, zero-padded)
 * 72-103:    publicKey (32 bytes)
 * 104-167:   signature (64 bytes)
 * 168-199:   hash (32 bytes, SHA-256)
 */
object PacketSerializer {
    private const val PACKET_SIZE = 200
    private const val VERSION_OFFSET = 0
    private const val TYPE_OFFSET = 1
    private const val TIMESTAMP_OFFSET = 2
    private const val TTL_OFFSET = 10
    private const val NAME_OFFSET = 12
    private const val ZONE_OFFSET = 32
    private const val NOTE_OFFSET = 52
    private const val PUBLIC_KEY_OFFSET = 72
    private const val SIGNATURE_OFFSET = 104
    private const val HASH_OFFSET = 168

    private const val FIELD_MAX_BYTES = 20

    /**
     * Serialize a FaroPacket to exactly 200 bytes.
     * Truncates name/zone/note to 20 bytes UTF-8 if needed.
     */
    fun serialize(packet: FaroPacket): ByteArray {
        val buffer = ByteArray(PACKET_SIZE)
        val bb = ByteBuffer.wrap(buffer).apply { order(ByteOrder.BIG_ENDIAN) }

        // Version (1 byte)
        bb.put(VERSION_OFFSET, packet.version)

        // Type (1 byte)
        bb.put(TYPE_OFFSET, packet.type.byte)

        // Timestamp (8 bytes, big-endian)
        bb.putLong(TIMESTAMP_OFFSET, packet.timestamp)

        // TTL (2 bytes, big-endian)
        bb.putShort(TTL_OFFSET, packet.ttl)

        // Name (20 bytes, UTF-8, zero-padded)
        writeStringField(buffer, NAME_OFFSET, packet.name, FIELD_MAX_BYTES)

        // Zone (20 bytes, UTF-8, zero-padded)
        writeStringField(buffer, ZONE_OFFSET, packet.zone, FIELD_MAX_BYTES)

        // Note (20 bytes, UTF-8, zero-padded)
        writeStringField(buffer, NOTE_OFFSET, packet.note, FIELD_MAX_BYTES)

        // Public Key (32 bytes)
        packet.publicKey.copyInto(buffer, PUBLIC_KEY_OFFSET, 0, minOf(packet.publicKey.size, 32))

        // Signature (64 bytes)
        packet.signature.copyInto(buffer, SIGNATURE_OFFSET, 0, minOf(packet.signature.size, 64))

        // Hash (32 bytes)
        packet.hash.copyInto(buffer, HASH_OFFSET, 0, minOf(packet.hash.size, 32))

        return buffer
    }

    /**
     * Deserialize a 200-byte array to FaroPacket.
     * Returns null if the format is invalid.
     */
    fun deserialize(raw: ByteArray): FaroPacket? {
        if (raw.size != PACKET_SIZE) return null

        return try {
            // FAULT FIX C2: Validate all slice operations won't exceed bounds
            if (raw.size < HASH_OFFSET + 32) return null
            if (raw.size < SIGNATURE_OFFSET + 64) return null
            if (raw.size < PUBLIC_KEY_OFFSET + 32) return null

            val bb = ByteBuffer.wrap(raw).apply { order(ByteOrder.BIG_ENDIAN) }

            val version = raw[VERSION_OFFSET]
            val typeByte = raw[TYPE_OFFSET]
            val timestamp = bb.getLong(TIMESTAMP_OFFSET)
            val ttl = bb.getShort(TTL_OFFSET)

            val type = PacketType.values().find { it.byte == typeByte } ?: return null

            val name = readStringField(raw, NAME_OFFSET, FIELD_MAX_BYTES)
            val zone = readStringField(raw, ZONE_OFFSET, FIELD_MAX_BYTES)
            val note = readStringField(raw, NOTE_OFFSET, FIELD_MAX_BYTES)

            val publicKey = raw.sliceArray(PUBLIC_KEY_OFFSET until PUBLIC_KEY_OFFSET + 32)
            val signature = raw.sliceArray(SIGNATURE_OFFSET until SIGNATURE_OFFSET + 64)
            val hash = raw.sliceArray(HASH_OFFSET until HASH_OFFSET + 32)

            FaroPacket(
                version = version,
                type = type,
                timestamp = timestamp,
                ttl = ttl,
                name = name,
                zone = zone,
                note = note,
                publicKey = publicKey,
                signature = signature,
                hash = hash
            )
        } catch (e: Exception) {
            // FAULT FIX M4: Log exception details for debugging
            android.util.Log.w("PacketSerializer", "Deserialization error: ${e.message}", e)
            null
        }
    }

    /**
     * Extract the dedup key (hex string of the hash field at offset 168-199).
     * FAULT FIX H3: Return null instead of empty string to avoid cache collisions
     */
    fun dedupKey(raw: ByteArray): String? {
        if (raw.size < HASH_OFFSET + 32) return null
        val hash = raw.sliceArray(HASH_OFFSET until HASH_OFFSET + 32)
        return byteArrayToHex(hash)
    }

    /**
     * Calculate SHA-256 hash of the payload (first 104 bytes).
     */
    fun calculateHash(payload: ByteArray): ByteArray {
        if (payload.size < 104) return ByteArray(32)
        val signedData = payload.sliceArray(0 until 104)
        val md = MessageDigest.getInstance("SHA-256")
        return md.digest(signedData)
    }

    /**
     * Write a string to the buffer at a specific offset, truncating to maxBytes.
     * Pads remainder with zeros.
     * FAULT FIX C1: Add bounds checking to prevent ArrayIndexOutOfBoundsException
     */
    private fun writeStringField(buffer: ByteArray, offset: Int, value: String, maxBytes: Int) {
        // FAULT FIX C1: Validate buffer bounds
        if (offset < 0 || offset + maxBytes > buffer.size) {
            throw IllegalArgumentException("String field offset+length exceeds buffer size")
        }

        val utf8Bytes = value.toByteArray(Charsets.UTF_8)
        val truncated = if (utf8Bytes.size > maxBytes) {
            utf8Bytes.copyOfRange(0, maxBytes)
        } else {
            utf8Bytes
        }
        truncated.copyInto(buffer, offset)
        // Pad with zeros if needed
        for (i in offset + truncated.size until offset + maxBytes) {
            buffer[i] = 0
        }
    }

    /**
     * Read a UTF-8 string from the buffer at a specific offset, stopping at first null byte.
     */
    private fun readStringField(buffer: ByteArray, offset: Int, maxBytes: Int): String {
        val bytes = mutableListOf<Byte>()
        for (i in offset until offset + maxBytes) {
            if (buffer[i] == 0.toByte()) break
            bytes.add(buffer[i])
        }
        return String(bytes.toByteArray(), Charsets.UTF_8)
    }

    /**
     * Convert ByteArray to hex string.
     */
    private fun byteArrayToHex(bytes: ByteArray): String {
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
