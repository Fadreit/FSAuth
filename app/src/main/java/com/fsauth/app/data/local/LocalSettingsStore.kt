package com.fsauth.app.data.local

import android.content.Context
import android.content.SharedPreferences
import android.provider.Settings
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.fsauth.app.domain.model.AppThemeMode
import com.fsauth.app.domain.model.AutoLockOption
import com.fsauth.app.domain.model.ClipboardClearOption
import com.fsauth.app.domain.model.SecuritySettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.fsAuthSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "fsauth_local_settings",
    corruptionHandler = ReplaceFileCorruptionHandler(
        produceNewData = { emptyPreferences() }
    )
)

data class PeriodicMasterCheckState(
    val lastMasterPasswordVerifiedAtMillis: Long = 0L,
    val lastVerifiedBootCount: Int = -1
)

/**
 * Local settings contract backed by Jetpack DataStore Preferences with a durable SharedPreferences
 * mirror so OEM ROM updates or abrupt process kills never reset user preferences.
 * Only stores non-secret user preferences and periodic verification timestamps.
 */
interface LocalSettingsStore {
    val settingsFlow: Flow<SecuritySettings>
    fun peekCachedSettings(): SecuritySettings
    suspend fun load(): SecuritySettings
    suspend fun save(settings: SecuritySettings)
    suspend fun update(transform: (SecuritySettings) -> SecuritySettings): SecuritySettings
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

    private val mirrorPrefs: SharedPreferences by lazy {
        context.applicationContext.getSharedPreferences(MIRROR_PREFS_NAME, Context.MODE_PRIVATE)
    }

    override fun peekCachedSettings(): SecuritySettings {
        return readFromMirror() ?: SecuritySettings()
    }

    override val settingsFlow: Flow<SecuritySettings> = dataStore.data
        .catch { err ->
            if (err is IOException) {
                emit(emptyPreferences())
            } else {
                throw err
            }
        }
        .map { prefs ->
            val resolved = resolveSettings(prefs)
            if (hasAnySettingsInDataStore(prefs) && !mirrorPrefs.getBoolean(MIRROR_KEY_HAS_SETTINGS, false)) {
                writeSettingsToMirror(resolved)
            }
            resolved
        }

    override suspend fun load(): SecuritySettings {
        val prefs = runCatching { dataStore.data.first() }.getOrElse { emptyPreferences() }
        val resolved = resolveSettings(prefs)
        if (!hasAnySettingsInDataStore(prefs) && mirrorPrefs.getBoolean(MIRROR_KEY_HAS_SETTINGS, false)) {
            // Self-heal DataStore from mirror after OEM ROM upgrade / corruption recovery
            runCatching { writeSettingsToDataStore(resolved) }
        } else if (hasAnySettingsInDataStore(prefs) && !mirrorPrefs.getBoolean(MIRROR_KEY_HAS_SETTINGS, false)) {
            writeSettingsToMirror(resolved)
        }
        return resolved
    }

    override suspend fun save(settings: SecuritySettings) {
        writeSettingsToMirror(settings)
        writeSettingsToDataStore(settings)
    }

    override suspend fun update(transform: (SecuritySettings) -> SecuritySettings): SecuritySettings {
        var committed = SecuritySettings()
        dataStore.edit { prefs ->
            val current = resolveSettings(prefs)
            val next = transform(current)
            prefs[KEY_THEME_MODE] = next.themeMode.name
            prefs[KEY_REQUIRE_LAUNCH_AUTH] = next.requireLaunchAuth
            prefs[KEY_BIOMETRIC_ENABLED] = next.biometricEnabled
            prefs[KEY_PERIODIC_MASTER_CHECK] = next.periodicMasterCheck
            prefs[KEY_AUTO_LOCK_OPTION] = next.autoLockOption.name
            prefs[KEY_FLAG_SECURE] = next.flagSecureEnabled
            prefs[KEY_CLIPBOARD_CLEAR] = next.clipboardClearOption.name
            committed = next
        }
        writeSettingsToMirror(committed)
        return committed
    }

    override suspend fun recordMasterPasswordVerified(nowMillis: Long, bootCount: Int) {
        mirrorPrefs.edit()
            .putLong(NAME_LAST_MASTER_VERIFIED_AT, nowMillis)
            .putInt(NAME_LAST_VERIFIED_BOOT_COUNT, bootCount)
            .apply()
        dataStore.edit { prefs ->
            prefs[KEY_LAST_MASTER_VERIFIED_AT] = nowMillis
            prefs[KEY_LAST_VERIFIED_BOOT_COUNT] = bootCount
        }
    }

