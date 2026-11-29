package com.fsauth.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fsauth.app.ui.theme.FSAuthTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Artistic geometric shield + keyhole emblem used across Vault, Authenticator, Settings, and Lock screens.
 */
@Composable
fun FSAuthBrandIcon(
    size: Dp = 31.dp,
    cornerRadius: Dp = 10.dp,
    modifier: Modifier = Modifier
) {
    val colors = FSAuthTheme.colors
    val bgBrush = Brush.linearGradient(
        colors = listOf(colors.brandGradStart, colors.brandGradMid, colors.brandGradEnd)
    )

    Canvas(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
    ) {
        val w = this.size.width
        val h = this.size.height
        val radiusPx = cornerRadius.toPx()

        drawRoundRect(
            brush = bgBrush,
            cornerRadius = CornerRadius(radiusPx, radiusPx)
        )

        drawRoundRect(
            color = Color.White.copy(alpha = 0.24f),
            cornerRadius = CornerRadius(radiusPx, radiusPx),
            style = Stroke(width = w * 0.042f)
        )

        val shieldPath = buildShieldPath(w, h)

        drawPath(
            path = shieldPath,
            color = Color.White.copy(alpha = 0.18f)
        )
        drawPath(
            path = shieldPath,
            color = Color.White.copy(alpha = 0.94f),
            style = Stroke(width = w * 0.048f, join = StrokeJoin.Round)
        )

        drawKeyhole(w, h, alpha = 1f)
    }
}

/**
 * Choreographed animated hero emblem for the first-launch welcome screen:
 * 1) Rounded badge springs in
 * 2) Shield contour draws stroke-by-stroke with soft inner fill bloom
 * 3) Precision keyhole illuminates
 * 4) Subtle ambient breathing halo pulses softly behind the emblem
 */
