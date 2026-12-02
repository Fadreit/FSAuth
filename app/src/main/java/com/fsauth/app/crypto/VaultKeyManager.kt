package com.fsauth.app.crypto

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.util.Base64

class InvalidMasterPasswordException(message: String = "主密码错误", cause: Throwable? = null) :
    SecurityException(message, cause)

class VaultNotInitializedException(message: String = "凭证库尚未初始化") :
    IllegalStateException(message)

@Serializable
data class MasterKeyMetadata(
    val version: Int = 1,
    val kdfAlgorithm: String = KdfParams.ALGORITHM_ARGON2ID,
    val kdfMemoryKiB: Int = KdfParams.DEFAULT_MEMORY_KIB,
    val kdfIterations: Int = KdfParams.DEFAULT_ITERATIONS,
    val kdfParallelism: Int = KdfParams.DEFAULT_PARALLELISM,
    val saltBase64: String,
    val wrappedDekIvBase64: String,
    val wrappedDekCiphertextBase64: String,
    val biometricWrappedDekIvBase64: String? = null,
    val biometricWrappedDekCiphertextBase64: String? = null,
    val quickUnlockWrappedDekIvBase64: String? = null,
    val quickUnlockWrappedDekCiphertextBase64: String? = null
) {
    fun toKdfParams(): KdfParams = KdfParams(
        version = version,
        algorithm = kdfAlgorithm,
        memoryKiB = kdfMemoryKiB,
        iterations = kdfIterations,
        parallelism = kdfParallelism
    )
}

interface KeyMetadataStorage {
    fun exists(): Boolean
    fun read(): MasterKeyMetadata?
    fun write(metadata: MasterKeyMetadata)
    fun clear()
}

class FileKeyMetadataStorage(
    private val file: File,
    private val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }
) : KeyMetadataStorage {

    private val backupFile: File
        get() = File(file.parentFile, "${file.name}.bak")

    private val tempFile: File
        get() = File(file.parentFile, "${file.name}.tmp")

    override fun exists(): Boolean =
        (file.exists() && file.length() > 0L) || (backupFile.exists() && backupFile.length() > 0L)

    override fun read(): MasterKeyMetadata? {
        val primary = decodeFile(file)
        if (primary != null) return primary

        val recovered = decodeFile(backupFile)
        if (recovered != null) {
            // Self-heal primary metadata file from durable backup
            runCatching { writeAtomicWithSync(file, json.encodeToString(recovered)) }
            return recovered
        }
        return null
    }

    override fun write(metadata: MasterKeyMetadata) {
        file.parentFile?.mkdirs()
        val serialized = json.encodeToString(metadata)
        // Preserve previous valid metadata in .bak before replacing primary
        if (file.exists() && file.length() > 0L && decodeFile(file) != null) {
            runCatching { writeAtomicWithSync(backupFile, file.readText(StandardCharsets.UTF_8)) }
        }
        writeAtomicWithSync(file, serialized)
        // Keep backup in sync with the newly committed metadata
        runCatching { writeAtomicWithSync(backupFile, serialized) }
    }

    override fun clear() {
        if (file.exists()) file.delete()
        if (backupFile.exists()) backupFile.delete()
        if (tempFile.exists()) tempFile.delete()
    }

    private fun decodeFile(target: File): MasterKeyMetadata? {
        if (!target.exists() || target.length() <= 0L) return null
        return runCatching {
            val raw = target.readText(StandardCharsets.UTF_8)
                .removePrefix("\uFEFF")
                .trim()
            if (raw.isEmpty()) return null
            json.decodeFromString<MasterKeyMetadata>(raw)
        }.getOrNull()
    }

    private fun writeAtomicWithSync(target: File, content: String) {
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, "${target.name}.tmp")
        val bytes = content.toByteArray(StandardCharsets.UTF_8)
        FileOutputStream(tmp).use { fos ->
            fos.write(bytes)
            fos.flush()
            runCatching { fos.fd.sync() }
        }
        if (!tmp.renameTo(target)) {
            FileOutputStream(target).use { fos ->
                fos.write(bytes)
                fos.flush()
                runCatching { fos.fd.sync() }
            }
            tmp.delete()
        }
    }
}

