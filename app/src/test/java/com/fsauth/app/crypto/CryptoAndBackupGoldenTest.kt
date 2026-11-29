package com.fsauth.app.crypto

import com.fsauth.app.data.local.DataStoreLocalSettingsStore
import com.fsauth.app.data.local.PeriodicMasterCheckState
import com.fsauth.app.data.transfer.FsAuthBackupCodec
import com.fsauth.app.domain.model.PasswordHistoryEntry
import com.fsauth.app.domain.model.SecuritySettings
import com.fsauth.app.domain.model.VaultItem
import com.fsauth.app.domain.model.VaultItemType
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.nio.charset.StandardCharsets

/**
 * Golden Unit Test Suite #1 (per fsauth.md 5.5 & backend-handoff.md 8.2):
 * Verifies Argon2id derivation, AES-256-GCM integrity, dual-layer DEK/KEK wrapping,
 * wrong-password rejection, lossless master-password rotation, memory wiping,
 * periodic master-password check logic, and `.fsauth` encrypted backup round-trip.
 */
class CryptoAndBackupGoldenTest {

    private val kdf = BouncyCastleArgon2Kdf()

    // Fast test KDF params for rapid CI execution while testing real Argon2id RFC 9106 algorithm
    private val fastTestParams = KdfParams(
        version = 1,
        algorithm = KdfParams.ALGORITHM_ARGON2ID,
        memoryKiB = 1024,
        iterations = 2,
        parallelism = 1,
        hashLengthBytes = 32,
        saltLengthBytes = 16
    )

    private class InMemoryMetadataStorage : KeyMetadataStorage {
        var meta: MasterKeyMetadata? = null
        override fun exists(): Boolean = meta != null
        override fun read(): MasterKeyMetadata? = meta
        override fun write(metadata: MasterKeyMetadata) {
            meta = metadata
        }
        override fun clear() {
            meta = null
        }
    }

    @Test
    fun argon2id_productionBaselineParams_derivesDeterministic256BitKey() {
        val salt = ByteArray(16) { (it + 1).toByte() }
        val key1 = kdf.deriveKey("FSAuth-Master-2026!".toCharArray(), salt, KdfParams.DEFAULT)
        val key2 = kdf.deriveKey("FSAuth-Master-2026!".toCharArray(), salt, KdfParams.DEFAULT)
        val keyDifferentPwd = kdf.deriveKey("FSAuth-Wrong-2026!".toCharArray(), salt, KdfParams.DEFAULT)

        assertEquals(32, key1.size)
        assertArrayEquals(key1, key2)
        assertFalse(key1.contentEquals(keyDifferentPwd))
    }

    @Test
    fun aesGcm_roundTripAndTamperRejection() {
        val key = CryptoRandom.nextBytes(32)
        val plaintext = "Top-secret vault payload 中文测试 123!".toByteArray(StandardCharsets.UTF_8)
        val aad = "fsauth:test:v1".toByteArray(StandardCharsets.UTF_8)

        val encrypted = AesGcmCipher.encrypt(key, plaintext, aad)
        assertEquals(12, encrypted.iv.size)
        assertFalse(encrypted.ciphertextWithTag.contentEquals(plaintext))

        val decrypted = AesGcmCipher.decrypt(key, encrypted, aad)
        assertArrayEquals(plaintext, decrypted)

        // Tamper 1 bit in ciphertext
        val tampered = encrypted.copy(
            ciphertextWithTag = encrypted.ciphertextWithTag.copyOf().also { it[0] = (it[0].toInt() xor 0x01).toByte() }
        )
        try {
            AesGcmCipher.decrypt(key, tampered, aad)
            fail("Expected CryptoAuthenticationException on tampered ciphertext")
        } catch (_: CryptoAuthenticationException) {
            // Expected
        }

        // Wrong AAD must also fail
        try {
            AesGcmCipher.decrypt(key, encrypted, "wrong-aad".toByteArray(StandardCharsets.UTF_8))
            fail("Expected CryptoAuthenticationException on AAD mismatch")
        } catch (_: CryptoAuthenticationException) {
            // Expected
        }
    }

