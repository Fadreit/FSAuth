package com.fsauth.app.data.repository

import com.fsauth.app.crypto.MemoryWiper
import com.fsauth.app.crypto.ParsedPasskeyCreateOptions
import com.fsauth.app.crypto.ParsedPasskeyGetOptions
import com.fsauth.app.crypto.PasskeyCryptoEngine
import com.fsauth.app.crypto.VaultSessionManager
import com.fsauth.app.data.local.PasskeyCredentialEntity
import com.fsauth.app.domain.model.PasskeyCredential
import com.fsauth.app.domain.model.VaultItemType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class PasskeyBackupRecord(
    val credentialId: String,
    val rpId: String,
    val rpName: String,
    val userIdBase64Url: String,
    val userName: String,
    val privateKeyPkcs8Base64: String,
    val signCount: Long,
    val createdAtMillis: Long
)

interface PasskeyRepository {
    suspend fun getAllPasskeys(): List<PasskeyCredential>
    suspend fun findByRpId(rpId: String): List<PasskeyCredential>
    suspend fun findById(credentialId: String): PasskeyCredential?
    suspend fun createAndStorePasskey(
        options: ParsedPasskeyCreateOptions,
        origin: String,
        clientDataHashOverride: ByteArray? = null,
        androidPackageName: String? = null
    ): Pair<PasskeyCredential, String>

    suspend fun createLocalPasskey(
        rpId: String,
        rpName: String,
        userName: String
    ): PasskeyCredential

    suspend fun signAssertion(
        credentialId: String,
        options: ParsedPasskeyGetOptions,
        origin: String,
        clientDataHashOverride: ByteArray? = null,
        androidPackageName: String? = null
    ): String

    suspend fun deletePasskey(credentialId: String)
    suspend fun deletePasskeys(credentialIds: List<String>)
    suspend fun exportForEncryptedBackup(): List<PasskeyBackupRecord>
    suspend fun importFromEncryptedBackup(records: List<PasskeyBackupRecord>): Int
}

