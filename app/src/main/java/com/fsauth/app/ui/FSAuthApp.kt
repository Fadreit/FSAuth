package com.fsauth.app.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fsauth.app.domain.model.VaultItemType
import com.fsauth.app.ui.authenticator.AuthenticatorScreen
import com.fsauth.app.ui.authenticator.QrScanSheet
import com.fsauth.app.ui.authenticator.TotpQrExportSheet
import com.fsauth.app.ui.components.FSAuthHeroLogo
import com.fsauth.app.ui.components.FSAuthSnackbarHost
import com.fsauth.app.ui.components.LocalFSAuthSnackbarHostState
import com.fsauth.app.ui.components.VerifyIdentitySheet
import com.fsauth.app.ui.lock.LockScreen
import com.fsauth.app.ui.onboarding.OnboardingScreen
import com.fsauth.app.ui.settings.AboutFSAuthSheet
import com.fsauth.app.ui.settings.AutoLockPickerSheet
import com.fsauth.app.ui.settings.AutofillGuideSheet
import com.fsauth.app.ui.settings.BackupImportSheet
import com.fsauth.app.ui.settings.ChangeMasterPasswordSheet
import com.fsauth.app.ui.settings.CheckUpdateSheet
import com.fsauth.app.ui.settings.ClipboardPickerSheet
import com.fsauth.app.ui.settings.PlaintextExportSheet
import com.fsauth.app.ui.settings.SettingsScreen
import com.fsauth.app.ui.theme.FSAuthTheme
import com.fsauth.app.ui.vault.CreateLocalPasskeySheet
import com.fsauth.app.ui.vault.PasskeyDetailSheet
import com.fsauth.app.ui.vault.PasswordGeneratorSheet
import com.fsauth.app.ui.vault.TrashSheet
import com.fsauth.app.ui.vault.VaultDetailSheet
import com.fsauth.app.ui.vault.VaultEditSheet
import com.fsauth.app.ui.vault.VaultScreen

private const val GITHUB_REPO_URL = "https://github.com/Fadreit/FSAuth"
private const val GITHUB_RELEASES_URL = "https://github.com/Fadreit/FSAuth/releases"

