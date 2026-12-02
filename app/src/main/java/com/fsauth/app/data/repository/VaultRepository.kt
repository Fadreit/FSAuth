package com.fsauth.app.data.repository

import androidx.room.withTransaction
import com.fsauth.app.crypto.VaultSessionManager
import com.fsauth.app.data.local.PasswordHistoryEntity
import com.fsauth.app.data.local.VaultItemEntity
import com.fsauth.app.data.local.VaultItemWithRelations
import com.fsauth.app.data.transfer.DuplicateStrategy
import com.fsauth.app.domain.model.PasswordHistoryEntry
import com.fsauth.app.domain.model.VaultItem
import com.fsauth.app.domain.model.VaultItemType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil

data class VaultItemDraft(
    val id: String? = null,
    val type: VaultItemType,
    val title: String,
    val username: String,
    val password: String = "",
    val url: String = "",
    val packageName: String = "",
    val totpSecret: String = "",
    val noteContent: String = "",
    val tags: List<String> = emptyList(),
    val starred: Boolean = false,
    val brandKey: String? = null
)

interface VaultRepository {
    suspend fun refreshSearchIndex()
    fun clearInMemoryIndex()
    suspend fun getActiveItems(): List<VaultItem>
    suspend fun getTrashItems(): List<VaultItem>
    suspend fun getAllItemsForBackup(): List<VaultItem>
    suspend fun getItemById(id: String): VaultItem?
    fun matchesSearch(item: VaultItem, rawQuery: String): Boolean
    suspend fun saveItem(draft: VaultItemDraft): VaultItem
    suspend fun toggleStar(itemId: String): Boolean
    suspend fun moveToTrash(itemId: String)
    suspend fun moveItemsToTrash(itemIds: List<String>)
    suspend fun restoreFromTrash(itemId: String)
    suspend fun restoreItemsFromTrash(itemIds: List<String>)
    suspend fun deletePermanently(itemId: String)
    suspend fun deleteItemsPermanently(itemIds: List<String>)
    suspend fun removeTotpFromItems(itemIds: List<String>)
    suspend fun purgeExpiredTrash(nowMillis: Long = System.currentTimeMillis()): Int
    suspend fun touchLastUsed(itemId: String)
    suspend fun findAutofillCandidates(packageName: String?, webDomain: String?): List<VaultItem>
    suspend fun findAutofillOtpCandidates(packageName: String?, webDomain: String?): List<VaultItem>
    suspend fun bindAutofillTarget(itemId: String, packageName: String?, webDomain: String?): VaultItem?
    suspend fun importItemsInTransaction(items: List<VaultItem>, strategy: DuplicateStrategy): Int
}

