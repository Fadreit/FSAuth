package com.fsauth.app.data.transfer

import com.fsauth.app.crypto.TotpAlgorithm
import com.fsauth.app.crypto.TotpConfig
import com.fsauth.app.crypto.TotpEngine
import com.fsauth.app.data.repository.DomainMatcher
import com.fsauth.app.data.repository.PinyinSearchIndexer
import com.fsauth.app.domain.model.VaultItem
import com.fsauth.app.domain.model.VaultItemType
import java.io.ByteArrayOutputStream
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.UUID

data class GoogleAuthOtpParam(
    val secretBytes: ByteArray,
    val name: String,
    val issuer: String,
    val algorithm: TotpAlgorithm = TotpAlgorithm.SHA1,
    val digits: Int = 6,
    val isTotp: Boolean = true
)

/**
 * Pure-Kotlin offline Protobuf wire-format decoder for Google Authenticator
 * `otpauth-migration://offline?data=...` QR payloads.
 *
 * Schema (Google Authenticator MigrationPayload):
 *   message MigrationPayload {
 *     repeated OtpParameters otp_parameters = 1;
 *   }
 *   message OtpParameters {
 *     bytes secret = 1;
 *     string name = 2;
 *     string issuer = 3;
 *     Algorithm algorithm = 4; // 1=SHA1, 2=SHA256, 3=SHA512
 *     DigitCount digits = 5;   // 1=SIX, 2=EIGHT
 *     OtpType type = 6;        // 1=HOTP, 2=TOTP
 *     int64 counter = 7;
 *   }
 */
object GoogleAuthMigrationParser {

    private const val WIRE_VARINT = 0
    private const val WIRE_64BIT = 1
    private const val WIRE_LENGTH_DELIMITED = 2
    private const val WIRE_32BIT = 5

    fun parseUri(migrationUri: String): List<VaultItem> {
        val trimmed = migrationUri.trim()
        require(trimmed.startsWith("otpauth-migration://", ignoreCase = true)) {
            "不是有效的 Google Authenticator 迁移链接"
        }
        val query = trimmed.substringAfter('?', "")
        require(query.isNotEmpty()) { "迁移链接缺少 data 参数" }

        val dataParam = query.split('&')
            .firstOrNull { it.startsWith("data=", ignoreCase = true) }
            ?.substringAfter('=')
            ?: throw IllegalArgumentException("迁移链接缺少 data 参数")

        // Preserve '+' characters if the URI was passed partially unencoded
        val urlDecoded = URLDecoder.decode(dataParam.replace("+", "%2B"), StandardCharsets.UTF_8.name())
            .replace(' ', '+')
            .replace('-', '+')
            .replace('_', '/')

        val padded = when (urlDecoded.length % 4) {
            2 -> "$urlDecoded=="
            3 -> "$urlDecoded="
            else -> urlDecoded
        }
        val payloadBytes = Base64.getDecoder().decode(padded)
        val otpParams = decodeMigrationPayload(payloadBytes)

        val now = System.currentTimeMillis()
        return otpParams
            .filter { it.isTotp && it.secretBytes.isNotEmpty() }
            .map { param ->
                val secretBase32 = TotpEngine.encodeBase32(param.secretBytes)
                val (parsedIssuer, parsedAccount) = splitNameAndIssuer(param.issuer, param.name)
                val title = parsedIssuer.ifBlank { parsedAccount.ifBlank { "Google 验证器" } }
                val config = TotpConfig(
                    secretBase32 = secretBase32,
                    issuer = parsedIssuer,
                    accountName = parsedAccount,
                    algorithm = param.algorithm,
                    digits = param.digits,
                    periodSeconds = TotpEngine.DEFAULT_PERIOD_SECONDS
                )
                val uri = TotpEngine.toOtpAuthUri(config)
                VaultItem(
                    id = UUID.randomUUID().toString(),
                    type = VaultItemType.TOTP,
                    brandKey = DomainMatcher.inferBrandKey(title = title, type = VaultItemType.TOTP),
                    title = title,
                    pinyinIndex = PinyinSearchIndexer.buildPinyinTokens(title),
                    username = parsedAccount,
                    totpSecret = uri,
                    tags = listOf("验证器"),
                    createdAtMillis = now,
                    updatedAtMillis = now
                )
            }
    }

    fun decodeMigrationPayload(bytes: ByteArray): List<GoogleAuthOtpParam> {
        val reader = ProtoReader(bytes)
        val result = ArrayList<GoogleAuthOtpParam>()
        while (!reader.isAtEnd()) {
            val tag = reader.readVarint().toInt()
            val fieldNumber = tag ushr 3
            val wireType = tag and 0x07
            if (fieldNumber == 1 && wireType == WIRE_LENGTH_DELIMITED) {
                val entryBytes = reader.readLengthDelimited()
                result.add(decodeOtpParameters(entryBytes))
            } else {
                reader.skipField(wireType)
            }
        }
        return result
    }

