package com.fsauth.app

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.fsauth.app.crypto.BiometricKeyInvalidatedException
import com.fsauth.app.ui.AppScene
import com.fsauth.app.ui.FSAuthApp
import com.fsauth.app.ui.FSAuthViewModel
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    private val viewModel: FSAuthViewModel by viewModels()

    private var isBiometricPromptShowing = false
    private var activeUnlockBiometricPrompt: BiometricPrompt? = null
    private var wentToBackground = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setFlagSecure(true)

        setContent {
            FSAuthApp(
                viewModel = viewModel,
                onFlagSecureChanged = { enabled -> setFlagSecure(enabled) },
                onRequestBiometricUnlock = { triggerBiometricUnlock() },
                onCancelBiometricUnlock = { cancelBiometricUnlockPrompt() },
                onRequestBiometricEnroll = { triggerBiometricEnroll() },
                onRequestBiometricVerify = { triggerBiometricVerify() }
            )
        }
    }

    override fun onStop() {
        super.onStop()
        wentToBackground = true
    }

    override fun onStart() {
        super.onStart()
        if (wentToBackground) {
            wentToBackground = false
            viewModel.onReturnedToForeground()
        }
    }

    private fun setFlagSecure(enabled: Boolean) {
        if (enabled) {
            window.setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE
            )
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    private fun canUseStrongBiometrics(): Boolean {
        val manager = BiometricManager.from(this)
        return manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) ==
            BiometricManager.BIOMETRIC_SUCCESS
    }

    private fun cancelBiometricUnlockPrompt() {
        val prompt = activeUnlockBiometricPrompt ?: return
        activeUnlockBiometricPrompt = null
        isBiometricPromptShowing = false
        runCatching { prompt.cancelAuthentication() }
    }

    private fun triggerBiometricUnlock() {
        if (isBiometricPromptShowing) return
        val currentState = viewModel.uiState.value
        if (currentState.scene != AppScene.LOCK || currentState.isQuickUnlocking) return
        if (!canUseStrongBiometrics()) {
            viewModel.showMessage("当前设备未开启生物识别，请使用主密码解锁")
            return
        }
        val cipher = try {
            viewModel.prepareBiometricUnlockCipher()
        } catch (e: BiometricKeyInvalidatedException) {
            viewModel.onBiometricKeyInvalidated(e.message ?: "生物识别密钥已失效，请使用主密码解锁")
            return
        } catch (t: Throwable) {
            viewModel.showMessage("无法启动生物识别：${t.message.orEmpty()}")
            return
        }

        isBiometricPromptShowing = true
        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    activeUnlockBiometricPrompt = null
                    isBiometricPromptShowing = false
                    val authCipher = result.cryptoObject?.cipher
                    if (authCipher != null) {
                        viewModel.unlockWithBiometric(authCipher)
                    } else {
                        viewModel.showMessage("生物识别验证失败，请使用主密码解锁")
                    }
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    activeUnlockBiometricPrompt = null
                    isBiometricPromptShowing = false
                    if (errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                        errorCode != BiometricPrompt.ERROR_USER_CANCELED
                    ) {
                        viewModel.showMessage(errString.toString())
                    }
                }
            }
        )
        activeUnlockBiometricPrompt = prompt

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("解锁 FSAuth")
            .setSubtitle("验证指纹或面容以解锁本地凭证库")
            .setNegativeButtonText("使用主密码")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .build()

        runCatching {
            prompt.authenticate(promptInfo, BiometricPrompt.CryptoObject(cipher))
        }.onFailure { err ->
            activeUnlockBiometricPrompt = null
            isBiometricPromptShowing = false
            viewModel.showMessage("无法启动生物识别：${err.message.orEmpty()}")
        }
    }

    private fun triggerBiometricEnroll() {
        if (!canUseStrongBiometrics()) {
            viewModel.showMessage("请先在系统设置中录入指纹或面容")
            return
        }
        val cipher = runCatching { viewModel.prepareBiometricEnrollCipher() }
            .getOrElse {
                viewModel.showMessage("开启生物识别失败，请稍后重试")
                return
            }

        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    val authCipher = result.cryptoObject?.cipher
                    if (authCipher != null) {
                        viewModel.completeBiometricEnroll(authCipher)
                    } else {
                        viewModel.showMessage("生物识别绑定失败，请重试")
                    }
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                        errorCode != BiometricPrompt.ERROR_USER_CANCELED
                    ) {
                        viewModel.showMessage("未开启生物识别：$errString")
                    }
                }
            }
        )

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("开启生物识别解锁")
            .setSubtitle("验证后即可使用指纹或面容快速解锁")
            .setNegativeButtonText("取消")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .build()

        prompt.authenticate(promptInfo, BiometricPrompt.CryptoObject(cipher))
    }

    private fun triggerBiometricVerify() {
        if (isBiometricPromptShowing) return
        if (!canUseStrongBiometrics()) {
            viewModel.onSensitiveBiometricError("当前设备未开启生物识别，请输入主密码确认")
            return
        }
        val cipher = try {
            viewModel.prepareBiometricUnlockCipher()
        } catch (e: BiometricKeyInvalidatedException) {
            viewModel.onBiometricKeyInvalidated(e.message ?: "生物识别密钥已失效，请输入主密码确认")
            viewModel.onSensitiveBiometricError("生物识别密钥已失效，请输入主密码确认")
            return
        } catch (t: Throwable) {
            viewModel.onSensitiveBiometricError("无法启动生物识别，请输入主密码确认")
            return
        }

        isBiometricPromptShowing = true
        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    isBiometricPromptShowing = false
                    val authCipher = result.cryptoObject?.cipher
                    if (authCipher != null) {
                        viewModel.completeSensitiveActionWithBiometric(authCipher)
                    } else {
                        viewModel.onSensitiveBiometricError("生物识别验证失败，请输入主密码确认")
                    }
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    isBiometricPromptShowing = false
                    if (errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                        errorCode != BiometricPrompt.ERROR_USER_CANCELED
                    ) {
                        viewModel.onSensitiveBiometricError(errString.toString())
                    }
                }
            }
        )

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("验证身份")
            .setSubtitle("请验证指纹或面容以继续操作")
            .setNegativeButtonText("使用主密码")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .build()

        runCatching {
            prompt.authenticate(promptInfo, BiometricPrompt.CryptoObject(cipher))
        }.onFailure {
            isBiometricPromptShowing = false
            viewModel.onSensitiveBiometricError("无法启动生物识别，请输入主密码确认")
        }
    }
}
