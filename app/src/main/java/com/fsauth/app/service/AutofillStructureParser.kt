package com.fsauth.app.service

import android.app.assist.AssistStructure
import android.text.InputType
import android.view.View
import android.view.autofill.AutofillId

data class ParsedAutofillStructure(
    val packageName: String?,
    val webDomain: String?,
    val usernameIds: List<AutofillId>,
    val passwordIds: List<AutofillId>,
    val otpIds: List<AutofillId> = emptyList(),
    val extractedUsername: String,
    val extractedPassword: String,
    val isPaymentOrPinScreen: Boolean = false
) {
    val hasFillableFields: Boolean
        get() = !isPaymentOrPinScreen && (usernameIds.isNotEmpty() || passwordIds.isNotEmpty() || otpIds.isNotEmpty())

    val isOtpOnlyScreen: Boolean
        get() = !isPaymentOrPinScreen && otpIds.isNotEmpty() && usernameIds.isEmpty() && passwordIds.isEmpty()

    val allTargetIds: List<AutofillId>
        get() = (usernameIds + passwordIds + otpIds).distinct()
}

/**
 * Traverses Android [AssistStructure] nodes to locate username/email, password, and 2FA OTP fields
 * (including 6-box split OTP inputs) plus the target app packageName or browser webDomain, while
 * strictly filtering out payment/PIN screens via [AutofillPaymentGuard].
 */
object AutofillStructureParser {

    private val USERNAME_KEYWORDS = listOf(
        "user", "email", "mail", "login", "account", "phone", "mobile", "账号", "手机", "邮箱"
    )
    // Intentionally excludes bare "pin" to avoid matching 6-digit payment/bank/lockscreen PIN inputs.
    private val PASSWORD_KEYWORDS = listOf("pass", "pwd", "secret", "密码", "口令")

    // Explicit 2FA / TOTP / one-time-code keywords (excluding payment PIN / CVV / image captcha)
    private val OTP_EXACT_KEYWORDS = listOf(
        "one-time-code", "onetimecode", "totp", "2fa", "mfa", "two-factor", "two_factor",
        "twofactor", "authenticator", "auth_code", "authcode", "otp_code", "otpcode", "otp",
        "verification_code", "verify_code", "vercode", "passcode_2fa",
        "动态码", "动态口令", "两步验证", "双重验证", "身份验证器", "验证器", "二次验证",
        "一次性密码", "一次性验证码", "验证码"
    )

    private val OTP_EXCLUDED_KEYWORDS = listOf(
        "cvv", "cvc", "creditcard", "debitcard", "card", "securitycode", "security_code",
        "captcha", "imgcode", "piccode", "图形验证码", "图片验证码", "滑动验证",
        "支付", "付款", "交易", "提现", "取款", "银行卡", "pay_pwd", "paypwd", "tradepwd", "fundpwd"
    )

    private const val MAX_CONTEXT_TEXTS = 80
    private const val MAX_CONTEXT_TEXT_LEN = 80

    fun isOtpHintMeta(meta: String): Boolean {
        val lower = meta.trim().lowercase()
        if (lower.isEmpty()) return false
        if (OTP_EXCLUDED_KEYWORDS.any { it in lower }) return false
        return OTP_EXACT_KEYWORDS.any { it in lower }
    }

    fun isSplitOtpContext(screenTexts: List<String>): Boolean {
        if (screenTexts.isEmpty()) return false
        if (screenTexts.any { txt ->
                val lower = txt.lowercase()
                OTP_EXCLUDED_KEYWORDS.any { it in lower }
            }
        ) {
            return false
        }
        return screenTexts.any { txt ->
            val lower = txt.lowercase()
            OTP_EXACT_KEYWORDS.any { it in lower }
        }
    }

