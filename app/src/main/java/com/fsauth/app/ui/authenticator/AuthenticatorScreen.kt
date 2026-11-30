package com.fsauth.app.ui.authenticator

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fsauth.app.crypto.TotpEngine
import com.fsauth.app.domain.model.VaultItem
import com.fsauth.app.ui.components.AnimatedCopyChip
import com.fsauth.app.ui.components.BrandAvatar
import com.fsauth.app.ui.components.ExpandableFabMenuOverlay
import com.fsauth.app.ui.components.FSAuthBrandLockup
import com.fsauth.app.ui.components.FSAuthSearchBar
import com.fsauth.app.ui.components.FabMenuOption
import com.fsauth.app.ui.components.GlobalTotpTimerBar
import com.fsauth.app.ui.components.HairlineCard
import com.fsauth.app.ui.components.HeaderIconButton
import com.fsauth.app.ui.components.TotpCountdownRing
import com.fsauth.app.ui.theme.FSAuthTheme

@Composable
fun AuthenticatorScreen(
    items: List<VaultItem>,
    searchQuery: String,
    fabExpanded: Boolean,
    totpEpochSeconds: Long,
    totpRemainingSeconds: Int,
    matchesSearch: (VaultItem, String) -> Boolean,
    onSearchChange: (String) -> Unit,
    onFabExpandedChange: (Boolean) -> Unit,
    onOpenQrScan: () -> Unit,
    onCreateManualTotp: () -> Unit,
    onCreateLoginWithTotp: () -> Unit,
    onLock: () -> Unit,
    onCopyCode: (label: String, code: String, totpSecret: String) -> Unit,
    onOpenDetail: (VaultItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = FSAuthTheme.colors
    val totpItems = remember(items, searchQuery) {
        items.filter { it.hasTotp && matchesSearch(it, searchQuery) }
    }

    val fabOptions = listOf(
        FabMenuOption(
            title = "扫码添加 2FA",
            subtitle = "相机扫码或相册识别二维码",
            icon = Icons.Rounded.QrCodeScanner,
            iconBg = colors.tintEmeraldBg,
            iconFg = colors.tintEmeraldFg,
            onClick = {
                onFabExpandedChange(false)
                onOpenQrScan()
            }
        ),
        FabMenuOption(
            title = "手动输入密钥",
            subtitle = "输入 Base32 密钥或 otpauth 链接",
            icon = Icons.Rounded.Edit,
            iconBg = colors.tintSkyBg,
            iconFg = colors.tintSkyFg,
            onClick = {
                onFabExpandedChange(false)
                onCreateManualTotp()
            }
        ),
        FabMenuOption(
            title = "新建账密 + 2FA",
            subtitle = "同时保存登录密码与两步验证",
            icon = Icons.Rounded.Key,
            iconBg = colors.tintIndigoBg,
            iconFg = colors.tintIndigoFg,
            onClick = {
                onFabExpandedChange(false)
                onCreateLoginWithTotp()
            }
        )
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bgPage)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Unified Top Brand Header + Search + Global 30s Timer Strip
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.bgPage)
                    .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(11.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    FSAuthBrandLockup()
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HeaderIconButton(
                            icon = Icons.Rounded.QrCodeScanner,
                            contentDescription = "扫码添加验证器",
                            onClick = onOpenQrScan
                        )
                        HeaderIconButton(
                            icon = Icons.Rounded.Lock,
                            contentDescription = "锁定",
                            onClick = onLock
                        )
                    }
                }

                FSAuthSearchBar(
                    query = searchQuery,
                    onQueryChange = onSearchChange,
                    placeholder = "搜索验证器"
                )

                GlobalTotpTimerBar(remainingSeconds = totpRemainingSeconds)
            }

            if (totpItems.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (items.none { it.hasTotp }) "暂无 2FA 验证器，点击右下角 + 添加" else "未找到匹配项",
                        fontSize = 13.5.sp,
                        color = colors.textTertiary
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(totpItems, key = { it.id }) { item ->
                        AuthenticatorTotpCard(
                            item = item,
                            totpEpochSeconds = totpEpochSeconds,
                            remainingSeconds = totpRemainingSeconds,
                            onCopy = { code -> onCopyCode("${item.title} 验证码", code, item.totpSecret) },
                            onOpenDetail = { onOpenDetail(item) }
                        )
                    }
                }
            }
        }

        // Bottom-right "+" Expandable FAB retained on Authenticator screen
        ExpandableFabMenuOverlay(
            expanded = fabExpanded,
            onExpandedChange = onFabExpandedChange,
            menuTitle = "添加验证器",
            options = fabOptions
        )
    }
}

@Composable
private fun AuthenticatorTotpCard(
    item: VaultItem,
    totpEpochSeconds: Long,
    remainingSeconds: Int,
    onCopy: (String) -> Unit,
    onOpenDetail: () -> Unit
) {
    val colors = FSAuthTheme.colors
    var cardCopyTick by remember(item.id) { mutableIntStateOf(0) }
    val code = TotpEngine.generateCode(item.totpSecret, totpEpochSeconds, cycleOffset = 0L)
    val nextCode = TotpEngine.generateCode(item.totpSecret, totpEpochSeconds, cycleOffset = 1L)
    val codeColor by animateColorAsState(
        targetValue = if (remainingSeconds <= 5) colors.danger else colors.textPrimary,
        animationSpec = tween(240),
        label = "totp_hero_code_color"
    )

    HairlineCard(
        cornerRadius = 16.dp,
        onClick = {
            onCopy(code)
            cardCopyTick++
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 15.dp, vertical = 13.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            // Tier 1: Identity + Ring + Overflow menu
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    BrandAvatar(item = item, size = 34.dp, cornerRadius = 10.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = item.title,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (item.starred) {
                                Text(text = "★", fontSize = 11.sp, color = Color(0xFFF59E0B))
                            }
                        }
                        Text(
                            text = item.username,
                            fontSize = 12.sp,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TotpCountdownRing(remainingSeconds = remainingSeconds, size = 28.dp)
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onOpenDetail),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "查看详情",
                            tint = colors.textTertiary,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = colors.borderHairline)

            // Tier 2: Hero 3+3 Code + Next Cycle Hint + Animated Copy Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = code,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 26.sp,
                        letterSpacing = 2.sp,
                        color = codeColor
                    )
                    if (remainingSeconds <= 6) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(colors.bgSurfaceMuted)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "下个 $nextCode",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = colors.textTertiary
                            )
                        }
                    }
                }

                AnimatedCopyChip(
                    showCopyIcon = true,
                    externalTrigger = cardCopyTick,
                    onCopy = { onCopy(code) }
                )
            }
        }
    }
}
