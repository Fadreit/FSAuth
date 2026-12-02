package com.fsauth.app.domain.model

enum class VaultItemType {
    LOGIN,
    TOTP,
    NOTE
}

enum class AppThemeMode(val label: String) {
    LIGHT("极简白"),
    WARM("暖纸白"),
    DARK("深空灰"),
    OLED("纯黑")
}

enum class AutoLockOption(val label: String, val description: String, val timeoutMillis: Long) {
    IMMEDIATE("立即", "离开应用后立即锁定", 0L),
    SECONDS_30("30 秒", "后台停留 30 秒后锁定", 30_000L),
    MINUTE_1("1 分钟", "默认选项", 60_000L),
    MINUTES_5("5 分钟", "后台停留 5 分钟后锁定", 300_000L),
    ON_SCREEN_LOCK("锁屏时", "仅在设备锁屏后锁定", -1L)
}

enum class ClipboardClearOption(val seconds: Int, val label: String, val description: String) {
    SECONDS_15(15, "15 秒", "复制后 15 秒自动清空"),
    SECONDS_30(30, "30 秒", "默认选项"),
    SECONDS_60(60, "60 秒", "复制后 60 秒自动清空"),
    OFF(0, "关闭", "不自动清空剪贴板")
}

data class PasswordHistoryEntry(
    val password: String,
    val archivedAt: String,
    val archivedAtMillis: Long = System.currentTimeMillis()
)

data class VaultItem(
    val id: String,
    val type: VaultItemType,
    val brandKey: String,
    val title: String,
    val pinyinIndex: String,
    val username: String,
    val password: String = "",
    val url: String = "",
    val packageName: String = "",
    val totpSecret: String = "",
    val starred: Boolean = false,
    val tags: List<String> = emptyList(),
    val updatedAt: String = "刚刚",
    val history: List<PasswordHistoryEntry> = emptyList(),
    val noteContent: String = "",
    val deletedDaysLeft: Int = 30,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val lastUsedAtMillis: Long = 0L,
    val deletedAtMillis: Long? = null
) {
    val hasTotp: Boolean
        get() = totpSecret.isNotBlank()

    val isInTrash: Boolean
        get() = deletedAtMillis != null
}

data class PasskeyCredential(
    val credentialId: String,
    val rpId: String,
    val rpName: String,
    val userIdBase64Url: String,
    val userName: String,
    val signCount: Long,
    val createdAt: String,
    val createdAtMillis: Long,
    val brandKey: String = ""
)

data class SecuritySettings(
    val themeMode: AppThemeMode = AppThemeMode.LIGHT,
    val requireLaunchAuth: Boolean = true,
    val biometricEnabled: Boolean = false,
    val periodicMasterCheck: Boolean = false,
    val autoLockOption: AutoLockOption = AutoLockOption.MINUTE_1,
    val flagSecureEnabled: Boolean = true,
    val clipboardClearOption: ClipboardClearOption = ClipboardClearOption.SECONDS_30
)
