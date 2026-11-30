package com.fsauth.app.ui.components

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.fsauth.app.ui.theme.FSAuthTheme

fun buildColorizedPasswordAnnotatedString(
    password: String,
    letterColor: Color,
    digitColor: Color,
    symbolColor: Color
): AnnotatedString = buildAnnotatedString {
    password.forEach { ch ->
        when {
            ch.isDigit() -> withStyle(
                SpanStyle(color = digitColor, fontWeight = FontWeight.Bold)
            ) { append(ch) }

            ch.isLetter() -> withStyle(
                SpanStyle(color = letterColor, fontWeight = FontWeight.Medium)
            ) { append(ch) }

            else -> withStyle(
                SpanStyle(color = symbolColor, fontWeight = FontWeight.Bold)
            ) { append(ch) }
        }
    }
}

@Composable
fun rememberColorizedPasswordVisualTransformation(): VisualTransformation {
    val colors = FSAuthTheme.colors
    return remember(colors.pwLetter, colors.pwDigit, colors.pwSymbol) {
        VisualTransformation { text ->
            TransformedText(
                text = buildColorizedPasswordAnnotatedString(
                    password = text.text,
                    letterColor = colors.pwLetter,
                    digitColor = colors.pwDigit,
                    symbolColor = colors.pwSymbol
                ),
                offsetMapping = OffsetMapping.Identity
            )
        }
    }
}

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
    val annotated = buildColorizedPasswordAnnotatedString(
        password = password,
        letterColor = colors.pwLetter,
        digitColor = colors.pwDigit,
        symbolColor = colors.pwSymbol
    )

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
