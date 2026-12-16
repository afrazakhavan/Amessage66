package com.example.sms

import android.Manifest
import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

import java.util.concurrent.atomic.AtomicInteger

sealed interface SendSmsResult {
    data class Sent(val messageBody: String, val timestamp: Long) : SendSmsResult
    data class Failed(val errorFa: String) : SendSmsResult
}

class SmsSenderManager(private val context: Context) {

    companion object {
        private val pendingRequestSeq = AtomicInteger(1000)
    }

    fun hasSendPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.SEND_SMS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun getCarrierOrSlotLabel(slot: Int): String {
        return SimCardHelper.carrierOrSlotLabel(SimCardHelper.getAvailableSims(context), slot)
    }

    suspend fun sendSms(
        destination: String,
        rawBody: String,
        signature: String,
        requestDeliveryReport: Boolean,
        simSlot: Int = 0,
        preResolvedSubId: Int? = null,
        onStatusUpdate: (String) -> Unit = {}
    ): SendSmsResult = withContext(Dispatchers.IO) {
        if (!hasSendPermission()) {
            return@withContext SendSmsResult.Failed("مجوز ارسال پیامک (SEND_SMS) فعال نیست.")
        }
        val cleanDest = destination.trim()
        if (cleanDest.isBlank()) {
            return@withContext SendSmsResult.Failed("شماره گیرنده معتبر نیست.")
        }
        val trimmedBody = rawBody.trim()
        if (trimmedBody.isBlank()) {
            return@withContext SendSmsResult.Failed("متن پیامک نمی‌تواند خالی باشد.")
        }

        val fullBody = if (signature.isNotBlank()) "$trimmedBody\n$signature" else trimmedBody
        val smsManager = getSmsManagerForSlot(simSlot, preResolvedSubId)
            ?: return@withContext SendSmsResult.Failed("سرویس ارسال پیامک در این دستگاه در دسترس نیست.")

        val appCtx = context.applicationContext
        return@withContext try {
            val parts = smsManager.divideMessage(fullBody)?.takeIf { it.isNotEmpty() }
                ?: arrayListOf(fullBody)
            val seqId = pendingRequestSeq.incrementAndGet()
            val sentAction = "com.example.SMS_SENT_$seqId"
            val deliveredAction = "com.example.SMS_DELIVERED_$seqId"

            val remainingSentParts = AtomicInteger(parts.size)
            val sentReceiver = object : BroadcastReceiver() {
                override fun onReceive(ctx: Context?, intent: Intent?) {
                    when (resultCode) {
                        Activity.RESULT_OK -> onStatusUpdate("ارسال شد")
                        SmsManager.RESULT_ERROR_NO_SERVICE -> onStatusUpdate("خطا: عدم آنتن‌دهی")
                        SmsManager.RESULT_ERROR_RADIO_OFF -> onStatusUpdate("خطا: حالت هواپیما")
                        else -> onStatusUpdate("ارسال با خطا مواجه شد")
                    }
                    if (remainingSentParts.decrementAndGet() <= 0) {
                        try {
                            appCtx.unregisterReceiver(this)
                        } catch (_: Exception) {
                        }
                    }
                }
            }

            ContextCompat.registerReceiver(
                appCtx,
                sentReceiver,
                IntentFilter(sentAction),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )

            val sentIntents = ArrayList<PendingIntent>(parts.size)
            val deliveryIntents = if (requestDeliveryReport) ArrayList<PendingIntent>(parts.size) else null

            if (requestDeliveryReport) {
                val remainingDeliveredParts = AtomicInteger(parts.size)
                val deliveredReceiver = object : BroadcastReceiver() {
                    override fun onReceive(ctx: Context?, intent: Intent?) {
                        if (resultCode == Activity.RESULT_OK) {
                            onStatusUpdate("تحویل داده شد ✓")
                        }
                        if (remainingDeliveredParts.decrementAndGet() <= 0) {
                            try {
                                appCtx.unregisterReceiver(this)
                            } catch (_: Exception) {
                            }
                        }
                    }
                }
                ContextCompat.registerReceiver(
                    appCtx,
                    deliveredReceiver,
                    IntentFilter(deliveredAction),
                    ContextCompat.RECEIVER_NOT_EXPORTED
                )
            }

            for (i in parts.indices) {
                sentIntents.add(
                    PendingIntent.getBroadcast(
                        appCtx,
                        pendingRequestSeq.incrementAndGet(),
                        Intent(sentAction).setPackage(appCtx.packageName),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                )
                if (deliveryIntents != null) {
                    deliveryIntents.add(
                        PendingIntent.getBroadcast(
                            appCtx,
                            pendingRequestSeq.incrementAndGet(),
                            Intent(deliveredAction).setPackage(appCtx.packageName),
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                        )
                    )
                }
            }

            if (parts.size == 1) {
                smsManager.sendTextMessage(
                    cleanDest,
                    null,
                    parts[0],
                    sentIntents[0],
                    deliveryIntents?.getOrNull(0)
                )
            } else {
                smsManager.sendMultipartTextMessage(
                    cleanDest,
                    null,
                    parts,
                    sentIntents,
                    deliveryIntents
                )
            }
            SendSmsResult.Sent(messageBody = fullBody, timestamp = System.currentTimeMillis())
        } catch (e: SecurityException) {
            SendSmsResult.Failed("دسترسی ارسال پیامک مسدود است.")
        } catch (e: Exception) {
            SendSmsResult.Failed(e.localizedMessage ?: "خطا در ارسال پیامک.")
        }
    }

    @Suppress("DEPRECATION")
    private fun getSmsManagerForSlot(simSlot: Int, preResolvedSubId: Int? = null): SmsManager? {
        val subId = preResolvedSubId ?: SimCardHelper.resolveSubscriptionIdForSlot(context, simSlot)
        val defaultMgr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(SmsManager::class.java)
        } else {
            SmsManager.getDefault()
        }
        if (subId == null) return defaultMgr
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                defaultMgr?.createForSubscriptionId(subId) ?: SmsManager.getSmsManagerForSubscriptionId(subId)
            } else {
                SmsManager.getSmsManagerForSubscriptionId(subId)
            }
        } catch (_: Exception) {
            defaultMgr
        }
    }
}
