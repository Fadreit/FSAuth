package com.fsauth.app.ui.authenticator

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fsauth.app.domain.model.VaultItem
import com.fsauth.app.service.OfflineQrGenerator
import com.fsauth.app.ui.components.AnimatedCopyChip
import com.fsauth.app.ui.components.BrandAvatar
import com.fsauth.app.ui.components.FSAuthBottomSheet
import com.fsauth.app.ui.theme.FSAuthTheme

@Composable
fun TotpQrExportSheet(
    item: VaultItem,
    onBeforeOpenSystemPicker: () -> Unit,
    onCopyOtpUri: (String) -> Unit,
    onSavePngToUri: (Uri, VaultItem) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = FSAuthTheme.colors
    val otpUri = remember(item.id, item.totpSecret, item.title, item.username) {
        runCatching { OfflineQrGenerator.buildExportOtpAuthUri(item) }.getOrNull()
    }
    val qrBitmap = remember(otpUri) {
        otpUri?.let { runCatching { OfflineQrGenerator.generateQrBitmap(it, 720) }.getOrNull() }
    }

    val savePngLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/png")
    ) { uri ->
        if (uri != null) {
            onSavePngToUri(uri, item)
        }
    }

    val suggestedFileName = remember(item.title) {
        val clean = item.title
            .replace(Regex("[^\\p{L}\\p{N}_-]"), "_")
            .trim('_')
            .ifBlank { "2FA" }
            .take(24)
        "FSAuth_2FA_$clean.png"
    }

    FSAuthBottomSheet(title = "导出两步验证二维码", onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Identity header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(11.dp)
            ) {
                BrandAvatar(item = item, size = 40.dp, cornerRadius = 11.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (item.username.isNotBlank()) {
                        Text(
                            text = item.username,
                            fontSize = 12.sp,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (otpUri != null) {
                    AnimatedCopyChip(
                        label = "复制链接",
                        onCopy = { onCopyOtpUri(otpUri) }
                    )
                }
            }

            // Crisp white QR frame for high-contrast scanning on any theme (including Dark / OLED)
            if (qrBitmap != null) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.White)
                        .border(1.dp, colors.borderHairline, RoundedCornerShape(18.dp))
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        bitmap = qrBitmap.asImageBitmap(),
                        contentDescription = "两步验证二维码",
                        modifier = Modifier.size(224.dp)
                    )
                }
                Text(
                    text = "可使用另一台设备的验证器直接扫码导入",
                    fontSize = 12.sp,
                    color = colors.textSecondary
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.dangerSoft)
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "当前验证器密钥格式异常，无法生成二维码",
                        fontSize = 13.sp,
                        color = colors.danger
                    )
                }
            }

            // Security reminder
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.warningSoft)
                    .border(1.dp, colors.warning.copy(alpha = 0.28f), RoundedCornerShape(12.dp))
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(9.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = colors.warning,
                    modifier = Modifier
                        .padding(top = 1.dp)
                        .size(16.dp)
                )
                Text(
                    text = "此二维码包含明文验证密钥，请仅在可信设备上扫描。若导出为图片，迁移后建议及时删除，避免被云相册自动同步。",
                    fontSize = 11.5.sp,
                    lineHeight = 17.sp,
                    color = colors.textPrimary
                )
            }

            // Save PNG via SAF
            Button(
                onClick = {
                    onBeforeOpenSystemPicker()
                    savePngLauncher.launch(suggestedFileName)
                },
                enabled = otpUri != null,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = null,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("保存二维码图片", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
