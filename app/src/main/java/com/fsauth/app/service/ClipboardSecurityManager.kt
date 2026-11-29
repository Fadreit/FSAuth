package com.fsauth.app.service

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import com.fsauth.app.domain.model.ClipboardClearOption
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

/**
 * Copies sensitive secrets (passwords, TOTP codes, recovery notes) with Android 13+
 * `EXTRA_IS_SENSITIVE` masking and schedules automatic clipboard clearing.
 * Only stores a SHA-256 hash of the copied text so we never retain plaintext in RAM
 * and never accidentally wipe unrelated content copied later by the user.
 */
class ClipboardSecurityManager(
    private val context: Context
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var clearJob: Job? = null

    fun copySensitive(
        label: String,
        value: String,
        clearOption: ClipboardClearOption
    ) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return

        val clip = ClipData.newPlainText(label, value)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            clip.description.extras = PersistableBundle().apply {
                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
            }
        }
        runCatching {
            clipboard.setPrimaryClip(clip)
        }

        clearJob?.cancel()
        if (clearOption.seconds <= 0) return

        val expectedHash = sha256(value)
        clearJob = scope.launch {
            delay(clearOption.seconds * 1000L)
            clearIfUnchanged(clipboard, expectedHash)
        }
    }

    fun clearImmediately() {
        clearJob?.cancel()
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return
        clearClipboardCompat(clipboard)
    }

    private fun clearIfUnchanged(clipboard: ClipboardManager, expectedHash: ByteArray) {
        runCatching {
            val primary = clipboard.primaryClip ?: return
            if (primary.itemCount <= 0) return
            val currentText = primary.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
            if (currentText.isNotEmpty() && sha256(currentText).contentEquals(expectedHash)) {
                clearClipboardCompat(clipboard)
            }
        }
    }

    private fun clearClipboardCompat(clipboard: ClipboardManager) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                clipboard.clearPrimaryClip()
            } else {
                clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
            }
        }.onFailure {
            runCatching {
                clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
            }
        }
    }

    private fun sha256(text: String): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        return digest.digest(text.toByteArray(StandardCharsets.UTF_8))
    }
}
