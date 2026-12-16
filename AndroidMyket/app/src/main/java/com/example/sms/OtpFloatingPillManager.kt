package com.example.sms

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class OtpPillEvent(
    val id: Long,
    val senderLabel: String,
    val otpCode: String,
    val autoCopied: Boolean
)

/**
 * #4 Auto-Copy OTP & In-App Floating OTP Pill Manager.
 * Publishes an in-app StateFlow pill event for foreground UI without requiring
 * SYSTEM_ALERT_WINDOW or drawing overlays over other apps.
 */
object OtpFloatingPillManager {

    private val _activeInAppPill = MutableStateFlow<OtpPillEvent?>(null)
    val activeInAppPill: StateFlow<OtpPillEvent?> = _activeInAppPill.asStateFlow()

    fun copyOtpToClipboard(context: Context, otpCode: String) {
        if (otpCode.isBlank()) return
        runCatching {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("OTP Code", otpCode))
        }
    }

    fun dismissInAppPill() {
        _activeInAppPill.value = null
    }

    fun show(
        senderLabel: String,
        otpCode: String,
        autoCopied: Boolean
    ) {
        if (otpCode.isBlank()) return
        _activeInAppPill.value = OtpPillEvent(
            id = System.currentTimeMillis(),
            senderLabel = senderLabel.ifBlank { "کد تایید" },
            otpCode = otpCode,
            autoCopied = autoCopied
        )
    }
}
