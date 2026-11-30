package com.fsauth.app.data.transfer

import com.fsauth.app.crypto.AesGcmCipher
import com.fsauth.app.crypto.AesGcmEncryptedData
import com.fsauth.app.crypto.CryptoAuthenticationException
import com.fsauth.app.crypto.CryptoRandom
import com.fsauth.app.crypto.InvalidMasterPasswordException
import com.fsauth.app.crypto.KdfParams
import com.fsauth.app.crypto.MemoryWiper
import com.fsauth.app.crypto.PasswordKdf
import com.fsauth.app.data.repository.PasskeyBackupRecord
import com.fsauth.app.data.repository.PinyinSearchIndexer
import com.fsauth.app.data.repository.SqlCipherVaultRepository
import com.fsauth.app.domain.model.PasswordHistoryEntry
import com.fsauth.app.domain.model.VaultItem
import com.fsauth.app.domain.model.VaultItemType
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.nio.charset.StandardCharsets
import java.util.Base64

@Serializable
data class FsAuthBackupEnvelope(
    val format: String = FORMAT_ID,
    val version: Int = CURRENT_VERSION,
    val exportedAt: Long,
    val kdf: FsAuthBackupKdfHeader,
    val cipher: FsAuthBackupCipherHeader,
    val payload: String
) {
    companion object {
        const val FORMAT_ID = "fsauth-backup"
        const val CURRENT_VERSION = 1
    }
}

@Serializable
data class FsAuthBackupKdfHeader(
    val algorithm: String = KdfParams.ALGORITHM_ARGON2ID,
    val memoryKiB: Int = KdfParams.DEFAULT_MEMORY_KIB,
    val iterations: Int = KdfParams.DEFAULT_ITERATIONS,
    val parallelism: Int = KdfParams.DEFAULT_PARALLELISM,
    val salt: String
)

@Serializable
data class FsAuthBackupCipherHeader(
    val algorithm: String = AesGcmCipher.ALGORITHM,
    val iv: String
)

@Serializable
data class BackupPasskeyDto(
    val credentialId: String,
    val rpId: String,
    val rpName: String = "",
    val userIdBase64Url: String = "",
    val userName: String = "",
    val privateKeyPkcs8Base64: String,
    val signCount: Long = 0L,
    val createdAtMillis: Long = 0L
)

data class DecodedFsAuthBackup(
    val items: List<VaultItem>,
    val passkeys: List<PasskeyBackupRecord> = emptyList()
)

@Serializable
data class FsAuthBackupPayload(
    val items: List<BackupVaultItemDto>,
    val passkeys: List<BackupPasskeyDto> = emptyList()
)

@Serializable
data class BackupHistoryDto(
    val password: String,
    val archivedAtMillis: Long
)

@Serializable
data class BackupVaultItemDto(
    val id: String,
    val type: String,
    val brandKey: String = "",
    val title: String,
    val username: String = "",
    val password: String = "",
    val url: String = "",
    val packageName: String = "",
    val totpSecret: String = "",
    val noteContent: String = "",
    val starred: Boolean = false,
    val tags: List<String> = emptyList(),
    val history: List<BackupHistoryDto> = emptyList(),
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L,
    val lastUsedAtMillis: Long = 0L,
    val deletedAtMillis: Long? = null
)

/**
 * Encodes and decodes self-contained `.fsauth` encrypted backup containers
 * matching the JSON Envelope specification in docs/backend-handoff.md 5.1.
 */
