package com.fsauth.app.crypto

import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class CryptoAuthenticationException(message: String, cause: Throwable? = null) :
    SecurityException(message, cause)

data class AesGcmEncryptedData(
    val iv: ByteArray,
    val ciphertextWithTag: ByteArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AesGcmEncryptedData) return false
        return iv.contentEquals(other.iv) && ciphertextWithTag.contentEquals(other.ciphertextWithTag)
    }

    override fun hashCode(): Int {
        var result = iv.contentHashCode()
        result = 31 * result + ciphertextWithTag.contentHashCode()
        return result
    }
}

/**
 * Standard JCA AES-256-GCM authenticated encryption primitive.
 */
object AesGcmCipher {
    const val ALGORITHM = "AES-256-GCM"
    const val KEY_LENGTH_BYTES = 32
    const val IV_LENGTH_BYTES = 12
    const val TAG_LENGTH_BITS = 128
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    fun encrypt(
        key: ByteArray,
        plaintext: ByteArray,
        associatedData: ByteArray? = null,
        iv: ByteArray = CryptoRandom.nextBytes(IV_LENGTH_BYTES)
    ): AesGcmEncryptedData {
        require(key.size == KEY_LENGTH_BYTES) { "AES-256 key must be 32 bytes" }
        require(iv.size == IV_LENGTH_BYTES) { "GCM IV must be 12 bytes" }

        val cipher = Cipher.getInstance(TRANSFORMATION)
        val keySpec = SecretKeySpec(key, "AES")
        val gcmSpec = GCMParameterSpec(TAG_LENGTH_BITS, iv)
        cipher.init(Cipher.ENCRYPT_MODE, keySpec, gcmSpec)
        if (associatedData != null && associatedData.isNotEmpty()) {
            cipher.updateAAD(associatedData)
        }
        val ciphertext = cipher.doFinal(plaintext)
        return AesGcmEncryptedData(iv = iv.copyOf(), ciphertextWithTag = ciphertext)
    }

    fun decrypt(
        key: ByteArray,
        encrypted: AesGcmEncryptedData,
        associatedData: ByteArray? = null
    ): ByteArray {
        require(key.size == KEY_LENGTH_BYTES) { "AES-256 key must be 32 bytes" }
        require(encrypted.iv.size == IV_LENGTH_BYTES) { "GCM IV must be 12 bytes" }

        val cipher = Cipher.getInstance(TRANSFORMATION)
        val keySpec = SecretKeySpec(key, "AES")
        val gcmSpec = GCMParameterSpec(TAG_LENGTH_BITS, encrypted.iv)
        cipher.init(Cipher.DECRYPT_MODE, keySpec, gcmSpec)
        if (associatedData != null && associatedData.isNotEmpty()) {
            cipher.updateAAD(associatedData)
        }
        return try {
            cipher.doFinal(encrypted.ciphertextWithTag)
        } catch (e: AEADBadTagException) {
            throw CryptoAuthenticationException("Authentication failed: invalid key or corrupted ciphertext", e)
        }
    }
}
