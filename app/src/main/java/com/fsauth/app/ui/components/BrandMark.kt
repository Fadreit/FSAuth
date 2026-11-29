package com.fsauth.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fsauth.app.ui.theme.FSAuthColors
import com.fsauth.app.ui.theme.FSAuthTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val ObsidianInk = Color(0xFF0D0F12)
private val DarkBadgeSurface = Color(0xFF161922)
private val CoralCoreLight = Color(0xFFDD5241)
private val CoralCoreDark = Color(0xFFEA5B4A)
private val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)

/**
 * Canonical vector geometry for the user-designed FSAuth emblem:
 * rounded padlock shackle + isometric hexagonal "FS" body + center coral-red rounded square.
 * Matches `ic_launcher_foreground.xml` pixel-for-pixel in the 108x108 Adaptive Icon coordinate space.
 */
private object FSAuthEmblemPaths {
    private fun parse(d: String): Path = PathParser().parsePathString(d).toPath()

    val shacklePath: Path by lazy {
        parse("M36.3,44.0 V33.0 A10.5,10.5 0 0,1 46.8,22.5 H61.2 A10.5,10.5 0 0,1 71.7,33.0 V44.0 L65.4,40.2 V33.0 A4.2,4.2 0 0,0 61.2,28.8 H46.8 A4.2,4.2 0 0,0 42.6,33.0 V40.2 Z")
    }

    val hexBodyPath: Path by lazy {
        parse("M54.0,36.3 L78.6,51.2 V61.4 L72.0,57.4 V54.9 L57.3,46.0 V53.9 L78.6,66.8 V74.2 L54.0,85.5 L39.0,78.6 V71.3 L54.0,78.2 L70.95,69.85 L50.7,57.6 V46.0 L36.0,54.9 V64.0 L48.0,56.7 V64.2 L36.0,71.5 V77.2 L29.4,74.2 V51.2 Z")
    }

    val coreSquarePath: Path by lazy {
        parse("M51.7,65.3 H56.3 A0.8,0.8 0 0,1 57.1,66.1 V70.7 A0.8,0.8 0 0,1 56.3,71.5 H51.7 A0.8,0.8 0 0,1 50.9,70.7 V66.1 A0.8,0.8 0 0,1 51.7,65.3 Z")
    }

    // Tight optical bounds of the padlock-hexagon emblem (aspect ratio 54 : 66)
    const val EMBLEM_LEFT = 27.0f
    const val EMBLEM_TOP = 21.0f
    const val EMBLEM_WIDTH = 54.0f
    const val EMBLEM_HEIGHT = 66.0f
    const val CORE_CENTER_X = 54.0f
    const val CORE_CENTER_Y = 68.4f
    const val HEX_CENTER_X = 54.0f
    const val HEX_CENTER_Y = 61.0f
}

private fun emblemColorsFor(colors: FSAuthColors): Pair<Color, Color> {
    return if (colors.isDark) {
        Color.White to CoralCoreDark
    } else {
        ObsidianInk to CoralCoreLight
    }
}

private fun badgeColorsFor(colors: FSAuthColors): Triple<Color, Color, Color> {
    return if (colors.isDark) {
        Triple(DarkBadgeSurface, Color.White, Color.White.copy(alpha = 0.16f))
    } else {
        Triple(Color.White, ObsidianInk, ObsidianInk.copy(alpha = 0.13f))
    }
}

private fun DrawScope.drawEmblemPaths(
    inkColor: Color,
    accentColor: Color
) {
    drawPath(path = FSAuthEmblemPaths.shacklePath, color = inkColor)
    drawPath(path = FSAuthEmblemPaths.hexBodyPath, color = inkColor)
    drawPath(path = FSAuthEmblemPaths.coreSquarePath, color = accentColor)
}

/**
 * Borderless hexagonal padlock "FS" emblem (with center coral-red square accent).
 * Automatically adapts to Light/Warm (obsidian ink) and Dark/OLED (crisp white).
 */
