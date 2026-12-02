package com.fsauth.app.crypto

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class BiometricKeyInvalidatedException(message: String, cause: Throwable? = null) :
    SecurityException(message, cause)

/**
 * Hardware-backed Android Keystore wrapper for the optional biometric copy of the DEK.
 * If the system invalidates the key (e.g. fingerprint added/removed), callers catch
 * [BiometricKeyInvalidatedException], clear the biometric copy, and seamlessly fall back
 * to master password unlock without any data loss.
 */
class BiometricKeystoreManager {

    fun createEncryptCipher(): Cipher {
        val key = generateNewKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        return cipher
    }

    fun createDecryptCipher(iv: ByteArray): Cipher {
        val key = getExistingKey()
            ?: throw BiometricKeyInvalidatedException("生物识别密钥不存在，请使用主密码解锁")
        val cipher = Cipher.getInstance(TRANSFORMATION)
        return try {
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher
        } catch (e: KeyPermanentlyInvalidatedException) {
            deleteKey()
            throw BiometricKeyInvalidatedException(
                "检测到系统生物识别信息变更，已回退至主密码解锁",
                e
            )
        }
    }

    fun wrapDek(authenticatedCipher: Cipher, dek: ByteArray): AesGcmEncryptedData {
        val iv = authenticatedCipher.iv.copyOf()
        val ciphertext = authenticatedCipher.doFinal(dek)
        return AesGcmEncryptedData(iv = iv, ciphertextWithTag = ciphertext)
    }

    fun unwrapDek(authenticatedCipher: Cipher, encrypted: AesGcmEncryptedData): ByteArray {
        return authenticatedCipher.doFinal(encrypted.ciphertextWithTag)
    }

    fun deleteKey() {
        deleteKeyAlias(KEY_ALIAS)
    }

    /**
     * Optional device-bound Keystore wrapper (no biometric prompt required) used ONLY when the user
     * explicitly disables "Require verification on app launch". The underlying SQLCipher vault stays
     * fully encrypted on disk, and Autofill / sensitive exports still verify identity independently.
     */
    fun wrapQuickUnlockDek(dek: ByteArray): AesGcmEncryptedData {
        val key = generateQuickUnlockKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv.copyOf()
        val ciphertext = cipher.doFinal(dek)
        return AesGcmEncryptedData(iv = iv, ciphertextWithTag = ciphertext)
    }

    fun unwrapQuickUnlockDek(encrypted: AesGcmEncryptedData): ByteArray {
        val key = getExistingKeyAlias(QUICK_UNLOCK_KEY_ALIAS)
            ?: throw IllegalStateException("免验证解锁密钥不存在")
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, encrypted.iv))
        return cipher.doFinal(encrypted.ciphertextWithTag)
    }

    fun deleteQuickUnlockKey() {
        deleteKeyAlias(QUICK_UNLOCK_KEY_ALIAS)
    }

    private fun deleteKeyAlias(alias: String) {
        runCatching {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (keyStore.containsAlias(alias)) {
                keyStore.deleteEntry(alias)
            }
        }
    }

    private fun getExistingKey(): SecretKey? = getExistingKeyAlias(KEY_ALIAS)

    private fun getExistingKeyAlias(alias: String): SecretKey? {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        return keyStore.getKey(alias, null) as? SecretKey
    }

    private fun generateQuickUnlockKey(): SecretKey {
        deleteKeyAlias(QUICK_UNLOCK_KEY_ALIAS)
        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            QUICK_UNLOCK_KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUserAuthenticationRequired(false)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun generateNewKey(): SecretKey {
        deleteKey()
        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val builder = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUserAuthenticationRequired(true)
            .setInvalidatedByBiometricEnrollment(true)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
        }

        keyGenerator.init(builder.build())
        return keyGenerator.generateKey()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "fsauth_biometric_dek_wrapper_v1"
        private const val QUICK_UNLOCK_KEY_ALIAS = "fsauth_quick_open_dek_wrapper_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
    }
}
