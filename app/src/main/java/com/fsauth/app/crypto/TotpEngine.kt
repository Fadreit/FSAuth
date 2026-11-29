package com.fsauth.app.crypto

import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.math.pow

enum class TotpAlgorithm(val jcaName: String, val uriValue: String) {
    SHA1("HmacSHA1", "SHA1"),
    SHA256("HmacSHA256", "SHA256"),
    SHA512("HmacSHA512", "SHA512");

    companion object {
        fun fromUriValue(raw: String?): TotpAlgorithm = when (raw?.trim()?.uppercase()) {
            "SHA256", "HMACSHA256" -> SHA256
            "SHA512", "HMACSHA512" -> SHA512
            else -> SHA1
        }
    }
}

data class TotpConfig(
    val secretBase32: String,
    val issuer: String = "",
    val accountName: String = "",
    val algorithm: TotpAlgorithm = TotpAlgorithm.SHA1,
    val digits: Int = 6,
    val periodSeconds: Int = 30
)

data class ClipboardTotpResult(
    val rawDigits: String,
    val formattedCode: String,
    val usedNextCycle: Boolean
)

/**
 * Standard RFC 6238 TOTP & RFC 4226 HOTP engine with RFC 4648 Base32 decoding
 * and pure-Kotlin otpauth:// URI parser (100% JVM unit-testable).
 */
object TotpEngine {
    const val DEFAULT_PERIOD_SECONDS = 30
    const val DEFAULT_DIGITS = 6
    const val NEXT_CYCLE_THRESHOLD_SECONDS = 3

    private val BASE32_LOOKUP = IntArray(128) { -1 }.apply {
        for (c in 'A'..'Z') this[c.code] = c - 'A'
        for (c in 'a'..'z') this[c.code] = c - 'a'
        for (c in '2'..'7') this[c.code] = 26 + (c - '2')
    }

    fun decodeBase32(input: String): ByteArray {
        val cleaned = buildString(input.length) {
            for (ch in input) {
                if (ch == ' ' || ch == '-' || ch == '\t' || ch == '\r' || ch == '\n' || ch == '=') {
                    continue
                }
                append(ch)
            }
        }
        require(cleaned.isNotEmpty()) { "Base32 secret is empty" }

        val out = ByteArray((cleaned.length * 5) / 8)
        var buffer = 0
        var bitsLeft = 0
        var outIndex = 0

        for (ch in cleaned) {
            val code = ch.code
            val value = if (code < BASE32_LOOKUP.size) BASE32_LOOKUP[code] else -1
            require(value >= 0) { "Invalid Base32 character: '$ch'" }
            buffer = (buffer shl 5) or value
            bitsLeft += 5
            if (bitsLeft >= 8) {
                bitsLeft -= 8
                if (outIndex < out.size) {
                    out[outIndex++] = ((buffer shr bitsLeft) and 0xFF).toByte()
                }
            }
        }
        return if (outIndex == out.size) out else out.copyOf(outIndex)
    }

    fun encodeBase32(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
        val sb = StringBuilder((bytes.size * 8 + 4) / 5)
        var buffer = 0
        var bitsLeft = 0
        for (b in bytes) {
            buffer = (buffer shl 8) or (b.toInt() and 0xFF)
            bitsLeft += 8
            while (bitsLeft >= 5) {
                bitsLeft -= 5
                sb.append(alphabet[(buffer shr bitsLeft) and 0x1F])
            }
        }
        if (bitsLeft > 0) {
            sb.append(alphabet[(buffer shl (5 - bitsLeft)) and 0x1F])
        }
        return sb.toString()
    }

