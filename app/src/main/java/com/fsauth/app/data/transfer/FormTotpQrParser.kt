package com.fsauth.app.data.transfer

import com.fsauth.app.crypto.MemoryWiper
import com.fsauth.app.crypto.TotpEngine

sealed interface FormTotpQrResult {
    data class Success(
        val totpSecretOrUri: String,
        val suggestedTitle: String = "",
        val suggestedUsername: String = ""
    ) : FormTotpQrResult

    data class BatchMigrationRejected(val count: Int) : FormTotpQrResult

    data class Invalid(val message: String) : FormTotpQrResult
}

/**
 * Pure-Kotlin parser for QR payloads scanned inside the create/edit credential form.
 * - Single `otpauth://totp/...` URI -> returns full URI + suggested title/username
 * - Single-item `otpauth-migration://` URI -> extracts the single TOTP item directly
 * - Multi-item `otpauth-migration://` URI -> returns [FormTotpQrResult.BatchMigrationRejected]
 * - Raw Base32 secret -> validates and returns secret
 */
object FormTotpQrParser {

    fun parse(rawPayload: String): FormTotpQrResult {
        val trimmed = rawPayload.trim()
        if (trimmed.isEmpty()) {
            return FormTotpQrResult.Invalid("未识别到二维码内容")
        }

        if (trimmed.startsWith("otpauth-migration://", ignoreCase = true)) {
            val items = runCatching { GoogleAuthMigrationParser.parseUri(trimmed) }.getOrNull()
                ?: return FormTotpQrResult.Invalid("无法解析该 Google 验证器迁移二维码")
            return when {
                items.isEmpty() -> FormTotpQrResult.Invalid("该迁移二维码中未包含有效的 TOTP 验证器")
                items.size == 1 -> {
                    val single = items.first()
                    FormTotpQrResult.Success(
                        totpSecretOrUri = single.totpSecret,
                        suggestedTitle = single.title,
                        suggestedUsername = single.username
                    )
                }
                else -> FormTotpQrResult.BatchMigrationRejected(items.size)
            }
        }

        if (trimmed.startsWith("otpauth://", ignoreCase = true)) {
            val config = runCatching {
                val parsed = TotpEngine.parse(trimmed)
                val decoded = TotpEngine.decodeBase32(parsed.secretBase32)
                MemoryWiper.wipe(decoded)
                parsed
            }.getOrNull() ?: return FormTotpQrResult.Invalid("无法识别该验证器二维码，仅支持标准 TOTP 链接")

            return FormTotpQrResult.Success(
                totpSecretOrUri = trimmed,
                suggestedTitle = config.issuer.ifBlank { config.accountName },
                suggestedUsername = config.accountName
            )
        }

        return if (TotpEngine.isValidSecretOrUri(trimmed)) {
            FormTotpQrResult.Success(totpSecretOrUri = trimmed)
        } else {
            FormTotpQrResult.Invalid("未识别到有效的 2FA 验证器二维码")
        }
    }
}
