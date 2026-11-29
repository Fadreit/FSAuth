package com.fsauth.app.service

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.service.autofill.Dataset
import android.service.autofill.FillResponse
import android.view.WindowManager
import android.view.autofill.AutofillId
import android.view.autofill.AutofillManager
import android.view.autofill.AutofillValue
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.fsauth.app.crypto.BiometricKeyInvalidatedException
import com.fsauth.app.crypto.InvalidMasterPasswordException
import com.fsauth.app.crypto.MemoryWiper
import com.fsauth.app.crypto.TotpEngine
import com.fsauth.app.crypto.VaultSessionManager
import com.fsauth.app.data.local.DataStoreLocalSettingsStore
import com.fsauth.app.data.local.LocalSettingsStore
import com.fsauth.app.data.repository.VaultRepository
import com.fsauth.app.domain.model.VaultItem
import com.fsauth.app.ui.lock.LockScreen
import com.fsauth.app.ui.theme.FSAuthTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Handles two Autofill authentication flows seamlessly:
 * 1. `MODE_FILL_WITH_TOTP`: Vault is already unlocked; copies the bound 2FA code (with <=3s
 *    next-cycle awareness) to sensitive clipboard and immediately returns the filled [Dataset].
 * 2. `MODE_UNLOCK_AND_FILL`: Vault is locked; prompts master password or biometrics, unlocks
 *    SQLCipher, queries matching candidates, and returns the [FillResponse] to Android Autofill.
 */
@AndroidEntryPoint
class AutofillAuthActivity : FragmentActivity() {

    @Inject
    lateinit var sessionManager: VaultSessionManager

    @Inject
    lateinit var repository: VaultRepository

    @Inject
    lateinit var settingsStore: LocalSettingsStore

