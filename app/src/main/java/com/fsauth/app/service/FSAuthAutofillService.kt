package com.fsauth.app.service

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.app.slice.Slice
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.os.CancellationSignal
import android.service.autofill.AutofillService
import android.service.autofill.Dataset
import android.service.autofill.FillCallback
import android.service.autofill.FillRequest
import android.service.autofill.FillResponse
import android.service.autofill.InlinePresentation
import android.service.autofill.SaveCallback
import android.service.autofill.SaveInfo
import android.service.autofill.SaveRequest
import android.view.autofill.AutofillValue
import android.view.inputmethod.InlineSuggestionsRequest
import android.widget.RemoteViews
import androidx.annotation.RequiresApi
import androidx.autofill.inline.v1.InlineSuggestionUi
import com.fsauth.app.R
import com.fsauth.app.crypto.VaultSessionManager
import com.fsauth.app.data.repository.DomainMatcher
import com.fsauth.app.data.repository.VaultItemDraft
import com.fsauth.app.data.repository.VaultRepository
import com.fsauth.app.domain.model.VaultItem
import com.fsauth.app.domain.model.VaultItemType
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Android AutofillService implementation per fsauth.md 2.2 & backend-handoff.md 6.1:
 * - Priority 1: Exact Android packageName match
 * - Priority 2: Registrable webDomain (eTLD+1) match
 * - Android 11+ (API 30+) InlinePresentation keyboard suggestions
 * - Locked-state authentication Dataset that unlocks via LockScreen / Biometrics and auto-fills
 * - Automatic 2FA TOTP copy to sensitive clipboard when filling a TOTP-bound credential
 * - onSaveRequest support for saving new credentials cleanly into the encrypted vault
 */
@AndroidEntryPoint
class FSAuthAutofillService : AutofillService() {

    @Inject
    lateinit var sessionManager: VaultSessionManager

    @Inject
    lateinit var repository: VaultRepository

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onFillRequest(
        request: FillRequest,
        cancellationSignal: CancellationSignal,
        callback: FillCallback
    ) {
        val latestStructure = request.fillContexts.lastOrNull()?.structure
        if (latestStructure == null) {
            callback.onSuccess(null)
            return
        }

        val parsed = AutofillStructureParser.parse(latestStructure, packageName)
        if (!parsed.hasFillableFields) {
            callback.onSuccess(null)
            return
        }

        val inlineRequest = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            request.inlineSuggestionsRequest
        } else {
            null
        }

