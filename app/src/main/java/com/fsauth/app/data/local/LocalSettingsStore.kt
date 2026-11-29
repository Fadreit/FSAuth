package com.fsauth.app.data.local

import android.content.Context
import android.provider.Settings
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.fsauth.app.domain.model.AppThemeMode
import com.fsauth.app.domain.model.AutoLockOption
import com.fsauth.app.domain.model.ClipboardClearOption
import com.fsauth.app.domain.model.SecuritySettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.fsAuthSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "fsauth_local_settings"
)

data class PeriodicMasterCheckState(
    val lastMasterPasswordVerifiedAtMillis: Long = 0L,
    val lastVerifiedBootCount: Int = -1
)

/**
 * Local settings contract backed by Jetpack DataStore Preferences.
 * Only stores non-secret user preferences and periodic verification timestamps.
 */
interface LocalSettingsStore {
    val settingsFlow: Flow<SecuritySettings>
    suspend fun load(): SecuritySettings
    suspend fun save(settings: SecuritySettings)
    suspend fun recordMasterPasswordVerified(nowMillis: Long, bootCount: Int)
    suspend fun getPeriodicMasterCheckState(): PeriodicMasterCheckState
    suspend fun isOnboardingCompleted(): Boolean
    suspend fun setOnboardingCompleted(completed: Boolean)
}

class DataStoreLocalSettingsStore(
    private val context: Context
) : LocalSettingsStore {

    private val dataStore: DataStore<Preferences>
        get() = context.fsAuthSettingsDataStore

    override val settingsFlow: Flow<SecuritySettings> = dataStore.data.map { prefs ->
        SecuritySettings(
            themeMode = prefs[KEY_THEME_MODE]
                ?.let { name -> AppThemeMode.entries.find { it.name == name } }
                ?: AppThemeMode.LIGHT,
            biometricEnabled = prefs[KEY_BIOMETRIC_ENABLED] ?: false,
            periodicMasterCheck = prefs[KEY_PERIODIC_MASTER_CHECK] ?: false,
            autoLockOption = prefs[KEY_AUTO_LOCK_OPTION]
                ?.let { name -> AutoLockOption.entries.find { it.name == name } }
                ?: AutoLockOption.MINUTE_1,
            flagSecureEnabled = prefs[KEY_FLAG_SECURE] ?: true,
            clipboardClearOption = prefs[KEY_CLIPBOARD_CLEAR]
                ?.let { name -> ClipboardClearOption.entries.find { it.name == name } }
                ?: ClipboardClearOption.SECONDS_30
        )
    }

    override suspend fun load(): SecuritySettings = settingsFlow.first()

    override suspend fun save(settings: SecuritySettings) {
        dataStore.edit { prefs ->
            prefs[KEY_THEME_MODE] = settings.themeMode.name
            prefs[KEY_BIOMETRIC_ENABLED] = settings.biometricEnabled
            prefs[KEY_PERIODIC_MASTER_CHECK] = settings.periodicMasterCheck
            prefs[KEY_AUTO_LOCK_OPTION] = settings.autoLockOption.name
            prefs[KEY_FLAG_SECURE] = settings.flagSecureEnabled
            prefs[KEY_CLIPBOARD_CLEAR] = settings.clipboardClearOption.name
        }
    }

    override suspend fun recordMasterPasswordVerified(nowMillis: Long, bootCount: Int) {
        dataStore.edit { prefs ->
            prefs[KEY_LAST_MASTER_VERIFIED_AT] = nowMillis
            prefs[KEY_LAST_VERIFIED_BOOT_COUNT] = bootCount
        }
    }

    override suspend fun getPeriodicMasterCheckState(): PeriodicMasterCheckState {
        val prefs = dataStore.data.first()
        return PeriodicMasterCheckState(
            lastMasterPasswordVerifiedAtMillis = prefs[KEY_LAST_MASTER_VERIFIED_AT] ?: 0L,
            lastVerifiedBootCount = prefs[KEY_LAST_VERIFIED_BOOT_COUNT] ?: -1
        )
    }

    override suspend fun isOnboardingCompleted(): Boolean {
        return dataStore.data.first()[KEY_ONBOARDING_COMPLETED] ?: false
    }

    override suspend fun setOnboardingCompleted(completed: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_ONBOARDING_COMPLETED] = completed
        }
    }

    companion object {
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        private val KEY_PERIODIC_MASTER_CHECK = booleanPreferencesKey("periodic_master_check")
        private val KEY_AUTO_LOCK_OPTION = stringPreferencesKey("auto_lock_option")
        private val KEY_FLAG_SECURE = booleanPreferencesKey("flag_secure_enabled")
        private val KEY_CLIPBOARD_CLEAR = stringPreferencesKey("clipboard_clear_option")
        private val KEY_LAST_MASTER_VERIFIED_AT = longPreferencesKey("last_master_verified_at")
        private val KEY_LAST_VERIFIED_BOOT_COUNT = intPreferencesKey("last_verified_boot_count")
        private val KEY_ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")

        const val PERIODIC_CHECK_INTERVAL_MILLIS = 7L * 24L * 60L * 60L * 1000L

        fun currentDeviceBootCount(context: Context): Int = runCatching {
            Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)
        }.getOrDefault(-1)

        fun shouldRequireMasterPasswordCheck(
            settings: SecuritySettings,
            checkState: PeriodicMasterCheckState,
            nowMillis: Long,
            currentBootCount: Int
        ): Boolean {
            if (!settings.biometricEnabled || !settings.periodicMasterCheck) return false
            if (checkState.lastMasterPasswordVerifiedAtMillis <= 0L) return true
            if (nowMillis - checkState.lastMasterPasswordVerifiedAtMillis >= PERIODIC_CHECK_INTERVAL_MILLIS) {
                return true
            }
            if (currentBootCount >= 0 &&
                checkState.lastVerifiedBootCount >= 0 &&
                currentBootCount != checkState.lastVerifiedBootCount
            ) {
                return true
            }
            return false
        }
    }
}
