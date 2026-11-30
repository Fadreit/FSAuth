package com.fsauth.app.ui.settings

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fsauth.app.BuildConfig
import com.fsauth.app.data.transfer.DuplicateStrategy
import com.fsauth.app.data.transfer.ImportPreview
import com.fsauth.app.data.transfer.ImportSourceFormat
import com.fsauth.app.data.transfer.PlaintextExportFormat
import com.fsauth.app.domain.model.AutoLockOption
import com.fsauth.app.domain.model.ClipboardClearOption
import com.fsauth.app.ui.components.EmbeddedDocumentView
import com.fsauth.app.ui.components.FSAuthBottomSheet
import com.fsauth.app.ui.components.FSAuthBrandIcon
import com.fsauth.app.ui.components.FilterCapsuleChip
import com.fsauth.app.ui.theme.FSAuthTheme
import java.time.LocalDate

@Composable
fun AutoLockPickerSheet(
    selected: AutoLockOption,
    onSelect: (AutoLockOption) -> Unit,
    onDismiss: () -> Unit
) {
    FSAuthBottomSheet(title = "自动锁定", onDismiss = onDismiss) {
        Column(
            modifier = Modifier.padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            AutoLockOption.entries.forEach { option ->
                PickerOptionRow(
                    title = option.label,
                    subtitle = option.description,
                    selected = option == selected,
                    onClick = { onSelect(option) }
                )
            }
        }
    }
}

@Composable
fun ClipboardPickerSheet(
    selected: ClipboardClearOption,
    onSelect: (ClipboardClearOption) -> Unit,
    onDismiss: () -> Unit
) {
    FSAuthBottomSheet(title = "剪贴板自动清空", onDismiss = onDismiss) {
        Column(
            modifier = Modifier.padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            ClipboardClearOption.entries.forEach { option ->
                PickerOptionRow(
                    title = option.label,
                    subtitle = option.description,
                    selected = option == selected,
                    onClick = { onSelect(option) }
                )
            }
        }
    }
}