    override suspend fun getPeriodicMasterCheckState(): PeriodicMasterCheckState {
        val prefs = runCatching { dataStore.data.first() }.getOrElse { emptyPreferences() }
        val dsTime = prefs[KEY_LAST_MASTER_VERIFIED_AT]
        val dsBoot = prefs[KEY_LAST_VERIFIED_BOOT_COUNT]
        val mirrorTime = mirrorPrefs.getLong(NAME_LAST_MASTER_VERIFIED_AT, 0L)
        val mirrorBoot = mirrorPrefs.getInt(NAME_LAST_VERIFIED_BOOT_COUNT, -1)
        return PeriodicMasterCheckState(
            lastMasterPasswordVerifiedAtMillis = dsTime ?: mirrorTime,
            lastVerifiedBootCount = dsBoot ?: mirrorBoot
        )
    }

    override suspend fun isOnboardingCompleted(): Boolean {
        val dsValue = runCatching { dataStore.data.first()[KEY_ONBOARDING_COMPLETED] }.getOrNull()
        val mirrorValue = mirrorPrefs.getBoolean(NAME_ONBOARDING_COMPLETED, false)
        if (dsValue == true && !mirrorValue) {
            mirrorPrefs.edit().putBoolean(NAME_ONBOARDING_COMPLETED, true).apply()
        } else if (dsValue != true && mirrorValue) {
            runCatching {
                dataStore.edit { prefs -> prefs[KEY_ONBOARDING_COMPLETED] = true }
            }
        }
        return (dsValue == true) || mirrorValue
    }

    override suspend fun setOnboardingCompleted(completed: Boolean) {
        mirrorPrefs.edit().putBoolean(NAME_ONBOARDING_COMPLETED, completed).apply()
        dataStore.edit { prefs ->
            prefs[KEY_ONBOARDING_COMPLETED] = completed
        }
    }

    private suspend fun writeSettingsToDataStore(settings: SecuritySettings) {
        dataStore.edit { prefs ->
            prefs[KEY_THEME_MODE] = settings.themeMode.name
            prefs[KEY_REQUIRE_LAUNCH_AUTH] = settings.requireLaunchAuth
            prefs[KEY_BIOMETRIC_ENABLED] = settings.biometricEnabled
            prefs[KEY_PERIODIC_MASTER_CHECK] = settings.periodicMasterCheck
            prefs[KEY_AUTO_LOCK_OPTION] = settings.autoLockOption.name
            prefs[KEY_FLAG_SECURE] = settings.flagSecureEnabled
            prefs[KEY_CLIPBOARD_CLEAR] = settings.clipboardClearOption.name
        }
    }

    private fun hasAnySettingsInDataStore(prefs: Preferences): Boolean {
        return prefs.contains(KEY_THEME_MODE) ||
            prefs.contains(KEY_REQUIRE_LAUNCH_AUTH) ||
            prefs.contains(KEY_BIOMETRIC_ENABLED) ||
            prefs.contains(KEY_PERIODIC_MASTER_CHECK) ||
            prefs.contains(KEY_AUTO_LOCK_OPTION) ||
            prefs.contains(KEY_FLAG_SECURE) ||
            prefs.contains(KEY_CLIPBOARD_CLEAR)
    }

    private fun resolveSettings(prefs: Preferences): SecuritySettings {
        val mirror = readFromMirror()
        if (!hasAnySettingsInDataStore(prefs) && mirror != null) {
            return mirror
        }
        val fallback = mirror ?: SecuritySettings()
        return SecuritySettings(
            themeMode = prefs[KEY_THEME_MODE]
                ?.let { name -> AppThemeMode.entries.find { it.name == name } }
                ?: fallback.themeMode,
            requireLaunchAuth = prefs[KEY_REQUIRE_LAUNCH_AUTH] ?: fallback.requireLaunchAuth,
            biometricEnabled = prefs[KEY_BIOMETRIC_ENABLED] ?: fallback.biometricEnabled,
            periodicMasterCheck = prefs[KEY_PERIODIC_MASTER_CHECK] ?: fallback.periodicMasterCheck,
            autoLockOption = prefs[KEY_AUTO_LOCK_OPTION]
                ?.let { name -> AutoLockOption.entries.find { it.name == name } }
                ?: fallback.autoLockOption,
            flagSecureEnabled = prefs[KEY_FLAG_SECURE] ?: fallback.flagSecureEnabled,
            clipboardClearOption = prefs[KEY_CLIPBOARD_CLEAR]
                ?.let { name -> ClipboardClearOption.entries.find { it.name == name } }
                ?: fallback.clipboardClearOption
        )
    }