    fun parse(structure: AssistStructure, selfPackageName: String): ParsedAutofillStructure {
        val usernameIds = ArrayList<AutofillId>()
        val passwordIds = ArrayList<AutofillId>()
        val otpIds = ArrayList<AutofillId>()
        val splitSingleCharIds = ArrayList<AutofillId>()
        val screenTexts = ArrayList<String>(32)
        val passwordFieldHints = ArrayList<String>(8)
        val passwordAutofillHints = ArrayList<String>(8)
        var numericPasswordCount = 0
        var shortPinPasswordCount = 0
        var webDomain: String? = null
        var packageName: String? = structure.activityComponent?.packageName
        val activityClassName: String? = structure.activityComponent?.className
        var extractedUsername = ""
        var extractedPassword = ""

        for (w in 0 until structure.windowNodeCount) {
            val windowNode = structure.getWindowNodeAt(w)
            windowNode.title?.toString()?.trim()?.takeIf { it.isNotEmpty() && it.length <= MAX_CONTEXT_TEXT_LEN }?.let {
                if (screenTexts.size < MAX_CONTEXT_TEXTS) screenTexts.add(it)
            }
            val root = windowNode.rootViewNode ?: continue
            traverse(root) { node ->
                if (webDomain == null && !node.webDomain.isNullOrBlank()) {
                    webDomain = node.webDomain
                }
                if (packageName.isNullOrBlank() && !node.idPackage.isNullOrBlank()) {
                    packageName = node.idPackage
                }

                // Collect visible non-password labels/titles/hints for payment/PIN & 2FA context
                if (screenTexts.size < MAX_CONTEXT_TEXTS) {
                    collectScreenContext(node, screenTexts)
                }

                val autofillId = node.autofillId ?: return@traverse
                val fieldKind = classifyNode(node)
                val currentText = node.autofillValue?.takeIf { it.isText }?.textValue?.toString()
                    ?: node.text?.toString()
                    ?: ""

                when (fieldKind) {
                    FieldKind.PASSWORD -> {
                        passwordIds.add(autofillId)
                        if (extractedPassword.isEmpty() && currentText.isNotEmpty()) {
                            extractedPassword = currentText
                        }
                        node.autofillHints?.forEach { passwordAutofillHints.add(it) }
                        buildNodeMeta(node).takeIf { it.isNotEmpty() }?.let { passwordFieldHints.add(it) }
                        if (isNumericPasswordNode(node)) numericPasswordCount++
                        if (isShortPinLengthNode(node)) shortPinPasswordCount++
                    }
                    FieldKind.USERNAME -> {
                        usernameIds.add(autofillId)
                        if (extractedUsername.isEmpty() && currentText.isNotEmpty()) {
                            extractedUsername = currentText.trim()
                        }
                    }
                    FieldKind.OTP -> {
                        otpIds.add(autofillId)
                    }
                    FieldKind.NONE -> {
                        if (isSingleCharOtpBoxCandidate(node)) {
                            splitSingleCharIds.add(autofillId)
                        }
                    }
                }
            }
        }

        // Ignore filling our own app
        if (packageName == selfPackageName) {
            return ParsedAutofillStructure(
                packageName = packageName,
                webDomain = null,
                usernameIds = emptyList(),
                passwordIds = emptyList(),
                otpIds = emptyList(),
                extractedUsername = "",
                extractedPassword = "",
                isPaymentOrPinScreen = false
            )
        }

        val distinctUserIds = usernameIds.distinct()
        val distinctPassIds = passwordIds.distinct()
        val distinctSplitIds = splitSingleCharIds.distinct()
        val resolvedOtpIds = when {
            otpIds.isNotEmpty() -> otpIds.distinct()
            distinctSplitIds.size in 6..8 && isSplitOtpContext(screenTexts) -> distinctSplitIds
            else -> emptyList()
        }

        val paymentOrPin = if (distinctPassIds.isNotEmpty() || distinctUserIds.isNotEmpty() || resolvedOtpIds.isNotEmpty()) {
            AutofillPaymentGuard.shouldIgnoreScreen(
                AutofillScreenContext(
                    packageName = packageName,
                    activityClassName = activityClassName,
                    webDomain = webDomain,
                    screenTexts = screenTexts,
                    passwordFieldHints = passwordFieldHints,
                    passwordAutofillHints = passwordAutofillHints,
                    hasUsernameField = distinctUserIds.isNotEmpty(),
                    allPasswordFieldsNumericOnly = distinctPassIds.isNotEmpty() && numericPasswordCount == passwordIds.size,
                    allPasswordFieldsShortPin = distinctPassIds.isNotEmpty() && shortPinPasswordCount == passwordIds.size
                )
            )
        } else {
            false
        }

        if (paymentOrPin) {
            return ParsedAutofillStructure(
                packageName = packageName,
                webDomain = webDomain,
                usernameIds = emptyList(),
                passwordIds = emptyList(),
                otpIds = emptyList(),
                extractedUsername = "",
                extractedPassword = "",
                isPaymentOrPinScreen = true
            )
        }

        return ParsedAutofillStructure(
            packageName = packageName,
            webDomain = webDomain,
            usernameIds = distinctUserIds,
            passwordIds = distinctPassIds,
            otpIds = resolvedOtpIds,
            extractedUsername = extractedUsername,
            extractedPassword = extractedPassword,
            isPaymentOrPinScreen = false
        )
    }