class SqlCipherPasskeyRepository(
    private val sessionManager: VaultSessionManager
) : PasskeyRepository {

    override suspend fun getAllPasskeys(): List<PasskeyCredential> = withContext(Dispatchers.IO) {
        val db = sessionManager.databaseOrNull() ?: return@withContext emptyList()
        db.passkeyDao().getAll().map { it.toDomain() }
    }

    override suspend fun findByRpId(rpId: String): List<PasskeyCredential> = withContext(Dispatchers.IO) {
        val db = sessionManager.databaseOrNull() ?: return@withContext emptyList()
        val normalized = rpId.trim().lowercase()
        if (normalized.isEmpty()) return@withContext emptyList()
        db.passkeyDao().findByRpId(normalized).map { it.toDomain() }
    }

    override suspend fun findById(credentialId: String): PasskeyCredential? = withContext(Dispatchers.IO) {
        val db = sessionManager.databaseOrNull() ?: return@withContext null
        db.passkeyDao().findById(credentialId)?.toDomain()
    }

    override suspend fun createAndStorePasskey(
        options: ParsedPasskeyCreateOptions,
        origin: String,
        clientDataHashOverride: ByteArray?,
        androidPackageName: String?
    ): Pair<PasskeyCredential, String> = withContext(Dispatchers.IO) {
        val db = sessionManager.requireDatabase()
        val normalizedRpId = options.rpId.trim().lowercase()
        val existingForRp = db.passkeyDao().findByRpId(normalizedRpId)
        if (options.excludedCredentialIds.isNotEmpty() &&
            existingForRp.any { it.credentialId in options.excludedCredentialIds }
        ) {
            throw IllegalStateException("该账号已保存过通行密钥")
        }

        val registration = PasskeyCryptoEngine.createRegistrationResponse(
            options = options.copy(rpId = normalizedRpId),
            origin = origin,
            clientDataHashOverride = clientDataHashOverride,
            androidPackageName = androidPackageName
        )
        val material = registration.material
        val aad = PasskeyCryptoEngine.passkeyAad(normalizedRpId, material.credentialIdBase64Url)
        val encryptedPrivateKey = try {
            sessionManager.encryptWithSessionDek(material.privateKeyPkcs8, aad)
        } finally {
            MemoryWiper.wipe(material.privateKeyPkcs8)
        }

        val now = System.currentTimeMillis()
        val entity = PasskeyCredentialEntity(
            credentialId = material.credentialIdBase64Url,
            rpId = normalizedRpId,
            rpName = options.rpName.trim().ifEmpty { normalizedRpId },
            userId = options.userId,
            userName = options.userName.trim().ifEmpty { "默认账号" },
            privateKeyEncrypted = encryptedPrivateKey,
            signCount = 0L,
            createdAt = now
        )
        db.passkeyDao().upsert(entity)
        entity.toDomain() to registration.registrationResponseJson
    }

    override suspend fun createLocalPasskey(
        rpId: String,
        rpName: String,
        userName: String
    ): PasskeyCredential = withContext(Dispatchers.IO) {
        val db = sessionManager.requireDatabase()
        val cleanRpId = DomainMatcher.extractHost(rpId).ifBlank { rpId.trim().lowercase() }
        require(cleanRpId.isNotEmpty()) { "请输入有效的网站域名" }

        val material = PasskeyCryptoEngine.generateEs256Credential()
        val aad = PasskeyCryptoEngine.passkeyAad(cleanRpId, material.credentialIdBase64Url)
        val encryptedPrivateKey = try {
            sessionManager.encryptWithSessionDek(material.privateKeyPkcs8, aad)
        } finally {
            MemoryWiper.wipe(material.privateKeyPkcs8)
        }

        val cleanUser = userName.trim().ifEmpty { "user" }
        val entity = PasskeyCredentialEntity(
            credentialId = material.credentialIdBase64Url,
            rpId = cleanRpId,
            rpName = rpName.trim().ifEmpty { cleanRpId },
            userId = cleanUser.toByteArray(Charsets.UTF_8),
            userName = cleanUser,
            privateKeyEncrypted = encryptedPrivateKey,
            signCount = 0L,
            createdAt = System.currentTimeMillis()
        )
        db.passkeyDao().upsert(entity)
        entity.toDomain()
    }

    override suspend fun signAssertion(
        credentialId: String,
        options: ParsedPasskeyGetOptions,
        origin: String,
        clientDataHashOverride: ByteArray?,
        androidPackageName: String?
    ): String = withContext(Dispatchers.IO) {
        val db = sessionManager.requireDatabase()
        val entity = db.passkeyDao().findById(credentialId)
            ?: throw IllegalStateException("未找到指定的通行密钥")

        val normalizedRpId = options.rpId.trim().lowercase()
        require(entity.rpId.equals(normalizedRpId, ignoreCase = true)) {
            "通行密钥域名不匹配"
        }

        val aad = PasskeyCryptoEngine.passkeyAad(entity.rpId, entity.credentialId)
        val privateKeyPkcs8 = sessionManager.decryptWithSessionDek(entity.privateKeyEncrypted, aad)
        val nextSignCount = entity.signCount + 1L

        return@withContext try {
            val assertionJson = PasskeyCryptoEngine.createAssertionResponse(
                credentialIdBase64Url = entity.credentialId,
                rpId = entity.rpId,
                userIdBytes = entity.userId,
                privateKeyPkcs8 = privateKeyPkcs8,
                nextSignCount = nextSignCount,
                challenge = options.challenge,
                origin = origin,
                clientDataHashOverride = clientDataHashOverride,
                androidPackageName = androidPackageName
            )
            db.passkeyDao().updateSignCount(entity.credentialId, nextSignCount)
            assertionJson
        } finally {
            MemoryWiper.wipe(privateKeyPkcs8)
        }
    }

    override suspend fun deletePasskey(credentialId: String) = withContext(Dispatchers.IO) {
        val db = sessionManager.requireDatabase()
        db.passkeyDao().delete(credentialId)
    }

    override suspend fun deletePasskeys(credentialIds: List<String>) = withContext(Dispatchers.IO) {
        if (credentialIds.isEmpty()) return@withContext
        val db = sessionManager.requireDatabase()
        credentialIds.chunked(200).forEach { chunk ->
            db.passkeyDao().deleteBatch(chunk)
        }
    }

    override suspend fun exportForEncryptedBackup(): List<PasskeyBackupRecord> = withContext(Dispatchers.IO) {
        val db = sessionManager.databaseOrNull() ?: return@withContext emptyList()
        db.passkeyDao().getAll().mapNotNull { entity ->
            val aad = PasskeyCryptoEngine.passkeyAad(entity.rpId, entity.credentialId)
            val pkcs8 = runCatching {
                sessionManager.decryptWithSessionDek(entity.privateKeyEncrypted, aad)
            }.getOrNull() ?: return@mapNotNull null
            try {
                PasskeyBackupRecord(
                    credentialId = entity.credentialId,
                    rpId = entity.rpId,
                    rpName = entity.rpName,
                    userIdBase64Url = PasskeyCryptoEngine.encodeBase64Url(entity.userId),
                    userName = entity.userName,
                    privateKeyPkcs8Base64 = PasskeyCryptoEngine.encodeBase64Url(pkcs8),
                    signCount = entity.signCount,
                    createdAtMillis = entity.createdAt
                )
            } finally {
                MemoryWiper.wipe(pkcs8)
            }
        }
    }

    override suspend fun importFromEncryptedBackup(records: List<PasskeyBackupRecord>): Int = withContext(Dispatchers.IO) {
        if (records.isEmpty()) return@withContext 0
        val db = sessionManager.requireDatabase()
        var imported = 0
        for (rec in records) {
            if (rec.credentialId.isBlank() || rec.rpId.isBlank() || rec.privateKeyPkcs8Base64.isBlank()) continue
            val existing = db.passkeyDao().findById(rec.credentialId)
            if (existing != null) continue
            val pkcs8 = runCatching {
                PasskeyCryptoEngine.decodeBase64Url(rec.privateKeyPkcs8Base64)
            }.getOrNull() ?: continue
            val encrypted = try {
                val aad = PasskeyCryptoEngine.passkeyAad(rec.rpId.lowercase(), rec.credentialId)
                sessionManager.encryptWithSessionDek(pkcs8, aad)
            } finally {
                MemoryWiper.wipe(pkcs8)
            }
            val userIdBytes = runCatching {
                PasskeyCryptoEngine.decodeBase64Url(rec.userIdBase64Url)
            }.getOrDefault(ByteArray(0))
            db.passkeyDao().upsert(
                PasskeyCredentialEntity(
                    credentialId = rec.credentialId,
                    rpId = rec.rpId.lowercase(),
                    rpName = rec.rpName.ifBlank { rec.rpId },
                    userId = userIdBytes,
                    userName = rec.userName.ifBlank { "默认账号" },
                    privateKeyEncrypted = encrypted,
                    signCount = rec.signCount,
                    createdAt = rec.createdAtMillis.takeIf { it > 0L } ?: System.currentTimeMillis()
                )
            )
            imported++
        }
        imported
    }

    private fun PasskeyCredentialEntity.toDomain(): PasskeyCredential {
        val brandKey = DomainMatcher.inferBrandKey(
            title = rpName,
            url = rpId,
            packageName = "",
            type = VaultItemType.LOGIN
        )
        return PasskeyCredential(
            credentialId = credentialId,
            rpId = rpId,
            rpName = rpName,
            userIdBase64Url = PasskeyCryptoEngine.encodeBase64Url(userId),
            userName = userName,
            signCount = signCount,
            createdAt = DATE_FORMATTER.format(Instant.ofEpochMilli(createdAt)),
            createdAtMillis = createdAt,
            brandKey = brandKey
        )
    }

    companion object {
        private val DATE_FORMATTER: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault())
    }
}