/**
 * Dual-layer DEK/KEK key manager per fsauth.md 3.1 & backend-handoff.md 3.1:
 * - Master Password -> Argon2id -> KEK
 * - Random 256-bit DEK wrapped by KEK via AES-256-GCM
 * - Optional biometric DEK copy wrapped via Android Keystore hardware key
 * - Changing master password only re-wraps the same DEK without rewriting SQLCipher DB
 */
class VaultKeyManager(
    private val kdf: PasswordKdf,
    private val storage: KeyMetadataStorage,
    private val defaultKdfParams: KdfParams = KdfParams.DEFAULT
) {
    fun isInitialized(): Boolean = storage.exists() && storage.read() != null

    /**
     * Initializes a new vault with a random 32-byte DEK wrapped by the master password's KEK.
     * Caller owns and must wipe the returned DEK when locking.
     */
    fun initializeVault(masterPassword: CharArray): ByteArray {
        require(masterPassword.isNotEmpty()) { "Master password cannot be empty" }
        val dek = CryptoRandom.nextBytes(DEK_LENGTH_BYTES)
        val salt = CryptoRandom.nextBytes(defaultKdfParams.saltLengthBytes)
        val kek = kdf.deriveKey(masterPassword, salt, defaultKdfParams)
        try {
            val wrapped = AesGcmCipher.encrypt(
                key = kek,
                plaintext = dek,
                associatedData = MASTER_WRAP_AAD
            )
            val metadata = MasterKeyMetadata(
                version = defaultKdfParams.version,
                kdfAlgorithm = defaultKdfParams.algorithm,
                kdfMemoryKiB = defaultKdfParams.memoryKiB,
                kdfIterations = defaultKdfParams.iterations,
                kdfParallelism = defaultKdfParams.parallelism,
                saltBase64 = encodeBase64(salt),
                wrappedDekIvBase64 = encodeBase64(wrapped.iv),
                wrappedDekCiphertextBase64 = encodeBase64(wrapped.ciphertextWithTag)
            )
            storage.write(metadata)
            return dek
        } catch (t: Throwable) {
            MemoryWiper.wipe(dek)
            throw t
        } finally {
            MemoryWiper.wipe(kek)
        }
    }

    /**
     * Derives KEK from [masterPassword] and unwraps DEK.
     * Throws [InvalidMasterPasswordException] if password does not match.
     * Caller owns and must wipe the returned DEK when locking.
     */
    fun unlockWithMasterPassword(masterPassword: CharArray): ByteArray {
        val metadata = storage.read() ?: throw VaultNotInitializedException()
        val salt = decodeBase64(metadata.saltBase64)
        val encryptedDek = AesGcmEncryptedData(
            iv = decodeBase64(metadata.wrappedDekIvBase64),
            ciphertextWithTag = decodeBase64(metadata.wrappedDekCiphertextBase64)
        )
        val kek = kdf.deriveKey(masterPassword, salt, metadata.toKdfParams())
        return try {
            val dek = AesGcmCipher.decrypt(
                key = kek,
                encrypted = encryptedDek,
                associatedData = MASTER_WRAP_AAD
            )
            if (dek.size != DEK_LENGTH_BYTES) {
                MemoryWiper.wipe(dek)
                throw InvalidMasterPasswordException("DEK length mismatch")
            }
            dek
        } catch (e: CryptoAuthenticationException) {
            throw InvalidMasterPasswordException("主密码错误", e)
        } finally {
            MemoryWiper.wipe(kek)
        }
    }

    fun verifyMasterPassword(masterPassword: CharArray): Boolean {
        return try {
            val dek = unlockWithMasterPassword(masterPassword)
            MemoryWiper.wipe(dek)
            true
        } catch (_: InvalidMasterPasswordException) {
            false
        }
    }

    /**
     * Re-wraps the existing DEK with a newly derived KEK from [newPassword] using a fresh salt and IV.
     * SQLCipher database does not need to be re-encrypted because the underlying DEK stays identical.
     */
    fun changeMasterPassword(currentPassword: CharArray, newPassword: CharArray) {
        require(newPassword.isNotEmpty()) { "New master password cannot be empty" }
        val existingMeta = storage.read() ?: throw VaultNotInitializedException()
        val dek = unlockWithMasterPassword(currentPassword)
        val newSalt = CryptoRandom.nextBytes(defaultKdfParams.saltLengthBytes)
        val newKek = kdf.deriveKey(newPassword, newSalt, defaultKdfParams)
        try {
            val rewrapped = AesGcmCipher.encrypt(
                key = newKek,
                plaintext = dek,
                associatedData = MASTER_WRAP_AAD
            )
            val updatedMeta = existingMeta.copy(
                version = defaultKdfParams.version,
                kdfAlgorithm = defaultKdfParams.algorithm,
                kdfMemoryKiB = defaultKdfParams.memoryKiB,
                kdfIterations = defaultKdfParams.iterations,
                kdfParallelism = defaultKdfParams.parallelism,
                saltBase64 = encodeBase64(newSalt),
                wrappedDekIvBase64 = encodeBase64(rewrapped.iv),
                wrappedDekCiphertextBase64 = encodeBase64(rewrapped.ciphertextWithTag)
            )
            storage.write(updatedMeta)
        } finally {
            MemoryWiper.wipe(dek)
            MemoryWiper.wipe(newKek)
        }
    }

    fun saveBiometricWrappedDek(encrypted: AesGcmEncryptedData) {
        val existing = storage.read() ?: throw VaultNotInitializedException()
        storage.write(
            existing.copy(
                biometricWrappedDekIvBase64 = encodeBase64(encrypted.iv),
                biometricWrappedDekCiphertextBase64 = encodeBase64(encrypted.ciphertextWithTag)
            )
        )
    }

    fun readBiometricWrappedDek(): AesGcmEncryptedData? {
        val existing = storage.read() ?: return null
        val iv = existing.biometricWrappedDekIvBase64 ?: return null
        val ct = existing.biometricWrappedDekCiphertextBase64 ?: return null
        return AesGcmEncryptedData(iv = decodeBase64(iv), ciphertextWithTag = decodeBase64(ct))
    }

    fun hasBiometricWrappedDek(): Boolean = readBiometricWrappedDek() != null

    fun clearBiometricWrappedDek() {
        val existing = storage.read() ?: return
        storage.write(
            existing.copy(
                biometricWrappedDekIvBase64 = null,
                biometricWrappedDekCiphertextBase64 = null
            )
        )
    }

    fun saveQuickUnlockWrappedDek(encrypted: AesGcmEncryptedData) {
        val existing = storage.read() ?: throw VaultNotInitializedException()
        storage.write(
            existing.copy(
                quickUnlockWrappedDekIvBase64 = encodeBase64(encrypted.iv),
                quickUnlockWrappedDekCiphertextBase64 = encodeBase64(encrypted.ciphertextWithTag)
            )
        )
    }

    fun readQuickUnlockWrappedDek(): AesGcmEncryptedData? {
        val existing = storage.read() ?: return null
        val iv = existing.quickUnlockWrappedDekIvBase64 ?: return null
        val ct = existing.quickUnlockWrappedDekCiphertextBase64 ?: return null
        return AesGcmEncryptedData(iv = decodeBase64(iv), ciphertextWithTag = decodeBase64(ct))
    }

    fun hasQuickUnlockWrappedDek(): Boolean = readQuickUnlockWrappedDek() != null

    fun clearQuickUnlockWrappedDek() {
        val existing = storage.read() ?: return
        if (existing.quickUnlockWrappedDekIvBase64 == null && existing.quickUnlockWrappedDekCiphertextBase64 == null) {
            return
        }
        storage.write(
            existing.copy(
                quickUnlockWrappedDekIvBase64 = null,
                quickUnlockWrappedDekCiphertextBase64 = null
            )
        )
    }

    companion object {
        const val DEK_LENGTH_BYTES = 32
        private val MASTER_WRAP_AAD = "fsauth:dek:master:v1".toByteArray(StandardCharsets.UTF_8)

        private fun encodeBase64(bytes: ByteArray): String =
            Base64.getEncoder().encodeToString(bytes)

        private fun decodeBase64(encoded: String): ByteArray =
            Base64.getDecoder().decode(encoded)
    }
}