@Composable
fun ChangeMasterPasswordSheet(
    isBusy: Boolean,
    onConfirmChange: (currentPassword: String, newPassword: String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = FSAuthTheme.colors
    var currentPassword by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }

    FSAuthBottomSheet(title = "修改主密码", onDismiss = onDismiss) {
        Text(
            text = "修改后请妥善牢记新的主密码，已保存的账号、验证器与安全笔记均不会受影响。",
            fontSize = 12.sp,
            lineHeight = 18.sp,
            color = colors.textSecondary
        )
        OutlinedTextField(
            value = currentPassword,
            onValueChange = { currentPassword = it; localError = null },
            label = { Text("当前主密码") },
            singleLine = true,
            enabled = !isBusy,
            visualTransformation = PasswordVisualTransformation(),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = newPassword,
            onValueChange = { newPassword = it; localError = null },
            label = { Text("新主密码（至少 8 位）") },
            singleLine = true,
            enabled = !isBusy,
            visualTransformation = PasswordVisualTransformation(),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = confirmPassword,
            onValueChange = { confirmPassword = it; localError = null },
            label = { Text("确认新主密码") },
            singleLine = true,
            enabled = !isBusy,
            isError = localError != null,
            visualTransformation = PasswordVisualTransformation(),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )
        if (!localError.isNullOrBlank()) {
            Text(text = localError!!, fontSize = 12.sp, color = colors.danger)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 14.dp),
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
                onClick = {
                    when {
                        currentPassword.isEmpty() -> localError = "请输入当前主密码"
                        newPassword.length < 8 -> localError = "新主密码至少 8 位"
                        newPassword != confirmPassword -> localError = "两次输入的新主密码不一致"
                        else -> onConfirmChange(currentPassword, newPassword)
                    }
                },
                enabled = !isBusy,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
            ) {
                if (isBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Text("确认修改", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/**
 * SAF document picker contract that intentionally omits `Intent.EXTRA_MIME_TYPES`.
 * Many Android / OEM file managers treat `EXTRA_MIME_TYPES` wildcard arrays as a strict whitelist
 * and grey out custom extensions like `.fsauth`. Setting wildcard `type` alone ensures
 * `.fsauth`, `.1pux`, `.csv`, and `.json` files are selectable across all ROMs.
 */
private class OpenAnyDocumentContract : ActivityResultContract<Unit, Uri?>() {
    override fun createIntent(context: Context, input: Unit): Intent {
        val openDoc = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return if (openDoc.resolveActivity(context.packageManager) != null) {
            openDoc
        } else {
            Intent(Intent.ACTION_GET_CONTENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
    }

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? {
        return if (resultCode == Activity.RESULT_OK) intent?.data else null
    }
}

private fun queryDocumentDisplayName(context: Context, uri: Uri): String {
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    val name = cursor.getString(idx)
                    if (!name.isNullOrBlank()) return name
                }
            }
        }
    }
    return uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { null } ?: "已选备份文件"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BackupImportSheet(
    initialTab: Int,
    importPreview: ImportPreview?,
    isBusy: Boolean,
    transferError: String?,
    onBeforeOpenSystemPicker: () -> Unit,
    onClearTransferError: () -> Unit,
    onExportToUri: (Uri, backupPassword: String) -> Unit,
    onPreviewImportUri: (Uri, ImportSourceFormat, backupPassword: String) -> Unit,
    onOpenQrScanForGa: () -> Unit,
    onClearImportPreview: () -> Unit,
    onCommitImport: (DuplicateStrategy) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = FSAuthTheme.colors
    val context = LocalContext.current
    var activeTab by remember(initialTab) { mutableIntStateOf(initialTab) }
    var selectedSource by remember(importPreview?.sourceFormat) {
        mutableStateOf(importPreview?.sourceFormat ?: ImportSourceFormat.FSAUTH)
    }
    var dedupStrategy by remember { mutableStateOf(DuplicateStrategy.SKIP) }
    var exportPassword by remember { mutableStateOf("") }
    var importBackupPassword by remember { mutableStateOf("") }
    var selectedFsauthUriStr by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedFsauthName by rememberSaveable { mutableStateOf<String?>(null) }
    var localError by remember { mutableStateOf<String?>(null) }

    val selectedFsauthUri = remember(selectedFsauthUriStr) {
        selectedFsauthUriStr?.let { runCatching { Uri.parse(it) }.getOrNull() }
    }
    val effectiveError = localError ?: transferError

    val exportDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            val pwd = exportPassword
            exportPassword = ""
            onExportToUri(uri, pwd)
        }
    }

    val importDocLauncher = rememberLauncherForActivityResult(
        contract = OpenAnyDocumentContract()
    ) { uri ->
        if (uri != null) {
            localError = null
            onClearTransferError()
            if (selectedSource == ImportSourceFormat.FSAUTH) {
                selectedFsauthUriStr = uri.toString()
                selectedFsauthName = queryDocumentDisplayName(context, uri)
                if (importBackupPassword.isEmpty()) {
                    onClearImportPreview()
                    localError = "已选中备份文件，请输入该 .fsauth 文件的备份密码后点击解析"
                } else {
                    onPreviewImportUri(uri, selectedSource, importBackupPassword)
                }
            } else {
                selectedFsauthUriStr = null
                selectedFsauthName = null
                onPreviewImportUri(uri, selectedSource, "")
            }
        }
    }

    FSAuthBottomSheet(title = "备份与导入", onDismiss = onDismiss) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.bgSurfaceMuted)
                .border(1.dp, colors.borderHairline, RoundedCornerShape(12.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterCapsuleChip(
                label = "导出备份",
                selected = activeTab == 0,
                onClick = { activeTab = 0; localError = null; onClearTransferError() },
                modifier = Modifier.weight(1f)
            )
            FilterCapsuleChip(
                label = "导入数据",
                selected = activeTab == 1,
                onClick = { activeTab = 1; localError = null; onClearTransferError() },
                modifier = Modifier.weight(1f)
            )
        }

        if (activeTab == 0) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(13.dp))
                    .background(colors.bgSurfaceMuted)
                    .border(1.dp, colors.borderHairline, RoundedCornerShape(13.dp))
                    .padding(13.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = "加密备份文件 (.fsauth)",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
                Text(
                    text = "包含全部账号密码、验证器、安全笔记、标签与历史密码，导出文件已加密保护。",
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    color = colors.textSecondary
                )
            }

            OutlinedTextField(
                value = exportPassword,
                onValueChange = { exportPassword = it; localError = null; onClearTransferError() },
                label = { Text("设置备份密码（可与主密码相同或独立）") },
                placeholder = { Text("请输入加密备份密码") },
                singleLine = true,
                enabled = !isBusy,
                visualTransformation = PasswordVisualTransformation(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            if (!effectiveError.isNullOrBlank()) {
                Text(text = effectiveError, fontSize = 12.sp, color = colors.danger)
            }

            Button(
                onClick = {
                    if (exportPassword.isEmpty()) {
                        localError = "请先输入备份密码"
                    } else {
                        onBeforeOpenSystemPicker()
                        exportDocLauncher.launch("FSAuth_Backup_${LocalDate.now()}.fsauth")
                    }
                },
                enabled = !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
            ) {
                if (isBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Text("选择位置并导出 .fsauth", fontWeight = FontWeight.SemiBold)
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("来源格式", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colors.textSecondary)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ImportSourceFormat.entries.forEach { src ->
                        FilterCapsuleChip(
                            label = src.label,
                            selected = selectedSource == src,
                            onClick = {
                                selectedSource = src
                                selectedFsauthUriStr = null
                                selectedFsauthName = null
                                localError = null
                                onClearImportPreview()
                            }
                        )
                    }
                }
            }

            if (selectedSource == ImportSourceFormat.FSAUTH) {
                if (selectedFsauthUri != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.bgSurfaceMuted)
                            .border(1.dp, colors.borderHairline, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "已选备份文件",
                                fontSize = 11.sp,
                                color = colors.textTertiary
                            )
                            Text(
                                text = selectedFsauthName ?: "FSAuth 备份文件",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "更换文件",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(enabled = !isBusy) {
                                    onBeforeOpenSystemPicker()
                                    importDocLauncher.launch(Unit)
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                OutlinedTextField(
                    value = importBackupPassword,
                    onValueChange = { importBackupPassword = it; localError = null; onClearTransferError() },
                    label = { Text("备份文件密码") },
                    placeholder = { Text("请输入导出该 .fsauth 文件时设置的密码") },
                    singleLine = true,
                    enabled = !isBusy,
                    visualTransformation = PasswordVisualTransformation(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (selectedSource == ImportSourceFormat.GOOGLE_AUTHENTICATOR && importPreview == null) {
                OutlinedButton(
                    onClick = onOpenQrScanForGa,
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("扫描 Google 验证器迁移二维码", color = colors.textPrimary)
                }
            } else if (selectedSource == ImportSourceFormat.FSAUTH && selectedFsauthUri != null) {
                OutlinedButton(
                    onClick = {
                        if (importBackupPassword.isEmpty()) {
                            localError = "请先输入该 .fsauth 文件的备份密码"
                        } else {
                            localError = null
                            onClearTransferError()
                            onPreviewImportUri(selectedFsauthUri, selectedSource, importBackupPassword)
                        }
                    },
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("解密并预览已选 .fsauth 文件", color = colors.textPrimary)
                }
            } else {
                OutlinedButton(
                    onClick = {
                        onBeforeOpenSystemPicker()
                        importDocLauncher.launch(Unit)
                    },
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = "选择导入文件 (${selectedSource.label})",
                        color = colors.textPrimary
                    )
                }
            }

            if (!effectiveError.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.dangerSoft)
                        .border(1.dp, colors.danger.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 11.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = effectiveError,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = colors.danger
                    )
                }
            }

            if (importPreview != null) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("导入预览与重复项处理", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colors.textSecondary)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.bgSurfaceMuted)
                            .border(1.dp, colors.borderHairline, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val summaryText = buildString {
                            append("检测到 ${importPreview.loginCount} 条账密、${importPreview.totpCount} 个验证器、${importPreview.noteCount} 条笔记")
                            if (importPreview.passkeyCount > 0) {
                                append("、${importPreview.passkeyCount} 个通行密钥")
                            }
                        }
                        Text(
                            text = summaryText,
                            fontSize = 12.sp,
                            color = colors.textPrimary
                        )
                        if (importPreview.duplicateTitles.isNotEmpty()) {
                            val sample = importPreview.duplicateTitles.take(3).joinToString(", ")
                            val suffix = if (importPreview.duplicateTitles.size > 3) " 等" else ""
                            Text(
                                text = "包含 ${importPreview.duplicateTitles.size} 条重复项（$sample$suffix）",
                                fontSize = 12.sp,
                                color = colors.warning
                            )
                        } else {
                            Text("未检测到重复项", fontSize = 12.sp, color = colors.success)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DuplicateStrategy.entries.forEach { strategy ->
                            FilterCapsuleChip(
                                label = strategy.label,
                                selected = dedupStrategy == strategy,
                                onClick = { dedupStrategy = strategy }
                            )
                        }
                    }
                }
            }

            Button(
                onClick = { onCommitImport(dedupStrategy) },
                enabled = !isBusy && importPreview != null && importPreview.totalCount > 0,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
            ) {
                if (isBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Text("确认导入", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
fun PlaintextExportSheet(
    isBusy: Boolean,
    transferError: String?,
    onBeforeOpenSystemPicker: () -> Unit,
    onClearTransferError: () -> Unit,
    onExportPlaintext: (Uri, PlaintextExportFormat, masterPassword: String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = FSAuthTheme.colors
    var masterPassword by remember { mutableStateOf("") }
    var selectedFormat by remember { mutableStateOf(PlaintextExportFormat.CSV) }
    var localError by remember { mutableStateOf<String?>(null) }
    val effectiveError = localError ?: transferError

    val saveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(selectedFormat.mimeType)
    ) { uri ->
        if (uri != null) {
            val pwd = masterPassword
            masterPassword = ""
            onExportPlaintext(uri, selectedFormat, pwd)
        }
    }

    FSAuthBottomSheet(title = "导出明文", onDismiss = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.dangerSoft)
                .border(1.dp, colors.danger.copy(alpha = 0.28f), RoundedCornerShape(12.dp))
                .padding(12.dp)
        ) {
            Text(
                text = "导出的 CSV / JSON 文件未经加密，任何读取该文件的人均可查看明文密码。请仅在迁移数据时使用，并在完成后彻底删除。",
                fontSize = 12.sp,
                lineHeight = 18.sp,
                color = colors.textPrimary
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PlaintextExportFormat.entries.forEach { fmt ->
                FilterCapsuleChip(
                    label = fmt.label,
                    selected = selectedFormat == fmt,
                    onClick = { selectedFormat = fmt },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        OutlinedTextField(
            value = masterPassword,
            onValueChange = { masterPassword = it; localError = null; onClearTransferError() },
            label = { Text("二次验证主密码") },
            placeholder = { Text("请输入当前主密码") },
            singleLine = true,
            enabled = !isBusy,
            isError = effectiveError != null,
            visualTransformation = PasswordVisualTransformation(),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )

        if (!effectiveError.isNullOrBlank()) {
            Text(text = effectiveError, fontSize = 12.sp, color = colors.danger)
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 14.dp),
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
                onClick = {
                    if (masterPassword.isEmpty()) {
                        localError = "请先输入主密码进行二次验证"
                    } else {
                        onBeforeOpenSystemPicker()
                        saveLauncher.launch("FSAuth_Plaintext_${LocalDate.now()}.${selectedFormat.extension}")
                    }
                },
                enabled = !isBusy,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.dangerSoft,
                    contentColor = colors.danger
                )
            ) {
                if (isBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Text("导出 ${selectedFormat.extension.uppercase()}", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
fun AutofillGuideSheet(onDismiss: () -> Unit) {
    val colors = FSAuthTheme.colors
    val context = LocalContext.current
    val supportsSystemPasskey = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE
    val guides = listOf(
        "通行密钥（Passkey · Android 14+）" to if (supportsSystemPasskey) {
            "系统设置 → 密码、通行密钥与自动填充 → 勾选 FSAuth 作为通行密钥提供方，即可在浏览器与应用本地保存并使用通行密钥。"
        } else {
            "当前系统版本低于 Android 14，系统级通行密钥接管需 Android 14 及以上；本地通行密钥记录与 .fsauth 加密备份仍可正常使用。"
        },
        "HyperOS / MIUI" to "设置 → 更多设置 → 语言与输入法 → 自动填充服务选择 FSAuth，并开启后台弹出界面权限。",
        "ColorOS / Realme UI" to "设置 → 系统设置 → 键盘与输入法 → 自动填充服务选择 FSAuth。",
        "OriginOS / HarmonyOS" to "系统与更新 → 语言和输入法 → 自动填充服务切换为 FSAuth。"
    )

    FSAuthBottomSheet(title = "自动填充与通行密钥设置", onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                guides.forEach { (rom, desc) ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.bgSurfaceMuted)
                            .border(1.dp, colors.borderHairline, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(rom, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                        Text(desc, fontSize = 12.sp, lineHeight = 17.sp, color = colors.textSecondary)
                    }
                }
            }

            if (supportsSystemPasskey) {
                OutlinedButton(
                    onClick = {
                        runCatching {
                            val intent = Intent(android.provider.Settings.ACTION_CREDENTIAL_PROVIDER).apply {
                                data = Uri.parse("package:${context.packageName}")
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(intent)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("前往系统开启通行密钥服务", color = colors.primary, fontWeight = FontWeight.SemiBold)
                }
            }

            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
            ) {
                Text("我知道了", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun AboutFSAuthSheet(
    onOpenGitHub: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = FSAuthTheme.colors
    var selectedTab by remember { mutableIntStateOf(0) }
    val versionText = "v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})"

    FSAuthBottomSheet(title = "关于 FSAuth", onDismiss = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FSAuthBrandIcon(size = 48.dp, cornerRadius = 14.dp)
            Text(
                text = "FSAuth",
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.primarySoft)
                    .border(1.dp, colors.primarySoftBorder, CircleShape)
                    .padding(horizontal = 10.dp, vertical = 3.dp)
            ) {
                Text(
                    text = versionText,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.primary
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.bgSurfaceMuted)
                .border(1.dp, colors.borderHairline, RoundedCornerShape(12.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            FilterCapsuleChip("简介", selectedTab == 0, { selectedTab = 0 }, Modifier.weight(1f))
            FilterCapsuleChip("更新日志", selectedTab == 1, { selectedTab = 1 }, Modifier.weight(1f))
            FilterCapsuleChip("协议隐私", selectedTab == 2, { selectedTab = 2 }, Modifier.weight(1f))
            FilterCapsuleChip("开源许可", selectedTab == 3, { selectedTab = 3 }, Modifier.weight(1f))
        }

        when (selectedTab) {
            0 -> EmbeddedDocumentView(assetPath = "docs/README.md")
            1 -> EmbeddedDocumentView(assetPath = "docs/CHANGELOG.md")
            2 -> EmbeddedDocumentView(assetPath = "docs/USER_AGREEMENT.md")
            else -> EmbeddedDocumentView(assetPath = "docs/LICENSE.txt", isPlainText = true)
        }

        OutlinedButton(
            onClick = onOpenGitHub,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 14.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text("前往 GitHub 项目主页", color = colors.textPrimary)
        }
    }
}

@Composable
fun CheckUpdateSheet(
    onOpenReleases: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = FSAuthTheme.colors

    FSAuthBottomSheet(title = "当前版本", onDismiss = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FSAuthBrandIcon(size = 48.dp, cornerRadius = 14.dp)
            Text(
                text = "FSAuth",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.primarySoft)
                    .border(1.dp, colors.primarySoftBorder, CircleShape)
                    .padding(horizontal = 10.dp, vertical = 3.dp)
            ) {
                Text(
                    text = "v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.primary
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(13.dp))
                .background(colors.bgSurfaceMuted)
                .border(1.dp, colors.borderHairline, RoundedCornerShape(13.dp))
                .padding(13.dp)
        ) {
            Text(
                text = "FSAuth 坚持离线设计，不申请网络权限，也不会在后台自动检查更新。你可以随时前往 GitHub Releases 查看并获取最新版本。",
                fontSize = 12.sp,
                lineHeight = 18.sp,
                color = colors.textSecondary
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("关闭", color = colors.textPrimary)
            }
            Button(
                onClick = onOpenReleases,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
            ) {
                Text("前往 Releases", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun PickerOptionRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = FSAuthTheme.colors
    val shape = RoundedCornerShape(13.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) colors.primarySoft else colors.bgSurfaceMuted)
            .border(1.dp, if (selected) colors.primary else colors.borderHairline, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) colors.primary else colors.textPrimary
            )
            Text(
                text = subtitle,
                fontSize = 11.5.sp,
                color = colors.textSecondary
            )
        }
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = "已选中",
                tint = colors.primary
            )
        }
    }
}
