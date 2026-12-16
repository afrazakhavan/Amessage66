package com.example

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import com.example.security.SecurityLockHelper
import com.example.sms.ExternalSmsComposeRequest
import com.example.sms.ExternalSmsIntentParser
import com.example.ui.AppRoot
import java.util.concurrent.atomic.AtomicLong

data class OpenThreadTarget(
    val normalizedSender: String,
    val rawAddress: String,
    val targetMessageId: String? = null
)

class MainActivity : FragmentActivity() {

    companion object {
        const val EXTRA_OPEN_SENDER = "extra_open_sender"
        const val EXTRA_OPEN_ADDRESS = "extra_open_address"
        const val EXTRA_OPEN_MESSAGE_ID = "extra_open_message_id"
        const val EXTRA_OPEN_COMPOSE = "extra_open_compose"
        const val EXTRA_OPEN_SUBSCRIPTION = "extra_open_subscription"
        const val EXTRA_OPEN_NOTIF_ACTION = "extra_open_notif_action"
    }

    private val externalRequestCounter = AtomicLong(0L)
    private var externalComposeRequest by mutableStateOf<ExternalSmsComposeRequest?>(null)
    private var openThreadTarget by mutableStateOf<OpenThreadTarget?>(null)
    private var externalOpenCompose by mutableStateOf(false)
    private var externalOpenSubscription by mutableStateOf(false)
    private var externalNotifActionUrl by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        handleIncomingSmsIntent(intent)
        setContent {
            AppRoot(
                externalComposeRequest = externalComposeRequest,
                onConsumeExternalComposeRequest = { externalComposeRequest = null },
                externalOpenCompose = externalOpenCompose,
                onConsumeExternalOpenCompose = { externalOpenCompose = false },
                externalOpenThread = openThreadTarget,
                onConsumeExternalOpenThread = { openThreadTarget = null },
                externalOpenSubscription = externalOpenSubscription,
                onConsumeExternalOpenSubscription = { externalOpenSubscription = false },
                externalNotifActionUrl = externalNotifActionUrl,
                onConsumeExternalNotifActionUrl = { externalNotifActionUrl = null },
                onPrivacyShieldChanged = { enabled ->
                    if (enabled) {
                        window.setFlags(
                            WindowManager.LayoutParams.FLAG_SECURE,
                            WindowManager.LayoutParams.FLAG_SECURE
                        )
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    }
                },
                onKeepScreenOnChanged = { enabled ->
                    if (enabled) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingSmsIntent(intent)
    }

    private fun handleIncomingSmsIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_SUBSCRIPTION, false) == true) {
            externalOpenSubscription = true
            externalNotifActionUrl = intent.getStringExtra(EXTRA_OPEN_NOTIF_ACTION)
                ?.trim()
                ?.take(512)
                ?.takeIf { it.isNotBlank() }
            intent.removeExtra(EXTRA_OPEN_SUBSCRIPTION)
            intent.removeExtra(EXTRA_OPEN_NOTIF_ACTION)
            return
        }

        if (intent?.getBooleanExtra(EXTRA_OPEN_COMPOSE, false) == true) {
            externalOpenCompose = true
            intent.removeExtra(EXTRA_OPEN_COMPOSE)
            return
        }

        val normSender = intent?.getStringExtra(EXTRA_OPEN_SENDER)
        if (!normSender.isNullOrBlank()) {
            val cleanNorm = normSender.take(40)
            val rawAddr = intent.getStringExtra(EXTRA_OPEN_ADDRESS)
                ?.take(40)
                ?.ifBlank { cleanNorm }
                ?: cleanNorm
            val msgId = intent.getStringExtra(EXTRA_OPEN_MESSAGE_ID)
                ?.take(120)
                ?.takeIf { it.isNotBlank() }
            openThreadTarget = OpenThreadTarget(
                normalizedSender = cleanNorm,
                rawAddress = rawAddr,
                targetMessageId = msgId
            )
            intent.removeExtra(EXTRA_OPEN_SENDER)
            intent.removeExtra(EXTRA_OPEN_ADDRESS)
            intent.removeExtra(EXTRA_OPEN_MESSAGE_ID)
            return
        }

        val action = intent?.action ?: return

        if (action == Intent.ACTION_SENDTO || action == Intent.ACTION_SEND || action == Intent.ACTION_VIEW) {
            val extraAddress = intent.getStringExtra("address")
                ?: intent.getStringExtra(Intent.EXTRA_PHONE_NUMBER)
            val extraBody = intent.getStringExtra("sms_body")
                ?: intent.getStringExtra(Intent.EXTRA_TEXT)
            val parsed = ExternalSmsIntentParser.parseFromRawParts(
                scheme = intent.data?.scheme,
                rawSchemeSpecificPart = intent.data?.schemeSpecificPart,
                extraAddresses = extraAddress,
                extraBody = extraBody
            )
            if (parsed != null) {
                externalComposeRequest = ExternalSmsComposeRequest(
                    id = externalRequestCounter.incrementAndGet(),
                    recipient = parsed.recipient,
                    body = parsed.body
                )
                intent.data = null
                intent.removeExtra("sms_body")
                intent.removeExtra(Intent.EXTRA_TEXT)
                intent.removeExtra("address")
                intent.removeExtra(Intent.EXTRA_PHONE_NUMBER)
            }
        }
    }
}
