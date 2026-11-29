package com.fsauth.app.ui.authenticator

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.fsauth.app.service.OfflineQrDecoder
import com.fsauth.app.ui.components.FSAuthBottomSheet
import com.fsauth.app.ui.theme.FSAuthTheme
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

@Composable
fun QrScanSheet(
    title: String = "添加验证器",
    showManualInput: Boolean = true,
    errorMessage: String? = null,
    scanResetKey: Int = 0,
    onBeforeOpenGallery: () -> Unit = {},
    onQrDetected: (String) -> Unit,
    onPickGalleryUri: (Uri) -> Unit,
    onManualInput: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val colors = FSAuthTheme.colors
    val context = LocalContext.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            onPickGalleryUri(uri)
        }
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    FSAuthBottomSheet(title = title, onDismiss = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF07080D))
                .border(1.dp, colors.borderStrong, RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (hasCameraPermission) {
                CameraXQrPreview(
                    scanResetKey = scanResetKey,
                    onQrDetected = onQrDetected,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .size(144.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .border(2.dp, colors.primary, RoundedCornerShape(16.dp))
                )
                Text(
                    text = if (showManualInput) {
                        "支持标准 2FA 及 Google 验证器迁移码"
                    } else {
                        "对准 2FA 验证器二维码自动填入密钥"
                    },
                    fontSize = 11.sp,
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 10.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.55f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text(
                        text = "需要相机权限进行离线扫码",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                    Text(
                        text = "二维码识别 100% 在本机完成，不联网上传画面",
                        fontSize = 11.5.sp,
                        color = Color(0xFF9CA3B5)
                    )
                    Button(
                        onClick = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                    ) {
                        Text("授予相机权限", fontSize = 12.sp)
                    }
                }
            }
        }

        if (!errorMessage.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.dangerSoft)
                    .border(1.dp, colors.danger.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 11.dp, vertical = 8.dp)
            ) {
                Text(
                    text = errorMessage,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = colors.danger
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = {
                    onBeforeOpenGallery()
                    galleryLauncher.launch("image/*")
                },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("相册选图识别", color = colors.textPrimary)
            }
            if (showManualInput) {
                OutlinedButton(
                    onClick = onManualInput,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("手动输入密钥", color = colors.textPrimary)
                }
            }
        }

        Box(modifier = Modifier.padding(bottom = 10.dp))
    }
}

@Composable
private fun CameraXQrPreview(
    scanResetKey: Int,
    onQrDetected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val analyzerExecutor = remember { Executors.newSingleThreadExecutor() }
    val detectedOnce = remember { AtomicBoolean(false) }
    val latestOnQrDetected by rememberUpdatedState(onQrDetected)

    LaunchedEffect(scanResetKey) {
        if (scanResetKey > 0) {
            kotlinx.coroutines.delay(1200L)
            detectedOnce.set(false)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            analyzerExecutor.shutdown()
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            val previewView = PreviewView(ctx).apply {
                scaleType = PreviewView.ScaleType.FILL_CENTER
            }
            val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
            cameraProviderFuture.addListener({
                val cameraProvider = runCatching { cameraProviderFuture.get() }.getOrNull() ?: return@addListener
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                    .also { imageAnalysis ->
                        imageAnalysis.setAnalyzer(analyzerExecutor) { imageProxy ->
                            try {
                                if (!detectedOnce.get()) {
                                    val decoded = OfflineQrDecoder.decodeImageProxy(imageProxy)
                                    if (!decoded.isNullOrBlank() && detectedOnce.compareAndSet(false, true)) {
                                        ContextCompat.getMainExecutor(ctx).execute {
                                            latestOnQrDetected(decoded)
                                        }
                                    }
                                }
                            } finally {
                                imageProxy.close()
                            }
                        }
                    }

                runCatching {
                    cameraProvider.unbindAll()
                    cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        analysis
                    )
                }
            }, ContextCompat.getMainExecutor(ctx))
            previewView
        }
    )
}
