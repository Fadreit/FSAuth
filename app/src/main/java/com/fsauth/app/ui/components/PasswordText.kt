package com.fsauth.app.ui.components

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.fsauth.app.ui.theme.FSAuthTheme

/**
 * Monospace password display with gentle syntax highlighting for letters, digits, and symbols
 * to eliminate 0/O and 1/l/I visual ambiguity.
 */
@Composable
fun ColorizedPasswordText(
    password: String,
    fontSize: TextUnit = 14.sp,
    textAlign: TextAlign = TextAlign.Start,
    modifier: Modifier = Modifier
) {
    val colors = FSAuthTheme.colors
    val annotated = buildAnnotatedString {
        password.forEach { ch ->
            when {
                ch.isDigit() -> withStyle(
                    SpanStyle(color = colors.pwDigit, fontWeight = FontWeight.Bold)
                ) { append(ch) }

                ch.isLetter() -> withStyle(
                    SpanStyle(color = colors.pwLetter, fontWeight = FontWeight.Medium)
                ) { append(ch) }

                else -> withStyle(
                    SpanStyle(color = colors.pwSymbol, fontWeight = FontWeight.Bold)
                ) { append(ch) }
            }
        }
    }

    Text(
        text = annotated,
        fontFamily = FontFamily.Monospace,
        fontSize = fontSize,
        letterSpacing = 0.6.sp,
        lineHeight = (fontSize.value * 1.45f).sp,
        textAlign = textAlign,
        modifier = modifier
    )
}