    /**
     * Encodes [params] into a valid `otpauth-migration://offline?data=...` URI.
     * Used for round-trip verification and golden unit tests.
     */
    fun encodeToMigrationUri(params: List<GoogleAuthOtpParam>): String {
        val outer = ByteArrayOutputStream()
        for (p in params) {
            val inner = ByteArrayOutputStream()
            writeLengthDelimited(inner, 1, p.secretBytes)
            if (p.name.isNotEmpty()) writeLengthDelimited(inner, 2, p.name.toByteArray(StandardCharsets.UTF_8))
            if (p.issuer.isNotEmpty()) writeLengthDelimited(inner, 3, p.issuer.toByteArray(StandardCharsets.UTF_8))
            val algEnum = when (p.algorithm) {
                TotpAlgorithm.SHA1 -> 1L
                TotpAlgorithm.SHA256 -> 2L
                TotpAlgorithm.SHA512 -> 3L
            }
            writeVarintField(inner, 4, algEnum)
            writeVarintField(inner, 5, if (p.digits == 8) 2L else 1L)
            writeVarintField(inner, 6, if (p.isTotp) 2L else 1L)
            writeLengthDelimited(outer, 1, inner.toByteArray())
        }
        val b64 = Base64.getEncoder().encodeToString(outer.toByteArray())
        val encoded = URLEncoder.encode(b64, StandardCharsets.UTF_8.name())
        return "otpauth-migration://offline?data=$encoded"
    }

    private fun decodeOtpParameters(bytes: ByteArray): GoogleAuthOtpParam {
        val reader = ProtoReader(bytes)
        var secret = ByteArray(0)
        var name = ""
        var issuer = ""
        var algorithm = TotpAlgorithm.SHA1
        var digits = 6
        var isTotp = true

        while (!reader.isAtEnd()) {
            val tag = reader.readVarint().toInt()
            val fieldNumber = tag ushr 3
            val wireType = tag and 0x07
            when (fieldNumber) {
                1 -> if (wireType == WIRE_LENGTH_DELIMITED) secret = reader.readLengthDelimited() else reader.skipField(wireType)
                2 -> if (wireType == WIRE_LENGTH_DELIMITED) name = String(reader.readLengthDelimited(), StandardCharsets.UTF_8) else reader.skipField(wireType)
                3 -> if (wireType == WIRE_LENGTH_DELIMITED) issuer = String(reader.readLengthDelimited(), StandardCharsets.UTF_8) else reader.skipField(wireType)
                4 -> if (wireType == WIRE_VARINT) {
                    algorithm = when (reader.readVarint().toInt()) {
                        2 -> TotpAlgorithm.SHA256
                        3 -> TotpAlgorithm.SHA512
                        else -> TotpAlgorithm.SHA1
                    }
                } else reader.skipField(wireType)
                5 -> if (wireType == WIRE_VARINT) {
                    digits = if (reader.readVarint().toInt() == 2) 8 else 6
                } else reader.skipField(wireType)
                6 -> if (wireType == WIRE_VARINT) {
                    // 1 = HOTP, 2 = TOTP, 0 = UNSPECIFIED (treat as TOTP)
                    isTotp = reader.readVarint().toInt() != 1
                } else reader.skipField(wireType)
                else -> reader.skipField(wireType)
            }
        }
        return GoogleAuthOtpParam(
            secretBytes = secret,
            name = name,
            issuer = issuer,
            algorithm = algorithm,
            digits = digits,
            isTotp = isTotp
        )
    }

    private fun splitNameAndIssuer(rawIssuer: String, rawName: String): Pair<String, String> {
        val colonIdx = rawName.indexOf(':')
        return if (colonIdx >= 0) {
            val prefixIssuer = rawName.substring(0, colonIdx).trim()
            val account = rawName.substring(colonIdx + 1).trim()
            rawIssuer.trim().ifEmpty { prefixIssuer } to account
        } else {
            rawIssuer.trim() to rawName.trim()
        }
    }

    private fun writeVarint(out: ByteArrayOutputStream, rawValue: Long) {
        var v = rawValue
        while ((v and 0x7FL.inv()) != 0L) {
            out.write(((v and 0x7FL) or 0x80L).toInt())
            v = v ushr 7
        }
        out.write((v and 0x7FL).toInt())
    }

    private fun writeVarintField(out: ByteArrayOutputStream, fieldNumber: Int, value: Long) {
        writeVarint(out, ((fieldNumber shl 3) or WIRE_VARINT).toLong())
        writeVarint(out, value)
    }

    private fun writeLengthDelimited(out: ByteArrayOutputStream, fieldNumber: Int, payload: ByteArray) {
        writeVarint(out, ((fieldNumber shl 3) or WIRE_LENGTH_DELIMITED).toLong())
        writeVarint(out, payload.size.toLong())
        out.write(payload)
    }

    private class ProtoReader(private val data: ByteArray) {
        private var pos = 0

        fun isAtEnd(): Boolean = pos >= data.size

        fun readVarint(): Long {
            var shift = 0
            var result = 0L
            while (shift < 64 && pos < data.size) {
                val b = data[pos++].toInt() and 0xFF
                result = result or ((b and 0x7F).toLong() shl shift)
                if ((b and 0x80) == 0) return result
                shift += 7
            }
            throw IllegalArgumentException("Malformed Protobuf varint")
        }

        fun readLengthDelimited(): ByteArray {
            val length = readVarint().toInt()
            require(length >= 0 && pos + length <= data.size) { "Malformed Protobuf length-delimited field" }
            val slice = data.copyOfRange(pos, pos + length)
            pos += length
            return slice
        }

        fun skipField(wireType: Int) {
            when (wireType) {
                WIRE_VARINT -> readVarint()
                WIRE_64BIT -> pos = (pos + 8).coerceAtMost(data.size)
                WIRE_LENGTH_DELIMITED -> {
                    val len = readVarint().toInt().coerceAtLeast(0)
                    pos = (pos + len).coerceAtMost(data.size)
                }
                WIRE_32BIT -> pos = (pos + 4).coerceAtMost(data.size)
                else -> throw IllegalArgumentException("Unsupported Protobuf wire type: $wireType")
            }
        }
    }
}
