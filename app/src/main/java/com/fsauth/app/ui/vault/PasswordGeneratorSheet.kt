package com.fsauth.app.ui.vault

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fsauth.app.domain.util.FixedSegmentPosition
import com.fsauth.app.domain.util.PasswordGenConfig
import com.fsauth.app.domain.util.PasswordGenMode
import com.fsauth.app.domain.util.PasswordGenerator
import com.fsauth.app.domain.util.PasswordStrengthLevel
import com.fsauth.app.ui.components.FSAuthBottomSheet
import com.fsauth.app.ui.components.FilterCapsuleChip
import com.fsauth.app.ui.components.rememberColorizedPasswordVisualTransformation
import com.fsauth.app.ui.theme.FSAuthTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PasswordGeneratorSheet(
    config: PasswordGenConfig,
    preview: String,
    confirmButtonText: String = "复制密码",
    onUpdateConfig: ((PasswordGenConfig) -> PasswordGenConfig) -> Unit,
    onEditPreview: (String) -> Unit,
    onRegenerate: () -> Unit,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = FSAuthTheme.colors
    val strength = remember(preview) { PasswordGenerator.evaluateStrength(preview) }
    val colorizedTransformation = rememberColorizedPasswordVisualTransformation()

    val strengthColor by animateColorAsState(
        targetValue = when (strength.level) {
            PasswordStrengthLevel.EMPTY -> colors.textTertiary
            PasswordStrengthLevel.WEAK -> colors.danger
            PasswordStrengthLevel.FAIR -> colors.warning
            PasswordStrengthLevel.STRONG -> colors.primary
            PasswordStrengthLevel.VERY_STRONG -> colors.success
        },
        animationSpec = tween(220),
        label = "pw_strength_color"
    )
    val strengthFraction by animateFloatAsState(
        targetValue = strength.score,
        animationSpec = tween(260),
        label = "pw_strength_fraction"
    )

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

            // Editable Password Preview Box + Real-Time Strength Meter
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "生成结果（可直接编辑微调）",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textSecondary
                    )
                    Text(
                        text = if (strength.entropyBits > 0) {
                            "强度：${strength.label} · ${strength.entropyBits} bits"
                        } else {
                            "强度：${strength.label}"
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = strengthColor
                    )
                }

                OutlinedTextField(
                    value = preview,
                    onValueChange = onEditPreview,
                    textStyle = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.8.sp,
                        color = colors.textPrimary
                    ),
                    placeholder = {
                        Text(
                            text = "输入或点击下方重新生成密码",
                            fontSize = 13.sp,
                            color = colors.textTertiary
                        )
                    },
                    visualTransformation = colorizedTransformation,
                    singleLine = false,
                    maxLines = 2,
                    shape = RoundedCornerShape(13.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = colors.pwBg,
                        unfocusedContainerColor = colors.pwBg,
                        focusedBorderColor = colors.primary,
                        unfocusedBorderColor = colors.borderHairline
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                // Real-time animated strength progress bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(CircleShape)
                        .background(colors.bgSurfaceMuted)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(strengthFraction.coerceIn(0f, 1f))
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(strengthColor)
                    )
                }
                Text(
                    text = strength.hint,
                    fontSize = 11.5.sp,
                    color = colors.textSecondary
                )
            }

            // Fixed Substring Preservation Section (e.g. keep "fs" -> "123fs456")
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(
                    text = "保留固定字符（选填）",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textSecondary
                )
                OutlinedTextField(
                    value = config.fixedSegment,
                    onValueChange = { raw ->
                        val sanitized = raw.replace("\n", "").replace("\r", "").take(16)
                        onUpdateConfig { it.copy(fixedSegment = sanitized) }
                    },
                    placeholder = {
                        Text(
                            text = "如：fs（生成时保留不变，如 123fs456）",
                            fontSize = 12.5.sp
                        )
                    },
                    singleLine = true,
                    trailingIcon = {
                        if (config.fixedSegment.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(colors.bgSurfaceMuted)
                                    .clickable { onUpdateConfig { it.copy(fixedSegment = "") } },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "清除固定字符",
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                AnimatedVisibility(visible = config.fixedSegment.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FixedSegmentPosition.entries.forEach { pos ->
                            FilterCapsuleChip(
                                label = pos.label,
                                selected = config.fixedPosition == pos,
                                onClick = { onUpdateConfig { it.copy(fixedPosition = pos) } }
                            )
                        }
                    }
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
                    enabled = preview.isNotEmpty(),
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
