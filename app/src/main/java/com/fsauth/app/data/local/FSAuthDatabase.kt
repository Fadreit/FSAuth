package com.fsauth.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.fsauth.app.crypto.MemoryWiper
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

class OpenedEncryptedDatabase(
    val database: FSAuthDatabase,
    private val passphraseBuffer: ByteArray
) {
    /**
     * Flushes any WAL frames into the main encrypted database file, closes Room/SQLCipher,
     * and only then zeroes the passphrase buffer held by SQLCipher's SupportOpenHelperFactory.
     */
    fun closeAndWipe() {
        try {
            runCatching {
                database.openHelper.writableDatabase
                    .query("PRAGMA wal_checkpoint(TRUNCATE)")
                    .use { it.moveToFirst() }
            }
            runCatching { database.close() }
        } finally {
            MemoryWiper.wipe(passphraseBuffer)
        }
    }
}

@Database(
    entities = [
        VaultItemEntity::class,
        PasswordHistoryEntity::class,
        TagEntity::class,
        ItemTagCrossRef::class,
        PasskeyCredentialEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class FSAuthDatabase : RoomDatabase() {
    abstract fun vaultDao(): VaultDao
    abstract fun passkeyDao(): PasskeyDao

    companion object {
        const val DB_NAME = "fsauth_vault.db"

        @Volatile
        private var nativeLibLoaded = false

        private fun ensureSqlCipherLoaded() {
            if (!nativeLibLoaded) {
                synchronized(this) {
                    if (!nativeLibLoaded) {
                        System.loadLibrary("sqlcipher")
                        nativeLibLoaded = true
                    }
                }
            }
        }

        /**
         * Opens the SQLCipher-encrypted Room database using a raw 32-byte DEK.
         * Keeps the hex passphrase buffer alive while the database is open (because SQLCipher's
         * SupportOpenHelperFactory retains a direct reference to the byte array without copying)
         * and wipes it in [OpenedEncryptedDatabase.closeAndWipe] upon lock.
         */
        fun openEncrypted(context: Context, dek: ByteArray): OpenedEncryptedDatabase {
            ensureSqlCipherLoaded()
            // Convert raw 32-byte DEK to a 64-char hex passphrase for SQLCipher raw key handling
            val passphraseBytes = dekToHexAsciiBytes(dek)
            val factory = SupportOpenHelperFactory(passphraseBytes)
            val db = Room.databaseBuilder(
                context.applicationContext,
                FSAuthDatabase::class.java,
                DB_NAME
            )
                .openHelperFactory(factory)
                .build()

            try {
                // Force opening & key verification right away so any key mismatch fails immediately
                db.openHelper.writableDatabase
            } catch (t: Throwable) {
                runCatching { db.close() }
                MemoryWiper.wipe(passphraseBytes)
                throw t
            }
            return OpenedEncryptedDatabase(db, passphraseBytes)
        }

        private fun dekToHexAsciiBytes(dek: ByteArray): ByteArray {
            val hexChars = "0123456789abcdef"
            val out = ByteArray(dek.size * 2)
            for (i in dek.indices) {
                val v = dek[i].toInt() and 0xFF
                out[i * 2] = hexChars[v ushr 4].code.toByte()
                out[i * 2 + 1] = hexChars[v and 0x0F].code.toByte()
            }
            return out
        }
    }
}