class FsAuthBackupCodec(
    private val kdf: PasswordKdf,
    private val defaultKdfParams: KdfParams = KdfParams.DEFAULT
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    private val compactJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    fun encodeEncrypted(
        items: List<VaultItem>,
        password: CharArray,
        exportedAtEpochSec: Long = System.currentTimeMillis() / 1000L,
        passkeys: List<PasskeyBackupRecord> = emptyList()
    ): String {
        require(password.isNotEmpty()) { "备份密码不能为空" }
        val payloadObj = FsAuthBackupPayload(
            items = items.map { it.toBackupDto() },
            passkeys = passkeys.map { it.toBackupDto() }
        )
        val plaintextBytes = compactJson.encodeToString(payloadObj).toByteArray(StandardCharsets.UTF_8)
        val salt = CryptoRandom.nextBytes(defaultKdfParams.saltLengthBytes)
        val key = kdf.deriveKey(password, salt, defaultKdfParams)

        return try {
            val encrypted = AesGcmCipher.encrypt(
                key = key,
                plaintext = plaintextBytes,
                associatedData = BACKUP_AAD
            )
            val envelope = FsAuthBackupEnvelope(
                format = FsAuthBackupEnvelope.FORMAT_ID,
                version = FsAuthBackupEnvelope.CURRENT_VERSION,
                exportedAt = exportedAtEpochSec,
                kdf = FsAuthBackupKdfHeader(
                    algorithm = defaultKdfParams.algorithm,
                    memoryKiB = defaultKdfParams.memoryKiB,
                    iterations = defaultKdfParams.iterations,
                    parallelism = defaultKdfParams.parallelism,
                    salt = Base64.getEncoder().encodeToString(salt)
                ),
                cipher = FsAuthBackupCipherHeader(
                    algorithm = AesGcmCipher.ALGORITHM,
                    iv = Base64.getEncoder().encodeToString(encrypted.iv)
                ),
                payload = Base64.getEncoder().encodeToString(encrypted.ciphertextWithTag)
            )
            json.encodeToString(envelope)
        } finally {
            MemoryWiper.wipe(key)
            MemoryWiper.wipe(plaintextBytes)
        }
    }

    fun decodeEncrypted(rawEnvelopeJson: String, password: CharArray): List<VaultItem> =
        decodeEncryptedBundle(rawEnvelopeJson, password).items

    fun decodeEncryptedBundle(rawEnvelopeJson: String, password: CharArray): DecodedFsAuthBackup {
        require(password.isNotEmpty()) { "请输入备份文件密码" }
        val cleanedText = rawEnvelopeJson.removePrefix("\uFEFF").trim()
        require(cleanedText.isNotEmpty()) { "所选 .fsauth 备份文件内容为空" }

        val envelope = runCatching {
            compactJson.decodeFromString<FsAuthBackupEnvelope>(cleanedText)
        }.getOrElse { e ->
            if (cleanedText.startsWith("{") && cleanedText.contains("\"items\"") && !cleanedText.contains("\"kdf\"")) {
                throw IllegalArgumentException("所选文件为明文 JSON 导出，并非 .fsauth 加密备份", e)
            }
            throw IllegalArgumentException("无效的 .fsauth 备份文件格式，请确认选择了正确的备份文件", e)
        }

        require(envelope.format == FsAuthBackupEnvelope.FORMAT_ID) {
            "不支持的备份格式：${envelope.format}"
        }
        require(envelope.version <= FsAuthBackupEnvelope.CURRENT_VERSION) {
            "备份文件版本过高（v${envelope.version}），请升级 FSAuth"
        }

        val kdfParams = KdfParams(
            version = envelope.version,
            algorithm = envelope.kdf.algorithm,
            memoryKiB = envelope.kdf.memoryKiB,
            iterations = envelope.kdf.iterations,
            parallelism = envelope.kdf.parallelism
        )
        val mimeDecoder = Base64.getMimeDecoder()
        val salt = runCatching { mimeDecoder.decode(envelope.kdf.salt.trim()) }
            .getOrElse { throw IllegalArgumentException("备份文件盐值数据已损坏", it) }
        val iv = runCatching { mimeDecoder.decode(envelope.cipher.iv.trim()) }
            .getOrElse { throw IllegalArgumentException("备份文件加密头已损坏", it) }
        val ciphertext = runCatching { mimeDecoder.decode(envelope.payload.trim()) }
            .getOrElse { throw IllegalArgumentException("备份文件密文载荷已损坏", it) }

        val key = kdf.deriveKey(password, salt, kdfParams)
        val plaintextBytes = try {
            AesGcmCipher.decrypt(
                key = key,
                encrypted = AesGcmEncryptedData(iv = iv, ciphertextWithTag = ciphertext),
                associatedData = BACKUP_AAD
            )
        } catch (e: CryptoAuthenticationException) {
            throw InvalidMasterPasswordException("备份密码错误或文件已损坏", e)
        } finally {
            MemoryWiper.wipe(key)
        }

        return try {
            val payload = compactJson.decodeFromString<FsAuthBackupPayload>(
                String(plaintextBytes, StandardCharsets.UTF_8)
            )
            DecodedFsAuthBackup(
                items = payload.items.map { it.toDomainModel() },
                passkeys = payload.passkeys.map { it.toDomainRecord() }
            )
        } finally {
            MemoryWiper.wipe(plaintextBytes)
        }
    }

    fun encodePlaintextJson(items: List<VaultItem>): String {
        val payload = FsAuthBackupPayload(items = items.map { it.toBackupDto() })
        return json.encodeToString(payload)
    }

    fun encodePlaintextCsv(items: List<VaultItem>): String {
        val headers = listOf(
            "type", "title", "username", "password", "url",
            "package_name", "totp", "note", "tags", "starred"
        )
        val rows = items.filterNot { it.isInTrash }.map { item ->
            listOf(
                item.type.name,
                item.title,
                item.username,
                item.password,
                item.url,
                item.packageName,
                item.totpSecret,
                item.noteContent,
                item.tags.joinToString(";"),
                item.starred.toString()
            )
        }
        return CsvCodec.writeRows(headers, rows)
    }

    companion object {
        private val BACKUP_AAD = "fsauth-backup:v1".toByteArray(StandardCharsets.UTF_8)
    }
}

