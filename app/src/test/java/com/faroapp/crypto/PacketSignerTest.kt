package com.faroapp.crypto

import com.iwebpp.crypto.TweetNaclFast
import org.junit.Assert.*
import org.junit.Test

class PacketSignerTest {

    @Test
    fun testVerifyReturnsFalseForInvalidSize() {
        val invalidSizes = listOf(0, 50, 199, 201, 500)

        for (size in invalidSizes) {
            val invalid = ByteArray(size)
            val result = PacketSigner.verify(invalid)
            assertFalse("Should return false for size $size", result)
        }
    }

    @Test
    fun testVerifyValidSignature() {
        // Create a valid Ed25519 key pair
        val seed = ByteArray(32) { it.toByte() }
        val keyPair = TweetNaclFast.Signature.keyPair_fromSeed(seed)

        // Create payload (104 bytes)
        val payload = ByteArray(104) { (it * 7).toByte() }

        // Sign the payload
        val signer = TweetNaclFast.Signature(keyPair.publicKey, keyPair.secretKey)
        val signedMessage = signer.detached(payload)
        val signature = signedMessage?.copyOfRange(0, 64) ?: ByteArray(64)

        // Build a 200-byte packet
        val packet = ByteArray(200)
        payload.copyInto(packet, 0)
        signature.copyInto(packet, 104)
        keyPair.publicKey.copyInto(packet, 72)  // Public key at offset 72-103
        ByteArray(32) { (it * 3).toByte() }.copyInto(packet, 168)  // Hash at offset 168-199

        // Verify the packet
        val result = PacketSigner.verify(packet)
        assertTrue("Valid signature should pass verification", result)
    }

    @Test
    fun testVerifyInvalidSignatureFailsVerification() {
        // Create a valid Ed25519 key pair
        val seed = ByteArray(32) { it.toByte() }
        val keyPair = TweetNaclFast.Signature.keyPair_fromSeed(seed)

        // Create payload (104 bytes)
        val payload = ByteArray(104) { (it * 7).toByte() }

        // Sign the payload
        val signer = TweetNaclFast.Signature(keyPair.publicKey, keyPair.secretKey)
        val signedMessage = signer.detached(payload)
        val signature = signedMessage?.copyOfRange(0, 64) ?: ByteArray(64)

        // Build a 200-byte packet and corrupt the signature
        val packet = ByteArray(200)
        payload.copyInto(packet, 0)
        signature.copyInto(packet, 104)
        packet[104] = (packet[104] + 1).toByte()  // Corrupt first byte of signature
        keyPair.publicKey.copyInto(packet, 72)
        ByteArray(32) { (it * 3).toByte() }.copyInto(packet, 168)

        // Verify should fail
        val result = PacketSigner.verify(packet)
        assertFalse("Corrupted signature should fail verification", result)
    }

    @Test
    fun testVerifyWrongPublicKeyFailsVerification() {
        // Create two different Ed25519 key pairs
        val seed1 = ByteArray(32) { it.toByte() }
        val keyPair1 = TweetNaclFast.Signature.keyPair_fromSeed(seed1)

        val seed2 = ByteArray(32) { (it * 2).toByte() }
        val keyPair2 = TweetNaclFast.Signature.keyPair_fromSeed(seed2)

        // Create payload (104 bytes)
        val payload = ByteArray(104) { (it * 7).toByte() }

        // Sign with key pair 1
        val signer1 = TweetNaclFast.Signature(keyPair1.publicKey, keyPair1.secretKey)
        val signedMessage = signer1.detached(payload)
        val signature = signedMessage?.copyOfRange(0, 64) ?: ByteArray(64)

        // Build a 200-byte packet but use key pair 2's public key
        val packet = ByteArray(200)
        payload.copyInto(packet, 0)
        signature.copyInto(packet, 104)
        keyPair2.publicKey.copyInto(packet, 72)  // Wrong public key!
        ByteArray(32) { (it * 3).toByte() }.copyInto(packet, 168)

        // Verify should fail because public key doesn't match
        val result = PacketSigner.verify(packet)
        assertFalse("Signature with wrong public key should fail verification", result)
    }