@Composable
fun FSAuthEmblem(
    height: Dp = 32.dp,
    modifier: Modifier = Modifier
) {
    val colors = FSAuthTheme.colors
    val (inkColor, accentColor) = emblemColorsFor(colors)
    val width = height * (FSAuthEmblemPaths.EMBLEM_WIDTH / FSAuthEmblemPaths.EMBLEM_HEIGHT)

    Canvas(modifier = modifier.size(width = width, height = height)) {
        val scaleFactor = this.size.height / FSAuthEmblemPaths.EMBLEM_HEIGHT
        withTransform({
            scale(scaleX = scaleFactor, scaleY = scaleFactor, pivot = Offset.Zero)
            translate(left = -FSAuthEmblemPaths.EMBLEM_LEFT, top = -FSAuthEmblemPaths.EMBLEM_TOP)
        }) {
            drawEmblemPaths(inkColor = inkColor, accentColor = accentColor)
        }
    }
}

/**
 * Borderless vertical brand lockup (Padlock-Hexagon FS Emblem + Bold Geometric "FSAuth" wordmark)
 * for static hero surfaces such as the Lock screen.
 */
@Composable
fun FSAuthHeroLogo(
    emblemHeight: Dp = 74.dp,
    wordmarkSize: TextUnit = 26.sp,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        FSAuthEmblem(height = emblemHeight)
        FSAuthWordmark(fontSize = wordmarkSize)
    }
}

/**
 * Choreographed Google / Material-Motion style borderless hero logo for the welcome screen:
 * 1) Hexagonal "FS" body scales & settles cleanly into place
 * 2) Top padlock shackle slides down and clicks shut with a subtle physical spring
 * 3) Center coral-red security square blooms crisply at the core
 * 4) Bold black "FSAuth" wordmark glides smoothly into place below
 * All animation values are read strictly inside Canvas draw / graphicsLayer (zero per-frame recomposition).
 */
@Composable
fun AnimatedFSAuthLogo(
    emblemHeight: Dp = 96.dp,
    wordmarkSize: TextUnit = 32.sp,
    modifier: Modifier = Modifier
) {
    val colors = FSAuthTheme.colors
    val density = LocalDensity.current
    val (inkColor, accentColor) = emblemColorsFor(colors)
    val emblemWidth = emblemHeight * (FSAuthEmblemPaths.EMBLEM_WIDTH / FSAuthEmblemPaths.EMBLEM_HEIGHT)
    val wordmarkOffsetPx = remember(density) { with(density) { 12.dp.toPx() } }

    val hexAlpha = remember { Animatable(0f) }
    val hexScale = remember { Animatable(0.84f) }
    val shackleAlpha = remember { Animatable(0f) }
    val shackleOffsetY = remember { Animatable(-11.5f) }
    val coreScale = remember { Animatable(0f) }
    val coreAlpha = remember { Animatable(0f) }
    val wordmarkProgress = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        // 1. Hexagonal FS body enters smoothly
        launch {
            hexAlpha.animateTo(1f, tween(durationMillis = 320, easing = EmphasizedDecelerate))
        }
        launch {
            hexScale.animateTo(1f, tween(durationMillis = 420, easing = EmphasizedDecelerate))
        }

        // 2. Padlock shackle drops and locks shut with a crisp tactile spring
        launch {
            delay(130L)
            launch {
                shackleAlpha.animateTo(1f, tween(durationMillis = 220, easing = EmphasizedDecelerate))
            }
            shackleOffsetY.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = 0.68f,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }

        // 3. Center coral-red square pops cleanly into focus
        launch {
            delay(320L)
            launch {
                coreAlpha.animateTo(1f, tween(durationMillis = 200, easing = EmphasizedDecelerate))
            }
            coreScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.58f,
                    stiffness = Spring.StiffnessMedium
                )
            )
        }

        // 4. Bold geometric "FSAuth" wordmark settles cleanly below
        launch {
            delay(400L)
            wordmarkProgress.animateTo(1f, tween(durationMillis = 420, easing = EmphasizedDecelerate))
        }
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Canvas(modifier = Modifier.size(width = emblemWidth, height = emblemHeight)) {
            val scaleFactor = this.size.height / FSAuthEmblemPaths.EMBLEM_HEIGHT
            withTransform({
                scale(scaleX = scaleFactor, scaleY = scaleFactor, pivot = Offset.Zero)
                translate(left = -FSAuthEmblemPaths.EMBLEM_LEFT, top = -FSAuthEmblemPaths.EMBLEM_TOP)
            }) {
                // Shackle sliding smoothly down into locked position
                val sAlpha = shackleAlpha.value
                if (sAlpha > 0f) {
                    withTransform({
                        translate(left = 0f, top = shackleOffsetY.value)
                    }) {
                        drawPath(
                            path = FSAuthEmblemPaths.shacklePath,
                            color = inkColor.copy(alpha = sAlpha)
                        )
                    }
                }

                // Hexagonal FS body
                val hAlpha = hexAlpha.value
                if (hAlpha > 0f) {
                    val hs = hexScale.value
                    withTransform({
                        scale(
                            scaleX = hs,
                            scaleY = hs,
                            pivot = Offset(FSAuthEmblemPaths.HEX_CENTER_X, FSAuthEmblemPaths.HEX_CENTER_Y)
                        )
                    }) {
                        drawPath(
                            path = FSAuthEmblemPaths.hexBodyPath,
                            color = inkColor.copy(alpha = hAlpha)
                        )
                    }
                }

                // Coral-red square core blooming in
                val cScale = coreScale.value
                val cAlpha = coreAlpha.value
                if (cScale > 0.01f && cAlpha > 0f) {
                    withTransform({
                        scale(
                            scaleX = cScale,
                            scaleY = cScale,
                            pivot = Offset(FSAuthEmblemPaths.CORE_CENTER_X, FSAuthEmblemPaths.CORE_CENTER_Y)
                        )
                    }) {
                        drawPath(
                            path = FSAuthEmblemPaths.coreSquarePath,
                            color = accentColor.copy(alpha = cAlpha)
                        )
                    }
                }
            }
        }

        FSAuthWordmark(
            fontSize = wordmarkSize,
            modifier = Modifier.graphicsLayer {
                val p = wordmarkProgress.value
                alpha = p
                translationY = (1f - p) * wordmarkOffsetPx
            }
        )
    }
}

