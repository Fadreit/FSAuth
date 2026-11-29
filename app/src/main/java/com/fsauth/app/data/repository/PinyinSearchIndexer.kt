package com.fsauth.app.data.repository

import net.sourceforge.pinyin4j.PinyinHelper
import net.sourceforge.pinyin4j.format.HanyuPinyinCaseType
import net.sourceforge.pinyin4j.format.HanyuPinyinOutputFormat
import net.sourceforge.pinyin4j.format.HanyuPinyinToneType
import net.sourceforge.pinyin4j.format.HanyuPinyinVCharType

/**
 * 100% offline Chinese Pinyin (full pinyin + initials) indexer backed by Pinyin4j.
 * Example: "支付宝" -> "zhifubao zfb", "微信" -> "weixin wx".
 */
object PinyinSearchIndexer {

    private val format = HanyuPinyinOutputFormat().apply {
        caseType = HanyuPinyinCaseType.LOWERCASE
        toneType = HanyuPinyinToneType.WITHOUT_TONE
        vCharType = HanyuPinyinVCharType.WITH_V
    }

    fun buildPinyinTokens(text: String): String {
        if (text.isBlank()) return ""
        val fullBuilder = StringBuilder(text.length * 3)
        val initialBuilder = StringBuilder(text.length)
        var hasChinese = false

        for (ch in text) {
            if (isCjk(ch)) {
                val pinyins = runCatching {
                    PinyinHelper.toHanyuPinyinStringArray(ch, format)
                }.getOrNull()
                val primary = pinyins?.firstOrNull()?.takeIf { it.isNotEmpty() }
                if (primary != null) {
                    hasChinese = true
                    fullBuilder.append(primary)
                    initialBuilder.append(primary[0])
                } else {
                    fullBuilder.append(ch.lowercaseChar())
                }
            } else if (ch.isLetterOrDigit()) {
                val lower = ch.lowercaseChar()
                fullBuilder.append(lower)
                initialBuilder.append(lower)
            } else if (ch.isWhitespace()) {
                if (fullBuilder.isNotEmpty() && fullBuilder.last() != ' ') {
                    fullBuilder.append(' ')
                }
                if (initialBuilder.isNotEmpty() && initialBuilder.last() != ' ') {
                    initialBuilder.append(' ')
                }
            }
        }

        val full = fullBuilder.toString().trim()
        val initials = initialBuilder.toString().trim()
        return buildString {
            append(text.trim().lowercase())
            if (hasChinese && full.isNotEmpty()) {
                append(' ').append(full)
                if (initials.isNotEmpty() && initials != full) {
                    append(' ').append(initials)
                }
            }
        }.trim()
    }

    private fun isCjk(ch: Char): Boolean {
        val code = ch.code
        return code in 0x4E00..0x9FFF || code in 0x3400..0x4DBF
    }
}
