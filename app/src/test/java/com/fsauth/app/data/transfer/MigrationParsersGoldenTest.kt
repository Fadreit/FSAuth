package com.fsauth.app.data.transfer

import com.fsauth.app.crypto.TotpAlgorithm
import com.fsauth.app.crypto.TotpEngine
import com.fsauth.app.data.repository.DomainMatcher
import com.fsauth.app.data.repository.PinyinSearchIndexer
import com.fsauth.app.domain.model.VaultItem
import com.fsauth.app.domain.model.VaultItemType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Golden Unit Test Suite #3 (per fsauth.md 5.5 & backend-handoff.md 8.2):
 * Validates migration parsers for Chrome/Edge CSV, Bitwarden JSON/CSV,
 * 1Password CSV/.1pux, Google Authenticator `otpauth-migration://` Protobuf,
 * duplicate detection, eTLD+1 domain matching, and offline Chinese Pinyin search indexing.
 */
class MigrationParsersGoldenTest {

    @Test
    fun chromeCsv_parsesQuotedFieldsAndBom() {
        val csv = "\uFEFFname,url,username,password,note\n" +
            "GitHub,https://github.com/login,dev@example.com,\"Pass,with\"\"comma\",Primary dev account\n" +
            ",https://accounts.google.com,user@gmail.com,Secret123!,\n"

        val items = EcosystemImportParsers.parseChromeCsv(csv)
        assertEquals(2, items.size)

        assertEquals("GitHub", items[0].title)
        assertEquals("github", items[0].brandKey)
        assertEquals("dev@example.com", items[0].username)
        assertEquals("Pass,with\"comma", items[0].password)
        assertEquals("Primary dev account", items[0].noteContent)

        // Missing title falls back to registrable domain
        assertEquals("google.com", items[1].title)
        assertEquals("google", items[1].brandKey)
    }

    @Test
    fun bitwardenJson_parsesLoginsTotpAndroidAppAndSecureNotes() {
        val bwJson = """
            {
              "folders": [
                { "id": "f-dev", "name": "开发" }
              ],
              "items": [
                {
                  "type": 1,
                  "folderId": "f-dev",
                  "name": "GitHub Main",
                  "favorite": true,
                  "notes": "Main repo",
                  "login": {
                    "username": "octocat",
                    "password": "BwPassword#1",
                    "totp": "JBSWY3DPEHPK3PXP",
                    "uris": [
                      { "uri": "https://github.com/login" },
                      { "uri": "androidapp://com.github.android" }
                    ]
                  }
                },
                {
                  "type": 2,
                  "name": "Recovery Codes",
                  "notes": "1111-2222\n3333-4444",
                  "favorite": false
                }
              ]
            }
        """.trimIndent()

        val items = EcosystemImportParsers.parseBitwarden(bwJson)
        assertEquals(2, items.size)

        val login = items[0]
        assertEquals(VaultItemType.LOGIN, login.type)
        assertEquals("GitHub Main", login.title)
        assertEquals("octocat", login.username)
        assertEquals("BwPassword#1", login.password)
        assertEquals("JBSWY3DPEHPK3PXP", login.totpSecret)
        assertEquals("https://github.com/login", login.url)
        assertEquals("com.github.android", login.packageName)
        assertTrue(login.starred)
        assertEquals(listOf("开发"), login.tags)

        val note = items[1]
        assertEquals(VaultItemType.NOTE, note.type)
        assertEquals("Recovery Codes", note.title)
        assertEquals("1111-2222\n3333-4444", note.noteContent)
    }

    @Test
    fun bitwardenCsv_parsesLoginAndNoteRows() {
        val bwCsv = """
            folder,favorite,type,name,notes,fields,reprompt,login_uri,login_username,login_password,login_totp
            金融,1,login,支付宝,日常支付,,0,https://www.alipay.com,13800001111,AliPass!88,
            ,0,note,SSH 恢复码,key-abc-123,,0,,,,
        """.trimIndent()

        val items = EcosystemImportParsers.parseBitwarden(bwCsv)
        assertEquals(2, items.size)
        assertEquals(VaultItemType.LOGIN, items[0].type)
        assertTrue(items[0].starred)
        assertEquals(listOf("金融"), items[0].tags)
        assertEquals(VaultItemType.NOTE, items[1].type)
        assertEquals("key-abc-123", items[1].noteContent)
    }

