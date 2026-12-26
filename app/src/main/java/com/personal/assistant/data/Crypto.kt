package com.personal.assistant.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Field-level encryption for everything personal (titles, notes, details).
 * AES-256-GCM, key generated inside the Android Keystore and never leaves it.
 * The key cannot be exported, so a stolen copy of the database file is unreadable.
 */
object Crypto {
    private const val ALIAS = "my_assistant_data_key_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128

    private val key: SecretKey by lazy { loadOrCreateKey() }

    // Remembers decrypted text so lists do not call the Keystore on every redraw.
    private val cache = java.util.concurrent.ConcurrentHashMap<String, String>()
    fun clearPlaintextCache() = cache.clear()

    private fun remember(stored: String, plain: String) {
        if (cache.size > 5000) cache.clear()
        cache[stored] = plain
    }

    private fun loadOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val data = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val stored = Base64.encodeToString(iv + data, Base64.NO_WRAP)
        remember(stored, plain)
        return stored
    }

    fun decrypt(stored: String): String {
        if (stored.isEmpty()) return ""
        cache[stored]?.let { return it }
        return try {
            val raw = Base64.decode(stored, Base64.NO_WRAP)
            val iv = raw.copyOfRange(0, IV_BYTES)
            val data = raw.copyOfRange(IV_BYTES, raw.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
            String(cipher.doFinal(data), Charsets.UTF_8).also { remember(stored, it) }
        } catch (e: Exception) {
            // Unreadable (for example the key was wiped). Never crash, never show garbage.
            ""
        }
    }
}
