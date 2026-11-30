package com.fsauth.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fsauth.app.ui.theme.FSAuthTheme

data class FabMenuOption(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val iconBg: Color,
    val iconFg: Color,
    val onClick: () -> Unit
)

/**
 * Reusable dynamic animated FAB with scrim, spring-rotating morphing "+" button,
 * and structured floating list card expanding smoothly from bottom-right.
 */
@Composable
fun ExpandableFabMenuOverlay(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    menuTitle: String = "新建",
    options: List<FabMenuOption>,
    modifier: Modifier = Modifier
) {
    val colors = FSAuthTheme.colors
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 135f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "fab_rotation"
    )
    val fabCorner by animateDpAsState(
        targetValue = if (expanded) 28.dp else 17.dp,
        animationSpec = tween(240),
        label = "fab_corner"
    )

    Box(modifier = modifier.fillMaxSize()) {
        // Scrim overlay
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(180))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.scrim)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onExpandedChange(false) }
            )
        }

        // Bottom-right anchor for list card + FAB
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn(tween(180)) +
                    scaleIn(
                        initialScale = 0.85f,
                        transformOrigin = TransformOrigin(1f, 1f),
                        animationSpec = spring(
                            dampingRatio = 0.72f,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    ) +
                    slideInVertically(
                        initialOffsetY = { it / 4 },
                        animationSpec = spring(
                            dampingRatio = 0.75f,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    ),
                exit = fadeOut(tween(150)) +
                    scaleOut(
                        targetScale = 0.88f,
                        transformOrigin = TransformOrigin(1f, 1f),
                        animationSpec = tween(150)
                    ) +
                    slideOutVertically(
                        targetOffsetY = { it / 5 },
                        animationSpec = tween(150)
                    )
            ) {
                Surface(
                    modifier = Modifier
                        .width(248.dp)
                        .shadow(18.dp, RoundedCornerShape(20.dp))
                        .border(1.dp, colors.borderStrong, RoundedCornerShape(20.dp)),
                    shape = RoundedCornerShape(20.dp),
                    color = colors.bgSurfaceElevated
                ) {
                    Column(
                        modifier = Modifier.padding(6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = menuTitle,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.textTertiary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                        options.forEach { option ->
                            FabListRow(option = option)
                        }
                    }
                }
            }

            // Main morphing FAB
            val fabShape = RoundedCornerShape(fabCorner)
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .shadow(10.dp, fabShape)
                    .clip(fabShape)
                    .then(
                        if (expanded) {
                            Modifier
                                .background(colors.bgSurfaceElevated)
                                .border(1.dp, colors.borderStrong, fabShape)
                        } else {
                            Modifier.background(
                                Brush.linearGradient(
                                    listOf(colors.brandGradStart, colors.brandGradMid, colors.brandGradEnd)
                                )
                            )
                        }
                    )
                    .clickable { onExpandedChange(!expanded) },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = if (expanded) "关闭菜单" else "新建",
                    tint = if (expanded) colors.textPrimary else colors.onPrimary,
                    modifier = Modifier
                        .size(25.dp)
                        .rotate(rotation)
                )
            }
        }
    }
}

/**
 * Vault screen FAB menu with Login, 2FA QR, Passkey, and Secure Note creation.
 */
@Composable
fun ExpandableFabOverlay(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onCreateLogin: () -> Unit,
    onScanQr: () -> Unit,
    onCreatePasskey: () -> Unit,
    onCreateNote: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = FSAuthTheme.colors
    val options = listOf(
        FabMenuOption(
            title = "账号密码",
            subtitle = "保存登录账号与密码",
            icon = Icons.Rounded.Key,
            iconBg = colors.tintIndigoBg,
            iconFg = colors.tintIndigoFg,
            onClick = {
                onExpandedChange(false)
                onCreateLogin()
            }
        ),
        FabMenuOption(
            title = "扫码添加 2FA",
            subtitle = "扫描二维码添加验证器",
            icon = Icons.Rounded.QrCodeScanner,
            iconBg = colors.tintEmeraldBg,
            iconFg = colors.tintEmeraldFg,
            onClick = {
                onExpandedChange(false)
                onScanQr()
            }
        ),
        FabMenuOption(
            title = "通行密钥（Passkey）",
            subtitle = "本地生成离线通行密钥",
            icon = Icons.Rounded.Fingerprint,
            iconBg = colors.tintVioletBg,
            iconFg = colors.tintVioletFg,
            onClick = {
                onExpandedChange(false)
                onCreatePasskey()
            }
        ),
        FabMenuOption(
            title = "安全笔记",
            subtitle = "保存恢复码与私密备忘",
            icon = Icons.Rounded.Description,
            iconBg = colors.tintAmberBg,
            iconFg = colors.tintAmberFg,
            onClick = {
                onExpandedChange(false)
                onCreateNote()
            }
        )
    )
    ExpandableFabMenuOverlay(
        expanded = expanded,
        onExpandedChange = onExpandedChange,
        menuTitle = "新建",
        options = options,
        modifier = modifier
    )
}

@Composable
private fun FabListRow(option: FabMenuOption) {
    val colors = FSAuthTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .clickable(onClick = option.onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(option.iconBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = option.icon,
                contentDescription = null,
                tint = option.iconFg,
                modifier = Modifier.size(18.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = option.title,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = option.subtitle,
                fontSize = 11.sp,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = colors.textTertiary,
            modifier = Modifier.size(17.dp)
        )
    }
}
