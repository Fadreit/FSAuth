package com.fsauth.app.ui.vault

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fsauth.app.domain.model.VaultItem
import com.fsauth.app.ui.components.BrandAvatar
import com.fsauth.app.ui.components.FSAuthBottomSheet
import com.fsauth.app.ui.components.FilterCapsuleChip
import com.fsauth.app.ui.components.HairlineCard
import com.fsauth.app.ui.components.MicroTagBadge
import com.fsauth.app.ui.components.SelectionCheckCircle
import com.fsauth.app.ui.theme.FSAuthTheme

@Composable
fun TrashSheet(
    trashItems: List<VaultItem>,
    onRestore: (String) -> Unit,
    onDeletePermanently: (String) -> Unit,
    onBatchRestore: (Set<String>) -> Unit,
    onBatchDeletePermanently: (Set<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = FSAuthTheme.colors
    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var pendingPermanentDeleteIds by remember { mutableStateOf<Set<String>?>(null) }

    val allIds = remember(trashItems) { trashItems.mapTo(HashSet()) { it.id } }
    val allSelected = allIds.isNotEmpty() && allIds.all { it in selectedIds }

    fun toggle(id: String) {
        selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
    }

    FSAuthBottomSheet(title = "回收站 (${trashItems.size})", onDismiss = onDismiss) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "已删除项目保留 30 天，到期后自动清除。",
                fontSize = 12.sp,
                color = colors.textSecondary,
                modifier = Modifier.weight(1f)
            )
            if (trashItems.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (selectionMode) {
                        FilterCapsuleChip(
                            label = if (allSelected) "取消全选" else "全选",
                            selected = allSelected,
                            onClick = { selectedIds = if (allSelected) emptySet() else allIds }
                        )
                        FilterCapsuleChip(
                            label = "退出",
                            selected = false,
                            onClick = {
                                selectionMode = false
                                selectedIds = emptySet()
                            }
                        )
                    } else {
                        FilterCapsuleChip(
                            label = "多选",
                            selected = false,
                            onClick = { selectionMode = true }
                        )
                        FilterCapsuleChip(
                            label = "清空",
                            selected = false,
                            onClick = { pendingPermanentDeleteIds = allIds }
                        )
                    }
                }
            }
        }

        if (trashItems.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("回收站为空", fontSize = 13.5.sp, color = colors.textTertiary)
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(trashItems, key = { it.id }) { item ->
                    val isSelected = item.id in selectedIds
                    HairlineCard(
                        backgroundColor = if (isSelected) colors.primarySoft else colors.bgSurface,
                        borderColor = if (isSelected) colors.primarySoftBorder else colors.borderHairline,
                        onClick = {
                            if (selectionMode) toggle(item.id)
                        },
                        onLongClick = {
                            selectionMode = true
                            selectedIds = selectedIds + item.id
                        }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (selectionMode) {
                                SelectionCheckCircle(selected = isSelected)
                            }
                            BrandAvatar(item = item, size = 36.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = item.title,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    MicroTagBadge(label = "剩余 ${item.deletedDaysLeft} 天", warning = true)
                                }
                                Text(
                                    text = item.username,
                                    fontSize = 12.sp,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (!selectionMode) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilterCapsuleChip(
                                        label = "还原",
                                        selected = true,
                                        onClick = { onRestore(item.id) }
                                    )
                                    FilterCapsuleChip(
                                        label = "删除",
                                        selected = false,
                                        onClick = { pendingPermanentDeleteIds = setOf(item.id) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (selectionMode && trashItems.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val ids = selectedIds
                        selectionMode = false
                        selectedIds = emptySet()
                        onBatchRestore(ids)
                    },
                    enabled = selectedIds.isNotEmpty(),
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("还原 (${selectedIds.size})", color = colors.primary, fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = { pendingPermanentDeleteIds = selectedIds },
                    enabled = selectedIds.isNotEmpty(),
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.danger,
                        contentColor = Color.White
                    )
                ) {
                    Text("永久删除 (${selectedIds.size})", fontWeight = FontWeight.SemiBold)
                }
            }
        } else {
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("关闭", color = colors.textPrimary)
            }
        }
    }

    val confirmIds = pendingPermanentDeleteIds
    if (!confirmIds.isNullOrEmpty()) {
        AlertDialog(
            onDismissRequest = { pendingPermanentDeleteIds = null },
            containerColor = colors.bgSurface,
            title = { Text("确认永久删除", fontWeight = FontWeight.Bold, color = colors.textPrimary) },
            text = {
                Text(
                    text = "确定要永久删除这 ${confirmIds.size} 条记录吗？删除后将无法恢复。",
                    fontSize = 13.5.sp,
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingPermanentDeleteIds = null
                        selectionMode = false
                        selectedIds = emptySet()
                        if (confirmIds.size == 1) {
                            onDeletePermanently(confirmIds.first())
                        } else {
                            onBatchDeletePermanently(confirmIds)
                        }
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.danger)
                ) {
                    Text("永久删除", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingPermanentDeleteIds = null }) {
                    Text("取消", color = colors.textSecondary)
                }
            }
        )
    }
}
