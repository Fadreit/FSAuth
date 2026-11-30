package com.fsauth.app.ui.vault

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fsauth.app.domain.model.PasskeyCredential
import com.fsauth.app.ui.components.AnimatedCopyChip
import com.fsauth.app.ui.components.BrandIconBadge
import com.fsauth.app.ui.components.FSAuthBottomSheet
import com.fsauth.app.ui.components.MicroTagBadge
import com.fsauth.app.ui.theme.FSAuthTheme

@Composable
fun PasskeyDetailSheet(
    passkey: PasskeyCredential,
    onCopy: (label: String, value: String) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = FSAuthTheme.colors
    var confirmDelete by remember(passkey.credentialId) { mutableStateOf(false) }

    FSAuthBottomSheet(title = "通行密钥详情", onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                BrandIconBadge(
                    brandKey = passkey.brandKey,
                    fallbackTitle = passkey.rpName.ifBlank { passkey.rpId },
                    size = 44.dp,
                    cornerRadius = 13.dp
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = passkey.rpName.ifBlank { passkey.rpId },
                            fontSize = 16.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        MicroTagBadge(label = "通行密钥", accent = true)
                    }
                    Text(
                        text = "创建于 ${passkey.createdAt}",
                        fontSize = 11.5.sp,
                        color = colors.textTertiary
                    )
                }
            }

            PasskeyMetaRow(
                label = "所属网站",
                value = passkey.rpId,
                monospace = true,
                onCopy = { onCopy("网站域名", passkey.rpId) }
            )

            PasskeyMetaRow(
                label = "用户名",
                value = passkey.userName,
                monospace = false,
                onCopy = { onCopy("用户名", passkey.userName) }
            )

            PasskeyMetaRow(
                label = "密钥标识",
                value = passkey.credentialId,
                monospace = true,
                onCopy = { onCopy("密钥标识", passkey.credentialId) }
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.bgSurfaceMuted)
                    .border(1.dp, colors.borderHairline, RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("使用次数", fontSize = 12.sp, color = colors.textSecondary)
                    Text(
                        text = "${passkey.signCount} 次",
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        color = colors.textPrimary
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("保存方式", fontSize = 12.sp, color = colors.textSecondary)
                    Text(
                        text = "仅存本机 · 已加密",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.success
                    )
                }
            }

            if (confirmDelete) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.dangerSoft)
                        .border(1.dp, colors.danger.copy(alpha = 0.28f), RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "删除后无法恢复（除非已导出加密备份）。确定要删除「${passkey.rpName}」的通行密钥吗？",
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                        color = colors.danger
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { confirmDelete = false },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("取消", color = colors.textPrimary)
                        }
                        Button(
                            onClick = onDelete,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.danger)
                        ) {
                            Text("确认删除", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            } else {
                OutlinedButton(
                    onClick = { confirmDelete = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("删除通行密钥", color = colors.danger, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun PasskeyMetaRow(
    label: String,
    value: String,
    monospace: Boolean,
    onCopy: () -> Unit
) {
    val colors = FSAuthTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.textSecondary
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.bgSurfaceMuted)
                .border(1.dp, colors.borderHairline, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = value,
                fontSize = if (monospace) 12.5.sp else 13.5.sp,
                fontFamily = if (monospace) FontFamily.Monospace else FontFamily.SansSerif,
                fontWeight = FontWeight.Medium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            AnimatedCopyChip(onCopy = onCopy)
        }
    }
}

@Composable
fun CreateLocalPasskeySheet(
    onCreate: (rpId: String, rpName: String, userName: String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = FSAuthTheme.colors
    var rpId by remember { mutableStateOf("") }
    var rpName by remember { mutableStateOf("") }
    var userName by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    FSAuthBottomSheet(title = "添加通行密钥", onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.primarySoft)
                    .border(1.dp, colors.primarySoftBorder, RoundedCornerShape(12.dp))
                    .padding(12.dp)
            ) {
                Text(
                    text = "在系统设置中开启 FSAuth 通行密钥服务后，访问支持免密登录的网站或应用时会自动提示保存。你也可以在此手动添加。",
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    color = colors.textPrimary
                )
            }

            OutlinedTextField(
                value = rpId,
                onValueChange = { rpId = it; error = null },
                label = { Text("网站域名") },
                placeholder = { Text("例如：github.com") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = rpName,
                onValueChange = { rpName = it },
                label = { Text("网站或应用名称（选填）") },
                placeholder = { Text("例如：GitHub") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = userName,
                onValueChange = { userName = it; error = null },
                label = { Text("用户名 / 邮箱") },
                placeholder = { Text("例如：user@example.com") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            if (!error.isNullOrBlank()) {
                Text(text = error!!, fontSize = 12.sp, color = colors.danger)
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 14.dp),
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
                        if (rpId.trim().isEmpty()) {
                            error = "请输入网站域名，例如 github.com"
                            return@Button
                        }
                        if (userName.trim().isEmpty()) {
                            error = "请输入用户名或邮箱"
                            return@Button
                        }
                        onCreate(rpId.trim(), rpName.trim(), userName.trim())
                    },
                    modifier = Modifier.weight(2f),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                ) {
                    Text("保存通行密钥", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