@Composable
fun AnimatedFSAuthLogo(
    size: Dp = 88.dp,
    cornerRadius: Dp = 26.dp,
    modifier: Modifier = Modifier
) {
    val colors = FSAuthTheme.colors
    val badgeScale = remember { Animatable(0.72f) }
    val badgeAlpha = remember { Animatable(0f) }
    val shieldDrawProgress = remember { Animatable(0f) }
    val shieldFillAlpha = remember { Animatable(0f) }
    val keyholeAlpha = remember { Animatable(0f) }
    val keyholeScale = remember { Animatable(0.65f) }

    LaunchedEffect(Unit) {
        launch {
            badgeAlpha.animateTo(1f, tween(280, easing = FastOutSlowInEasing))
        }
        launch {
            badgeScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.64f,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
        delay(180L)
        launch {
            shieldDrawProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 560, easing = FastOutSlowInEasing)
            )
        }
        delay(260L)
        launch {
            shieldFillAlpha.animateTo(0.19f, tween(340, easing = FastOutSlowInEasing))
        }
        delay(120L)
        launch {
            keyholeAlpha.animateTo(1f, tween(280, easing = FastOutSlowInEasing))
        }
        launch {
            keyholeScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.68f,
                    stiffness = Spring.StiffnessMedium
                )
            )
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "welcome_logo_halo")
    val haloScaleState = infiniteTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.09f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "halo_scale"
    )
    val haloAlphaState = infiniteTransition.animateFloat(
        initialValue = 0.14f,
        targetValue = 0.28f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "halo_alpha"
    )

    val bgBrush = remember(colors.brandGradStart, colors.brandGradMid, colors.brandGradEnd) {
        Brush.linearGradient(
            colors = listOf(colors.brandGradStart, colors.brandGradMid, colors.brandGradEnd)
        )
    }
    // Static radial brush; dynamic breathing alpha & scale stay strictly on GPU graphicsLayer
    // so AnimatedFSAuthLogo never recomposes on every animation frame.
    val haloBrush = remember(colors.brandGradMid, colors.brandGradEnd) {
        Brush.radialGradient(
            colors = listOf(
                colors.brandGradMid,
                colors.brandGradEnd.copy(alpha = 0.45f),
                Color.Transparent
            )
        )
    }
    val pathMeasure = remember { PathMeasure() }
    val animatedShieldPath = remember { Path() }

    Box(
        modifier = modifier.size(size * 1.65f),
        contentAlignment = Alignment.Center
    ) {
        // Ambient breathing halo (draw/layer phase only)
        Box(
            modifier = Modifier
                .size(size * 1.62f)
                .graphicsLayer {
                    val s = haloScaleState.value
                    scaleX = s
                    scaleY = s
                    alpha = haloAlphaState.value * badgeAlpha.value
                }
                .clip(CircleShape)
                .background(haloBrush)
        )

        val shape = RoundedCornerShape(cornerRadius)
        Canvas(
            modifier = Modifier
                .size(size)
                .graphicsLayer {
                    scaleX = badgeScale.value
                    scaleY = badgeScale.value
                    alpha = badgeAlpha.value
                }
                .shadow(
                    elevation = 20.dp,
                    shape = shape,
                    ambientColor = colors.brandGradStart.copy(alpha = 0.35f),
                    spotColor = colors.brandGradStart.copy(alpha = 0.38f)
                )
                .clip(shape)
        ) {
            val w = this.size.width
            val h = this.size.height
            val radiusPx = cornerRadius.toPx()

            drawRoundRect(
                brush = bgBrush,
                cornerRadius = CornerRadius(radiusPx, radiusPx)
            )
            drawRoundRect(
                color = Color.White.copy(alpha = 0.26f),
                cornerRadius = CornerRadius(radiusPx, radiusPx),
                style = Stroke(width = w * 0.036f)
            )

            val shieldPath = buildShieldPath(w, h)
            if (shieldFillAlpha.value > 0f) {
                drawPath(
                    path = shieldPath,
                    color = Color.White.copy(alpha = shieldFillAlpha.value)
                )
            }

            if (shieldDrawProgress.value > 0f) {
                pathMeasure.setPath(shieldPath, false)
                animatedShieldPath.reset()
                pathMeasure.getSegment(
                    startDistance = 0f,
                    stopDistance = pathMeasure.length * shieldDrawProgress.value,
                    destination = animatedShieldPath,
                    startWithMoveTo = true
                )
                drawPath(
                    path = animatedShieldPath,
                    color = Color.White.copy(alpha = 0.96f),
                    style = Stroke(
                        width = w * 0.046f,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }

            if (keyholeAlpha.value > 0f) {
                scale(
                    scale = keyholeScale.value,
                    pivot = Offset(w * 0.50f, h * 0.51f)
                ) {
                    drawKeyhole(w, h, alpha = keyholeAlpha.value)
                }
            }
        }
    }
}

private fun buildShieldPath(w: Float, h: Float): Path = Path().apply {
    moveTo(w * 0.50f, h * 0.21f)
    lineTo(w * 0.74f, h * 0.31f)
    lineTo(w * 0.74f, h * 0.485f)
    cubicTo(
        w * 0.74f, h * 0.635f,
        w * 0.635f, h * 0.758f,
        w * 0.50f, h * 0.803f
    )
    cubicTo(
        w * 0.365f, h * 0.758f,
        w * 0.26f, h * 0.635f,
        w * 0.26f, h * 0.485f
    )
    lineTo(w * 0.26f, h * 0.31f)
    close()
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawKeyhole(
    w: Float,
    h: Float,
    alpha: Float
) {
    val color = Color.White.copy(alpha = alpha)
    drawCircle(
        color = color,
        radius = w * 0.073f,
        center = Offset(w * 0.50f, h * 0.445f)
    )
    val stemPath = Path().apply {
        moveTo(w * 0.468f, h * 0.49f)
        lineTo(w * 0.448f, h * 0.625f)
        lineTo(w * 0.552f, h * 0.625f)
        lineTo(w * 0.532f, h * 0.49f)
        close()
    }
    drawPath(path = stemPath, color = color)
}

/**
 * Artistic stylized "FSAuth." wordmark usable standalone (Welcome/Lock) or inside FSAuthBrandLockup.
 */
@Composable
fun FSAuthWordmark(
    fontSize: TextUnit = 21.sp,
    modifier: Modifier = Modifier
) {
    val colors = FSAuthTheme.colors
    val wordmarkBrush = Brush.linearGradient(
        colors = listOf(colors.wordmarkGradStart, colors.wordmarkGradMid, colors.wordmarkGradEnd)
    )
    val dotBrush = Brush.linearGradient(
        colors = listOf(colors.brandGradStart, colors.brandGradEnd)
    )
    val dotSize = (fontSize.value * 0.21f).dp.coerceIn(4.5.dp, 7.dp)

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.Bottom
    ) {
        Text(
            text = buildAnnotatedString {
                withStyle(
                    SpanStyle(
                        brush = wordmarkBrush,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.9).sp
                    )
                ) {
                    append("FS")
                }
                withStyle(
                    SpanStyle(
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.6).sp
                    )
                ) {
                    append("Auth")
                }
            },
            fontSize = fontSize,
            fontFamily = FontFamily.SansSerif
        )
        Box(
            modifier = Modifier
                .padding(start = 2.5.dp, bottom = (fontSize.value * 0.19f).dp)
                .size(dotSize)
                .clip(CircleShape)
                .background(dotBrush)
        )
    }
}

