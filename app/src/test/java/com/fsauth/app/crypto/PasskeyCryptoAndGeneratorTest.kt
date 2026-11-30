package com.fsauth.app.crypto

import com.fsauth.app.data.repository.PasskeyBackupRecord
import com.fsauth.app.data.transfer.FsAuthBackupCodec
import com.fsauth.app.domain.util.FixedSegmentPosition
import com.fsauth.app.domain.util.PasswordGenConfig
import com.fsauth.app.domain.util.PasswordGenMode
import com.fsauth.app.domain.util.PasswordGenerator
import com.fsauth.app.domain.util.PasswordStrengthLevel
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.X509EncodedKeySpec

class PasskeyCryptoAndGeneratorTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `webauthn registration and assertion sign and verify with ES256 public key`() {
        val createJson = """
            {
              "rp": { "id": "github.com", "name": "GitHub" },
              "user": { "id": "dXNlci0xMjM", "name": "alice@example.com", "displayName": "Alice" },
              "challenge": "Y2hhbGxlbmdlLXRva2VuLTE",
              "pubKeyCredParams": [
                { "type": "public-key", "alg": -7 }
              ]
            }
        """.trimIndent()

        val createOptions = PasskeyCryptoEngine.parseCreateOptions(createJson)
        assertEquals("github.com", createOptions.rpId)
        assertEquals("alice@example.com", createOptions.userName)

        val regOutput = PasskeyCryptoEngine.createRegistrationResponse(
            options = createOptions,
            origin = "https://github.com"
        )
        val regRoot = json.parseToJsonElement(regOutput.registrationResponseJson).jsonObject
        assertEquals("public-key", regRoot["type"]?.jsonPrimitive?.content)
        assertEquals(regOutput.material.credentialIdBase64Url, regRoot["id"]?.jsonPrimitive?.content)
        val regResp = regRoot["response"]!!.jsonObject
        assertTrue(regResp["attestationObject"]!!.jsonPrimitive.content.isNotBlank())
        assertTrue(regResp["clientDataJSON"]!!.jsonPrimitive.content.isNotBlank())

        // Now perform WebAuthn authentication assertion and cryptographically verify ECDSA signature
        val assertionJson = PasskeyCryptoEngine.createAssertionResponse(
            credentialIdBase64Url = regOutput.material.credentialIdBase64Url,
            rpId = "github.com",
            userIdBytes = createOptions.userId,
            privateKeyPkcs8 = regOutput.material.privateKeyPkcs8,
            nextSignCount = 1L,
            challenge = "bG9naW4tY2hhbGxlbmdl",
            origin = "https://github.com"
        )

        val assertRoot = json.parseToJsonElement(assertionJson).jsonObject
        val assertResp = assertRoot["response"]!!.jsonObject
        val clientDataBytes = PasskeyCryptoEngine.decodeBase64Url(assertResp["clientDataJSON"]!!.jsonPrimitive.content)
        val authDataBytes = PasskeyCryptoEngine.decodeBase64Url(assertResp["authenticatorData"]!!.jsonPrimitive.content)
        val sigBytes = PasskeyCryptoEngine.decodeBase64Url(assertResp["signature"]!!.jsonPrimitive.content)

        val clientDataHash = MessageDigest.getInstance("SHA-256").digest(clientDataBytes)
        val signedPayload = authDataBytes + clientDataHash