private fun VaultItem.toBackupDto(): BackupVaultItemDto = BackupVaultItemDto(
    id = id,
    type = type.name,
    brandKey = brandKey,
    title = title,
    username = username,
    password = password,
    url = url,
    packageName = packageName,
    totpSecret = totpSecret,
    noteContent = noteContent,
    starred = starred,
    tags = tags,
    history = history.map { BackupHistoryDto(password = it.password, archivedAtMillis = it.archivedAtMillis) },
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis,
    lastUsedAtMillis = lastUsedAtMillis,
    deletedAtMillis = deletedAtMillis
)

private fun BackupVaultItemDto.toDomainModel(): VaultItem {
    val resolvedType = VaultItemType.entries.find { it.name == type } ?: VaultItemType.LOGIN
    return VaultItem(
        id = id,
        type = resolvedType,
        brandKey = brandKey,
        title = title,
        pinyinIndex = PinyinSearchIndexer.buildPinyinTokens(title),
        username = username,
        password = password,
        url = url,
        packageName = packageName,
        totpSecret = totpSecret,
        starred = starred,
        tags = tags,
        updatedAt = SqlCipherVaultRepository.formatTimestamp(updatedAtMillis),
        history = history.map {
            PasswordHistoryEntry(
                password = it.password,
                archivedAt = SqlCipherVaultRepository.formatTimestamp(it.archivedAtMillis),
                archivedAtMillis = it.archivedAtMillis
            )
        },
        noteContent = noteContent,
        deletedDaysLeft = SqlCipherVaultRepository.computeDeletedDaysLeft(deletedAtMillis),
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis,
        lastUsedAtMillis = lastUsedAtMillis,
        deletedAtMillis = deletedAtMillis
    )
}

private fun PasskeyBackupRecord.toBackupDto(): BackupPasskeyDto = BackupPasskeyDto(
    credentialId = credentialId,
    rpId = rpId,
    rpName = rpName,
    userIdBase64Url = userIdBase64Url,
    userName = userName,
    privateKeyPkcs8Base64 = privateKeyPkcs8Base64,
    signCount = signCount,
    createdAtMillis = createdAtMillis
)

private fun BackupPasskeyDto.toDomainRecord(): PasskeyBackupRecord = PasskeyBackupRecord(
    credentialId = credentialId,
    rpId = rpId,
    rpName = rpName,
    userIdBase64Url = userIdBase64Url,
    userName = userName,
    privateKeyPkcs8Base64 = privateKeyPkcs8Base64,
    signCount = signCount,
    createdAtMillis = createdAtMillis
)