    private fun readFromMirror(): SecuritySettings? {
        if (!mirrorPrefs.getBoolean(MIRROR_KEY_HAS_SETTINGS, false)) return null
        return SecuritySettings(
            themeMode = mirrorPrefs.getString(NAME_THEME_MODE, null)
                ?.let { name -> AppThemeMode.entries.find { it.name == name } }
                ?: AppThemeMode.LIGHT,
            requireLaunchAuth = mirrorPrefs.getBoolean(NAME_REQUIRE_LAUNCH_AUTH, true),
            biometricEnabled = mirrorPrefs.getBoolean(NAME_BIOMETRIC_ENABLED, false),
            periodicMasterCheck = mirrorPrefs.getBoolean(NAME_PERIODIC_MASTER_CHECK, false),
            autoLockOption = mirrorPrefs.getString(NAME_AUTO_LOCK_OPTION, null)
                ?.let { name -> AutoLockOption.entries.find { it.name == name } }
                ?: AutoLockOption.MINUTE_1,
            flagSecureEnabled = mirrorPrefs.getBoolean(NAME_FLAG_SECURE, true),
            clipboardClearOption = mirrorPrefs.getString(NAME_CLIPBOARD_CLEAR, null)
                ?.let { name -> ClipboardClearOption.entries.find { it.name == name } }
                ?: ClipboardClearOption.SECONDS_30
        )
    }

    private fun writeSettingsToMirror(settings: SecuritySettings) {
        mirrorPrefs.edit()
            .putBoolean(MIRROR_KEY_HAS_SETTINGS, true)
            .putString(NAME_THEME_MODE, settings.themeMode.name)
            .putBoolean(NAME_REQUIRE_LAUNCH_AUTH, settings.requireLaunchAuth)
            .putBoolean(NAME_BIOMETRIC_ENABLED, settings.biometricEnabled)
            .putBoolean(NAME_PERIODIC_MASTER_CHECK, settings.periodicMasterCheck)
            .putString(NAME_AUTO_LOCK_OPTION, settings.autoLockOption.name)
            .putBoolean(NAME_FLAG_SECURE, settings.flagSecureEnabled)
            .putString(NAME_CLIPBOARD_CLEAR, settings.clipboardClearOption.name)
            .apply()
    }

    companion object {
        private const val MIRROR_PREFS_NAME = "fsauth_settings_mirror"
        private const val MIRROR_KEY_HAS_SETTINGS = "mirror_has_settings"

        private const val NAME_THEME_MODE = "theme_mode"
        private const val NAME_REQUIRE_LAUNCH_AUTH = "require_launch_auth"
        private const val NAME_BIOMETRIC_ENABLED = "biometric_enabled"
        private const val NAME_PERIODIC_MASTER_CHECK = "periodic_master_check"
        private const val NAME_AUTO_LOCK_OPTION = "auto_lock_option"
        private const val NAME_FLAG_SECURE = "flag_secure_enabled"
        private const val NAME_CLIPBOARD_CLEAR = "clipboard_clear_option"
        private const val NAME_LAST_MASTER_VERIFIED_AT = "last_master_verified_at"
        private const val NAME_LAST_VERIFIED_BOOT_COUNT = "last_verified_boot_count"
        private const val NAME_ONBOARDING_COMPLETED = "onboarding_completed"

        private val KEY_THEME_MODE = stringPreferencesKey(NAME_THEME_MODE)
        private val KEY_REQUIRE_LAUNCH_AUTH = booleanPreferencesKey(NAME_REQUIRE_LAUNCH_AUTH)
        private val KEY_BIOMETRIC_ENABLED = booleanPreferencesKey(NAME_BIOMETRIC_ENABLED)
        private val KEY_PERIODIC_MASTER_CHECK = booleanPreferencesKey(NAME_PERIODIC_MASTER_CHECK)
        private val KEY_AUTO_LOCK_OPTION = stringPreferencesKey(NAME_AUTO_LOCK_OPTION)
        private val KEY_FLAG_SECURE = booleanPreferencesKey(NAME_FLAG_SECURE)
        private val KEY_CLIPBOARD_CLEAR = stringPreferencesKey(NAME_CLIPBOARD_CLEAR)
        private val KEY_LAST_MASTER_VERIFIED_AT = longPreferencesKey(NAME_LAST_MASTER_VERIFIED_AT)
        private val KEY_LAST_VERIFIED_BOOT_COUNT = intPreferencesKey(NAME_LAST_VERIFIED_BOOT_COUNT)
        private val KEY_ONBOARDING_COMPLETED = booleanPreferencesKey(NAME_ONBOARDING_COMPLETED)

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
