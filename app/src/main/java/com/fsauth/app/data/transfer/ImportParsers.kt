package com.fsauth.app.data.transfer

import com.fsauth.app.data.repository.DomainMatcher
import com.fsauth.app.data.repository.PinyinSearchIndexer
import com.fsauth.app.data.repository.SqlCipherVaultRepository
import com.fsauth.app.domain.model.VaultItem
import com.fsauth.app.domain.model.VaultItemType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.zip.ZipInputStream

/**
 * Migration parsers for mainstream password managers and browsers:
 * - Chrome / Edge CSV
 * - Bitwarden JSON & CSV
 * - 1Password CSV & `.1pux` ZIP archives
 */
object EcosystemImportParsers {

    private val json = Json { ignoreUnknownKeys = true }

    fun parseChromeCsv(csvText: String): List<VaultItem> {
        val records = CsvCodec.parseRecords(csvText)
        val now = System.currentTimeMillis()
        return records.mapNotNull { row ->
            val url = row["url"].orEmpty().trim()
            val username = row["username"].orEmpty().trim()
            val password = row["password"].orEmpty()
            val note = row["note"].orEmpty().trim()
            val title = row["name"].orEmpty().trim()
                .ifEmpty { DomainMatcher.extractRegistrableDomain(url) }
                .ifEmpty { username }
            if (title.isEmpty() && password.isEmpty() && url.isEmpty()) return@mapNotNull null

            VaultItem(
                id = UUID.randomUUID().toString(),
                type = VaultItemType.LOGIN,
                brandKey = DomainMatcher.inferBrandKey(title, url, type = VaultItemType.LOGIN),
                title = title,
                pinyinIndex = PinyinSearchIndexer.buildPinyinTokens(title),
                username = username,
                password = password,
                url = url,
                noteContent = note,
                tags = listOf("浏览器导入"),
                createdAtMillis = now,
                updatedAtMillis = now
            )
        }
    }

    fun parseBitwarden(rawText: String): List<VaultItem> {
        val trimmed = rawText.removePrefix("\uFEFF").trim()
        if (trimmed.isEmpty()) return emptyList()
        return if (trimmed.startsWith("{")) {
            parseBitwardenJson(trimmed)
        } else {
            parseBitwardenCsv(trimmed)
        }
    }

    private fun parseBitwardenJson(jsonText: String): List<VaultItem> {
        val root = json.parseToJsonElement(jsonText).jsonObject
        val folders = HashMap<String, String>()
        root["folders"]?.jsonArray?.forEach { elem ->
            val obj = elem.jsonObject
            val id = obj["id"]?.stringValue()
            val name = obj["name"]?.stringValue()
            if (!id.isNullOrBlank() && !name.isNullOrBlank()) {
                folders[id] = name
            }
        }

        val itemsArray = root["items"]?.jsonArray ?: return emptyList()
        val now = System.currentTimeMillis()
        return itemsArray.mapNotNull { elem ->
            val obj = elem.jsonObject
            val typeCode = obj["type"]?.jsonPrimitive?.intOrNull ?: 1
            val title = obj["name"]?.stringValue().orEmpty().trim()
            val notes = obj["notes"]?.stringValue().orEmpty().trim()
            val starred = obj["favorite"]?.jsonPrimitive?.booleanOrNull ?: false
            val folderTag = obj["folderId"]?.stringValue()?.let { folders[it] }
            val tags = listOfNotNull(folderTag)

            when (typeCode) {
                1 -> { // Login
                    val login = obj["login"]?.jsonObject
                    val username = login?.get("username")?.stringValue().orEmpty().trim()
                    val password = login?.get("password")?.stringValue().orEmpty()
                    val totp = login?.get("totp")?.stringValue().orEmpty().trim()
                    val uris = login?.get("uris")?.jsonArray.orEmpty()
                    var url = ""
                    var packageName = ""
                    for (uriElem in uris) {
                        val u = uriElem.jsonObject["uri"]?.stringValue().orEmpty().trim()
                        if (u.startsWith("androidapp://", ignoreCase = true) && packageName.isEmpty()) {
                            packageName = u.removePrefix("androidapp://").trim()
                        } else if (u.isNotEmpty() && url.isEmpty()) {
                            url = u
                        }
                    }
                    val resolvedTitle = title.ifEmpty { DomainMatcher.extractRegistrableDomain(url).ifEmpty { "Bitwarden 账号" } }
                    VaultItem(
                        id = UUID.randomUUID().toString(),
                        type = VaultItemType.LOGIN,
                        brandKey = DomainMatcher.inferBrandKey(resolvedTitle, url, packageName, VaultItemType.LOGIN),
                        title = resolvedTitle,
                        pinyinIndex = PinyinSearchIndexer.buildPinyinTokens(resolvedTitle),
                        username = username,
                        password = password,
                        url = url,
                        packageName = packageName,
                        totpSecret = totp,
                        starred = starred,
                        tags = tags,
                        noteContent = notes,
                        createdAtMillis = now,
                        updatedAtMillis = now
                    )
                }
                2 -> { // Secure Note
                    val resolvedTitle = title.ifEmpty { "Bitwarden 安全笔记" }
                    VaultItem(
                        id = UUID.randomUUID().toString(),
                        type = VaultItemType.NOTE,
                        brandKey = "note",
                        title = resolvedTitle,
                        pinyinIndex = PinyinSearchIndexer.buildPinyinTokens(resolvedTitle),
                        username = "安全笔记",
                        starred = starred,
                        tags = tags,
                        noteContent = notes,
                        createdAtMillis = now,
                        updatedAtMillis = now
                    )
                }
                else -> null
            }
        }
    }