    @Test
    fun onePasswordCsvAnd1PuxZip_parseLoginsTotpAndNotes() {
        val opCsv = """
            Title,Website,Username,Password,OTPAuth,Notes,Type,Tags
            Proton Mail,https://proton.me,vault@proton.me,Proton!99,otpauth://totp/Proton?secret=JBSWY3DPEHPK3PXP,Encrypted mail,Login,"开发,邮箱"
            Wi-Fi Backup,,,, ,SSID: HomeNet,Secure Note,日常
        """.trimIndent()

        val csvItems = EcosystemImportParsers.parseOnePassword(opCsv.toByteArray(StandardCharsets.UTF_8))
        assertEquals(2, csvItems.size)
        assertEquals("Proton Mail", csvItems[0].title)
        assertEquals("otpauth://totp/Proton?secret=JBSWY3DPEHPK3PXP", csvItems[0].totpSecret)
        assertEquals(listOf("开发", "邮箱"), csvItems[0].tags)
        assertEquals(VaultItemType.NOTE, csvItems[1].type)

        // Build valid .1pux ZIP archive in memory
        val exportData = """
            {
              "accounts": [
                {
                  "vaults": [
                    {
                      "items": [
                        {
                          "categoryUuid": "001",
                          "favIndex": 1,
                          "overview": {
                            "title": "AWS Prod",
                            "url": "https://console.aws.amazon.com",
                            "tags": ["云服务"]
                          },
                          "details": {
                            "loginFields": [
                              { "designation": "username", "value": "admin@fsauth.org" },
                              { "designation": "password", "value": "AwsRoot#2026" }
                            ],
                            "sections": [
                              {
                                "fields": [
                                  { "value": { "totp": "otpauth://totp/AWS?secret=GEZDGNBVGY3TQOJQ" } }
                                ]
                              }
                            ],
                            "notesPlain": "Production console"
                          }
                        },
                        {
                          "categoryUuid": "003",
                          "overview": { "title": "1P Note", "tags": ["备份"] },
                          "details": { "notesPlain": "Secret recovery text" }
                        }
                      ]
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val zipBytes = ByteArrayOutputStream().apply {
            ZipOutputStream(this).use { zos ->
                zos.putNextEntry(ZipEntry("export.data"))
                zos.write(exportData.toByteArray(StandardCharsets.UTF_8))
                zos.closeEntry()
            }
        }.toByteArray()

        val puxItems = EcosystemImportParsers.parseOnePassword(zipBytes)
        assertEquals(2, puxItems.size)
        assertEquals("AWS Prod", puxItems[0].title)
        assertEquals("admin@fsauth.org", puxItems[0].username)
        assertEquals("AwsRoot#2026", puxItems[0].password)
        assertEquals("otpauth://totp/AWS?secret=GEZDGNBVGY3TQOJQ", puxItems[0].totpSecret)
        assertTrue(puxItems[0].starred)
        assertEquals(VaultItemType.NOTE, puxItems[1].type)
        assertEquals("Secret recovery text", puxItems[1].noteContent)
    }

    @Test
    fun googleAuthenticatorMigration_decodesMultipleTotpAccountsAndFiltersHotp() {
        val secret1 = "12345678901234567890".toByteArray(StandardCharsets.US_ASCII)
        val secret2 = "12345678901234567890123456789012".toByteArray(StandardCharsets.US_ASCII)
        val uri = GoogleAuthMigrationParser.encodeToMigrationUri(
            listOf(
                GoogleAuthOtpParam(
                    secretBytes = secret1,
                    name = "GitHub:dev@fsauth.org",
                    issuer = "GitHub",
                    algorithm = TotpAlgorithm.SHA1,
                    digits = 6,
                    isTotp = true
                ),
                GoogleAuthOtpParam(
                    secretBytes = secret2,
                    name = "ops@aws.example",
                    issuer = "AWS",
                    algorithm = TotpAlgorithm.SHA256,
                    digits = 8,
                    isTotp = true
                ),
                GoogleAuthOtpParam(
                    secretBytes = secret1,
                    name = "Legacy HOTP",
                    issuer = "OldService",
                    isTotp = false
                )
            )
        )

        val parsed = GoogleAuthMigrationParser.parseUri(uri)
        assertEquals(2, parsed.size)

        assertEquals(VaultItemType.TOTP, parsed[0].type)
        assertEquals("GitHub", parsed[0].title)
        assertEquals("dev@fsauth.org", parsed[0].username)
        assertEquals("287 082", TotpEngine.generateCode(parsed[0].totpSecret, timestampSec = 59L))

        assertEquals("AWS", parsed[1].title)
        assertEquals("ops@aws.example", parsed[1].username)
        assertEquals("4611 9246", TotpEngine.generateCode(parsed[1].totpSecret, timestampSec = 59L))
    }

    @Test
    fun duplicateDetection_domainMatching_andChinesePinyinIndexing() {
        // Domain eTLD+1 matching
        assertTrue(DomainMatcher.domainsMatch("https://accounts.google.com/signin", "mail.google.com"))
        assertTrue(DomainMatcher.domainsMatch("https://login.taobao.com.cn", "www.taobao.com.cn"))
        assertFalse(DomainMatcher.domainsMatch("https://github.com", "https://gitlab.com"))

        // Offline Chinese Pinyin indexing (full pinyin + initials)
        val alipayTokens = PinyinSearchIndexer.buildPinyinTokens("支付宝")
        assertTrue("Expected full pinyin 'zhifubao' in '$alipayTokens'", alipayTokens.contains("zhifubao"))
        assertTrue("Expected initials 'zfb' in '$alipayTokens'", alipayTokens.contains("zfb"))

        val wechatTokens = PinyinSearchIndexer.buildPinyinTokens("微信")
        assertTrue("Expected 'weixin' in '$wechatTokens'", wechatTokens.contains("weixin"))
        assertTrue("Expected 'wx' in '$wechatTokens'", wechatTokens.contains("wx"))

        // Duplicate detection preview
        val existing = listOf(
            VaultItem(
                id = "e1",
                type = VaultItemType.LOGIN,
                brandKey = "github",
                title = "GitHub",
                pinyinIndex = "github",
                username = "dev@fsauth.org",
                url = "https://github.com/login"
            )
        )
        val incoming = listOf(
            VaultItem(
                id = "i1",
                type = VaultItemType.LOGIN,
                brandKey = "github",
                title = "GitHub Enterprise",
                pinyinIndex = "github",
                username = "dev@fsauth.org",
                url = "https://gist.github.com" // Same registrable domain + same username => duplicate!
            ),
            VaultItem(
                id = "i2",
                type = VaultItemType.NOTE,
                brandKey = "note",
                title = "New Note",
                pinyinIndex = "new note",
                username = "安全笔记"
            )
        )

        val preview = EcosystemImportParsers.buildImportPreview(ImportSourceFormat.BITWARDEN, incoming, existing)
        assertEquals(1, preview.loginCount)
        assertEquals(0, preview.totpCount)
        assertEquals(1, preview.noteCount)
        assertEquals(listOf("GitHub Enterprise"), preview.duplicateTitles)
    }

    @Test
    fun formTotpQrParser_handlesOtpAuthRawBase32SingleAndBatchMigration() {
        // 1. Standard otpauth://totp URI
        val uri = "otpauth://totp/GitHub:dev%40fsauth.org?secret=JBSWY3DPEHPK3PXP&issuer=GitHub"
        val res1 = FormTotpQrParser.parse(uri)
        assertTrue(res1 is FormTotpQrResult.Success)
        val ok1 = res1 as FormTotpQrResult.Success
        assertEquals(uri, ok1.totpSecretOrUri)
        assertEquals("GitHub", ok1.suggestedTitle)
        assertEquals("dev@fsauth.org", ok1.suggestedUsername)

        // 2. Raw Base32 secret
        val res2 = FormTotpQrParser.parse("JBSWY3DPEHPK3PXP")
        assertTrue(res2 is FormTotpQrResult.Success)
        assertEquals("JBSWY3DPEHPK3PXP", (res2 as FormTotpQrResult.Success).totpSecretOrUri)

        // 3. Single-entry Google Authenticator migration URI -> extracted directly
        val secret1 = "12345678901234567890".toByteArray(StandardCharsets.US_ASCII)
        val singleMigration = GoogleAuthMigrationParser.encodeToMigrationUri(
            listOf(GoogleAuthOtpParam(secretBytes = secret1, name = "ops@fsauth.org", issuer = "Cloudflare"))
        )
        val res3 = FormTotpQrParser.parse(singleMigration)
        assertTrue(res3 is FormTotpQrResult.Success)
        val ok3 = res3 as FormTotpQrResult.Success
        assertEquals("Cloudflare", ok3.suggestedTitle)
        assertEquals("ops@fsauth.org", ok3.suggestedUsername)
        assertTrue(TotpEngine.isValidSecretOrUri(ok3.totpSecretOrUri))

        // 4. Multi-entry Google Authenticator migration URI -> rejected with count
        val batchMigration = GoogleAuthMigrationParser.encodeToMigrationUri(
            listOf(
                GoogleAuthOtpParam(secretBytes = secret1, name = "a@fsauth.org", issuer = "GitHub"),
                GoogleAuthOtpParam(secretBytes = secret1, name = "b@fsauth.org", issuer = "AWS")
            )
        )
        val res4 = FormTotpQrParser.parse(batchMigration)
        assertTrue(res4 is FormTotpQrResult.BatchMigrationRejected)
        assertEquals(2, (res4 as FormTotpQrResult.BatchMigrationRejected).count)

        // 5. Invalid payload
        val res5 = FormTotpQrParser.parse("https://example.com/not-a-totp")
        assertTrue(res5 is FormTotpQrResult.Invalid)
    }
}
