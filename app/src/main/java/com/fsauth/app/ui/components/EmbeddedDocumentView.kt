package com.fsauth.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fsauth.app.ui.theme.FSAuthTheme

private sealed interface DocBlock {
    data class Heading(val level: Int, val text: String) : DocBlock
    data class Paragraph(val text: String) : DocBlock
    data class Bullet(val text: String, val marker: String = "•") : DocBlock
    data class Quote(val text: String) : DocBlock
    data class CodeBlock(val text: String) : DocBlock
    data object Divider : DocBlock
}

/**
 * Scrollable viewer for real project documentation embedded into APK assets
 * (`README.md`, `CHANGELOG.md`, `USER_AGREEMENT.md`, `LICENSE.txt`).
 */
@Composable
fun EmbeddedDocumentView(
    assetPath: String,
    isPlainText: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colors = FSAuthTheme.colors
    val context = LocalContext.current
    val scrollState = rememberScrollState()

    val rawContent = remember(assetPath) {
        runCatching {
            context.assets.open(assetPath).bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrElse { "文档加载失败（$assetPath）" }
    }

    val blocks = remember(rawContent, isPlainText) {
        if (isPlainText) emptyList() else parseSimpleMarkdown(rawContent)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 220.dp, max = 360.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(colors.bgSurfaceMuted)
            .border(1.dp, colors.borderHairline, RoundedCornerShape(13.dp))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .padding(13.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            if (isPlainText) {
                Text(
                    text = rawContent.trim(),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    lineHeight = 16.5.sp,
                    color = colors.textSecondary
                )
            } else {
                blocks.forEach { block ->
                    when (block) {
                        is DocBlock.Heading -> {
                            val fontSize = when (block.level) {
                                1 -> 15.sp
                                2 -> 13.5.sp
                                else -> 12.5.sp
                            }
                            Text(
                                text = renderInlineMarkdown(block.text, colors.textPrimary, colors.primary),
                                fontSize = fontSize,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary,
                                modifier = Modifier.padding(top = if (block.level <= 2) 4.dp else 2.dp)
                            )
                        }

                        is DocBlock.Paragraph -> {
                            Text(
                                text = renderInlineMarkdown(block.text, colors.textPrimary, colors.primary),
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                                color = colors.textSecondary
                            )
                        }

                        is DocBlock.Bullet -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = block.marker,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.primary
                                )
                                Text(
                                    text = renderInlineMarkdown(block.text, colors.textPrimary, colors.primary),
                                    fontSize = 12.sp,
                                    lineHeight = 18.sp,
                                    color = colors.textSecondary,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        is DocBlock.Quote -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(colors.bgSurface)
                                    .border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 10.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = renderInlineMarkdown(block.text, colors.textPrimary, colors.primary),
                                    fontSize = 11.5.sp,
                                    lineHeight = 17.sp,
                                    color = colors.textSecondary
                                )
                            }
                        }

                        is DocBlock.CodeBlock -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(colors.bgSurface)
                                    .border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
                                    .padding(9.dp)
                            ) {
                                Text(
                                    text = block.text,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    lineHeight = 16.sp,
                                    color = colors.textPrimary
                                )
                            }
                        }

                        DocBlock.Divider -> {
                            HorizontalDivider(
                                color = colors.borderHairline,
                                modifier = Modifier.padding(vertical = 3.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

private val BADGE_LINE_REGEX = Regex("""^\[!\[.*\]\(.*\)\]\(.*\)$""")
private val REF_LINK_DEF_REGEX = Regex("""^\[[^\]]+]:\s*https?://.*$""")
private val NUMBERED_ITEM_REGEX = Regex("""^(\d+\.)\s+(.*)$""")
private val TABLE_SEP_REGEX = Regex("""^\|?(\s*:?-+:?\s*\|)+\s*:?-+:?\s*\|?$""")

private fun parseSimpleMarkdown(markdown: String): List<DocBlock> {
    val result = ArrayList<DocBlock>()
    val lines = markdown.lines()
    var i = 0
    while (i < lines.size) {
        val raw = lines[i]
        val trimmed = raw.trim()

        // Skip blank lines, shield badges, and reference-style link footnotes
        if (trimmed.isEmpty() || BADGE_LINE_REGEX.matches(trimmed) || REF_LINK_DEF_REGEX.matches(trimmed)) {
            i++
            continue
        }

        // Fenced code blocks
        if (trimmed.startsWith("```")) {
            val codeLines = ArrayList<String>()
            i++
            while (i < lines.size && !lines[i].trim().startsWith("```")) {
                codeLines.add(lines[i])
                i++
            }
            if (codeLines.isNotEmpty()) {
                result.add(DocBlock.CodeBlock(codeLines.joinToString("\n").trimEnd()))
            }
            i++
            continue
        }

        // Horizontal rule
        if (trimmed == "---" || trimmed == "***") {
            result.add(DocBlock.Divider)
            i++
            continue
        }

        // Markdown table rows -> render cleanly as bullets
        if (trimmed.startsWith("|") && trimmed.endsWith("|")) {
            if (!TABLE_SEP_REGEX.matches(trimmed)) {
                val cells = trimmed.trim('|').split('|').map { it.trim() }.filter { it.isNotEmpty() }
                if (cells.size >= 2 && cells.first() != "文档") {
                    result.add(DocBlock.Bullet(text = "${cells[0]}：${cells.drop(1).joinToString(" · ")}"))
                }
            }
            i++
            continue
        }

        // Headings
        when {
            trimmed.startsWith("### ") -> {
                result.add(DocBlock.Heading(3, trimmed.removePrefix("### ").trim()))
                i++
                continue
            }
            trimmed.startsWith("## ") -> {
                result.add(DocBlock.Heading(2, trimmed.removePrefix("## ").trim()))
                i++
                continue
            }
            trimmed.startsWith("# ") -> {
                result.add(DocBlock.Heading(1, trimmed.removePrefix("# ").trim()))
                i++
                continue
            }
        }

        // Blockquotes (group adjacent quote lines)
        if (trimmed.startsWith(">")) {
            val quoteLines = ArrayList<String>()
            while (i < lines.size && lines[i].trim().startsWith(">")) {
                quoteLines.add(lines[i].trim().removePrefix(">").trim())
                i++
            }
            result.add(DocBlock.Quote(quoteLines.joinToString("\n")))
            continue
        }

        // Unordered list items
        if (trimmed.startsWith("- ") || trimmed.startsWith("* ")) {
            val indentPrefix = if (raw.startsWith("  ")) "◦" else "•"
            result.add(DocBlock.Bullet(text = trimmed.drop(2).trim(), marker = indentPrefix))
            i++
            continue
        }

        // Ordered list items
        val numberedMatch = NUMBERED_ITEM_REGEX.matchEntire(trimmed)
        if (numberedMatch != null) {
            result.add(DocBlock.Bullet(text = numberedMatch.groupValues[2].trim(), marker = numberedMatch.groupValues[1]))
            i++
            continue
        }

        // Plain paragraph
        result.add(DocBlock.Paragraph(trimmed))
        i++
    }
    return result
}

private val MD_LINK_REGEX = Regex("""\[([^\]]+)]\([^)]+\)""")
private val ANGLE_URL_REGEX = Regex("""<(https?://[^>]+)>""")

private fun renderInlineMarkdown(
    raw: String,
    strongColor: androidx.compose.ui.graphics.Color,
    accentColor: androidx.compose.ui.graphics.Color
): AnnotatedString {
    // Convert [text](url) -> text and <url> -> url
    val cleaned = raw
        .replace(MD_LINK_REGEX, "$1")
        .replace(ANGLE_URL_REGEX, "$1")

    return buildAnnotatedString {
        var idx = 0
        while (idx < cleaned.length) {
            when {
                cleaned.startsWith("**", idx) -> {
                    val end = cleaned.indexOf("**", idx + 2)
                    if (end > idx + 2) {
                        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = strongColor)) {
                            append(cleaned.substring(idx + 2, end))
                        }
                        idx = end + 2
                    } else {
                        append("**")
                        idx += 2
                    }
                }
                cleaned[idx] == '`' -> {
                    val end = cleaned.indexOf('`', idx + 1)
                    if (end > idx + 1) {
                        withStyle(
                            SpanStyle(
                                fontFamily = FontFamily.Monospace,
                                color = accentColor,
                                fontWeight = FontWeight.Medium
                            )
                        ) {
                            append(cleaned.substring(idx + 1, end))
                        }
                        idx = end + 1
                    } else {
                        append('`')
                        idx++
                    }
                }
                else -> {
                    append(cleaned[idx])
                    idx++
                }
            }
        }
    }
}