    private fun parseBitwardenCsv(csvText: String): List<VaultItem> {
        val records = CsvCodec.parseRecords(csvText)
        val now = System.currentTimeMillis()
        return records.mapNotNull { row ->
            val rawType = row["type"].orEmpty().trim().lowercase()
            val title = row["name"].orEmpty().trim()
            val notes = row["notes"].orEmpty().trim()
            val starred = row["favorite"].orEmpty().trim() in setOf("1", "true", "yes")
            val folder = row["folder"].orEmpty().trim()
            val tags = if (folder.isNotEmpty()) listOf(folder) else emptyList()

            when (rawType) {
                "note" -> VaultItem(
                    id = UUID.randomUUID().toString(),
                    type = VaultItemType.NOTE,
                    brandKey = "note",
                    title = title.ifEmpty { "安全笔记" },
                    pinyinIndex = PinyinSearchIndexer.buildPinyinTokens(title.ifEmpty { "安全笔记" }),
                    username = "安全笔记",
                    starred = starred,
                    tags = tags,
                    noteContent = notes,
                    createdAtMillis = now,
                    updatedAtMillis = now
                )
                "", "login" -> {
                    val uriField = row["login_uri"].orEmpty().trim()
                    val firstUri = uriField.split(',', '\n').firstOrNull()?.trim().orEmpty()
                    val packageName = if (firstUri.startsWith("androidapp://", ignoreCase = true)) {
                        firstUri.removePrefix("androidapp://").trim()
                    } else ""
                    val url = if (packageName.isEmpty()) firstUri else ""
                    val username = row["login_username"].orEmpty().trim()
                    val password = row["login_password"].orEmpty()
                    val totp = row["login_totp"].orEmpty().trim()
                    val resolvedTitle = title.ifEmpty { DomainMatcher.extractRegistrableDomain(url).ifEmpty { username } }
                    if (resolvedTitle.isEmpty() && password.isEmpty()) return@mapNotNull null

                    VaultItem(
                        id = UUID.randomUUID().toString(),
                        type = VaultItemType.LOGIN,
                        brandKey = DomainMatcher.inferBrandKey(resolvedTitle, url, packageName, VaultItemType.LOGIN),
                        title = resolvedTitle,
                        pinyinIndex = PinyinSearchIndexer.buildPinyinTokens(resolvedTitle),
                        username = username,
                        password = password,
                        url = url,
                        packageName = packageName,
                        totpSecret = totp,
                        starred = starred,
                        tags = tags,
                        noteContent = notes,
                        createdAtMillis = now,
                        updatedAtMillis = now
                    )
                }
                else -> null
            }
        }
    }

