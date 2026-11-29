package com.fsauth.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fsauth.app.data.repository.BrandCatalog
import com.fsauth.app.data.repository.BrandCategory
import com.fsauth.app.data.repository.BrandSpec
import com.fsauth.app.data.repository.PinyinSearchIndexer
import com.fsauth.app.ui.theme.FSAuthTheme

private const val FILTER_POPULAR = "popular"

@Composable
fun BrandIconPickerSheet(
    selectedBrandKey: String?,
    autoResolvedBrandKey: String,
    fallbackTitle: String,
    onSelectBrandKey: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = FSAuthTheme.colors
    var searchQuery by remember { mutableStateOf("") }
    var activeCategoryKey by remember { mutableStateOf(FILTER_POPULAR) }

    val searchIndex = remember {
        BrandCatalog.allSpecs.associate { spec ->
            spec.key to buildString {
                append(PinyinSearchIndexer.buildPinyinTokens(spec.displayName)).append(' ')
                append(spec.key).append(' ')
                for (kw in spec.keywords) {
                    append(PinyinSearchIndexer.buildPinyinTokens(kw)).append(' ')
                }
                for (d in spec.domains) {
                    append(d.lowercase()).append(' ')
                }
            }
        }
    }

    val categoryTabs = remember {
        buildList {
            add(FILTER_POPULAR to "常用")
            BrandCategory.entries.forEach { cat ->
                add(cat.name to cat.label)
            }
        }
    }

    val displayedSpecs = remember(searchQuery, activeCategoryKey) {
        val q = searchQuery.trim().lowercase()
        if (q.isNotEmpty()) {
            val tokens = q.split(' ').filter { it.isNotEmpty() }
            BrandCatalog.allSpecs.filter { spec ->
                val haystack = searchIndex[spec.key].orEmpty()
                tokens.all { haystack.contains(it) }
            }
        } else {
            when (activeCategoryKey) {
                FILTER_POPULAR -> BrandCatalog.brands.filter { it.isPopular }
                else -> {
                    val cat = BrandCategory.entries.find { it.name == activeCategoryKey }
                    if (cat != null) {
                        BrandCatalog.allSpecs.filter { it.category == cat }
                    } else {
                        BrandCatalog.allSpecs
                    }
                }
            }
        }
    }

    val autoSpec = remember(autoResolvedBrandKey) { BrandCatalog.findByKey(autoResolvedBrandKey) }
    val isAutoSelected = selectedBrandKey == null

    FSAuthBottomSheet(title = "选择图标", onDismiss = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            FSAuthSearchBar(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                placeholder = "搜索品牌或分类（支持拼音）"
            )

            // Auto-match shortcut card
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(13.dp))
                    .background(if (isAutoSelected) colors.primarySoft else colors.bgSurfaceMuted)
                    .border(
                        width = if (isAutoSelected) 1.5.dp else 1.dp,
                        color = if (isAutoSelected) colors.primary else colors.borderHairline,
                        shape = RoundedCornerShape(13.dp)
                    )
                    .clickable {
                        onSelectBrandKey(null)
                        onDismiss()
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                BrandIconBadge(
                    brandKey = autoResolvedBrandKey,
                    fallbackTitle = fallbackTitle,
                    size = 34.dp,
                    cornerRadius = 10.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "自动识别图标",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                    }
                    Text(
                        text = if (autoSpec != null) {
                            "当前自动匹配：${autoSpec.displayName}"
                        } else {
                            "当前使用标题首字母头像"
                        },
                        fontSize = 11.5.sp,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (isAutoSelected) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(colors.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "已选中",
                            tint = colors.onPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }

            if (searchQuery.isBlank()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(categoryTabs, key = { it.first }) { (key, label) ->
                        FilterCapsuleChip(
                            label = label,
                            selected = activeCategoryKey == key,
                            onClick = { activeCategoryKey = key }
                        )
                    }
                }
            }

            if (displayedSpecs.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "未找到匹配的内置图标",
                        fontSize = 13.sp,
                        color = colors.textTertiary
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(320.dp),
                    contentPadding = PaddingValues(bottom = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(displayedSpecs, key = { it.key }) { spec ->
                        BrandGridTile(
                            spec = spec,
                            selected = selectedBrandKey != null &&
                                BrandCatalog.findByKey(selectedBrandKey)?.key == spec.key,
                            onClick = {
                                onSelectBrandKey(spec.key)
                                onDismiss()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BrandGridTile(
    spec: BrandSpec,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = FSAuthTheme.colors
    val tileShape = RoundedCornerShape(13.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(tileShape)
            .background(if (selected) colors.primarySoft else colors.bgSurface)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) colors.primary else colors.borderHairline,
                shape = tileShape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            BrandIconBadge(
                brandKey = spec.key,
                fallbackTitle = spec.displayName,
                size = 38.dp,
                cornerRadius = 11.dp
            )
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(colors.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = colors.onPrimary,
                        modifier = Modifier.size(10.dp)
                    )
                }
            }
        }
        Text(
            text = spec.displayName,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) colors.primary else colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}
