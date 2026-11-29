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

    @Volatile
    private var currentOption: AutoLockOption = AutoLockOption.MINUTE_1

    @Volatile
    private var backgroundedElapsedRealtime: Long = 0L

    @Volatile
    private var started = false

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                if (sessionManager.isUnlocked &&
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
            }
        }

        ProcessLifecycleOwner.get().lifecycle.addObserver(this)
        runCatching {
            context.registerReceiver(screenOffReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF))
        }
    }

    override fun onStop(owner: LifecycleOwner) {
        if (!sessionManager.isUnlocked) return
        backgroundedElapsedRealtime = SystemClock.elapsedRealtime()
        if (currentOption == AutoLockOption.IMMEDIATE) {
            sessionManager.lock()
        }
    }

    override fun onStart(owner: LifecycleOwner) {
        val bgTime = backgroundedElapsedRealtime
        backgroundedElapsedRealtime = 0L
        if (!sessionManager.isUnlocked || bgTime <= 0L) return

        val timeout = currentOption.timeoutMillis
        if (timeout >= 0L) {
            val elapsed = SystemClock.elapsedRealtime() - bgTime
            if (elapsed >= timeout) {
                sessionManager.lock()
            }
        }
    }
}
