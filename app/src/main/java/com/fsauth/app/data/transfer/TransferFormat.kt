package com.fsauth.app.data.transfer

import com.fsauth.app.data.repository.PasskeyBackupRecord
import com.fsauth.app.domain.model.VaultItem

enum class ImportSourceFormat(val label: String) {
    FSAUTH("FSAuth (.fsauth)"),
    BITWARDEN("Bitwarden"),
    CHROME("Chrome / Edge"),
    ONE_PASSWORD("1Password"),
    GOOGLE_AUTHENTICATOR("Google 验证器")
}

enum class DuplicateStrategy(val label: String) {
    SKIP("跳过重复"),
    OVERWRITE("覆盖旧项"),
    KEEP_BOTH("保留副本")
}

enum class PlaintextExportFormat(val label: String, val extension: String, val mimeType: String) {
    CSV("CSV 表格", "csv", "text/csv"),
    JSON("JSON 结构化", "json", "application/json")
}

data class ImportPreview(
    val sourceFormat: ImportSourceFormat,
    val loginCount: Int,
    val totpCount: Int,
    val noteCount: Int,
    val duplicateTitles: List<String>,
    val parsedItems: List<VaultItem>,
    val parsedPasskeys: List<PasskeyBackupRecord> = emptyList()
) {
    val passkeyCount: Int
        get() = parsedPasskeys.size

    val totalCount: Int
        get() = parsedItems.size + parsedPasskeys.size
}
