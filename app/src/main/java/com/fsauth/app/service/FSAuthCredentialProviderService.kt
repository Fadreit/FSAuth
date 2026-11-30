package com.fsauth.app.service

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.CancellationSignal
import android.os.OutcomeReceiver
import androidx.annotation.RequiresApi
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.exceptions.CreateCredentialException
import androidx.credentials.exceptions.CreateCredentialUnknownException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialUnknownException
import androidx.credentials.provider.AuthenticationAction
import androidx.credentials.provider.BeginCreateCredentialRequest
import androidx.credentials.provider.BeginCreateCredentialResponse
import androidx.credentials.provider.BeginCreatePublicKeyCredentialRequest
import androidx.credentials.provider.BeginGetCredentialRequest
import androidx.credentials.provider.BeginGetCredentialResponse
import androidx.credentials.provider.BeginGetPublicKeyCredentialOption
import androidx.credentials.provider.CreateEntry
import androidx.credentials.provider.CredentialProviderService
import androidx.credentials.provider.ProviderClearCredentialStateRequest
import androidx.credentials.provider.PublicKeyCredentialEntry
import com.fsauth.app.crypto.PasskeyCryptoEngine
import com.fsauth.app.crypto.VaultSessionManager
import com.fsauth.app.data.repository.PasskeyRepository
import com.fsauth.app.domain.model.PasskeyCredential
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Android 14+ (API 34+) offline Passkey CredentialProviderService.
 * Stores all WebAuthn ES256 private keys locally inside SQLCipher + session DEK AES-GCM wrapping,
 * with zero GMS and zero INTERNET permission.
 */
@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
@AndroidEntryPoint
class FSAuthCredentialProviderService : CredentialProviderService() {

    @Inject
    lateinit var sessionManager: VaultSessionManager

    @Inject
    lateinit var passkeyRepository: PasskeyRepository

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBeginCreateCredentialRequest(
        request: BeginCreateCredentialRequest,
        cancellationSignal: CancellationSignal,
        callback: OutcomeReceiver<BeginCreateCredentialResponse, CreateCredentialException>
    ) {
        if (request !is BeginCreatePublicKeyCredentialRequest) {
            callback.onResult(BeginCreateCredentialResponse())
            return
        }

        val parsed = runCatching { PasskeyCryptoEngine.parseCreateOptions(request.requestJson) }.getOrNull()
        val accountLabel = parsed?.let { "${it.rpName} · ${it.userName}" } ?: "FSAuth 本地通行密钥"

        val pendingIntent = buildPendingIntent(
            context = this,
            requestCode = REQUEST_CODE_CREATE_PASSKEY,
            intent = PasskeyProviderActivity.createRegisterIntent(this)
        )

        val entry = CreateEntry.Builder(accountName = accountLabel, pendingIntent = pendingIntent)
            .setDescription("端到端本地加密保存在 FSAuth")
            .build()

        if (!cancellationSignal.isCanceled) {
            callback.onResult(BeginCreateCredentialResponse(createEntries = listOf(entry)))
        }
    }

    override fun onBeginGetCredentialRequest(
        request: BeginGetCredentialRequest,
        cancellationSignal: CancellationSignal,
        callback: OutcomeReceiver<BeginGetCredentialResponse, GetCredentialException>
    ) {
        val passkeyOptions = request.beginGetCredentialOptions
            .filterIsInstance<BeginGetPublicKeyCredentialOption>()
        if (passkeyOptions.isEmpty()) {
            callback.onResult(BeginGetCredentialResponse())
            return
        }

        serviceScope.launch {
            if (cancellationSignal.isCanceled) return@launch
            try {
                if (!sessionManager.isUnlocked) {
                    val authPi = buildPendingIntent(
                        context = this@FSAuthCredentialProviderService,
                        requestCode = REQUEST_CODE_UNLOCK_PASSKEY,
                        intent = PasskeyProviderActivity.createUnlockAndGetIntent(
                            this@FSAuthCredentialProviderService
                        )
                    )
                    val action = AuthenticationAction(
                        title = "解锁 FSAuth 使用通行密钥",
                        pendingIntent = authPi
                    )
                    if (!cancellationSignal.isCanceled) {
                        callback.onResult(
                            BeginGetCredentialResponse(authenticationActions = listOf(action))
                        )
                    }
                    return@launch
                }

                val entries = buildPasskeyEntriesForOptions(
                    context = this@FSAuthCredentialProviderService,
                    options = passkeyOptions,
                    passkeyRepository = passkeyRepository
                )
                if (!cancellationSignal.isCanceled) {
                    callback.onResult(BeginGetCredentialResponse(credentialEntries = entries))
                }
            } catch (t: Throwable) {
                if (!cancellationSignal.isCanceled) {
                    callback.onError(GetCredentialUnknownException(t.message ?: "读取通行密钥失败"))
                }
            }
        }
    }

    override fun onClearCredentialStateRequest(
        request: ProviderClearCredentialStateRequest,
        cancellationSignal: CancellationSignal,
        callback: OutcomeReceiver<Void?, ClearCredentialException>
    ) {
        callback.onResult(null)
    }

    companion object {
        private const val REQUEST_CODE_CREATE_PASSKEY = 5101
        private const val REQUEST_CODE_UNLOCK_PASSKEY = 5102
        private const val REQUEST_CODE_GET_PASSKEY_BASE = 5200

        suspend fun buildPasskeyEntriesForOptions(
            context: Context,
            options: List<BeginGetPublicKeyCredentialOption>,
            passkeyRepository: PasskeyRepository
        ): List<PublicKeyCredentialEntry> {
            val result = ArrayList<PublicKeyCredentialEntry>()
            var idx = 0
            for (option in options) {
                val parsed = runCatching {
                    PasskeyCryptoEngine.parseGetOptions(option.requestJson)
                }.getOrNull() ?: continue

                val matching = passkeyRepository.findByRpId(parsed.rpId).filter { cred ->
                    parsed.allowedCredentialIds.isEmpty() || cred.credentialId in parsed.allowedCredentialIds
                }

                for (cred in matching) {
                    val pi = buildPendingIntent(
                        context = context,
                        requestCode = REQUEST_CODE_GET_PASSKEY_BASE + idx++,
                        intent = PasskeyProviderActivity.createAuthenticateIntent(context, cred.credentialId)
                    )
                    result.add(buildEntry(context, cred, option, pi))
                }
            }
            return result
        }

        private fun buildEntry(
            context: Context,
            credential: PasskeyCredential,
            option: BeginGetPublicKeyCredentialOption,
            pendingIntent: PendingIntent
        ): PublicKeyCredentialEntry {
            return PublicKeyCredentialEntry.Builder(
                context = context,
                username = credential.userName,
                pendingIntent = pendingIntent,
                beginGetPublicKeyCredentialOption = option
            )
                .setDisplayName(credential.rpName)
                .build()
        }

        private fun buildPendingIntent(
            context: Context,
            requestCode: Int,
            intent: Intent
        ): PendingIntent = PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )
    }
}
