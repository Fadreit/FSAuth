package com.fsauth.app.ui.autofill

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fsauth.app.crypto.TotpEngine
import com.fsauth.app.data.repository.DomainMatcher
import com.fsauth.app.domain.model.VaultItem
import com.fsauth.app.domain.model.VaultItemType
import com.fsauth.app.service.AutofillBindingHelper
import com.fsauth.app.ui.components.BrandAvatar
import com.fsauth.app.ui.components.BrandIconBadge
import com.fsauth.app.ui.components.ColorizedPasswordText
import com.fsauth.app.ui.components.FSAuthEmblem
import com.fsauth.app.ui.components.FSAuthSearchBar
import com.fsauth.app.ui.components.FilterCapsuleChip
import com.fsauth.app.ui.components.HairlineCard
import com.fsauth.app.ui.components.MicroTagBadge
import com.fsauth.app.ui.components.TotpCountdownRing
import com.fsauth.app.ui.theme.FSAuthTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

@Composable
private fun AutofillOverlayBackdrop(
    onDismiss: () -> Unit,
    sheetContent: @Composable () -> Unit
) {
    val colors = FSAuthTheme.colors
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.scrim)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(colors.bgSurface)
                .border(
                    width = 1.dp,
                    color = colors.borderHairline,
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .navigationBarsPadding()
                .imePadding()
        ) {
            // Subtle bottom-sheet drag pill
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 36.dp, height = 4.dp)
                        .clip(CircleShape)
                        .background(colors.borderStrong)
                )
            }
            sheetContent()
        }
    }
}

/**
 * In-overlay credential & 2FA OTP picker with dedicated multi-candidate matching section,
 * instant full-vault search (including Pinyin), live 2FA code preview in OTP mode,
 * and automatic first-use binding prompt for unbound items.
 */
