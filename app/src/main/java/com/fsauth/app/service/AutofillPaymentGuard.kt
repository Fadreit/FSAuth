package com.fsauth.app.service

/**
 * Pure-Kotlin heuristic guard that prevents FSAuth Autofill (both fill suggestions and save prompts)
 * from ever triggering on payment passwords, financial transaction PINs, bank card PINs/CVV,
 * or standalone numeric lockscreen/app-lock PINs (e.g. WeChat Pay, Alipay Pay, UnionPay, banks).
 */
data class AutofillScreenContext(
    val packageName: String?,
    val activityClassName: String?,
    val webDomain: String?,
    val screenTexts: List<String>,
    val passwordFieldHints: List<String>,
    val passwordAutofillHints: List<String>,
    val hasUsernameField: Boolean,
    val allPasswordFieldsNumericOnly: Boolean,
    val allPasswordFieldsShortPin: Boolean
)

object AutofillPaymentGuard {

    private const val PKG_WECHAT = "com.tencent.mm"
    private const val PKG_ALIPAY = "com.eg.android.alipaygphone"

    // Activity class keywords inside WeChat / Alipay / payment SDKs that indicate payment or wallet PIN screens
    private val WECHAT_PAYMENT_ACTIVITY_TOKENS = listOf(
        "wallet", "pay", "remit", "lucky", "redpacket", "mall", "offline",
        "honey", "card", "f2f", "order", "tenpay", "pwd", "fingerprint", "collect"
    )

    private val ALIPAY_PAYMENT_ACTIVITY_TOKENS = listOf(
        "pay", "cashier", "msp", "wallet", "fund", "transfer", "withdraw",
        "bill", "bank", "card", "security", "verify", "pwd", "trade", "safepay"
    )

    // Generic activity class tokens strongly tied to payment / cashier / card PIN / lockscreen screens
    private val GENERIC_PAYMENT_ACTIVITY_TOKENS = listOf(
        "cashier", "safepay", "paypwd", "tradepwd", "fundpwd", "payment",
        "remittance", "checkout", "walletpay", "bankcard", "bindcard",
        "withdraw", "confirmcredential", "lockpattern", "choosegenericlock",
        "securitykeyboard", "pinverify"
    )

    // Known dedicated payment / card / financial packages where standalone PIN/payment prompts must never be recorded
    private val DEDICATED_PAYMENT_PACKAGES = setOf(
        "com.unionpay",
        "com.tencent.tenpay",
        "com.jd.jrapp",
        "com.google.android.apps.walletnfcrel",
        "com.samsung.android.spay",
        "com.huawei.wallet",
        "com.mipay.wallet",
        "com.finshell.wallet"
    )

    // Explicit Android autofillHints that must never be treated as login passwords
    private val EXCLUDED_AUTOFILL_HINTS = listOf(
        "creditcard", "debitcard", "securitycode", "otp", "smsotp", "2fa"
    )

    // Payment / transaction / bank card / lockscreen PIN keywords (Chinese & English)
    private val PAYMENT_TEXT_KEYWORDS = listOf(
        "支付密码", "交易密码", "付款密码", "资金密码", "提现密码", "取款密码",
        "银行卡密码", "银行密码", "卡密码", "消费密码", "安全密码", "钱包密码",
        "支付验证", "验证支付", "输入支付", "请输入支付", "设置支付密码",
        "微信支付", "支付宝支付", "云闪付", "免密支付", "确认支付", "立即支付",
        "确认付款", "立即付款", "收银台", "转账金额", "付款金额", "提现金额",
        "取款pin", "银行卡pin", "pin码", "锁屏密码", "解锁密码", "手势密码",
        "应用锁", "隐私密码", "安全码", "信用卡安全码", "卡背面末三位",
        "pay password", "payment password", "pay_pwd", "paypwd",
        "trade password", "trade_pwd", "tradepwd", "transaction password",
        "fund password", "fund_pwd", "fundpwd", "withdraw password",
        "wallet password", "card pin", "bank pin", "atm pin", "payment pin",
        "security code", "cvv", "cvc", "credit card", "debit card",
        "cashier", "checkout", "wechat pay", "alipay pay"
    )