    @Test
    fun vaultKeyManager_initializeUnlockWrongPasswordAndMasterPasswordRotationPreservesDek() {
        val storage = InMemoryMetadataStorage()
        val manager = VaultKeyManager(kdf, storage, fastTestParams)
        assertFalse(manager.isInitialized())

        val initialDek = manager.initializeVault("OldMaster#2026".toCharArray())
        assertTrue(manager.isInitialized())
        assertEquals(32, initialDek.size)

        val metaBefore = storage.read()
        assertNotNull(metaBefore)

        // Unlock with correct password returns identical DEK
        val unlockedDek = manager.unlockWithMasterPassword("OldMaster#2026".toCharArray())
        assertArrayEquals(initialDek, unlockedDek)

        // Wrong password must be rejected
        assertFalse(manager.verifyMasterPassword("WrongMaster#2026".toCharArray()))
        try {
            manager.unlockWithMasterPassword("WrongMaster#2026".toCharArray())
            fail("Expected InvalidMasterPasswordException for wrong password")
        } catch (_: InvalidMasterPasswordException) {
            // Expected
        }

        // Rotate master password: DEK MUST remain identical while salt & IV change
        manager.changeMasterPassword("OldMaster#2026".toCharArray(), "NewStrongerMaster!2027".toCharArray())
        val metaAfter = storage.read()!!
        assertNotEquals(metaBefore!!.saltBase64, metaAfter.saltBase64)
        assertNotEquals(metaBefore.wrappedDekIvBase64, metaAfter.wrappedDekIvBase64)

        // Old password no longer works
        assertFalse(manager.verifyMasterPassword("OldMaster#2026".toCharArray()))
        // New password unwraps THE EXACT SAME DEK (so SQLCipher DB needs no rewrite)
        val dekAfterRotation = manager.unlockWithMasterPassword("NewStrongerMaster!2027".toCharArray())
        assertArrayEquals(initialDek, dekAfterRotation)

        MemoryWiper.wipe(initialDek)
        MemoryWiper.wipe(unlockedDek)
        MemoryWiper.wipe(dekAfterRotation)
        assertTrue(initialDek.all { it == 0.toByte() })
    }

