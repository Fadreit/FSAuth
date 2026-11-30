package com.fsauth.app.domain.util

import java.security.SecureRandom
import kotlin.math.log2
import kotlin.math.roundToInt

enum class PasswordGenMode {
    RANDOM,
    PASSPHRASE
}

enum class FixedSegmentPosition(val label: String) {
    RANDOM("随机位置"),
    PREFIX("开头"),
    MIDDLE("居中"),
    SUFFIX("结尾")
}

enum class PasswordStrengthLevel(val label: String, val score: Float) {
    EMPTY("未输入", 0f),
    WEAK("较弱", 0.25f),
    FAIR("一般", 0.50f),
    STRONG("强", 0.78f),
    VERY_STRONG("极强", 1.0f)
}

data class PasswordStrengthResult(
    val level: PasswordStrengthLevel,
    val score: Float,
    val entropyBits: Int,
    val label: String,
    val hint: String
)

data class PasswordGenConfig(
    val mode: PasswordGenMode = PasswordGenMode.RANDOM,
    val length: Int = 18,
    val includeUpper: Boolean = true,
    val includeDigits: Boolean = true,
    val includeSymbols: Boolean = true,
    val excludeAmbiguous: Boolean = true,
    val wordCount: Int = 4,
    val separator: String = "-",
    val fixedSegment: String = "",
    val fixedPosition: FixedSegmentPosition = FixedSegmentPosition.RANDOM
)

object PasswordGenerator {
    private val secureRandom = SecureRandom()

    private val wordList = listOf(
        "amber", "anchor", "breeze", "canyon", "cobalt", "cipher", "cosmos",
        "crystal", "falcon", "forest", "glacier", "harbor", "horizon", "lantern",
        "marble", "meadow", "nebula", "obsidian", "orbit", "phoenix", "quartz",
        "ripple", "saffron", "shield", "silver", "summit", "thunder", "velvet",
        "vortex", "whisper", "zenith"
    )

    fun generate(config: PasswordGenConfig): String {
        val fixed = config.fixedSegment
        return when (config.mode) {
            PasswordGenMode.PASSPHRASE -> generatePassphrase(config, fixed)
            PasswordGenMode.RANDOM -> generateRandom(config, fixed)
        }
    }

    private fun generatePassphrase(config: PasswordGenConfig, fixed: String): String {
        val words = MutableList(config.wordCount.coerceIn(3, 6)) {
            wordList[secureRandom.nextInt(wordList.size)]
        }
        val suffixNum = secureRandom.nextInt(90) + 10
        if (fixed.isEmpty()) {
            return words.joinToString(config.separator) + config.separator + suffixNum + "!"
        }
        val insertIndex = when (config.fixedPosition) {
            FixedSegmentPosition.PREFIX -> 0
            FixedSegmentPosition.MIDDLE -> words.size / 2
            FixedSegmentPosition.SUFFIX -> words.size
            FixedSegmentPosition.RANDOM -> if (words.size >= 2) {
                1 + secureRandom.nextInt(words.size - 1)
            } else {
                secureRandom.nextInt(words.size + 1)
            }
        }
        words.add(insertIndex, fixed)
        return words.joinToString(config.separator) + config.separator + suffixNum + "!"
    }

    private fun generateRandom(config: PasswordGenConfig, fixed: String): String {
        var lower = "abcdefghijkmnopqrstuvwxyz"
        var upper = "ABCDEFGHJKLMNPQRSTUVWXYZ"
        var digits = "23456789"
        if (!config.excludeAmbiguous) {
            lower += "l"
            upper += "IO"
            digits += "01"
        }
        val symbols = "!@#$%^&*_-+="

        val activeSets = mutableListOf(lower)
        if (config.includeUpper) activeSets.add(upper)
        if (config.includeDigits) activeSets.add(digits)
        if (config.includeSymbols) activeSets.add(symbols)

        val pool = activeSets.joinToString("")
        val targetTotalLen = config.length.coerceIn(8, 32)
        val randomCount = if (fixed.isEmpty()) {
            targetTotalLen
        } else {
            (targetTotalLen - fixed.length).coerceAtLeast(2)
        }

        val chars = CharArray(randomCount)
        var filled = 0
        // Guarantee at least one character from each selected character class when space permits
        if (randomCount >= activeSets.size) {
            for (set in activeSets) {
                chars[filled++] = set[secureRandom.nextInt(set.length)]
            }
        }
        while (filled < randomCount) {
            chars[filled++] = pool[secureRandom.nextInt(pool.length)]
        }
        // Fisher-Yates shuffle
        for (i in chars.lastIndex downTo 1) {
            val j = secureRandom.nextInt(i + 1)
            val tmp = chars[i]
            chars[i] = chars[j]
            chars[j] = tmp
        }

        val randomPart = String(chars)
        if (fixed.isEmpty()) return randomPart

        val insertAt = when (config.fixedPosition) {
            FixedSegmentPosition.PREFIX -> 0
            FixedSegmentPosition.MIDDLE -> randomPart.length / 2
            FixedSegmentPosition.SUFFIX -> randomPart.length
            FixedSegmentPosition.RANDOM -> if (randomPart.length >= 2) {
                // Prefer interior placement so e.g. "fs" naturally embeds like "123fs456"
                1 + secureRandom.nextInt(randomPart.length - 1)
            } else {
                secureRandom.nextInt(randomPart.length + 1)
            }
        }
        return randomPart.substring(0, insertAt) + fixed + randomPart.substring(insertAt)
    }

