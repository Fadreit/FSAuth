package com.fsauth.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fsauth.app.ui.theme.FSAuthTheme

@Composable
fun TotpCountdownRing(
    remainingSeconds: Int,
    periodSeconds: Int = 30,
    size: Dp = 28.dp,
    modifier: Modifier = Modifier
) {
    val colors = FSAuthTheme.colors
    val isExpiring = remainingSeconds <= 5
    val progress by animateFloatAsState(
        targetValue = (remainingSeconds.toFloat() / periodSeconds.toFloat()).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 300, easing = LinearEasing),
        label = "totp_ring_progress"
    )
    val ringColor by animateColorAsState(
        targetValue = if (isExpiring) colors.danger else colors.primary,
        animationSpec = tween(240),
        label = "totp_ring_color"
    )

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val strokeWidth = 2.6.dp.toPx()
            drawArc(
                color = colors.borderHairline,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(width = strokeWidth)
            )
            drawArc(
                color = ringColor,
                startAngle = -90f,
                sweepAngle = 360f * progress,
                useCenter = false,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
        }
        Text(
            text = remainingSeconds.toString(),
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 9.sp,
            color = if (isExpiring) colors.danger else colors.textSecondary
        )
    }
}

@Composable
fun GlobalTotpTimerBar(
    remainingSeconds: Int,
    periodSeconds: Int = 30,
    modifier: Modifier = Modifier
) {
    val colors = FSAuthTheme.colors
    val isExpiring = remainingSeconds <= 5
    val fraction by animateFloatAsState(
        targetValue = (remainingSeconds.toFloat() / periodSeconds.toFloat()).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 320, easing = LinearEasing),
        label = "totp_bar_progress"
    )

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .height(4.dp)
                .clip(CircleShape)
                .background(colors.borderHairline)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(
                        if (isExpiring) {
                            Brush.horizontalGradient(listOf(colors.danger, colors.danger))
                        } else {
                            Brush.horizontalGradient(listOf(colors.brandGradStart, colors.brandGradEnd))
                        }
                    )
            )
        }
        Text(
            text = "${remainingSeconds}s",
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.5.sp,
            color = if (isExpiring) colors.danger else colors.textSecondary,
            textAlign = TextAlign.End,
            modifier = Modifier.widthIn(min = 28.dp)
        )
    }
}
