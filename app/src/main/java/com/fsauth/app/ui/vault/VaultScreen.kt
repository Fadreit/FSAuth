package com.fsauth.app.ui.vault

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fsauth.app.crypto.TotpEngine
import com.fsauth.app.domain.model.VaultItem
import com.fsauth.app.domain.model.VaultItemType
import com.fsauth.app.ui.components.BrandAvatar
import com.fsauth.app.ui.components.ExpandableFabOverlay
import com.fsauth.app.ui.components.FSAuthBrandLockup
import com.fsauth.app.ui.components.FSAuthSearchBar
import com.fsauth.app.ui.components.FilterCapsuleChip
import com.fsauth.app.ui.components.HairlineCard
import com.fsauth.app.ui.components.HeaderIconButton
import com.fsauth.app.ui.components.MicroTagBadge
import com.fsauth.app.ui.theme.FSAuthTheme

@Composable
fun VaultScreen(
    items: List<VaultItem>,
    searchQuery: String,
    activeFilterKey: String,
    fabExpanded: Boolean,
    totpEpochSeconds: Long,
    matchesSearch: (VaultItem, String) -> Boolean,
    onSearchChange: (String) -> Unit,
    onFilterChange: (String) -> Unit,
    onFabExpandedChange: (Boolean) -> Unit,
    onOpenGenerator: () -> Unit,
    onLock: () -> Unit,
    onItemClick: (VaultItem) -> Unit,
    onQuickCopy: (label: String, value: String, isTotp: Boolean, totpSecret: String?) -> Unit,
    onCreateLogin: () -> Unit,
    onScanQr: () -> Unit,
    onCreateNote: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = FSAuthTheme.colors

    val filterChips = remember(items) {
        val dynamicTags = items.flatMap { it.tags }.distinct().sorted()
        buildList {
            add("all" to "全部 (${items.size})")
            add("starred" to "★ 星标")
            add("login" to "账密")
            add("totp" to "含 2FA")
            add("note" to "安全笔记")
            dynamicTags.forEach { tag ->
                add("tag:$tag" to "#$tag")
            }
        }
    }

    val filteredItems = remember(items, searchQuery, activeFilterKey) {
        items.filter { item ->
            val matchesFilter = when {
                activeFilterKey == "starred" -> item.starred
                activeFilterKey == "login" -> item.type == VaultItemType.LOGIN
                activeFilterKey == "totp" -> item.hasTotp
                activeFilterKey == "note" -> item.type == VaultItemType.NOTE
                activeFilterKey.startsWith("tag:") -> item.tags.contains(activeFilterKey.removePrefix("tag:"))
                else -> true
            }
            matchesFilter && matchesSearch(item, searchQuery)
        }
    }

    val starredItems = remember(filteredItems) { filteredItems.filter { it.starred } }
    val regularItems = remember(filteredItems) { filteredItems.filterNot { it.starred } }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bgPage)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Brand Header + Search + Filter Capsules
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
                            icon = Icons.Rounded.Key,
                            contentDescription = "密码生成器",
                            onClick = onOpenGenerator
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
                    placeholder = "搜索凭证（支持拼音首字母）"
                )

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filterChips, key = { it.first }) { (key, label) ->
                        FilterCapsuleChip(
                            label = label,
                            selected = activeFilterKey == key,
                            onClick = { onFilterChange(key) }
                        )
                    }
                }
            }

            if (filteredItems.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (items.isEmpty()) "凭证库为空，点击右下角 + 新建或导入" else "未找到匹配项",
                        fontSize = 13.5.sp,
                        color = colors.textTertiary
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (starredItems.isNotEmpty()) {
                        item(key = "header_starred") {
                            SectionHeaderRow("星标置顶", starredItems.size)
                        }
                        items(starredItems, key = { it.id }) { item ->
                            VaultItemCard(
                                item = item,
                                totpEpochSeconds = totpEpochSeconds,
                                onClick = { onItemClick(item) },
                                onQuickCopy = onQuickCopy
                            )
                        }
                    }

                    if (regularItems.isNotEmpty()) {
                        item(key = "header_regular") {
                            Spacer(modifier = Modifier.height(4.dp))
                            SectionHeaderRow("全部凭证", regularItems.size)
                        }
                        items(regularItems, key = { it.id }) { item ->
                            VaultItemCard(
                                item = item,
                                totpEpochSeconds = totpEpochSeconds,
                                onClick = { onItemClick(item) },
                                onQuickCopy = onQuickCopy
                            )
                        }
                    }
                }
            }
        }

        // Dynamic Animated Expandable FAB List
        ExpandableFabOverlay(
            expanded = fabExpanded,
            onExpandedChange = onFabExpandedChange,
            onCreateLogin = onCreateLogin,
            onScanQr = onScanQr,
            onCreateNote = onCreateNote
        )
    }
}

@Composable
private fun SectionHeaderRow(title: String, count: Int) {
    val colors = FSAuthTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.textTertiary
        )
        Text(
            text = count.toString(),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.textTertiary
        )
    }
}

@Composable
private fun VaultItemCard(
    item: VaultItem,
    totpEpochSeconds: Long,
    onClick: () -> Unit,
    onQuickCopy: (label: String, value: String, isTotp: Boolean, totpSecret: String?) -> Unit
) {
    val colors = FSAuthTheme.colors
    val isNote = item.type == VaultItemType.NOTE
    val isTotpOnly = item.type == VaultItemType.TOTP
    val copyLabel = when {
        isNote -> "笔记内容"
        isTotpOnly -> "验证码"
        else -> "密码"
    }
    val copyValue = when {
        isNote -> item.noteContent
        isTotpOnly -> TotpEngine.generateCode(item.totpSecret, totpEpochSeconds)
        else -> item.password
    }

    HairlineCard(onClick = onClick) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            BrandAvatar(item = item)

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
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
                        Text(text = "★", fontSize = 11.5.sp, color = Color(0xFFF59E0B))
                    }
                    if (item.hasTotp) {
                        MicroTagBadge(label = "2FA", accent = true)
                    }
                    if (isNote) {
                        MicroTagBadge(label = "笔记", warning = true)
                    }
                }
                Text(
                    text = item.username,
                    fontSize = 12.5.sp,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(colors.bgSurfaceMuted)
                    .border(1.dp, colors.borderHairline, RoundedCornerShape(11.dp))
                    .clickable {
                        onQuickCopy(
                            "${item.title} $copyLabel",
                            copyValue,
                            isTotpOnly,
                            if (isTotpOnly) item.totpSecret else null
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = "复制$copyLabel",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
