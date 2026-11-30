package com.fsauth.app.crypto

import android.content.Context
import com.fsauth.app.data.local.FSAuthDatabase
import com.fsauth.app.data.local.OpenedEncryptedDatabase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.CopyOnWriteArrayList
import javax.crypto.Cipher

enum class VaultSessionState {
    UNINITIALIZED,
    LOCKED,
    UNLOCKED
}

class VaultLockedException(message: String = "凭证库已锁定，请先解锁") :
    IllegalStateException(message)

/**
 * Process-wide singleton managing the unlocked DEK, SQLCipher database handle,
 * and immediate memory zeroing upon lock.
 */
class VaultSessionManager(
    private val context: Context,
    private val keyManager: VaultKeyManager,
    private val biometricKeystore: BiometricKeystoreManager
) {
    private val lockMonitor = Any()

    @Volatile
    private var activeDek: ByteArray? = null

    @Volatile
    private var activeOpenedDb: OpenedEncryptedDatabase? = null

    private val activeDatabase: FSAuthDatabase?
        get() = activeOpenedDb?.database

    private val lockListeners = CopyOnWriteArrayList<() -> Unit>()

    private val _sessionState = MutableStateFlow(
        if (keyManager.isInitialized()) VaultSessionState.LOCKED else VaultSessionState.UNINITIALIZED
    )
    val sessionState: StateFlow<VaultSessionState> = _sessionState.asStateFlow()

    val isUnlocked: Boolean
        get() = _sessionState.value == VaultSessionState.UNLOCKED && activeDatabase != null

    fun isVaultInitialized(): Boolean = keyManager.isInitialized()

    fun addOnLockListener(listener: () -> Unit) {
        lockListeners.add(listener)
    }

    fun removeOnLockListener(listener: () -> Unit) {
        lockListeners.remove(listener)
    }

    /**
     * First-time setup: generates random DEK, wraps it with master password KEK,
     * opens encrypted SQLCipher DB, and transitions to UNLOCKED.
     */
    fun initializeAndUnlock(masterPassword: CharArray) {
        synchronized(lockMonitor) {
            closeAndWipeInternal(notifyListeners = false)
            val dek = keyManager.initializeVault(masterPassword)
            openDatabaseWithDekLocked(dek)
        }
    }

    /**
     * Standard master password unlock. Throws [InvalidMasterPasswordException] on mismatch.
     */
    fun unlockWithMasterPassword(masterPassword: CharArray) {
        synchronized(lockMonitor) {
            val dek = keyManager.unlockWithMasterPassword(masterPassword)
            closeAndWipeInternal(notifyListeners = false)
            openDatabaseWithDekLocked(dek)
        }
    }

    /**
     * Prepares a Keystore decrypt [Cipher] for [androidx.biometric.BiometricPrompt.CryptoObject].
     * If the system invalidated the biometric key, clears the stale biometric copy and
     * throws [BiometricKeyInvalidatedException] so caller falls back to master password.
     */
    fun prepareBiometricUnlockCipher(): Cipher {
        val wrapped = keyManager.readBiometricWrappedDek()
            ?: throw BiometricKeyInvalidatedException("尚未开启生物识别解锁")
        return try {
            biometricKeystore.createDecryptCipher(wrapped.iv)
        } catch (e: BiometricKeyInvalidatedException) {
            keyManager.clearBiometricWrappedDek()
            throw e
        }
    }

    /**
     * Completes biometric unlock with a user-authenticated decrypt [Cipher].
     */
    fun unlockWithBiometric(authenticatedCipher: Cipher) {
        synchronized(lockMonitor) {
            val wrapped = keyManager.readBiometricWrappedDek()
                ?: throw BiometricKeyInvalidatedException("尚未开启生物识别解锁")
            val dek = try {
                biometricKeystore.unwrapDek(authenticatedCipher, wrapped)
            } catch (t: Throwable) {
                throw BiometricKeyInvalidatedException("生物识别解密失败，请使用主密码解锁", t)
            }
            closeAndWipeInternal(notifyListeners = false)
            openDatabaseWithDekLocked(dek)
        }
    }

    /**
     * Prepares a hardware Keystore encrypt [Cipher] for enabling biometric unlock.
     */
    fun prepareBiometricEnrollCipher(): Cipher {
        if (!isUnlocked) throw VaultLockedException()
        return biometricKeystore.createEncryptCipher()
    }

    /**
     * Wraps the currently unlocked in-memory DEK with an authenticated Keystore cipher.
     */
    fun finishBiometricEnroll(authenticatedCipher: Cipher) {
        synchronized(lockMonitor) {
            val dek = activeDek ?: throw VaultLockedException()
            val wrapped = biometricKeystore.wrapDek(authenticatedCipher, dek)
            keyManager.saveBiometricWrappedDek(wrapped)
        }
    }

    fun disableBiometric() {
        synchronized(lockMonitor) {
            biometricKeystore.deleteKey()
            keyManager.clearBiometricWrappedDek()
        }
    }

    fun hasBiometricEnrolled(): Boolean = keyManager.hasBiometricWrappedDek()

    fun verifyMasterPassword(masterPassword: CharArray): Boolean =
        keyManager.verifyMasterPassword(masterPassword)

    /**
     * Changes the master password by re-wrapping the existing DEK with a newly derived KEK.
     * The open SQLCipher database does not require re-encryption or closing.
     */
    fun changeMasterPassword(currentPassword: CharArray, newPassword: CharArray) {
        synchronized(lockMonitor) {
            keyManager.changeMasterPassword(currentPassword, newPassword)
        }
    }

    fun requireDatabase(): FSAuthDatabase {
        return activeDatabase ?: throw VaultLockedException()
    }

    fun databaseOrNull(): FSAuthDatabase? = activeDatabase

    /**
     * Encrypts sensitive binary payloads (such as Passkey EC private keys) using the active
     * unlocked session DEK with AES-256-GCM. Output format: `iv(12) || ciphertextWithTag`.
     */
    fun encryptWithSessionDek(plaintext: ByteArray, associatedData: ByteArray): ByteArray {
        synchronized(lockMonitor) {
            val dek = activeDek ?: throw VaultLockedException()
            val encrypted = AesGcmCipher.encrypt(dek, plaintext, associatedData)
            return encrypted.iv + encrypted.ciphertextWithTag
        }
    }

    /**
     * Decrypts a payload previously produced by [encryptWithSessionDek].
     */
    fun decryptWithSessionDek(blob: ByteArray, associatedData: ByteArray): ByteArray {
        synchronized(lockMonitor) {
            val dek = activeDek ?: throw VaultLockedException()
            require(blob.size > AesGcmCipher.IV_LENGTH_BYTES) { "加密密钥数据已损坏" }
            val iv = blob.copyOfRange(0, AesGcmCipher.IV_LENGTH_BYTES)
            val cipherBytes = blob.copyOfRange(AesGcmCipher.IV_LENGTH_BYTES, blob.size)
            return AesGcmCipher.decrypt(dek, AesGcmEncryptedData(iv, cipherBytes), associatedData)
        }
    }

    /**
     * Immediately wipes the in-memory DEK, closes SQLCipher, invokes all lock listeners
     * (clearing search index & ViewModel plaintext state), and moves to LOCKED.
     */
    fun lock() {
        synchronized(lockMonitor) {
            closeAndWipeInternal(notifyListeners = true)
            _sessionState.value = if (keyManager.isInitialized()) {
                VaultSessionState.LOCKED
            } else {
                VaultSessionState.UNINITIALIZED
            }
        }
    }

    private fun openDatabaseWithDekLocked(dek: ByteArray) {
        try {
            val opened = FSAuthDatabase.openEncrypted(context, dek)
            activeDek = dek
            activeOpenedDb = opened
            _sessionState.value = VaultSessionState.UNLOCKED
        } catch (t: Throwable) {
            MemoryWiper.wipe(dek)
            activeDek = null
            activeOpenedDb = null
            _sessionState.value = if (keyManager.isInitialized()) {
                VaultSessionState.LOCKED
            } else {
                VaultSessionState.UNINITIALIZED
            }
            throw t
        }
    }

    private fun closeAndWipeInternal(notifyListeners: Boolean) {
        MemoryWiper.wipe(activeDek)
        activeDek = null
        val opened = activeOpenedDb
        activeOpenedDb = null
        runCatching { opened?.closeAndWipe() }
        if (notifyListeners) {
            for (listener in lockListeners) {
                runCatching { listener() }
            }
        }
    }
}
