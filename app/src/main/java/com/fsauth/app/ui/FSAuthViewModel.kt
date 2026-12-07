package com.fsauth.app.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fsauth.app.crypto.InvalidMasterPasswordException
import com.fsauth.app.crypto.MemoryWiper
import com.fsauth.app.crypto.TotpEngine
import com.fsauth.app.crypto.VaultSessionManager
import com.fsauth.app.crypto.VaultSessionState
import com.fsauth.app.data.local.DataStoreLocalSettingsStore
import com.fsauth.app.data.local.LocalSettingsStore
import com.fsauth.app.data.repository.PasskeyRepository
import com.fsauth.app.data.repository.VaultItemDraft
import com.fsauth.app.data.repository.VaultRepository
import com.fsauth.app.data.transfer.DuplicateStrategy
import com.fsauth.app.data.transfer.ImportPreview
import com.fsauth.app.data.transfer.ImportSourceFormat
import com.fsauth.app.data.transfer.PlaintextExportFormat
import com.fsauth.app.data.transfer.TransferManager
import com.fsauth.app.domain.model.AppThemeMode
import com.fsauth.app.domain.model.AutoLockOption
import com.fsauth.app.domain.model.ClipboardClearOption
import com.fsauth.app.domain.model.PasskeyCredential
import com.fsauth.app.domain.model.SecuritySettings
import com.fsauth.app.domain.model.VaultItem
import com.fsauth.app.domain.model.VaultItemType
import com.fsauth.app.domain.util.PasswordGenConfig
import com.fsauth.app.domain.util.PasswordGenerator
import com.fsauth.app.service.AutoLockController
import com.fsauth.app.service.ClipboardSecurityManager
import com.fsauth.app.service.OfflineQrDecoder
import com.fsauth.app.service.OfflineQrGenerator
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.crypto.Cipher
import javax.inject.Inject

enum class AppScene {
    MAIN,
    ONBOARDING,
    LOCK
}

enum class MainTab(val label: String) {
    VAULT("凭证库"),
    AUTHENTICATOR("验证器"),
    SETTINGS("设置")
}

sealed interface PendingSensitiveAction {
    data object DisableLaunchAuth : PendingSensitiveAction
    data class ExportTotpQr(val itemId: String) : PendingSensitiveAction
}

sealed interface ActiveSheet {
    data class Detail(val itemId: String) : ActiveSheet
    data class Create(val initialType: VaultItemType, val prefillTotp: String = "") : ActiveSheet
    data class Edit(val itemId: String) : ActiveSheet
    data class PasskeyDetail(val credentialId: String) : ActiveSheet
    data object CreatePasskey : ActiveSheet
    data object Generator : ActiveSheet
    data class ImportExport(val initialTab: Int = 0) : ActiveSheet
    data object PlaintextExport : ActiveSheet
    data object ChangeMasterPassword : ActiveSheet
    data object Trash : ActiveSheet
    data object AutofillGuide : ActiveSheet
    data object QrScan : ActiveSheet
    data class TotpQrExport(val itemId: String) : ActiveSheet
    data class VerifyIdentity(val action: PendingSensitiveAction) : ActiveSheet
    data object AutoLockPicker : ActiveSheet
    data object ClipboardPicker : ActiveSheet
    data object About : ActiveSheet
    data object CheckUpdate : ActiveSheet
}

data class SnackbarEvent(
    val id: Long,
    val message: String
)

data class FSAuthUiState(
    val scene: AppScene = AppScene.ONBOARDING,
    val activeTab: MainTab = MainTab.VAULT,
    val settings: SecuritySettings = SecuritySettings(),
    val vaultItems: List<VaultItem> = emptyList(),
    val passkeys: List<PasskeyCredential> = emptyList(),
    val trashItems: List<VaultItem> = emptyList(),
    val vaultSearchQuery: String = "",
    val vaultFilterKey: String = "all",
    val authSearchQuery: String = "",
    val fabExpanded: Boolean = false,
    val activeSheet: ActiveSheet? = null,
    val totpEpochSeconds: Long = System.currentTimeMillis() / 1000L,
    val totpRemainingSeconds: Int = TotpEngine.remainingSeconds(),
    val genConfig: PasswordGenConfig = PasswordGenConfig(),
    val genPreview: String = PasswordGenerator.generate(PasswordGenConfig()),
    val isAuthBusy: Boolean = false,
    val isQuickUnlocking: Boolean = false,
    val isVaultInitialized: Boolean = false,
    val lockErrorMessage: String? = null,
    val isLockPolicyReady: Boolean = false,
    val autoBiometricTriggerId: Int = 0,
    val periodicMasterCheckRequired: Boolean = false,
    val biometricHardwareEnrolled: Boolean = false,
    val isSensitiveAuthBusy: Boolean = false,
    val sensitiveAuthError: String? = null,
    val importPreview: ImportPreview? = null,
    val transferBusy: Boolean = false,
    val transferError: String? = null,
    val snackbarEvent: SnackbarEvent? = null
)