/**
 * Square rounded-tile brand icon showing the hexagonal padlock "FS" emblem.
 * Used in Settings summary, About, Check Update, and Onboarding setup wizard header.
 * Pure white tile + obsidian ink on Light/Warm; obsidian tile + crisp white on Dark/OLED.
 */
@Composable
fun FSAuthBrandIcon(
    size: Dp = 44.dp,
    cornerRadius: Dp = 13.dp,
    modifier: Modifier = Modifier
) {
    val colors = FSAuthTheme.colors
    val (tileBg, inkColor, borderColor) = badgeColorsFor(colors)
    val accentColor = if (colors.isDark) CoralCoreDark else CoralCoreLight

    Canvas(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
    ) {
        val w = this.size.width
        val radiusPx = cornerRadius.toPx()

        drawRoundRect(
            color = tileBg,
            cornerRadius = CornerRadius(radiusPx, radiusPx)
        )
        drawRoundRect(
            color = borderColor,
            cornerRadius = CornerRadius(radiusPx, radiusPx),
            style = Stroke(width = (w * 0.032f).coerceAtLeast(1.2f))
        )

        // Frame the 14..94 (80x80) viewport inside the rounded tile for crisp breathing margins
        val scaleFactor = w / 80f
        withTransform({
            scale(scaleX = scaleFactor, scaleY = scaleFactor, pivot = Offset.Zero)
            translate(left = -14f, top = -14f)
        }) {
            drawEmblemPaths(inkColor = inkColor, accentColor = accentColor)
        }
    }
}

/**
 * Bold geometric black grotesque "FSAuth" wordmark matching the user's left-hand design.
 */
@Composable
fun FSAuthWordmark(
    fontSize: TextUnit = 21.sp,
    modifier: Modifier = Modifier
) {
    val colors = FSAuthTheme.colors
    val inkColor = if (colors.isDark) Color.White else ObsidianInk

    Text(
        text = "FSAuth",
        fontSize = fontSize,
        fontWeight = FontWeight.Black,
        fontFamily = FontFamily.SansSerif,
        letterSpacing = (-0.6).sp,
        color = inkColor,
        modifier = modifier
    )
}

/**
 * Clean top-left brand lockup: borderless hexagonal padlock "FS" emblem + bold black "FSAuth".
 */
@Composable
fun FSAuthBrandLockup(
    iconSize: Dp = 30.dp,
    fontSize: TextUnit = 21.sp,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FSAuthEmblem(height = iconSize)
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