    @Test
    fun testVerifyPayloadCorruptionFailsVerification() {
        // Create a valid Ed25519 key pair
        val seed = ByteArray(32) { it.toByte() }
        val keyPair = TweetNaclFast.Signature.keyPair_fromSeed(seed)

        // Create payload (104 bytes)
        val payload = ByteArray(104) { (it * 7).toByte() }

        // Sign the payload
        val signer = TweetNaclFast.Signature(keyPair.publicKey, keyPair.secretKey)
        val signedMessage = signer.detached(payload)
        val signature = signedMessage?.copyOfRange(0, 64) ?: ByteArray(64)

        // Build a 200-byte packet
        val packet = ByteArray(200)
        payload.copyInto(packet, 0)
        signature.copyInto(packet, 104)
        keyPair.publicKey.copyInto(packet, 72)
        ByteArray(32) { (it * 3).toByte() }.copyInto(packet, 168)

        // Corrupt a byte in the payload
        packet[50] = (packet[50] + 1).toByte()

        // Verify should fail
        val result = PacketSigner.verify(packet)
        assertFalse("Corrupted payload should fail verification", result)
    }

    @Test
    fun testSignReturnsCorrectLength() {
        val payload = ByteArray(104)
        val signature = PacketSigner.sign(payload)

        assertEquals("Signature should be 64 bytes", 64, signature.size)
    }

    @Test
    fun testSignWithInvalidSizeReturnsEmptySignature() {
        val invalidSizes = listOf(0, 50, 103, 105, 200)

        for (size in invalidSizes) {
            val payload = ByteArray(size)
            val signature = PacketSigner.sign(payload)

            assertEquals("Invalid size should return 64-byte array", 64, signature.size)
            assertTrue("Invalid size should return zeros", signature.all { it == 0.toByte() })
        }
    }

    @Test
    fun testVerifyExtractsComponentsCorrectly() {
        // Create a valid packet with well-defined components
        val seed = ByteArray(32) { 0x42 }  // Recognizable pattern
        val keyPair = TweetNaclFast.Signature.keyPair_fromSeed(seed)

        val payload = ByteArray(104) { 0x55 }  // Different recognizable pattern
        val signer = TweetNaclFast.Signature(keyPair.publicKey, keyPair.secretKey)
        val signedMessage = signer.detached(payload)
        val signature = signedMessage?.copyOfRange(0, 64) ?: ByteArray(64)

        val packet = ByteArray(200)
        payload.copyInto(packet, 0)
        signature.copyInto(packet, 104)
        keyPair.publicKey.copyInto(packet, 72)
        ByteArray(32).copyInto(packet, 168)

        // Verify extracts and checks correctly
        val result = PacketSigner.verify(packet)
        assertTrue("Valid packet should verify", result)
    }

    @Test
    fun testVerifyMultiplePacketsIndependently() {
        val packets = mutableListOf<ByteArray>()

        // Create multiple valid packets
        for (i in 0..4) {
            val seed = ByteArray(32) { (it + i).toByte() }
            val keyPair = TweetNaclFast.Signature.keyPair_fromSeed(seed)

            val payload = ByteArray(104) { (it * (i + 1)).toByte() }
            val signer = TweetNaclFast.Signature(keyPair.publicKey, keyPair.secretKey)
            val signedMessage = signer.detached(payload)
            val signature = signedMessage?.copyOfRange(0, 64) ?: ByteArray(64)

            val packet = ByteArray(200)
            payload.copyInto(packet, 0)
            signature.copyInto(packet, 104)
            keyPair.publicKey.copyInto(packet, 72)
            ByteArray(32).copyInto(packet, 168)

            packets.add(packet)
        }

        // All should verify independently
        for (packet in packets) {
            val result = PacketSigner.verify(packet)
            assertTrue("All valid packets should verify", result)
        }
    }

    @Test
    fun testVerifyHandlesNullSignatureCorrectly() {
        // Build a packet with a zero signature
        val seed = ByteArray(32) { it.toByte() }
        val keyPair = TweetNaclFast.Signature.keyPair_fromSeed(seed)

        val payload = ByteArray(104) { (it * 7).toByte() }
        val packet = ByteArray(200)
        payload.copyInto(packet, 0)
        ByteArray(64).copyInto(packet, 104)  // All-zero signature
        keyPair.publicKey.copyInto(packet, 72)
        ByteArray(32).copyInto(packet, 168)

        // This should fail verification
        val result = PacketSigner.verify(packet)
        assertFalse("Zero signature should not verify", result)
    }
}
