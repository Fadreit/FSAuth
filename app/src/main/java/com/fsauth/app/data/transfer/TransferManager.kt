package com.fsauth.app.data.transfer

import com.fsauth.app.crypto.InvalidMasterPasswordException
import com.fsauth.app.crypto.PasswordKdf
import com.fsauth.app.crypto.VaultSessionManager
import com.fsauth.app.data.repository.PasskeyBackupRecord
import com.fsauth.app.data.repository.PasskeyRepository
import com.fsauth.app.data.repository.VaultRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets

interface TransferManager {
    suspend fun exportEncrypted(outputStream: OutputStream, backupPassword: CharArray): Result<Int>
    suspend fun exportPlaintext(
        outputStream: OutputStream,
        format: PlaintextExportFormat,
        masterPassword: CharArray
    ): Result<Int>

    suspend fun previewImport(
        format: ImportSourceFormat,
        inputStream: InputStream,
        backupPassword: CharArray? = null
    ): Result<ImportPreview>

    suspend fun previewGoogleAuthUri(migrationUri: String): Result<ImportPreview>

    suspend fun commitImport(preview: ImportPreview, strategy: DuplicateStrategy): Result<Int>
}

class DefaultTransferManager(
    kdf: PasswordKdf,
    private val sessionManager: VaultSessionManager,
    private val repository: VaultRepository,
    private val passkeyRepository: PasskeyRepository
) : TransferManager {

    private val backupCodec = FsAuthBackupCodec(kdf)

    override suspend fun exportEncrypted(
        outputStream: OutputStream,
        backupPassword: CharArray
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val allItems = repository.getAllItemsForBackup()
            val allPasskeys = passkeyRepository.exportForEncryptedBackup()
            val encoded = backupCodec.encodeEncrypted(
                items = allItems,
                password = backupPassword,
                passkeys = allPasskeys
            )
            outputStream.use { out ->
                out.write(encoded.toByteArray(StandardCharsets.UTF_8))
                out.flush()
            }
            allItems.size + allPasskeys.size
        }
    }

    override suspend fun exportPlaintext(
        outputStream: OutputStream,
        format: PlaintextExportFormat,
        masterPassword: CharArray
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            if (!sessionManager.verifyMasterPassword(masterPassword)) {
                throw InvalidMasterPasswordException("主密码验证失败，无法导出明文")
            }
            val items = repository.getActiveItems()
            val content = when (format) {
                PlaintextExportFormat.CSV -> backupCodec.encodePlaintextCsv(items)
                PlaintextExportFormat.JSON -> backupCodec.encodePlaintextJson(items)
            }
            outputStream.use { out ->
                out.write(content.toByteArray(StandardCharsets.UTF_8))
                out.flush()
            }
            items.size
        }
    }

    override suspend fun previewImport(
        format: ImportSourceFormat,
        inputStream: InputStream,
        backupPassword: CharArray?
    ): Result<ImportPreview> = withContext(Dispatchers.IO) {
        runCatching {
            val rawBytes = inputStream.use { it.readBytes() }
            require(rawBytes.isNotEmpty()) { "所选文件内容为空，请重新选择" }
            var parsedPasskeys: List<PasskeyBackupRecord> = emptyList()
            val parsedItems = when (format) {
                ImportSourceFormat.FSAUTH -> {
                    val pwd = backupPassword?.takeIf { it.isNotEmpty() }
                        ?: throw IllegalArgumentException("导入 .fsauth 备份需要输入备份密码")
                    val bundle = backupCodec.decodeEncryptedBundle(String(rawBytes, StandardCharsets.UTF_8), pwd)
                    parsedPasskeys = bundle.passkeys
                    bundle.items
                }
                ImportSourceFormat.CHROME ->
                    EcosystemImportParsers.parseChromeCsv(String(rawBytes, StandardCharsets.UTF_8))
                ImportSourceFormat.BITWARDEN ->
                    EcosystemImportParsers.parseBitwarden(String(rawBytes, StandardCharsets.UTF_8))
                ImportSourceFormat.ONE_PASSWORD ->
                    EcosystemImportParsers.parseOnePassword(rawBytes)
                ImportSourceFormat.GOOGLE_AUTHENTICATOR ->
                    GoogleAuthMigrationParser.parseUri(String(rawBytes, StandardCharsets.UTF_8))
            }
            val existing = repository.getActiveItems()
            EcosystemImportParsers.buildImportPreview(format, parsedItems, existing)
                .copy(parsedPasskeys = parsedPasskeys)
        }
    }

    override suspend fun previewGoogleAuthUri(migrationUri: String): Result<ImportPreview> =
        withContext(Dispatchers.IO) {
            runCatching {
                val parsedItems = GoogleAuthMigrationParser.parseUri(migrationUri)
                val existing = repository.getActiveItems()
                EcosystemImportParsers.buildImportPreview(
                    ImportSourceFormat.GOOGLE_AUTHENTICATOR,
                    parsedItems,
                    existing
                )
            }
        }

    override suspend fun commitImport(
        preview: ImportPreview,
        strategy: DuplicateStrategy
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val importedItems = repository.importItemsInTransaction(preview.parsedItems, strategy)
            val importedPasskeys = passkeyRepository.importFromEncryptedBackup(preview.parsedPasskeys)
            importedItems + importedPasskeys
        }
    }
}
