package com.fsauth.app.ui.onboarding

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.autofill.AutofillManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.fsauth.app.ui.components.AnimatedFSAuthLogo
import com.fsauth.app.ui.components.EmbeddedDocumentView
import com.fsauth.app.ui.components.FSAuthBottomSheet
import com.fsauth.app.ui.components.FSAuthBrandIcon
import com.fsauth.app.ui.components.FSAuthWordmark
import com.fsauth.app.ui.components.FilterCapsuleChip
import com.fsauth.app.ui.components.HairlineCard
import com.fsauth.app.ui.components.MicroTagBadge
import com.fsauth.app.ui.theme.FSAuthTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun OnboardingScreen(
    isVaultInitialized: Boolean,
    isBusy: Boolean,
    onCreateMasterPassword: (password: String, onSuccess: () -> Unit) -> Unit,
    onFinish: () -> Unit,
    onFinishAndImport: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = FSAuthTheme.colors
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Step 0 = Animated Welcome Screen; Steps 1..3 = Guided Setup Wizard
    var step by remember(isVaultInitialized) {
        mutableIntStateOf(if (isVaultInitialized) 2 else 0)
    }
    var showAgreementSheet by remember { mutableStateOf(false) }

    var masterPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var passwordError by remember { mutableStateOf<String?>(null) }

    fun queryAutofillEnabled(): Boolean {
        val afm = context.getSystemService(AutofillManager::class.java)
        return runCatching { afm?.hasEnabledAutofillServices() == true }.getOrDefault(false)
    }

    var autofillEnabled by remember { mutableStateOf(queryAutofillEnabled()) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val nowEnabled = queryAutofillEnabled()
                if (!autofillEnabled && nowEnabled) {
                    onShowMessage("已开启系统自动填充")
                }
                autofillEnabled = nowEnabled
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val strengthLevel = remember(masterPassword) { computePasswordStrength(masterPassword) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bgPage)
            .navigationBarsPadding()
    ) {
        AnimatedContent(
            targetState = step,
            transitionSpec = {
                val forward = targetState > initialState
                val slideIn = slideInHorizontally(
                    animationSpec = tween(320, easing = FastOutSlowInEasing),
                    initialOffsetX = { width -> if (forward) width / 4 else -width / 4 }
                ) + fadeIn(tween(280))
                val slideOut = slideOutHorizontally(
                    animationSpec = tween(240, easing = FastOutSlowInEasing),
                    targetOffsetX = { width -> if (forward) -width / 5 else width / 5 }
                ) + fadeOut(tween(180))
                slideIn togetherWith slideOut
            },
            label = "onboarding_step_transition"
        ) { currentStep ->
            if (currentStep == 0) {
                WelcomeStage(
                    onStartSetup = { step = 1 },
                    onOpenAgreement = { showAgreementSheet = true }
                )
            } else {
                SetupWizardStage(
                    step = currentStep,
                    isVaultInitialized = isVaultInitialized,
                    isBusy = isBusy,
                    masterPassword = masterPassword,
                    confirmPassword = confirmPassword,
                    passwordError = passwordError,
                    strengthLevel = strengthLevel,
                    autofillEnabled = autofillEnabled,
                    onMasterPasswordChange = {
                        masterPassword = it
                        passwordError = null
                    },
                    onConfirmPasswordChange = {
                        confirmPassword = it
                        passwordError = null
                    },
                    onBack = {
                        if (currentStep == 1 && !isVaultInitialized) {
                            step = 0
                        } else if (currentStep > 2 || (currentStep == 2 && !isVaultInitialized)) {
                            step = currentStep - 1
                        }
                    },
                    onSkip = onFinish,
                    onOpenAutofillSettings = {
                        runCatching {
                            val intent = Intent(Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE).apply {
                                data = Uri.parse("package:${context.packageName}")
                            }
                            context.startActivity(intent)
                        }.onFailure {
                            onShowMessage("请前往系统设置 → 语言与输入法 → 自动填充服务中选择 FSAuth")
                        }
                    },
                    onFinish = onFinish,
                    onFinishAndImport = onFinishAndImport,
                    onPrimaryAction = {
                        when (currentStep) {
                            1 -> {
                                when {
                                    masterPassword.length < 8 -> passwordError = "主密码长度至少为 8 位"
                                    masterPassword != confirmPassword -> passwordError = "两次输入的主密码不一致"
                                    else -> {
                                        val pwd = masterPassword
                                        onCreateMasterPassword(pwd) {
                                            masterPassword = ""
                                            confirmPassword = ""
                                            step = 2
                                        }
                                    }
                                }
                            }
                            2 -> step = 3
                            else -> onFinish()
                        }
                    }
                )
            }
        }
    }

    if (showAgreementSheet) {
        WelcomeAgreementSheet(onDismiss = { showAgreementSheet = false })
    }
}

