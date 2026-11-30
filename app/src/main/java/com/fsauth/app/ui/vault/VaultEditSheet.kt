package com.fsauth.app.ui.vault

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fsauth.app.crypto.TotpEngine
import com.fsauth.app.data.repository.BrandCatalog
import com.fsauth.app.data.repository.DomainMatcher
import com.fsauth.app.data.repository.VaultItemDraft
import com.fsauth.app.data.transfer.FormTotpQrParser
import com.fsauth.app.data.transfer.FormTotpQrResult
import com.fsauth.app.domain.model.VaultItem
import com.fsauth.app.domain.model.VaultItemType
import com.fsauth.app.domain.util.PasswordGenConfig
import com.fsauth.app.service.OfflineQrDecoder
import com.fsauth.app.ui.authenticator.QrScanSheet
import com.fsauth.app.ui.components.BrandIconBadge
import com.fsauth.app.ui.components.BrandIconPickerSheet
import com.fsauth.app.ui.components.FSAuthBottomSheet
import com.fsauth.app.ui.components.FilterCapsuleChip
import com.fsauth.app.ui.theme.FSAuthTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun VaultEditSheet(
    initialType: VaultItemType,
    initialGeneratedPassword: String,
    genConfig: PasswordGenConfig,
    genPreview: String,
    editingItem: VaultItem? = null,
    prefillTotpSecret: String = "",
    onUpdateGeneratorConfig: ((PasswordGenConfig) -> PasswordGenConfig) -> Unit,
    onEditGeneratorPreview: (String) -> Unit,
    onRegeneratePassword: () -> Unit,
    onBeforeOpenGallery: () -> Unit = {},
    onDismiss: () -> Unit,
    onSave: (VaultItemDraft) -> Unit
) {
    val colors = FSAuthTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isEditing = editingItem != null
    val canSwitchLoginAndTotp = !isEditing || editingItem?.type != VaultItemType.NOTE

    var selectedType by remember(initialType, editingItem?.id) {
        mutableStateOf(editingItem?.type ?: initialType)
    }
    var title by remember(editingItem?.id) { mutableStateOf(editingItem?.title.orEmpty()) }
    var username by remember(editingItem?.id) { mutableStateOf(editingItem?.username.orEmpty()) }
    var password by remember(editingItem?.id) {
        // When editing a TOTP item and upgrading to LOGIN, leave password blank for user input.
        mutableStateOf(editingItem?.password ?: initialGeneratedPassword)
    }
    var url by remember(editingItem?.id) { mutableStateOf(editingItem?.url.orEmpty()) }
    var packageName by remember(editingItem?.id) { mutableStateOf(editingItem?.packageName.orEmpty()) }
    var totpSecret by remember(editingItem?.id, prefillTotpSecret) {
        mutableStateOf(editingItem?.totpSecret ?: prefillTotpSecret)
    }
    var tagsInput by remember(editingItem?.id) {
        mutableStateOf(editingItem?.tags?.joinToString(", ").orEmpty())
    }
    var noteContent by remember(editingItem?.id) { mutableStateOf(editingItem?.noteContent.orEmpty()) }
    var formError by remember(editingItem?.id) { mutableStateOf<String?>(null) }

    var showIconPicker by remember { mutableStateOf(false) }
    var showPasswordGenerator by remember { mutableStateOf(false) }
    var showQrScanner by remember { mutableStateOf(false) }
    var qrScanError by remember { mutableStateOf<String?>(null) }
    var qrScanResetKey by remember { mutableIntStateOf(0) }

    var customBrandKey by remember(editingItem?.id) {
        val initialCustom = editingItem?.let { item ->
            val knownSpec = BrandCatalog.findByKey(item.brandKey)
            val autoKey = DomainMatcher.inferBrandKey(item.title, item.url, item.packageName, item.type)
            if (knownSpec != null && knownSpec.key != autoKey) knownSpec.key else null
        }
        mutableStateOf(initialCustom)
    }

    val autoResolvedBrandKey = remember(title, url, packageName, selectedType) {
        DomainMatcher.inferBrandKey(
            title = title,
            url = url,
            packageName = packageName,
            type = selectedType
        )
    }
    val effectiveBrandKey = customBrandKey ?: autoResolvedBrandKey

    fun applyScannedQrPayload(rawPayload: String) {
        when (val parsed = FormTotpQrParser.parse(rawPayload)) {
            is FormTotpQrResult.Success -> {
                totpSecret = parsed.totpSecretOrUri
                if (title.isBlank() && parsed.suggestedTitle.isNotBlank()) {
                    title = parsed.suggestedTitle
                }
                if (username.isBlank() && parsed.suggestedUsername.isNotBlank()) {
                    username = parsed.suggestedUsername
                }
                formError = null
                qrScanError = null
                showQrScanner = false
            }

            is FormTotpQrResult.BatchMigrationRejected -> {
                qrScanError = "检测到 Google 验证器批量迁移码（共 ${parsed.count} 项），请前往设置 → 导入数据批量导入"
                qrScanResetKey++
            }

            is FormTotpQrResult.Invalid -> {
                qrScanError = parsed.message
                qrScanResetKey++
            }
        }
    }

    FSAuthBottomSheet(title = if (isEditing) "编辑凭证" else "新建", onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!isEditing) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterCapsuleChip(
                        label = "账号密码",
                        selected = selectedType == VaultItemType.LOGIN,
                        onClick = { selectedType = VaultItemType.LOGIN; formError = null },
                        modifier = Modifier.weight(1f)
                    )
                    FilterCapsuleChip(
                        label = "验证器",
                        selected = selectedType == VaultItemType.TOTP,
                        onClick = { selectedType = VaultItemType.TOTP; formError = null },
                        modifier = Modifier.weight(1f)
                    )
                    FilterCapsuleChip(
                        label = "安全笔记",
                        selected = selectedType == VaultItemType.NOTE,
                        onClick = { selectedType = VaultItemType.NOTE; formError = null },
                        modifier = Modifier.weight(1f)
                    )
                }
            } else if (canSwitchLoginAndTotp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterCapsuleChip(
                        label = "账号密码 + 2FA",
                        selected = selectedType == VaultItemType.LOGIN,
                        onClick = { selectedType = VaultItemType.LOGIN; formError = null },
                        modifier = Modifier.weight(1f)
                    )
                    FilterCapsuleChip(
                        label = "独立验证器",
                        selected = selectedType == VaultItemType.TOTP,
                        onClick = { selectedType = VaultItemType.TOTP; formError = null },
                        modifier = Modifier.weight(1f)
                    )
                }

                if (editingItem?.type == VaultItemType.TOTP && selectedType == VaultItemType.TOTP) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(11.dp))
                            .background(colors.primarySoft)
                            .border(1.dp, colors.primarySoftBorder, RoundedCornerShape(11.dp))
                            .clickable {
                                selectedType = VaultItemType.LOGIN
                                formError = null
                            }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "需要同时保存账号密码？点此升级为「密码 + 2FA」",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.primary
                        )
                    }
                } else if (editingItem?.type == VaultItemType.LOGIN &&
                    editingItem.password.isNotEmpty() &&
                    selectedType == VaultItemType.TOTP
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(11.dp))
                            .background(colors.warningSoft)
                            .border(1.dp, colors.warning.copy(alpha = 0.28f), RoundedCornerShape(11.dp))
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                    ) {
                        Text(
                            text = "保存为独立验证器后将清空原有密码（原密码会自动归档至密码历史）",
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            color = colors.textPrimary
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(15.dp))
                        .clickable { showIconPicker = true },
                    contentAlignment = Alignment.Center
                ) {
                    BrandIconBadge(
                        brandKey = effectiveBrandKey,
                        fallbackTitle = title.ifBlank {
                            when (selectedType) {
                                VaultItemType.LOGIN -> "新"
                                VaultItemType.TOTP -> "验"
                                VaultItemType.NOTE -> "笔"
                            }
                        },
                        size = 50.dp,
                        cornerRadius = 14.dp
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(colors.bgSurface)
                            .border(1.dp, colors.borderStrong, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "更换图标",
                            tint = colors.primary,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; formError = null },
                    label = { Text("标题") },
                    placeholder = { Text("如：GitHub、支付宝、恢复码") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
            }

            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text(if (selectedType == VaultItemType.NOTE) "摘要" else "用户名 / 邮箱") },
                placeholder = { Text(if (selectedType == VaultItemType.NOTE) "简短说明" else "user@example.com") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            when (selectedType) {
                VaultItemType.LOGIN -> {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("密码", fontSize = 12.sp, color = colors.textSecondary, fontWeight = FontWeight.SemiBold)
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        onRegeneratePassword()
                                        showPasswordGenerator = true
                                    }
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Key,
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "密码生成器",
                                    fontSize = 12.sp,
                                    color = colors.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            placeholder = { Text("请输入密码或点击密码生成器") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    TotpSecretFieldWithScanner(
                        value = totpSecret,
                        onValueChange = { totpSecret = it; formError = null },
                        label = "两步验证密钥（选填）",
                        placeholder = "输入密钥、粘贴链接或扫码获取",
                        onOpenScanner = {
                            qrScanError = null
                            qrScanResetKey = 0
                            showQrScanner = true
                        }
                    )

                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        label = { Text("关联网址（选填）") },
                        placeholder = { Text("https://example.com") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = packageName,
                        onValueChange = { packageName = it },
                        label = { Text("Android 应用包名（选填，用于自动填充精准匹配）") },
                        placeholder = { Text("com.github.android") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = noteContent,
                        onValueChange = { noteContent = it },
                        label = { Text("备注（选填）") },
                        placeholder = { Text("补充说明...") },
                        minLines = 2,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                VaultItemType.TOTP -> {
                    TotpSecretFieldWithScanner(
                        value = totpSecret,
                        onValueChange = { totpSecret = it; formError = null },
                        label = "验证器密钥",
                        placeholder = "输入密钥、粘贴链接或扫码获取",
                        onOpenScanner = {
                            qrScanError = null
                            qrScanResetKey = 0
                            showQrScanner = true
                        }
                    )
                    OutlinedTextField(
                        value = noteContent,
                        onValueChange = { noteContent = it },
                        label = { Text("备注（选填）") },
                        minLines = 2,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                VaultItemType.NOTE -> {
                    OutlinedTextField(
                        value = noteContent,
                        onValueChange = { noteContent = it },
                        label = { Text("内容") },
                        placeholder = { Text("输入笔记内容...") },
                        minLines = 4,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            OutlinedTextField(
                value = tagsInput,
                onValueChange = { tagsInput = it },
                label = { Text("标签（逗号分隔，选填）") },
                placeholder = { Text("如：开发, 金融, 日常") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            if (!formError.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.dangerSoft)
                        .border(1.dp, colors.danger.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 11.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = formError!!,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = colors.danger
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("取消", color = colors.textPrimary)
                }
                Button(
                    onClick = {
                        val trimmedTotp = totpSecret.trim()
                        if (selectedType == VaultItemType.TOTP && trimmedTotp.isEmpty()) {
                            formError = "独立验证器必须填写或扫码获取 2FA 密钥"
                            return@Button
                        }
                        if (trimmedTotp.isNotEmpty() && !TotpEngine.isValidSecretOrUri(trimmedTotp)) {
                            formError = "两步验证密钥格式无效，请检查或重新扫码"
                            return@Button
                        }

                        val parsedTags = tagsInput
                            .split(',', '，', ';')
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                            .distinct()
                        onSave(
                            VaultItemDraft(
                                id = editingItem?.id,
                                type = selectedType,
                                title = title,
                                username = username,
                                password = password,
                                url = url,
                                packageName = packageName,
                                totpSecret = trimmedTotp,
                                noteContent = noteContent,
                                tags = parsedTags,
                                starred = editingItem?.starred ?: false,
                                brandKey = customBrandKey
                            )
                        )
                    },
                    modifier = Modifier.weight(2f),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                ) {
                    Text("保存", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    if (showIconPicker) {
        BrandIconPickerSheet(
            selectedBrandKey = customBrandKey,
            autoResolvedBrandKey = autoResolvedBrandKey,
            fallbackTitle = title,
            onSelectBrandKey = { chosen -> customBrandKey = chosen },
            onDismiss = { showIconPicker = false }
        )
    }

    if (showPasswordGenerator) {
        PasswordGeneratorSheet(
            config = genConfig,
            preview = genPreview,
            confirmButtonText = "使用此密码",
            onUpdateConfig = onUpdateGeneratorConfig,
            onEditPreview = onEditGeneratorPreview,
            onRegenerate = onRegeneratePassword,
            onConfirm = { generated ->
                password = generated
                showPasswordGenerator = false
            },
            onDismiss = { showPasswordGenerator = false }
        )
    }

    if (showQrScanner) {
        QrScanSheet(
            title = "扫描 2FA 二维码",
            showManualInput = false,
            errorMessage = qrScanError,
            scanResetKey = qrScanResetKey,
            onBeforeOpenGallery = onBeforeOpenGallery,
            onQrDetected = { raw -> applyScannedQrPayload(raw) },
            onPickGalleryUri = { uri ->
                scope.launch {
                    val decoded = withContext(Dispatchers.IO) {
                        OfflineQrDecoder.decodeFromUri(context, uri)
                    }
                    if (decoded != null) {
                        applyScannedQrPayload(decoded)
                    } else {
                        qrScanError = "图片中未识别到有效二维码"
                        qrScanResetKey++
                    }
                }
            },
            onDismiss = {
                qrScanError = null
                showQrScanner = false
            }
        )
    }
}

@Composable
private fun TotpSecretFieldWithScanner(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    onOpenScanner: () -> Unit
) {
    val colors = FSAuthTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            placeholder = { Text(placeholder) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1f)
        )
        Box(
            modifier = Modifier
                .padding(top = 6.dp)
                .size(width = 52.dp, height = 54.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.primarySoft)
                .border(1.dp, colors.primarySoftBorder, RoundedCornerShape(12.dp))
                .clickable(onClick = onOpenScanner),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.QrCodeScanner,
                contentDescription = "扫码获取 2FA 密钥",
                tint = colors.primary,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}
