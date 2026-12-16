package com.example.sms

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Telephony
import android.view.View
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.text.BidiFormatter
import com.example.MainActivity
import com.example.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.example.billing.EntitlementSecurity
import com.example.data.local.AppDatabase
import com.example.data.local.SmsEntity
import com.example.data.local.UserPreferencesRepository
import com.example.data.model.ClassificationSource
import com.example.data.model.MoveThreadTarget
import com.example.data.model.SenderPrivacyMode
import com.example.data.model.SmsCategory
import com.example.data.remote.AdSenderBatchItem
import com.example.data.remote.GeminiClassifierClient
import com.example.data.remote.GeminiResult
import com.example.data.remote.SepareBackendClient
import com.example.domain.classifier.IranianEntityMetadata
import com.example.domain.classifier.IranianSmsClassifier
import com.example.domain.classifier.PersianTextNormalizer
import com.example.domain.classifier.UserRuleInput
import com.example.security.SecurityLockHelper
import com.example.widget.SepareWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import android.os.SystemClock

class SmsBroadcastReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val isDefaultApp = DefaultSmsHelper.isDefaultSmsApp(context)

        // Avoid double processing: if we are default SMS app, only handle SMS_DELIVER;
        // if we are NOT default SMS app yet, handle SMS_RECEIVED.
        if (action == Telephony.Sms.Intents.SMS_RECEIVED_ACTION && isDefaultApp) return
        if (action != Telephony.Sms.Intents.SMS_DELIVER_ACTION &&
            action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION
        ) return

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) return

        val grouped = linkedMapOf<String, StringBuilder>()
        var latestTimestamp = System.currentTimeMillis()
        for (sms in messages) {
            val sender = sms.displayOriginatingAddress ?: sms.originatingAddress ?: "نامشخص"
            val body = sms.displayMessageBody ?: ""
            latestTimestamp = sms.timestampMillis.takeIf { it > 0 } ?: latestTimestamp
            grouped.getOrPut(sender) { StringBuilder() }.append(body)
        }

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        // مهلت مطلق پردازش محلی (قبل از finish) — همه کارهای شبکه‌ای سنگین باید تا این مهلت تمام شوند
        val receiverDeadlineElapsed = SystemClock.elapsedRealtime() + RECEIVER_BUDGET_MS
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            // فرستندگان تبلیغاتی/مشکوک کشف‌شده — همگام‌سازی‌شان بعد از آزادشدن گیرنده انجام می‌شود
            val detectedAdSenders = linkedMapOf<String, AdSenderBatchItem>()
            val dao = AppDatabase.getInstance(appContext).smsDao()
            val prefsRepo = UserPreferencesRepository(appContext)
            try {
                val prefs = prefsRepo.settingsFlow.first()
                val isVipActive = EntitlementSecurity.isStoredEntitlementVipActive(appContext, prefs)
                val allDbRules = dao.getRulesOnce()
                val baseRules = allDbRules
                    .filter { it.isEnabled }
                    .map { UserRuleInput(it.value, it.ruleType) }
                val whitelistedNorms = baseRules
                    .filter { it.type == com.example.data.model.SenderRuleType.WHITELIST }
                    .map { PersianTextNormalizer.normalizeSender(it.value) }
                    .toSet()
                val disabledBlacklistNorms = allDbRules
                    .filter { !it.isEnabled && it.ruleType == com.example.data.model.SenderRuleType.BLACKLIST }
                    .map { PersianTextNormalizer.normalizeSender(it.value).ifBlank { it.normalizedValue } }
                    .toSet()
                val reportedBlacklist = dao.getReportedNormalizedSendersOnce()
                    .asSequence()
                    .map { PersianTextNormalizer.normalizeSender(it).ifBlank { it } }
                    .filter { it.isNotBlank() && it !in whitelistedNorms && it !in disabledBlacklistNorms }
                    .distinct()
                    .map { UserRuleInput(it, com.example.data.model.SenderRuleType.BLACKLIST) }
                    .toList()
                val rules = baseRules + reportedBlacklist
                // قواعد یک بار کامپایل می‌شوند و بین همه پیامک‌های همین دریافت مشترک است
                // (قبلاً به‌ازای هر پیام دوباره کامپایل می‌شد — با لیست سیاه ابری بزرگ،
                // اتلاف CPU محسوس و عامل کندی پردازش دسته‌ای پیامک‌ها بود)
                val compiledRulesContext = IranianSmsClassifier.compileContext(rules)
                val contactsResolver = ContactsResolver(appContext)
                val deviceSmsReader = DeviceSmsReader(appContext)
                val geminiClient = GeminiClassifierClient()
                val (incomingSimSlot, incomingCarrierFa) = SimCardHelper.resolveIncomingSimInfo(appContext, intent)

                for ((sender, bodyBuilder) in grouped) {
                    val body = bodyBuilder.toString().trim()
                    if (body.isBlank()) continue

                    val contactName = contactsResolver.lookupContactName(sender)
                    val isContact = !contactName.isNullOrBlank()

                    var analysis = IranianSmsClassifier.classifyWithContext(
                        context = compiledRulesContext,
                        sender = sender,
                        body = body,
                        strictness = prefs.strictness,
                        isContact = isContact,
                        whiteQuarantineBulkEnabled = prefs.whiteQuarantineBulkEnabled,
                        learnedSenderScores = prefs.learnedSenderScores,
                        learnedTokenScores = prefs.learnedTokenScores,
                        cloudCategoryPrefixes = prefs.cloudCategoryPrefixes
                    )

                    if (analysis.needsAiReview && prefs.hasGeminiKey && prefs.aiAutoReviewEnabled) {
                        // فراخوانی هوش مصنوعی داخل پنجره محدود گیرنده انجام می‌شود:
                        // حداکثر ۶ ثانیه و فقط اگر از بودجه ۸.۵ ثانیه‌ای گیرنده زمان مانده باشد.
                        // با اینترنت کند، تحلیل تایمی به‌صورت آفلاین ذخیره (needsAiReview)
                        // و در همگام‌سازی بعدی به‌صورت گروهی توسط هوش مصنوعی بازبینی می‌شود —
                        // اعلان پیامک هرگز معطل نمی‌ماند و ANR رخ نمی‌دهد.
                        val aiBudgetMs = (receiverDeadlineElapsed - SystemClock.elapsedRealtime())
                            .coerceAtMost(AI_CALL_BUDGET_MS)
                        val aiRes = if (aiBudgetMs >= AI_MIN_REMAINING_MS) {
                            withTimeoutOrNull(aiBudgetMs) {
                                geminiClient.classifySms(
                                    apiKey = prefs.geminiApiKey,
                                    model = prefs.geminiModel,
                                    sender = sender,
                                    body = body,
                                    isContact = isContact
                                )
                            }
                        } else {
                            null
                        }
                        if (aiRes is GeminiResult.Success) {
                            val verdict = aiRes.data
                            var category = if (verdict.isAd) SmsCategory.AD_SPAM else SmsCategory.fromNameOrDefault(verdict.category)
                            var finalIsAd = verdict.isAd || category == SmsCategory.AD_SPAM
                            val detectedBill = analysis.billTypeFa ?: IranianEntityMetadata.detectBillTypeFa(sender, body)
                            if (finalIsAd && detectedBill != null && !body.contains("لغو")) {
                                finalIsAd = false
                                category = SmsCategory.BILLS
                            }
                            if (category == SmsCategory.BANK_IMPORTANT) {
                                val isOfficialBank = IranianEntityMetadata.isOfficialBankSender(sender)
                                val bankNameCandidate = IranianEntityMetadata.detectBankNameFa(sender, body, isContact)
                                val normCorpus = PersianTextNormalizer.normalize(body).lowercase()
                                val nonBankContext = !isOfficialBank && IranianEntityMetadata.hasNonBankOfficialBodyContext(normCorpus)
                                if (isContact ||
                                    IranianEntityMetadata.isPersonalMobileSender(sender) ||
                                    IranianEntityMetadata.isKnownNonBankOfficialSender(sender) ||
                                    nonBankContext ||
                                    (!isOfficialBank && bankNameCandidate == null)
                                ) {
                                    category = if (isContact || IranianEntityMetadata.isPersonalMobileSender(sender)) {
                                        SmsCategory.PERSONAL
                                    } else {
                                        SmsCategory.SERVICE_BILL
                                    }
                                }
                            }
                            val bankName = if (!finalIsAd &&
                                (category == SmsCategory.BANK_IMPORTANT || IranianEntityMetadata.isOfficialBankSender(sender))
                            ) {
                                analysis.bankNameFa ?: IranianEntityMetadata.detectBankNameFa(sender, body, isContact)
                            } else {
                                null
                            }
                            analysis = analysis.copy(
                                isAd = finalIsAd,
                                category = category,
                                confidence = verdict.confidence,
                                source = ClassificationSource.GEMINI_AI,
                                reasonFa = verdict.reasonFa,
                                needsAiReview = false,
                                extractedOtp = if (finalIsAd) null else analysis.extractedOtp,
                                bankNameFa = bankName,
                                billTypeFa = if (category == SmsCategory.BILLS && !finalIsAd) detectedBill else null
                            )
                        }
                    }

                    // Apply user privacy/security preferences
                    if (isContact && prefs.alwaysTrustContacts && analysis.isAd &&
                        analysis.source != ClassificationSource.USER_RULE &&
                        analysis.source != ClassificationSource.CLOUD_RULE
                    ) {
                        analysis = analysis.copy(
                            isAd = false,
                            category = SmsCategory.PERSONAL,
                            reasonFa = "مخاطب ذخیره‌شده در گوشی (حالت اعتماد به مخاطبین فعال است)",
                            needsAiReview = false
                        )
                    } else if (!isContact && prefs.blockLinksFromUnknown && !analysis.isAd &&
                        analysis.category == SmsCategory.PERSONAL &&
                        SecurityLockHelper.extractLinksOnly(body).isNotEmpty()
                    ) {
                        analysis = analysis.copy(
                            isAd = true,
                            category = SmsCategory.AD_SPAM,
                            confidence = 88,
                            reasonFa = "مسدودشده به دلیل وجود لینک از شماره ناشناس (سپر لینک‌های ناشناس)",
                            extractedOtp = null,
                            needsAiReview = false
                        )
                    }

                    if (isContact && !analysis.isAd && analysis.category == SmsCategory.SERVICE_BILL &&
                        analysis.source != ClassificationSource.CLOUD_RULE
                    ) {
                        analysis = analysis.copy(
                            category = SmsCategory.PERSONAL,
                            reasonFa = "مخاطب ذخیره‌شده در گوشی (نمایش در بخش مخاطب‌ها)"
                        )
                    }

                    if (!analysis.isAd && !analysis.isSuspicious &&
                        analysis.source != ClassificationSource.USER_RULE &&
                        analysis.source != ClassificationSource.CLOUD_RULE
                    ) {
                        val cloudSuspiciousReason = IranianSmsClassifier.matchesCloudSuspiciousRules(
                            sender = sender,
                            normalizedSender = PersianTextNormalizer.normalizeSender(sender).ifBlank { sender },
                            body = body,
                            isContact = isContact,
                            cloudSuspiciousSenders = prefs.cloudSuspiciousSenders,
                            cloudSuspiciousPrefixes = prefs.cloudSuspiciousPrefixes,
                            cloudSuspiciousKeywords = prefs.cloudSuspiciousKeywords
                        )
                        if (cloudSuspiciousReason != null) {
                            analysis = analysis.copy(
                                isSuspicious = true,
                                scamWarningFa = cloudSuspiciousReason
                            )
                        }
                    }

                    val normSender = PersianTextNormalizer.normalizeSender(sender).ifBlank { sender }
                    val tabOverride = prefs.senderTabOverrides[normSender]
                    val resolvedIsAdForDelivery = when (tabOverride) {
                        MoveThreadTarget.AD_SPAM -> true
                        null -> analysis.isAd
                        else -> false
                    }
                    val resolvedCategoryForDelivery = when (tabOverride) {
                        MoveThreadTarget.CONTACTS, MoveThreadTarget.NON_CONTACTS, MoveThreadTarget.SUSPICIOUS -> SmsCategory.PERSONAL
                        MoveThreadTarget.BANK_IMPORTANT -> SmsCategory.BANK_IMPORTANT
                        MoveThreadTarget.OTP_SECURITY -> SmsCategory.OTP_SECURITY
                        MoveThreadTarget.BILLS -> SmsCategory.BILLS
                        MoveThreadTarget.SERVICE_BILL -> SmsCategory.SERVICE_BILL
                        MoveThreadTarget.AD_SPAM -> SmsCategory.AD_SPAM
                        null -> analysis.category
                    }
                    val resolvedIsContactForDelivery = when (tabOverride) {
                        MoveThreadTarget.CONTACTS -> true
                        null -> analysis.forcedIsContact ?: isContact
                        else -> false
                    }
                    val resolvedIsSuspiciousForDelivery = when (tabOverride) {
                        MoveThreadTarget.SUSPICIOUS -> true
                        null -> analysis.isSuspicious
                        else -> false
                    }
                    val resolvedScamWarningForDelivery = when (tabOverride) {
                        MoveThreadTarget.SUSPICIOUS -> "علامت‌گذاری‌شده به عنوان مشکوک و هشدار توسط شما"
                        null -> analysis.scamWarningFa
                        else -> null
                    }
                    val isDndQuiet = isVipActive && prefs.dndEnabled && SecurityLockHelper.isWithinDndQuietHours(
                        nowMillis = System.currentTimeMillis(),
                        startHour = prefs.dndStartHour,
                        startMinute = prefs.dndStartMinute,
                        endHour = prefs.dndEndHour,
                        endMinute = prefs.dndEndMinute
                    )
                    val otpDecision = OtpNotificationPolicy.evaluate(
                        sender = sender,
                        normalizedSender = normSender,
                        body = body,
                        isContact = resolvedIsContactForDelivery,
                        isAd = resolvedIsAdForDelivery,
                        category = resolvedCategoryForDelivery,
                        existingExtractedOtp = if (tabOverride == null) analysis.extractedOtp else null,
                        isSuspicious = resolvedIsSuspiciousForDelivery,
                        scamWarningFa = resolvedScamWarningForDelivery,
                        alwaysShowOtpNotifications = prefs.alwaysShowOtpNotifications,
                        notifyImportantSms = prefs.notifyImportantSms,
                        isVipActive = isVipActive,
                        isDefaultApp = isDefaultApp,
                        isDndQuiet = isDndQuiet,
                        cloudSuspiciousSenders = prefs.cloudSuspiciousSenders,
                        cloudSuspiciousPrefixes = prefs.cloudSuspiciousPrefixes,
                        cloudSuspiciousKeywords = prefs.cloudSuspiciousKeywords
                    )

                    // If we are Default SMS App, insert into Android's system SMS Inbox so system history stays intact.
                    val markAdAsRead = resolvedIsAdForDelivery &&
                        prefs.autoMarkAdsRead &&
                        isVipActive &&
                        !otpDecision.forceShowOtpOverride
                    val insertedDeviceId = if (isDefaultApp) {
                        deviceSmsReader.insertIncomingSmsToSystem(
                            sender = sender,
                            body = body,
                            timestamp = latestTimestamp,
                            markAsRead = markAdAsRead
                        )
                    } else null

                    val entityId = if (insertedDeviceId != null) {
                        "dev_$insertedDeviceId"
                    } else {
                        "live_${latestTimestamp}_${sender.hashCode()}"
                    }

                    val entity = if (tabOverride != null) {
                        val base = SmsEntity(
                            id = entityId,
                            deviceSmsId = insertedDeviceId,
                            sender = sender,
                            normalizedSender = normSender,
                            contactName = contactName,
                            isContact = isContact,
                            body = body,
                            timestamp = latestTimestamp,
                            isAd = false,
                            categoryName = SmsCategory.PERSONAL.name,
                            confidence = 100,
                            adScore = 0,
                            sourceName = ClassificationSource.USER_RULE.name,
                            triggersJoined = "",
                            reasonFa = "",
                            extractedOtp = otpDecision.persistedExtractedOtp,
                            needsAiReview = false,
                            userCorrected = true,
                            isRead = false,
                            isOutgoing = false,
                            simSlot = incomingSimSlot,
                            carrierNameFa = incomingCarrierFa,
                            isUrgent = analysis.isUrgent,
                            urgencyReasonFa = analysis.urgencyReasonFa
                        )
                        val overridden = when (tabOverride) {
                            MoveThreadTarget.CONTACTS -> base.copy(
                                categoryName = SmsCategory.PERSONAL.name,
                                isContact = true,
                                reasonFa = "انتقال خودکار طبق انتخاب شما (مخاطب‌ها)"
                            )
                            MoveThreadTarget.NON_CONTACTS -> base.copy(
                                categoryName = SmsCategory.PERSONAL.name,
                                isContact = false,
                                reasonFa = "انتقال خودکار طبق انتخاب شما (غیرمخاطب)"
                            )
                            MoveThreadTarget.BANK_IMPORTANT -> base.copy(
                                categoryName = SmsCategory.BANK_IMPORTANT.name,
                                isContact = false,
                                bankNameFa = IranianEntityMetadata.detectBankNameFa(sender, body, false),
                                reasonFa = "انتقال خودکار طبق انتخاب شما (بانکی)"
                            )
                            MoveThreadTarget.OTP_SECURITY -> base.copy(
                                categoryName = SmsCategory.OTP_SECURITY.name,
                                isContact = false,
                                reasonFa = "انتقال خودکار طبق انتخاب شما (کد تایید)"
                            )
                            MoveThreadTarget.BILLS -> base.copy(
                                categoryName = SmsCategory.BILLS.name,
                                isContact = false,
                                billTypeFa = IranianEntityMetadata.detectBillTypeFa(sender, body),
                                reasonFa = "انتقال خودکار طبق انتخاب شما (قبوض)"
                            )
                            MoveThreadTarget.SERVICE_BILL -> base.copy(
                                categoryName = SmsCategory.SERVICE_BILL.name,
                                isContact = false,
                                reasonFa = "انتقال خودکار طبق انتخاب شما (خدماتی)"
                            )
                            MoveThreadTarget.SUSPICIOUS -> base.copy(
                                isContact = false,
                                isSuspicious = true,
                                scamWarningFa = "علامت‌گذاری‌شده به عنوان مشکوک و هشدار توسط شما",
                                reasonFa = "انتقال خودکار طبق انتخاب شما (مشکوک)"
                            )
                            MoveThreadTarget.AD_SPAM -> base.copy(
                                isAd = true,
                                categoryName = SmsCategory.AD_SPAM.name,
                                isContact = false,
                                extractedOtp = otpDecision.persistedExtractedOtp,
                                isRead = markAdAsRead,
                                isUrgent = false,
                                urgencyReasonFa = null,
                                reasonFa = "انتقال خودکار طبق انتخاب شما (تبلیغات)",
                                adMarkedAt = latestTimestamp
                            )
                        }
                        overridden
                    } else {
                        val effectiveIsContact = analysis.forcedIsContact ?: isContact
                        SmsEntity(
                            id = entityId,
                            deviceSmsId = insertedDeviceId,
                            sender = sender,
                            normalizedSender = normSender,
                            contactName = contactName,
                            isContact = effectiveIsContact,
                            body = body,
                            timestamp = latestTimestamp,
                            isAd = analysis.isAd,
                            categoryName = analysis.category.name,
                            confidence = analysis.confidence,
                            adScore = analysis.adScore,
                            sourceName = analysis.source.name,
                            triggersJoined = analysis.triggers.joinToString("||"),
                            reasonFa = analysis.reasonFa,
                            extractedOtp = otpDecision.persistedExtractedOtp,
                            needsAiReview = analysis.needsAiReview && !effectiveIsContact,
                            userCorrected = false,
                            isRead = markAdAsRead,
                            isOutgoing = false,
                            bankNameFa = analysis.bankNameFa,
                            billTypeFa = analysis.billTypeFa,
                            isSuspicious = analysis.isSuspicious,
                            scamWarningFa = analysis.scamWarningFa,
                            simSlot = incomingSimSlot,
                            carrierNameFa = incomingCarrierFa,
                            isUrgent = analysis.isUrgent,
                            urgencyReasonFa = analysis.urgencyReasonFa,
                            adMarkedAt = if (analysis.isAd) latestTimestamp else null
                        )
                    }
                    dao.upsertMessage(entity)

                    if (entity.isAd && !otpDecision.hasSafeOtp && normSender.length >= 2 && normSender != "ناشناس" && normSender !in whitelistedNorms) {
                        val adKey = "ad|$normSender"
                        if (!detectedAdSenders.containsKey(adKey)) {
                            detectedAdSenders[adKey] = AdSenderBatchItem(
                                sender = sender,
                                normalizedSender = normSender,
                                originalCategory = entity.categoryName,
                                reportReasonFa = "همگام‌سازی خودکار پیام تبلیغاتی دریافتی",
                                reportKind = "ad_spam"
                            )
                        }
                    } else if (entity.isSuspicious && !entity.isAd && normSender.length >= 2 && normSender != "ناشناس" && normSender !in whitelistedNorms) {
                        val suspKey = "susp|$normSender"
                        if (!detectedAdSenders.containsKey(suspKey)) {
                            detectedAdSenders[suspKey] = AdSenderBatchItem(
                                sender = sender,
                                normalizedSender = normSender,
                                originalCategory = "SUSPICIOUS",
                                reportReasonFa = "همگام‌سازی خودکار پیام مشکوک دریافتی",
                                reportKind = "suspicious_fraud"
                            )
                        }
                    }

                    val effectiveIsAd = entity.isAd
                    val effectiveCategory = entity.category
                    val effectiveOtp = otpDecision.notificationOtp
                    val effectiveScamWarning = entity.scamWarningFa
                    val effectiveBank = entity.bankNameFa
                    val effectiveBill = entity.billTypeFa

                    // #4 Auto-Copy OTP & Floating OTP Pill (allowed on ads only when alwaysShowOtpNotifications is ON and not phishing)
                    if (otpDecision.shouldTriggerOtpPillOrAutoCopy && effectiveOtp != null) {
                        if (prefs.autoCopyOtpOnReceive) {
                            OtpFloatingPillManager.copyOtpToClipboard(appContext, effectiveOtp)
                        }
                        if (prefs.autoCopyOtpOnReceive || prefs.floatingOtpOverlayEnabled) {
                            OtpFloatingPillManager.show(
                                senderLabel = contactName ?: entity.bankNameFa ?: sender,
                                otpCode = effectiveOtp,
                                autoCopied = prefs.autoCopyOtpOnReceive
                            )
                        }
                    }

                    // Ads are quarantined silently ONLY for VIP unless a genuine safe OTP override applies.
                    if (otpDecision.shouldCancelAdNotification) {
                        cancelSmsNotification(
                            context = appContext,
                            rawSender = sender,
                            normalizedSender = entity.normalizedSender,
                            displaySender = contactName ?: sender,
                            messageId = entity.id
                        )
                    } else if (otpDecision.shouldPostNotification) {
                        val senderPrivacy = prefs.senderNotificationPrivacy[normSender] ?: SenderPrivacyMode.DEFAULT
                        val hideContent = prefs.appLockEnabled || senderPrivacy == SenderPrivacyMode.HIDE_CONTENT
                        postImportantSmsNotification(
                            context = appContext,
                            messageId = entity.id,
                            rawSender = sender,
                            normalizedSender = entity.normalizedSender,
                            displaySender = contactName ?: sender,
                            body = body,
                            timestamp = latestTimestamp,
                            category = effectiveCategory,
                            extractedOtp = effectiveOtp,
                            scamWarningFa = effectiveScamWarning,
                            bankNameFa = effectiveBank,
                            billTypeFa = effectiveBill,
                            isContact = entity.isContact,
                            silentDelivery = otpDecision.effectiveSilentDelivery,
                            hideContentOnLockScreen = hideContent,
                            fullPrivacyHideEverywhere = (senderPrivacy == SenderPrivacyMode.HIDE_CONTENT)
                        )
                    }

                    // #30 Smart Driving / Meeting Auto-Responder (once per 24h per saved contact)
                    if (isDefaultApp &&
                        prefs.autoResponderEnabled &&
                        entity.isContact &&
                        !effectiveIsAd &&
                        prefs.autoResponderMessage.isNotBlank() &&
                        body.trim() != prefs.autoResponderMessage.trim()
                    ) {
                        val nowMs = System.currentTimeMillis()
                        val lastSent = prefs.autoResponderLastSentMap[normSender] ?: 0L
                        val twentyFourHoursMs = 24L * 60L * 60L * 1000L
                        if (nowMs - lastSent >= twentyFourHoursMs) {
                            val safeRecipient = SecurityLockHelper.sanitizeSmsRecipient(sender)
                            if (safeRecipient.isNotBlank() && safeRecipient.any { it.isDigit() }) {
                                val senderMgr = SmsSenderManager(appContext)
                                val replySim = incomingSimSlot.takeIf { it in 1..2 }
                                    ?: dao.getSenderSimSlot(normSender)?.takeIf { it in 1..2 }
                                    ?: prefs.preferredSimSlot.takeIf { it in 1..2 }
                                    ?: 0
                                val sendRes = senderMgr.sendSms(
                                    destination = safeRecipient,
                                    rawBody = prefs.autoResponderMessage.trim(),
                                    signature = "",
                                    requestDeliveryReport = false,
                                    simSlot = replySim
                                )
                                if (sendRes is SendSmsResult.Sent) {
                                    val sentSysId = deviceSmsReader.insertSentSmsToSystem(
                                        safeRecipient,
                                        sendRes.messageBody,
                                        sendRes.timestamp
                                    )
                                    val carrierLabel = if (replySim in 1..2) {
                                        SimCardHelper.getAvailableSims(appContext)
                                            .firstOrNull { it.slotNumber == replySim }
                                            ?.carrierName
                                            ?.takeIf { it.isNotBlank() && !it.startsWith("سیم‌کارت") }
                                    } else null
                                    dao.upsertMessage(
                                        SmsEntity(
                                            id = sentSysId?.let { "dev_$it" } ?: "auto_${sendRes.timestamp}_${normSender.hashCode()}",
                                            deviceSmsId = sentSysId,
                                            sender = safeRecipient,
                                            normalizedSender = normSender,
                                            contactName = contactName,
                                            isContact = true,
                                            body = sendRes.messageBody,
                                            timestamp = sendRes.timestamp,
                                            isAd = false,
                                            categoryName = SmsCategory.PERSONAL.name,
                                            confidence = 100,
                                            adScore = 0,
                                            sourceName = ClassificationSource.OFFLINE_HEURISTIC.name,
                                            triggersJoined = "",
                                            reasonFa = "پاسخ خودکار حالت جلسه/رانندگی",
                                            extractedOtp = null,
                                            needsAiReview = false,
                                            userCorrected = false,
                                            isRead = true,
                                            isOutgoing = true,
                                            deliveryStatus = "پاسخ خودکار ارسال شد",
                                            simSlot = replySim,
                                            carrierNameFa = carrierLabel
                                        )
                                    )
                                    prefsRepo.recordAutoResponderSent(normSender, nowMs)
                                }
                            }
                        }
                    }
                }
                SepareWidgetProvider.requestUpdate(appContext)
                AdAutoDeleteManager.scheduleNextCleanup(appContext)
                val latestPrefs = prefsRepo.settingsFlow.first()
                if (UnreadTickerNotificationManager.shouldShow(appContext, latestPrefs)) {
                    val unread = dao.getUnreadCleanMessagesOnce(50)
                    UnreadTickerNotificationManager.pickNextAndPost(
                        context = appContext,
                        unreadMessages = unread,
                        settings = latestPrefs,
                        isAppLocked = latestPrefs.appLockEnabled && !UnreadTickerService.isSessionUnlocked,
                        forceAdvance = false
                    )
                    UnreadTickerService.ensureRunningOrFallback(appContext)
                } else {
                    UnreadTickerService.stop(appContext)
                }
            } finally {
                // گیرنده هرگز بیشتر از پنجره مجاز سیستم نگه داشته نمی‌شود؛
                // کارهای شبکه‌ای سنگین (همگام‌سازی بانک اسپم) بعد از آزادشدن ادامه می‌یابند.
                pendingResult.finish()
            }

            // همگام‌سازی فرستندگان تبلیغاتی/مشکوک با سرور — best-effort و خارج از پنجره گیرنده؛
            // اگر اینترنت کند باشد فقط همین همگام‌سازی عقب می‌افتد (در پیام بعدی دوباره تلاش می‌شود)
            // و دریافت/اعلان پیامک‌ها هیچ تاثیری نمی‌پذیرد.
            if (detectedAdSenders.isNotEmpty()) {
                runCatching {
                    val prefs = prefsRepo.settingsFlow.first()
                    val backendClient = SepareBackendClient()
                    if (backendClient.isConfigured()) {
                        val appMarket = com.example.billing.AppMarketHelper.detectAppMarket(appContext)
                        val items = detectedAdSenders.values.filter { item ->
                            if (item.reportKind == "suspicious_fraud") {
                                item.normalizedSender !in prefs.syncedHostSuspiciousSenders
                            } else {
                                item.normalizedSender !in prefs.syncedHostAdSenders
                            }
                        }
                        if (items.isNotEmpty()) {
                            withTimeoutOrNull(20_000L) {
                                for (chunk in items.chunked(50)) {
                                    val syncRes = backendClient.submitSpamSendersBatch(
                                        authToken = prefs.backendAuthToken.takeIf { it.isNotBlank() },
                                        senders = chunk,
                                        deviceHash = EntitlementSecurity.computeDeviceHash(appContext),
                                        appMarket = appMarket
                                    )
                                    if (syncRes.isSuccess) {
                                        val adNorms = chunk.filter { it.reportKind != "suspicious_fraud" }.map { it.normalizedSender }
                                        val suspNorms = chunk.filter { it.reportKind == "suspicious_fraud" }.map { it.normalizedSender }
                                        if (adNorms.isNotEmpty()) prefsRepo.addSyncedHostAdSenders(adNorms)
                                        if (suspNorms.isNotEmpty()) prefsRepo.addSyncedHostSuspiciousSenders(suspNorms)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    companion object {
        /**
         * بودجه کل پردازش داخل گیرنده (goAsync): سیستم حدود ۱۰ ثانیه به BroadcastReceiver
         * فرصت می‌دهد؛ پنجره را با حاشیه امن ۸.۵ ثانیه نگه می‌داریم تا هرگز ANR/
         * Timeout و افت اعلان پیش نیاید — حتی با اینترنت کند.
         * (v1.9.19: این کلاس فقط یک companion object مجاز است — دو شیء همراه باعث
         * خطای کامپایل و Unresolved شدن همه اعضای شیء دوم می‌شد.)
         */
        private const val RECEIVER_BUDGET_MS = 8_500L
        private const val AI_CALL_BUDGET_MS = 6_000L
        private const val AI_MIN_REMAINING_MS = 1_800L

        const val IMPORTANT_CHANNEL_ID = "important_sms_channel_v2"
        private const val SILENT_DND_CHANNEL_ID = "silent_dnd_sms_channel_v1"
        private val notifTimeFormat = ThreadLocal.withInitial { SimpleDateFormat("HH:mm", Locale.US) }

        private data class SmsNotificationVisuals(
            val smallIconRes: Int,
            val badgeIconRes: Int,
            val badgeText: String,
            val badgeBgRes: Int,
            val accentColor: Int,
            val iconBgTint: Int,
            val iconFgTint: Int,
            val badgeTextColor: Int
        )

        private fun resolveNotificationVisuals(
            category: SmsCategory,
            isContact: Boolean,
            extractedOtp: String?,
            scamWarningFa: String?,
            bankNameFa: String?,
            billTypeFa: String?
        ): SmsNotificationVisuals {
            return when {
                scamWarningFa != null -> SmsNotificationVisuals(
                    smallIconRes = R.drawable.ic_notif_warning,
                    badgeIconRes = R.drawable.ic_notif_warning,
                    badgeText = "هشدار امنیتی",
                    badgeBgRes = R.drawable.bg_notif_badge_warning,
                    accentColor = 0xFFC62828.toInt(),
                    iconBgTint = 0xFFFCE8E6.toInt(),
                    iconFgTint = 0xFFB3261E.toInt(),
                    badgeTextColor = 0xFFB3261E.toInt()
                )
                extractedOtp != null || category == SmsCategory.OTP_SECURITY -> SmsNotificationVisuals(
                    smallIconRes = R.drawable.ic_notif_otp,
                    badgeIconRes = R.drawable.ic_notif_otp,
                    badgeText = bankNameFa ?: "کد تایید",
                    badgeBgRes = R.drawable.bg_notif_badge_otp,
                    accentColor = 0xFFB26A00.toInt(),
                    iconBgTint = 0xFFFFF3CD.toInt(),
                    iconFgTint = 0xFF9A5B00.toInt(),
                    badgeTextColor = 0xFF7A4400.toInt()
                )
                isContact -> SmsNotificationVisuals(
                    smallIconRes = R.drawable.ic_notif_contact,
                    badgeIconRes = R.drawable.ic_notif_contact,
                    badgeText = "مخاطب",
                    badgeBgRes = R.drawable.bg_notif_badge_contact,
                    accentColor = 0xFF00695C.toInt(),
                    iconBgTint = 0xFFD8F3EE.toInt(),
                    iconFgTint = 0xFF00695C.toInt(),
                    badgeTextColor = 0xFF00574B.toInt()
                )
                category == SmsCategory.BANK_IMPORTANT -> SmsNotificationVisuals(
                    smallIconRes = R.drawable.ic_notif_bank,
                    badgeIconRes = R.drawable.ic_notif_bank,
                    badgeText = bankNameFa ?: "بانکی",
                    badgeBgRes = R.drawable.bg_notif_badge_bank,
                    accentColor = 0xFF1565C0.toInt(),
                    iconBgTint = 0xFFDCEBFF.toInt(),
                    iconFgTint = 0xFF1565C0.toInt(),
                    badgeTextColor = 0xFF0D47A1.toInt()
                )
                category == SmsCategory.BILLS || category == SmsCategory.SERVICE_BILL -> SmsNotificationVisuals(
                    smallIconRes = R.drawable.ic_notif_bill,
                    badgeIconRes = R.drawable.ic_notif_bill,
                    badgeText = billTypeFa ?: category.shortLabelFa,
                    badgeBgRes = R.drawable.bg_notif_badge_bill,
                    accentColor = 0xFF6A1B9A.toInt(),
                    iconBgTint = 0xFFEFE3F8.toInt(),
                    iconFgTint = 0xFF6A1B9A.toInt(),
                    badgeTextColor = 0xFF4A148C.toInt()
                )
                else -> SmsNotificationVisuals(
                    smallIconRes = R.drawable.ic_notif_sms,
                    badgeIconRes = R.drawable.ic_notif_sms,
                    badgeText = if (category != SmsCategory.PERSONAL) category.shortLabelFa else "پیامک جدید",
                    badgeBgRes = R.drawable.bg_notif_badge_sms,
                    accentColor = 0xFF0061A4.toInt(),
                    iconBgTint = 0xFFE0EEFF.toInt(),
                    iconFgTint = 0xFF0061A4.toInt(),
                    badgeTextColor = 0xFF004C82.toInt()
                )
            }
        }

        private fun formatNotifClockFa(timestamp: Long): String {
            val raw = notifTimeFormat.get()?.format(Date(timestamp)) ?: ""
            val persian = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')
            return buildString(raw.length) {
                for (ch in raw) {
                    if (ch in '0'..'9') append(persian[ch - '0']) else append(ch)
                }
            }
        }

        fun postImportantSmsNotification(
            context: Context,
            messageId: String,
            rawSender: String,
            normalizedSender: String,
            displaySender: String,
            body: String,
            timestamp: Long,
            category: SmsCategory,
            extractedOtp: String?,
            scamWarningFa: String?,
            bankNameFa: String?,
            billTypeFa: String?,
            isContact: Boolean = false,
            silentDelivery: Boolean = false,
            hideContentOnLockScreen: Boolean = false,
            fullPrivacyHideEverywhere: Boolean = false
        ) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                return
            }

            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channelId = if (silentDelivery) SILENT_DND_CHANNEL_ID else IMPORTANT_CHANNEL_ID
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (silentDelivery) {
                    val silentChannel = NotificationChannel(
                        SILENT_DND_CHANNEL_ID,
                        "پیامک‌های بی‌صدا (مزاحم نشوید)",
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        description = "اعلان بی‌صدا برای پیامک‌های غیرVIP در ساعات استراحت"
                        setSound(null, null)
                        enableVibration(false)
                        enableLights(false)
                    }
                    manager.createNotificationChannel(silentChannel)
                } else {
                    val channel = NotificationChannel(
                        IMPORTANT_CHANNEL_ID,
                        "پیامک‌های مهم و شخصی",
                        NotificationManager.IMPORTANCE_HIGH
                    ).apply {
                        description = "اعلان پیامک‌های شخصی، بانکی، قبوض و کد تایید (تبلیغات کاملاً بی‌صدا مسدود می‌شوند)"
                        enableVibration(true)
                        enableLights(true)
                    }
                    manager.createNotificationChannel(channel)
                }
            }

            val notifId = resolveNotificationId(normalizedSender, displaySender)

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(MainActivity.EXTRA_OPEN_SENDER, normalizedSender)
                putExtra(MainActivity.EXTRA_OPEN_ADDRESS, rawSender)
                putExtra(MainActivity.EXTRA_OPEN_MESSAGE_ID, messageId)
            }
            val contentPendingIntent = PendingIntent.getActivity(
                context,
                notifId,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val visuals = resolveNotificationVisuals(
                category = category,
                isContact = isContact,
                extractedOtp = extractedOtp,
                scamWarningFa = scamWarningFa,
                bankNameFa = bankNameFa,
                billTypeFa = billTypeFa
            )

            val bidiFa = BidiFormatter.getInstance(Locale("fa", "IR"))
            val safeSenderRtl = bidiFa.unicodeWrap(IranianEntityMetadata.formatSenderForRtl(displaySender))
            val timeTextFa = formatNotifClockFa(timestamp)

            val fallbackTitle = "\u200F${visuals.badgeText}: $safeSenderRtl"
            val displayBody = when {
                fullPrivacyHideEverywhere -> "پیام جدید دریافت شد (محتوای پیام به درخواست حریم خصوصی مخفی است)"
                else -> bidiFa.unicodeWrap(body.trim())
            }
            val collapsedBody = when {
                fullPrivacyHideEverywhere -> "محتوای پیام مخفی است"
                scamWarningFa != null -> "\u200F${scamWarningFa} • $displayBody"
                extractedOtp != null -> "\u200Fکد تایید: \u2066$extractedOtp\u2069 • $displayBody"
                else -> displayBody
            }

            val pkg = context.packageName
            val collapsedView = RemoteViews(pkg, R.layout.notif_sms_collapsed).apply {
                setImageViewResource(R.id.notif_icon, visuals.badgeIconRes)
                setInt(R.id.notif_icon_bg, "setColorFilter", visuals.iconBgTint)
                setInt(R.id.notif_icon, "setColorFilter", visuals.iconFgTint)
                setTextViewText(R.id.notif_category_badge, visuals.badgeText)
                setInt(R.id.notif_category_badge, "setBackgroundResource", visuals.badgeBgRes)
                setTextColor(R.id.notif_category_badge, visuals.badgeTextColor)
                setTextViewText(R.id.notif_sender, safeSenderRtl)
                setTextViewText(R.id.notif_time, timeTextFa)
                setTextViewText(R.id.notif_body, collapsedBody)
            }

            val expandedView = RemoteViews(pkg, R.layout.notif_sms_expanded).apply {
                setImageViewResource(R.id.notif_icon, visuals.badgeIconRes)
                setInt(R.id.notif_icon_bg, "setColorFilter", visuals.iconBgTint)
                setInt(R.id.notif_icon, "setColorFilter", visuals.iconFgTint)
                setTextViewText(R.id.notif_sender, safeSenderRtl)
                setTextViewText(R.id.notif_time, timeTextFa)
                setTextViewText(R.id.notif_category_badge, visuals.badgeText)
                setInt(R.id.notif_category_badge, "setBackgroundResource", visuals.badgeBgRes)
                setTextColor(R.id.notif_category_badge, visuals.badgeTextColor)

                val metaLabel = when {
                    fullPrivacyHideEverywhere -> "حریم خصوصی فعال"
                    scamWarningFa != null && isContact -> "مخاطب ذخیره شده"
                    scamWarningFa != null -> category.shortLabelFa
                    isContact && category != SmsCategory.PERSONAL -> category.shortLabelFa
                    else -> null
                }
                if (metaLabel != null) {
                    setViewVisibility(R.id.notif_meta_label, View.VISIBLE)
                    setTextViewText(R.id.notif_meta_label, metaLabel)
                } else {
                    setViewVisibility(R.id.notif_meta_label, View.GONE)
                }

                if (!fullPrivacyHideEverywhere && scamWarningFa != null) {
                    setViewVisibility(R.id.notif_warning_box, View.VISIBLE)
                    setInt(R.id.notif_warning_icon, "setColorFilter", 0xFFB3261E.toInt())
                    setTextViewText(R.id.notif_warning_text, bidiFa.unicodeWrap(scamWarningFa))
                } else {
                    setViewVisibility(R.id.notif_warning_box, View.GONE)
                }

                if (!fullPrivacyHideEverywhere && extractedOtp != null) {
                    setViewVisibility(R.id.notif_otp_box, View.VISIBLE)
                    setInt(R.id.notif_otp_icon, "setColorFilter", 0xFF8C5000.toInt())
                    setTextViewText(R.id.notif_otp_text, "\u200Fکد تایید: \u2066$extractedOtp\u2069")
                } else {
                    setViewVisibility(R.id.notif_otp_box, View.GONE)
                }

                setTextViewText(R.id.notif_body, displayBody)
            }

            val notifExtras = Bundle().apply {
                putString(MainActivity.EXTRA_OPEN_SENDER, normalizedSender)
                putString(MainActivity.EXTRA_OPEN_ADDRESS, rawSender)
                putString(MainActivity.EXTRA_OPEN_MESSAGE_ID, messageId)
            }
            val builder = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(visuals.smallIconRes)
                .setColor(visuals.accentColor)
                .setContentTitle(fallbackTitle)
                .setContentText(collapsedBody)
                .setWhen(timestamp)
                .setShowWhen(true)
                .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setPriority(if (silentDelivery) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(contentPendingIntent)
                .addExtras(notifExtras)
                .setStyle(NotificationCompat.DecoratedCustomViewStyle())
                .setCustomContentView(collapsedView)
                .setCustomBigContentView(expandedView)

            if (silentDelivery) {
                builder.setSilent(true)
            } else {
                builder.setDefaults(NotificationCompat.DEFAULT_ALL)
            }

            if (hideContentOnLockScreen) {
                val publicReplacement = NotificationCompat.Builder(context, channelId)
                    .setSmallIcon(visuals.smallIconRes)
                    .setColor(visuals.accentColor)
                    .setContentTitle("AMessage")
                    .setContentText("یک پیام جدید دارید")
                    .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                    .setContentIntent(contentPendingIntent)
                    .build()
                builder
                    .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                    .setPublicVersion(publicReplacement)
            }

            val wearableExtender = NotificationCompat.WearableExtender()

            // Action 1: Copy OTP immediately from notification if detected and not privacy-hidden
            if (extractedOtp != null && !fullPrivacyHideEverywhere) {
                val copyIntent = Intent(context, SmsNotificationActionReceiver::class.java).apply {
                    setPackage(pkg)
                    action = SmsNotificationActionReceiver.ACTION_COPY_OTP
                    putExtra(SmsNotificationActionReceiver.EXTRA_NOTIFICATION_ID, notifId)
                    putExtra(SmsNotificationActionReceiver.EXTRA_OTP_CODE, extractedOtp)
                }
                val copyPending = PendingIntent.getBroadcast(
                    context,
                    notifId + 1,
                    copyIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val copyAction = NotificationCompat.Action.Builder(
                    android.R.drawable.ic_menu_edit,
                    "کپی کد $extractedOtp",
                    copyPending
                ).build()
                builder.addAction(copyAction)
                wearableExtender.addAction(copyAction)
            }

            // Action 2: Mark as Read
            val readIntent = Intent(context, SmsNotificationActionReceiver::class.java).apply {
                setPackage(pkg)
                action = SmsNotificationActionReceiver.ACTION_MARK_READ
                putExtra(SmsNotificationActionReceiver.EXTRA_NOTIFICATION_ID, notifId)
                putExtra(SmsNotificationActionReceiver.EXTRA_NORMALIZED_SENDER, normalizedSender)
                putExtra(SmsNotificationActionReceiver.EXTRA_RAW_SENDER, rawSender)
            }
            val readPending = PendingIntent.getBroadcast(
                context,
                notifId + 2,
                readIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val readAction = NotificationCompat.Action.Builder(
                android.R.drawable.ic_menu_view,
                "خوانده شد",
                readPending
            )
                .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ)
                .setShowsUserInterface(false)
                .build()
            builder.addAction(readAction)
            wearableExtender.addAction(readAction)

            // Action 3: Direct Inline Reply (also compatible with Wear OS smartwatches)
            if (rawSender.any { it.isDigit() }) {
                val remoteInput = androidx.core.app.RemoteInput.Builder(SmsNotificationActionReceiver.KEY_TEXT_REPLY)
                    .setLabel("پاسخ سریع به $displaySender...")
                    .build()
                val replyIntent = Intent(context, SmsNotificationActionReceiver::class.java).apply {
                    setPackage(pkg)
                    action = SmsNotificationActionReceiver.ACTION_INLINE_REPLY
                    putExtra(SmsNotificationActionReceiver.EXTRA_NOTIFICATION_ID, notifId)
                    putExtra(SmsNotificationActionReceiver.EXTRA_NORMALIZED_SENDER, normalizedSender)
                    putExtra(SmsNotificationActionReceiver.EXTRA_RAW_SENDER, rawSender)
                }
                val replyFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                } else {
                    PendingIntent.FLAG_UPDATE_CURRENT
                }
                val replyPending = PendingIntent.getBroadcast(
                    context,
                    notifId + 3,
                    replyIntent,
                    replyFlags
                )
                val replyAction = NotificationCompat.Action.Builder(
                    android.R.drawable.ic_menu_send,
                    "پاسخ",
                    replyPending
                )
                    .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
                    .setShowsUserInterface(false)
                    .addRemoteInput(remoteInput)
                    .build()
                builder.addAction(replyAction)
                wearableExtender.addAction(replyAction)
            }

            // Action 4: Quick Spam / Ad move + host report (shown directly in phone tray when no OTP copy button)
            val moveSpamIntent = Intent(context, SmsNotificationActionReceiver::class.java).apply {
                setPackage(pkg)
                action = SmsNotificationActionReceiver.ACTION_MOVE_SPAM
                putExtra(SmsNotificationActionReceiver.EXTRA_NOTIFICATION_ID, notifId)
                putExtra(SmsNotificationActionReceiver.EXTRA_NORMALIZED_SENDER, normalizedSender)
                putExtra(SmsNotificationActionReceiver.EXTRA_RAW_SENDER, rawSender)
                putExtra(SmsNotificationActionReceiver.EXTRA_MESSAGE_ID, messageId)
            }
            val moveSpamPending = PendingIntent.getBroadcast(
                context,
                notifId + 4,
                moveSpamIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val moveSpamAction = NotificationCompat.Action.Builder(
                android.R.drawable.ic_delete,
                "اسپم / تبلیغ",
                moveSpamPending
            )
                .setShowsUserInterface(false)
                .build()
            if (extractedOtp == null || fullPrivacyHideEverywhere) {
                builder.addAction(moveSpamAction)
            }
            wearableExtender.addAction(moveSpamAction)
            builder.extend(wearableExtender)

            NotificationManagerCompat.from(context).notify(notifId, builder.build())
        }

        fun resolveNotificationId(normalizedSender: String, displaySender: String): Int {
            val rawHash = (normalizedSender.ifBlank { displaySender }).hashCode()
            return if (rawHash == 0) 7001 else rawHash
        }

        fun cancelSmsNotification(
            context: Context,
            rawSender: String,
            normalizedSender: String,
            displaySender: String? = null,
            messageId: String? = null
        ) {
            val compat = NotificationManagerCompat.from(context)
            val notifManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            val normFromRaw = PersianTextNormalizer.normalizeSender(rawSender)
            val candidateKeys = LinkedHashSet<String>()
            if (normalizedSender.isNotBlank()) candidateKeys.add(normalizedSender)
            if (normFromRaw.isNotBlank()) candidateKeys.add(normFromRaw)
            if (rawSender.isNotBlank()) candidateKeys.add(rawSender)
            if (!displaySender.isNullOrBlank()) candidateKeys.add(displaySender)

            val candidateIds = LinkedHashSet<Int>()
            for (key in candidateKeys) {
                val h = key.hashCode()
                if (h != 0) candidateIds.add(h)
            }
            if (normalizedSender.isBlank() && displaySender.isNullOrBlank()) {
                candidateIds.add(7001)
            }
            for (id in candidateIds) {
                runCatching { compat.cancel(id) }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && notifManager != null) {
                runCatching {
                    val active = notifManager.activeNotifications ?: return@runCatching
                    for (sbn in active) {
                        if (sbn.id == UnreadTickerNotificationManager.UNREAD_TICKER_NOTIFICATION_ID) continue
                        val extras = sbn.notification?.extras ?: continue
                        val extraMsgId = extras.getString(MainActivity.EXTRA_OPEN_MESSAGE_ID)
                        val extraSender = extras.getString(MainActivity.EXTRA_OPEN_SENDER)
                        val extraAddr = extras.getString(MainActivity.EXTRA_OPEN_ADDRESS)
                        val matchesMsg = !messageId.isNullOrBlank() && extraMsgId == messageId
                        val matchesSender = (!extraSender.isNullOrBlank() && extraSender in candidateKeys) ||
                            (!extraAddr.isNullOrBlank() && extraAddr in candidateKeys)
                        if (matchesMsg || matchesSender) {
                            compat.cancel(sbn.tag, sbn.id)
                        }
                    }
                }
            }
        }

        fun cancelSmsNotificationsForMessages(
            context: Context,
            messages: Collection<SmsEntity>
        ) {
            if (messages.isEmpty()) return
            val compat = NotificationManagerCompat.from(context)
            val notifManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            val candidateIds = LinkedHashSet<Int>()
            val candidateKeys = LinkedHashSet<String>()
            val messageIds = LinkedHashSet<String>()

            for (msg in messages) {
                if (msg.id.isNotBlank()) messageIds.add(msg.id)
                val normFromRaw = PersianTextNormalizer.normalizeSender(msg.sender)
                val keys = listOfNotNull(
                    msg.normalizedSender.takeIf { it.isNotBlank() },
                    normFromRaw.takeIf { it.isNotBlank() },
                    msg.sender.takeIf { it.isNotBlank() },
                    msg.contactName?.takeIf { it.isNotBlank() }
                )
                for (key in keys) {
                    candidateKeys.add(key)
                    val h = key.hashCode()
                    if (h != 0) candidateIds.add(h)
                }
            }
            for (id in candidateIds) {
                runCatching { compat.cancel(id) }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && notifManager != null) {
                runCatching {
                    val active = notifManager.activeNotifications ?: return@runCatching
                    for (sbn in active) {
                        if (sbn.id == UnreadTickerNotificationManager.UNREAD_TICKER_NOTIFICATION_ID) continue
                        val extras = sbn.notification?.extras ?: continue
                        val extraMsgId = extras.getString(MainActivity.EXTRA_OPEN_MESSAGE_ID)
                        val extraSender = extras.getString(MainActivity.EXTRA_OPEN_SENDER)
                        val extraAddr = extras.getString(MainActivity.EXTRA_OPEN_ADDRESS)
                        val matchesMsg = !extraMsgId.isNullOrBlank() && extraMsgId in messageIds
                        val matchesSender = (!extraSender.isNullOrBlank() && extraSender in candidateKeys) ||
                            (!extraAddr.isNullOrBlank() && extraAddr in candidateKeys)
                        if (matchesMsg || matchesSender) {
                            compat.cancel(sbn.tag, sbn.id)
                        }
                    }
                }
            }
        }

        fun postReplySentNotification(
            context: Context,
            notifId: Int,
            rawSender: String,
            normalizedSender: String,
            replyText: String
        ) {
            if (notifId == 0) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                return
            }
            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(MainActivity.EXTRA_OPEN_SENDER, normalizedSender)
                putExtra(MainActivity.EXTRA_OPEN_ADDRESS, rawSender)
            }
            val contentPendingIntent = PendingIntent.getActivity(
                context,
                notifId,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            // Replacing the DecoratedCustomViewStyle + RemoteInput notification with a plain, silent
            // confirmation using setRemoteInputHistory immediately stops SystemUI's reply spinner.
            val builder = NotificationCompat.Builder(context, IMPORTANT_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notif_sms)
                .setContentTitle("پاسخ ارسال شد ✓")
                .setContentText(replyText)
                .setStyle(NotificationCompat.BigTextStyle().bigText(replyText))
                .setRemoteInputHistory(arrayOf(replyText))
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setAutoCancel(true)
                .setTimeoutAfter(1600L)
                .setContentIntent(contentPendingIntent)
            runCatching {
                NotificationManagerCompat.from(context).notify(notifId, builder.build())
            }
        }

        fun postReplyFailedNotification(
            context: Context,
            notifId: Int,
            rawSender: String,
            normalizedSender: String,
            errorMessage: String
        ) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                return
            }
            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(MainActivity.EXTRA_OPEN_SENDER, normalizedSender)
                putExtra(MainActivity.EXTRA_OPEN_ADDRESS, rawSender)
            }
            val contentPendingIntent = PendingIntent.getActivity(
                context,
                notifId,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val builder = NotificationCompat.Builder(context, IMPORTANT_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle("پاسخ پیامک ارسال نشد")
                .setContentText(errorMessage)
                .setStyle(NotificationCompat.BigTextStyle().bigText("$errorMessage\nبرای بررسی و ارسال مجدد، لمس کنید."))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(contentPendingIntent)
            NotificationManagerCompat.from(context).notify(notifId, builder.build())
        }
    }
}
