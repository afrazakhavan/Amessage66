package com.example.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.billing.EntitlementSecurity
import com.example.data.local.AppDatabase
import com.example.data.local.SmsEntity
import com.example.data.local.UserPreferencesRepository
import com.example.data.model.ClassificationSource
import com.example.data.model.MoveThreadTarget
import com.example.data.model.SenderPrivacyMode
import com.example.data.model.SenderRuleType
import com.example.data.model.SmsCategory
import com.example.domain.classifier.IranianEntityMetadata
import com.example.domain.classifier.IranianSmsClassifier
import com.example.domain.classifier.PersianTextNormalizer
import com.example.domain.classifier.UserRuleInput
import com.example.security.SecurityLockHelper
import com.example.widget.SepareWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Handles incoming MMS WAP push broadcasts and indexes incoming MMS messages into AppDatabase.
 */
class MmsBroadcastReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != "android.provider.Telephony.WAP_PUSH_DELIVER") return
        val pendingResult = goAsync()
        val appContext = context.applicationContext

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                // Give the telephony provider a moment to persist the MMS PDU
                delay(1500L)
                val reader = DeviceSmsReader(appContext)
                if (!reader.hasReadSmsPermission()) return@launch
                val recentMms = reader.readMmsMessages(limit = 5)
                if (recentMms.isEmpty()) return@launch

                val dao = AppDatabase.getInstance(appContext).smsDao()
                val prefsRepo = UserPreferencesRepository(appContext)
                val prefs = prefsRepo.settingsFlow.first()
                val isVipActive = EntitlementSecurity.isStoredEntitlementVipActive(appContext, prefs)
                val allDbRules = dao.getRulesOnce()
                val baseRules = allDbRules
                    .filter { it.isEnabled }
                    .map { UserRuleInput(it.value, it.ruleType) }
                val whitelistedNorms = baseRules
                    .filter { it.type == SenderRuleType.WHITELIST }
                    .map { PersianTextNormalizer.normalizeSender(it.value) }
                    .toSet()
                val disabledBlacklistNorms = allDbRules
                    .filter { !it.isEnabled && it.ruleType == SenderRuleType.BLACKLIST }
                    .map { PersianTextNormalizer.normalizeSender(it.value).ifBlank { it.normalizedValue } }
                    .toSet()
                val reportedBlacklist = dao.getReportedNormalizedSendersOnce()
                    .asSequence()
                    .map { PersianTextNormalizer.normalizeSender(it).ifBlank { it } }
                    .filter { it.isNotBlank() && it !in whitelistedNorms && it !in disabledBlacklistNorms }
                    .distinct()
                    .map { UserRuleInput(it, SenderRuleType.BLACKLIST) }
                    .toList()
                val compiledRulesContext = IranianSmsClassifier.compileContext(baseRules + reportedBlacklist)
                val contacts = ContactsResolver(appContext)
                val isDefaultApp = DefaultSmsHelper.isDefaultSmsApp(appContext)

                for (mms in recentMms) {
                    if (mms.isOutgoing) continue
                    val entityId = "mms_${mms.deviceSmsId}"
                    if (dao.getMessageById(entityId) != null) continue

                    val contactName = contacts.lookupContactName(mms.sender)
                    val isContact = !contactName.isNullOrBlank()
                    val normSender = PersianTextNormalizer.normalizeSender(mms.sender).ifBlank { mms.sender }
                    var analysis = IranianSmsClassifier.classifyWithContext(
                        context = compiledRulesContext,
                        sender = mms.sender,
                        body = mms.body,
                        strictness = prefs.strictness,
                        isContact = isContact,
                        whiteQuarantineBulkEnabled = prefs.whiteQuarantineBulkEnabled,
                        learnedSenderScores = prefs.learnedSenderScores,
                        learnedTokenScores = prefs.learnedTokenScores,
                        cloudCategoryPrefixes = prefs.cloudCategoryPrefixes
                    )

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
                        SecurityLockHelper.extractLinksOnly(mms.body).isNotEmpty()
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
                            sender = mms.sender,
                            normalizedSender = normSender,
                            body = mms.body,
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

                    val tabOverride = prefs.senderTabOverrides[normSender]
                    val resolvedIsAd = when (tabOverride) {
                        MoveThreadTarget.AD_SPAM -> true
                        null -> analysis.isAd
                        else -> false
                    }
                    val resolvedCategory = when (tabOverride) {
                        MoveThreadTarget.CONTACTS, MoveThreadTarget.NON_CONTACTS, MoveThreadTarget.SUSPICIOUS -> SmsCategory.PERSONAL
                        MoveThreadTarget.BANK_IMPORTANT -> SmsCategory.BANK_IMPORTANT
                        MoveThreadTarget.OTP_SECURITY -> SmsCategory.OTP_SECURITY
                        MoveThreadTarget.BILLS -> SmsCategory.BILLS
                        MoveThreadTarget.SERVICE_BILL -> SmsCategory.SERVICE_BILL
                        MoveThreadTarget.AD_SPAM -> SmsCategory.AD_SPAM
                        null -> analysis.category
                    }
                    val resolvedIsContact = when (tabOverride) {
                        MoveThreadTarget.CONTACTS -> true
                        null -> analysis.forcedIsContact ?: isContact
                        else -> false
                    }
                    val resolvedIsSuspicious = when (tabOverride) {
                        MoveThreadTarget.SUSPICIOUS -> true
                        null -> analysis.isSuspicious
                        else -> false
                    }
                    val resolvedScamWarning = when (tabOverride) {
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
                        sender = mms.sender,
                        normalizedSender = normSender,
                        body = mms.body,
                        isContact = resolvedIsContact,
                        isAd = resolvedIsAd,
                        category = resolvedCategory,
                        existingExtractedOtp = if (tabOverride == null) analysis.extractedOtp else null,
                        isSuspicious = resolvedIsSuspicious,
                        scamWarningFa = resolvedScamWarning,
                        alwaysShowOtpNotifications = prefs.alwaysShowOtpNotifications,
                        notifyImportantSms = prefs.notifyImportantSms,
                        isVipActive = isVipActive,
                        isDefaultApp = isDefaultApp,
                        isDndQuiet = isDndQuiet,
                        cloudSuspiciousSenders = prefs.cloudSuspiciousSenders,
                        cloudSuspiciousPrefixes = prefs.cloudSuspiciousPrefixes,
                        cloudSuspiciousKeywords = prefs.cloudSuspiciousKeywords
                    )

                    val markAdAsRead = resolvedIsAd && prefs.autoMarkAdsRead && isVipActive && !otpDecision.forceShowOtpOverride
                    val entity = if (tabOverride != null) {
                        val overrideIsAd = tabOverride == MoveThreadTarget.AD_SPAM
                        val base = SmsEntity(
                            id = entityId,
                            deviceSmsId = mms.deviceSmsId,
                            sender = mms.sender,
                            normalizedSender = normSender,
                            contactName = contactName,
                            isContact = isContact,
                            body = mms.body,
                            timestamp = mms.timestamp,
                            isAd = overrideIsAd,
                            categoryName = if (overrideIsAd) SmsCategory.AD_SPAM.name else SmsCategory.PERSONAL.name,
                            confidence = 100,
                            adScore = if (overrideIsAd) 98 else 0,
                            sourceName = ClassificationSource.USER_RULE.name,
                            triggersJoined = "",
                            reasonFa = "",
                            extractedOtp = otpDecision.persistedExtractedOtp,
                            needsAiReview = false,
                            userCorrected = true,
                            isRead = mms.isRead || markAdAsRead,
                            isOutgoing = false,
                            isMms = true,
                            mmsSubject = mms.mmsSubject,
                            attachmentUri = mms.attachmentUri,
                            attachmentMimeType = mms.attachmentMimeType,
                            attachmentName = mms.attachmentName,
                            isUrgent = if (overrideIsAd) false else analysis.isUrgent,
                            urgencyReasonFa = if (overrideIsAd) null else analysis.urgencyReasonFa,
                            adMarkedAt = if (overrideIsAd) mms.timestamp else null
                        )
                        when (tabOverride) {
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
                                bankNameFa = IranianEntityMetadata.detectBankNameFa(mms.sender, mms.body, false),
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
                                billTypeFa = IranianEntityMetadata.detectBillTypeFa(mms.sender, mms.body),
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
                                isContact = false,
                                reasonFa = "انتقال خودکار طبق انتخاب شما (تبلیغات)"
                            )
                        }
                    } else {
                        val effectiveIsContact = analysis.forcedIsContact ?: isContact
                        SmsEntity(
                            id = entityId,
                            deviceSmsId = mms.deviceSmsId,
                            sender = mms.sender,
                            normalizedSender = normSender,
                            contactName = contactName,
                            isContact = effectiveIsContact,
                            body = mms.body,
                            timestamp = mms.timestamp,
                            isAd = analysis.isAd,
                            categoryName = if (analysis.isAd) SmsCategory.AD_SPAM.name else analysis.category.name,
                            confidence = analysis.confidence,
                            adScore = analysis.adScore,
                            sourceName = analysis.source.name,
                            triggersJoined = analysis.triggers.joinToString("||"),
                            reasonFa = analysis.reasonFa,
                            extractedOtp = otpDecision.persistedExtractedOtp,
                            needsAiReview = false,
                            userCorrected = false,
                            isRead = mms.isRead || markAdAsRead,
                            isOutgoing = false,
                            bankNameFa = analysis.bankNameFa,
                            billTypeFa = analysis.billTypeFa,
                            isSuspicious = analysis.isSuspicious,
                            scamWarningFa = analysis.scamWarningFa,
                            isMms = true,
                            mmsSubject = mms.mmsSubject,
                            attachmentUri = mms.attachmentUri,
                            attachmentMimeType = mms.attachmentMimeType,
                            attachmentName = mms.attachmentName,
                            isUrgent = if (analysis.isAd) false else analysis.isUrgent,
                            urgencyReasonFa = if (analysis.isAd) null else analysis.urgencyReasonFa,
                            adMarkedAt = if (analysis.isAd) mms.timestamp else null
                        )
                    }
                    dao.upsertMessage(entity)

                    val effectiveOtp = otpDecision.notificationOtp
                    if (otpDecision.shouldTriggerOtpPillOrAutoCopy && effectiveOtp != null) {
                        if (prefs.autoCopyOtpOnReceive) {
                            OtpFloatingPillManager.copyOtpToClipboard(appContext, effectiveOtp)
                        }
                        if (prefs.autoCopyOtpOnReceive || prefs.floatingOtpOverlayEnabled) {
                            OtpFloatingPillManager.show(
                                senderLabel = contactName ?: entity.bankNameFa ?: entity.sender,
                                otpCode = effectiveOtp,
                                autoCopied = prefs.autoCopyOtpOnReceive
                            )
                        }
                    }

                    if (otpDecision.shouldCancelAdNotification) {
                        SmsBroadcastReceiver.cancelSmsNotification(
                            context = appContext,
                            rawSender = entity.sender,
                            normalizedSender = entity.normalizedSender,
                            displaySender = contactName ?: entity.sender,
                            messageId = entity.id
                        )
                    } else if (otpDecision.shouldPostNotification) {
                        val senderPrivacy = prefs.senderNotificationPrivacy[normSender] ?: SenderPrivacyMode.DEFAULT
                        val hideContent = prefs.appLockEnabled || senderPrivacy == SenderPrivacyMode.HIDE_CONTENT
                        SmsBroadcastReceiver.postImportantSmsNotification(
                            context = appContext,
                            messageId = entity.id,
                            rawSender = entity.sender,
                            normalizedSender = entity.normalizedSender,
                            displaySender = contactName ?: entity.sender,
                            body = entity.body,
                            timestamp = entity.timestamp,
                            category = entity.category,
                            extractedOtp = effectiveOtp,
                            scamWarningFa = entity.scamWarningFa,
                            bankNameFa = entity.bankNameFa,
                            billTypeFa = entity.billTypeFa,
                            isContact = entity.isContact,
                            silentDelivery = otpDecision.effectiveSilentDelivery,
                            hideContentOnLockScreen = hideContent,
                            fullPrivacyHideEverywhere = (senderPrivacy == SenderPrivacyMode.HIDE_CONTENT)
                        )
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
                pendingResult.finish()
            }
        }
    }
}
