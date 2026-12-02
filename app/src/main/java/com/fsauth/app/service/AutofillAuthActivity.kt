package com.fsauth.app.service

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.service.autofill.Dataset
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
import com.fsauth.app.data.repository.VaultItemDraft
import com.fsauth.app.data.repository.VaultRepository
import com.fsauth.app.domain.model.VaultItem
import com.fsauth.app.domain.model.VaultItemType
import com.fsauth.app.ui.autofill.AutofillPickerSheet
import com.fsauth.app.ui.autofill.AutofillSaveConfirmSheet
import com.fsauth.app.ui.lock.LockScreen
import com.fsauth.app.ui.theme.FSAuthTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Unified overlay Activity backing four Autofill flows:
 * 1. `MODE_FILL_ITEM`: Verifies identity (biometric/master password) unless inside the 60s same-target
 *    2FA OTP grace window, then fills username/password and/or 2FA OTP (single or 6-box split).
 * 2. `MODE_UNLOCK_AND_FILL`: Verifies identity, fills single match directly, or opens multi-candidate
 *    + full-vault search Picker when 0 or 2+ candidates match.
 * 3. `MODE_PICK_AND_FILL`: Verifies identity (unless graced OTP) and opens ranked Picker with search
 *    and automatic first-use binding confirmation.
 * 4. `MODE_SAVE_CONFIRM`: Triggered via SaveCallback.onSuccess(IntentSender); unlocks if needed and
 *    displays our Material 3 Save/Update Confirmation bottom sheet.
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

    private enum class OverlayStage {
        LOCK,
        PICKER,
        SAVE_CONFIRM
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE
        )

        val mode = intent.getStringExtra(EXTRA_MODE) ?: MODE_UNLOCK_AND_FILL
        val usernameIds = getParcelableIdList(EXTRA_USERNAME_IDS)
        val passwordIds = getParcelableIdList(EXTRA_PASSWORD_IDS)
        val otpIds = getParcelableIdList(EXTRA_OTP_IDS)
        val targetPackage = intent.getStringExtra(EXTRA_TARGET_PACKAGE)
        val targetDomain = intent.getStringExtra(EXTRA_TARGET_DOMAIN)
        val selectedItemId = intent.getStringExtra(EXTRA_ITEM_ID)
        val requireAuth = intent.getBooleanExtra(EXTRA_REQUIRE_AUTH, true)
        val isOtpOnly = otpIds.isNotEmpty() && usernameIds.isEmpty() && passwordIds.isEmpty()
        val targetKey = AutofillBindingHelper.canonicalTargetKey(targetPackage, targetDomain)

        val resolvedAppLabel = FSAuthAutofillService.resolveAppLabel(this, targetPackage)
        val targetDescriptor = AutofillBindingHelper.describeTarget(
            packageName = targetPackage,
            webDomain = targetDomain,
            resolvedAppLabel = resolvedAppLabel
        )

        // Fast path: within 60s same-target 2FA OTP grace window after a verified login fill
        if (mode == MODE_FILL_ITEM && !requireAuth && sessionManager.isUnlocked && !selectedItemId.isNullOrBlank()) {
            handleImmediateItemFill(
                itemId = selectedItemId,
                targetPackage = targetPackage,
                targetDomain = targetDomain,
                targetDescriptor = targetDescriptor,
                targetKey = targetKey,
                usernameIds = usernameIds,
                passwordIds = passwordIds,
                otpIds = otpIds,
                recordGrace = false
            )
            return
        }

        val saveUsername = intent.getStringExtra(EXTRA_SAVE_USERNAME).orEmpty()
        val savePassword = intent.getStringExtra(EXTRA_SAVE_PASSWORD).orEmpty()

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

            val needsAuth = when (mode) {
                MODE_SAVE_CONFIRM -> !sessionManager.isUnlocked
                else -> !sessionManager.isUnlocked || requireAuth
            }

            val initialStage = when {
                needsAuth -> OverlayStage.LOCK
                mode == MODE_SAVE_CONFIRM -> OverlayStage.SAVE_CONFIRM
                else -> OverlayStage.PICKER
            }

            var initialPickerItems: List<VaultItem> = emptyList()
            var initialExistingSaveMatch: VaultItem? = null

            if (initialStage == OverlayStage.PICKER) {
                initialPickerItems = loadRankedPickerItems(isOtpOnly, targetPackage, targetDomain, resolvedAppLabel)
            } else if (initialStage == OverlayStage.SAVE_CONFIRM) {
                val lookup = resolveExistingSaveMatch(targetPackage, targetDomain, saveUsername, savePassword)
                if (lookup.isExactDuplicate) {
                    Toast.makeText(this@AutofillAuthActivity, "FSAuth 中已保存相同账号与密码", Toast.LENGTH_SHORT).show()
                    setResult(Activity.RESULT_OK)
                    finish()
                    return@launch
                }
                initialExistingSaveMatch = lookup.existingItem
            }

            val suggestedTitle = AutofillBindingHelper.suggestCredentialTitle(
                packageName = targetPackage,
                webDomain = targetDomain,
                resolvedAppLabel = resolvedAppLabel
            )

            setContent {
                var stage by remember { mutableStateOf(initialStage) }
                var pickerItems by remember { mutableStateOf(initialPickerItems) }
                var existingSaveMatch by remember { mutableStateOf(initialExistingSaveMatch) }
                var errorMessage by remember {
                    mutableStateOf(
                        if (forceMasterCheck) "为防止遗忘，请重新输入主密码进行确认" else null
                    )
                }
                var isBusy by remember { mutableStateOf(false) }

                fun onAuthenticatedTransition() {
                    lifecycleScope.launch {
                        repository.refreshSearchIndex()
                        if (mode == MODE_SAVE_CONFIRM) {
                            val lookup = resolveExistingSaveMatch(targetPackage, targetDomain, saveUsername, savePassword)
                            if (lookup.isExactDuplicate) {
                                Toast.makeText(
                                    this@AutofillAuthActivity,
                                    "FSAuth 中已保存相同账号与密码",
                                    Toast.LENGTH_SHORT
                                ).show()
                                setResult(Activity.RESULT_OK)
                                finish()
                                return@launch
                            }
                            existingSaveMatch = lookup.existingItem
                            stage = OverlayStage.SAVE_CONFIRM
                            return@launch
                        }

                        if (mode == MODE_FILL_ITEM && !selectedItemId.isNullOrBlank()) {
                            val targetItem = repository.getItemById(selectedItemId)
                            if (targetItem != null) {
                                completeFillForItem(
                                    item = targetItem,
                                    bindToTarget = false,
                                    targetPackage = targetPackage,
                                    targetDomain = targetDomain,
                                    targetDescriptor = targetDescriptor,
                                    targetKey = targetKey,
                                    usernameIds = usernameIds,
                                    passwordIds = passwordIds,
                                    otpIds = otpIds,
                                    recordGrace = true
                                )
                                return@launch
                            }
                        }

                        // MODE_UNLOCK_AND_FILL or MODE_PICK_AND_FILL
                        val candidates = if (isOtpOnly) {
                            repository.findAutofillOtpCandidates(targetPackage, targetDomain)
                        } else {
                            repository.findAutofillCandidates(targetPackage, targetDomain)
                        }
                        if (mode == MODE_UNLOCK_AND_FILL && candidates.size == 1) {
                            completeFillForItem(
                                item = candidates.first(),
                                bindToTarget = false,
                                targetPackage = targetPackage,
                                targetDomain = targetDomain,
                                targetDescriptor = targetDescriptor,
                                targetKey = targetKey,
                                usernameIds = usernameIds,
                                passwordIds = passwordIds,
                                otpIds = otpIds,
                                recordGrace = true
                            )
                        } else {
                            pickerItems = loadRankedPickerItems(isOtpOnly, targetPackage, targetDomain, resolvedAppLabel)
                            stage = OverlayStage.PICKER
                        }
                    }
                }

                FSAuthTheme(themeMode = settings.themeMode) {
                    when (stage) {
                        OverlayStage.LOCK -> LockScreen(
                            biometricEnabled = canUseBiometric,
                            errorMessage = errorMessage,
                            isUnlocking = isBusy,
                            autoTriggerBiometricKey = if (canUseBiometric) 1 else 0,
                            onUnlockWithPassword = { rawPassword ->
                                isBusy = true
                                errorMessage = null
                                lifecycleScope.launch {
                                    val chars = rawPassword.toCharArray()
                                    val result = withContext(Dispatchers.Default) {
                                        runCatching {
                                            if (sessionManager.isUnlocked) {
                                                if (!sessionManager.verifyMasterPassword(chars)) {
                                                    throw InvalidMasterPasswordException("主密码错误")
                                                }
                                            } else {
                                                sessionManager.unlockWithMasterPassword(chars)
                                            }
                                        }.also {
                                            MemoryWiper.wipe(chars)
                                        }
                                    }
                                    isBusy = false
                                    result.onSuccess {
                                        settingsStore.recordMasterPasswordVerified(
                                            System.currentTimeMillis(),
                                            bootCount
                                        )
                                        onAuthenticatedTransition()
                                    }.onFailure { err ->
                                        errorMessage = if (err is InvalidMasterPasswordException) {
                                            "主密码错误，请重试"
                                        } else {
                                            "验证失败：${err.message.orEmpty()}"
                                        }
                                    }
                                }
                            },
                            onUnlockWithBiometric = {
                                triggerBiometricUnlock(
                                    onSuccess = { onAuthenticatedTransition() },
                                    onError = { msg -> errorMessage = msg }
                                )
                            }
                        )

                        OverlayStage.PICKER -> AutofillPickerSheet(
                            items = pickerItems,
                            isOtpMode = isOtpOnly,
                            targetPackage = targetPackage,
                            targetDomain = targetDomain,
                            targetDescriptor = targetDescriptor,
                            matchesSearch = repository::matchesSearch,
                            onFillItem = { item, bindToTarget ->
                                lifecycleScope.launch {
                                    completeFillForItem(
                                        item = item,
                                        bindToTarget = bindToTarget,
                                        targetPackage = targetPackage,
                                        targetDomain = targetDomain,
                                        targetDescriptor = targetDescriptor,
                                        targetKey = targetKey,
                                        usernameIds = usernameIds,
                                        passwordIds = passwordIds,
                                        otpIds = otpIds,
                                        recordGrace = requireAuth || !isOtpOnly
                                    )
                                }
                            },
                            onDismiss = {
                                setResult(Activity.RESULT_CANCELED)
                                finish()
                            }
                        )

                        OverlayStage.SAVE_CONFIRM -> AutofillSaveConfirmSheet(
                            initialTitle = suggestedTitle,
                            initialUsername = saveUsername,
                            initialPassword = savePassword,
                            targetPackage = targetPackage,
                            targetDomain = targetDomain,
                            targetDescriptor = targetDescriptor,
                            existingMatch = existingSaveMatch,
                            isSaving = isBusy,
                            onConfirmSave = { editedTitle, editedUsername, editedPassword, updateExistingId ->
                                isBusy = true
                                lifecycleScope.launch {
                                    val result = runCatching {
                                        val cleanDomain = targetDomain?.trim().orEmpty()
                                        val cleanPkg = targetPackage?.trim().orEmpty()
                                        val existing = updateExistingId?.let { repository.getItemById(it) }
                                        val nextUrl = if (cleanDomain.isNotEmpty()) {
                                            "https://${com.fsauth.app.data.repository.DomainMatcher.extractHost(cleanDomain).ifBlank { cleanDomain }}"
                                        } else {
                                            existing?.url.orEmpty()
                                        }
                                        val nextPkg = if (cleanDomain.isEmpty() && cleanPkg.isNotEmpty()) {
                                            cleanPkg
                                        } else {
                                            existing?.packageName.orEmpty()
                                        }
                                        val nextTags = existing?.tags?.takeIf { it.isNotEmpty() } ?: listOf("自动填充")
                                        repository.saveItem(
                                            VaultItemDraft(
                                                id = existing?.id,
                                                type = VaultItemType.LOGIN,
                                                title = editedTitle.ifBlank { suggestedTitle },
                                                username = editedUsername,
                                                password = editedPassword,
                                                url = nextUrl,
                                                packageName = nextPkg,
                                                totpSecret = existing?.totpSecret.orEmpty(),
                                                noteContent = existing?.noteContent.orEmpty(),
                                                tags = nextTags,
                                                starred = existing?.starred ?: false,
                                                brandKey = existing?.brandKey?.takeIf { it.isNotBlank() }
                                            )
                                        )
                                    }
                                    isBusy = false
                                    result.onSuccess { saved ->
                                        val msg = if (updateExistingId != null) {
                                            "已更新「${saved.title}」的密码"
                                        } else {
                                            "已加密保存「${saved.title}」到 FSAuth"
                                        }
                                        Toast.makeText(this@AutofillAuthActivity, msg, Toast.LENGTH_SHORT).show()
                                        setResult(Activity.RESULT_OK)
                                        finish()
                                    }.onFailure {
                                        Toast.makeText(this@AutofillAuthActivity, "保存凭证失败，请重试", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            onDismiss = {
                                setResult(Activity.RESULT_CANCELED)
                                finish()
                            }
                        )
                    }
                }
            }
        }
    }

    private data class ExistingSaveLookup(
        val existingItem: VaultItem?,
        val isExactDuplicate: Boolean
    )

    private suspend fun resolveExistingSaveMatch(
        targetPackage: String?,
        targetDomain: String?,
        username: String,
        password: String
    ): ExistingSaveLookup {
        val candidates = repository.findAutofillCandidates(targetPackage, targetDomain)
        if (candidates.isEmpty()) return ExistingSaveLookup(null, false)
        val cleanUser = username.trim()
        val matched = when {
            cleanUser.isNotEmpty() -> candidates.firstOrNull {
                it.username.equals(cleanUser, ignoreCase = true)
            }
            candidates.size == 1 -> candidates.first()
            else -> null
        } ?: return ExistingSaveLookup(null, false)

        val exactDup = matched.password == password &&
            (cleanUser.isEmpty() || matched.username.equals(cleanUser, ignoreCase = true))
        return ExistingSaveLookup(matched, exactDup)
    }

    private suspend fun loadRankedPickerItems(
        isOtpOnly: Boolean,
        targetPackage: String?,
        targetDomain: String?,
        resolvedAppLabel: String?
    ): List<VaultItem> {
        repository.refreshSearchIndex()
        val candidates = if (isOtpOnly) {
            repository.getActiveItems().filter { it.hasTotp }
        } else {
            repository.getActiveItems().filter { it.type == VaultItemType.LOGIN }
        }
        return AutofillBindingHelper.rankForPicker(
            items = candidates,
            packageName = targetPackage,
            webDomain = targetDomain,
            resolvedAppLabel = resolvedAppLabel
        )
    }

    private suspend fun completeFillForItem(
        item: VaultItem,
        bindToTarget: Boolean,
        targetPackage: String?,
        targetDomain: String?,
        targetDescriptor: AutofillBindingHelper.TargetDescriptor?,
        targetKey: String?,
        usernameIds: List<AutofillId>,
        passwordIds: List<AutofillId>,
        otpIds: List<AutofillId>,
        recordGrace: Boolean
    ) {
        val finalItem = if (bindToTarget) {
            runCatching {
                repository.bindAutofillTarget(item.id, targetPackage, targetDomain)
            }.getOrNull() ?: item
        } else {
            item
        }

        repository.touchLastUsed(finalItem.id)
        if (recordGrace) {
            sessionManager.recordAutofillVerified(targetKey, finalItem.id)
        }

        var toastMessage: String? = if (bindToTarget && targetDescriptor != null) {
            "已将「${finalItem.title}」绑定至 ${targetDescriptor.displayLabel}"
        } else {
            null
        }

        var otpRawDigits: String? = null
        if (finalItem.hasTotp) {
            val totpResult = runCatching {
                TotpEngine.generateCodeForClipboard(finalItem.totpSecret)
            }.getOrNull()
            if (totpResult != null) {
                if (otpIds.isNotEmpty()) {
                    otpRawDigits = totpResult.rawDigits
                    val otpTip = if (totpResult.usedNextCycle) {
                        "已填入下一组 2FA 验证码"
                    } else {
                        "已填入 ${finalItem.title} 动态验证码"
                    }
                    toastMessage = if (toastMessage != null) "$toastMessage · $otpTip" else otpTip
                } else {
                    val settings = settingsStore.load()
                    clipboardManager.copySensitive(
                        label = "${finalItem.title} 验证码",
                        value = totpResult.rawDigits,
                        clearOption = settings.clipboardClearOption
                    )
                    val totpTip = if (totpResult.usedNextCycle) {
                        "已复制下一组 2FA 验证码"
                    } else {
                        "已复制 ${finalItem.title} 2FA 验证码"
                    }
                    toastMessage = if (toastMessage != null) "$toastMessage · $totpTip" else totpTip
                }
            }
        }

        if (!toastMessage.isNullOrBlank()) {
            Toast.makeText(this, toastMessage, Toast.LENGTH_SHORT).show()
        }

        val dataset = buildFilledDataset(finalItem, usernameIds, passwordIds, otpIds, otpRawDigits)
        val reply = Intent().apply {
            putExtra(AutofillManager.EXTRA_AUTHENTICATION_RESULT, dataset)
        }
        setResult(Activity.RESULT_OK, reply)
        finish()
    }

    private fun handleImmediateItemFill(
        itemId: String,
        targetPackage: String?,
        targetDomain: String?,
        targetDescriptor: AutofillBindingHelper.TargetDescriptor?,
        targetKey: String?,
        usernameIds: List<AutofillId>,
        passwordIds: List<AutofillId>,
        otpIds: List<AutofillId>,
        recordGrace: Boolean
    ) {
        lifecycleScope.launch {
            val item = repository.getItemById(itemId)
            if (item == null) {
                setResult(Activity.RESULT_CANCELED)
                finish()
                return@launch
            }
            completeFillForItem(
                item = item,
                bindToTarget = false,
                targetPackage = targetPackage,
                targetDomain = targetDomain,
                targetDescriptor = targetDescriptor,
                targetKey = targetKey,
                usernameIds = usernameIds,
                passwordIds = passwordIds,
                otpIds = otpIds,
                recordGrace = recordGrace
            )
        }
    }

    private fun buildFilledDataset(
        item: VaultItem,
        usernameIds: List<AutofillId>,
        passwordIds: List<AutofillId>,
        otpIds: List<AutofillId>,
        otpRawDigits: String?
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
        if (otpIds.isNotEmpty() && !otpRawDigits.isNullOrBlank()) {
            if (otpIds.size == otpRawDigits.length) {
                // Split multi-box OTP layout (e.g. 6 separate single-digit boxes)
                otpIds.forEachIndexed { idx, id ->
                    builder.setValue(id, AutofillValue.forText(otpRawDigits[idx].toString()))
                }
            } else {
                otpIds.forEach { id ->
                    builder.setValue(id, AutofillValue.forText(otpRawDigits))
                }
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
                settingsStore.update { it.copy(biometricEnabled = false, periodicMasterCheck = false) }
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
                        if (sessionManager.isUnlocked) {
                            sessionManager.verifyBiometricCipher(authCipher)
                        } else {
                            sessionManager.unlockWithBiometric(authCipher)
                        }
                    }.onSuccess {
                        onSuccess()
                    }.onFailure { err ->
                        onError(err.message ?: "生物识别验证失败，请使用主密码")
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
            .setSubtitle("验证指纹或面容以继续")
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
        private const val EXTRA_OTP_IDS = "otp_ids"
        private const val EXTRA_REQUIRE_AUTH = "require_auth"
        private const val EXTRA_SAVE_USERNAME = "save_username"
        private const val EXTRA_SAVE_PASSWORD = "save_password"

        private const val MODE_UNLOCK_AND_FILL = "unlock_and_fill"
        private const val MODE_FILL_ITEM = "fill_item"
        private const val MODE_PICK_AND_FILL = "pick_and_fill"
        private const val MODE_SAVE_CONFIRM = "save_confirm"

        fun createUnlockIntent(
            context: Context,
            packageName: String?,
            webDomain: String?,
            usernameIds: List<AutofillId>,
            passwordIds: List<AutofillId>,
            otpIds: List<AutofillId> = emptyList()
        ): Intent = Intent(context, AutofillAuthActivity::class.java).apply {
            putExtra(EXTRA_MODE, MODE_UNLOCK_AND_FILL)
            putExtra(EXTRA_TARGET_PACKAGE, packageName)
            putExtra(EXTRA_TARGET_DOMAIN, webDomain)
            putExtra(EXTRA_REQUIRE_AUTH, true)
            putParcelableArrayListExtra(EXTRA_USERNAME_IDS, ArrayList(usernameIds))
            putParcelableArrayListExtra(EXTRA_PASSWORD_IDS, ArrayList(passwordIds))
            putParcelableArrayListExtra(EXTRA_OTP_IDS, ArrayList(otpIds))
        }

        fun createPickIntent(
            context: Context,
            packageName: String?,
            webDomain: String?,
            usernameIds: List<AutofillId>,
            passwordIds: List<AutofillId>,
            otpIds: List<AutofillId> = emptyList(),
            requireAuth: Boolean = true
        ): Intent = Intent(context, AutofillAuthActivity::class.java).apply {
            putExtra(EXTRA_MODE, MODE_PICK_AND_FILL)
            putExtra(EXTRA_TARGET_PACKAGE, packageName)
            putExtra(EXTRA_TARGET_DOMAIN, webDomain)
            putExtra(EXTRA_REQUIRE_AUTH, requireAuth)
            putParcelableArrayListExtra(EXTRA_USERNAME_IDS, ArrayList(usernameIds))
            putParcelableArrayListExtra(EXTRA_PASSWORD_IDS, ArrayList(passwordIds))
            putParcelableArrayListExtra(EXTRA_OTP_IDS, ArrayList(otpIds))
        }

        fun createFillItemIntent(
            context: Context,
            itemId: String,
            packageName: String?,
            webDomain: String?,
            usernameIds: List<AutofillId>,
            passwordIds: List<AutofillId>,
            otpIds: List<AutofillId> = emptyList(),
            requireAuth: Boolean = true
        ): Intent = Intent(context, AutofillAuthActivity::class.java).apply {
            putExtra(EXTRA_MODE, MODE_FILL_ITEM)
            putExtra(EXTRA_ITEM_ID, itemId)
            putExtra(EXTRA_TARGET_PACKAGE, packageName)
            putExtra(EXTRA_TARGET_DOMAIN, webDomain)
            putExtra(EXTRA_REQUIRE_AUTH, requireAuth)
            putParcelableArrayListExtra(EXTRA_USERNAME_IDS, ArrayList(usernameIds))
            putParcelableArrayListExtra(EXTRA_PASSWORD_IDS, ArrayList(passwordIds))
            putParcelableArrayListExtra(EXTRA_OTP_IDS, ArrayList(otpIds))
        }

        fun createSaveConfirmIntent(
            context: Context,
            packageName: String?,
            webDomain: String?,
            username: String,
            password: String
        ): Intent = Intent(context, AutofillAuthActivity::class.java).apply {
            putExtra(EXTRA_MODE, MODE_SAVE_CONFIRM)
            putExtra(EXTRA_TARGET_PACKAGE, packageName)
            putExtra(EXTRA_TARGET_DOMAIN, webDomain)
            putExtra(EXTRA_SAVE_USERNAME, username)
            putExtra(EXTRA_SAVE_PASSWORD, password)
        }
    }
}