@Composable
fun AutofillPickerSheet(
    items: List<VaultItem>,
    isOtpMode: Boolean = false,
    targetPackage: String?,
    targetDomain: String?,
    targetDescriptor: AutofillBindingHelper.TargetDescriptor?,
    matchesSearch: (VaultItem, String) -> Boolean,
    onFillItem: (item: VaultItem, bindToTarget: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = FSAuthTheme.colors
    var searchQuery by remember { mutableStateOf("") }
    var pendingBindItem by remember { mutableStateOf<VaultItem?>(null) }
    var epochSec by remember { mutableLongStateOf(System.currentTimeMillis() / 1000L) }
    var remainingSec by remember { mutableIntStateOf(TotpEngine.remainingSeconds(epochSec)) }

    LaunchedEffect(isOtpMode) {
        if (!isOtpMode) return@LaunchedEffect
        while (isActive) {
            val now = System.currentTimeMillis() / 1000L
            epochSec = now
            remainingSec = TotpEngine.remainingSeconds(now)
            delay(1000L)
        }
    }

    val filtered = remember(items, searchQuery) {
        if (searchQuery.isBlank()) items else items.filter { matchesSearch(it, searchQuery) }
    }
    val boundCandidates = remember(filtered, targetPackage, targetDomain, targetDescriptor) {
        if (targetDescriptor == null) emptyList()
        else filtered.filter { AutofillBindingHelper.isBoundToTarget(it, targetPackage, targetDomain) }
    }
    val otherCandidates = remember(filtered, boundCandidates) {
        val boundIds = boundCandidates.mapTo(HashSet()) { it.id }
        filtered.filterNot { it.id in boundIds }
    }

    AutofillOverlayBackdrop(onDismiss = onDismiss) {
        val confirmItem = pendingBindItem
        if (confirmItem != null && targetDescriptor != null) {
            BindCredentialPromptContent(
                item = confirmItem,
                target = targetDescriptor,
                existingDifferentBinding = AutofillBindingHelper.existingDifferentBinding(
                    item = confirmItem,
                    packageName = targetPackage,
                    webDomain = targetDomain
                ),
                onBindAndFill = { onFillItem(confirmItem, true) },
                onFillOnly = { onFillItem(confirmItem, false) },
                onBack = { pendingBindItem = null }
            )
        } else {
            // Picker Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 14.dp, top = 4.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    FSAuthEmblem(height = 24.dp)
                    Column {
                        Text(
                            text = if (isOtpMode) "选择两步验证码" else "选择 FSAuth 凭证",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        if (targetDescriptor != null) {
                            Text(
                                text = targetDescriptor.displayLabel,
                                fontSize = 11.5.sp,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                SheetCloseButton(onClick = onDismiss)
            }

            HorizontalDivider(color = colors.borderHairline)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FSAuthSearchBar(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    placeholder = if (isOtpMode) "搜索验证器或账号" else "搜索凭证或账号"
                )

                if (filtered.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = when {
                                items.isEmpty() && isOtpMode -> "凭证库中暂无 2FA 验证器"
                                items.isEmpty() -> "凭证库中暂无账号密码凭证"
                                else -> "未找到匹配项"
                            },
                            fontSize = 13.sp,
                            color = colors.textTertiary
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 380.dp),
                        contentPadding = PaddingValues(bottom = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (boundCandidates.isNotEmpty()) {
                            item(key = "section_matched") {
                                Text(
                                    text = "匹配当前页面（${boundCandidates.size}）",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.primary,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                )
                            }
                            items(boundCandidates, key = { "bound_${it.id}" }) { item ->
                                PickerCandidateCard(
                                    item = item,
                                    isBound = true,
                                    isOtpMode = isOtpMode,
                                    epochSec = epochSec,
                                    remainingSec = remainingSec,
                                    hasTarget = targetDescriptor != null,
                                    onClick = { onFillItem(item, false) }
                                )
                            }
                        }

                        if (otherCandidates.isNotEmpty()) {
                            if (boundCandidates.isNotEmpty()) {
                                item(key = "section_other") {
                                    Text(
                                        text = if (isOtpMode) "其他验证器（${otherCandidates.size}）" else "全部其他凭证（${otherCandidates.size}）",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textTertiary,
                                        modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 2.dp)
                                    )
                                }
                            }
                            items(otherCandidates, key = { "other_${it.id}" }) { item ->
                                PickerCandidateCard(
                                    item = item,
                                    isBound = false,
                                    isOtpMode = isOtpMode,
                                    epochSec = epochSec,
                                    remainingSec = remainingSec,
                                    hasTarget = targetDescriptor != null,
                                    onClick = {
                                        if (targetDescriptor != null) {
                                            pendingBindItem = item
                                        } else {
                                            onFillItem(item, false)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PickerCandidateCard(
    item: VaultItem,
    isBound: Boolean,
    isOtpMode: Boolean,
    epochSec: Long,
    remainingSec: Int,
    hasTarget: Boolean,
    onClick: () -> Unit
) {
    val colors = FSAuthTheme.colors
    HairlineCard(
        cornerRadius = 14.dp,
        borderColor = if (isBound) colors.primarySoftBorder else colors.borderHairline,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            BrandAvatar(item = item, size = 38.dp, cornerRadius = 11.dp)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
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
                    if (!isOtpMode && item.hasTotp) {
                        MicroTagBadge(label = "2FA", accent = true)
                    }
                }
                Text(
                    text = item.username.ifBlank { item.url.ifBlank { "无用户名" } },
                    fontSize = 12.sp,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (isOtpMode && item.hasTotp) {
                val liveCode = remember(item.totpSecret, epochSec) {
                    TotpEngine.generateCode(item.totpSecret, epochSec)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = liveCode,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = if (remainingSec <= 5) colors.danger else colors.primary
                    )
                    TotpCountdownRing(remainingSeconds = remainingSec, size = 24.dp)
                }
            } else if (isBound) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(colors.successSoft)
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "已绑定",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.success
                    )
                }
            } else if (hasTarget) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(colors.bgSurfaceMuted)
                        .border(1.dp, colors.borderHairline, RoundedCornerShape(7.dp))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "未绑定",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.textTertiary
                    )
                }
            }
        }
    }
}

@Composable
private fun BindCredentialPromptContent(
    item: VaultItem,
    target: AutofillBindingHelper.TargetDescriptor,
    existingDifferentBinding: String?,
    onBindAndFill: () -> Unit,
    onFillOnly: () -> Unit,
    onBack: () -> Unit
) {
    val colors = FSAuthTheme.colors
    val targetKindLabel = if (target.isWeb) "网站" else "应用"

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 14.dp, top = 4.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(colors.primarySoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Link,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(17.dp)
                )
            }
            Text(
                text = "绑定此$targetKindLabel？",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
        }
        SheetCloseButton(onClick = onBack)
    }

    HorizontalDivider(color = colors.borderHairline)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Credential + Target Visual Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(colors.bgSurfaceMuted)
                .border(1.dp, colors.borderHairline, RoundedCornerShape(14.dp))
                .padding(13.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(11.dp)
            ) {
                BrandAvatar(item = item, size = 40.dp, cornerRadius = 11.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (item.username.isNotBlank()) {
                        Text(
                            text = item.username,
                            fontSize = 12.sp,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            HorizontalDivider(color = colors.borderHairline)

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (target.isWeb) Icons.Rounded.Language else Icons.Rounded.Android,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = target.displayLabel,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Text(
            text = "凭证「${item.title}」尚未绑定当前$targetKindLabel。是否将其绑定？绑定后下次打开时将自动匹配并提示填充。",
            fontSize = 13.sp,
            lineHeight = 19.sp,
            color = colors.textSecondary
        )

        if (!existingDifferentBinding.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.warningSoft)
                    .border(1.dp, colors.warning.copy(alpha = 0.28f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 11.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "该凭证当前已绑定「$existingDifferentBinding」，选择绑定将更新为「${target.rawValue}」。",
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = colors.textPrimary
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onFillOnly,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("仅本次填充", color = colors.textPrimary, fontSize = 13.5.sp)
            }
            Button(
                onClick = onBindAndFill,
                modifier = Modifier.weight(1.3f),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
            ) {
                Text("绑定并填充", fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
            }
        }
    }
}

/**
 * Polished Material 3 bottom sheet for confirming & editing a newly captured login credential
 * (or updating an existing credential's password) from Android Autofill SaveRequest.
 */
@Composable
fun AutofillSaveConfirmSheet(
    initialTitle: String,
    initialUsername: String,
    initialPassword: String,
    targetPackage: String?,
    targetDomain: String?,
    targetDescriptor: AutofillBindingHelper.TargetDescriptor?,
    existingMatch: VaultItem?,
    isSaving: Boolean,
    onConfirmSave: (title: String, username: String, password: String, updateExistingId: String?) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = FSAuthTheme.colors
    var updateExisting by remember(existingMatch?.id) { mutableStateOf(existingMatch != null) }
    var title by remember(existingMatch?.id, initialTitle) {
        mutableStateOf(existingMatch?.title ?: initialTitle)
    }
    var username by remember(initialUsername) {
        mutableStateOf(initialUsername.ifBlank { existingMatch?.username.orEmpty() })
    }
    var password by remember(initialPassword) { mutableStateOf(initialPassword) }
    var revealPassword by remember { mutableStateOf(false) }

    val previewBrandKey = remember(title, targetDomain, targetPackage) {
        DomainMatcher.inferBrandKey(
            title = title,
            url = targetDomain.orEmpty(),
            packageName = targetPackage.orEmpty(),
            type = VaultItemType.LOGIN
        )
    }

    AutofillOverlayBackdrop(onDismiss = onDismiss) {
        // Header with Brand Icon + Security Badge
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, end = 14.dp, top = 4.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                BrandIconBadge(
                    brandKey = previewBrandKey,
                    fallbackTitle = title.ifBlank { "新" },
                    size = 42.dp,
                    cornerRadius = 12.dp
                )
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (updateExisting && existingMatch != null) "更新已有凭证" else "保存到 FSAuth",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(colors.successSoft)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "本地加密",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.success
                            )
                        }
                    }
                    Text(
                        text = "加密保存于本机，不上传云端",
                        fontSize = 11.5.sp,
                        color = colors.textSecondary
                    )
                }
            }
            SheetCloseButton(onClick = onDismiss)
        }

        HorizontalDivider(color = colors.borderHairline)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Target Binding Summary Pill
            if (targetDescriptor != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.bgSurfaceMuted)
                        .border(1.dp, colors.borderHairline, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (targetDescriptor.isWeb) Icons.Rounded.Language else Icons.Rounded.Android,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "自动绑定至 ${targetDescriptor.displayLabel}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Existing credential detection toggle
            if (existingMatch != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterCapsuleChip(
                        label = "更新「${existingMatch.title}」",
                        selected = updateExisting,
                        onClick = {
                            updateExisting = true
                            title = existingMatch.title
                        },
                        modifier = Modifier.weight(1f)
                    )
                    FilterCapsuleChip(
                        label = "另存为新凭证",
                        selected = !updateExisting,
                        onClick = {
                            updateExisting = false
                            title = initialTitle
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (updateExisting) {
                    Text(
                        text = "将更新原凭证密码，旧密码会自动归档到密码历史中。",
                        fontSize = 11.5.sp,
                        color = colors.textSecondary
                    )
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("标题") },
                placeholder = { Text("如：GitHub、哔哩哔哩") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("用户名 / 邮箱") },
                placeholder = { Text("user@example.com") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("密码") },
                singleLine = true,
                visualTransformation = if (revealPassword) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                trailingIcon = {
                    IconButton(onClick = { revealPassword = !revealPassword }) {
                        Icon(
                            imageVector = if (revealPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = if (revealPassword) "隐藏密码" else "显示密码",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            if (revealPassword && password.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(11.dp))
                        .background(colors.pwBg)
                        .border(1.dp, colors.borderHairline, RoundedCornerShape(11.dp))
                        .padding(horizontal = 12.dp, vertical = 9.dp)
                ) {
                    ColorizedPasswordText(password = password, fontSize = 13.5.sp)
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !isSaving,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("不保存", color = colors.textPrimary)
                }
                Button(
                    onClick = {
                        onConfirmSave(
                            title.trim(),
                            username.trim(),
                            password,
                            if (updateExisting) existingMatch?.id else null
                        )
                    },
                    enabled = !isSaving && (password.isNotEmpty() || username.isNotBlank()),
                    modifier = Modifier.weight(2f),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (updateExisting && existingMatch != null) "更新密码" else "加密保存",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun SheetCloseButton(onClick: () -> Unit) {
    val colors = FSAuthTheme.colors
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(colors.bgSurfaceMuted)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = "关闭",
            tint = colors.textSecondary,
            modifier = Modifier.size(16.dp)
        )
    }
}
