package com.fsauth.app.domain.util

import java.security.SecureRandom

enum class PasswordGenMode {
    RANDOM,
    PASSPHRASE
}

data class PasswordGenConfig(
    val mode: PasswordGenMode = PasswordGenMode.RANDOM,
    val length: Int = 18,
    val includeUpper: Boolean = true,
    val includeDigits: Boolean = true,
    val includeSymbols: Boolean = true,
    val excludeAmbiguous: Boolean = true,
    val wordCount: Int = 4,
    val separator: String = "-"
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
        return when (config.mode) {
            PasswordGenMode.PASSPHRASE -> {
                val words = List(config.wordCount.coerceIn(3, 6)) {
                    wordList[secureRandom.nextInt(wordList.size)]
                }
                val suffixNum = secureRandom.nextInt(90) + 10
                words.joinToString(config.separator) + config.separator + suffixNum + "!"
            }

            PasswordGenMode.RANDOM -> {
                var lower = "abcdefghijkmnopqrstuvwxyz"
                var upper = "ABCDEFGHJKLMNPQRSTUVWXYZ"
                var digits = "23456789"
                if (!config.excludeAmbiguous) {
                    lower += "l"
                    upper += "IO"
                    digits += "01"
                }
                val symbols = "!@#$%^&*_-+="

                val pool = buildString {
                    append(lower)
                    if (config.includeUpper) append(upper)
                    if (config.includeDigits) append(digits)
                    if (config.includeSymbols) append(symbols)
                }

                buildString(config.length) {
                    repeat(config.length.coerceIn(8, 32)) {
                        append(pool[secureRandom.nextInt(pool.length)])
                    }
                }
            }
        }
    }
}
