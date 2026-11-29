package com.fsauth.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Junction
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(
    tableName = "vault_items",
    indices = [
        Index(value = ["deleted_at"]),
        Index(value = ["package_name"]),
        Index(value = ["type"])
    ]
)
data class VaultItemEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "type")
    val type: String,
    @ColumnInfo(name = "brand_key")
    val brandKey: String,
    @ColumnInfo(name = "title")
    val title: String,
    @ColumnInfo(name = "username")
    val username: String,
    @ColumnInfo(name = "password")
    val password: String,
    @ColumnInfo(name = "url")
    val url: String,
    @ColumnInfo(name = "package_name")
    val packageName: String,
    @ColumnInfo(name = "totp_uri_or_secret")
    val totpUriOrSecret: String,
    @ColumnInfo(name = "note_content")
    val noteContent: String,
    @ColumnInfo(name = "is_starred")
    val isStarred: Boolean,
    @ColumnInfo(name = "deleted_at")
    val deletedAt: Long?,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
    @ColumnInfo(name = "last_used_at")
    val lastUsedAt: Long
)

@Entity(
    tableName = "password_history",
    foreignKeys = [
        ForeignKey(
            entity = VaultItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["item_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["item_id"])]
)
data class PasswordHistoryEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,
    @ColumnInfo(name = "item_id")
    val itemId: String,
    @ColumnInfo(name = "old_password")
    val oldPassword: String,
    @ColumnInfo(name = "archived_at")
    val archivedAt: Long
)

@Entity(
    tableName = "tags",
    indices = [Index(value = ["name"], unique = true)]
)
data class TagEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "tag_id")
    val tagId: Long = 0L,
    @ColumnInfo(name = "name")
    val name: String
)

@Entity(
    tableName = "item_tag_cross_ref",
    primaryKeys = ["item_id", "tag_id"],
    foreignKeys = [
        ForeignKey(
            entity = VaultItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["item_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = TagEntity::class,
            parentColumns = ["tag_id"],
            childColumns = ["tag_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["tag_id"])]
)
data class ItemTagCrossRef(
    @ColumnInfo(name = "item_id")
    val itemId: String,
    @ColumnInfo(name = "tag_id")
    val tagId: Long
)

/**
 * Reserved table for v1.1 Android 14+ CredentialProviderService (Passkeys).
 * Created in schema v1 to avoid destructive migrations later.
 */
@Entity(
    tableName = "passkey_credentials",
    indices = [Index(value = ["rp_id"])]
)
data class PasskeyCredentialEntity(
    @PrimaryKey
    @ColumnInfo(name = "credential_id")
    val credentialId: String,
    @ColumnInfo(name = "rp_id")
    val rpId: String,
    @ColumnInfo(name = "rp_name")
    val rpName: String,
    @ColumnInfo(name = "user_id")
    val userId: ByteArray,
    @ColumnInfo(name = "user_name")
    val userName: String,
    @ColumnInfo(name = "private_key_encrypted")
    val privateKeyEncrypted: ByteArray,
    @ColumnInfo(name = "sign_count")
    val signCount: Long,
    @ColumnInfo(name = "created_at")
    val createdAt: Long
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PasskeyCredentialEntity) return false
        return credentialId == other.credentialId &&
            rpId == other.rpId &&
            rpName == other.rpName &&
            userId.contentEquals(other.userId) &&
            userName == other.userName &&
            privateKeyEncrypted.contentEquals(other.privateKeyEncrypted) &&
            signCount == other.signCount &&
            createdAt == other.createdAt
    }

    override fun hashCode(): Int {
        var result = credentialId.hashCode()
        result = 31 * result + rpId.hashCode()
        result = 31 * result + rpName.hashCode()
        result = 31 * result + userId.contentHashCode()
        result = 31 * result + userName.hashCode()
        result = 31 * result + privateKeyEncrypted.contentHashCode()
        result = 31 * result + signCount.hashCode()
        result = 31 * result + createdAt.hashCode()
        return result
    }
}

data class VaultItemWithRelations(
    @Embedded
    val item: VaultItemEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "item_id"
    )
    val history: List<PasswordHistoryEntity>,
    @Relation(
        parentColumn = "id",
        entity = TagEntity::class,
        entityColumn = "tag_id",
        associateBy = Junction(
            value = ItemTagCrossRef::class,
            parentColumn = "item_id",
            entityColumn = "tag_id"
        )
    )
    val tags: List<TagEntity>
)
