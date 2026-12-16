package com.example.sms

import com.example.data.model.SmsCategory
import com.example.data.model.UrlSafetyStatus
import com.example.domain.classifier.IranianEntityMetadata
import com.example.domain.classifier.IranianSmsClassifier
import com.example.domain.classifier.PersianTextNormalizer
import com.example.security.SecurityLockHelper

data class OtpNotificationDecision(
    val candidateOtp: String?,
    val isScamOrPhishing: Boolean,
    val hasSafeOtp: Boolean,
    val forceShowOtpOverride: Boolean,
    val persistedExtractedOtp: String?,
    val notificationOtp: String?,
    val shouldCancelAdNotification: Boolean,
    val shouldPostNotification: Boolean,
    val effectiveSilentDelivery: Boolean,
    val shouldTriggerOtpPillOrAutoCopy: Boolean
)

/**
 * Policy deciding whether an incoming SMS/MMS carries a genuine, non-phishing OTP code
 * that must bypass promotional ad suppression and DND quiet-hour silencing when
 * [alwaysShowOtpNotifications] is enabled.
 */
object OtpNotificationPolicy {

    fun evaluate(
        sender: String,
        normalizedSender: String,
        body: String,
        isContact: Boolean,
        isAd: Boolean,
        category: SmsCategory,
        existingExtractedOtp: String?,
        isSuspicious: Boolean,
        scamWarningFa: String?,
        alwaysShowOtpNotifications: Boolean,
        notifyImportantSms: Boolean,
        isVipActive: Boolean,
        isDefaultApp: Boolean,
        isDndQuiet: Boolean,
        cloudSuspiciousSenders: Set<String> = emptySet(),
        cloudSuspiciousPrefixes: Set<String> = emptySet(),
        cloudSuspiciousKeywords: Set<String> = emptySet()
    ): OtpNotificationDecision {
        val candidateOtp = existingExtractedOtp?.takeIf { it.isNotBlank() }
            ?: PersianTextNormalizer.extractOtpCode(PersianTextNormalizer.normalize(body))

        val isScamOrPhishing = isSuspicious ||
            !scamWarningFa.isNullOrBlank() ||
            IranianEntityMetadata.detectScamWarningFa(sender, body, isContact) != null ||
            IranianSmsClassifier.matchesCloudSuspiciousRules(
                sender = sender,
                normalizedSender = normalizedSender,
                body = body,
                isContact = isContact,
                cloudSuspiciousSenders = cloudSuspiciousSenders,
                cloudSuspiciousPrefixes = cloudSuspiciousPrefixes,
                cloudSuspiciousKeywords = cloudSuspiciousKeywords
            ) != null ||
            SecurityLockHelper.extractLinksOnly(body).any { url ->
                val status = SecurityLockHelper.analyzeUrlSafety(url, isContact).status
                status == UrlSafetyStatus.HIGH_RISK_PHISHING ||
                    (!isContact && status == UrlSafetyStatus.SUSPICIOUS_SHORTENER)
            }

        val hasSafeOtp = (candidateOtp != null) && !isScamOrPhishing
        val forceShowOtpOverride = alwaysShowOtpNotifications && hasSafeOtp

        val persistedExtractedOtp = when {
            isScamOrPhishing -> null
            isAd -> if (alwaysShowOtpNotifications) candidateOtp else null
            else -> candidateOtp
        }

        val shouldCancelAdNotification = isAd && isVipActive && !forceShowOtpOverride
        val shouldPostNotification = isDefaultApp &&
            !shouldCancelAdNotification &&
            (notifyImportantSms || forceShowOtpOverride)

        val isPriorityForDnd = isContact ||
            category == SmsCategory.BANK_IMPORTANT ||
            category == SmsCategory.OTP_SECURITY ||
            forceShowOtpOverride
        val effectiveSilentDelivery = isDndQuiet && !isPriorityForDnd

        val shouldTriggerOtpPillOrAutoCopy = hasSafeOtp && (!isAd || alwaysShowOtpNotifications)

        return OtpNotificationDecision(
            candidateOtp = candidateOtp,
            isScamOrPhishing = isScamOrPhishing,
            hasSafeOtp = hasSafeOtp,
            forceShowOtpOverride = forceShowOtpOverride,
            persistedExtractedOtp = persistedExtractedOtp,
            notificationOtp = persistedExtractedOtp,
            shouldCancelAdNotification = shouldCancelAdNotification,
            shouldPostNotification = shouldPostNotification,
            effectiveSilentDelivery = effectiveSilentDelivery,
            shouldTriggerOtpPillOrAutoCopy = shouldTriggerOtpPillOrAutoCopy
        )
    }
}
