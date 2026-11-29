package com.fsauth.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fsauth.app.data.repository.BrandCatalog
import com.fsauth.app.data.repository.DomainMatcher
import com.fsauth.app.domain.model.VaultItem
import com.fsauth.app.ui.theme.FSAuthTheme

/**
 * 100% offline brand/initial avatar badge — never makes network favicon requests.
 * Renders:
 * 1. Curated brand color rounded tile + crisp white Simple Icons monochrome vector glyph
 * 2. General category Material vector icon (for notes, banks, servers, etc.)
 * 3. Deterministic soft-palette initial avatar for unmatched entries
 */
@Composable
fun BrandAvatar(
    item: VaultItem,
    size: Dp = 40.dp,
    cornerRadius: Dp = 12.dp,
    modifier: Modifier = Modifier
) {
    val resolvedKey = remember(item.brandKey, item.title, item.url, item.packageName, item.type) {
        if (BrandCatalog.isKnownKey(item.brandKey)) {
            item.brandKey
        } else {
            DomainMatcher.inferBrandKey(
                title = item.title,
                url = item.url,
                packageName = item.packageName,
                type = item.type
            )
        }
    }
    BrandIconBadge(
        brandKey = resolvedKey,
        fallbackTitle = item.title,
        size = size,
        cornerRadius = cornerRadius,
        modifier = modifier
    )
}

@Composable
fun BrandIconBadge(
    brandKey: String?,
    fallbackTitle: String,
    size: Dp = 40.dp,
    cornerRadius: Dp = 12.dp,
    modifier: Modifier = Modifier
) {
    val isDark = FSAuthTheme.colors.isDark
    val spec = remember(brandKey) { BrandCatalog.findByKey(brandKey) }
    val drawableRes = remember(spec?.key) { BrandIconRegistry.drawableResFor(spec?.key) }
    val generalVector = remember(spec?.key) { BrandIconRegistry.generalVectorFor(spec?.key) }

    val backgroundColor = remember(spec?.colorArgb, fallbackTitle) {
        if (spec != null) {
            Color(spec.colorArgb)
        } else {
            Color(BrandCatalog.fallbackColorFor(fallbackTitle))
        }
    }
    val borderColor = if (isDark) {
        Color.White.copy(alpha = 0.16f)
    } else {
        Color.Black.copy(alpha = 0.08f)
    }
    val shape = RoundedCornerShape(cornerRadius)

    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(backgroundColor)
            .border(1.dp, borderColor, shape),
        contentAlignment = Alignment.Center
    ) {
        when {
            drawableRes != null -> {
                Icon(
                    painter = painterResource(id = drawableRes),
                    contentDescription = spec?.displayName,
                    tint = Color.White,
                    modifier = Modifier.size(size * 0.54f)
                )
            }

            generalVector != null -> {
                Icon(
                    imageVector = generalVector,
                    contentDescription = spec?.displayName,
                    tint = Color.White,
                    modifier = Modifier.size(size * 0.52f)
                )
            }

            else -> {
                val initial = fallbackTitle.trim().take(1).uppercase().ifEmpty { "?" }
                Text(
                    text = initial,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = (size.value * 0.42f).sp
                )
            }
        }
    }
}
