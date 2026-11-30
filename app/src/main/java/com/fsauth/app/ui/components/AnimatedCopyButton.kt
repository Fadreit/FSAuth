package com.fsauth.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fsauth.app.ui.theme.FSAuthTheme
import kotlinx.coroutines.delay

private const val COPY_FEEDBACK_DURATION_MS = 1800L

@Composable
private fun rememberCopiedFeedbackState(externalTrigger: Int = 0): Pair<Boolean, () -> Unit> {
    var localTrigger by remember { mutableIntStateOf(0) }
    var copied by remember { mutableStateOf(false) }
    val combinedTrigger = localTrigger + externalTrigger

    LaunchedEffect(combinedTrigger) {
        if (combinedTrigger > 0) {
            copied = true
            delay(COPY_FEEDBACK_DURATION_MS)
            copied = false
        }
    }
    return copied to { localTrigger++ }
}

/**
 * Compact square icon copy button (used on VaultItemCard) that morphs smoothly into a
 * spring-animated emerald green checkmark upon copy.
 */
@Composable
fun AnimatedCopyIconButton(
    contentDescription: String,
    onCopy: () -> Unit,
    size: Dp = 36.dp,
    cornerRadius: Dp = 11.dp,
    modifier: Modifier = Modifier
) {
    val colors = FSAuthTheme.colors
    val (copied, triggerCopied) = rememberCopiedFeedbackState()

    val bgColor by animateColorAsState(
        targetValue = if (copied) colors.successSoft else colors.bgSurfaceMuted,
        animationSpec = tween(220),
        label = "copy_icon_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (copied) colors.success.copy(alpha = 0.50f) else colors.borderHairline,
        animationSpec = tween(220),
        label = "copy_icon_border"
    )

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(cornerRadius))
            .clickable {
                onCopy()
                triggerCopied()
            },
        contentAlignment = Alignment.Center
    ) {
        AnimatedContent(
            targetState = copied,
            transitionSpec = {
                (scaleIn(
                    initialScale = 0.45f,
                    animationSpec = spring(
                        dampingRatio = 0.52f,
                        stiffness = Spring.StiffnessMedium
                    )
                ) + fadeIn(tween(150))) togetherWith
                    (scaleOut(targetScale = 0.6f, animationSpec = tween(120)) + fadeOut(tween(120)))
            },
            label = "copy_icon_morph"
        ) { isCopied ->
            if (isCopied) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "已复制",
                    tint = colors.success,
                    modifier = Modifier.size(18.dp)
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = contentDescription,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

/**
 * Capsule copy chip (used in VaultDetailSheet, AuthenticatorScreen, PasskeyDetailSheet)
 * that animates into an emerald green checkmark pill on copy.
 */
@Composable
fun AnimatedCopyChip(
    label: String = "复制",
    accent: Boolean = false,
    showCopyIcon: Boolean = false,
    externalTrigger: Int = 0,
    onCopy: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = FSAuthTheme.colors
    val (copied, triggerCopied) = rememberCopiedFeedbackState(externalTrigger)

    val bgColor by animateColorAsState(
        targetValue = when {
            copied -> colors.successSoft
            accent -> colors.bgChipActive
            else -> colors.bgSurfaceMuted
        },
        animationSpec = tween(220),
        label = "copy_chip_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            copied -> colors.success.copy(alpha = 0.50f)
            accent -> colors.primarySoftBorder
            else -> colors.borderHairline
        },
        animationSpec = tween(220),
        label = "copy_chip_border"
    )
    val contentColor by animateColorAsState(
        targetValue = when {
            copied -> colors.success
            accent -> colors.primary
            else -> colors.textSecondary
        },
        animationSpec = tween(220),
        label = "copy_chip_fg"
    )

    val shape = RoundedCornerShape(9.dp)
    Box(
        modifier = modifier
            .height(30.dp)
            .clip(shape)
            .background(bgColor)
            .border(1.dp, borderColor, shape)
            .clickable {
                onCopy()
                triggerCopied()
            }
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        AnimatedContent(
            targetState = copied,
            transitionSpec = {
                (scaleIn(
                    initialScale = 0.72f,
                    animationSpec = spring(
                        dampingRatio = 0.56f,
                        stiffness = Spring.StiffnessMedium
                    )
                ) + fadeIn(tween(150))) togetherWith
                    (scaleOut(targetScale = 0.78f, animationSpec = tween(120)) + fadeOut(tween(120)))
            },
            label = "copy_chip_content"
        ) { isCopied ->
            if (isCopied) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "已复制",
                        tint = contentColor,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "已复制",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = contentColor
                    )
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (showCopyIcon) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(12.5.dp)
                        )
                    }
                    Text(
                        text = label,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = contentColor
                    )
                }
            }
        }
    }
}

/**
 * Primary filled copy button (used for the password row in VaultDetailSheet) that smoothly
 * animates into a green success checkmark button when tapped.
 */
@Composable
fun AnimatedCopyPrimaryButton(
    label: String = "复制",
    onCopy: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = FSAuthTheme.colors
    val (copied, triggerCopied) = rememberCopiedFeedbackState()

    val containerColor by animateColorAsState(
        targetValue = if (copied) colors.success else colors.primary,
        animationSpec = tween(240),
        label = "copy_primary_bg"
    )

    Button(
        onClick = {
            onCopy()
            triggerCopied()
        },
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = Color.White
        )
    ) {
        AnimatedContent(
            targetState = copied,
            transitionSpec = {
                (scaleIn(
                    initialScale = 0.6f,
                    animationSpec = spring(
                        dampingRatio = 0.52f,
                        stiffness = Spring.StiffnessMedium
                    )
                ) + fadeIn(tween(150))) togetherWith
                    (scaleOut(targetScale = 0.72f, animationSpec = tween(120)) + fadeOut(tween(120)))
            },
            label = "copy_primary_content"
        ) { isCopied ->
            if (isCopied) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "已复制",
                        tint = Color.White,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "已复制",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                }
            } else {
                Text(
                    text = label,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
            }
        }
    }
}