    @Test
    fun fileKeyMetadataStorage_persistsAndReloadsCleanly() {
        val tempFile = File.createTempFile("fsauth_key_meta_", ".json")
        try {
            val fileStorage = FileKeyMetadataStorage(tempFile)
            val manager = VaultKeyManager(kdf, fileStorage, fastTestParams)
            val dek = manager.initializeVault("FileMetaPass#99".toCharArray())

            val reloadedManager = VaultKeyManager(kdf, FileKeyMetadataStorage(tempFile), fastTestParams)
            assertTrue(reloadedManager.isInitialized())
            val reloadedDek = reloadedManager.unlockWithMasterPassword("FileMetaPass#99".toCharArray())
            assertArrayEquals(dek, reloadedDek)
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun fsauthBackupContainer_exportAndImportIs100PercentLossless() {
        val codec = FsAuthBackupCodec(kdf, fastTestParams)
        val sampleItems = listOf(
            VaultItem(
                id = "id-login-1",
                type = VaultItemType.LOGIN,
                brandKey = "github",
                title = "GitHub 开发者",
                pinyinIndex = "github kaifazhe",
                username = "dev@fsauth.org",
                password = "Gh#9kL2\$vP8mQ4!xR",
                url = "https://github.com/login",
                packageName = "com.github.android",
                totpSecret = "otpauth://totp/GitHub:dev%40fsauth.org?secret=JBSWY3DPEHPK3PXP&issuer=GitHub",
                starred = true,
                tags = listOf("开发", "高频"),
                history = listOf(
                    PasswordHistoryEntry("OldPass!123", "2026-08-14 21:05", 1786712700000L),
                    PasswordHistoryEntry("InitPass#000", "2026-02-09 10:30", 1770604200000L)
                ),
                noteContent = "包含中文与换行\n第二行备注",
                createdAtMillis = 1770000000000L,
                updatedAtMillis = 1795000000000L,
                lastUsedAtMillis = 1795500000000L,
                deletedAtMillis = null
            ),
            VaultItem(
                id = "id-trash-2",
                type = VaultItemType.NOTE,
                brandKey = "note",
                title = "已删除恢复码",
                pinyinIndex = "yishanchu huifuma",
                username = "2FA 恢复码",
                noteContent = "code-1\ncode-2",
                tags = listOf("安全"),
                createdAtMillis = 1771000000000L,
                updatedAtMillis = 1794000000000L,
                deletedAtMillis = 1795100000000L
            )
        )

        val backupJson = codec.encodeEncrypted(
            items = sampleItems,
            password = "BackupSecret#2026".toCharArray(),
            exportedAtEpochSec = 1795843200L
        )
        assertTrue(backupJson.contains("\"format\": \"fsauth-backup\""))
        assertTrue(backupJson.contains("\"algorithm\": \"argon2id\""))
        assertTrue(backupJson.contains("\"algorithm\": \"AES-256-GCM\""))
        // Ciphertext must never expose plaintext password or note
        assertFalse(backupJson.contains("Gh#9kL2\$vP8mQ4!xR"))
        assertFalse(backupJson.contains("OldPass!123"))

        // Wrong backup password rejected
        try {
            codec.decodeEncrypted(backupJson, "WrongBackupPass".toCharArray())
            fail("Expected InvalidMasterPasswordException on wrong backup password")
        } catch (_: InvalidMasterPasswordException) {
            // Expected
        }

        // Correct password restores every field identically
        val restored = codec.decodeEncrypted(backupJson, "BackupSecret#2026".toCharArray())
        assertEquals(2, restored.size)

        val first = restored[0]
        assertEquals("id-login-1", first.id)
        assertEquals(VaultItemType.LOGIN, first.type)
        assertEquals("GitHub 开发者", first.title)
        assertEquals("dev@fsauth.org", first.username)
        assertEquals("Gh#9kL2\$vP8mQ4!xR", first.password)
        assertEquals("https://github.com/login", first.url)
        assertEquals("com.github.android", first.packageName)
        assertEquals(sampleItems[0].totpSecret, first.totpSecret)
        assertTrue(first.starred)
        assertEquals(listOf("开发", "高频"), first.tags)
        assertEquals(2, first.history.size)
        assertEquals("OldPass!123", first.history[0].password)
        assertEquals(1786712700000L, first.history[0].archivedAtMillis)
        assertEquals("包含中文与换行\n第二行备注", first.noteContent)
        assertEquals(1770000000000L, first.createdAtMillis)
        assertEquals(1795000000000L, first.updatedAtMillis)

        val second = restored[1]
        assertEquals("id-trash-2", second.id)
        assertEquals(VaultItemType.NOTE, second.type)
        assertEquals(1795100000000L, second.deletedAtMillis)
    }

    @Test
    fun fsauthBackupContainer_toleratesBomWhitespaceAndRejectsPlaintextJsonClearly() {
        val codec = FsAuthBackupCodec(kdf, fastTestParams)
        val item = VaultItem(
            id = "id-bom-1",
            type = VaultItemType.LOGIN,
            brandKey = "github",
            title = "GitHub",
            pinyinIndex = "github",
            username = "dev@fsauth.org",
            password = "Secret!2026"
        )
        val encoded = codec.encodeEncrypted(listOf(item), "BackupPwd#1".toCharArray())
        val withBomAndWhitespace = "\uFEFF\n  $encoded  \r\n"

        val restored = codec.decodeEncrypted(withBomAndWhitespace, "BackupPwd#1".toCharArray())
        assertEquals(1, restored.size)
        assertEquals("GitHub", restored[0].title)

        // Plaintext JSON export should fail with clear diagnostic message
        val plaintextJson = codec.encodePlaintextJson(listOf(item))
        try {
            codec.decodeEncrypted(plaintextJson, "BackupPwd#1".toCharArray())
            fail("Expected IllegalArgumentException for plaintext JSON imported as .fsauth")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message.orEmpty().contains("明文 JSON"))
        }
    }

    @Test
    fun periodicMasterCheck_enforces7DayIntervalAndRebootDetection() {
        val enabledSettings = SecuritySettings(biometricEnabled = true, periodicMasterCheck = true)
        val disabledSettings = SecuritySettings(biometricEnabled = true, periodicMasterCheck = false)
        val baseTime = 1_795_000_000_000L
        val state = PeriodicMasterCheckState(
            lastMasterPasswordVerifiedAtMillis = baseTime,
            lastVerifiedBootCount = 10
        )

        // Disabled setting never forces check
        assertFalse(
            DataStoreLocalSettingsStore.shouldRequireMasterPasswordCheck(
                disabledSettings, state, baseTime + 30L * 86_400_000L, 99
            )
        )
        // Within 7 days & same boot count -> biometric allowed
        assertFalse(
            DataStoreLocalSettingsStore.shouldRequireMasterPasswordCheck(
                enabledSettings, state, baseTime + 3L * 86_400_000L, 10
            )
        )
        // After 7 days -> forces master password check
        assertTrue(
            DataStoreLocalSettingsStore.shouldRequireMasterPasswordCheck(
                enabledSettings, state, baseTime + 7L * 86_400_000L, 10
            )
        )
        // Device rebooted (bootCount changed) -> forces master password check
        assertTrue(
            DataStoreLocalSettingsStore.shouldRequireMasterPasswordCheck(
                enabledSettings, state, baseTime + 60_000L, 11
            )
        )
    }
}
