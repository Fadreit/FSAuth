package com.fsauth.app.ui.vault

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fsauth.app.domain.util.PasswordGenConfig
import com.fsauth.app.domain.util.PasswordGenMode
import com.fsauth.app.ui.components.ColorizedPasswordText
import com.fsauth.app.ui.components.FSAuthBottomSheet
import com.fsauth.app.ui.components.FilterCapsuleChip
import com.fsauth.app.ui.theme.FSAuthTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PasswordGeneratorSheet(
    config: PasswordGenConfig,
    preview: String,
    confirmButtonText: String = "复制密码",
    onUpdateConfig: ((PasswordGenConfig) -> PasswordGenConfig) -> Unit,
    onRegenerate: () -> Unit,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = FSAuthTheme.colors

    FSAuthBottomSheet(title = "密码生成器", onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
        // Mode Switcher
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
                label = "随机字符",
                selected = config.mode == PasswordGenMode.RANDOM,
                onClick = { onUpdateConfig { it.copy(mode = PasswordGenMode.RANDOM) } },
                modifier = Modifier.weight(1f)
            )
            FilterCapsuleChip(
                label = "词组密码",
                selected = config.mode == PasswordGenMode.PASSPHRASE,
                onClick = { onUpdateConfig { it.copy(mode = PasswordGenMode.PASSPHRASE) } },
                modifier = Modifier.weight(1f)
            )
        }

        // Preview Box
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("预览", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colors.textSecondary)
                Text("强度：强", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colors.success)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(13.dp))
                    .background(colors.pwBg)
                    .border(1.dp, colors.borderHairline, RoundedCornerShape(13.dp))
                    .padding(horizontal = 14.dp, vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                ColorizedPasswordText(
                    password = preview,
                    fontSize = 16.5.sp,
                    textAlign = TextAlign.Center
                )
            }
        }

        if (config.mode == PasswordGenMode.RANDOM) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("长度", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colors.textSecondary)
                    Text(
                        "${config.length} 位",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.primary
                    )
                }
                Slider(
                    value = config.length.toFloat(),
                    onValueChange = { v -> onUpdateConfig { it.copy(length = v.toInt()) } },
                    valueRange = 8f..32f,
                    colors = SliderDefaults.colors(
                        thumbColor = colors.primary,
                        activeTrackColor = colors.primary
                    )
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterCapsuleChip(
                    label = "大写字母",
                    selected = config.includeUpper,
                    onClick = { onUpdateConfig { it.copy(includeUpper = !it.includeUpper) } }
                )
                FilterCapsuleChip(
                    label = "数字",
                    selected = config.includeDigits,
                    onClick = { onUpdateConfig { it.copy(includeDigits = !it.includeDigits) } }
                )
                FilterCapsuleChip(
                    label = "特殊符号",
                    selected = config.includeSymbols,
                    onClick = { onUpdateConfig { it.copy(includeSymbols = !it.includeSymbols) } }
                )
                FilterCapsuleChip(
                    label = "排除易混淆字符",
                    selected = config.excludeAmbiguous,
                    onClick = { onUpdateConfig { it.copy(excludeAmbiguous = !it.excludeAmbiguous) } }
                )
            }
        } else {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("词数", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colors.textSecondary)
                    Text(
                        "${config.wordCount} 个词",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.primary
                    )
                }
                Slider(
                    value = config.wordCount.toFloat(),
                    onValueChange = { v -> onUpdateConfig { it.copy(wordCount = v.toInt()) } },
                    valueRange = 3f..6f,
                    steps = 2,
                    colors = SliderDefaults.colors(
                        thumbColor = colors.primary,
                        activeTrackColor = colors.primary
                    )
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("-", ".", "_").forEach { sep ->
                    FilterCapsuleChip(
                        label = "分隔符 \"$sep\"",
                        selected = config.separator == sep,
                        onClick = { onUpdateConfig { it.copy(separator = sep) } }
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onRegenerate,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("重新生成", color = colors.textPrimary)
            }
            Button(
                onClick = { onConfirm(preview) },
                modifier = Modifier.weight(2f),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
            ) {
                Text(confirmButtonText, fontWeight = FontWeight.SemiBold)
            }
        }
        }
    }
}
