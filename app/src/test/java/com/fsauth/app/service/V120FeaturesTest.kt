package com.fsauth.app.service

import com.fsauth.app.crypto.AesGcmEncryptedData
import com.fsauth.app.crypto.BouncyCastleArgon2Kdf
import com.fsauth.app.crypto.FileKeyMetadataStorage
import com.fsauth.app.crypto.KdfParams
import com.fsauth.app.crypto.TotpEngine
import com.fsauth.app.crypto.VaultKeyManager
import com.fsauth.app.domain.model.VaultItem
import com.fsauth.app.domain.model.VaultItemType
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V120FeaturesTest {

    @Test
    fun `otp field classification recognizes 2FA inputs while rejecting payment and captcha`() {
        assertTrue(AutofillStructureParser.isOtpHintMeta("one-time-code"))
        assertTrue(AutofillStructureParser.isOtpHintMeta("totp_code"))
        assertTrue(AutofillStructureParser.isOtpHintMeta("请输入两步验证码"))
        assertTrue(AutofillStructureParser.isOtpHintMeta("身份验证器动态码"))
        assertTrue(AutofillStructureParser.isOtpHintMeta("2fa verification_code"))

        assertFalse(AutofillStructureParser.isOtpHintMeta("credit_card_cvv"))
        assertFalse(AutofillStructureParser.isOtpHintMeta("支付密码"))
        assertFalse(AutofillStructureParser.isOtpHintMeta("银行卡安全码"))
        assertFalse(AutofillStructureParser.isOtpHintMeta("图形验证码"))
        assertFalse(AutofillStructureParser.isOtpHintMeta("captcha_input"))

        assertTrue(AutofillStructureParser.isSplitOtpContext(listOf("两步验证", "请输入 6 位动态码")))
        assertFalse(AutofillStructureParser.isSplitOtpContext(listOf("微信支付", "请输入支付密码")))
        assertFalse(AutofillStructureParser.isSplitOtpContext(listOf("请输入图形验证码")))
    }

    @Test
    fun `canonical target key normalizes subdomains for 60s same-target 2FA grace`() {
        assertEquals(
            AutofillBindingHelper.canonicalTargetKey(null, "login.github.com"),
            AutofillBindingHelper.canonicalTargetKey(null, "github.com")
        )
        assertEquals(
            "web:github.com",
            AutofillBindingHelper.canonicalTargetKey("com.android.chrome", "https://auth.github.com/2fa")
        )
        assertEquals(
            "app:com.example.demo",
            AutofillBindingHelper.canonicalTargetKey("com.example.demo", null)
        )
    }

    @Test
    fun `offline 2FA qr generator produces valid otpauth URI and scannable QR matrix`() {
        val item = VaultItem(
            id = "totp-1",
            type = VaultItemType.TOTP,
            brandKey = "github",
            title = "GitHub",
            pinyinIndex = "github",
            username = "alice@example.com",
            totpSecret = "JBSWY3DPEHPK3PXP"
        )
        val uri = OfflineQrGenerator.buildExportOtpAuthUri(item)
        assertTrue(uri.startsWith("otpauth://totp/"))
        val parsedBack = TotpEngine.parse(uri)
        assertEquals("JBSWY3DPEHPK3PXP", parsedBack.secretBase32)
        assertEquals("GitHub", parsedBack.issuer)
        assertEquals("alice@example.com", parsedBack.accountName)

        val matrix = OfflineQrGenerator.encodeQrMatrix(uri, 256)
        assertEquals(256, matrix.width)
        assertEquals(256, matrix.height)
    }

    @Test
    fun `vault key manager persists and clears quick-unlock wrapped DEK safely`() {
        val dir = File("build/tmp/test-quick-unlock-${System.nanoTime()}").apply { mkdirs() }
        try {
            val storage = FileKeyMetadataStorage(File(dir, "vault_key_meta.json"))
            val manager = VaultKeyManager(
                kdf = BouncyCastleArgon2Kdf(),
                storage = storage,
                defaultKdfParams = KdfParams(memoryKiB = 8192, iterations = 2, parallelism = 1)
            )
            val password = "MasterPassword!123".toCharArray()
            val dek = manager.initializeVault(password)
            assertFalse(manager.hasQuickUnlockWrappedDek())

            val fakeWrapped = AesGcmEncryptedData(
                iv = ByteArray(12) { 0x11 },
                ciphertextWithTag = ByteArray(48) { 0x22 }
            )
            manager.saveQuickUnlockWrappedDek(fakeWrapped)
            assertTrue(manager.hasQuickUnlockWrappedDek())

            val loaded = manager.readQuickUnlockWrappedDek()
            assertNotNull(loaded)
            assertArrayEquals(fakeWrapped.iv, loaded!!.iv)
            assertArrayEquals(fakeWrapped.ciphertextWithTag, loaded.ciphertextWithTag)

            manager.clearQuickUnlockWrappedDek()
            assertFalse(manager.hasQuickUnlockWrappedDek())
            assertNull(manager.readQuickUnlockWrappedDek())

            // Master password unlock remains completely intact
            val unlocked = manager.unlockWithMasterPassword(password)
            assertArrayEquals(dek, unlocked)
        } finally {
            dir.deleteRecursively()
        }
    }
}