class SqlCipherVaultRepository(
    private val sessionManager: VaultSessionManager
) : VaultRepository {

    // In-memory pinyin haystack index: populated on unlock, wiped immediately on lock.
    private val searchIndex = ConcurrentHashMap<String, String>()

    init {
        sessionManager.addOnLockListener {
            clearInMemoryIndex()
        }
    }

    override fun clearInMemoryIndex() {
        searchIndex.clear()
    }

    override suspend fun refreshSearchIndex() = withContext(Dispatchers.IO) {
        val db = sessionManager.databaseOrNull() ?: run {
            searchIndex.clear()
            return@withContext
        }
        val active = db.vaultDao().getAllActiveWithRelations()
        val rebuilt = HashMap<String, String>(active.size)
        for (rel in active) {
            val domain = rel.toDomainModel()
            rebuilt[domain.id] = buildSearchHaystack(domain)
        }
        searchIndex.clear()
        searchIndex.putAll(rebuilt)
    }

    override suspend fun getActiveItems(): List<VaultItem> = withContext(Dispatchers.IO) {
        val db = sessionManager.requireDatabase()
        val list = db.vaultDao().getAllActiveWithRelations().map { it.toDomainModel() }
        for (item in list) {
            searchIndex[item.id] = buildSearchHaystack(item)
        }
        list
    }

    override suspend fun getTrashItems(): List<VaultItem> = withContext(Dispatchers.IO) {
        val db = sessionManager.requireDatabase()
        db.vaultDao().getAllTrashWithRelations().map { it.toDomainModel() }
    }

    override suspend fun getAllItemsForBackup(): List<VaultItem> = withContext(Dispatchers.IO) {
        val db = sessionManager.requireDatabase()
        db.vaultDao().getAllWithRelations().map { it.toDomainModel() }
    }

    override suspend fun getItemById(id: String): VaultItem? = withContext(Dispatchers.IO) {
        val db = sessionManager.requireDatabase()
        db.vaultDao().getByIdWithRelations(id)?.toDomainModel()
    }

    override fun matchesSearch(item: VaultItem, rawQuery: String): Boolean {
        val q = rawQuery.trim().lowercase()
        if (q.isEmpty()) return true
        val indexed = searchIndex[item.id] ?: buildSearchHaystack(item)
        return q.split(' ').filter { it.isNotEmpty() }.all { token -> indexed.contains(token) }
    }

    override suspend fun saveItem(draft: VaultItemDraft): VaultItem = withContext(Dispatchers.IO) {
        val db = sessionManager.requireDatabase()
        val dao = db.vaultDao()
        val now = System.currentTimeMillis()
        val resolvedId = draft.id?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
        val existing = dao.getEntityById(resolvedId)

        val resolvedTitle = draft.title.trim().ifEmpty {
            when (draft.type) {
                VaultItemType.LOGIN -> "新建账号"
                VaultItemType.TOTP -> "新建验证器"
                VaultItemType.NOTE -> "新建笔记"
            }
        }
        val cleanUrl = draft.url.trim()
        val cleanPackage = draft.packageName.trim().ifEmpty {
            // Allow user typing an Android package name into the combined "网址或应用包名" field
            if (looksLikeAndroidPackage(cleanUrl)) cleanUrl else ""
        }
        val normalizedUrl = if (cleanPackage.isNotEmpty() && cleanUrl == cleanPackage) "" else cleanUrl

        val resolvedBrandKey = draft.brandKey
            ?.trim()
            ?.takeIf { BrandCatalog.isKnownKey(it) }
            ?.let { BrandCatalog.findByKey(it)?.key }
            ?: DomainMatcher.inferBrandKey(resolvedTitle, normalizedUrl, cleanPackage, draft.type)

        val entity = VaultItemEntity(
            id = resolvedId,
            type = draft.type.name,
            brandKey = resolvedBrandKey,
            title = resolvedTitle,
            username = draft.username.trim().ifEmpty {
                if (draft.type == VaultItemType.NOTE) "安全笔记" else ""
            },
            password = if (draft.type == VaultItemType.LOGIN) draft.password else "",
            url = normalizedUrl,
            packageName = cleanPackage,
            totpUriOrSecret = draft.totpSecret.trim(),
            noteContent = draft.noteContent.trim(),
            isStarred = existing?.isStarred ?: draft.starred,
            deletedAt = existing?.deletedAt,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now,
            lastUsedAt = existing?.lastUsedAt ?: now
        )

        dao.saveItemWithTagsAndHistory(
            entity = entity,
            tagNames = draft.tags,
            explicitHistory = null,
            archiveOldPasswordIfChanged = true
        )

        val saved = dao.getByIdWithRelations(resolvedId)!!.toDomainModel()
        if (!saved.isInTrash) {
            searchIndex[saved.id] = buildSearchHaystack(saved)
        }
        saved
    }

    override suspend fun toggleStar(itemId: String): Boolean = withContext(Dispatchers.IO) {
        val db = sessionManager.requireDatabase()
        val dao = db.vaultDao()
        val existing = dao.getEntityById(itemId) ?: return@withContext false
        val next = !existing.isStarred
        dao.updateStarred(itemId, next, System.currentTimeMillis())
        next
    }

    override suspend fun moveToTrash(itemId: String) {
        withContext(Dispatchers.IO) {
            val db = sessionManager.requireDatabase()
            db.vaultDao().softDelete(itemId, System.currentTimeMillis())
            searchIndex.remove(itemId)
        }
    }

    override suspend fun moveItemsToTrash(itemIds: List<String>) {
        if (itemIds.isEmpty()) return
        withContext(Dispatchers.IO) {
            val db = sessionManager.requireDatabase()
            val now = System.currentTimeMillis()
            db.withTransaction {
                itemIds.chunked(200).forEach { chunk ->
                    db.vaultDao().softDeleteBatch(chunk, now)
                }
            }
            itemIds.forEach { searchIndex.remove(it) }
        }
    }

    override suspend fun restoreFromTrash(itemId: String) {
        withContext(Dispatchers.IO) {
            val db = sessionManager.requireDatabase()
            val dao = db.vaultDao()
            dao.restoreFromTrash(itemId, System.currentTimeMillis())
            dao.getByIdWithRelations(itemId)?.toDomainModel()?.let { restored ->
                searchIndex[restored.id] = buildSearchHaystack(restored)
            }
        }
    }

    override suspend fun restoreItemsFromTrash(itemIds: List<String>) {
        if (itemIds.isEmpty()) return
        withContext(Dispatchers.IO) {
            val db = sessionManager.requireDatabase()
            val now = System.currentTimeMillis()
            db.withTransaction {
                itemIds.chunked(200).forEach { chunk ->
                    db.vaultDao().restoreFromTrashBatch(chunk, now)
                }
            }
            refreshSearchIndex()
        }
    }

    override suspend fun deletePermanently(itemId: String) {
        withContext(Dispatchers.IO) {
            val db = sessionManager.requireDatabase()
            db.vaultDao().deletePermanently(itemId)
            searchIndex.remove(itemId)
        }
    }

    override suspend fun deleteItemsPermanently(itemIds: List<String>) {
        if (itemIds.isEmpty()) return
        withContext(Dispatchers.IO) {
            val db = sessionManager.requireDatabase()
            db.withTransaction {
                itemIds.chunked(200).forEach { chunk ->
                    db.vaultDao().deletePermanentlyBatch(chunk)
                }
            }
            itemIds.forEach { searchIndex.remove(it) }
        }
    }

    override suspend fun removeTotpFromItems(itemIds: List<String>) {
        if (itemIds.isEmpty()) return
        withContext(Dispatchers.IO) {
            val db = sessionManager.requireDatabase()
            val now = System.currentTimeMillis()
            db.withTransaction {
                itemIds.chunked(200).forEach { chunk ->
                    db.vaultDao().clearTotpSecretBatch(chunk, now)
                }
            }
        }
    }

    override suspend fun purgeExpiredTrash(nowMillis: Long): Int = withContext(Dispatchers.IO) {
        val db = sessionManager.requireDatabase()
        val cutoff = nowMillis - TRASH_RETENTION_MILLIS
        db.vaultDao().purgeExpiredTrash(cutoff)
    }

    override suspend fun touchLastUsed(itemId: String) = withContext(Dispatchers.IO) {
        val db = sessionManager.databaseOrNull() ?: return@withContext
        db.vaultDao().touchLastUsed(itemId, System.currentTimeMillis())
    }

    override suspend fun findAutofillCandidates(
        packageName: String?,
        webDomain: String?
    ): List<VaultItem> = withContext(Dispatchers.IO) {
        val db = sessionManager.databaseOrNull() ?: return@withContext emptyList()
        val allLoginItems = db.vaultDao().getAllActiveWithRelations()
            .map { it.toDomainModel() }
            .filter { it.type == VaultItemType.LOGIN }

        val exactPackageMatches = if (!packageName.isNullOrBlank()) {
            allLoginItems.filter { it.packageName.equals(packageName, ignoreCase = true) }
        } else {
            emptyList()
        }

        val domainMatches = if (!webDomain.isNullOrBlank()) {
            allLoginItems.filter { item ->
                item.url.isNotBlank() && DomainMatcher.domainsMatch(item.url, webDomain)
            }
        } else {
            emptyList()
        }

        // Priority 1: Exact packageName match, Priority 2: eTLD+1 domain match
        val ordered = LinkedHashMap<String, VaultItem>()
        for (item in exactPackageMatches) ordered[item.id] = item
        for (item in domainMatches) ordered.putIfAbsent(item.id, item)
        ordered.values.toList()
    }

    override suspend fun findAutofillOtpCandidates(
        packageName: String?,
        webDomain: String?
    ): List<VaultItem> = withContext(Dispatchers.IO) {
        val db = sessionManager.databaseOrNull() ?: return@withContext emptyList()
        val allTotpItems = db.vaultDao().getAllActiveWithRelations()
            .map { it.toDomainModel() }
            .filter { it.hasTotp }

        val exactPackageMatches = if (!packageName.isNullOrBlank()) {
            allTotpItems.filter { it.packageName.equals(packageName, ignoreCase = true) }
        } else {
            emptyList()
        }

        val domainMatches = if (!webDomain.isNullOrBlank()) {
            allTotpItems.filter { item ->
                item.url.isNotBlank() && DomainMatcher.domainsMatch(item.url, webDomain)
            }
        } else {
            emptyList()
        }

        val ordered = LinkedHashMap<String, VaultItem>()
        for (item in exactPackageMatches) ordered[item.id] = item
        for (item in domainMatches) ordered.putIfAbsent(item.id, item)
        ordered.values.toList()
    }

    override suspend fun bindAutofillTarget(
        itemId: String,
        packageName: String?,
        webDomain: String?
    ): VaultItem? {
        val existing = getItemById(itemId) ?: return null
        val cleanDomain = webDomain?.trim().orEmpty()
        val cleanPackage = packageName?.trim().orEmpty()

        val nextUrl = if (cleanDomain.isNotEmpty()) {
            val host = DomainMatcher.extractHost(cleanDomain).ifBlank { cleanDomain }
            "https://$host"
        } else {
            existing.url
        }
        val nextPackage = if (cleanDomain.isEmpty() && cleanPackage.isNotEmpty()) {
            cleanPackage
        } else {
            existing.packageName
        }

        if (nextUrl == existing.url && nextPackage == existing.packageName) {
            return existing
        }

        return saveItem(
            VaultItemDraft(
                id = existing.id,
                type = existing.type,
                title = existing.title,
                username = existing.username,
                password = existing.password,
                url = nextUrl,
                packageName = nextPackage,
                totpSecret = existing.totpSecret,
                noteContent = existing.noteContent,
                tags = existing.tags,
                starred = existing.starred,
                brandKey = existing.brandKey.takeIf { it.isNotBlank() }
            )
        )
    }

    /**
     * Atomically imports items in a single Room database transaction.
     * Any error rolls back the entire batch without polluting existing records.
     */
    override suspend fun importItemsInTransaction(
        items: List<VaultItem>,
        strategy: DuplicateStrategy
    ): Int = withContext(Dispatchers.IO) {
        val db = sessionManager.requireDatabase()
        val dao = db.vaultDao()
        var importedCount = 0

        db.withTransaction {
            val existingItems = dao.getAllActiveWithRelations().map { it.toDomainModel() }
            val existingByKey = HashMap<String, VaultItem>(existingItems.size)
            for (existing in existingItems) {
                existingByKey[duplicateKeyOf(existing)] = existing
            }

            val now = System.currentTimeMillis()
            for (incoming in items) {
                val dupKey = duplicateKeyOf(incoming)
                val matchedExisting = existingByKey[dupKey]

                val targetId: String
                val archiveOldPassword: Boolean
                when {
                    matchedExisting == null -> {
                        targetId = incoming.id.ifBlank { UUID.randomUUID().toString() }
                        archiveOldPassword = false
                    }
                    strategy == DuplicateStrategy.SKIP -> continue
                    strategy == DuplicateStrategy.OVERWRITE -> {
                        targetId = matchedExisting.id
                        archiveOldPassword = true
                    }
                    else -> { // KEEP_BOTH
                        targetId = UUID.randomUUID().toString()
                        archiveOldPassword = false
                    }
                }

                val entity = VaultItemEntity(
                    id = targetId,
                    type = incoming.type.name,
                    brandKey = incoming.brandKey.ifBlank {
                        DomainMatcher.inferBrandKey(incoming.title, incoming.url, incoming.packageName, incoming.type)
                    },
                    title = incoming.title,
                    username = incoming.username,
                    password = incoming.password,
                    url = incoming.url,
                    packageName = incoming.packageName,
                    totpUriOrSecret = incoming.totpSecret,
                    noteContent = incoming.noteContent,
                    isStarred = incoming.starred,
                    deletedAt = incoming.deletedAtMillis,
                    createdAt = if (incoming.createdAtMillis > 0L) incoming.createdAtMillis else now,
                    updatedAt = if (incoming.updatedAtMillis > 0L) incoming.updatedAtMillis else now,
                    lastUsedAt = incoming.lastUsedAtMillis
                )

                val explicitHistory = incoming.history.takeIf { it.isNotEmpty() }?.map { h ->
                    PasswordHistoryEntity(
                        itemId = targetId,
                        oldPassword = h.password,
                        archivedAt = h.archivedAtMillis
                    )
                }

                dao.saveItemWithTagsAndHistory(
                    entity = entity,
                    tagNames = incoming.tags,
                    explicitHistory = explicitHistory,
                    archiveOldPasswordIfChanged = archiveOldPassword
                )
                importedCount++
            }
        }

        refreshSearchIndex()
        importedCount
    }

    companion object {
        const val TRASH_RETENTION_DAYS = 30
        const val TRASH_RETENTION_MILLIS = TRASH_RETENTION_DAYS * 24L * 60L * 60L * 1000L

        private val DATE_FORMATTER: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault())

        fun formatTimestamp(millis: Long): String {
            if (millis <= 0L) return "刚刚"
            return DATE_FORMATTER.format(Instant.ofEpochMilli(millis))
        }

        fun computeDeletedDaysLeft(deletedAtMillis: Long?, nowMillis: Long = System.currentTimeMillis()): Int {
            if (deletedAtMillis == null) return TRASH_RETENTION_DAYS
            val remaining = (deletedAtMillis + TRASH_RETENTION_MILLIS) - nowMillis
            if (remaining <= 0L) return 0
            return ceil(remaining.toDouble() / (24.0 * 60.0 * 60.0 * 1000.0)).toInt()
                .coerceIn(0, TRASH_RETENTION_DAYS)
        }

        /**
         * Duplicate detection key per backend-handoff.md 5.2:
         * Same `type` + same normalized domain/packageName (or fallback title) + same `username`.
         */
        fun duplicateKeyOf(item: VaultItem): String {
            val anchor = when {
                item.packageName.isNotBlank() -> item.packageName.trim().lowercase()
                item.url.isNotBlank() -> DomainMatcher.extractRegistrableDomain(item.url)
                else -> item.title.trim().lowercase()
            }.ifBlank { item.title.trim().lowercase() }
            return "${item.type.name}|$anchor|${item.username.trim().lowercase()}"
        }

        fun buildSearchHaystack(item: VaultItem): String = buildString {
            append(PinyinSearchIndexer.buildPinyinTokens(item.title)).append(' ')
            if (item.pinyinIndex.isNotBlank()) append(item.pinyinIndex.lowercase()).append(' ')
            append(item.username.lowercase()).append(' ')
            append(item.url.lowercase()).append(' ')
            append(item.packageName.lowercase()).append(' ')
            for (tag in item.tags) {
                append(PinyinSearchIndexer.buildPinyinTokens(tag)).append(' ')
            }
        }

        private fun looksLikeAndroidPackage(input: String): Boolean {
            if (input.contains("://") || input.contains("/") || input.contains(" ")) return false
            val parts = input.split('.')
            if (parts.size < 3) return false
            val commonPrefixes = setOf("com", "org", "net", "cn", "io", "tv", "ch", "de", "jp", "app", "me", "dev")
            return parts.first().lowercase() in commonPrefixes &&
                parts.all { part -> part.isNotEmpty() && part.all { it.isLetterOrDigit() || it == '_' } }
        }
    }
}

