package com.fsauth.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fsauth.app.domain.model.VaultItem
import com.fsauth.app.domain.model.VaultItemType

private data class BrandBadgeStyle(
    val background: Color,
    val foreground: Color,
    val label: String
)

private fun brandBadgeFor(item: VaultItem): BrandBadgeStyle = when (item.brandKey.lowercase()) {
    "github" -> BrandBadgeStyle(Color(0xFF18181B), Color.White, "GH")
    "alipay" -> BrandBadgeStyle(Color(0xFF1677FF), Color.White, "支")
    "google" -> BrandBadgeStyle(Color(0xFFEA4335), Color.White, "G")
    "wechat" -> BrandBadgeStyle(Color(0xFF07C160), Color.White, "微")
    "bilibili" -> BrandBadgeStyle(Color(0xFFFB7299), Color.White, "B")
    "steam" -> BrandBadgeStyle(Color(0xFF171A21), Color(0xFF66C0F4), "S")
    "aws" -> BrandBadgeStyle(Color(0xFFFF9900), Color(0xFF111827), "AWS")
    "proton" -> BrandBadgeStyle(Color(0xFF6D4AFF), Color.White, "P")
    "note" -> BrandBadgeStyle(Color(0xFFF59E0B), Color.White, "N")
    "weibo" -> BrandBadgeStyle(Color(0xFFE6162D), Color.White, "微")
    else -> BrandBadgeStyle(
        background = Color(0xFF4F46E5),
        foreground = Color.White,
        label = item.title.take(1).uppercase().ifEmpty { "?" }
    )
}

/**
 * 100% offline brand/initial avatar badge — never makes network favicon requests.
 */
@Composable
fun BrandAvatar(
    item: VaultItem,
    size: Dp = 40.dp,
    cornerRadius: Dp = 12.dp,
    modifier: Modifier = Modifier
) {
    val style = brandBadgeFor(item)
    val shape = RoundedCornerShape(cornerRadius)

    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(style.background)
            .border(1.dp, Color.Gray.copy(alpha = 0.14f), shape),
        contentAlignment = Alignment.Center
    ) {
        if (item.type == VaultItemType.NOTE || item.brandKey == "note") {
            Icon(
                imageVector = Icons.Rounded.Description,
                contentDescription = null,
                tint = style.foreground,
                modifier = Modifier.size(size * 0.48f)
            )
        } else {
            val fontSize = when {
                style.label.length >= 3 -> (size.value * 0.27f).sp
                style.label.length == 2 -> (size.value * 0.34f).sp
                else -> (size.value * 0.40f).sp
            }
            Text(
                text = style.label,
                color = style.foreground,
                fontWeight = FontWeight.Bold,
                fontSize = fontSize
            )
        }
    }
}