    /**
     * Real-time local password strength evaluator used whenever a user generates or manually
     * edits a password in [com.fsauth.app.ui.vault.PasswordGeneratorSheet].
     */
    fun evaluateStrength(password: String): PasswordStrengthResult {
        if (password.isEmpty()) {
            return PasswordStrengthResult(
                level = PasswordStrengthLevel.EMPTY,
                score = 0f,
                entropyBits = 0,
                label = PasswordStrengthLevel.EMPTY.label,
                hint = "输入或生成密码以检测强度"
            )
        }

        var hasLower = false
        var hasUpper = false
        var hasDigit = false
        var hasSymbol = false
        var hasUnicode = false
        for (ch in password) {
            when {
                ch in 'a'..'z' -> hasLower = true
                ch in 'A'..'Z' -> hasUpper = true
                ch in '0'..'9' -> hasDigit = true
                ch.code > 127 -> hasUnicode = true
                else -> hasSymbol = true
            }
        }

        var poolSize = 0
        val kinds = mutableListOf<String>()
        if (hasLower) {
            poolSize += 26
            kinds.add("小写")
        }
        if (hasUpper) {
            poolSize += 26
            kinds.add("大写")
        }
        if (hasDigit) {
            poolSize += 10
            kinds.add("数字")
        }
        if (hasSymbol) {
            poolSize += 32
            kinds.add("符号")
        }
        if (hasUnicode) {
            poolSize += 64
            kinds.add("扩展字符")
        }
        if (poolSize <= 0) poolSize = 26

        val rawEntropy = password.length * log2(poolSize.toDouble())
        // Penalize heavy character repetition or simple monotonic runs (e.g. "123456", "aaaaaa")
        val uniqueRatio = password.toSet().size.toDouble() / password.length.toDouble()
        val repeatPenalty = if (uniqueRatio < 0.5) 0.65 else if (uniqueRatio < 0.7) 0.85 else 1.0
        val sequentialPenalty = if (hasLongSequentialRun(password)) 0.78 else 1.0
        val effectiveBits = (rawEntropy * repeatPenalty * sequentialPenalty).roundToInt().coerceAtLeast(1)

        val level = when {
            password.length < 8 || effectiveBits < 36 -> PasswordStrengthLevel.WEAK
            password.length < 10 || effectiveBits < 56 -> PasswordStrengthLevel.FAIR
            effectiveBits < 82 -> PasswordStrengthLevel.STRONG
            else -> PasswordStrengthLevel.VERY_STRONG
        }

        val suggestion = when (level) {
            PasswordStrengthLevel.WEAK -> "建议至少 12 位并混合字母、数字与符号"
            PasswordStrengthLevel.FAIR -> "可适当增加长度或加入符号以进一步加固"
            else -> "${password.length} 位 · 含 ${kinds.joinToString("/")}"
        }

        return PasswordStrengthResult(
            level = level,
            score = level.score,
            entropyBits = effectiveBits,
            label = level.label,
            hint = suggestion
        )
    }

    private fun hasLongSequentialRun(password: String): Boolean {
        if (password.length < 4) return false
        var asc = 1
        var desc = 1
        for (i in 1 until password.length) {
            val diff = password[i].code - password[i - 1].code
            if (diff == 1) {
                asc++
                desc = 1
            } else if (diff == -1) {
                desc++
                asc = 1
            } else {
                asc = 1
                desc = 1
            }
            if (asc >= 4 || desc >= 4) return true
        }
        return false
    }
}