    /**
     * Parses either 1Password `.1pux` ZIP archives (detecting PK\x03\x04 magic bytes)
     * or 1Password `.csv` exports.
     */
    fun parseOnePassword(rawBytes: ByteArray): List<VaultItem> {
        if (rawBytes.size >= 4 &&
            rawBytes[0] == 0x50.toByte() &&
            rawBytes[1] == 0x4B.toByte() &&
            rawBytes[2] == 0x03.toByte() &&
            rawBytes[3] == 0x04.toByte()
        ) {
            return parseOnePassword1Pux(rawBytes)
        }
        return parseOnePasswordCsv(String(rawBytes, StandardCharsets.UTF_8))
    }

    private fun parseOnePasswordCsv(csvText: String): List<VaultItem> {
        val records = CsvCodec.parseRecords(csvText)
        val now = System.currentTimeMillis()
        return records.mapNotNull { row ->
            val rawType = (row["type"] ?: "").trim().lowercase()
            val title = (row["title"] ?: row["name"] ?: "").trim()
            val url = (row["url"] ?: row["website"] ?: row["urls"] ?: "").trim()
            val username = (row["username"] ?: "").trim()
            val password = row["password"] ?: ""
            val totp = (row["otpauth"] ?: row["one-time password"] ?: row["totp"] ?: "").trim()
            val notes = (row["notes"] ?: row["notesplain"] ?: "").trim()
            val tags = (row["tags"] ?: "")
                .split(',', ';')
                .map { it.trim() }
                .filter { it.isNotEmpty() }

            if (rawType.contains("note")) {
                val resolvedTitle = title.ifEmpty { "1Password 笔记" }
                VaultItem(
                    id = UUID.randomUUID().toString(),
                    type = VaultItemType.NOTE,
                    brandKey = "note",
                    title = resolvedTitle,
                    pinyinIndex = PinyinSearchIndexer.buildPinyinTokens(resolvedTitle),
                    username = "安全笔记",
                    tags = tags,
                    noteContent = notes,
                    createdAtMillis = now,
                    updatedAtMillis = now
                )
            } else {
                val resolvedTitle = title.ifEmpty { DomainMatcher.extractRegistrableDomain(url).ifEmpty { username } }
                if (resolvedTitle.isEmpty() && password.isEmpty()) return@mapNotNull null
                VaultItem(
                    id = UUID.randomUUID().toString(),
                    type = VaultItemType.LOGIN,
                    brandKey = DomainMatcher.inferBrandKey(resolvedTitle, url, type = VaultItemType.LOGIN),
                    title = resolvedTitle,
                    pinyinIndex = PinyinSearchIndexer.buildPinyinTokens(resolvedTitle),
                    username = username,
                    password = password,
                    url = url,
                    totpSecret = totp,
                    tags = tags,
                    noteContent = notes,
                    createdAtMillis = now,
                    updatedAtMillis = now
                )
            }
        }
    }

