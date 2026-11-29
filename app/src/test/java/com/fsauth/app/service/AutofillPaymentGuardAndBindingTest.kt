package com.fsauth.app.service

import com.fsauth.app.domain.model.VaultItem
import com.fsauth.app.domain.model.VaultItemType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutofillPaymentGuardAndBindingTest {

    @Test
    fun `blocks WeChat Pay wallet activity and payment text`() {
        val wechatPay = AutofillScreenContext(
            packageName = "com.tencent.mm",
            activityClassName = "com.tencent.mm.plugin.wallet.pay.ui.WalletPayUI",
            webDomain = null,
            screenTexts = listOf("请输入支付密码", "微信支付"),
            passwordFieldHints = listOf("pay_pwd"),
            passwordAutofillHints = emptyList(),
            hasUsernameField = false,
            allPasswordFieldsNumericOnly = true,
            allPasswordFieldsShortPin = true
        )
        assertTrue(AutofillPaymentGuard.shouldIgnoreScreen(wechatPay))
    }

    @Test
    fun `allows normal WeChat login screen with username and non-numeric password`() {
        val wechatLogin = AutofillScreenContext(
            packageName = "com.tencent.mm",
            activityClassName = "com.tencent.mm.plugin.account.ui.LoginPasswordUI",
            webDomain = null,
            screenTexts = listOf("手机号登录", "登录"),
            passwordFieldHints = listOf("login_password"),
            passwordAutofillHints = listOf("password"),
            hasUsernameField = true,
            allPasswordFieldsNumericOnly = false,
            allPasswordFieldsShortPin = false
        )
        assertFalse(AutofillPaymentGuard.shouldIgnoreScreen(wechatLogin))
    }

    @Test
    fun `blocks Alipay cashier and bank card PIN screens`() {
        val alipayCashier = AutofillScreenContext(
            packageName = "com.eg.android.AlipayGphone",
            activityClassName = "com.alipay.android.msp.ui.views.MspContainerActivity",
            webDomain = null,
            screenTexts = listOf("确认付款", "请输入支付密码"),
            passwordFieldHints = listOf("safepay_pwd"),
            passwordAutofillHints = emptyList(),
            hasUsernameField = false,
            allPasswordFieldsNumericOnly = true,
            allPasswordFieldsShortPin = true
        )
        assertTrue(AutofillPaymentGuard.shouldIgnoreScreen(alipayCashier))

        val bankPin = AutofillScreenContext(
            packageName = "com.icbc",
            activityClassName = "com.icbc.activity.TransferConfirmActivity",
            webDomain = null,
            screenTexts = listOf("转账金额", "请输入银行卡密码"),
            passwordFieldHints = listOf("card_pwd"),
            passwordAutofillHints = emptyList(),
            hasUsernameField = false,
            allPasswordFieldsNumericOnly = true,
            allPasswordFieldsShortPin = true
        )
        assertTrue(AutofillPaymentGuard.shouldIgnoreScreen(bankPin))

        val unionPay = AutofillScreenContext(
            packageName = "com.unionpay",
            activityClassName = "com.unionpay.activity.UPActivityMain",
            webDomain = null,
            screenTexts = listOf("云闪付"),
            passwordFieldHints = emptyList(),
            passwordAutofillHints = emptyList(),
            hasUsernameField = true,
            allPasswordFieldsNumericOnly = false,
            allPasswordFieldsShortPin = false
        )
        assertTrue(AutofillPaymentGuard.shouldIgnoreScreen(unionPay))
    }

    @Test
    fun `blocks standalone 6-digit numeric PIN even in unknown app`() {
        val standalonePin = AutofillScreenContext(
            packageName = "com.example.shop",
            activityClassName = "com.example.shop.VerifyActivity",
            webDomain = null,
            screenTexts = listOf("验证身份"),
            passwordFieldHints = emptyList(),
            passwordAutofillHints = emptyList(),
            hasUsernameField = false,
            allPasswordFieldsNumericOnly = true,
            allPasswordFieldsShortPin = false
        )
        assertTrue(AutofillPaymentGuard.shouldIgnoreScreen(standalonePin))
        assertTrue(AutofillPaymentGuard.shouldIgnoreSavePayload("", "123456", false))
        assertFalse(AutofillPaymentGuard.shouldIgnoreSavePayload("alice@example.com", "P@ssw0rd123", false))
    }

    @Test
    fun `allows normal website and app login forms`() {
        val githubWeb = AutofillScreenContext(
            packageName = "com.android.chrome",
            activityClassName = "org.chromium.chrome.browser.ChromeTabbedActivity",
            webDomain = "github.com",
            screenTexts = listOf("Sign in to GitHub", "Username or email address", "Password"),
            passwordFieldHints = listOf("password"),
            passwordAutofillHints = listOf("password"),
            hasUsernameField = true,
            allPasswordFieldsNumericOnly = false,
            allPasswordFieldsShortPin = false
        )
        assertFalse(AutofillPaymentGuard.shouldIgnoreScreen(githubWeb))
    }

    @Test
    fun `detects bound vs unbound targets and ranks likely matches first`() {
        val boundWeb = VaultItem(
            id = "1",
            type = VaultItemType.LOGIN,
            brandKey = "github",
            title = "GitHub",
            username = "dev@example.com",
            password = "secret",
            url = "https://github.com/login",
            pinyinIndex = ""
        )
        val unboundBili = VaultItem(
            id = "2",
            type = VaultItemType.LOGIN,
            brandKey = "bilibili",
            title = "哔哩哔哩",
            username = "bili_user",
            password = "secret",
            pinyinIndex = ""
        )
        val otherItem = VaultItem(
            id = "3",
            type = VaultItemType.LOGIN,
            brandKey = "notion",
            title = "Notion",
            username = "note@example.com",
            password = "secret",
            url = "https://notion.so",
            pinyinIndex = ""
        )

        assertTrue(AutofillBindingHelper.isBoundToTarget(boundWeb, "com.android.chrome", "gist.github.com"))
        assertFalse(AutofillBindingHelper.isBoundToTarget(unboundBili, "tv.danmaku.bili", null))
        assertNull(AutofillBindingHelper.existingDifferentBinding(unboundBili, "tv.danmaku.bili", null))
        assertEquals("notion.so", AutofillBindingHelper.existingDifferentBinding(otherItem, "com.android.chrome", "github.com"))

        val ranked = AutofillBindingHelper.rankForPicker(
            items = listOf(otherItem, boundWeb, unboundBili),
            packageName = "tv.danmaku.bili",
            webDomain = null,
            resolvedAppLabel = "哔哩哔哩"
        )
        assertEquals("2", ranked.first().id)
    }

    @Test
    fun `suggests friendly titles and target descriptors`() {
        assertEquals("Github", AutofillBindingHelper.suggestCredentialTitle("com.android.chrome", "accounts.github.com"))
        assertEquals("哔哩哔哩", AutofillBindingHelper.suggestCredentialTitle("tv.danmaku.bili", null, "哔哩哔哩"))

        val webTarget = AutofillBindingHelper.describeTarget("com.android.chrome", "login.example.com")
        assertEquals(true, webTarget?.isWeb)
        assertEquals("login.example.com", webTarget?.displayLabel)

        val appTarget = AutofillBindingHelper.describeTarget("tv.danmaku.bili", null, "哔哩哔哩")
        assertEquals(false, appTarget?.isWeb)
        assertEquals("哔哩哔哩 (tv.danmaku.bili)", appTarget?.displayLabel)
    }
}