    /**
     * Parses either a raw Base32 secret or a full `otpauth://totp/...` URI.
     */
    fun parse(secretOrUri: String): TotpConfig {
        val trimmed = secretOrUri.trim()
        if (!trimmed.startsWith("otpauth://", ignoreCase = true)) {
            val normalizedSecret = normalizeSecret(trimmed)
            return TotpConfig(secretBase32 = normalizedSecret)
        }

        val withoutScheme = trimmed.substring("otpauth://".length)
        val slashIndex = withoutScheme.indexOf('/')
        val type = if (slashIndex >= 0) withoutScheme.substring(0, slashIndex).lowercase() else ""
        require(type == "totp") { "Only otpauth://totp URIs are supported (got '$type')" }

        val rest = if (slashIndex >= 0) withoutScheme.substring(slashIndex + 1) else ""
        val queryIndex = rest.indexOf('?')
        val rawLabel = if (queryIndex >= 0) rest.substring(0, queryIndex) else rest
        val rawQuery = if (queryIndex >= 0) rest.substring(queryIndex + 1) else ""

        val decodedLabel = urlDecode(rawLabel)
        val colonIndex = decodedLabel.indexOf(':')
        var labelIssuer = ""
        val accountName: String
        if (colonIndex >= 0) {
            labelIssuer = decodedLabel.substring(0, colonIndex).trim()
            accountName = decodedLabel.substring(colonIndex + 1).trim()
        } else {
            accountName = decodedLabel.trim()
        }

        val params = parseQueryParams(rawQuery)
        val secret = normalizeSecret(params["secret"].orEmpty())
        require(secret.isNotEmpty()) { "Missing 'secret' parameter in otpauth URI" }

        val issuer = params["issuer"]?.trim()?.takeIf { it.isNotEmpty() } ?: labelIssuer
        val algorithm = TotpAlgorithm.fromUriValue(params["algorithm"])
        val digits = params["digits"]?.toIntOrNull()?.coerceIn(6, 8) ?: DEFAULT_DIGITS
        val period = params["period"]?.toIntOrNull()?.coerceAtLeast(1) ?: DEFAULT_PERIOD_SECONDS

        return TotpConfig(
            secretBase32 = secret,
            issuer = issuer,
            accountName = accountName,
            algorithm = algorithm,
            digits = digits,
            periodSeconds = period
        )
    }

    fun toOtpAuthUri(config: TotpConfig): String {
        val label = when {
            config.issuer.isNotBlank() && config.accountName.isNotBlank() ->
                "${urlEncode(config.issuer)}:${urlEncode(config.accountName)}"
            config.issuer.isNotBlank() -> urlEncode(config.issuer)
            config.accountName.isNotBlank() -> urlEncode(config.accountName)
            else -> "FSAuth"
        }
        val params = buildList {
            add("secret=${config.secretBase32}")
            if (config.issuer.isNotBlank()) add("issuer=${urlEncode(config.issuer)}")
            if (config.algorithm != TotpAlgorithm.SHA1) add("algorithm=${config.algorithm.uriValue}")
            if (config.digits != DEFAULT_DIGITS) add("digits=${config.digits}")
            if (config.periodSeconds != DEFAULT_PERIOD_SECONDS) add("period=${config.periodSeconds}")
        }.joinToString("&")
        return "otpauth://totp/$label?$params"
    }

    fun remainingSeconds(
        timestampSec: Long = System.currentTimeMillis() / 1000L,
        periodSeconds: Int = DEFAULT_PERIOD_SECONDS
    ): Int {
        val period = periodSeconds.coerceAtLeast(1)
        val elapsed = Math.floorMod(timestampSec, period.toLong()).toInt()
        return (period - elapsed).coerceIn(1, period)
    }

    /**
     * Generates raw (unspaced) TOTP digits directly from secret bytes per RFC 6238.
     */
    fun generateRawCode(
        secretBytes: ByteArray,
        timestampSec: Long,
        periodSeconds: Int = DEFAULT_PERIOD_SECONDS,
        digits: Int = DEFAULT_DIGITS,
        algorithm: TotpAlgorithm = TotpAlgorithm.SHA1,
        cycleOffset: Long = 0L
    ): String {
        require(secretBytes.isNotEmpty()) { "TOTP secret bytes cannot be empty" }
        require(periodSeconds > 0) { "TOTP period must be > 0" }
        require(digits in 6..8) { "TOTP digits must be between 6 and 8" }

        val counter = Math.floorDiv(timestampSec, periodSeconds.toLong()) + cycleOffset
        val counterBytes = ByteBuffer.allocate(8).putLong(counter).array()

        val mac = Mac.getInstance(algorithm.jcaName)
        mac.init(SecretKeySpec(secretBytes, algorithm.jcaName))
        val hash = mac.doFinal(counterBytes)

        val offset = hash[hash.size - 1].toInt() and 0x0F
        val binary = ((hash[offset].toInt() and 0x7F) shl 24) or
            ((hash[offset + 1].toInt() and 0xFF) shl 16) or
            ((hash[offset + 2].toInt() and 0xFF) shl 8) or
            (hash[offset + 3].toInt() and 0xFF)

        val modulo = 10.0.pow(digits).toInt()
        val otp = binary % modulo
        return otp.toString().padStart(digits, '0')
    }

