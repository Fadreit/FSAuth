package com.fsauth.app.ui.lock

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.fsauth.app.ui.components.FSAuthBrandIcon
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
    var masterPassword by remember { mutableStateOf("") }
    var lastAutoTriggeredKey by remember { mutableIntStateOf(0) }
    val latestUnlockWithBiometric by rememberUpdatedState(onUnlockWithBiometric)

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
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            FSAuthBrandIcon(size = 58.dp, cornerRadius = 17.dp)

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "FSAuth",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                Text(
                    text = "输入主密码解锁",
                    fontSize = 12.5.sp,
                    color = colors.textSecondary
                )
            }

            OutlinedTextField(
                value = masterPassword,
                onValueChange = { masterPassword = it },
                label = { Text("主密码") },
                placeholder = { Text("请输入主密码") },
                singleLine = true,
                enabled = !isUnlocking,
                isError = errorMessage != null,
                visualTransformation = PasswordVisualTransformation(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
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
                onClick = {
                    val pwd = masterPassword
                    masterPassword = ""
                    onUnlockWithPassword(pwd)
                },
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
