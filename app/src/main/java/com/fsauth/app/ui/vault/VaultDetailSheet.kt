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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fsauth.app.crypto.TotpEngine
import com.fsauth.app.domain.model.VaultItem
import com.fsauth.app.domain.model.VaultItemType
import com.fsauth.app.ui.components.AnimatedCopyChip
import com.fsauth.app.ui.components.AnimatedCopyPrimaryButton
import com.fsauth.app.ui.components.BrandAvatar
import com.fsauth.app.ui.components.ColorizedPasswordText
import com.fsauth.app.ui.components.FSAuthBottomSheet
import com.fsauth.app.ui.components.MicroTagBadge
import com.fsauth.app.ui.components.TotpCountdownRing
import com.fsauth.app.ui.theme.FSAuthTheme

@Composable
fun VaultDetailSheet(
    item: VaultItem,
    totpEpochSeconds: Long,
    totpRemainingSeconds: Int,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onToggleStar: () -> Unit,
    onCopy: (label: String, value: String, isTotp: Boolean, totpSecret: String?) -> Unit,
    onExportTotpQr: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = FSAuthTheme.colors
    var revealPassword by remember(item.id) { mutableStateOf(false) }
    var showHistory by remember(item.id) { mutableStateOf(false) }
    var totpCopyTick by remember(item.id) { mutableIntStateOf(0) }

    val isNote = item.type == VaultItemType.NOTE
    val isTotpOnly = item.type == VaultItemType.TOTP
    val totpCode = if (item.hasTotp) {
        TotpEngine.generateCode(item.totpSecret, totpEpochSeconds)
    } else ""

    FSAuthBottomSheet(title = "凭证详情", onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Identity Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    BrandAvatar(item = item, size = 44.dp)
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = item.title,
                                fontSize = 16.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            if (item.hasTotp) {
                                MicroTagBadge(label = "2FA", accent = true)
                            }
                        }
                        Text(
                            text = "更新于 ${item.updatedAt}",
                            fontSize = 11.5.sp,
                            color = colors.textTertiary
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(colors.bgSurfaceMuted)
                        .border(1.dp, colors.borderHairline, RoundedCornerShape(11.dp))
                        .clickable(onClick = onToggleStar),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (item.starred) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                        contentDescription = "星标",
                        tint = if (item.starred) Color(0xFFF59E0B) else colors.textTertiary,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }

            // Account / Summary
            DetailFieldSection(label = if (isNote) "摘要" else "用户名 / 邮箱") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.bgSurfaceMuted)
                        .border(1.dp, colors.borderHairline, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = item.username,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    AnimatedCopyChip(
                        onCopy = { onCopy("账号", item.username, false, null) }
                    )
                }
            }

            // Password Section
            if (!isNote && !isTotpOnly) {
                DetailFieldSection(
                    label = "密码",
                    trailingActionText = if (revealPassword) "隐藏" else "显示",
                    onTrailingAction = { revealPassword = !revealPassword }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.pwBg)
                            .border(1.dp, colors.borderHairline, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            if (revealPassword) {
                                ColorizedPasswordText(password = item.password, fontSize = 14.5.sp)
                            } else {
                                Text(
                                    text = "••••••••••••••••",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 14.5.sp,
                                    color = colors.textPrimary
                                )
                            }
                        }
                        AnimatedCopyPrimaryButton(
                            onCopy = { onCopy("${item.title} 密码", item.password, false, null) }
                        )
                    }
                }
            }

            // Bound TOTP Code
            if (item.hasTotp) {
                DetailFieldSection(
                    label = "两步验证码 · ${totpRemainingSeconds} 秒后刷新",
                    trailingActionText = "导出二维码",
                    onTrailingAction = onExportTotpQr
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(13.dp))
                            .background(colors.bgSurfaceMuted)
                            .border(1.dp, colors.borderHairline, RoundedCornerShape(13.dp))
                            .clickable {
                                onCopy("${item.title} 验证码", totpCode, true, item.totpSecret)
                                totpCopyTick++
                            }
                            .padding(horizontal = 13.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = totpCode,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 21.sp,
                                letterSpacing = 1.4.sp,
                                color = if (totpRemainingSeconds <= 5) colors.danger else colors.primary
                            )
                            TotpCountdownRing(remainingSeconds = totpRemainingSeconds)
                        }
                        AnimatedCopyChip(
                            accent = true,
                            externalTrigger = totpCopyTick,
                            onCopy = { onCopy("${item.title} 验证码", totpCode, true, item.totpSecret) }
                        )
                    }
                }
            }

            // Secure Note Body
            if (isNote) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "笔记内容",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textSecondary
                        )
                        AnimatedCopyChip(
                            onCopy = { onCopy("笔记内容", item.noteContent, false, null) }
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.pwBg)
                            .border(1.dp, colors.borderHairline, RoundedCornerShape(12.dp))
                            .padding(12.dp)
                    ) {
                        Text(
                            text = item.noteContent,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.5.sp,
                            lineHeight = 19.sp,
                            color = colors.textPrimary
                        )
                    }
                }
            }

            // URL & Package
            if (item.url.isNotBlank() || item.packageName.isNotBlank()) {
                DetailFieldSection(label = "关联网站与应用") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.bgSurfaceMuted)
                            .border(1.dp, colors.borderHairline, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (item.url.isNotBlank()) {
                            Text(
                                text = "网址：${item.url}",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                color = colors.primary
                            )
                        }
                        if (item.packageName.isNotBlank()) {
                            Text(
                                text = "包名：${item.packageName}",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            }

            // Note remark
            if (!isNote && item.noteContent.isNotBlank()) {
                DetailFieldSection(label = "备注") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.bgSurfaceMuted)
                            .border(1.dp, colors.borderHairline, RoundedCornerShape(12.dp))
                            .padding(12.dp)
                    ) {
                        Text(
                            text = item.noteContent,
                            fontSize = 12.5.sp,
                            color = colors.textSecondary
                        )
                    }
                }
            }

            // Password History
            if (item.history.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { showHistory = !showHistory },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("历史密码 (${item.history.size})", color = colors.textPrimary)
                            Text(if (showHistory) "收起" else "展开", color = colors.textSecondary)
                        }
                    }
                    if (showHistory) {
                        item.history.forEach { entry ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(colors.bgSurfaceMuted)
                                    .border(1.dp, colors.borderHairline, RoundedCornerShape(11.dp))
                                    .padding(horizontal = 11.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    ColorizedPasswordText(password = entry.password, fontSize = 12.5.sp)
                                    Text(
                                        text = entry.archivedAt,
                                        fontSize = 10.5.sp,
                                        color = colors.textTertiary
                                    )
                                }
                                AnimatedCopyChip(
                                    onCopy = { onCopy("历史密码", entry.password, false, null) }
                                )
                            }
                        }
                    }
                }
            }

            // Bottom Actions (Edit + Delete)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onEdit,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("编辑", color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = onDelete,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.dangerSoft,
                        contentColor = colors.danger
                    )
                ) {
                    Text("删除", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun DetailFieldSection(
    label: String,
    trailingLabel: String? = null,
    trailingActionText: String? = null,
    onTrailingAction: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val colors = FSAuthTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textSecondary
            )
            if (trailingLabel != null) {
                Text(
                    text = trailingLabel,
                    fontSize = 11.5.sp,
                    color = colors.textSecondary
                )
            }
            if (trailingActionText != null && onTrailingAction != null) {
                Text(
                    text = trailingActionText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.primary,
                    modifier = Modifier.clickable(onClick = onTrailingAction)
                )
            }
        }
        content()
    }
}