    private fun parseOnePassword1Pux(zipBytes: ByteArray): List<VaultItem> {
        var exportDataJson: String? = null
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                if (entry.name.equals("export.data", ignoreCase = true) ||
                    entry.name.endsWith("/export.data", ignoreCase = true)
                ) {
                    exportDataJson = zis.readBytes().toString(StandardCharsets.UTF_8)
                    break
                }
            }
        }
        val jsonText = exportDataJson
            ?: throw IllegalArgumentException("无效的 .1pux 文件：未找到 export.data")

        val root = json.parseToJsonElement(jsonText).jsonObject
        val accounts = root["accounts"]?.jsonArray ?: return emptyList()
        val now = System.currentTimeMillis()
        val result = ArrayList<VaultItem>()

        for (accountElem in accounts) {
            val vaults = accountElem.jsonObject["vaults"]?.jsonArray.orEmpty()
            for (vaultElem in vaults) {
                val items = vaultElem.jsonObject["items"]?.jsonArray.orEmpty()
                for (itemElem in items) {
                    val itemObj = itemElem.jsonObject
                    val categoryUuid = itemObj["categoryUuid"]?.stringValue().orEmpty()
                    val overview = itemObj["overview"]?.jsonObject ?: continue
                    val details = itemObj["details"]?.jsonObject ?: JsonObject(emptyMap())

                    val title = overview["title"]?.stringValue().orEmpty().trim()
                    val url = overview["url"]?.stringValue().orEmpty().trim()
                    val starred = (itemObj["favIndex"]?.jsonPrimitive?.intOrNull ?: 0) > 0
                    val tags = overview["tags"]?.jsonArray.orEmpty()
                        .mapNotNull { it.stringValue()?.trim()?.takeIf { t -> t.isNotEmpty() } }
                    val notes = details["notesPlain"]?.stringValue().orEmpty().trim()

                    // Category 003 = Secure Note, 001 = Login
                    if (categoryUuid == "003") {
                        val resolvedTitle = title.ifEmpty { "1Password 安全笔记" }
                        result.add(
                            VaultItem(
                                id = UUID.randomUUID().toString(),
                                type = VaultItemType.NOTE,
                                brandKey = "note",
                                title = resolvedTitle,
                                pinyinIndex = PinyinSearchIndexer.buildPinyinTokens(resolvedTitle),
                                username = "安全笔记",
                                starred = starred,
                                tags = tags,
                                noteContent = notes,
                                createdAtMillis = now,
                                updatedAtMillis = now
                            )
                        )
                    } else if (categoryUuid == "001" || categoryUuid.isEmpty()) {
                        var username = ""
                        var password = ""
                        val loginFields = details["loginFields"]?.jsonArray.orEmpty()
                        for (fieldElem in loginFields) {
                            val field = fieldElem.jsonObject
                            val designation = field["designation"]?.stringValue().orEmpty().lowercase()
                            val value = field["value"]?.stringValue().orEmpty()
                            when (designation) {
                                "username" -> if (username.isEmpty()) username = value.trim()
                                "password" -> if (password.isEmpty()) password = value
                            }
                        }

                        val totp = extract1PuxTotp(details["sections"]?.jsonArray)
                        val resolvedTitle = title.ifEmpty { DomainMatcher.extractRegistrableDomain(url).ifEmpty { username } }
                        if (resolvedTitle.isNotEmpty() || password.isNotEmpty()) {
                            result.add(
                                VaultItem(
                                    id = UUID.randomUUID().toString(),
                                    type = VaultItemType.LOGIN,
                                    brandKey = DomainMatcher.inferBrandKey(resolvedTitle, url, type = VaultItemType.LOGIN),
                                    title = resolvedTitle,
                                    pinyinIndex = PinyinSearchIndexer.buildPinyinTokens(resolvedTitle),
                                    username = username,
                                    password = password,
                                    url = url,
                                    totpSecret = totp,
                                    starred = starred,
                                    tags = tags,
                                    noteContent = notes,
                                    createdAtMillis = now,
                                    updatedAtMillis = now
                                )
                            )
                        }
                    }
                }
            }
        }
        return result
    }

    private fun extract1PuxTotp(sections: JsonArray?): String {
        if (sections == null) return ""
        for (sectionElem in sections) {
            val fields = sectionElem.jsonObject["fields"]?.jsonArray.orEmpty()
            for (fieldElem in fields) {
                val fieldObj = fieldElem.jsonObject
                val valueObj = fieldObj["value"]?.jsonObject ?: continue
                val totp = valueObj["totp"]?.stringValue()
                if (!totp.isNullOrBlank()) return totp.trim()
            }
        }
        return ""
    }

    fun buildImportPreview(
        format: ImportSourceFormat,
        parsedItems: List<VaultItem>,
        existingActiveItems: List<VaultItem>
    ): ImportPreview {
        val existingKeys = existingActiveItems.mapTo(HashSet()) { SqlCipherVaultRepository.duplicateKeyOf(it) }
        val dupTitles = ArrayList<String>()
        for (item in parsedItems) {
            if (SqlCipherVaultRepository.duplicateKeyOf(item) in existingKeys) {
                dupTitles.add(item.title)
            }
        }
        return ImportPreview(
            sourceFormat = format,
            loginCount = parsedItems.count { it.type == VaultItemType.LOGIN },
            totpCount = parsedItems.count { it.type == VaultItemType.TOTP },
            noteCount = parsedItems.count { it.type == VaultItemType.NOTE },
            duplicateTitles = dupTitles,
            parsedItems = parsedItems
        )
    }

    private fun JsonElement.stringValue(): String? = runCatching { jsonPrimitive.contentOrNull }.getOrNull()
}