    @Inject
    lateinit var clipboardManager: ClipboardSecurityManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE
        )

        val mode = intent.getStringExtra(EXTRA_MODE) ?: MODE_UNLOCK_AND_FILL
        val usernameIds = getParcelableIdList(EXTRA_USERNAME_IDS)
        val passwordIds = getParcelableIdList(EXTRA_PASSWORD_IDS)

        if (mode == MODE_FILL_WITH_TOTP) {
            val itemId = intent.getStringExtra(EXTRA_ITEM_ID)
            if (itemId.isNullOrBlank() || !sessionManager.isUnlocked) {
                setResult(Activity.RESULT_CANCELED)
                finish()
                return
            }
            handleImmediateFillWithTotp(itemId, usernameIds, passwordIds)
            return
        }

        // MODE_UNLOCK_AND_FILL
        val targetPackage = intent.getStringExtra(EXTRA_TARGET_PACKAGE)
        val targetDomain = intent.getStringExtra(EXTRA_TARGET_DOMAIN)

        lifecycleScope.launch {
            val settings = settingsStore.load()
            val checkState = settingsStore.getPeriodicMasterCheckState()
            val bootCount = DataStoreLocalSettingsStore.currentDeviceBootCount(this@AutofillAuthActivity)
            val forceMasterCheck = DataStoreLocalSettingsStore.shouldRequireMasterPasswordCheck(
                settings = settings,
                checkState = checkState,
                nowMillis = System.currentTimeMillis(),
                currentBootCount = bootCount
            )
            val canUseBiometric = settings.biometricEnabled &&
                sessionManager.hasBiometricEnrolled() &&
                !forceMasterCheck

            setContent {
                var errorMessage by remember {
                    mutableStateOf(
                        if (forceMasterCheck) "为防止遗忘，请重新输入主密码进行确认" else null
                    )
                }
                var isUnlocking by remember { mutableStateOf(false) }

                FSAuthTheme(themeMode = settings.themeMode) {
                    LockScreen(
                        biometricEnabled = canUseBiometric,
                        errorMessage = errorMessage,
                        isUnlocking = isUnlocking,
                        autoTriggerBiometricKey = if (canUseBiometric) 1 else 0,
                        onUnlockWithPassword = { rawPassword ->
                            isUnlocking = true
                            errorMessage = null
                            lifecycleScope.launch {
                                val chars = rawPassword.toCharArray()
                                val result = withContext(Dispatchers.Default) {
                                    runCatching {
                                        sessionManager.unlockWithMasterPassword(chars)
                                    }.also {
                                        MemoryWiper.wipe(chars)
                                    }
                                }
                                isUnlocking = false
                                result.onSuccess {
                                    settingsStore.recordMasterPasswordVerified(
                                        System.currentTimeMillis(),
                                        bootCount
                                    )
                                    completeUnlockedAutofill(targetPackage, targetDomain, usernameIds, passwordIds)
                                }.onFailure { err ->
                                    errorMessage = if (err is InvalidMasterPasswordException) {
                                        "主密码错误，请重试"
                                    } else {
                                        "解锁失败：${err.message.orEmpty()}"
                                    }
                                }
                            }
                        },
                        onUnlockWithBiometric = {
                            triggerBiometricUnlock(
                                onSuccess = {
                                    lifecycleScope.launch {
                                        completeUnlockedAutofill(targetPackage, targetDomain, usernameIds, passwordIds)
                                    }
                                },
                                onError = { msg -> errorMessage = msg }
                            )
                        }
                    )
                }
            }
        }
    }

    private fun handleImmediateFillWithTotp(
        itemId: String,
        usernameIds: List<AutofillId>,
        passwordIds: List<AutofillId>
    ) {
        lifecycleScope.launch {
            val item = repository.getItemById(itemId)
            if (item == null) {
                setResult(Activity.RESULT_CANCELED)
                finish()
                return@launch
            }

            repository.touchLastUsed(item.id)
            if (item.hasTotp) {
                val settings = settingsStore.load()
                runCatching {
                    val totpResult = TotpEngine.generateCodeForClipboard(item.totpSecret)
                    clipboardManager.copySensitive(
                        label = "${item.title} 验证码",
                        value = totpResult.rawDigits,
                        clearOption = settings.clipboardClearOption
                    )
                    val tip = if (totpResult.usedNextCycle) {
                        "验证码即将刷新，已自动复制下一组 2FA 验证码"
                    } else {
                        "已自动复制 ${item.title} 2FA 验证码"
                    }
                    Toast.makeText(this@AutofillAuthActivity, tip, Toast.LENGTH_SHORT).show()
                }
            }

            val dataset = buildFilledDataset(item, usernameIds, passwordIds)
            val reply = Intent().apply {
                putExtra(AutofillManager.EXTRA_AUTHENTICATION_RESULT, dataset)
            }
            setResult(Activity.RESULT_OK, reply)
            finish()
        }
    }

    private suspend fun completeUnlockedAutofill(
        targetPackage: String?,
        targetDomain: String?,
        usernameIds: List<AutofillId>,
        passwordIds: List<AutofillId>
    ) {
        repository.refreshSearchIndex()
        val candidates = repository.findAutofillCandidates(targetPackage, targetDomain)
        if (candidates.isEmpty()) {
            Toast.makeText(this, "未找到匹配当前页面的账号", Toast.LENGTH_SHORT).show()
            setResult(Activity.RESULT_CANCELED)
            finish()
            return
        }

        if (candidates.size == 1) {
            val only = candidates.first()
            repository.touchLastUsed(only.id)
            if (only.hasTotp) {
                val settings = settingsStore.load()
                runCatching {
                    val totp = TotpEngine.generateCodeForClipboard(only.totpSecret)
                    clipboardManager.copySensitive("${only.title} 验证码", totp.rawDigits, settings.clipboardClearOption)
                }
            }
            val dataset = buildFilledDataset(only, usernameIds, passwordIds)
            val reply = Intent().apply {
                putExtra(AutofillManager.EXTRA_AUTHENTICATION_RESULT, dataset)
            }
            setResult(Activity.RESULT_OK, reply)
            finish()
            return
        }

        val parsed = ParsedAutofillStructure(
            packageName = targetPackage,
            webDomain = targetDomain,
            usernameIds = usernameIds,
            passwordIds = passwordIds,
            extractedUsername = "",
            extractedPassword = ""
        )
        val responseBuilder = FillResponse.Builder()
        candidates.forEachIndexed { idx, item ->
            responseBuilder.addDataset(
                FSAuthAutofillService.buildDatasetForItem(
                    context = this,
                    item = item,
                    parsed = parsed,
                    inlineRequest = null,
                    inlineIndex = idx,
                    useTotpCopyTrampoline = item.hasTotp
                )
            )
        }
        val reply = Intent().apply {
            putExtra(AutofillManager.EXTRA_AUTHENTICATION_RESULT, responseBuilder.build())
        }
        setResult(Activity.RESULT_OK, reply)
        finish()
    }

    private fun buildFilledDataset(
        item: VaultItem,
        usernameIds: List<AutofillId>,
        passwordIds: List<AutofillId>
    ): Dataset {
        val presentation = FSAuthAutofillService.buildDropdownPresentation(
            context = this,
            title = item.title,
            subtitle = item.username
        )
        val builder = Dataset.Builder(presentation)
        usernameIds.forEach { id ->
            if (item.username.isNotBlank()) {
                builder.setValue(id, AutofillValue.forText(item.username))
            }
        }
        passwordIds.forEach { id ->
            if (item.password.isNotBlank()) {
                builder.setValue(id, AutofillValue.forText(item.password))
            }
        }
        return builder.build()
    }

    private fun triggerBiometricUnlock(
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val cipher = try {
            sessionManager.prepareBiometricUnlockCipher()
        } catch (e: BiometricKeyInvalidatedException) {
            lifecycleScope.launch {
                val current = settingsStore.load()
                settingsStore.save(current.copy(biometricEnabled = false, periodicMasterCheck = false))
            }
            onError(e.message ?: "生物识别密钥已失效，请使用主密码解锁")
            return
        }

        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    val authCipher = result.cryptoObject?.cipher
                    if (authCipher == null) {
                        onError("生物识别验证失败，请使用主密码解锁")
                        return
                    }
                    runCatching {
                        sessionManager.unlockWithBiometric(authCipher)
                    }.onSuccess {
                        onSuccess()
                    }.onFailure { err ->
                        onError(err.message ?: "生物识别解锁失败，请使用主密码")
                    }
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                        errorCode != BiometricPrompt.ERROR_USER_CANCELED
                    ) {
                        onError(errString.toString())
                    }
                }
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("解锁 FSAuth 自动填充")
            .setSubtitle("验证指纹或面容以填充凭证")
            .setNegativeButtonText("使用主密码")
            .build()
        prompt.authenticate(info, BiometricPrompt.CryptoObject(cipher))
    }

    @Suppress("DEPRECATION")
    private fun getParcelableIdList(key: String): List<AutofillId> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableArrayListExtra(key, AutofillId::class.java).orEmpty()
        } else {
            intent.getParcelableArrayListExtra<AutofillId>(key).orEmpty()
        }
    }

    companion object {
        private const val EXTRA_MODE = "mode"
        private const val EXTRA_ITEM_ID = "item_id"
        private const val EXTRA_TARGET_PACKAGE = "target_package"
        private const val EXTRA_TARGET_DOMAIN = "target_domain"
        private const val EXTRA_USERNAME_IDS = "username_ids"
        private const val EXTRA_PASSWORD_IDS = "password_ids"

        private const val MODE_UNLOCK_AND_FILL = "unlock_and_fill"
        private const val MODE_FILL_WITH_TOTP = "fill_with_totp"

        fun createUnlockIntent(
            context: Context,
            packageName: String?,
            webDomain: String?,
            usernameIds: List<AutofillId>,
            passwordIds: List<AutofillId>
        ): Intent = Intent(context, AutofillAuthActivity::class.java).apply {
            putExtra(EXTRA_MODE, MODE_UNLOCK_AND_FILL)
            putExtra(EXTRA_TARGET_PACKAGE, packageName)
            putExtra(EXTRA_TARGET_DOMAIN, webDomain)
            putParcelableArrayListExtra(EXTRA_USERNAME_IDS, ArrayList(usernameIds))
            putParcelableArrayListExtra(EXTRA_PASSWORD_IDS, ArrayList(passwordIds))
        }

        fun createFillWithTotpIntent(
            context: Context,
            itemId: String,
            usernameIds: List<AutofillId>,
            passwordIds: List<AutofillId>
        ): Intent = Intent(context, AutofillAuthActivity::class.java).apply {
            putExtra(EXTRA_MODE, MODE_FILL_WITH_TOTP)
            putExtra(EXTRA_ITEM_ID, itemId)
            putParcelableArrayListExtra(EXTRA_USERNAME_IDS, ArrayList(usernameIds))
            putParcelableArrayListExtra(EXTRA_PASSWORD_IDS, ArrayList(passwordIds))
        }
    }
}
