package com.fsauth.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fsauth.app.BuildConfig
import com.fsauth.app.domain.model.AppThemeMode
import com.fsauth.app.domain.model.SecuritySettings
import com.fsauth.app.ui.components.FSAuthBrandIcon
import com.fsauth.app.ui.components.GitHubMarkIcon
import com.fsauth.app.ui.components.HeaderIconButton
import com.fsauth.app.ui.theme.FSAuthTheme

@Composable
fun SettingsScreen(
    settings: SecuritySettings,
    vaultCount: Int,
    passkeyCount: Int,
    totpCount: Int,
    trashCount: Int,
    onLock: () -> Unit,
    onSelectTheme: (AppThemeMode) -> Unit,
    onToggleRequireLaunchAuth: () -> Unit,
    onToggleBiometric: () -> Unit,
    onTogglePeriodicCheck: () -> Unit,
    onOpenChangeMasterPassword: () -> Unit,
    onOpenAutoLockPicker: () -> Unit,
    onToggleFlagSecure: () -> Unit,
    onOpenClipboardPicker: () -> Unit,
    onOpenExport: () -> Unit,
    onOpenImport: () -> Unit,
    onOpenPlaintextExport: () -> Unit,
    onOpenTrash: () -> Unit,
    onOpenAutofillGuide: () -> Unit,
    onCheckUpdate: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenGitHub: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = FSAuthTheme.colors
    val versionLabel = "v${BuildConfig.VERSION_NAME}"

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bgPage)
    ) {
        // Clean Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.bgPage)
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "设置",
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.4).sp,
                color = colors.textPrimary
            )
            HeaderIconButton(
                icon = Icons.Rounded.Lock,
                contentDescription = "锁定",
                onClick = onLock
            )
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            // 1. Vault Summary Hero Card
            item(key = "hero") {
                VaultSummaryHeroCard(
                    vaultCount = vaultCount,
                    passkeyCount = passkeyCount,
                    totpCount = totpCount,
                    trashCount = trashCount
                )
            }

            // 2. 4-Theme Visual Preview Cards (2x2 Grid)
            item(key = "appearance") {
                SettingsSectionHeader("外观")
                ThemeGalleryCard(
                    selectedTheme = settings.themeMode,
                    onSelectTheme = onSelectTheme
                )
            }

            // 3. Security Group
            item(key = "security") {
                SettingsSectionHeader("安全")
                SettingsInsetGroup {
                    SettingsSwitchRow(
                        icon = Icons.Rounded.Lock,
                        iconBg = colors.tintSkyBg,
                        iconFg = colors.tintSkyFg,
                        title = "进入软件时验证",
                        subtitle = if (settings.requireLaunchAuth) {
                            "打开应用时验证主密码或生物识别"
                        } else {
                            "已关闭，自动填充与敏感导出仍需验证"
                        },
                        checked = settings.requireLaunchAuth,
                        onCheckedChange = { onToggleRequireLaunchAuth() }
                    )
                    SettingsRowDivider()
                    SettingsSwitchRow(
                        icon = Icons.Rounded.Fingerprint,
                        iconBg = colors.tintIndigoBg,
                        iconFg = colors.tintIndigoFg,
                        title = "生物识别解锁",
                        subtitle = "用于解锁应用、自动填充与敏感验证",
                        checked = settings.biometricEnabled,
                        onCheckedChange = { onToggleBiometric() }
                    )
                    SettingsRowDivider()
                    SettingsSwitchRow(
                        icon = Icons.Rounded.VerifiedUser,
                        iconBg = colors.tintVioletBg,
                        iconFg = colors.tintVioletFg,
                        title = "定期验证主密码",
                        subtitle = "每 7 天验证一次主密码",
                        checked = settings.periodicMasterCheck,
                        enabled = settings.biometricEnabled,
                        onCheckedChange = { onTogglePeriodicCheck() }
                    )
                    SettingsRowDivider()
                    SettingsNavRow(
                        icon = Icons.Rounded.Key,
                        iconBg = colors.tintAmberBg,
                        iconFg = colors.tintAmberFg,
                        title = "修改主密码",
                        subtitle = "更换用于解锁凭证库的主密码",
                        onClick = onOpenChangeMasterPassword
                    )
                    SettingsRowDivider()
                    SettingsNavRow(
                        icon = Icons.Rounded.Schedule,
                        iconBg = colors.tintSkyBg,
                        iconFg = colors.tintSkyFg,
                        title = "自动锁定",
                        subtitle = if (settings.requireLaunchAuth) {
                            "切至后台后自动锁定"
                        } else {
                            "已关闭进入软件时验证"
                        },
                        trailingText = if (settings.requireLaunchAuth) settings.autoLockOption.label else "未启用",
                        enabled = settings.requireLaunchAuth,
                        onClick = onOpenAutoLockPicker
                    )
                }
            }

            // 4. Privacy Group
            item(key = "privacy") {
                SettingsSectionHeader("隐私")
                SettingsInsetGroup {
                    SettingsSwitchRow(
                        icon = Icons.Rounded.VisibilityOff,
                        iconBg = colors.tintEmeraldBg,
                        iconFg = colors.tintEmeraldFg,
                        title = "防截屏保护",
                        subtitle = "禁止截屏并隐藏后台预览",
                        checked = settings.flagSecureEnabled,
                        onCheckedChange = { onToggleFlagSecure() }
                    )
                    SettingsRowDivider()
                    SettingsNavRow(
                        icon = Icons.Rounded.ContentPaste,
                        iconBg = colors.tintEmeraldBg,
                        iconFg = colors.tintEmeraldFg,
                        title = "剪贴板自动清空",
                        subtitle = "复制后定时清空剪贴板",
                        trailingText = settings.clipboardClearOption.label,
                        onClick = onOpenClipboardPicker
                    )
                }
            }

            // 5. Data & Backup Group
            item(key = "data") {
                SettingsSectionHeader("数据与备份")
                SettingsInsetGroup {
                    SettingsNavRow(
                        icon = Icons.Rounded.CloudUpload,
                        iconBg = colors.tintIndigoBg,
                        iconFg = colors.tintIndigoFg,
                        title = "导出加密备份",
                        subtitle = "保存为 .fsauth 备份文件",
                        onClick = onOpenExport
                    )
                    SettingsRowDivider()
                    SettingsNavRow(
                        icon = Icons.Rounded.CloudDownload,
                        iconBg = colors.tintSkyBg,
                        iconFg = colors.tintSkyFg,
                        title = "导入数据",
                        subtitle = "从备份或其他密码应用导入",
                        onClick = onOpenImport
                    )
                    SettingsRowDivider()
                    SettingsNavRow(
                        icon = Icons.Rounded.WarningAmber,
                        iconBg = colors.tintAmberBg,
                        iconFg = colors.tintAmberFg,
                        title = "导出明文",
                        subtitle = "导出 CSV / JSON（需验证主密码）",
                        titleColor = colors.warning,
                        onClick = onOpenPlaintextExport
                    )
                    SettingsRowDivider()
                    SettingsNavRow(
                        icon = Icons.Rounded.DeleteOutline,
                        iconBg = colors.tintRoseBg,
                        iconFg = colors.tintRoseFg,
                        title = "回收站",
                        subtitle = "已删除项目保留 30 天",
                        trailingBadge = trashCount.toString(),
                        onClick = onOpenTrash
                    )
                }
            }

            // 6. About & Updates Group
            item(key = "about") {
                SettingsSectionHeader("关于")
                SettingsInsetGroup {
                    SettingsNavRow(
                        icon = Icons.Rounded.Smartphone,
                        iconBg = colors.tintSlateBg,
                        iconFg = colors.tintSlateFg,
                        title = "自动填充与通行密钥",
                        subtitle = "开启系统自动填充与免密登录",
                        onClick = onOpenAutofillGuide
                    )
                    SettingsRowDivider()
                    SettingsNavRow(
                        icon = Icons.Rounded.SystemUpdate,
                        iconBg = colors.tintSkyBg,
                        iconFg = colors.tintSkyFg,
                        title = "当前版本",
                        subtitle = "查看版本信息与官方发布页",
                        trailingText = versionLabel,
                        onClick = onCheckUpdate
                    )
                    SettingsRowDivider()
                    SettingsNavRow(
                        icon = Icons.Rounded.Info,
                        iconBg = colors.tintIndigoBg,
                        iconFg = colors.tintIndigoFg,
                        title = "关于 FSAuth",
                        subtitle = "项目简介、更新日志、协议与开源许可",
                        onClick = onOpenAbout
                    )
                }
            }

            // 7. Bottom GitHub Homepage Icon Button
            item(key = "github_footer") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 24.dp, bottom = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(colors.bgSurface)
                            .border(1.dp, colors.borderHairline, CircleShape)
                            .clickable(onClick = onOpenGitHub),
                        contentAlignment = Alignment.Center
                    ) {
                        GitHubMarkIcon(
                            tint = colors.textSecondary,
                            size = 20.dp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VaultSummaryHeroCard(
    vaultCount: Int,
    passkeyCount: Int,
    totpCount: Int,
    trashCount: Int
) {
    val colors = FSAuthTheme.colors
    val shape = RoundedCornerShape(18.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.linearGradient(listOf(colors.heroCardStart, colors.heroCardEnd)))
            .border(1.dp, colors.borderHairline, shape)
            .padding(15.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(11.dp)
            ) {
                FSAuthBrandIcon(size = 36.dp, cornerRadius = 11.dp)
                Column {
                    Text(
                        text = "本地凭证库",
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "已加密存储于本机",
                        fontSize = 11.5.sp,
                        color = colors.textSecondary
                    )
                }
            }
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.successSoft)
                    .padding(horizontal = 9.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(colors.success)
                )
                Text(
                    text = "已解锁",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.success
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(13.dp))
                .background(colors.bgSurfaceMuted)
                .border(1.dp, colors.borderHairline, RoundedCornerShape(13.dp))
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HeroMetricCell(value = vaultCount.toString(), label = "全部凭证", modifier = Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(22.dp)
                    .background(colors.borderHairline)
            )
            HeroMetricCell(value = passkeyCount.toString(), label = "通行密钥", modifier = Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(22.dp)
                    .background(colors.borderHairline)
            )
            HeroMetricCell(value = totpCount.toString(), label = "验证器", modifier = Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(22.dp)
                    .background(colors.borderHairline)
            )
            HeroMetricCell(value = trashCount.toString(), label = "回收站", modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun HeroMetricCell(value: String, label: String, modifier: Modifier = Modifier) {
    val colors = FSAuthTheme.colors
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = value,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            color = colors.textPrimary
        )
        Text(
            text = label,
            fontSize = 10.5.sp,
            color = colors.textTertiary
        )
    }
}

@Composable
private fun ThemeGalleryCard(
    selectedTheme: AppThemeMode,
    onSelectTheme: (AppThemeMode) -> Unit
) {
    val colors = FSAuthTheme.colors
    val rows = AppThemeMode.entries.chunked(2)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.bgSurface)
            .border(1.dp, colors.borderHairline, RoundedCornerShape(16.dp))
            .padding(11.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        rows.forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                pair.forEach { mode ->
                    ThemePreviewTile(
                        mode = mode,
                        selected = mode == selectedTheme,
                        onClick = { onSelectTheme(mode) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun ThemePreviewTile(
    mode: AppThemeMode,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = FSAuthTheme.colors
    val shape = RoundedCornerShape(13.dp)

    val (mockBg, mockCard, mockAccent, mockDot, mockBorder) = when (mode) {
        AppThemeMode.LIGHT -> ThemePreviewSpec(
            bg = Color(0xFFF3F4F8),
            card = Color(0xFFFFFFFF),
            accent = Color(0xFF4F46E5),
            dot = Color(0xFFCBD5E1),
            border = Color(0x1A0F172A)
        )
        AppThemeMode.WARM -> ThemePreviewSpec(
            bg = Color(0xFFF6F3EC),
            card = Color(0xFFFFFDF9),
            accent = Color(0xFF0F766E),
            dot = Color(0xFFD6CFC2),
            border = Color(0x1E292524)
        )
        AppThemeMode.DARK -> ThemePreviewSpec(
            bg = Color(0xFF0D0F14),
            card = Color(0xFF1A1E29),
            accent = Color(0xFF6366F1),
            dot = Color(0xFF334155),
            border = Color(0x1AFFFFFF)
        )
        AppThemeMode.OLED -> ThemePreviewSpec(
            bg = Color(0xFF000000),
            card = Color(0xFF0D0F15),
            accent = Color(0xFF6366F1),
            dot = Color(0xFF27272A),
            border = Color(0x28FFFFFF)
        )
    }

    Column(
        modifier = modifier
            .clip(shape)
            .background(if (selected) colors.primarySoft else Color.Transparent)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) colors.primary else colors.borderHairline,
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(mockBg)
                .border(1.dp, mockBorder, RoundedCornerShape(8.dp))
                .padding(6.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(28.dp)
                        .height(5.dp)
                        .clip(CircleShape)
                        .background(mockAccent)
                )
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(mockDot)
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(mockCard)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.68f)
                    .height(7.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(mockCard)
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(13.dp)
                )
            }
            Text(
                text = mode.label,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) colors.primary else colors.textSecondary
            )
        }
    }
}

