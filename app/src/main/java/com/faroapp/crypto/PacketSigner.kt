package com.faroapp.crypto

import net.i2p.crypto.eddsa.EdDSAEngine
import net.i2p.crypto.eddsa.EdDSAPublicKey
import net.i2p.crypto.eddsa.spec.EdDSANamedCurveTable
import net.i2p.crypto.eddsa.spec.EdDSAPublicKeySpec

object PacketSigner {
    private val ED25519 = EdDSANamedCurveTable.getByName(EdDSANamedCurveTable.ED_25519)

    private const val SIGNED_DATA_START = 0
    private const val SIGNED_DATA_LENGTH = 104
    private const val SIGNATURE_START = 104
    private const val SIGNATURE_LENGTH = 64
    private const val PUBLIC_KEY_START = 72
    private const val PUBLIC_KEY_LENGTH = 32
    private const val TOTAL_PACKET_SIZE = 200

    fun verify(raw: ByteArray): Boolean {
        if (raw.size != TOTAL_PACKET_SIZE) return false
        return try {
            val payload   = raw.sliceArray(SIGNED_DATA_START until SIGNED_DATA_START + SIGNED_DATA_LENGTH)
            val signature = raw.sliceArray(SIGNATURE_START until SIGNATURE_START + SIGNATURE_LENGTH)
            val pubKeyBytes = raw.sliceArray(PUBLIC_KEY_START until PUBLIC_KEY_START + PUBLIC_KEY_LENGTH)
            verifySignature(payload, signature, pubKeyBytes)
        } catch (e: Exception) {
            false
        }
    }

    private fun verifySignature(payload: ByteArray, signature: ByteArray, pubKeyBytes: ByteArray): Boolean {
        if (signature.size != 64 || pubKeyBytes.size != 32) return false
        return try {
            val pubKey = EdDSAPublicKey(EdDSAPublicKeySpec(pubKeyBytes, ED25519))
            val engine = EdDSAEngine()
            engine.initVerify(pubKey)
            engine.update(payload)
            engine.verify(signature)
        } catch (e: Exception) {
            false
        }
    }

    fun sign(payload: ByteArray): ByteArray = ByteArray(SIGNATURE_LENGTH)
}