    fun generateRawCode(
        secretOrUri: String,
        timestampSec: Long = System.currentTimeMillis() / 1000L,
        cycleOffset: Long = 0L
    ): String {
        val config = parse(secretOrUri)
        val secretBytes = decodeBase32(config.secretBase32)
        return try {
            generateRawCode(
                secretBytes = secretBytes,
                timestampSec = timestampSec,
                periodSeconds = config.periodSeconds,
                digits = config.digits,
                algorithm = config.algorithm,
                cycleOffset = cycleOffset
            )
        } finally {
            MemoryWiper.wipe(secretBytes)
        }
    }

    /**
     * Generates a human-readable grouped TOTP code (e.g. "482 910" for 6-digit).
     * Returns "------" only if the stored secret is malformed, avoiding UI crashes.
     */
    fun generateCode(
        secretOrUri: String,
        timestampSec: Long = System.currentTimeMillis() / 1000L,
        cycleOffset: Long = 0L
    ): String {
        return runCatching {
            formatGrouped(generateRawCode(secretOrUri, timestampSec, cycleOffset))
        }.getOrElse { "--- ---" }
    }

    /**
     * Computes the best code for clipboard copy / autofill handoff:
     * when remaining validity <= 3s, automatically returns the next cycle's code.
     */
    fun generateCodeForClipboard(
        secretOrUri: String,
        timestampSec: Long = System.currentTimeMillis() / 1000L
    ): ClipboardTotpResult {
        val config = parse(secretOrUri)
        val rem = remainingSeconds(timestampSec, config.periodSeconds)
        val useNext = rem <= NEXT_CYCLE_THRESHOLD_SECONDS
        val raw = generateRawCode(secretOrUri, timestampSec, cycleOffset = if (useNext) 1L else 0L)
        return ClipboardTotpResult(
            rawDigits = raw,
            formattedCode = formatGrouped(raw),
            usedNextCycle = useNext
        )
    }

    fun isValidSecretOrUri(secretOrUri: String): Boolean = runCatching {
        val config = parse(secretOrUri)
        val decoded = decodeBase32(config.secretBase32)
        MemoryWiper.wipe(decoded)
        true
    }.getOrDefault(false)

    fun formatGrouped(rawDigits: String): String = when (rawDigits.length) {
        6 -> "${rawDigits.substring(0, 3)} ${rawDigits.substring(3, 6)}"
        8 -> "${rawDigits.substring(0, 4)} ${rawDigits.substring(4, 8)}"
        else -> rawDigits
    }

    private fun normalizeSecret(raw: String): String =
        raw.filterNot { it.isWhitespace() || it == '-' }.uppercase()

    private fun parseQueryParams(query: String): Map<String, String> {
        if (query.isBlank()) return emptyMap()
        val map = LinkedHashMap<String, String>()
        for (pair in query.split('&')) {
            if (pair.isBlank()) continue
            val eqIdx = pair.indexOf('=')
            if (eqIdx > 0) {
                val k = urlDecode(pair.substring(0, eqIdx)).lowercase()
                val v = urlDecode(pair.substring(eqIdx + 1))
                map[k] = v
            }
        }
        return map
    }

    private fun urlDecode(value: String): String =
        URLDecoder.decode(value.replace("+", "%2B"), StandardCharsets.UTF_8.name())

    private fun urlEncode(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20")
}
