package com.fsauth.app.ui.vault

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.fsauth.app.ui.theme.FSAuthTheme

@Composable
fun TrashSheet(
    trashItems: List<VaultItem>,
    onRestore: (String) -> Unit,
    onDeletePermanently: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = FSAuthTheme.colors

    FSAuthBottomSheet(title = "回收站 (${trashItems.size})", onDismiss = onDismiss) {
        Text(
            text = "已删除的项目将在此保留 30 天，到期后自动清除。",
            fontSize = 12.5.sp,
            color = colors.textSecondary
        )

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
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                trashItems.forEach { item ->
                    HairlineCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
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
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterCapsuleChip(
                                    label = "还原",
                                    selected = true,
                                    onClick = { onRestore(item.id) }
                                )
                                FilterCapsuleChip(
                                    label = "删除",
                                    selected = false,
                                    onClick = { onDeletePermanently(item.id) }
                                )
                            }
                        }
                    }
                }
            }
        }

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
