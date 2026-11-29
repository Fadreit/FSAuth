package com.fsauth.app.crypto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets

/**
 * Golden Unit Test Suite #2 (per fsauth.md 5.5 & backend-handoff.md 8.2):
 * Official RFC 6238 Appendix B test vectors for HMAC-SHA1, HMAC-SHA256, and HMAC-SHA512,
 * plus Base32 tolerance, otpauth:// URI parsing, and <=3s clipboard next-cycle rollover.
 */
class TotpEngineGoldenTest {

    // RFC 6238 Appendix B official ASCII secrets
    private val sha1Secret = "12345678901234567890".toByteArray(StandardCharsets.US_ASCII)
    private val sha256Secret = "12345678901234567890123456789012".toByteArray(StandardCharsets.US_ASCII)
    private val sha512Secret =
        "1234567890123456789012345678901234567890123456789012345678901234".toByteArray(StandardCharsets.US_ASCII)

    @Test
    fun rfc6238_officialSha1Vectors_zeroDeviation() {
        val vectors = listOf(
            59L to "94287082",
            1111111109L to "07081804",
            1111111111L to "14050471",
            1234567890L to "89005924",
            2000000000L to "69279037",
            20000000000L to "65353130"
        )
        for ((timestamp, expected8) in vectors) {
            val actual8 = TotpEngine.generateRawCode(
                secretBytes = sha1Secret,
                timestampSec = timestamp,
                periodSeconds = 30,
                digits = 8,
                algorithm = TotpAlgorithm.SHA1
            )
            assertEquals("SHA1 8-digit mismatch at T=$timestamp", expected8, actual8)

            // Verify 6-digit truncation matches last 6 digits of official 8-digit vector
            val actual6 = TotpEngine.generateRawCode(
                secretBytes = sha1Secret,
                timestampSec = timestamp,
                periodSeconds = 30,
                digits = 6,
                algorithm = TotpAlgorithm.SHA1
            )
            assertEquals("SHA1 6-digit mismatch at T=$timestamp", expected8.takeLast(6), actual6)
        }
    }

    @Test
    fun rfc6238_officialSha256Vectors_zeroDeviation() {
        val vectors = listOf(
            59L to "46119246",
            1111111109L to "68084774",
            1111111111L to "67062674",
            1234567890L to "91819424",
            2000000000L to "90698825",
            20000000000L to "77737706"
        )
        for ((timestamp, expected8) in vectors) {
            val actual8 = TotpEngine.generateRawCode(
                secretBytes = sha256Secret,
                timestampSec = timestamp,
                periodSeconds = 30,
                digits = 8,
                algorithm = TotpAlgorithm.SHA256
            )
            assertEquals("SHA256 8-digit mismatch at T=$timestamp", expected8, actual8)
        }
    }

    @Test
    fun rfc6238_officialSha512Vectors_zeroDeviation() {
        val vectors = listOf(
            59L to "90693936",
            1111111109L to "25091201",
            1111111111L to "99943326",
            1234567890L to "93441116",
            2000000000L to "38618901",
            20000000000L to "47863826"
        )
        for ((timestamp, expected8) in vectors) {
            val actual8 = TotpEngine.generateRawCode(
                secretBytes = sha512Secret,
                timestampSec = timestamp,
                periodSeconds = 30,
                digits = 8,
                algorithm = TotpAlgorithm.SHA512
            )
            assertEquals("SHA512 8-digit mismatch at T=$timestamp", expected8, actual8)
        }
    }

    @Test
    fun base32_handlesSpacesHyphensLowercaseAndMissingPadding() {
        // "12345678901234567890" in Base32 is GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ
        val clean = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ"
        val messy = "gezd gnbv-gy3t qojq gezd gnbv gy3t qojq===="
        assertEquals("287 082", TotpEngine.generateCode(clean, timestampSec = 59L))
        assertEquals("287 082", TotpEngine.generateCode(messy, timestampSec = 59L))
        assertTrue(TotpEngine.isValidSecretOrUri(messy))
        assertFalse(TotpEngine.isValidSecretOrUri("INVALID!@#0189"))
    }

    @Test
    fun otpauthUri_parsesAllParametersAndRoundTrips() {
        val uri = "otpauth://totp/GitHub:dev%40fsauth.org?secret=GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ&issuer=GitHub&algorithm=SHA1&digits=6&period=30"
        val parsed = TotpEngine.parse(uri)
        assertEquals("GitHub", parsed.issuer)
        assertEquals("dev@fsauth.org", parsed.accountName)
        assertEquals(TotpAlgorithm.SHA1, parsed.algorithm)
        assertEquals(6, parsed.digits)
        assertEquals(30, parsed.periodSeconds)
        assertEquals("287 082", TotpEngine.generateCode(uri, timestampSec = 59L))

        val rebuilt = TotpEngine.toOtpAuthUri(parsed)
        assertEquals("287 082", TotpEngine.generateCode(rebuilt, timestampSec = 59L))
    }

    @Test
    fun clipboardTotp_rollsOverToNextCycleWhenRemainingAtMost3Seconds() {
        val secret = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ"
        // T=55 => remaining = 5s (> 3s) => current cycle
        val normal = TotpEngine.generateCodeForClipboard(secret, timestampSec = 55L)
        assertFalse(normal.usedNextCycle)
        assertEquals("287082", normal.rawDigits)
        assertEquals("287 082", normal.formattedCode)

        // T=57 => remaining = 3s (<= 3s) => next cycle (same as T=60)
        val rolling = TotpEngine.generateCodeForClipboard(secret, timestampSec = 57L)
        val nextCycleRaw = TotpEngine.generateRawCode(secret, timestampSec = 60L)
        assertTrue(rolling.usedNextCycle)
        assertEquals(nextCycleRaw, rolling.rawDigits)
    }
}