    private fun traverse(node: AssistStructure.ViewNode, visitor: (AssistStructure.ViewNode) -> Unit) {
        visitor(node)
        for (i in 0 until node.childCount) {
            traverse(node.getChildAt(i), visitor)
        }
    }

    private fun collectScreenContext(node: AssistStructure.ViewNode, out: MutableList<String>) {
        // Avoid capturing arbitrary user-entered text in editable inputs; read static labels, hints, descriptions, ids
        val isEditable = node.autofillType == View.AUTOFILL_TYPE_TEXT && node.inputType != InputType.TYPE_NULL
        if (!isEditable) {
            node.text?.toString()?.trim()?.takeIf { it.length in 2..MAX_CONTEXT_TEXT_LEN }?.let {
                if (out.size < MAX_CONTEXT_TEXTS) out.add(it)
            }
        }
        node.hint?.trim()?.takeIf { it.length in 2..MAX_CONTEXT_TEXT_LEN }?.let {
            if (out.size < MAX_CONTEXT_TEXTS) out.add(it)
        }
        node.contentDescription?.toString()?.trim()?.takeIf { it.length in 2..MAX_CONTEXT_TEXT_LEN }?.let {
            if (out.size < MAX_CONTEXT_TEXTS) out.add(it)
        }
        node.idEntry?.trim()?.takeIf { it.length in 3..MAX_CONTEXT_TEXT_LEN }?.let {
            if (out.size < MAX_CONTEXT_TEXTS) out.add(it)
        }
    }

    private fun buildNodeMeta(node: AssistStructure.ViewNode): String {
        val parts = ArrayList<String>(4)
        node.idEntry?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
        node.hint?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
        node.contentDescription?.toString()?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
        node.htmlInfo?.attributes?.forEach { attr ->
            val k = attr.first
            val v = attr.second
            if (k.equals("name", true) || k.equals("id", true) || k.equals("placeholder", true) || k.equals("autocomplete", true)) {
                if (v.isNotBlank()) parts.add(v)
            }
        }
        return parts.joinToString(" ")
    }

    private fun isNumericPasswordNode(node: AssistStructure.ViewNode): Boolean {
        val inputType = node.inputType
        val inputClass = inputType and InputType.TYPE_MASK_CLASS
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        if (inputClass == InputType.TYPE_CLASS_NUMBER && variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD) {
            return true
        }
        if (inputClass == InputType.TYPE_CLASS_NUMBER) {
            return true
        }
        val attrs = node.htmlInfo?.attributes.orEmpty().associate {
            it.first.lowercase() to it.second.lowercase()
        }
        return attrs["inputmode"] == "numeric" || attrs["inputmode"] == "decimal" || attrs["type"] == "number"
    }

    private fun isShortPinLengthNode(node: AssistStructure.ViewNode): Boolean {
        val maxLen = node.maxTextLength
        if (maxLen in 4..6) return true
        val htmlMax = node.htmlInfo?.attributes
            ?.firstOrNull { it.first.equals("maxlength", ignoreCase = true) }
            ?.second?.toIntOrNull()
        return htmlMax != null && htmlMax in 4..6
    }

