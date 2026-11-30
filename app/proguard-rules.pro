# FSAuth ProGuard / R8 Rules
# Strip debug logging in release builds per fsauth.md 5.5
-assumenosideeffects class android.util.Log {
    public static *** d(...);
    public static *** v(...);
    public static *** i(...);
}

# SQLCipher native JNI bindings
-keep class net.zetetic.database.** { *; }
-keep class net.zetetic.database.sqlcipher.** { *; }

# Argon2kt native JNI bindings
-keep class com.lambdapioneer.argon2kt.** { *; }

# Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.fsauth.app.**$$serializer { *; }
-keepclassmembers class com.fsauth.app.** {
    *** Companion;
}
-keep class com.fsauth.app.crypto.MasterKeyMetadata { *; }
-keep class com.fsauth.app.crypto.MasterKeyMetadata$Companion { *; }
-keep class com.fsauth.app.data.transfer.FsAuthBackupEnvelope { *; }
-keep class com.fsauth.app.data.transfer.FsAuthBackupEnvelope$Companion { *; }
-keep class com.fsauth.app.data.transfer.FsAuthBackupKdfHeader { *; }
-keep class com.fsauth.app.data.transfer.FsAuthBackupKdfHeader$Companion { *; }
-keep class com.fsauth.app.data.transfer.FsAuthBackupCipherHeader { *; }
-keep class com.fsauth.app.data.transfer.FsAuthBackupCipherHeader$Companion { *; }
-keep class com.fsauth.app.data.transfer.FsAuthBackupPayload { *; }
-keep class com.fsauth.app.data.transfer.FsAuthBackupPayload$Companion { *; }
-keep class com.fsauth.app.data.transfer.BackupVaultItemDto { *; }
-keep class com.fsauth.app.data.transfer.BackupVaultItemDto$Companion { *; }
-keep class com.fsauth.app.data.transfer.BackupHistoryDto { *; }
-keep class com.fsauth.app.data.transfer.BackupHistoryDto$Companion { *; }
-keep class com.fsauth.app.data.transfer.BackupPasskeyDto { *; }
-keep class com.fsauth.app.data.transfer.BackupPasskeyDto$Companion { *; }

# Persisted enum names (DataStore Preferences & Room SQLCipher)
-keep enum com.fsauth.app.domain.model.AppThemeMode { *; }
-keep enum com.fsauth.app.domain.model.AutoLockOption { *; }
-keep enum com.fsauth.app.domain.model.ClipboardClearOption { *; }
-keep enum com.fsauth.app.domain.model.VaultItemType { *; }

# Pinyin4j resource lookup
-keep class net.sourceforge.pinyin4j.** { *; }
-dontwarn net.sourceforge.pinyin4j.**