@Composable
fun FSAuthApp(
    viewModel: FSAuthViewModel,
    onFlagSecureChanged: (Boolean) -> Unit,
    onRequestBiometricUnlock: () -> Unit,
    onCancelBiometricUnlock: () -> Unit = {},
    onRequestBiometricEnroll: () -> Unit,
    onRequestBiometricVerify: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.settings.flagSecureEnabled) {
        onFlagSecureChanged(state.settings.flagSecureEnabled)
    }

    LaunchedEffect(state.scene, state.isQuickUnlocking) {
        if (state.scene != AppScene.LOCK || state.isQuickUnlocking) {
            onCancelBiometricUnlock()
        }
    }

    LaunchedEffect(state.snackbarEvent?.id) {
        val event = state.snackbarEvent ?: return@LaunchedEffect
        snackbarHostState.currentSnackbarData?.dismiss()
        snackbarHostState.showSnackbar(
            message = event.message,
            duration = SnackbarDuration.Short
        )
        viewModel.clearMessage(event.id)
    }

    fun openExternalUrl(url: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            viewModel.showMessage("无法打开链接：$url")
        }
    }

    FSAuthTheme(themeMode = state.settings.themeMode) {
        val colors = FSAuthTheme.colors

        CompositionLocalProvider(LocalFSAuthSnackbarHostState provides snackbarHostState) {
            Scaffold(
                containerColor = colors.bgPage,
                snackbarHost = {
                    if (state.activeSheet == null) {
                        FSAuthSnackbarHost(hostState = snackbarHostState)
                    }
                },
                bottomBar = {
                if (state.scene == AppScene.MAIN) {
                    FSAuthBottomNavigationBar(
                        activeTab = state.activeTab,
                        onSelectTab = viewModel::selectTab
                    )
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.bgPage)
                    .statusBarsPadding()
                    .padding(bottom = innerPadding.calculateBottomPadding())
            ) {
                when (state.scene) {
                    AppScene.ONBOARDING -> OnboardingScreen(
                        isVaultInitialized = state.isVaultInitialized,
                        isBusy = state.isAuthBusy,
                        onCreateMasterPassword = { pwd, onSuccess ->
                            viewModel.initializeVaultWithMasterPassword(pwd, onSuccess)
                        },
                        onFinish = { viewModel.finishOnboarding(openImportAfter = false) },
                        onFinishAndImport = { viewModel.finishOnboarding(openImportAfter = true) },
                        onShowMessage = viewModel::showMessage
                    )

                    AppScene.LOCK -> {
                        if (state.isQuickUnlocking) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(colors.bgPage),
                                contentAlignment = Alignment.Center
                            ) {
                                FSAuthHeroLogo(emblemHeight = 64.dp, wordmarkSize = 24.sp)
                            }
                        } else {
                            val canUseBiometric = state.isLockPolicyReady &&
                                state.settings.biometricEnabled &&
                                state.biometricHardwareEnrolled &&
                                !state.periodicMasterCheckRequired
                            LockScreen(
                                biometricEnabled = canUseBiometric,
                                errorMessage = state.lockErrorMessage,
                                isUnlocking = state.isAuthBusy,
                                autoTriggerBiometricKey = state.autoBiometricTriggerId,
                                onUnlockWithPassword = viewModel::unlockWithMasterPassword,
                                onUnlockWithBiometric = onRequestBiometricUnlock
                            )
                        }
                    }

                    AppScene.MAIN -> when (state.activeTab) {
                        MainTab.VAULT -> VaultScreen(
                            items = state.vaultItems,
                            passkeys = state.passkeys,
                            searchQuery = state.vaultSearchQuery,
                            activeFilterKey = state.vaultFilterKey,
                            fabExpanded = state.fabExpanded,
                            totpEpochSeconds = state.totpEpochSeconds,
                            matchesSearch = viewModel::matchesSearch,
                            onSearchChange = viewModel::updateVaultSearch,
                            onFilterChange = viewModel::updateVaultFilter,
                            onFabExpandedChange = viewModel::setFabExpanded,
                            onOpenGenerator = { viewModel.openSheet(ActiveSheet.Generator) },
                            onLock = viewModel::lockVault,
                            onItemClick = { item -> viewModel.openSheet(ActiveSheet.Detail(item.id)) },
                            onPasskeyClick = { pk -> viewModel.openSheet(ActiveSheet.PasskeyDetail(pk.credentialId)) },
                            onQuickCopy = viewModel::copySensitive,
                            onCreateLogin = { viewModel.openSheet(ActiveSheet.Create(VaultItemType.LOGIN)) },
                            onScanQr = { viewModel.openSheet(ActiveSheet.QrScan) },
                            onCreatePasskey = { viewModel.openSheet(ActiveSheet.CreatePasskey) },
                            onCreateNote = { viewModel.openSheet(ActiveSheet.Create(VaultItemType.NOTE)) },
                            onBatchDelete = viewModel::batchDeleteVaultSelection
                        )

                        MainTab.AUTHENTICATOR -> AuthenticatorScreen(
                            items = state.vaultItems,
                            searchQuery = state.authSearchQuery,
                            fabExpanded = state.fabExpanded,
                            totpEpochSeconds = state.totpEpochSeconds,
                            totpRemainingSeconds = state.totpRemainingSeconds,
                            matchesSearch = viewModel::matchesSearch,
                            onSearchChange = viewModel::updateAuthSearch,
                            onFabExpandedChange = viewModel::setFabExpanded,
                            onOpenQrScan = { viewModel.openSheet(ActiveSheet.QrScan) },
                            onCreateManualTotp = { viewModel.openSheet(ActiveSheet.Create(VaultItemType.TOTP)) },
                            onCreateLoginWithTotp = { viewModel.openSheet(ActiveSheet.Create(VaultItemType.LOGIN)) },
                            onLock = viewModel::lockVault,
                            onCopyCode = { label, code, secret ->
                                viewModel.copySensitive(label, code, isTotp = true, totpSecret = secret)
                            },
                            onOpenDetail = { item -> viewModel.openSheet(ActiveSheet.Detail(item.id)) },
                            onExportTotpQr = { item -> viewModel.requestTotpQrExport(item.id) },
                            onBatchDelete = viewModel::batchDeleteAuthenticatorSelection
                        )

                        MainTab.SETTINGS -> SettingsScreen(
                            settings = state.settings,
                            vaultCount = state.vaultItems.size,
                            passkeyCount = state.passkeys.size,
                            totpCount = state.vaultItems.count { it.hasTotp },
                            trashCount = state.trashItems.size,
                            onLock = viewModel::lockVault,
                            onSelectTheme = viewModel::setThemeMode,
                            onToggleRequireLaunchAuth = viewModel::toggleRequireLaunchAuth,
                            onToggleBiometric = {
                                if (state.settings.biometricEnabled) {
                                    viewModel.disableBiometric()
                                } else {
                                    onRequestBiometricEnroll()
                                }
                            },
                            onTogglePeriodicCheck = viewModel::togglePeriodicMasterCheck,
                            onOpenChangeMasterPassword = {
                                viewModel.openSheet(ActiveSheet.ChangeMasterPassword)
                            },
                            onOpenAutoLockPicker = viewModel::openAutoLockPickerIfEnabled,
                            onToggleFlagSecure = viewModel::toggleFlagSecure,
                            onOpenClipboardPicker = { viewModel.openSheet(ActiveSheet.ClipboardPicker) },
                            onOpenExport = { viewModel.openSheet(ActiveSheet.ImportExport(initialTab = 0)) },
                            onOpenImport = { viewModel.openSheet(ActiveSheet.ImportExport(initialTab = 1)) },
                            onOpenPlaintextExport = { viewModel.openSheet(ActiveSheet.PlaintextExport) },
                            onOpenTrash = { viewModel.openSheet(ActiveSheet.Trash) },
                            onOpenAutofillGuide = { viewModel.openSheet(ActiveSheet.AutofillGuide) },
                            onCheckUpdate = { viewModel.openSheet(ActiveSheet.CheckUpdate) },
                            onOpenAbout = { viewModel.openSheet(ActiveSheet.About) },
                            onOpenGitHub = { openExternalUrl(GITHUB_REPO_URL) }
                        )
                    }
                }
            }
        }

        // Modal Bottom Sheet Router
        when (val sheet = state.activeSheet) {
            is ActiveSheet.Detail -> {
                val item = state.vaultItems.find { it.id == sheet.itemId }
                if (item != null) {
                    VaultDetailSheet(
                        item = item,
                        totpEpochSeconds = state.totpEpochSeconds,
                        totpRemainingSeconds = state.totpRemainingSeconds,
                        onDismiss = viewModel::closeSheet,
                        onEdit = { viewModel.openSheet(ActiveSheet.Edit(item.id)) },
                        onToggleStar = { viewModel.toggleStar(item.id) },
                        onCopy = viewModel::copySensitive,
                        onExportTotpQr = { viewModel.requestTotpQrExport(item.id) },
                        onDelete = { viewModel.moveToTrash(item.id) }
                    )
                }
            }

            is ActiveSheet.Create -> VaultEditSheet(
                initialType = sheet.initialType,
                initialGeneratedPassword = state.genPreview,
                genConfig = state.genConfig,
                genPreview = state.genPreview,
                prefillTotpSecret = sheet.prefillTotp,
                onUpdateGeneratorConfig = viewModel::updateGeneratorConfig,
                onEditGeneratorPreview = viewModel::updateGeneratorPreview,
                onRegeneratePassword = viewModel::regeneratePassword,
                onBeforeOpenGallery = viewModel::prepareForExternalPicker,
                onDismiss = viewModel::closeSheet,
                onSave = viewModel::saveVaultItem
            )

            is ActiveSheet.Edit -> {
                val item = state.vaultItems.find { it.id == sheet.itemId }
                if (item != null) {
                    VaultEditSheet(
                        initialType = item.type,
                        initialGeneratedPassword = state.genPreview,
                        genConfig = state.genConfig,
                        genPreview = state.genPreview,
                        editingItem = item,
                        onUpdateGeneratorConfig = viewModel::updateGeneratorConfig,
                        onEditGeneratorPreview = viewModel::updateGeneratorPreview,
                        onRegeneratePassword = viewModel::regeneratePassword,
                        onBeforeOpenGallery = viewModel::prepareForExternalPicker,
                        onDismiss = viewModel::closeSheet,
                        onSave = viewModel::saveVaultItem
                    )
                }
            }

            is ActiveSheet.PasskeyDetail -> {
                val passkey = state.passkeys.find { it.credentialId == sheet.credentialId }
                if (passkey != null) {
                    PasskeyDetailSheet(
                        passkey = passkey,
                        onCopy = { label, value ->
                            viewModel.copySensitive(label, value, isTotp = false)
                        },
                        onDelete = { viewModel.deletePasskey(passkey.credentialId) },
                        onDismiss = viewModel::closeSheet
                    )
                }
            }

            ActiveSheet.CreatePasskey -> CreateLocalPasskeySheet(
                onCreate = viewModel::createLocalPasskey,
                onDismiss = viewModel::closeSheet
            )

            ActiveSheet.Generator -> PasswordGeneratorSheet(
                config = state.genConfig,
                preview = state.genPreview,
                onUpdateConfig = viewModel::updateGeneratorConfig,
                onEditPreview = viewModel::updateGeneratorPreview,
                onRegenerate = viewModel::regeneratePassword,
                onConfirm = { pw ->
                    viewModel.copySensitive("密码", pw, isTotp = false)
                    viewModel.closeSheet()
                },
                onDismiss = viewModel::closeSheet
            )

            is ActiveSheet.ImportExport -> BackupImportSheet(
                initialTab = sheet.initialTab,
                importPreview = state.importPreview,
                isBusy = state.transferBusy,
                transferError = state.transferError,
                onBeforeOpenSystemPicker = viewModel::prepareForExternalPicker,
                onClearTransferError = viewModel::clearTransferError,
                onExportToUri = viewModel::exportEncryptedBackupToUri,
                onPreviewImportUri = viewModel::previewImportFromUri,
                onOpenQrScanForGa = { viewModel.openSheet(ActiveSheet.QrScan) },
                onClearImportPreview = viewModel::clearImportPreview,
                onCommitImport = viewModel::commitImport,
                onDismiss = viewModel::closeSheet
            )

            ActiveSheet.PlaintextExport -> PlaintextExportSheet(
                isBusy = state.transferBusy,
                transferError = state.transferError,
                onBeforeOpenSystemPicker = viewModel::prepareForExternalPicker,
                onClearTransferError = viewModel::clearTransferError,
                onExportPlaintext = viewModel::exportPlaintextToUri,
                onDismiss = viewModel::closeSheet
            )

            ActiveSheet.ChangeMasterPassword -> ChangeMasterPasswordSheet(
                isBusy = state.isAuthBusy,
                onConfirmChange = viewModel::changeMasterPassword,
                onDismiss = viewModel::closeSheet
            )

            ActiveSheet.Trash -> TrashSheet(
                trashItems = state.trashItems,
                onRestore = viewModel::restoreFromTrash,
                onDeletePermanently = viewModel::deletePermanently,
                onBatchRestore = viewModel::batchRestoreTrash,
                onBatchDeletePermanently = viewModel::batchDeleteTrashPermanently,
                onDismiss = viewModel::closeSheet
            )

            ActiveSheet.AutofillGuide -> AutofillGuideSheet(onDismiss = viewModel::closeSheet)

            ActiveSheet.QrScan -> QrScanSheet(
                onBeforeOpenGallery = viewModel::prepareForExternalPicker,
                onQrDetected = viewModel::handleQrPayload,
                onPickGalleryUri = viewModel::decodeQrFromGalleryUri,
                onManualInput = { viewModel.openSheet(ActiveSheet.Create(VaultItemType.TOTP)) },
                onDismiss = viewModel::closeSheet
            )

            is ActiveSheet.TotpQrExport -> {
                val item = state.vaultItems.find { it.id == sheet.itemId }
                if (item != null && item.hasTotp) {
                    TotpQrExportSheet(
                        item = item,
                        onBeforeOpenSystemPicker = viewModel::prepareForExternalPicker,
                        onCopyOtpUri = { uri ->
                            viewModel.copySensitive("${item.title} 验证器链接", uri, isTotp = false)
                        },
                        onSavePngToUri = viewModel::exportTotpQrPngToUri,
                        onDismiss = viewModel::closeSheet
                    )
                }
            }

            is ActiveSheet.VerifyIdentity -> {
                val (verifyTitle, verifyDesc) = when (sheet.action) {
                    PendingSensitiveAction.DisableLaunchAuth ->
                        "关闭进入软件时验证" to "验证身份后，再次打开应用将直接进入主界面；自动填充、修改主密码与导出操作仍会要求验证。"
                    is PendingSensitiveAction.ExportTotpQr ->
                        "验证身份以导出二维码" to "两步验证二维码包含明文密钥，请先验证身份后再展示。"
                }
                VerifyIdentitySheet(
                    title = verifyTitle,
                    description = verifyDesc,
                    biometricAvailable = state.settings.biometricEnabled && state.biometricHardwareEnrolled,
                    isBusy = state.isSensitiveAuthBusy,
                    errorMessage = state.sensitiveAuthError,
                    onVerifyMasterPassword = viewModel::verifySensitiveActionWithPassword,
                    onRequestBiometric = onRequestBiometricVerify,
                    onDismiss = viewModel::closeSheet
                )
            }

            ActiveSheet.AutoLockPicker -> AutoLockPickerSheet(
                selected = state.settings.autoLockOption,
                onSelect = viewModel::setAutoLock,
                onDismiss = viewModel::closeSheet
            )

            ActiveSheet.ClipboardPicker -> ClipboardPickerSheet(
                selected = state.settings.clipboardClearOption,
                onSelect = viewModel::setClipboardClear,
                onDismiss = viewModel::closeSheet
            )

            ActiveSheet.About -> AboutFSAuthSheet(
                onOpenGitHub = { openExternalUrl(GITHUB_REPO_URL) },
                onDismiss = viewModel::closeSheet
            )

            ActiveSheet.CheckUpdate -> CheckUpdateSheet(
                onOpenReleases = { openExternalUrl(GITHUB_RELEASES_URL) },
                onDismiss = viewModel::closeSheet
            )

            null -> Unit
        }
        }
    }
}

