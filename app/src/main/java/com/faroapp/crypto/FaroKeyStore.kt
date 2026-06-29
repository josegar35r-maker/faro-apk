package com.faroapp.crypto

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import net.i2p.crypto.eddsa.EdDSAEngine
import net.i2p.crypto.eddsa.EdDSAPrivateKey
import net.i2p.crypto.eddsa.EdDSAPublicKey
import net.i2p.crypto.eddsa.spec.EdDSANamedCurveTable
import net.i2p.crypto.eddsa.spec.EdDSAPrivateKeySpec
import net.i2p.crypto.eddsa.spec.EdDSAPublicKeySpec
import java.security.SecureRandom

class FaroKeyStoreImpl(private val context: Context) : FaroKeyStore {
    companion object {
        private const val PREF_NAME = "faro_keystore"
        private const val KEY_SEED = "ed25519_seed"
        private const val KEY_PUBLIC = "ed25519_public"
        private val ED25519 = EdDSANamedCurveTable.getByName(EdDSANamedCurveTable.ED_25519)
    }

    private val prefs: SharedPreferences = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            PREF_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    } else {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    }

    private var _publicKey: ByteArray? = null
    private var _seed: ByteArray? = null

    init {
        loadOrGenerateKeys()
    }

    private fun loadOrGenerateKeys() {
        val storedSeed = prefs.getString(KEY_SEED, null)
        if (storedSeed != null) {
            _seed = hexToBytes(storedSeed)
            _publicKey = hexToBytes(prefs.getString(KEY_PUBLIC, "") ?: "")
        } else {
            generateNewKeyPair()
        }
    }

    private fun generateNewKeyPair() {
        val seed = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val privSpec = EdDSAPrivateKeySpec(seed, ED25519)
        val pubKey = EdDSAPublicKey(EdDSAPublicKeySpec(privSpec.a, ED25519))
        _seed = seed
        _publicKey = pubKey.abyte
        prefs.edit()
            .putString(KEY_SEED, bytesToHex(seed))
            .putString(KEY_PUBLIC, bytesToHex(pubKey.abyte))
            .apply()
    }

    override fun getPublicKey(): ByteArray = _publicKey?.copyOf() ?: ByteArray(32)

    override fun sign(payload: ByteArray): ByteArray {
        val seed = _seed ?: throw IllegalStateException("Seed not initialized")
        val privKey = EdDSAPrivateKey(EdDSAPrivateKeySpec(seed, ED25519))
        val engine = EdDSAEngine()
        engine.initSign(privKey)
        engine.update(payload)
        return engine.sign()
    }

    private fun bytesToHex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
    private fun hexToBytes(h: String) = h.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
}

interface FaroKeyStore {
    fun getPublicKey(): ByteArray
    fun sign(payload: ByteArray): ByteArray
}
