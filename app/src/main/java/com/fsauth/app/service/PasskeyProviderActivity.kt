package com.fsauth.app.service

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.annotation.RequiresApi
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.credentials.CreatePublicKeyCredentialRequest
import androidx.credentials.CreatePublicKeyCredentialResponse
import androidx.credentials.GetCredentialResponse
import androidx.credentials.GetPublicKeyCredentialOption
import androidx.credentials.PublicKeyCredential
import androidx.credentials.exceptions.CreateCredentialCancellationException
import androidx.credentials.exceptions.CreateCredentialUnknownException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialUnknownException
import androidx.credentials.provider.BeginGetCredentialResponse
import androidx.credentials.provider.BeginGetPublicKeyCredentialOption
import androidx.credentials.provider.CallingAppInfo
import androidx.credentials.provider.PendingIntentHandler
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.fsauth.app.crypto.BiometricKeyInvalidatedException
import com.fsauth.app.crypto.InvalidMasterPasswordException
import com.fsauth.app.crypto.MemoryWiper
import com.fsauth.app.crypto.PasskeyCryptoEngine
import com.fsauth.app.crypto.VaultSessionManager
import com.fsauth.app.data.local.DataStoreLocalSettingsStore
import com.fsauth.app.data.local.LocalSettingsStore
import com.fsauth.app.data.repository.DomainMatcher
import com.fsauth.app.data.repository.PasskeyRepository
import com.fsauth.app.domain.model.VaultItemType
import com.fsauth.app.ui.components.BrandIconBadge
import com.fsauth.app.ui.lock.LockScreen
import com.fsauth.app.ui.theme.FSAuthTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Interactive overlay Activity invoked by Android 14+ Credential Manager when creating or signing in
 * with a local FSAuth Passkey (or unlocking the vault to surface available Passkeys).
 */
@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
@AndroidEntryPoint
class PasskeyProviderActivity : FragmentActivity() {

    @Inject
    lateinit var sessionManager: VaultSessionManager

    @Inject
    lateinit var passkeyRepository: PasskeyRepository

    @Inject
    lateinit var settingsStore: LocalSettingsStore

    private enum class Stage {
        LOCK,
        CONFIRM
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE
        )

        val mode = intent.getStringExtra(EXTRA_MODE) ?: MODE_REGISTER
        val selectedCredentialId = intent.getStringExtra(EXTRA_CREDENTIAL_ID)

        val createRequest = if (mode == MODE_REGISTER) {
            PendingIntentHandler.retrieveProviderCreateCredentialRequest(intent)
        } else null
        val getRequest = if (mode == MODE_AUTHENTICATE) {
            PendingIntentHandler.retrieveProviderGetCredentialRequest(intent)
        } else null
        val beginGetRequest = if (mode == MODE_UNLOCK_AND_GET) {
            PendingIntentHandler.retrieveBeginGetCredentialRequest(intent)
        } else null

        val createPublicKeyReq = createRequest?.callingRequest as? CreatePublicKeyCredentialRequest
        val getPublicKeyOption = getRequest?.credentialOptions
            ?.filterIsInstance<GetPublicKeyCredentialOption>()
            ?.firstOrNull()

        if ((mode == MODE_REGISTER && createPublicKeyReq == null) ||
            (mode == MODE_AUTHENTICATE && (getPublicKeyOption == null || selectedCredentialId.isNullOrBlank())) ||
            (mode == MODE_UNLOCK_AND_GET && beginGetRequest == null)
        ) {
            finishCancelled(mode)
            return
        }

        val parsedCreate = createPublicKeyReq?.let {
            runCatching { PasskeyCryptoEngine.parseCreateOptions(it.requestJson) }.getOrNull()
        }
        val parsedGet = getPublicKeyOption?.let {
            runCatching { PasskeyCryptoEngine.parseGetOptions(it.requestJson) }.getOrNull()
        }

        if ((mode == MODE_REGISTER && parsedCreate == null) ||
            (mode == MODE_AUTHENTICATE && parsedGet == null)
        ) {
            finishError(mode, "无法解析通行密钥请求参数")
            return
        }

