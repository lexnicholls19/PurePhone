package com.lexnicholls.purephone

import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object EncryptionHelper {

    private const val GCM_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val LEGACY_TRANSFORMATION = "AES/ECB/PKCS5Padding"
    private const val ALGORITHM = "AES"
    private const val IV_SIZE = 12 // 12-byte IV for AES-GCM
    private const val TAG_BIT_LENGTH = 128
    private const val PBKDF2_ITERATIONS = 10000
    private const val KEY_LENGTH_BITS = 256

    private val SALT_SUFFIX = "PurePhoneSalt2025".toByteArray(Charsets.UTF_8)

    private fun deriveKeyPbkdf2(email: String): SecretKeySpec {
        val salt = email.toByteArray(Charsets.UTF_8) + SALT_SUFFIX
        val spec = PBEKeySpec(email.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_LENGTH_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val keyBytes = factory.generateSecret(spec).encoded
        return SecretKeySpec(keyBytes, ALGORITHM)
    }

    private fun deriveLegacyKey(email: String): SecretKeySpec {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = email.toByteArray(Charsets.UTF_8)
        digest.update(bytes, 0, bytes.size)
        val key = digest.digest().copyOf(16) // 128-bit key
        return SecretKeySpec(key, ALGORITHM)
    }

    fun encrypt(data: String, email: String): String {
        return try {
            val key = deriveKeyPbkdf2(email)
            val iv = ByteArray(IV_SIZE)
            SecureRandom().nextBytes(iv)
            val gcmSpec = GCMParameterSpec(TAG_BIT_LENGTH, iv)

            val cipher = Cipher.getInstance(GCM_TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key, gcmSpec)
            val cipherText = cipher.doFinal(data.toByteArray(Charsets.UTF_8))

            val combined = ByteArray(iv.size + cipherText.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(cipherText, 0, combined, iv.size, cipherText.size)

            Base64.encodeToString(combined, Base64.NO_WRAP)
        } catch (e: Exception) {
            e.printStackTrace()
            data
        }
    }

    @Suppress("GetInstance")
    fun decrypt(encryptedData: String, email: String): String {
        if (encryptedData.isBlank()) return ""

        // 1. Try modern AES/GCM/NoPadding decryption first
        try {
            val decoded = Base64.decode(encryptedData, Base64.DEFAULT)
            if (decoded.size > IV_SIZE) {
                val iv = decoded.copyOfRange(0, IV_SIZE)
                val cipherText = decoded.copyOfRange(IV_SIZE, decoded.size)
                val key = deriveKeyPbkdf2(email)
                val gcmSpec = GCMParameterSpec(TAG_BIT_LENGTH, iv)

                val cipher = Cipher.getInstance(GCM_TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, key, gcmSpec)
                val decryptedBytes = cipher.doFinal(cipherText)
                return String(decryptedBytes, Charsets.UTF_8)
            }
        } catch (_: Exception) {
            // GCM decryption failed (likely old legacy ECB encrypted data)
        }

        // 2. Legacy fallback for old data encrypted with AES/ECB/PKCS5Padding
        return try {
            val legacyKey = deriveLegacyKey(email)
            val cipher = Cipher.getInstance(LEGACY_TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, legacyKey)
            val decodedBytes = Base64.decode(encryptedData, Base64.DEFAULT)
            val decryptedBytes = cipher.doFinal(decodedBytes)
            String(decryptedBytes, Charsets.UTF_8)
        } catch (_: Exception) {
            // Return raw data safely if both decryption attempts fail to prevent crashes
            encryptedData
        }
    }
}