private fun VaultItemWithRelations.toDomainModel(nowMillis: Long = System.currentTimeMillis()): VaultItem {
    val type = VaultItemType.entries.find { it.name == item.type } ?: VaultItemType.LOGIN
    val sortedHistory = history
        .sortedByDescending { it.archivedAt }
        .map { h ->
            PasswordHistoryEntry(
                password = h.oldPassword,
                archivedAt = SqlCipherVaultRepository.formatTimestamp(h.archivedAt),
                archivedAtMillis = h.archivedAt
            )
        }
    val tagNames = tags.map { it.name }.sorted()
    val pinyin = PinyinSearchIndexer.buildPinyinTokens(item.title)

    return VaultItem(
        id = item.id,
        type = type,
        brandKey = item.brandKey,
        title = item.title,
        pinyinIndex = pinyin,
        username = item.username,
        password = item.password,
        url = item.url,
        packageName = item.packageName,
        totpSecret = item.totpUriOrSecret,
        starred = item.isStarred,
        tags = tagNames,
        updatedAt = SqlCipherVaultRepository.formatTimestamp(item.updatedAt),
        history = sortedHistory,
        noteContent = item.noteContent,
        deletedDaysLeft = SqlCipherVaultRepository.computeDeletedDaysLeft(item.deletedAt, nowMillis),
        createdAtMillis = item.createdAt,
        updatedAtMillis = item.updatedAt,
        lastUsedAtMillis = item.lastUsedAt,
        deletedAtMillis = item.deletedAt
    )
}