private val SmoothDecelerateEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

@Composable
private fun WelcomeStage(
    onStartSetup: () -> Unit,
    onOpenAgreement: () -> Unit
) {
    val colors = FSAuthTheme.colors
    val density = LocalDensity.current
    val titleOffsetPx = remember(density) { with(density) { 18.dp.toPx() } }
    val cardOffsetPx = remember(density) { with(density) { 20.dp.toPx() } }
    val ctaOffsetPx = remember(density) { with(density) { 22.dp.toPx() } }

    // Pre-compose all elements with fixed layout bounds and animate purely on GPU graphicsLayer
    // so Arrangement.SpaceBetween never triggers mid-animation relayout jumps.
    val titleProgress = remember { Animatable(0f) }
    val feature1Progress = remember { Animatable(0f) }
    val feature2Progress = remember { Animatable(0f) }
    val feature3Progress = remember { Animatable(0f) }
    val ctaProgress = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        val spec = tween<Float>(durationMillis = 460, easing = SmoothDecelerateEasing)
        launch {
            delay(180L)
            titleProgress.animateTo(1f, spec)
        }
        launch {
            delay(280L)
            feature1Progress.animateTo(1f, spec)
        }
        launch {
            delay(360L)
            feature2Progress.animateTo(1f, spec)
        }
        launch {
            delay(440L)
            feature3Progress.animateTo(1f, spec)
        }
        launch {
            delay(520L)
            ctaProgress.animateTo(1f, spec)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Upper Hero: Animated Emblem + Wordmark + Calm Tagline
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AnimatedFSAuthLogo(size = 86.dp, cornerRadius = 25.dp)

            Column(
                modifier = Modifier.graphicsLayer {
                    val p = titleProgress.value
                    alpha = p
                    translationY = (1f - p) * titleOffsetPx
                },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FSAuthWordmark(fontSize = 31.sp)
                Text(
                    text = "简单、安全的本地凭证管理",
                    fontSize = 14.5.sp,
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center
                )
            }
        }

        // Middle Highlight List (3 crisp, minimalist rows with fixed layout & GPU-only entrance)
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            WelcomeHighlightRow(
                progressProvider = { feature1Progress.value },
                slideOffsetPx = cardOffsetPx,
                icon = Icons.Rounded.Key,
                iconBg = colors.tintIndigoBg,
                iconFg = colors.tintIndigoFg,
                title = "一站管理全部凭证",
                subtitle = "统一保存账号密码、两步验证与安全笔记"
            )
            WelcomeHighlightRow(
                progressProvider = { feature2Progress.value },
                slideOffsetPx = cardOffsetPx,
                icon = Icons.Rounded.Shield,
                iconBg = colors.tintEmeraldBg,
                iconFg = colors.tintEmeraldFg,
                title = "数据仅存于本机",
                subtitle = "不申请网络权限，本地加密保护隐私"
            )
            WelcomeHighlightRow(
                progressProvider = { feature3Progress.value },
                slideOffsetPx = cardOffsetPx,
                icon = Icons.Rounded.Bolt,
                iconBg = colors.tintSkyBg,
                iconFg = colors.tintSkyFg,
                title = "顺手的自动填充",
                subtitle = "登录时一键填充并自动复制动态验证码"
            )
        }

        // Bottom CTA + Quiet Agreement Link
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    val p = ctaProgress.value
                    alpha = p
                    translationY = (1f - p) * ctaOffsetPx
                },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = onStartSetup,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primary,
                    contentColor = colors.onPrimary
                )
            ) {
                Text(
                    text = "开始设置我的FSAuth",
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.2.sp
                )
            }

            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = colors.textTertiary)) {
                        append("继续即表示同意")
                    }
                    withStyle(
                        SpanStyle(
                            color = colors.primary,
                            fontWeight = FontWeight.Medium
                        )
                    ) {
                        append("《用户协议与隐私声明》")
                    }
                },
                fontSize = 11.5.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onOpenAgreement)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun WelcomeHighlightRow(
    progressProvider: () -> Float,
    slideOffsetPx: Float,
    icon: ImageVector,
    iconBg: Color,
    iconFg: Color,
    title: String,
    subtitle: String
) {
    val colors = FSAuthTheme.colors
    HairlineCard(
        cornerRadius = 15.dp,
        modifier = Modifier.graphicsLayer {
            val p = progressProvider()
            alpha = p
            translationY = (1f - p) * slideOffsetPx
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(13.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconFg,
                    modifier = Modifier.size(19.dp)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = colors.textSecondary
                )
            }
        }
    }
}

