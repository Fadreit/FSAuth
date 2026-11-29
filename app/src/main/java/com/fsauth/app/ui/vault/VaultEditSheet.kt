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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fsauth.app.data.repository.BrandCatalog
import com.fsauth.app.data.repository.DomainMatcher
import com.fsauth.app.data.repository.VaultItemDraft
import com.fsauth.app.domain.model.VaultItem
import com.fsauth.app.domain.model.VaultItemType
import com.fsauth.app.domain.util.PasswordGenConfig
import com.fsauth.app.domain.util.PasswordGenerator
import com.fsauth.app.ui.components.BrandIconBadge
import com.fsauth.app.ui.components.BrandIconPickerSheet
import com.fsauth.app.ui.components.FSAuthBottomSheet
import com.fsauth.app.ui.components.FilterCapsuleChip
import com.fsauth.app.ui.theme.FSAuthTheme

@Composable
fun VaultEditSheet(
    initialType: VaultItemType,
    initialGeneratedPassword: String,
    editingItem: VaultItem? = null,
    prefillTotpSecret: String = "",
    onDismiss: () -> Unit,
    onSave: (VaultItemDraft) -> Unit
) {
    val colors = FSAuthTheme.colors
    val isEditing = editingItem != null
    var selectedType by remember(initialType, editingItem?.id) {
        mutableStateOf(editingItem?.type ?: initialType)
    }
    var title by remember(editingItem?.id) { mutableStateOf(editingItem?.title.orEmpty()) }
    var username by remember(editingItem?.id) { mutableStateOf(editingItem?.username.orEmpty()) }
    var password by remember(editingItem?.id) {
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
    var showIconPicker by remember { mutableStateOf(false) }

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
                        onClick = { selectedType = VaultItemType.LOGIN },
                        modifier = Modifier.weight(1f)
                    )
                    FilterCapsuleChip(
                        label = "验证器",
                        selected = selectedType == VaultItemType.TOTP,
                        onClick = { selectedType = VaultItemType.TOTP },
                        modifier = Modifier.weight(1f)
                    )
                    FilterCapsuleChip(
                        label = "安全笔记",
                        selected = selectedType == VaultItemType.NOTE,
                        onClick = { selectedType = VaultItemType.NOTE },
                        modifier = Modifier.weight(1f)
                    )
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
                    onValueChange = { title = it },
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
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("密码", fontSize = 12.sp, color = colors.textSecondary, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "随机生成",
                                fontSize = 12.sp,
                                color = colors.primary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable {
                                    password = PasswordGenerator.generate(PasswordGenConfig())
                                }
                            )
                        }
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    OutlinedTextField(
                        value = totpSecret,
                        onValueChange = { totpSecret = it },
                        label = { Text("两步验证密钥（选填）") },
                        placeholder = { Text("输入密钥或粘贴验证器链接") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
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
                    OutlinedTextField(
                        value = totpSecret,
                        onValueChange = { totpSecret = it },
                        label = { Text("验证器密钥") },
                        placeholder = { Text("输入密钥或粘贴验证器链接") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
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
                                totpSecret = totpSecret,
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
}