    private fun isSingleCharOtpBoxCandidate(node: AssistStructure.ViewNode): Boolean {
        if (node.autofillType != View.AUTOFILL_TYPE_TEXT) return false
        val maxLen = node.maxTextLength
        val htmlMax = node.htmlInfo?.attributes
            ?.firstOrNull { it.first.equals("maxlength", ignoreCase = true) }
            ?.second?.toIntOrNull()
        val isSingleChar = maxLen == 1 || htmlMax == 1
        if (!isSingleChar) return false
        val inputClass = node.inputType and InputType.TYPE_MASK_CLASS
        val variation = node.inputType and InputType.TYPE_MASK_VARIATION
        // Never treat password-masked 1-digit PIN boxes (classic 6-box payment password UI) as OTP boxes
        if (inputClass == InputType.TYPE_CLASS_NUMBER && variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD) {
            return false
        }
        if (inputClass == InputType.TYPE_CLASS_TEXT && (
            variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
            )
        ) {
            return false
        }
        return true
    }

    private enum class FieldKind { USERNAME, PASSWORD, OTP, NONE }

    private fun classifyNode(node: AssistStructure.ViewNode): FieldKind {
        if (node.autofillType != View.AUTOFILL_TYPE_TEXT) return FieldKind.NONE

        // 1. Explicit Android autofillHints
        val hints = node.autofillHints.orEmpty().map { it.lowercase() }
        if (hints.any { it.contains("creditcard") || it.contains("debitcard") || it.contains("securitycode") }) {
            return FieldKind.NONE
        }
        if (hints.any { it.contains("onetimecode") || it.contains("one-time-code") || it.contains("otp") || it.contains("2fa") || it.contains("totp") }) {
            return FieldKind.OTP
        }
        if (hints.any { it.contains("password") }) return FieldKind.PASSWORD
        if (hints.any { it.contains("username") || it.contains("email") || it.contains("phone") }) {
            return FieldKind.USERNAME
        }

        // 2. HTML input metadata (browsers / WebViews)
        val htmlTag = node.htmlInfo?.tag?.lowercase()
        if (htmlTag == "input") {
            val attrs = node.htmlInfo?.attributes.orEmpty().associate {
                it.first.lowercase() to it.second.lowercase()
            }
            val autocomplete = attrs["autocomplete"].orEmpty()
            if (autocomplete.contains("cc-")) {
                return FieldKind.NONE
            }
            if (autocomplete.contains("one-time-code") || autocomplete == "otp") {
                return FieldKind.OTP
            }
            val htmlMeta = listOfNotNull(attrs["name"], attrs["id"], attrs["placeholder"], attrs["aria-label"])
                .joinToString(" ")
            if (isOtpHintMeta(htmlMeta)) {
                return FieldKind.OTP
            }
            when (attrs["type"]) {
                "password" -> return FieldKind.PASSWORD
                "email", "tel" -> return FieldKind.USERNAME
            }
            if (autocomplete.contains("password")) return FieldKind.PASSWORD
            if (autocomplete.contains("username") || autocomplete.contains("email")) return FieldKind.USERNAME
        }

        // 3. InputType flags
        val inputType = node.inputType
        val inputClass = inputType and InputType.TYPE_MASK_CLASS
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        val isPasswordInput = (inputClass == InputType.TYPE_CLASS_TEXT && (
            variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            )) ||
            (inputClass == InputType.TYPE_CLASS_NUMBER && variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD)
        if (isPasswordInput) return FieldKind.PASSWORD

        val isEmailInput = inputClass == InputType.TYPE_CLASS_TEXT && (
            variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS
            )
        if (isEmailInput) return FieldKind.USERNAME

        // 4. Heuristic fallback on idEntry / hint / contentDescription
        val idEntry = node.idEntry.orEmpty().lowercase()
        val hintText = node.hint.orEmpty().lowercase()
        val descText = node.contentDescription?.toString().orEmpty().lowercase()
        val combined = "$idEntry $hintText $descText".trim()
        if (combined.isNotBlank()) {
            if (isOtpHintMeta(combined)) return FieldKind.OTP
            if (PASSWORD_KEYWORDS.any { it in combined }) return FieldKind.PASSWORD
            if (USERNAME_KEYWORDS.any { it in combined }) return FieldKind.USERNAME
        }

        return FieldKind.NONE
    }
}