        serviceScope.launch {
            if (cancellationSignal.isCanceled) return@launch

            try {
                val response = if (!sessionManager.isUnlocked) {
                    buildLockedAuthResponse(parsed, inlineRequest)
                } else {
                    val candidates = repository.findAutofillCandidates(
                        packageName = parsed.packageName,
                        webDomain = parsed.webDomain
                    )
                    buildUnlockedFillResponse(parsed, candidates, inlineRequest)
                }
                if (!cancellationSignal.isCanceled) {
                    callback.onSuccess(response)
                }
            } catch (_: Throwable) {
                if (!cancellationSignal.isCanceled) {
                    callback.onSuccess(null)
                }
            }
        }
    }

    override fun onSaveRequest(request: SaveRequest, callback: SaveCallback) {
        val latestStructure = request.fillContexts.lastOrNull()?.structure
        if (latestStructure == null) {
            callback.onFailure("无法读取表单数据")
            return
        }

        if (!sessionManager.isUnlocked) {
            callback.onFailure("请先解锁 FSAuth 后再保存新凭证")
            return
        }

        val parsed = AutofillStructureParser.parse(latestStructure, packageName)
        if (parsed.extractedPassword.isBlank() && parsed.extractedUsername.isBlank()) {
            callback.onSuccess()
            return
        }

        serviceScope.launch {
            runCatching {
                val domain = parsed.webDomain.orEmpty()
                val appPkg = parsed.packageName.orEmpty()
                val title = DomainMatcher.extractRegistrableDomain(domain)
                    .ifBlank { appPkg.substringAfterLast('.') }
                    .replaceFirstChar { it.uppercase() }
                    .ifBlank { "自动保存账号" }

                repository.saveItem(
                    VaultItemDraft(
                        type = VaultItemType.LOGIN,
                        title = title,
                        username = parsed.extractedUsername,
                        password = parsed.extractedPassword,
                        url = if (domain.isNotBlank()) "https://$domain" else "",
                        packageName = if (domain.isBlank()) appPkg else "",
                        tags = listOf("自动填充")
                    )
                )
            }.onSuccess {
                callback.onSuccess()
            }.onFailure {
                callback.onFailure("保存凭证失败")
            }
        }
    }

    private fun buildLockedAuthResponse(
        parsed: ParsedAutofillStructure,
        inlineRequest: InlineSuggestionsRequest?
    ): FillResponse {
        val presentation = buildDropdownPresentation(
            context = this,
            title = "解锁 FSAuth 自动填充",
            subtitle = "验证主密码或生物识别以匹配账号"
        )
        val authIntent = AutofillAuthActivity.createUnlockIntent(
            context = this,
            packageName = parsed.packageName,
            webDomain = parsed.webDomain,
            usernameIds = parsed.usernameIds,
            passwordIds = parsed.passwordIds
        )
        val pendingIntent = PendingIntent.getActivity(
            this,
            REQUEST_CODE_UNLOCK,
            authIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )

        val responseBuilder = FillResponse.Builder()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && inlineRequest != null) {
            val inlinePresentation = buildInlinePresentation(
                context = this,
                inlineRequest = inlineRequest,
                index = 0,
                title = "解锁 FSAuth",
                subtitle = "点击验证并填充",
                attribution = pendingIntent
            )
            val datasetBuilder = Dataset.Builder(presentation)
            if (inlinePresentation != null) {
                datasetBuilder.setInlinePresentation(inlinePresentation)
            }
            datasetBuilder.setAuthentication(pendingIntent.intentSender)
            parsed.allTargetIds.forEach { id ->
                datasetBuilder.setValue(id, null)
            }
            responseBuilder.addDataset(datasetBuilder.build())
        } else {
            responseBuilder.setAuthentication(
                parsed.allTargetIds.toTypedArray(),
                pendingIntent.intentSender,
                presentation
            )
        }

        attachSaveInfo(responseBuilder, parsed)
        return responseBuilder.build()
    }

    private fun buildUnlockedFillResponse(
        parsed: ParsedAutofillStructure,
        candidates: List<VaultItem>,
        inlineRequest: InlineSuggestionsRequest?
    ): FillResponse? {
        val responseBuilder = FillResponse.Builder()

        candidates.forEachIndexed { index, item ->
            val dataset = buildDatasetForItem(
                context = this,
                item = item,
                parsed = parsed,
                inlineRequest = inlineRequest,
                inlineIndex = index,
                useTotpCopyTrampoline = item.hasTotp
            )
            responseBuilder.addDataset(dataset)
        }

        val hasSaveInfo = attachSaveInfo(responseBuilder, parsed)
        if (candidates.isEmpty() && !hasSaveInfo) {
            return null
        }
        return responseBuilder.build()
    }

    private fun attachSaveInfo(
        responseBuilder: FillResponse.Builder,
        parsed: ParsedAutofillStructure
    ): Boolean {
        val requiredIds = ArrayList<android.view.autofill.AutofillId>()
        var saveType = 0
        parsed.usernameIds.firstOrNull()?.let {
            requiredIds.add(it)
            saveType = saveType or SaveInfo.SAVE_DATA_TYPE_USERNAME
        }
        parsed.passwordIds.firstOrNull()?.let {
            requiredIds.add(it)
            saveType = saveType or SaveInfo.SAVE_DATA_TYPE_PASSWORD
        }
        if (requiredIds.isEmpty() || saveType == 0) return false

        val saveInfo = SaveInfo.Builder(saveType, requiredIds.toTypedArray()).build()
        responseBuilder.setSaveInfo(saveInfo)
        return true
    }

    companion object {
        private const val REQUEST_CODE_UNLOCK = 2001

        fun buildDropdownPresentation(
            context: Context,
            title: String,
            subtitle: String
        ): RemoteViews {
            return RemoteViews(context.packageName, R.layout.autofill_suggestion_item).apply {
                setTextViewText(R.id.autofill_title, title)
                setTextViewText(R.id.autofill_subtitle, subtitle)
            }
        }

        fun buildDatasetForItem(
            context: Context,
            item: VaultItem,
            parsed: ParsedAutofillStructure,
            inlineRequest: InlineSuggestionsRequest?,
            inlineIndex: Int,
            useTotpCopyTrampoline: Boolean
        ): Dataset {
            val subtitle = buildString {
                append(item.username.ifBlank { item.url.ifBlank { "FSAuth" } })
                if (item.hasTotp) append(" · 含 2FA")
            }
            val presentation = buildDropdownPresentation(context, item.title, subtitle)
            val builder = Dataset.Builder(presentation)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && inlineRequest != null) {
                val attribution = PendingIntent.getActivity(
                    context,
                    3000 + inlineIndex,
                    Intent(context, AutofillAuthActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE
                )
                buildInlinePresentation(
                    context = context,
                    inlineRequest = inlineRequest,
                    index = inlineIndex,
                    title = item.title,
                    subtitle = subtitle,
                    attribution = attribution
                )?.let { builder.setInlinePresentation(it) }
            }

            if (useTotpCopyTrampoline) {
                val copyIntent = AutofillAuthActivity.createFillWithTotpIntent(
                    context = context,
                    itemId = item.id,
                    usernameIds = parsed.usernameIds,
                    passwordIds = parsed.passwordIds
                )
                val pi = PendingIntent.getActivity(
                    context,
                    4000 + item.id.hashCode(),
                    copyIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                )
                builder.setAuthentication(pi.intentSender)
                parsed.allTargetIds.forEach { id -> builder.setValue(id, null) }
            } else {
                parsed.usernameIds.forEach { id ->
                    if (item.username.isNotBlank()) {
                        builder.setValue(id, AutofillValue.forText(item.username))
                    }
                }
                parsed.passwordIds.forEach { id ->
                    if (item.password.isNotBlank()) {
                        builder.setValue(id, AutofillValue.forText(item.password))
                    }
                }
            }

            return builder.build()
        }

        @SuppressLint("RestrictedApi")
        @RequiresApi(Build.VERSION_CODES.R)
        fun buildInlinePresentation(
            context: Context,
            inlineRequest: InlineSuggestionsRequest,
            index: Int,
            title: String,
            subtitle: String,
            attribution: PendingIntent
        ): InlinePresentation? {
            val specs = inlineRequest.inlinePresentationSpecs
            if (specs.isEmpty()) return null
            val spec = specs[index.coerceAtMost(specs.lastIndex)]
            val slice: Slice = InlineSuggestionUi.newContentBuilder(attribution)
                .setTitle(title)
                .setSubtitle(subtitle)
                .setStartIcon(Icon.createWithResource(context, R.mipmap.ic_launcher))
                .build()
                .slice
            return InlinePresentation(slice, spec, false)
        }
    }
}
