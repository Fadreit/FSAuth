package com.fsauth.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction

@Dao
interface VaultDao {

    @Transaction
    @Query("SELECT * FROM vault_items WHERE deleted_at IS NULL ORDER BY is_starred DESC, last_used_at DESC, updated_at DESC")
    suspend fun getAllActiveWithRelations(): List<VaultItemWithRelations>

    @Transaction
    @Query("SELECT * FROM vault_items WHERE deleted_at IS NOT NULL ORDER BY deleted_at DESC")
    suspend fun getAllTrashWithRelations(): List<VaultItemWithRelations>

    @Transaction
    @Query("SELECT * FROM vault_items ORDER BY updated_at DESC")
    suspend fun getAllWithRelations(): List<VaultItemWithRelations>

    @Transaction
    @Query("SELECT * FROM vault_items WHERE id = :id LIMIT 1")
    suspend fun getByIdWithRelations(id: String): VaultItemWithRelations?

    @Query("SELECT * FROM vault_items WHERE id = :id LIMIT 1")
    suspend fun getEntityById(id: String): VaultItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItem(item: VaultItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(entry: PasswordHistoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistories(entries: List<PasswordHistoryEntity>)

    @Query("DELETE FROM password_history WHERE item_id = :itemId")
    suspend fun deleteHistoryForItem(itemId: String)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTagIgnore(tag: TagEntity): Long

    @Query("SELECT * FROM tags WHERE name = :name LIMIT 1")
    suspend fun getTagByName(name: String): TagEntity?

    @Query("SELECT name FROM tags ORDER BY name ASC")
    suspend fun getAllTagNames(): List<String>

    @Query("DELETE FROM item_tag_cross_ref WHERE item_id = :itemId")
    suspend fun deleteTagRefsForItem(itemId: String)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTagRefs(refs: List<ItemTagCrossRef>)

    @Query("UPDATE vault_items SET is_starred = :starred, updated_at = :updatedAt WHERE id = :id")
    suspend fun updateStarred(id: String, starred: Boolean, updatedAt: Long)

    @Query("UPDATE vault_items SET deleted_at = :deletedAt, updated_at = :deletedAt WHERE id = :id")
    suspend fun softDelete(id: String, deletedAt: Long)

    @Query("UPDATE vault_items SET deleted_at = :deletedAt, updated_at = :deletedAt WHERE id IN (:ids)")
    suspend fun softDeleteBatch(ids: List<String>, deletedAt: Long)

    @Query("UPDATE vault_items SET deleted_at = NULL, updated_at = :now WHERE id = :id")
    suspend fun restoreFromTrash(id: String, now: Long)

    @Query("UPDATE vault_items SET deleted_at = NULL, updated_at = :now WHERE id IN (:ids)")
    suspend fun restoreFromTrashBatch(ids: List<String>, now: Long)

    @Query("DELETE FROM vault_items WHERE id = :id")
    suspend fun deletePermanently(id: String)

    @Query("DELETE FROM vault_items WHERE id IN (:ids)")
    suspend fun deletePermanentlyBatch(ids: List<String>)

    @Query("UPDATE vault_items SET totp_uri_or_secret = '', updated_at = :now WHERE id IN (:ids)")
    suspend fun clearTotpSecretBatch(ids: List<String>, now: Long)

    @Query("DELETE FROM vault_items WHERE deleted_at IS NOT NULL AND deleted_at <= :cutoffMillis")
    suspend fun purgeExpiredTrash(cutoffMillis: Long): Int

    @Query("UPDATE vault_items SET last_used_at = :usedAt WHERE id = :id")
    suspend fun touchLastUsed(id: String, usedAt: Long)

    /**
     * Atomically inserts/updates an item, reconciles its tags, and archives the old password
     * into `password_history` whenever a LOGIN item's password changes.
     */
    @Transaction
    suspend fun saveItemWithTagsAndHistory(
        entity: VaultItemEntity,
        tagNames: List<String>,
        explicitHistory: List<PasswordHistoryEntity>? = null,
        archiveOldPasswordIfChanged: Boolean = true
    ) {
        val existing = getEntityById(entity.id)
        upsertItem(entity)

        if (explicitHistory != null) {
            deleteHistoryForItem(entity.id)
            if (explicitHistory.isNotEmpty()) {
                insertHistories(explicitHistory)
            }
        } else if (archiveOldPasswordIfChanged &&
            existing != null &&
            existing.type == "LOGIN" &&
            existing.password.isNotEmpty() &&
            existing.password != entity.password
        ) {
            insertHistory(
                PasswordHistoryEntity(
                    itemId = entity.id,
                    oldPassword = existing.password,
                    archivedAt = entity.updatedAt
                )
            )
        }

        replaceTagsForItem(entity.id, tagNames)
    }

    @Transaction
    suspend fun replaceTagsForItem(itemId: String, rawTagNames: List<String>) {
        deleteTagRefsForItem(itemId)
        val cleanNames = rawTagNames.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (cleanNames.isEmpty()) return

        val refs = cleanNames.mapNotNull { name ->
            val insertedId = insertTagIgnore(TagEntity(name = name))
            val tagId = if (insertedId != -1L) insertedId else getTagByName(name)?.tagId
            tagId?.let { ItemTagCrossRef(itemId = itemId, tagId = it) }
        }
        if (refs.isNotEmpty()) {
            insertTagRefs(refs)
        }
    }
}

@Dao
interface PasskeyDao {
    @Query("SELECT * FROM passkey_credentials ORDER BY created_at DESC")
    suspend fun getAll(): List<PasskeyCredentialEntity>

    @Query("SELECT * FROM passkey_credentials WHERE credential_id = :credentialId LIMIT 1")
    suspend fun findById(credentialId: String): PasskeyCredentialEntity?

    @Query("SELECT * FROM passkey_credentials WHERE rp_id = :rpId ORDER BY created_at DESC")
    suspend fun findByRpId(rpId: String): List<PasskeyCredentialEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(credential: PasskeyCredentialEntity)

    @Query("UPDATE passkey_credentials SET sign_count = :signCount WHERE credential_id = :credentialId")
    suspend fun updateSignCount(credentialId: String, signCount: Long)

    @Query("DELETE FROM passkey_credentials WHERE credential_id = :credentialId")
    suspend fun delete(credentialId: String)

    @Query("DELETE FROM passkey_credentials WHERE credential_id IN (:credentialIds)")
    suspend fun deleteBatch(credentialIds: List<String>)
}