        val pubKey = KeyFactory.getInstance("EC")
            .generatePublic(X509EncodedKeySpec(regOutput.material.publicKeySpki))
        val verified = Signature.getInstance("SHA256withECDSA").run {
            initVerify(pubKey)
            update(signedPayload)
            verify(sigBytes)
        }
        assertTrue("ES256 WebAuthn assertion signature must verify cleanly", verified)
    }

    @Test
    fun `fsauth encrypted backup preserves passkeys losslessly`() {
        val codec = FsAuthBackupCodec(
            kdf = BouncyCastleArgon2Kdf(),
            defaultKdfParams = KdfParams(memoryKiB = 8192, iterations = 2, parallelism = 1)
        )
        val passkeyRecord = PasskeyBackupRecord(
            credentialId = "cred-id-abc123",
            rpId = "github.com",
            rpName = "GitHub",
            userIdBase64Url = "dXNlcg",
            userName = "dev@fsauth.org",
            privateKeyPkcs8Base64 = "cGtjczgtZHVtbXk",
            signCount = 5L,
            createdAtMillis = 1_735_000_000_000L
        )
        val encoded = codec.encodeEncrypted(
            items = emptyList(),
            password = "BackupPassword!2026".toCharArray(),
            passkeys = listOf(passkeyRecord)
        )
        val decoded = codec.decodeEncryptedBundle(encoded, "BackupPassword!2026".toCharArray())
        assertEquals(1, decoded.passkeys.size)
        assertEquals(passkeyRecord, decoded.passkeys.first())
    }

    @Test
    fun `password generator preserves fixed segment in all positions and modes`() {
        val randomPrefix = PasswordGenerator.generate(
            PasswordGenConfig(
                mode = PasswordGenMode.RANDOM,
                length = 12,
                fixedSegment = "fs",
                fixedPosition = FixedSegmentPosition.PREFIX
            )
        )
        assertEquals(12, randomPrefix.length)
        assertTrue(randomPrefix.startsWith("fs"))

        val randomSuffix = PasswordGenerator.generate(
            PasswordGenConfig(
                mode = PasswordGenMode.RANDOM,
                length = 12,
                fixedSegment = "fs",
                fixedPosition = FixedSegmentPosition.SUFFIX
            )
        )
        assertEquals(12, randomSuffix.length)
        assertTrue(randomSuffix.endsWith("fs"))

        val randomMiddle = PasswordGenerator.generate(
            PasswordGenConfig(
                mode = PasswordGenMode.RANDOM,
                length = 10,
                fixedSegment = "fs",
                fixedPosition = FixedSegmentPosition.MIDDLE
            )
        )
        assertEquals(10, randomMiddle.length)
        assertEquals("fs", randomMiddle.substring(4, 6))

        val randomEmbedded = PasswordGenerator.generate(
            PasswordGenConfig(
                mode = PasswordGenMode.RANDOM,
                length = 14,
                fixedSegment = "fs",
                fixedPosition = FixedSegmentPosition.RANDOM
            )
        )
        assertEquals(14, randomEmbedded.length)
        assertTrue(randomEmbedded.contains("fs"))

        val passphraseWithFixed = PasswordGenerator.generate(
            PasswordGenConfig(
                mode = PasswordGenMode.PASSPHRASE,
                wordCount = 3,
                separator = "-",
                fixedSegment = "fs",
                fixedPosition = FixedSegmentPosition.MIDDLE
            )
        )
        assertTrue(passphraseWithFixed.contains("-fs-"))
    }

    @Test
    fun `password strength evaluator scores weak fair strong and very strong accurately`() {
        assertEquals(PasswordStrengthLevel.EMPTY, PasswordGenerator.evaluateStrength("").level)
        assertEquals(PasswordStrengthLevel.WEAK, PasswordGenerator.evaluateStrength("123456").level)
        assertEquals(PasswordStrengthLevel.WEAK, PasswordGenerator.evaluateStrength("aaaaaa").level)

        val fair = PasswordGenerator.evaluateStrength("hello2026")
        assertTrue(fair.level == PasswordStrengthLevel.FAIR || fair.level == PasswordStrengthLevel.WEAK)

        val strong = PasswordGenerator.evaluateStrength("K9m!pQ2x#vL7")
        assertTrue(strong.level == PasswordStrengthLevel.STRONG || strong.level == PasswordStrengthLevel.VERY_STRONG)

        val veryStrong = PasswordGenerator.evaluateStrength("K9m!pQ2x#vL7@wR4nZ8$")
        assertEquals(PasswordStrengthLevel.VERY_STRONG, veryStrong.level)
        assertTrue(veryStrong.entropyBits >= 82)
    }

    @Test
    fun `file key metadata storage self-heals from backup when primary is truncated`() {
        val dir = File("build/tmp/test-meta-recovery-${System.nanoTime()}").apply { mkdirs() }
        try {
            val primary = File(dir, "vault_key_meta.json")
            val storage = FileKeyMetadataStorage(primary)
            val original = MasterKeyMetadata(
                saltBase64 = "c2FsdDEyMzQ1Njc4OTA=",
                wrappedDekIvBase64 = "aXYxMjM0NTY3ODkw",
                wrappedDekCiphertextBase64 = "Y2lwaGVydGV4dDEyMzQ1Njc4OTA="
            )
            storage.write(original)
            assertTrue(storage.exists())
            assertEquals(original, storage.read())

            // Simulate a corrupted / truncated primary file after an interrupted update
            primary.writeText("{corrupted")
            val recovered = storage.read()
            assertEquals(original, recovered)
            // Primary should now be self-healed on disk
            assertEquals(original, FileKeyMetadataStorage(primary).read())
        } finally {
            dir.deleteRecursively()
        }
    }
}
