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
import android.service.autofill.CustomDescription
import android.service.autofill.Dataset
import android.service.autofill.FillCallback
import android.service.autofill.FillRequest
import android.service.autofill.FillResponse
import android.service.autofill.InlinePresentation
import android.service.autofill.SaveCallback
import android.service.autofill.SaveInfo
import android.service.autofill.SaveRequest
import android.view.autofill.AutofillId
import android.view.autofill.AutofillValue
import android.view.inputmethod.InlineSuggestionsRequest
import android.widget.RemoteViews
import androidx.annotation.RequiresApi
import androidx.autofill.inline.v1.InlineSuggestionUi
import com.fsauth.app.R
import com.fsauth.app.crypto.VaultSessionManager
import com.fsauth.app.data.repository.VaultRepository
import com.fsauth.app.domain.model.VaultItem
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Android AutofillService implementation:
 * - Blocks payment passwords, financial PINs, bank card PINs/CVV, and standalone numeric PINs
 * - Priority 1: Exact Android packageName match; Priority 2: Registrable webDomain (eTLD+1) match
 * - Always offers an in-vault picker dataset when unlocked so users can pick unbound credentials
 *   and opt into first-use binding
 * - Android 11+ (API 30+) InlinePresentation keyboard suggestions
 * - Branded SaveInfo CustomDescription + Compose Material 3 Save/Update Confirmation Sheet via
 *   API 28+ SaveCallback.onSuccess(IntentSender) (works seamlessly even when vault is locked)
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
        if (parsed.isPaymentOrPinScreen || !parsed.hasFillableFields) {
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
                val targetKey = AutofillBindingHelper.canonicalTargetKey(
                    packageName = parsed.packageName,
                    webDomain = parsed.webDomain
                )
                val response = if (!sessionManager.isUnlocked) {
                    buildLockedAuthResponse(parsed, inlineRequest)
                } else if (parsed.isOtpOnlyScreen) {
                    val canSkipAuth = sessionManager.canSkipOtpReauth(targetKey)
                    val matched = repository.findAutofillOtpCandidates(
                        packageName = parsed.packageName,
                        webDomain = parsed.webDomain
                    )
                    val recentItem = sessionManager.lastAutofillItemIdForTarget(targetKey)
                        ?.let { id -> repository.getItemById(id) }
                        ?.takeIf { it.hasTotp }
                    val ordered = buildList {
                        if (recentItem != null) add(recentItem)
                        matched.forEach { item ->
                            if (none { it.id == item.id }) add(item)
                        }
                    }
                    buildUnlockedOtpFillResponse(
                        parsed = parsed,
                        candidates = ordered,
                        requireAuth = !canSkipAuth,
                        inlineRequest = inlineRequest
                    )
                } else {
                    val candidates = repository.findAutofillCandidates(
                        packageName = parsed.packageName,
                        webDomain = parsed.webDomain
                    )
                    buildUnlockedLoginFillResponse(parsed, candidates, inlineRequest)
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
            callback.onSuccess()
            return
        }

        val parsed = AutofillStructureParser.parse(latestStructure, packageName)
        if (AutofillPaymentGuard.shouldIgnoreSavePayload(
                username = parsed.extractedUsername,
                password = parsed.extractedPassword,
                isPaymentOrPinScreen = parsed.isPaymentOrPinScreen
            )
        ) {
            callback.onSuccess()
            return
        }

        val saveIntent = AutofillAuthActivity.createSaveConfirmIntent(
            context = this,
            packageName = parsed.packageName,
            webDomain = parsed.webDomain,
            username = parsed.extractedUsername,
            password = parsed.extractedPassword
        )
        val pendingIntent = PendingIntent.getActivity(
            this,
            REQUEST_CODE_SAVE_CONFIRM,
            saveIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )
        callback.onSuccess(pendingIntent.intentSender)
    }

    private fun buildLockedAuthResponse(
        parsed: ParsedAutofillStructure,
        inlineRequest: InlineSuggestionsRequest?
    ): FillResponse {
        val isOtpOnly = parsed.isOtpOnlyScreen
        val presentation = buildDropdownPresentation(
            context = this,
            title = if (isOtpOnly) "验证并填充动态验证码" else "验证并使用 FSAuth 填充",
            subtitle = if (isOtpOnly) "验证后匹配或搜索 2FA 验证码" else "验证生物识别或主密码以选择账号"
        )
        val authIntent = AutofillAuthActivity.createUnlockIntent(
            context = this,
            packageName = parsed.packageName,
            webDomain = parsed.webDomain,
            usernameIds = parsed.usernameIds,
            passwordIds = parsed.passwordIds,
            otpIds = parsed.otpIds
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
                title = if (isOtpOnly) "FSAuth 验证码" else "FSAuth 填充",
                subtitle = "验证并填充",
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

    private fun buildUnlockedLoginFillResponse(
        parsed: ParsedAutofillStructure,
        candidates: List<VaultItem>,
        inlineRequest: InlineSuggestionsRequest?
    ): FillResponse {
        val responseBuilder = FillResponse.Builder()
        val shownCandidates = candidates.take(MAX_DIRECT_SUGGESTIONS)

        shownCandidates.forEachIndexed { index, item ->
            val dataset = buildAuthenticatedDatasetForItem(
                context = this,
                item = item,
                parsed = parsed,
                requireAuth = true,
                isOtpOnly = false,
                inlineRequest = inlineRequest,
                inlineIndex = index
            )
            responseBuilder.addDataset(dataset)
        }

        // Always include a vault search / multi-candidate picker entry (also auth-gated)
        val pickerDataset = buildPickerDataset(
            parsed = parsed,
            candidateCount = candidates.size,
            isOtpOnly = false,
            requireAuth = true,
            inlineRequest = inlineRequest,
            inlineIndex = shownCandidates.size
        )
        responseBuilder.addDataset(pickerDataset)

        attachSaveInfo(responseBuilder, parsed)
        return responseBuilder.build()
    }

    private fun buildUnlockedOtpFillResponse(
        parsed: ParsedAutofillStructure,
        candidates: List<VaultItem>,
        requireAuth: Boolean,
        inlineRequest: InlineSuggestionsRequest?
    ): FillResponse {
        val responseBuilder = FillResponse.Builder()
        val shownCandidates = candidates.take(MAX_DIRECT_SUGGESTIONS)

        shownCandidates.forEachIndexed { index, item ->
            val dataset = buildAuthenticatedDatasetForItem(
                context = this,
                item = item,
                parsed = parsed,
                requireAuth = requireAuth,
                isOtpOnly = true,
                inlineRequest = inlineRequest,
                inlineIndex = index
            )
            responseBuilder.addDataset(dataset)
        }

        val pickerDataset = buildPickerDataset(
            parsed = parsed,
            candidateCount = candidates.size,
            isOtpOnly = true,
            requireAuth = requireAuth,
            inlineRequest = inlineRequest,
            inlineIndex = shownCandidates.size
        )
        responseBuilder.addDataset(pickerDataset)

        return responseBuilder.build()
    }

    private fun buildPickerDataset(
        parsed: ParsedAutofillStructure,
        candidateCount: Int,
        isOtpOnly: Boolean,
        requireAuth: Boolean,
        inlineRequest: InlineSuggestionsRequest?,
        inlineIndex: Int
    ): Dataset {
        val title = when {
            isOtpOnly && candidateCount > 0 -> "搜索其他 2FA 验证器"
            isOtpOnly -> "从 FSAuth 选择 2FA 验证码"
            candidateCount > 1 -> "切换其他候选或搜库 ($candidateCount)"
            candidateCount == 1 -> "从 FSAuth 搜索其他凭证"
            else -> "从 FSAuth 搜索凭证"
        }
        val subtitle = when {
            isOtpOnly -> if (requireAuth) "验证后搜索并填入动态码" else "搜索全部验证器并填入"
            candidateCount > 0 -> "验证后搜索全部账号并可自动绑定"
            else -> "验证后搜索凭证库并绑定当前页面"
        }
        val presentation = buildDropdownPresentation(this, title, subtitle)

        val pickIntent = AutofillAuthActivity.createPickIntent(
            context = this,
            packageName = parsed.packageName,
            webDomain = parsed.webDomain,
            usernameIds = parsed.usernameIds,
            passwordIds = parsed.passwordIds,
            otpIds = parsed.otpIds,
            requireAuth = requireAuth
        )
        val pendingIntent = PendingIntent.getActivity(
            this,
            REQUEST_CODE_PICK + if (isOtpOnly) 10 else 0,
            pickIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )

        val builder = Dataset.Builder(presentation)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && inlineRequest != null) {
            buildInlinePresentation(
                context = this,
                inlineRequest = inlineRequest,
                index = inlineIndex,
                title = if (isOtpOnly) "更多验证器" else if (candidateCount > 0) "搜库/多候选" else "搜索 FSAuth",
                subtitle = if (isOtpOnly) "搜索 2FA" else "搜索全部凭证",
                attribution = pendingIntent
            )?.let { builder.setInlinePresentation(it) }
        }
        builder.setAuthentication(pendingIntent.intentSender)
        parsed.allTargetIds.forEach { id -> builder.setValue(id, null) }
        return builder.build()
    }

    private fun attachSaveInfo(
        responseBuilder: FillResponse.Builder,
        parsed: ParsedAutofillStructure
    ): Boolean {
        if (parsed.isPaymentOrPinScreen) return false
        val passwordId = parsed.passwordIds.firstOrNull() ?: return false
        val usernameId = parsed.usernameIds.firstOrNull()

        val requiredIds = arrayOf(passwordId)
        var saveType = SaveInfo.SAVE_DATA_TYPE_PASSWORD
        if (usernameId != null) {
            saveType = saveType or SaveInfo.SAVE_DATA_TYPE_USERNAME
        }

        val saveBuilder = SaveInfo.Builder(saveType, requiredIds)
        if (usernameId != null) {
            saveBuilder.setOptionalIds(arrayOf<AutofillId>(usernameId))
        }

        val resolvedAppLabel = resolveAppLabel(this, parsed.packageName)
        val target = AutofillBindingHelper.describeTarget(
            packageName = parsed.packageName,
            webDomain = parsed.webDomain,
            resolvedAppLabel = resolvedAppLabel
        )
        val customViews = RemoteViews(packageName, R.layout.autofill_save_description).apply {
            setTextViewText(
                R.id.autofill_save_target,
                target?.let { "保存到 FSAuth · ${it.displayLabel}" } ?: "保存账号密码到 FSAuth"
            )
            setTextViewText(
                R.id.autofill_save_caption,
                "点击保存后可预览编辑标题、账号并加密写入本地凭证库"
            )
        }
        saveBuilder.setCustomDescription(CustomDescription.Builder(customViews).build())

        responseBuilder.setSaveInfo(saveBuilder.build())
        return true
    }

    companion object {
        private const val REQUEST_CODE_UNLOCK = 2001
        private const val REQUEST_CODE_PICK = 2002
        private const val REQUEST_CODE_SAVE_CONFIRM = 2003
        private const val MAX_DIRECT_SUGGESTIONS = 4

        fun resolveAppLabel(context: Context, packageName: String?): String? {
            if (packageName.isNullOrBlank()) return null
            return runCatching {
                val appInfo = context.packageManager.getApplicationInfo(packageName, 0)
                context.packageManager.getApplicationLabel(appInfo)?.toString()?.trim()
            }.getOrNull()?.takeIf { it.isNotEmpty() }
        }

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

        fun buildAuthenticatedDatasetForItem(
            context: Context,
            item: VaultItem,
            parsed: ParsedAutofillStructure,
            requireAuth: Boolean,
            isOtpOnly: Boolean,
            inlineRequest: InlineSuggestionsRequest?,
            inlineIndex: Int
        ): Dataset {
            val displayTitle = if (isOtpOnly) "${item.title} · 动态码" else item.title
            val subtitle = buildString {
                append(item.username.ifBlank { item.url.ifBlank { "FSAuth" } })
                if (!isOtpOnly && item.hasTotp) append(" · 含 2FA")
                if (requireAuth) append(" · 需验证")
            }
            val presentation = buildDropdownPresentation(context, displayTitle, subtitle)
            val builder = Dataset.Builder(presentation)

            val fillIntent = AutofillAuthActivity.createFillItemIntent(
                context = context,
                itemId = item.id,
                packageName = parsed.packageName,
                webDomain = parsed.webDomain,
                usernameIds = parsed.usernameIds,
                passwordIds = parsed.passwordIds,
                otpIds = parsed.otpIds,
                requireAuth = requireAuth
            )
            val requestCode = 4000 + ((item.id.hashCode() and 0x7FFF) + if (isOtpOnly) 10000 else 0)
            val pi = PendingIntent.getActivity(
                context,
                requestCode,
                fillIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && inlineRequest != null) {
                buildInlinePresentation(
                    context = context,
                    inlineRequest = inlineRequest,
                    index = inlineIndex,
                    title = displayTitle,
                    subtitle = item.username.ifBlank { if (isOtpOnly) "2FA 动态码" else "FSAuth" },
                    attribution = pi
                )?.let { builder.setInlinePresentation(it) }
            }

            builder.setAuthentication(pi.intentSender)
            parsed.allTargetIds.forEach { id -> builder.setValue(id, null) }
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