@Composable
private fun FSAuthBottomNavigationBar(
    activeTab: MainTab,
    onSelectTab: (MainTab) -> Unit
) {
    val colors = FSAuthTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.navBg)
            .navigationBarsPadding()
    ) {
        HorizontalDivider(color = colors.borderHairline)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NavTabItem(
                label = MainTab.VAULT.label,
                icon = Icons.Rounded.Lock,
                selected = activeTab == MainTab.VAULT,
                onClick = { onSelectTab(MainTab.VAULT) },
                modifier = Modifier.weight(1f)
            )
            NavTabItem(
                label = MainTab.AUTHENTICATOR.label,
                icon = Icons.Rounded.Schedule,
                selected = activeTab == MainTab.AUTHENTICATOR,
                onClick = { onSelectTab(MainTab.AUTHENTICATOR) },
                modifier = Modifier.weight(1f)
            )
            NavTabItem(
                label = MainTab.SETTINGS.label,
                icon = Icons.Rounded.Settings,
                selected = activeTab == MainTab.SETTINGS,
                onClick = { onSelectTab(MainTab.SETTINGS) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun NavTabItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = FSAuthTheme.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Box(
            modifier = Modifier
                .width(54.dp)
                .height(30.dp)
                .clip(CircleShape)
                .background(if (selected) colors.primarySoft else colors.navBg.copy(alpha = 0f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) colors.primary else colors.textSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) colors.textPrimary else colors.textSecondary
        )
    }
}
