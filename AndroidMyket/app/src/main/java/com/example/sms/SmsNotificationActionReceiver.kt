package com.example.sms

import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import com.example.billing.EntitlementSecurity
import com.example.data.local.AppDatabase
import com.example.data.local.SenderRuleEntity
import com.example.data.local.SmsEntity
import com.example.data.local.SpamReportEntity
import com.example.data.local.UserPreferencesRepository
import com.example.data.model.ClassificationSource
import com.example.data.model.SenderRuleType
import com.example.data.model.SmsCategory
import com.example.data.model.SpamReportSyncStatus
import com.example.data.remote.SepareBackendClient
import com.example.data.remote.SpamReportRemoteClient
import com.example.data.remote.SpamReportUploadResult
import com.example.domain.classifier.PersianTextNormalizer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class SmsNotificationActionReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_MARK_READ = "com.example.ACTION_SMS_MARK_READ"
        const val ACTION_INLINE_REPLY = "com.example.ACTION_SMS_INLINE_REPLY"
        const val ACTION_COPY_OTP = "com.example.ACTION_SMS_COPY_OTP"
        const val ACTION_COPY_PROMO_CODE = "com.example.ACTION_SMS_COPY_PROMO_CODE"
        const val ACTION_MOVE_SPAM = "com.example.ACTION_SMS_MOVE_SPAM"
        const val ACTION_UNREAD_TICKER_NEXT = "com.example.ACTION_UNREAD_TICKER_NEXT"
        const val ACTION_UNREAD_TICKER_MARK_READ = "com.example.ACTION_UNREAD_TICKER_MARK_READ"
        const val ACTION_UNREAD_TICKER_STOP = "com.example.ACTION_UNREAD_TICKER_STOP"
        const val ACTION_UNREAD_TICKER_SYNC = "com.example.ACTION_UNREAD_TICKER_SYNC"

        const val KEY_TEXT_REPLY = "key_sms_reply_text"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
        const val EXTRA_NORMALIZED_SENDER = "extra_normalized_sender"
        const val EXTRA_RAW_SENDER = "extra_raw_sender"
        const val EXTRA_OTP_CODE = "extra_otp_code"
        const val EXTRA_PROMO_CODE = "extra_promo_code"
        const val EXTRA_MESSAGE_ID = "extra_message_id"
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val notifId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, 0)
        val normalizedSender = intent.getStringExtra(EXTRA_NORMALIZED_SENDER).orEmpty()
        val rawSender = intent.getStringExtra(EXTRA_RAW_SENDER).orEmpty()
        val messageId = intent.getStringExtra(EXTRA_MESSAGE_ID).orEmpty()

        when (action) {
            ACTION_COPY_OTP -> {
                val otp = intent.getStringExtra(EXTRA_OTP_CODE).orEmpty()
                if (otp.isNotBlank()) {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("OTP Code", otp))
                }
                if (notifId != 0) {
                    NotificationManagerCompat.from(context).cancel(notifId)
                }
            }

            ACTION_COPY_PROMO_CODE -> {
                val promo = intent.getStringExtra(EXTRA_PROMO_CODE)?.trim().orEmpty()
                if (promo.isNotBlank()) {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("Promo Code", promo))
                }
            }

            ACTION_MARK_READ -> {
                if (notifId != 0) {
                    NotificationManagerCompat.from(context).cancel(notifId)
                }
                if (normalizedSender.isBlank()) return
                val pending = goAsync()
                val appCtx = context.applicationContext
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    try {
                        val dao = AppDatabase.getInstance(appCtx).smsDao()
                        val unreadItems = dao.getUnreadMessagesForThreadOnce(normalizedSender)
                        val devIds = unreadItems.mapNotNull { it.deviceSmsId }
                        val addrs = (unreadItems.map { it.sender } + rawSender).filter { it.isNotBlank() }.distinct()
                        dao.markThreadAsRead(normalizedSender)
                        if (addrs.isNotEmpty() || devIds.isNotEmpty()) {
                            DeviceSmsReader(appCtx).markAddressReadInSystem(addrs, devIds)
                        }
                        com.example.widget.SepareWidgetProvider.requestUpdate(appCtx)
                    } finally {
                        pending.finish()
                    }
                }
            }

            ACTION_MOVE_SPAM -> {
                if (notifId != 0) {
                    NotificationManagerCompat.from(context).cancel(notifId)
                }
                if (normalizedSender.isBlank()) return
                val pending = goAsync()
                val appCtx = context.applicationContext
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    try {
                        val db = AppDatabase.getInstance(appCtx)
                        val dao = db.smsDao()
                        val prefsRepo = UserPreferencesRepository(appCtx)
                        val targetMsg = messageId.takeIf { it.isNotBlank() }?.let { dao.getMessageById(it) }
                            ?: dao.observeThreadMessages(normalizedSender).first().lastOrNull()
                        SmsBroadcastReceiver.cancelSmsNotification(
                            context = appCtx,
                            rawSender = rawSender.ifBlank { normalizedSender },
                            normalizedSender = normalizedSender,
                            displaySender = targetMsg?.contactName ?: rawSender.takeIf { it.isNotBlank() },
                            messageId = messageId.takeIf { it.isNotBlank() }
                        )

                        val unreadItems = dao.getUnreadMessagesForThreadOnce(normalizedSender)
                        val devIds = unreadItems.mapNotNull { it.deviceSmsId }
                        val addrs = (unreadItems.map { it.sender } + listOfNotNull(rawSender.takeIf { it.isNotBlank() }, targetMsg?.sender)).distinct()
                        val markTimestamp = System.currentTimeMillis()
                        val allIds = dao.getAllActiveIdsForSender(normalizedSender)
                        if (allIds.isNotEmpty()) {
                            for (chunk in allIds.chunked(150)) {
                                val updated = dao.getMessagesByIds(chunk).map { item ->
                                    item.copy(
                                        isAd = true,
                                        categoryName = SmsCategory.AD_SPAM.name,
                                        confidence = 100,
                                        sourceName = ClassificationSource.USER_RULE.name,
                                        reasonFa = "انتقال سریع به تبلیغات و گزارش از اعلان",
                                        extractedOtp = null,
                                        billTypeFa = null,
                                        isRead = true,
                                        isUrgent = false,
                                        urgencyReasonFa = null,
                                        userCorrected = true,
                                        needsAiReview = false,
                                        adMarkedAt = markTimestamp
                                    )
                                }
                                dao.upsertMessages(updated)
                            }
                        } else if (targetMsg != null) {
                            dao.upsertMessage(
                                targetMsg.copy(
                                    isAd = true,
                                    categoryName = SmsCategory.AD_SPAM.name,
                                    confidence = 100,
                                    sourceName = ClassificationSource.USER_RULE.name,
                                    reasonFa = "انتقال سریع به تبلیغات و گزارش از اعلان",
                                    extractedOtp = null,
                                    billTypeFa = null,
                                    isRead = true,
                                    isUrgent = false,
                                    urgencyReasonFa = null,
                                    userCorrected = true,
                                    needsAiReview = false,
                                    adMarkedAt = markTimestamp
                                )
                            )
                        }

                        if (targetMsg != null) {
                            prefsRepo.recordOnDeviceLearningCorrection(
                                normalizedSender = normalizedSender,
                                body = targetMsg.body,
                                markedAsAd = true
                            )
                        }
                        dao.markThreadAsRead(normalizedSender)
                        if (addrs.isNotEmpty() || devIds.isNotEmpty()) {
                            DeviceSmsReader(appCtx).markAddressReadInSystem(addrs, devIds)
                        }

                        val cleanSender = rawSender.ifBlank { normalizedSender }
                        val normSender = PersianTextNormalizer.normalizeSender(cleanSender).ifBlank { normalizedSender }
                        val conflictingIds = dao.getRulesOnce()
                            .filter {
                                it.normalizedValue == normSender &&
                                    (it.ruleType == SenderRuleType.WHITELIST || it.ruleType == SenderRuleType.BLACKLIST)
                            }
                            .map { it.id }
                        if (conflictingIds.isNotEmpty()) {
                            dao.deleteRulesByIds(conflictingIds)
                        }
                        dao.insertRule(
                            SenderRuleEntity(
                                value = cleanSender,
                                normalizedValue = normSender,
                                ruleTypeName = SenderRuleType.BLACKLIST.name,
                                createdAt = System.currentTimeMillis()
                            )
                        )

                        // ثبت و ارسال فوری گزارش همراه متن پیامک برای بررسی مدیر
                        val sampleBody = (targetMsg?.body ?: dao.getLatestInboundBodyForSender(normSender)).orEmpty().trim().take(600)
                        val reportEntity = SpamReportEntity(
                            messageId = targetMsg?.id ?: messageId.ifBlank { "notif_${System.currentTimeMillis()}" },
                            sender = cleanSender,
                            normalizedSender = normSender,
                            sampleBody = sampleBody,
                            originalCategory = targetMsg?.categoryName ?: SmsCategory.PERSONAL.name,
                            reportReasonFa = "گزارش سریع تبلیغ/اسپم از اعلان",
                            syncStatus = SpamReportSyncStatus.PENDING.name
                        )
                        val rowId = dao.insertSpamReport(reportEntity)
                        val insertedReport = reportEntity.copy(id = rowId)
                        val settings = prefsRepo.settingsFlow.first()
                        val serverUrl = settings.spamReportServerUrl.trim()
                        val backendClient = SepareBackendClient()
                        val upload = withTimeoutOrNull(7_000L) {
                            val backendUpload = if (backendClient.isConfigured()) {
                                backendClient.submitSpamReport(
                                    authToken = settings.backendAuthToken.takeIf { it.isNotBlank() },
                                    report = insertedReport,
                                    deviceHash = prefsRepo.computeDeviceHash(),
                                    appMarket = prefsRepo.detectInstalledAppMarket(),
                                    reportKind = "ad_spam"
                                )
                            } else {
                                null
                            }
                            backendUpload ?: if (serverUrl.isNotBlank()) {
                                SpamReportRemoteClient().submitReport(serverUrl, insertedReport)
                            } else {
                                null
                            }
                        }
                        when (upload) {
                            is SpamReportUploadResult.Uploaded -> {
                                dao.updateSpamReportSyncState(
                                    id = rowId,
                                    status = SpamReportSyncStatus.SYNCED.name,
                                    code = upload.httpCode,
                                    error = null,
                                    syncedAt = System.currentTimeMillis()
                                )
                                prefsRepo.addSyncedHostAdSenders(listOf(normSender))
                            }
                            is SpamReportUploadResult.Failed -> {
                                dao.updateSpamReportSyncState(
                                    id = rowId,
                                    status = SpamReportSyncStatus.FAILED.name,
                                    code = upload.httpCode,
                                    error = upload.errorMessage,
                                    syncedAt = null
                                )
                            }
                            else -> Unit
                        }

                        com.example.widget.SepareWidgetProvider.requestUpdate(appCtx)
                        AdAutoDeleteManager.scheduleNextCleanup(appCtx)
                        if (UnreadTickerNotificationManager.shouldShow(appCtx, settings)) {
                            val unread = dao.getUnreadCleanMessagesOnce(50)
                            UnreadTickerNotificationManager.pickNextAndPost(
                                context = appCtx,
                                unreadMessages = unread,
                                settings = settings,
                                isAppLocked = settings.appLockEnabled && !UnreadTickerService.isSessionUnlocked,
                                forceAdvance = false
                            )
                            UnreadTickerService.ensureRunningOrFallback(appCtx)
                        } else {
                            UnreadTickerService.stop(appCtx)
                        }
                    } finally {
                        pending.finish()
                    }
                }
            }

            ACTION_INLINE_REPLY -> {
                val replyText = RemoteInput.getResultsFromIntent(intent)
                    ?.getCharSequence(KEY_TEXT_REPLY)
                    ?.toString()
                    ?.trim()
                    .orEmpty()
                val safeRecipient = com.example.security.SecurityLockHelper.sanitizeSmsRecipient(rawSender)
                if (replyText.isBlank() || safeRecipient.isBlank()) {
                    if (notifId != 0) {
                        NotificationManagerCompat.from(context).cancel(notifId)
                    }
                    return
                }

                val pending = goAsync()
                val appCtx = context.applicationContext
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    var notificationHandled = false
                    try {
                        val dao = AppDatabase.getInstance(appCtx).smsDao()
                        val prefs = UserPreferencesRepository(appCtx).settingsFlow.first()
                        val senderMgr = SmsSenderManager(appCtx)
                        val reader = DeviceSmsReader(appCtx)
                        val contacts = ContactsResolver(appCtx)

                        val norm = normalizedSender.ifBlank { PersianTextNormalizer.normalizeSender(safeRecipient) }
                        val effectiveSim = dao.getSenderSimSlot(norm)?.takeIf { it in 1..2 }
                            ?: prefs.preferredSimSlot.takeIf { it in 1..2 }
                            ?: 0
                        val simInfo = if (effectiveSim in 1..2) {
                            SimCardHelper.getAvailableSims(appCtx).firstOrNull { it.slotNumber == effectiveSim }
                        } else null
                        val carrierLabel = simInfo?.carrierName
                            ?.takeIf { it.isNotBlank() && !it.startsWith("سیم‌کارت") }

                        val result = senderMgr.sendSms(
                            destination = safeRecipient,
                            rawBody = replyText,
                            signature = prefs.smsSignature,
                            requestDeliveryReport = prefs.deliveryReportEnabled,
                            simSlot = effectiveSim,
                            preResolvedSubId = simInfo?.subscriptionId
                        )

                        when (result) {
                            is SendSmsResult.Sent -> {
                                // Post a clean RemoteInputHistory update immediately so SystemUI halts the spinner
                                if (notifId != 0) {
                                    SmsBroadcastReceiver.postReplySentNotification(
                                        context = appCtx,
                                        notifId = notifId,
                                        rawSender = safeRecipient,
                                        normalizedSender = norm,
                                        replyText = replyText
                                    )
                                    notificationHandled = true
                                }

                                val sysId = reader.insertSentSmsToSystem(safeRecipient, result.messageBody, result.timestamp)
                                val contactName = contacts.lookupContactName(safeRecipient)
                                val unreadItems = dao.getUnreadMessagesForThreadOnce(norm)
                                val devIds = unreadItems.mapNotNull { it.deviceSmsId }
                                val addrs = (unreadItems.map { it.sender } + safeRecipient)
                                    .filter { it.isNotBlank() }
                                    .distinct()

                                val deliveryText = when {
                                    carrierLabel != null -> "ارسال شد ($carrierLabel)"
                                    effectiveSim in 1..2 -> "ارسال شد (سیم ${effectiveSim})"
                                    else -> "ارسال شد"
                                }
                                dao.markThreadAsRead(norm)
                                dao.upsertMessage(
                                    SmsEntity(
                                        id = sysId?.let { "dev_$it" } ?: "reply_${result.timestamp}_${norm.hashCode()}",
                                        deviceSmsId = sysId,
                                        sender = safeRecipient,
                                        normalizedSender = norm,
                                        contactName = contactName,
                                        isContact = !contactName.isNullOrBlank(),
                                        body = result.messageBody,
                                        timestamp = result.timestamp,
                                        isAd = false,
                                        categoryName = SmsCategory.PERSONAL.name,
                                        confidence = 100,
                                        adScore = 0,
                                        sourceName = ClassificationSource.OFFLINE_HEURISTIC.name,
                                        triggersJoined = "",
                                        reasonFa = "پاسخ سریع از اعلان",
                                        extractedOtp = null,
                                        needsAiReview = false,
                                        userCorrected = false,
                                        isRead = true,
                                        isOutgoing = true,
                                        deliveryStatus = deliveryText,
                                        simSlot = effectiveSim,
                                        carrierNameFa = carrierLabel
                                    )
                                )
                                reader.markAddressReadInSystem(addrs, devIds)
                                com.example.widget.SepareWidgetProvider.requestUpdate(appCtx)
                                if (UnreadTickerNotificationManager.shouldShow(appCtx, prefs)) {
                                    val unread = dao.getUnreadCleanMessagesOnce(50)
                                    UnreadTickerNotificationManager.pickNextAndPost(
                                        context = appCtx,
                                        unreadMessages = unread,
                                        settings = prefs,
                                        isAppLocked = prefs.appLockEnabled && !UnreadTickerService.isSessionUnlocked,
                                        forceAdvance = false
                                    )
                                }

                                if (notifId != 0) {
                                    delay(950L)
                                    runCatching { NotificationManagerCompat.from(appCtx).cancel(notifId) }
                                }
                            }

                            is SendSmsResult.Failed -> {
                                if (notifId != 0) {
                                    SmsBroadcastReceiver.postReplyFailedNotification(
                                        context = appCtx,
                                        notifId = notifId,
                                        rawSender = safeRecipient,
                                        normalizedSender = norm,
                                        errorMessage = result.errorFa
                                    )
                                    notificationHandled = true
                                }
                            }
                        }
                    } catch (_: Throwable) {
                        // Ensure spinner never remains stuck on unexpected errors
                    } finally {
                        if (!notificationHandled && notifId != 0) {
                            runCatching { NotificationManagerCompat.from(appCtx).cancel(notifId) }
                        }
                        pending.finish()
                    }
                }
            }

            ACTION_UNREAD_TICKER_NEXT -> {
                val pending = goAsync()
                val appCtx = context.applicationContext
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    try {
                        val dao = AppDatabase.getInstance(appCtx).smsDao()
                        val prefs = UserPreferencesRepository(appCtx).settingsFlow.first()
                        if (!UnreadTickerNotificationManager.shouldShow(appCtx, prefs)) {
                            UnreadTickerService.stop(appCtx)
                            return@launch
                        }
                        val unread = dao.getUnreadCleanMessagesOnce(50)
                        UnreadTickerNotificationManager.pickNextAndPost(
                            context = appCtx,
                            unreadMessages = unread,
                            settings = prefs,
                            isAppLocked = prefs.appLockEnabled && !UnreadTickerService.isSessionUnlocked,
                            forceAdvance = true
                        )
                        UnreadTickerNotificationManager.notifyManualAdvanceRequested()
                        UnreadTickerService.ensureRunningOrFallback(appCtx)
                    } finally {
                        pending.finish()
                    }
                }
            }

            ACTION_UNREAD_TICKER_MARK_READ -> {
                val pending = goAsync()
                val appCtx = context.applicationContext
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    try {
                        val dao = AppDatabase.getInstance(appCtx).smsDao()
                        if (messageId.isNotBlank()) {
                            val target = dao.getMessageById(messageId)
                            dao.markMessagesAsRead(listOf(messageId))
                            val devIds = listOfNotNull(target?.deviceSmsId)
                            val addrs = listOfNotNull(target?.sender, rawSender.takeIf { it.isNotBlank() }).distinct()
                            if (addrs.isNotEmpty() || devIds.isNotEmpty()) {
                                DeviceSmsReader(appCtx).markAddressReadInSystem(addrs, devIds)
                            }
                        } else if (normalizedSender.isNotBlank()) {
                            dao.markThreadAsRead(normalizedSender)
                        }
                        val prefs = UserPreferencesRepository(appCtx).settingsFlow.first()
                        if (!UnreadTickerNotificationManager.shouldShow(appCtx, prefs)) {
                            UnreadTickerService.stop(appCtx)
                        } else {
                            val unread = dao.getUnreadCleanMessagesOnce(50)
                            UnreadTickerNotificationManager.pickNextAndPost(
                                context = appCtx,
                                unreadMessages = unread,
                                settings = prefs,
                                isAppLocked = prefs.appLockEnabled && !UnreadTickerService.isSessionUnlocked,
                                forceAdvance = true
                            )
                            UnreadTickerNotificationManager.notifyManualAdvanceRequested()
                            UnreadTickerService.ensureRunningOrFallback(appCtx)
                        }
                        com.example.widget.SepareWidgetProvider.requestUpdate(appCtx)
                    } finally {
                        pending.finish()
                    }
                }
            }

            ACTION_UNREAD_TICKER_STOP -> {
                val pending = goAsync()
                val appCtx = context.applicationContext
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    try {
                        UserPreferencesRepository(appCtx).setUnreadNotifTickerEnabled(false)
                        UnreadTickerService.stop(appCtx)
                    } finally {
                        pending.finish()
                    }
                }
            }

            ACTION_UNREAD_TICKER_SYNC -> {
                val pending = goAsync()
                val appCtx = context.applicationContext
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    try {
                        UnreadTickerService.ensureRunningOrFallback(appCtx)
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }
}
