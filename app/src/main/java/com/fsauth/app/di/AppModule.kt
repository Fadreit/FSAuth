package com.fsauth.app.di

import android.content.Context
import com.fsauth.app.crypto.Argon2KtPasswordKdf
import com.fsauth.app.crypto.BiometricKeystoreManager
import com.fsauth.app.crypto.FileKeyMetadataStorage
import com.fsauth.app.crypto.KeyMetadataStorage
import com.fsauth.app.crypto.PasswordKdf
import com.fsauth.app.crypto.VaultKeyManager
import com.fsauth.app.crypto.VaultSessionManager
import com.fsauth.app.data.local.DataStoreLocalSettingsStore
import com.fsauth.app.data.local.LocalSettingsStore
import com.fsauth.app.data.repository.PasskeyRepository
import com.fsauth.app.data.repository.SqlCipherPasskeyRepository
import com.fsauth.app.data.repository.SqlCipherVaultRepository
import com.fsauth.app.data.repository.VaultRepository
import com.fsauth.app.data.transfer.DefaultTransferManager
import com.fsauth.app.data.transfer.TransferManager
import com.fsauth.app.service.AutoLockController
import com.fsauth.app.service.ClipboardSecurityManager
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun providePasswordKdf(): PasswordKdf = Argon2KtPasswordKdf()

    @Provides
    @Singleton
    fun provideKeyMetadataStorage(@ApplicationContext context: Context): KeyMetadataStorage {
        val file = File(context.filesDir, "vault_key_meta.json")
        return FileKeyMetadataStorage(file)
    }

    @Provides
    @Singleton
    fun provideVaultKeyManager(
        kdf: PasswordKdf,
        storage: KeyMetadataStorage
    ): VaultKeyManager = VaultKeyManager(kdf, storage)

    @Provides
    @Singleton
    fun provideBiometricKeystoreManager(): BiometricKeystoreManager = BiometricKeystoreManager()

    @Provides
    @Singleton
    fun provideVaultSessionManager(
        @ApplicationContext context: Context,
        keyManager: VaultKeyManager,
        biometricKeystore: BiometricKeystoreManager
    ): VaultSessionManager = VaultSessionManager(context, keyManager, biometricKeystore)

    @Provides
    @Singleton
    fun provideLocalSettingsStore(@ApplicationContext context: Context): LocalSettingsStore =
        DataStoreLocalSettingsStore(context)

    @Provides
    @Singleton
    fun provideVaultRepository(sessionManager: VaultSessionManager): VaultRepository =
        SqlCipherVaultRepository(sessionManager)

    @Provides
    @Singleton
    fun providePasskeyRepository(sessionManager: VaultSessionManager): PasskeyRepository =
        SqlCipherPasskeyRepository(sessionManager)

    @Provides
    @Singleton
    fun provideTransferManager(
        kdf: PasswordKdf,
        sessionManager: VaultSessionManager,
        repository: VaultRepository,
        passkeyRepository: PasskeyRepository
    ): TransferManager = DefaultTransferManager(kdf, sessionManager, repository, passkeyRepository)

    @Provides
    @Singleton
    fun provideClipboardSecurityManager(
        @ApplicationContext context: Context
    ): ClipboardSecurityManager = ClipboardSecurityManager(context)

    @Provides
    @Singleton
    fun provideAutoLockController(
        @ApplicationContext context: Context,
        sessionManager: VaultSessionManager,
        settingsStore: LocalSettingsStore
    ): AutoLockController = AutoLockController(context, sessionManager, settingsStore)
}
