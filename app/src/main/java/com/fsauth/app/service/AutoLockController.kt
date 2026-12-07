package com.fsauth.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.SystemClock
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.fsauth.app.crypto.VaultSessionManager
import com.fsauth.app.data.local.LocalSettingsStore
import com.fsauth.app.domain.model.AutoLockOption
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Monitors app foreground/background lifecycle via [ProcessLifecycleOwner] and device
 * screen-off broadcasts (`ACTION_SCREEN_OFF`) to enforce [AutoLockOption] automatically.
 */
class AutoLockController(
    private val context: Context,
    private val sessionManager: VaultSessionManager,
    private val settingsStore: LocalSettingsStore
) : DefaultLifecycleObserver {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val initialCached = settingsStore.peekCachedSettings()

    @Volatile
    private var currentOption: AutoLockOption = initialCached.autoLockOption

    @Volatile
    private var requireLaunchAuth: Boolean = initialCached.requireLaunchAuth

    @Volatile
    private var backgroundedElapsedRealtime: Long = 0L

    @Volatile
    private var started = false

    @Volatile
    private var externalPickerSuppressionUntilRealtime: Long = 0L

    /**
     * Temporarily suppresses background auto-lock while an in-app system document/gallery picker
     * (SAF OpenDocument / CreateDocument / GetContent) is open so selecting a `.fsauth` backup
     * does not immediately lock the vault upon leaving the Activity.
     * Screen-off (`ACTION_SCREEN_OFF`) still locks unconditionally.
     */
    fun suppressAutoLockForExternalPicker(windowMillis: Long = DEFAULT_PICKER_GRACE_MILLIS) {
        externalPickerSuppressionUntilRealtime = SystemClock.elapsedRealtime() + windowMillis
    }

    fun clearExternalPickerSuppression() {
        externalPickerSuppressionUntilRealtime = 0L
    }

    private fun isExternalPickerSuppressed(): Boolean {
        return SystemClock.elapsedRealtime() <= externalPickerSuppressionUntilRealtime
    }

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                clearExternalPickerSuppression()
                if (requireLaunchAuth &&
                    sessionManager.isUnlocked &&
                    (currentOption == AutoLockOption.ON_SCREEN_LOCK || currentOption == AutoLockOption.IMMEDIATE)
                ) {
                    sessionManager.lock()
                }
            }
        }
    }

    fun start() {
        if (started) return
        started = true

        scope.launch {
            settingsStore.settingsFlow.collect { settings ->
                currentOption = settings.autoLockOption
                requireLaunchAuth = settings.requireLaunchAuth
            }
        }

        ProcessLifecycleOwner.get().lifecycle.addObserver(this)
        runCatching {
            context.registerReceiver(screenOffReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF))
        }
    }

    override fun onStop(owner: LifecycleOwner) {
        if (!requireLaunchAuth || !sessionManager.isUnlocked) return
        if (isExternalPickerSuppressed()) {
            backgroundedElapsedRealtime = 0L
            return
        }
        backgroundedElapsedRealtime = SystemClock.elapsedRealtime()
        if (currentOption == AutoLockOption.IMMEDIATE) {
            sessionManager.lock()
        }
    }

    override fun onStart(owner: LifecycleOwner) {
        val wasSuppressed = isExternalPickerSuppressed()
        clearExternalPickerSuppression()
        val bgTime = backgroundedElapsedRealtime
        backgroundedElapsedRealtime = 0L
        if (!requireLaunchAuth || wasSuppressed || !sessionManager.isUnlocked || bgTime <= 0L) return

        val timeout = currentOption.timeoutMillis
        if (timeout >= 0L) {
            val elapsed = SystemClock.elapsedRealtime() - bgTime
            if (elapsed >= timeout) {
                sessionManager.lock()
            }
        }
    }

    companion object {
        private const val DEFAULT_PICKER_GRACE_MILLIS = 3L * 60L * 1000L // 3 minutes
    }
}