    // Field-level keywords on password inputs that indicate payment/PIN/OTP instead of login password
    private val PAYMENT_FIELD_KEYWORDS = listOf(
        "pay_pwd", "paypwd", "pay_pass", "payment_pwd", "trade_pwd", "tradepwd",
        "fund_pwd", "fundpwd", "card_pwd", "card_pin", "pin_code", "pincode",
        "cvv", "cvc", "otp", "vcode", "verify_code", "smscode", "sms_code",
        "captcha", "6位", "六位", "支付", "交易", "付款", "资金", "提现", "取款", "银行卡"
    )

    private val PURE_SHORT_DIGITS_REGEX = Regex("^\\d{4,8}$")

    fun shouldIgnoreScreen(ctx: AutofillScreenContext): Boolean {
        val pkg = ctx.packageName?.trim()?.lowercase().orEmpty()
        val activity = ctx.activityClassName?.trim()?.lowercase().orEmpty()

        // 1. Dedicated wallet/NFC pay packages
        if (pkg in DEDICATED_PAYMENT_PACKAGES) return true

        // 2. WeChat / Alipay payment & wallet activities (still allow normal login screens)
        if (pkg == PKG_WECHAT && activity.isNotEmpty() &&
            WECHAT_PAYMENT_ACTIVITY_TOKENS.any { it in activity }
        ) {
            return true
        }
        if (pkg == PKG_ALIPAY && activity.isNotEmpty() &&
            ALIPAY_PAYMENT_ACTIVITY_TOKENS.any { it in activity }
        ) {
            return true
        }

        // 3. Generic payment / cashier / lockscreen activity class names in any app
        if (activity.isNotEmpty() && GENERIC_PAYMENT_ACTIVITY_TOKENS.any { it in activity }) {
            return true
        }

        // 4. Explicit credit card / OTP autofillHints
        if (ctx.passwordAutofillHints.any { hint ->
                val lower = hint.lowercase()
                EXCLUDED_AUTOFILL_HINTS.any { it in lower }
            }
        ) {
            return true
        }

        // 5. Payment / card PIN keywords on password field metadata
        if (ctx.passwordFieldHints.any { fieldMeta ->
                val lower = fieldMeta.lowercase()
                PAYMENT_FIELD_KEYWORDS.any { it in lower } || PAYMENT_TEXT_KEYWORDS.any { it in lower }
            }
        ) {
            return true
        }

        // 6. Payment / cashier / bank card PIN context anywhere on screen
        if (ctx.screenTexts.any { text ->
                val lower = text.lowercase()
                PAYMENT_TEXT_KEYWORDS.any { it in lower }
            }
        ) {
            return true
        }

        // 7. Standalone numeric-only or 4-6 digit PIN input with no username field
        //    (classic 6-digit WeChat/Alipay/bank payment PIN or lockscreen PIN)
        if (!ctx.hasUsernameField && (ctx.allPasswordFieldsNumericOnly || ctx.allPasswordFieldsShortPin)) {
            return true
        }

        return false
    }

    /**
     * Final defense-in-depth check in `onSaveRequest`: never save payment screens or
     * standalone 4-8 digit numeric PINs/OTPs with no username.
     */
    fun shouldIgnoreSavePayload(
        username: String,
        password: String,
        isPaymentOrPinScreen: Boolean
    ): Boolean {
        if (isPaymentOrPinScreen) return true
        val trimmedUser = username.trim()
        val trimmedPass = password.trim()
        if (trimmedPass.isEmpty() && trimmedUser.isEmpty()) return true
        if (trimmedUser.isEmpty() && PURE_SHORT_DIGITS_REGEX.matches(trimmedPass)) return true
        return false
    }
}
