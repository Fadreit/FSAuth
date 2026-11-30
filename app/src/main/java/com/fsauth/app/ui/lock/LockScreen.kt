package com.fsauth.app.ui.lock

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.fsauth.app.ui.components.FSAuthHeroLogo
import com.fsauth.app.ui.theme.FSAuthTheme
import kotlinx.coroutines.delay

@Composable
fun LockScreen(
    biometricEnabled: Boolean,
    errorMessage: String? = null,
    isUnlocking: Boolean = false,
    autoTriggerBiometricKey: Int = 0,
    onUnlockWithPassword: (String) -> Unit,
    onUnlockWithBiometric: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = FSAuthTheme.colors
    val lifecycleOwner = LocalLifecycleOwner.current
    val density = LocalDensity.current
    val scrollState = rememberScrollState()
    var masterPassword by remember { mutableStateOf("") }
    var lastAutoTriggeredKey by remember { mutableIntStateOf(0) }
    val latestUnlockWithBiometric by rememberUpdatedState(onUnlockWithBiometric)

    val imeBottomPx = WindowInsets.ime.getBottom(density)
    val isImeVisible = imeBottomPx > 0

    val emblemHeight by animateDpAsState(
        targetValue = if (isImeVisible) 48.dp else 72.dp,
        animationSpec = tween(220),
        label = "lock_emblem_height"
    )
    val wordmarkSp by animateFloatAsState(
        targetValue = if (isImeVisible) 21f else 26f,
        animationSpec = tween(220),
        label = "lock_wordmark_size"
    )
    val itemSpacing by animateDpAsState(
        targetValue = if (isImeVisible) 10.dp else 14.dp,
        animationSpec = tween(220),
        label = "lock_item_spacing"
    )

    fun submitMasterPassword() {
        if (isUnlocking || masterPassword.isEmpty()) return
        val pwd = masterPassword
        masterPassword = ""
        onUnlockWithPassword(pwd)
    }

    LaunchedEffect(isImeVisible, imeBottomPx) {
        if (isImeVisible) {
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }

    LaunchedEffect(biometricEnabled, autoTriggerBiometricKey, isUnlocking) {
        if (!biometricEnabled || isUnlocking || autoTriggerBiometricKey <= 0) return@LaunchedEffect
        if (autoTriggerBiometricKey == lastAutoTriggeredKey) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (autoTriggerBiometricKey != lastAutoTriggeredKey) {
                lastAutoTriggeredKey = autoTriggerBiometricKey
                // Brief frame delay so the window finishes gaining focus before BiometricPrompt appears
                delay(120L)
                latestUnlockWithBiometric()
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bgPage)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .padding(vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(itemSpacing, Alignment.CenterVertically)
        ) {
            FSAuthHeroLogo(emblemHeight = emblemHeight, wordmarkSize = wordmarkSp.sp)

            Text(
                text = "输入主密码解锁",
                fontSize = 13.sp,
                color = colors.textSecondary
            )

            OutlinedTextField(
                value = masterPassword,
                onValueChange = { masterPassword = it },
                label = { Text("主密码") },
                placeholder = { Text("请输入主密码") },
                singleLine = true,
                enabled = !isUnlocking,
                isError = errorMessage != null,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(
                    onDone = { submitMasterPassword() }
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = if (isImeVisible) 4.dp else 8.dp)
            )

            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage,
                    fontSize = 12.sp,
                    color = colors.danger,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Button(
                onClick = { submitMasterPassword() },
                enabled = !isUnlocking && masterPassword.isNotEmpty(),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
            ) {
                if (isUnlocking) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = colors.snackbarText
                    )
                } else {
                    Text("解锁", fontWeight = FontWeight.SemiBold)
                }
            }

            if (biometricEnabled) {
                OutlinedButton(
                    onClick = onUnlockWithBiometric,
                    enabled = !isUnlocking,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("使用生物识别解锁", color = colors.textPrimary)
                }
            }
        }
    }
}