        lifecycleScope.launch {
            val settings = settingsStore.load()
            val checkState = settingsStore.getPeriodicMasterCheckState()
            val bootCount = DataStoreLocalSettingsStore.currentDeviceBootCount(this@PasskeyProviderActivity)
            val forceMasterCheck = DataStoreLocalSettingsStore.shouldRequireMasterPasswordCheck(
                settings = settings,
                checkState = checkState,
                nowMillis = System.currentTimeMillis(),
                currentBootCount = bootCount
            )
            val canUseBiometric = settings.biometricEnabled &&
                sessionManager.hasBiometricEnrolled() &&
                !forceMasterCheck

            if (mode == MODE_UNLOCK_AND_GET && sessionManager.isUnlocked) {
                completeUnlockAndReturnEntries(beginGetRequest!!)
                return@launch
            }

            val initialStage = if (!sessionManager.isUnlocked) Stage.LOCK else Stage.CONFIRM
            var confirmSubtitle = when (mode) {
                MODE_REGISTER -> parsedCreate!!.userName
                MODE_AUTHENTICATE -> passkeyRepository.findById(selectedCredentialId!!)?.userName ?: ""
                else -> ""
            }
            val confirmRpId = when (mode) {
                MODE_REGISTER -> parsedCreate!!.rpId
                MODE_AUTHENTICATE -> parsedGet!!.rpId
                else -> ""
            }
            val confirmRpName = when (mode) {
                MODE_REGISTER -> parsedCreate!!.rpName
                MODE_AUTHENTICATE -> passkeyRepository.findById(selectedCredentialId!!)?.rpName ?: parsedGet!!.rpId
                else -> ""
            }

            setContent {
                var stage by remember { mutableStateOf(initialStage) }
                var errorMessage by remember {
                    mutableStateOf(
                        if (forceMasterCheck) "为防止遗忘，请重新输入主密码进行确认" else null
                    )
                }
                var isBusy by remember { mutableStateOf(false) }
                var userDisplay by remember { mutableStateOf(confirmSubtitle) }

                fun proceedAfterUnlock() {
                    lifecycleScope.launch {
                        if (mode == MODE_UNLOCK_AND_GET) {
                            completeUnlockAndReturnEntries(beginGetRequest!!)
                        } else {
                            if (mode == MODE_AUTHENTICATE && userDisplay.isBlank()) {
                                userDisplay = passkeyRepository.findById(selectedCredentialId!!)?.userName.orEmpty()
                            }
                            stage = Stage.CONFIRM
                        }
                    }
                }

                FSAuthTheme(themeMode = settings.themeMode) {
                    when (stage) {
                        Stage.LOCK -> LockScreen(
                            biometricEnabled = canUseBiometric,
                            errorMessage = errorMessage,
                            isUnlocking = isBusy,
                            autoTriggerBiometricKey = if (canUseBiometric) 1 else 0,
                            onUnlockWithPassword = { rawPassword ->
                                isBusy = true
                                errorMessage = null
                                lifecycleScope.launch {
                                    val chars = rawPassword.toCharArray()
                                    val res = withContext(Dispatchers.Default) {
                                        runCatching {
                                            sessionManager.unlockWithMasterPassword(chars)
                                        }.also { MemoryWiper.wipe(chars) }
                                    }
                                    isBusy = false
                                    res.onSuccess {
                                        settingsStore.recordMasterPasswordVerified(
                                            System.currentTimeMillis(),
                                            bootCount
                                        )
                                        proceedAfterUnlock()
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
                                    onSuccess = { proceedAfterUnlock() },
                                    onError = { msg -> errorMessage = msg }
                                )
                            }
                        )

                        Stage.CONFIRM -> PasskeyConfirmSheet(
                            isCreate = mode == MODE_REGISTER,
                            rpName = confirmRpName,
                            rpId = confirmRpId,
                            userName = userDisplay,
                            isBusy = isBusy,
                            errorMessage = errorMessage,
                            onConfirm = {
                                isBusy = true
                                errorMessage = null
                                lifecycleScope.launch {
                                    if (mode == MODE_REGISTER) {
                                        val origin = resolveCallingOrigin(
                                            createRequest!!.callingAppInfo,
                                            parsedCreate!!.rpId
                                        )
                                        val res = runCatching {
                                            passkeyRepository.createAndStorePasskey(
                                                options = parsedCreate,
                                                origin = origin,
                                                clientDataHashOverride = createPublicKeyReq!!.clientDataHash,
                                                androidPackageName = createRequest.callingAppInfo.packageName
                                            )
                                        }
                                        isBusy = false
                                        res.onSuccess { (saved, regJson) ->
                                            Toast.makeText(
                                                this@PasskeyProviderActivity,
                                                "已在本地保存「${saved.rpName}」通行密钥",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                            val resultIntent = Intent()
                                            PendingIntentHandler.setCreateCredentialResponse(
                                                resultIntent,
                                                CreatePublicKeyCredentialResponse(regJson)
                                            )
                                            setResult(Activity.RESULT_OK, resultIntent)
                                            finish()
                                        }.onFailure { err ->
                                            errorMessage = err.message ?: "创建通行密钥失败"
                                        }
                                    } else {
                                        val origin = resolveCallingOrigin(
                                            getRequest!!.callingAppInfo,
                                            parsedGet!!.rpId
                                        )
                                        val res = runCatching {
                                            passkeyRepository.signAssertion(
                                                credentialId = selectedCredentialId!!,
                                                options = parsedGet,
                                                origin = origin,
                                                clientDataHashOverride = getPublicKeyOption!!.clientDataHash,
                                                androidPackageName = getRequest.callingAppInfo.packageName
                                            )
                                        }
                                        isBusy = false
                                        res.onSuccess { assertionJson ->
                                            val resultIntent = Intent()
                                            PendingIntentHandler.setGetCredentialResponse(
                                                resultIntent,
                                                GetCredentialResponse(PublicKeyCredential(assertionJson))
                                            )
                                            setResult(Activity.RESULT_OK, resultIntent)
                                            finish()
                                        }.onFailure { err ->
                                            errorMessage = err.message ?: "通行密钥验证失败"
                                        }
                                    }
                                }
                            },
                            onDismiss = { finishCancelled(mode) }
                        )
                    }
                }
            }
        }
    }

    private suspend fun completeUnlockAndReturnEntries(
        beginGetRequest: androidx.credentials.provider.BeginGetCredentialRequest
    ) {
        val options = beginGetRequest.beginGetCredentialOptions
            .filterIsInstance<BeginGetPublicKeyCredentialOption>()
        val entries = FSAuthCredentialProviderService.buildPasskeyEntriesForOptions(
            context = this,
            options = options,
            passkeyRepository = passkeyRepository
        )
        val resultIntent = Intent()
        PendingIntentHandler.setBeginGetCredentialResponse(
            resultIntent,
            BeginGetCredentialResponse(credentialEntries = entries)
        )
        setResult(Activity.RESULT_OK, resultIntent)
        finish()
    }

    private fun resolveCallingOrigin(callingAppInfo: CallingAppInfo, rpId: String): String {
        val explicitOrigin = runCatching { callingAppInfo.origin }.getOrNull()
        if (!explicitOrigin.isNullOrBlank()) return explicitOrigin

        val signers = callingAppInfo.signingInfo.apkContentsSigners
        if (!signers.isNullOrEmpty()) {
            return PasskeyCryptoEngine.buildAndroidApkKeyHashOrigin(signers[0].toByteArray())
        }
        return "https://$rpId"
    }

    private fun finishCancelled(mode: String) {
        val resultIntent = Intent()
        if (mode == MODE_REGISTER) {
            PendingIntentHandler.setCreateCredentialException(
                resultIntent,
                CreateCredentialCancellationException("用户取消创建通行密钥")
            )
        } else if (mode == MODE_AUTHENTICATE) {
            PendingIntentHandler.setGetCredentialException(
                resultIntent,
                GetCredentialCancellationException("用户取消通行密钥验证")
            )
        }
        setResult(Activity.RESULT_CANCELED, resultIntent)
        finish()
    }

    private fun finishError(mode: String, message: String) {
        val resultIntent = Intent()
        if (mode == MODE_REGISTER) {
            PendingIntentHandler.setCreateCredentialException(
                resultIntent,
                CreateCredentialUnknownException(message)
            )
        } else if (mode == MODE_AUTHENTICATE) {
            PendingIntentHandler.setGetCredentialException(
                resultIntent,
                GetCredentialUnknownException(message)
            )
        }
        setResult(Activity.RESULT_OK, resultIntent)
        finish()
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
            .setTitle("验证身份以使用通行密钥")
            .setSubtitle("通过指纹或面容解锁 FSAuth")
            .setNegativeButtonText("使用主密码")
            .build()
        prompt.authenticate(info, BiometricPrompt.CryptoObject(cipher))
    }

    companion object {
        private const val EXTRA_MODE = "passkey_mode"
        private const val EXTRA_CREDENTIAL_ID = "passkey_credential_id"

        private const val MODE_REGISTER = "register"
        private const val MODE_AUTHENTICATE = "authenticate"
        private const val MODE_UNLOCK_AND_GET = "unlock_and_get"

        fun createRegisterIntent(context: Context): Intent =
            Intent(context, PasskeyProviderActivity::class.java).apply {
                putExtra(EXTRA_MODE, MODE_REGISTER)
            }

        fun createAuthenticateIntent(context: Context, credentialId: String): Intent =
            Intent(context, PasskeyProviderActivity::class.java).apply {
                putExtra(EXTRA_MODE, MODE_AUTHENTICATE)
                putExtra(EXTRA_CREDENTIAL_ID, credentialId)
            }

        fun createUnlockAndGetIntent(context: Context): Intent =
            Intent(context, PasskeyProviderActivity::class.java).apply {
                putExtra(EXTRA_MODE, MODE_UNLOCK_AND_GET)
            }
    }
}

@Composable
private fun PasskeyConfirmSheet(
    isCreate: Boolean,
    rpName: String,
    rpId: String,
    userName: String,
    isBusy: Boolean,
    errorMessage: String?,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = FSAuthTheme.colors
    val brandKey = remember(rpName, rpId) {
        DomainMatcher.inferBrandKey(title = rpName, url = rpId, type = VaultItemType.LOGIN)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.scrim)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(colors.bgSurface)
                .border(1.dp, colors.borderHairline, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .navigationBarsPadding()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 36.dp, height = 4.dp)
                        .clip(CircleShape)
                        .background(colors.borderStrong)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 14.dp, top = 4.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    BrandIconBadge(
                        brandKey = brandKey,
                        fallbackTitle = rpName.ifBlank { rpId },
                        size = 40.dp,
                        cornerRadius = 11.dp
                    )
                    Column {
                        Text(
                            text = if (isCreate) "保存通行密钥（Passkey）" else "使用通行密钥登录",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "本地离线 ES256 密钥 · 零云端上传",
                            fontSize = 11.5.sp,
                            color = colors.textSecondary
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(colors.bgSurfaceMuted)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "关闭",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            HorizontalDivider(color = colors.borderHairline)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.bgSurfaceMuted)
                        .border(1.dp, colors.borderHairline, RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("服务域名", fontSize = 12.sp, color = colors.textSecondary)
                        Text(
                            text = rpId,
                            fontSize = 12.5.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    HorizontalDivider(color = colors.borderHairline)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("账号名", fontSize = 12.sp, color = colors.textSecondary)
                        Text(
                            text = userName.ifBlank { "默认账号" },
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    HorizontalDivider(color = colors.borderHairline)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("加密算法", fontSize = 12.sp, color = colors.textSecondary)
                        Text(
                            text = "ECDSA P-256 (ES256)",
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            color = colors.success
                        )
                    }
                }

                if (!errorMessage.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.dangerSoft)
                            .border(1.dp, colors.danger.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 11.dp, vertical = 8.dp)
                    ) {
                        Text(text = errorMessage, fontSize = 12.sp, color = colors.danger)
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        enabled = !isBusy,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("取消", color = colors.textPrimary)
                    }
                    Button(
                        onClick = onConfirm,
                        enabled = !isBusy,
                        modifier = Modifier.weight(1.6f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                    ) {
                        Icon(
                            imageVector = if (isCreate) Icons.Rounded.Key else Icons.Rounded.VerifiedUser,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isCreate) "生成并保存" else "验证并登录",
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}