private data class ThemePreviewSpec(
    val bg: Color,
    val card: Color,
    val accent: Color,
    val dot: Color,
    val border: Color
)

@Composable
private fun SettingsSectionHeader(title: String) {
    val colors = FSAuthTheme.colors
    Text(
        text = title,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.SemiBold,
        color = colors.textTertiary,
        modifier = Modifier.padding(start = 6.dp, top = 16.dp, bottom = 7.dp)
    )
}

@Composable
private fun SettingsInsetGroup(content: @Composable ColumnScope.() -> Unit) {
    val colors = FSAuthTheme.colors
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.bgSurface)
            .border(1.dp, colors.borderHairline, shape),
        content = content
    )
}

@Composable
private fun SettingsRowDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 58.dp, end = 13.dp),
        color = FSAuthTheme.colors.borderHairline
    )
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    iconBg: Color,
    iconFg: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = FSAuthTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.48f)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 13.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        SettingsIconBadge(icon = icon, bg = iconBg, fg = iconFg)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                fontSize = 11.5.sp,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = colors.primary,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = colors.bgSurfaceMuted,
                uncheckedBorderColor = colors.borderStrong
            )
        )
    }
}

@Composable
private fun SettingsNavRow(
    icon: ImageVector,
    iconBg: Color,
    iconFg: Color,
    title: String,
    subtitle: String,
    titleColor: Color? = null,
    trailingText: String? = null,
    trailingBadge: String? = null,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val colors = FSAuthTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.52f)
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        SettingsIconBadge(icon = icon, bg = iconBg, fg = iconFg)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = titleColor ?: colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                fontSize = 11.5.sp,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (trailingText != null) {
                Text(
                    text = trailingText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textSecondary
                )
            }
            if (trailingBadge != null) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.bgSurfaceMuted)
                        .border(1.dp, colors.borderHairline, CircleShape)
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = trailingBadge,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textSecondary
                    )
                }
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = colors.textTertiary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun SettingsIconBadge(icon: ImageVector, bg: Color, fg: Color) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(18.dp)
        )
    }
}