/**
 * Artistic top-left lockup: geometric FSAuth emblem + gradient "FS" + crisp "Auth" + luminous dot.
 */
@Composable
fun FSAuthBrandLockup(
    iconSize: Dp = 31.dp,
    fontSize: TextUnit = 21.sp,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        FSAuthBrandIcon(size = iconSize)
        FSAuthWordmark(fontSize = fontSize)
    }
}

/**
 * Crisp GitHub Octocat glyph for Settings footer button.
 */
@Composable
fun GitHubMarkIcon(
    tint: Color,
    size: Dp = 20.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val s = this.size.width / 24f
        val path = Path().apply {
            moveTo(12f * s, 2f * s)
            cubicTo(6.48f * s, 2f * s, 2f * s, 6.48f * s, 2f * s, 12.02f * s)
            cubicTo(2f * s, 16.44f * s, 4.87f * s, 20.20f * s, 8.84f * s, 21.52f * s)
            cubicTo(9.34f * s, 21.61f * s, 9.52f * s, 21.30f * s, 9.52f * s, 21.04f * s)
            cubicTo(9.52f * s, 20.80f * s, 9.51f * s, 20.17f * s, 9.51f * s, 19.34f * s)
            cubicTo(6.73f * s, 19.94f * s, 6.14f * s, 17.99f * s, 6.14f * s, 17.99f * s)
            cubicTo(5.68f * s, 16.84f * s, 5.03f * s, 16.53f * s, 5.03f * s, 16.53f * s)
            cubicTo(4.12f * s, 15.91f * s, 5.10f * s, 15.92f * s, 5.10f * s, 15.92f * s)
            cubicTo(6.10f * s, 15.99f * s, 6.63f * s, 16.95f * s, 6.63f * s, 16.95f * s)
            cubicTo(7.52f * s, 18.48f * s, 8.97f * s, 18.04f * s, 9.54f * s, 17.78f * s)
            cubicTo(9.63f * s, 17.14f * s, 9.89f * s, 16.70f * s, 10.18f * s, 16.45f * s)
            cubicTo(7.96f * s, 16.19f * s, 5.62f * s, 15.33f * s, 5.62f * s, 11.49f * s)
            cubicTo(5.62f * s, 10.40f * s, 6.01f * s, 9.51f * s, 6.65f * s, 8.81f * s)
            cubicTo(6.55f * s, 8.55f * s, 6.20f * s, 7.53f * s, 6.75f * s, 6.16f * s)
            cubicTo(6.75f * s, 6.16f * s, 7.59f * s, 5.89f * s, 9.50f * s, 7.18f * s)
            cubicTo(10.30f * s, 6.96f * s, 11.15f * s, 6.85f * s, 12.00f * s, 6.84f * s)
            cubicTo(12.85f * s, 6.85f * s, 13.70f * s, 6.96f * s, 14.50f * s, 7.18f * s)
            cubicTo(16.41f * s, 5.89f * s, 17.25f * s, 6.16f * s, 17.25f * s, 6.16f * s)
            cubicTo(17.80f * s, 7.53f * s, 17.45f * s, 8.55f * s, 17.35f * s, 8.81f * s)
            cubicTo(17.99f * s, 9.51f * s, 18.38f * s, 10.40f * s, 18.38f * s, 11.49f * s)
            cubicTo(18.38f * s, 15.34f * s, 16.04f * s, 16.19f * s, 13.81f * s, 16.44f * s)
            cubicTo(14.17f * s, 16.75f * s, 14.49f * s, 17.36f * s, 14.49f * s, 18.29f * s)
            cubicTo(14.49f * s, 19.63f * s, 14.48f * s, 20.71f * s, 14.48f * s, 21.04f * s)
            cubicTo(14.48f * s, 21.31f * s, 14.66f * s, 21.62f * s, 15.17f * s, 21.52f * s)
            cubicTo(19.14f * s, 20.19f * s, 22f * s, 16.44f * s, 22f * s, 12.02f * s)
            cubicTo(22f * s, 6.48f * s, 17.52f * s, 2f * s, 12f * s, 2f * s)
            close()
        }
        drawPath(path = path, color = tint)
    }
}