@HiltViewModel
class FSAuthViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val sessionManager: VaultSessionManager,
    private val repository: VaultRepository,
    private val passkeyRepository: PasskeyRepository,
    private val settingsStore: LocalSettingsStore,
    private val transferManager: TransferManager,
    private val clipboardSecurityManager: ClipboardSecurityManager,
    private val autoLockController: AutoLockController
) : ViewModel() {

    private val initialCachedSettings = settingsStore.peekCachedSettings()

    private val initialScene = when (sessionManager.sessionState.value) {
        VaultSessionState.UNINITIALIZED -> AppScene.ONBOARDING
        VaultSessionState.LOCKED -> AppScene.LOCK
        VaultSessionState.UNLOCKED -> AppScene.MAIN
    }

    private val willAttemptQuickAutoUnlock =
        initialScene == AppScene.LOCK &&
            !initialCachedSettings.requireLaunchAuth &&
            sessionManager.hasQuickUnlockEnrolled()

    @Volatile
    private var isQuickAutoUnlockPending = willAttemptQuickAutoUnlock

    @Volatile
    private var suppressNextAutoBiometric = false

    @Volatile
    private var manuallyLockedInSession = false

    private var nextSnackbarEventId = 0L

    private val _uiState = MutableStateFlow(
        FSAuthUiState(
            scene = initialScene,
            settings = initialCachedSettings,
            isQuickUnlocking = willAttemptQuickAutoUnlock,
            autoBiometricTriggerId = 0,
            isVaultInitialized = sessionManager.isVaultInitialized(),
            biometricHardwareEnrolled = sessionManager.hasBiometricEnrolled()
        )
    )
    val uiState: StateFlow<FSAuthUiState> = _uiState.asStateFlow()

    init {
        // 1. Ensure settings mirror/DataStore self-heals on startup, attempt quick-open if launch
        //    verification is turned off, and observe persisted settings
        viewModelScope.launch {
            val initialLoaded = runCatching { settingsStore.load() }.getOrElse { initialCachedSettings }
            _uiState.update { it.copy(settings = initialLoaded) }

            val shouldQuickUnlock = !manuallyLockedInSession &&
                sessionManager.sessionState.value == VaultSessionState.LOCKED &&
                !initialLoaded.requireLaunchAuth &&
                sessionManager.hasQuickUnlockEnrolled()

            if (shouldQuickUnlock) {
                attemptQuickAutoUnlock(initialLoaded)
            } else {
                val hadPendingQuickUnlock = isQuickAutoUnlockPending || _uiState.value.isQuickUnlocking
                isQuickAutoUnlockPending = false
                if (hadPendingQuickUnlock && sessionManager.sessionState.value == VaultSessionState.LOCKED) {
                    val shouldPrompt = !suppressNextAutoBiometric
                    suppressNextAutoBiometric = false
                    _uiState.update {
                        it.copy(
                            isQuickUnlocking = false,
                            autoBiometricTriggerId = if (shouldPrompt) {
                                it.autoBiometricTriggerId + 1
                            } else {
                                it.autoBiometricTriggerId
                            }
                        )
                    }
                } else {
                    _uiState.update { it.copy(isQuickUnlocking = false) }
                }
                refreshPeriodicCheckFlag(initialLoaded)
            }

            settingsStore.settingsFlow.collect { loadedSettings ->
                _uiState.update { it.copy(settings = loadedSettings) }
                if (!isQuickAutoUnlockPending && !_uiState.value.isQuickUnlocking) {
                    refreshPeriodicCheckFlag(loadedSettings)
                }
            }
        }

        // 2. Observe VaultSessionManager lock/unlock transitions (including auto-lock & screen-off)
        viewModelScope.launch {
            sessionManager.sessionState.collect { sessionState ->
                when (sessionState) {
                    VaultSessionState.UNINITIALIZED -> {
                        isQuickAutoUnlockPending = false
                        suppressNextAutoBiometric = false
                        _uiState.update {
                            it.copy(
                                scene = AppScene.ONBOARDING,
                                isQuickUnlocking = false,
                                vaultItems = emptyList(),
                                passkeys = emptyList(),
                                trashItems = emptyList(),
                                importPreview = null,
                                transferError = null,
                                activeSheet = null
                            )
                        }
                    }
                    VaultSessionState.LOCKED -> {
                        val deferToQuickUnlock = isQuickAutoUnlockPending ||
                            (!manuallyLockedInSession &&
                                !_uiState.value.settings.requireLaunchAuth &&
                                sessionManager.hasQuickUnlockEnrolled())
                        if (deferToQuickUnlock) {
                            val alreadyPending = isQuickAutoUnlockPending
                            isQuickAutoUnlockPending = true
                            // Wipe plaintext lists immediately while silently unlocking via quick-unlock key
                            _uiState.update {
                                it.copy(
                                    scene = AppScene.LOCK,
                                    isQuickUnlocking = true,
                                    isLockPolicyReady = false,
                                    vaultItems = emptyList(),
                                    passkeys = emptyList(),
                                    trashItems = emptyList(),
                                    importPreview = null,
                                    transferError = null,
                                    fabExpanded = false,
                                    activeSheet = null,
                                    biometricHardwareEnrolled = sessionManager.hasBiometricEnrolled()
                                )
                            }
                            if (!alreadyPending) {
                                viewModelScope.launch {
                                    attemptQuickAutoUnlock(_uiState.value.settings)
                                }
                            }
                        } else {
                            val shouldAutoPrompt = !suppressNextAutoBiometric
                            suppressNextAutoBiometric = false
                            // Immediately wipe plaintext lists from ViewModel memory upon lock
                            _uiState.update {
                                it.copy(
                                    scene = AppScene.LOCK,
                                    isQuickUnlocking = false,
                                    vaultItems = emptyList(),
                                    passkeys = emptyList(),
                                    trashItems = emptyList(),
                                    importPreview = null,
                                    transferError = null,
                                    fabExpanded = false,
                                    activeSheet = null,
                                    biometricHardwareEnrolled = sessionManager.hasBiometricEnrolled(),
                                    autoBiometricTriggerId = if (shouldAutoPrompt) {
                                        it.autoBiometricTriggerId + 1
                                    } else {
                                        it.autoBiometricTriggerId
                                    }
                                )
                            }
                            refreshPeriodicCheckFlag(_uiState.value.settings)
                        }
                    }
                    VaultSessionState.UNLOCKED -> {
                        isQuickAutoUnlockPending = false
                        suppressNextAutoBiometric = false
                        manuallyLockedInSession = false
                        val unlockedFromLock = _uiState.value.scene == AppScene.LOCK
                        val onboardingDone = unlockedFromLock || settingsStore.isOnboardingCompleted()
                        if (unlockedFromLock) {
                            runCatching { settingsStore.setOnboardingCompleted(true) }
                        }
                        _uiState.update {
                            it.copy(
                                scene = if (onboardingDone) AppScene.MAIN else AppScene.ONBOARDING,
                                isQuickUnlocking = false,
                                isVaultInitialized = true,
                                lockErrorMessage = null,
                                periodicMasterCheckRequired = false,
                                biometricHardwareEnrolled = sessionManager.hasBiometricEnrolled()
                            )
                        }
                        loadUnlockedVaultData()
                    }
                }
            }
        }

        // 3. Real-time 1s TOTP countdown ticker
        viewModelScope.launch {
            while (isActive) {
                delay(1000L)
                val now = System.currentTimeMillis() / 1000L
                _uiState.update { state ->
                    state.copy(
                        totpEpochSeconds = now,
                        totpRemainingSeconds = TotpEngine.remainingSeconds(now)
                    )
                }
            }
        }
    }

    private suspend fun attemptQuickAutoUnlock(settings: SecuritySettings) {
        isQuickAutoUnlockPending = true
        _uiState.update {
            it.copy(
                isQuickUnlocking = true,
                isLockPolicyReady = false
            )
        }
        val autoUnlocked = withContext(Dispatchers.Default) {
            sessionManager.tryAutoUnlockWithoutPrompt()
        }
        if (autoUnlocked) {
            isQuickAutoUnlockPending = false
            return
        }
        // Fallback cleanly to the normal lock screen if the device-bound quick-unlock key is unavailable
        isQuickAutoUnlockPending = false
        val shouldPrompt = !suppressNextAutoBiometric
        suppressNextAutoBiometric = false
        _uiState.update {
            it.copy(
                isQuickUnlocking = false,
                autoBiometricTriggerId = if (shouldPrompt) {
                    it.autoBiometricTriggerId + 1
                } else {
                    it.autoBiometricTriggerId
                }
            )
        }
        refreshPeriodicCheckFlag(settings)
    }

    private suspend fun refreshPeriodicCheckFlag(settings: SecuritySettings) {
        val checkState = settingsStore.getPeriodicMasterCheckState()
        val bootCount = DataStoreLocalSettingsStore.currentDeviceBootCount(appContext)
        val required = DataStoreLocalSettingsStore.shouldRequireMasterPasswordCheck(
            settings = settings,
            checkState = checkState,
            nowMillis = System.currentTimeMillis(),
            currentBootCount = bootCount
        )
        _uiState.update {
            it.copy(
                isLockPolicyReady = true,
                periodicMasterCheckRequired = required,
                lockErrorMessage = if (required && it.scene == AppScene.LOCK && it.lockErrorMessage == null) {
                    "为防止遗忘，请重新输入主密码进行确认"
                } else {
                    it.lockErrorMessage
                }
            )
        }
    }

    private fun loadUnlockedVaultData() {
        viewModelScope.launch {
            // Load active vault items first so an auxiliary query can never blank out the vault
            val activeResult = runCatching { repository.getActiveItems() }
                .recoverCatching {
                    delay(120L)
                    repository.getActiveItems()
                }

            activeResult.onSuccess { active ->
                _uiState.update { it.copy(vaultItems = active) }
            }.onFailure { err ->
                showMessage("读取凭证库失败：${err.message.orEmpty()}")
            }

            // Load passkeys independently
            runCatching { passkeyRepository.getAllPasskeys() }
                .onSuccess { passkeys ->
                    _uiState.update { it.copy(passkeys = passkeys) }
                }

            // Purge expired trash & load trash independently
            runCatching { repository.purgeExpiredTrash() }
            runCatching { repository.getTrashItems() }
                .onSuccess { trash ->
                    _uiState.update { it.copy(trashItems = trash) }
                }
        }
    }

    // ---- Onboarding & Authentication ----

    fun initializeVaultWithMasterPassword(
        rawPassword: String,
        onInitialized: () -> Unit
    ) {
        if (rawPassword.length < 8) {
            showMessage("主密码至少需要 8 位字符")
            return
        }
        _uiState.update { it.copy(isAuthBusy = true) }
        viewModelScope.launch {
            val chars = rawPassword.toCharArray()
            val result = withContext(Dispatchers.Default) {
                runCatching {
                    sessionManager.initializeAndUnlock(chars)
                }.also {
                    MemoryWiper.wipe(chars)
                }
            }
            _uiState.update { it.copy(isAuthBusy = false) }
            result.onSuccess {
                val bootCount = DataStoreLocalSettingsStore.currentDeviceBootCount(appContext)
                settingsStore.recordMasterPasswordVerified(System.currentTimeMillis(), bootCount)
                onInitialized()
            }.onFailure { err ->
                showMessage("初始化加密库失败：${err.message.orEmpty()}")
            }
        }
    }

    fun finishOnboarding(openImportAfter: Boolean = false) {
        viewModelScope.launch {
            settingsStore.setOnboardingCompleted(true)
            _uiState.update {
                it.copy(
                    scene = if (sessionManager.isUnlocked) AppScene.MAIN else AppScene.LOCK,
                    activeSheet = if (openImportAfter && sessionManager.isUnlocked) {
                        ActiveSheet.ImportExport(initialTab = 1)
                    } else {
                        null
                    }
                )
            }
            if (sessionManager.isUnlocked) {
                loadUnlockedVaultData()
            }
        }
    }

    fun unlockWithMasterPassword(rawPassword: String) {
        if (rawPassword.isEmpty()) {
            _uiState.update { it.copy(lockErrorMessage = "请输入主密码") }
            return
        }
        _uiState.update { it.copy(isAuthBusy = true, lockErrorMessage = null) }
        viewModelScope.launch {
            val chars = rawPassword.toCharArray()
            val result = withContext(Dispatchers.Default) {
                runCatching {
                    sessionManager.unlockWithMasterPassword(chars)
                }.also {
                    MemoryWiper.wipe(chars)
                }
            }
            _uiState.update { it.copy(isAuthBusy = false) }
            result.onSuccess {
                val bootCount = DataStoreLocalSettingsStore.currentDeviceBootCount(appContext)
                settingsStore.recordMasterPasswordVerified(System.currentTimeMillis(), bootCount)
                settingsStore.setOnboardingCompleted(true)
            }.onFailure { err ->
                val message = if (err is InvalidMasterPasswordException) {
                    "主密码错误，请重新输入"
                } else {
                    "解锁失败：${err.message.orEmpty()}"
                }
                _uiState.update { it.copy(lockErrorMessage = message) }
            }
        }
    }

    fun prepareBiometricUnlockCipher(): Cipher = sessionManager.prepareBiometricUnlockCipher()

    fun unlockWithBiometric(authenticatedCipher: Cipher) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.Default) {
                runCatching { sessionManager.unlockWithBiometric(authenticatedCipher) }
            }
            result.onSuccess {
                settingsStore.setOnboardingCompleted(true)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(lockErrorMessage = err.message ?: "生物识别解锁失败，请使用主密码")
                }
            }
        }
    }

    fun onBiometricKeyInvalidated(reason: String) {
        viewModelScope.launch {
            val committed = runCatching {
                settingsStore.update {
                    it.copy(
                        biometricEnabled = false,
                        periodicMasterCheck = false
                    )
                }
            }.getOrNull()
            _uiState.update {
                it.copy(
                    settings = committed ?: it.settings.copy(
                        biometricEnabled = false,
                        periodicMasterCheck = false
                    ),
                    biometricHardwareEnrolled = false,
                    lockErrorMessage = reason
                )
            }
        }
    }

    fun prepareBiometricEnrollCipher(): Cipher = sessionManager.prepareBiometricEnrollCipher()

    fun completeBiometricEnroll(authenticatedCipher: Cipher) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.Default) {
                runCatching { sessionManager.finishBiometricEnroll(authenticatedCipher) }
            }
            result.onSuccess {
                val committed = settingsStore.update { it.copy(biometricEnabled = true) }
                _uiState.update { it.copy(settings = committed, biometricHardwareEnrolled = true) }
                showMessage("已开启生物识别解锁")
            }.onFailure { err ->
                showMessage("开启生物识别失败：${err.message.orEmpty()}")
            }
        }
    }

    fun disableBiometric() {
        viewModelScope.launch {
            sessionManager.disableBiometric()
            val committed = settingsStore.update {
                it.copy(
                    biometricEnabled = false,
                    periodicMasterCheck = false
                )
            }
            _uiState.update { it.copy(settings = committed, biometricHardwareEnrolled = false) }
            showMessage("已关闭生物识别解锁")
        }
    }

    fun changeMasterPassword(currentRaw: String, newRaw: String) {
        if (currentRaw.isEmpty()) {
            showMessage("请输入当前主密码")
            return
        }
        if (newRaw.length < 8) {
            showMessage("新主密码至少需要 8 位字符")
            return
        }
        _uiState.update { it.copy(isAuthBusy = true) }
        viewModelScope.launch {
            val currentChars = currentRaw.toCharArray()
            val newChars = newRaw.toCharArray()
            val result = withContext(Dispatchers.Default) {
                runCatching {
                    sessionManager.changeMasterPassword(currentChars, newChars)
                }.also {
                    MemoryWiper.wipe(currentChars)
                    MemoryWiper.wipe(newChars)
                }
            }
            _uiState.update { it.copy(isAuthBusy = false) }
            result.onSuccess {
                val bootCount = DataStoreLocalSettingsStore.currentDeviceBootCount(appContext)
                settingsStore.recordMasterPasswordVerified(System.currentTimeMillis(), bootCount)
                closeSheet()
                showMessage("主密码已修改")
            }.onFailure { err ->
                val msg = if (err is InvalidMasterPasswordException) {
                    "当前主密码错误"
                } else {
                    "修改主密码失败：${err.message.orEmpty()}"
                }
                showMessage(msg)
            }
        }
    }

    fun lockVault() {
        isQuickAutoUnlockPending = false
        suppressNextAutoBiometric = true
        manuallyLockedInSession = true
        sessionManager.lock()
    }

    fun onReturnedToForeground() {
        val state = _uiState.value
        if (state.scene == AppScene.LOCK) {
            if (state.isQuickUnlocking || isQuickAutoUnlockPending) return
            if (!manuallyLockedInSession &&
                !state.settings.requireLaunchAuth &&
                sessionManager.hasQuickUnlockEnrolled()
            ) {
                viewModelScope.launch {
                    attemptQuickAutoUnlock(state.settings)
                }
                return
            }
            _uiState.update { it.copy(autoBiometricTriggerId = it.autoBiometricTriggerId + 1) }
        }
    }

    fun prepareForExternalPicker() {
        autoLockController.suppressAutoLockForExternalPicker()
    }

    // ---- Navigation & UI state ----

    fun selectTab(tab: MainTab) {
        _uiState.update { it.copy(activeTab = tab, fabExpanded = false) }
    }

    fun setFabExpanded(expanded: Boolean) {
        _uiState.update { it.copy(fabExpanded = expanded) }
    }

    fun openSheet(sheet: ActiveSheet) {
        _uiState.update {
            val refreshedPreview = if (sheet is ActiveSheet.Create || sheet is ActiveSheet.Generator) {
                PasswordGenerator.generate(it.genConfig)
            } else {
                it.genPreview
            }
            it.copy(
                activeSheet = sheet,
                fabExpanded = false,
                transferError = null,
                genPreview = refreshedPreview,
                importPreview = if (sheet is ActiveSheet.ImportExport) it.importPreview else null
            )
        }
    }

    fun closeSheet() {
        _uiState.update {
            it.copy(
                activeSheet = null,
                importPreview = null,
                transferError = null,
                sensitiveAuthError = null,
                isSensitiveAuthBusy = false
            )
        }
    }

    fun updateVaultSearch(query: String) {
        _uiState.update { it.copy(vaultSearchQuery = query) }
    }

    fun updateVaultFilter(filterKey: String) {
        _uiState.update { it.copy(vaultFilterKey = filterKey) }
    }

    fun updateAuthSearch(query: String) {
        _uiState.update { it.copy(authSearchQuery = query) }
    }

    fun matchesSearch(item: VaultItem, query: String): Boolean =
        repository.matchesSearch(item, query)

    // ---- Settings Persistence ----

    fun setThemeMode(mode: AppThemeMode) {
        updateSettings { it.copy(themeMode = mode) }
    }

    fun toggleRequireLaunchAuth() {
        val current = _uiState.value.settings
        if (current.requireLaunchAuth) {
            requestSensitiveAction(PendingSensitiveAction.DisableLaunchAuth)
        } else {
            viewModelScope.launch {
                withContext(Dispatchers.Default) {
                    sessionManager.disableQuickUnlock()
                }
                val committed = settingsStore.update { it.copy(requireLaunchAuth = true) }
                _uiState.update { it.copy(settings = committed) }
                showMessage("已开启进入软件时验证")
            }
        }
    }

    fun requestTotpQrExport(itemId: String) {
        requestSensitiveAction(PendingSensitiveAction.ExportTotpQr(itemId))
    }

    private fun requestSensitiveAction(action: PendingSensitiveAction) {
        _uiState.update {
            it.copy(
                activeSheet = ActiveSheet.VerifyIdentity(action),
                isSensitiveAuthBusy = false,
                sensitiveAuthError = null
            )
        }
    }

    fun onSensitiveBiometricError(message: String) {
        _uiState.update { it.copy(sensitiveAuthError = message) }
    }

    fun verifySensitiveActionWithPassword(rawPassword: String) {
        val sheet = _uiState.value.activeSheet as? ActiveSheet.VerifyIdentity ?: return
        if (rawPassword.isEmpty()) {
            _uiState.update { it.copy(sensitiveAuthError = "请输入主密码") }
            return
        }
        _uiState.update { it.copy(isSensitiveAuthBusy = true, sensitiveAuthError = null) }
        viewModelScope.launch {
            val chars = rawPassword.toCharArray()
            val verified = withContext(Dispatchers.Default) {
                try {
                    sessionManager.verifyMasterPassword(chars)
                } finally {
                    MemoryWiper.wipe(chars)
                }
            }
            _uiState.update { it.copy(isSensitiveAuthBusy = false) }
            if (verified) {
                val bootCount = DataStoreLocalSettingsStore.currentDeviceBootCount(appContext)
                settingsStore.recordMasterPasswordVerified(System.currentTimeMillis(), bootCount)
                executeVerifiedSensitiveAction(sheet.action)
            } else {
                _uiState.update { it.copy(sensitiveAuthError = "主密码错误，请重试") }
            }
        }
    }

    fun completeSensitiveActionWithBiometric(authenticatedCipher: Cipher) {
        val sheet = _uiState.value.activeSheet as? ActiveSheet.VerifyIdentity ?: return
        _uiState.update { it.copy(isSensitiveAuthBusy = true, sensitiveAuthError = null) }
        viewModelScope.launch {
            val result = withContext(Dispatchers.Default) {
                runCatching { sessionManager.verifyBiometricCipher(authenticatedCipher) }
            }
            _uiState.update { it.copy(isSensitiveAuthBusy = false) }
            result.onSuccess {
                executeVerifiedSensitiveAction(sheet.action)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(sensitiveAuthError = err.message ?: "生物识别验证失败，请输入主密码确认")
                }
            }
        }
    }

    private suspend fun executeVerifiedSensitiveAction(action: PendingSensitiveAction) {
        when (action) {
            PendingSensitiveAction.DisableLaunchAuth -> {
                val enabled = withContext(Dispatchers.Default) {
                    runCatching { sessionManager.enableQuickUnlock() }
                }
                enabled.onSuccess {
                    val committed = settingsStore.update { it.copy(requireLaunchAuth = false) }
                    _uiState.update {
                        it.copy(
                            settings = committed,
                            activeSheet = null,
                            sensitiveAuthError = null
                        )
                    }
                    showMessage("已关闭进入软件时验证（自动填充与敏感导出仍需验证）")
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(sensitiveAuthError = "保存设置失败：${err.message.orEmpty()}")
                    }
                }
            }

            is PendingSensitiveAction.ExportTotpQr -> {
                _uiState.update {
                    it.copy(
                        activeSheet = ActiveSheet.TotpQrExport(action.itemId),
                        sensitiveAuthError = null
                    )
                }
            }
        }
    }

    fun exportTotpQrPngToUri(uri: Uri, item: VaultItem) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val otpUri = OfflineQrGenerator.buildExportOtpAuthUri(item)
                    val pngBytes = OfflineQrGenerator.renderExportCardPngBytes(
                        payload = otpUri,
                        title = item.title,
                        accountName = item.username
                    )
                    val out = appContext.contentResolver.openOutputStream(uri, "wt")
                        ?: appContext.contentResolver.openOutputStream(uri)
                        ?: throw IllegalStateException("无法写入所选位置")
                    out.use { stream ->
                        stream.write(pngBytes)
                        stream.flush()
                    }
                }
            }
            result.onSuccess {
                showMessage("已保存「${item.title}」验证器二维码图片，迁移后建议及时删除")
            }.onFailure { err ->
                showMessage("保存二维码图片失败：${err.message.orEmpty()}")
            }
        }
    }

    fun openAutoLockPickerIfEnabled() {
        if (!_uiState.value.settings.requireLaunchAuth) {
            showMessage("已关闭进入软件时验证，自动锁定暂不生效")
            return
        }
        openSheet(ActiveSheet.AutoLockPicker)
    }

    fun togglePeriodicMasterCheck() {
        val current = _uiState.value.settings
        if (!current.biometricEnabled) {
            showMessage("请先开启生物识别解锁")
            return
        }
        updateSettings { it.copy(periodicMasterCheck = !it.periodicMasterCheck) }
    }

    fun setAutoLock(option: AutoLockOption) {
        updateSettings { it.copy(autoLockOption = option) }
        closeSheet()
        showMessage("自动锁定已设为 ${option.label}")
    }

    fun toggleFlagSecure() {
        updateSettings { it.copy(flagSecureEnabled = !it.flagSecureEnabled) }
    }

    fun setClipboardClear(option: ClipboardClearOption) {
        updateSettings { it.copy(clipboardClearOption = option) }
        closeSheet()
        showMessage("剪贴板清空已设为 ${option.label}")
    }

    private fun updateSettings(transform: (SecuritySettings) -> SecuritySettings) {
        val optimistic = transform(_uiState.value.settings)
        _uiState.update { it.copy(settings = optimistic) }
        viewModelScope.launch {
            val committed = settingsStore.update(transform)
            _uiState.update { it.copy(settings = committed) }
        }
    }

    // ---- Sensitive Clipboard ----

    fun copySensitive(label: String, value: String, isTotp: Boolean, totpSecret: String? = null) {
        val clearOption = _uiState.value.settings.clipboardClearOption
        if (isTotp && !totpSecret.isNullOrBlank()) {
            val totpResult = runCatching {
                TotpEngine.generateCodeForClipboard(totpSecret)
            }.getOrNull()
            if (totpResult != null) {
                clipboardSecurityManager.copySensitive(label, totpResult.rawDigits, clearOption)
                val toast = when {
                    totpResult.usedNextCycle -> "验证码即将刷新，已复制下一组验证码"
                    clearOption.seconds > 0 -> "已复制$label，${clearOption.seconds} 秒后清空"
                    else -> "已复制$label"
                }
                showMessage(toast)
                return
            }
        }
        val clean = if (isTotp) value.replace(" ", "") else value
        clipboardSecurityManager.copySensitive(label, clean, clearOption)
        val toast = if (clearOption.seconds > 0) {
            "已复制$label，${clearOption.seconds} 秒后清空"
        } else {
            "已复制$label"
        }
        showMessage(toast)
    }

    // ---- Vault CRUD (SQLCipher) ----

    fun toggleStar(itemId: String) {
        viewModelScope.launch {
            runCatching { repository.toggleStar(itemId) }
                .onSuccess { loadUnlockedVaultData() }
        }
    }

    fun saveVaultItem(draft: VaultItemDraft) {
        if (draft.totpSecret.isNotBlank() && !TotpEngine.isValidSecretOrUri(draft.totpSecret)) {
            showMessage("两步验证密钥格式无效，请检查后重试")
            return
        }
        viewModelScope.launch {
            runCatching {
                repository.saveItem(draft)
            }.onSuccess { saved ->
                closeSheet()
                loadUnlockedVaultData()
                val verb = if (draft.id == null) "已保存" else "已更新"
                showMessage("$verb「${saved.title}」")
            }.onFailure { err ->
                showMessage("保存失败：${err.message.orEmpty()}")
            }
        }
    }

    fun moveToTrash(itemId: String) {
        viewModelScope.launch {
            runCatching { repository.moveToTrash(itemId) }
                .onSuccess {
                    closeSheet()
                    loadUnlockedVaultData()
                    showMessage("已移入回收站（保留 30 天）")
                }
        }
    }

    fun restoreFromTrash(itemId: String) {
        val title = _uiState.value.trashItems.find { it.id == itemId }?.title.orEmpty()
        viewModelScope.launch {
            runCatching { repository.restoreFromTrash(itemId) }
                .onSuccess {
                    loadUnlockedVaultData()
                    showMessage("已还原「$title」")
                }
        }
    }

    fun deletePermanently(itemId: String) {
        val title = _uiState.value.trashItems.find { it.id == itemId }?.title.orEmpty()
        viewModelScope.launch {
            runCatching { repository.deletePermanently(itemId) }
                .onSuccess {
                    loadUnlockedVaultData()
                    showMessage("已永久删除「$title」")
                }
        }
    }

    fun batchDeleteVaultSelection(vaultItemIds: Set<String>, passkeyIds: Set<String>) {
        if (vaultItemIds.isEmpty() && passkeyIds.isEmpty()) return
        viewModelScope.launch {
            runCatching {
                if (vaultItemIds.isNotEmpty()) {
                    repository.moveItemsToTrash(vaultItemIds.toList())
                }
                if (passkeyIds.isNotEmpty()) {
                    passkeyRepository.deletePasskeys(passkeyIds.toList())
                }
            }.onSuccess {
                loadUnlockedVaultData()
                val msg = buildString {
                    if (vaultItemIds.isNotEmpty()) append("已将 ${vaultItemIds.size} 条凭证移入回收站")
                    if (passkeyIds.isNotEmpty()) {
                        if (isNotEmpty()) append("，")
                        append("已永久删除 ${passkeyIds.size} 个通行密钥")
                    }
                }
                showMessage(msg)
            }.onFailure { err ->
                showMessage("批量删除失败：${err.message.orEmpty()}")
            }
        }
    }

    fun batchDeleteAuthenticatorSelection(itemIds: Set<String>) {
        if (itemIds.isEmpty()) return
        val currentItems = _uiState.value.vaultItems.filter { it.id in itemIds }
        val standaloneIds = currentItems.filter { it.type == VaultItemType.TOTP }.map { it.id }
        val loginBoundIds = currentItems.filter { it.type != VaultItemType.TOTP }.map { it.id }
        viewModelScope.launch {
            runCatching {
                if (standaloneIds.isNotEmpty()) {
                    repository.moveItemsToTrash(standaloneIds)
                }
                if (loginBoundIds.isNotEmpty()) {
                    repository.removeTotpFromItems(loginBoundIds)
                }
            }.onSuccess {
                loadUnlockedVaultData()
                val msg = buildString {
                    if (standaloneIds.isNotEmpty()) append("已将 ${standaloneIds.size} 个验证器移入回收站")
                    if (loginBoundIds.isNotEmpty()) {
                        if (isNotEmpty()) append("，")
                        append("已为 ${loginBoundIds.size} 个账号移除两步验证")
                    }
                }
                showMessage(msg)
            }.onFailure { err ->
                showMessage("批量删除失败：${err.message.orEmpty()}")
            }
        }
    }

    fun batchRestoreTrash(itemIds: Set<String>) {
        if (itemIds.isEmpty()) return
        viewModelScope.launch {
            runCatching { repository.restoreItemsFromTrash(itemIds.toList()) }
                .onSuccess {
                    loadUnlockedVaultData()
                    showMessage("已还原 ${itemIds.size} 条凭证")
                }
                .onFailure { err ->
                    showMessage("批量还原失败：${err.message.orEmpty()}")
                }
        }
    }

    fun batchDeleteTrashPermanently(itemIds: Set<String>) {
        if (itemIds.isEmpty()) return
        viewModelScope.launch {
            runCatching { repository.deleteItemsPermanently(itemIds.toList()) }
                .onSuccess {
                    loadUnlockedVaultData()
                    showMessage("已永久删除 ${itemIds.size} 条凭证")
                }
                .onFailure { err ->
                    showMessage("批量删除失败：${err.message.orEmpty()}")
                }
        }
    }

    // ---- Offline QR Scan & Gallery Decode ----

    fun handleQrPayload(rawPayload: String) {
        val trimmed = rawPayload.trim()
        if (trimmed.isEmpty()) return

        if (trimmed.startsWith("otpauth-migration://", ignoreCase = true)) {
            viewModelScope.launch {
                val previewResult = transferManager.previewGoogleAuthUri(trimmed)
                previewResult.onSuccess { preview ->
                    _uiState.update {
                        it.copy(
                            importPreview = preview,
                            activeSheet = ActiveSheet.ImportExport(initialTab = 1)
                        )
                    }
                    showMessage("已识别 Google 验证器迁移码，共 ${preview.totpCount} 项")
                }.onFailure { err ->
                    showMessage("解析迁移二维码失败：${err.message.orEmpty()}")
                }
            }
            return
        }

        if (trimmed.startsWith("otpauth://", ignoreCase = true)) {
            val parsed = runCatching { TotpEngine.parse(trimmed) }.getOrNull()
            if (parsed == null) {
                showMessage("无法识别该验证器二维码")
                return
            }
            val title = parsed.issuer.ifBlank { parsed.accountName.ifBlank { "新建验证器" } }
            saveVaultItem(
                VaultItemDraft(
                    type = VaultItemType.TOTP,
                    title = title,
                    username = parsed.accountName,
                    totpSecret = trimmed,
                    tags = listOf("验证器")
                )
            )
            return
        }

        if (TotpEngine.isValidSecretOrUri(trimmed)) {
            openSheet(ActiveSheet.Create(VaultItemType.TOTP, prefillTotp = trimmed))
            showMessage("已识别验证器密钥，请补充标题保存")
        } else {
            showMessage("未识别到有效的 2FA 验证器二维码")
        }
    }

    fun decodeQrFromGalleryUri(uri: Uri) {
        viewModelScope.launch {
            val decoded = withContext(Dispatchers.IO) {
                OfflineQrDecoder.decodeFromUri(appContext, uri)
            }
            if (decoded != null) {
                handleQrPayload(decoded)
            } else {
                showMessage("图片中未识别到有效二维码")
            }
        }
    }

    // ---- Backup, Export & Migration (SAF) ----

    fun exportEncryptedBackupToUri(uri: Uri, rawBackupPassword: String) {
        if (rawBackupPassword.isEmpty()) {
            _uiState.update { it.copy(transferError = "请输入加密备份密码") }
            return
        }
        _uiState.update { it.copy(transferBusy = true, transferError = null) }
        viewModelScope.launch {
            val chars = rawBackupPassword.toCharArray()
            val result = withContext(Dispatchers.IO) {
                try {
                    runCatching {
                        val out = appContext.contentResolver.openOutputStream(uri, "wt")
                            ?: appContext.contentResolver.openOutputStream(uri)
                            ?: throw IllegalStateException("无法写入所选文件位置")
                        transferManager.exportEncrypted(out, chars).getOrThrow()
                    }
                } finally {
                    MemoryWiper.wipe(chars)
                }
            }
            _uiState.update { it.copy(transferBusy = false) }
            result.onSuccess { count ->
                closeSheet()
                showMessage("已导出加密备份（共 $count 条记录）")
            }.onFailure { err ->
                val msg = "导出失败：${err.message.orEmpty()}"
                _uiState.update { it.copy(transferError = msg) }
                showMessage(msg)
            }
        }
    }

    fun exportPlaintextToUri(
        uri: Uri,
        format: PlaintextExportFormat,
        rawMasterPassword: String
    ) {
        if (rawMasterPassword.isEmpty()) {
            _uiState.update { it.copy(transferError = "请先输入主密码进行二次验证") }
            return
        }
        _uiState.update { it.copy(transferBusy = true, transferError = null) }
        viewModelScope.launch {
            val chars = rawMasterPassword.toCharArray()
            val result = withContext(Dispatchers.IO) {
                try {
                    runCatching {
                        val out = appContext.contentResolver.openOutputStream(uri, "wt")
                            ?: appContext.contentResolver.openOutputStream(uri)
                            ?: throw IllegalStateException("无法写入所选文件位置")
                        transferManager.exportPlaintext(out, format, chars).getOrThrow()
                    }
                } finally {
                    MemoryWiper.wipe(chars)
                }
            }
            _uiState.update { it.copy(transferBusy = false) }
            result.onSuccess { count ->
                closeSheet()
                showMessage("已导出明文 ${format.extension.uppercase()}（共 $count 条），迁移后请及时删除")
            }.onFailure { err ->
                val msg = err.message ?: "明文导出失败"
                _uiState.update { it.copy(transferError = msg) }
                showMessage(msg)
            }
        }
    }

    fun previewImportFromUri(
        uri: Uri,
        format: ImportSourceFormat,
        rawBackupPassword: String = ""
    ) {
        _uiState.update { it.copy(transferBusy = true, transferError = null) }
        viewModelScope.launch {
            val chars = rawBackupPassword.takeIf { it.isNotEmpty() }?.toCharArray()
            val result = withContext(Dispatchers.IO) {
                try {
                    runCatching {
                        val input = appContext.contentResolver.openInputStream(uri)
                            ?: throw IllegalStateException("无法读取所选文件，请重新选择")
                        transferManager.previewImport(format, input, chars).getOrThrow()
                    }
                } finally {
                    MemoryWiper.wipe(chars)
                }
            }
            _uiState.update { it.copy(transferBusy = false) }
            result.onSuccess { preview ->
                _uiState.update {
                    it.copy(
                        importPreview = preview,
                        transferError = if (preview.totalCount == 0) {
                            "文件中未解析到可导入的凭证记录"
                        } else {
                            null
                        }
                    )
                }
            }.onFailure { err ->
                val msg = err.message ?: "解析导入文件失败"
                _uiState.update { it.copy(importPreview = null, transferError = msg) }
                showMessage(msg)
            }
        }
    }

    fun clearImportPreview() {
        _uiState.update { it.copy(importPreview = null, transferError = null) }
    }

    fun clearTransferError() {
        _uiState.update { it.copy(transferError = null) }
    }

    fun commitImport(strategy: DuplicateStrategy) {
        val preview = _uiState.value.importPreview ?: run {
            _uiState.update { it.copy(transferError = "请先选择并解析要导入的文件") }
            return
        }
        _uiState.update { it.copy(transferBusy = true, transferError = null) }
        viewModelScope.launch {
            val result = transferManager.commitImport(preview, strategy)
            _uiState.update { it.copy(transferBusy = false) }
            result.onSuccess { imported ->
                closeSheet()
                loadUnlockedVaultData()
                showMessage("导入完成，写入 $imported 条记录")
            }.onFailure { err ->
                val msg = "导入失败，现有数据未受影响：${err.message.orEmpty()}"
                _uiState.update { it.copy(transferError = msg) }
                showMessage(msg)
            }
        }
    }

    // ---- Password Generator ----

    fun updateGeneratorConfig(transform: (PasswordGenConfig) -> PasswordGenConfig) {
        _uiState.update { state ->
            val updated = transform(state.genConfig)
            state.copy(
                genConfig = updated,
                genPreview = PasswordGenerator.generate(updated)
            )
        }
    }

    fun updateGeneratorPreview(rawValue: String) {
        _uiState.update { state ->
            state.copy(genPreview = rawValue.replace("\n", "").replace("\r", ""))
        }
    }

    fun regeneratePassword() {
        _uiState.update { state ->
            state.copy(genPreview = PasswordGenerator.generate(state.genConfig))
        }
    }

    // ---- Local Passkeys ----

    fun createLocalPasskey(rpId: String, rpName: String, userName: String) {
        viewModelScope.launch {
            runCatching {
                passkeyRepository.createLocalPasskey(rpId = rpId, rpName = rpName, userName = userName)
            }.onSuccess { created ->
                closeSheet()
                loadUnlockedVaultData()
                showMessage("已保存「${created.rpName}」通行密钥")
            }.onFailure { err ->
                showMessage("保存失败：${err.message.orEmpty()}")
            }
        }
    }

    fun deletePasskey(credentialId: String) {
        val target = _uiState.value.passkeys.find { it.credentialId == credentialId }
        viewModelScope.launch {
            runCatching {
                passkeyRepository.deletePasskey(credentialId)
            }.onSuccess {
                closeSheet()
                loadUnlockedVaultData()
                showMessage("已删除「${target?.rpName ?: "通行密钥"}」")
            }.onFailure { err ->
                showMessage("删除失败：${err.message.orEmpty()}")
            }
        }
    }

    fun showMessage(message: String) {
        val eventId = ++nextSnackbarEventId
        _uiState.update { it.copy(snackbarEvent = SnackbarEvent(eventId, message)) }
    }

    fun clearMessage(eventId: Long) {
        _uiState.update { state ->
            if (state.snackbarEvent?.id == eventId) {
                state.copy(snackbarEvent = null)
            } else {
                state
            }
        }
    }
}
