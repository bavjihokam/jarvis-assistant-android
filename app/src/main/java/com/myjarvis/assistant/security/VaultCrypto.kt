package com.myjarvis.assistant.security

import android.util.Base64
import com.myjarvis.assistant.data.prefs.JarvisPreferences
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * 100% on-device AES-256-GCM encryption for the Private Vault.
 * Zero cloud sync, zero AI exposure.
 */
object VaultCrypto {
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128

    private fun getOrCreateKey(prefs: JarvisPreferences): SecretKeySpec {
        var b64 = prefs.vaultAesKeyB64
        if (b64.isBlank()) {
            val raw = ByteArray(32)
            SecureRandom().nextBytes(raw)
            b64 = Base64.encodeToString(raw, Base64.NO_WRAP)
            prefs.vaultAesKeyB64 = b64
        }
        val keyBytes = Base64.decode(b64, Base64.NO_WRAP)
        return SecretKeySpec(keyBytes, "AES")
    }

    fun encrypt(prefs: JarvisPreferences, plaintext: String): String {
        val iv = ByteArray(IV_BYTES)
        SecureRandom().nextBytes(iv)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey(prefs), GCMParameterSpec(TAG_BITS, iv))
        val cipherText = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + cipherText.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(cipherText, 0, combined, iv.size, cipherText.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    fun decrypt(prefs: JarvisPreferences, encoded: String): String {
        return try {
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            if (combined.size <= IV_BYTES) return ""
            val iv = combined.copyOfRange(0, IV_BYTES)
            val cipherText = combined.copyOfRange(IV_BYTES, combined.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(prefs), GCMParameterSpec(TAG_BITS, iv))
            String(cipher.doFinal(cipherText), Charsets.UTF_8)
        } catch (_: Exception) {
            "[Unable to decrypt entry]"
        }
    }

    fun hashPin(pin: String): String {
        val salted = "jarvis_vault_v5:$pin"
        val digest = MessageDigest.getInstance("SHA-256").digest(salted.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
