package com.example.sms

import android.app.Service
import android.content.Intent
import android.net.Uri
import android.os.IBinder
import android.telephony.TelephonyManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Required service for Default SMS App eligibility: handles "Respond via message"
 * from incoming phone call screens.
 */
class HeadlessSmsSendService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == TelephonyManager.ACTION_RESPOND_VIA_MESSAGE) {
            val extras = intent.extras
            val message = extras?.getCharSequence(Intent.EXTRA_TEXT)?.toString().orEmpty()
            val recipient = intent.data?.let { getRecipients(it) }.orEmpty()

            if (recipient.isNotBlank() && message.isNotBlank()) {
                val senderManager = SmsSenderManager(applicationContext)
                val deviceReader = DeviceSmsReader(applicationContext)
                scope.launch {
                    val res = senderManager.sendSms(
                        destination = recipient,
                        rawBody = message,
                        signature = "",
                        requestDeliveryReport = false
                    )
                    if (res is SendSmsResult.Sent) {
                        deviceReader.insertSentSmsToSystem(recipient, res.messageBody, res.timestamp)
                    }
                    stopSelf(startId)
                }
                return START_NOT_STICKY
            }
        }
        stopSelf(startId)
        return START_NOT_STICKY
    }

    private fun getRecipients(uri: Uri): String {
        val base = uri.schemeSpecificPart.orEmpty()
        val pos = base.indexOf('?')
        return if (pos == -1) base else base.substring(0, pos)
    }
}