@Composable
private fun SetupWizardStage(
    step: Int,
    isVaultInitialized: Boolean,
    isBusy: Boolean,
    masterPassword: String,
    confirmPassword: String,
    passwordError: String?,
    strengthLevel: Int,
    autofillEnabled: Boolean,
    onMasterPasswordChange: (String) -> Unit,
    onConfirmPasswordChange: (String) -> Unit,
    onBack: () -> Unit,
    onSkip: () -> Unit,
    onOpenAutofillSettings: () -> Unit,
    onFinish: () -> Unit,
    onFinishAndImport: () -> Unit,
    onPrimaryAction: () -> Unit
) {
    val colors = FSAuthTheme.colors
    val canReturnToWelcome = step == 1 && !isVaultInitialized

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (canReturnToWelcome) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.bgSurface)
                                .border(1.dp, colors.borderHairline, RoundedCornerShape(10.dp))
                                .clickable(enabled = !isBusy, onClick = onBack),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "返回欢迎页",
                                tint = colors.textSecondary,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                    MicroTagBadge(label = "步骤 $step / 3", accent = true)
                }

                if (step > 1) {
                    FilterCapsuleChip(
                        label = "跳过",
                        selected = false,
                        onClick = onSkip
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                repeat(3) { index ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(if (step > index) colors.primary else colors.borderHairline)
                    )
                }
            }

            when (step) {
                1 -> {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        FSAuthBrandIcon(size = 46.dp, cornerRadius = 14.dp)
                        Text(
                            text = "设置主密码",
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "设置一个容易记住且足够强的主密码，用于保护你的本地数据。",
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            color = colors.textSecondary
                        )
                        OutlinedTextField(
                            value = masterPassword,
                            onValueChange = onMasterPasswordChange,
                            label = { Text("主密码") },
                            placeholder = { Text("请输入至少 8 位主密码") },
                            singleLine = true,
                            enabled = !isBusy,
                            visualTransformation = PasswordVisualTransformation(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = confirmPassword,
                            onValueChange = onConfirmPasswordChange,
                            label = { Text("确认主密码") },
                            placeholder = { Text("请再次输入主密码") },
                            singleLine = true,
                            enabled = !isBusy,
                            isError = passwordError != null,
                            visualTransformation = PasswordVisualTransformation(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (masterPassword.isNotEmpty()) {
                            val (label, barColor) = when (strengthLevel) {
                                1 -> "弱" to colors.danger
                                2 -> "中等" to colors.warning
                                3 -> "较强" to colors.primary
                                else -> "很强" to colors.success
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                repeat(4) { idx ->
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(4.dp)
                                            .clip(CircleShape)
                                            .background(if (idx < strengthLevel) barColor else colors.borderHairline)
                                    )
                                }
                                Text(
                                    text = "强度：$label",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = barColor
                                )
                            }
                        }

                        if (!passwordError.isNullOrBlank()) {
                            Text(
                                text = passwordError,
                                fontSize = 12.sp,
                                color = colors.danger
                            )
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.warningSoft)
                                .border(1.dp, colors.warning.copy(alpha = 0.28f), RoundedCornerShape(12.dp))
                                .padding(12.dp)
                        ) {
                            Text(
                                text = "请妥善牢记主密码。数据仅保存在本机，忘记后无法找回。",
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                                color = colors.textPrimary
                            )
                        }
                    }
                }

                2 -> {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text(
                            text = "开启自动填充",
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "开启后，在其他应用或浏览器登录时可直接填充账号密码，并自动复制对应的 2FA 验证码。",
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            color = colors.textSecondary
                        )
                        HairlineCard(cornerRadius = 15.dp) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(colors.bgSurfaceMuted)
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "自动填充服务 → FSAuth",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textPrimary
                                    )
                                    MicroTagBadge(
                                        label = if (autofillEnabled) "已开启" else "未开启",
                                        accent = autofillEnabled
                                    )
                                }
                                OutlinedButton(
                                    onClick = onOpenAutofillSettings,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(11.dp)
                                ) {
                                    Text(
                                        text = if (autofillEnabled) "已启用自动填充（重新检查）" else "前往系统设置开启",
                                        color = colors.textPrimary
                                    )
                                }
                            }
                        }
                    }
                }

                else -> {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text(
                            text = "准备就绪",
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "凭证库已准备就绪。你可以立即导入已有账号，或直接开始使用。",
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            color = colors.textSecondary
                        )
                        HairlineCard(onClick = onFinishAndImport) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "导入已有数据",
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = "支持 .fsauth、Chrome、Bitwarden、1Password、Google 验证器",
                                        fontSize = 12.sp,
                                        color = colors.textSecondary
                                    )
                                }
                                Icon(Icons.Rounded.ChevronRight, null, tint = colors.textTertiary)
                            }
                        }
                        HairlineCard(onClick = onFinish) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "直接开始使用",
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = "稍后可在设置中随时导入",
                                        fontSize = 12.sp,
                                        color = colors.textSecondary
                                    )
                                }
                                Icon(Icons.Rounded.ChevronRight, null, tint = colors.textTertiary)
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (step > 2 || (step == 2 && !isVaultInitialized)) {
                OutlinedButton(
                    onClick = onBack,
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("上一步", color = colors.textPrimary)
                }
            }
            Button(
                onClick = onPrimaryAction,
                enabled = !isBusy,
                modifier = Modifier
                    .weight(2f)
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = colors.onPrimary
                    )
                } else {
                    Text(
                        text = when (step) {
                            1 -> "创建凭证库"
                            2 -> if (autofillEnabled) "继续" else "稍后设置"
                            else -> "进入 FSAuth"
                        },
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun WelcomeAgreementSheet(onDismiss: () -> Unit) {
    val colors = FSAuthTheme.colors
    FSAuthBottomSheet(title = "用户协议与隐私声明", onDismiss = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            EmbeddedDocumentView(assetPath = "docs/USER_AGREEMENT.md")

            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
            ) {
                Text("我知道了", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

private fun computePasswordStrength(password: String): Int {
    if (password.length < 8) return 1
    var classes = 0
    if (password.any { it.isLowerCase() }) classes++
    if (password.any { it.isUpperCase() }) classes++
    if (password.any { it.isDigit() }) classes++
    if (password.any { !it.isLetterOrDigit() }) classes++
    return when {
        password.length >= 14 && classes >= 3 -> 4
        password.length >= 10 && classes >= 3 -> 3
        classes >= 2 -> 2
        else -> 1
    }
}
