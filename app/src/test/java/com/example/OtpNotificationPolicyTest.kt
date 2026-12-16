package com.example

import com.example.data.model.SmsCategory
import com.example.domain.classifier.PersianTextNormalizer
import com.example.sms.OtpNotificationPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OtpNotificationPolicyTest {

    @Test
    fun adClassifiedWebsiteOtp_whenSettingEnabled_showsNotificationAndPillEvenForVipDuringDnd() {
        val body = "کد تایید شما برای ورود: 482910\nلغو۱۱"
        val decision = OtpNotificationPolicy.evaluate(
            sender = "9830005088",
            normalizedSender = "9830005088",
            body = body,
            isContact = false,
            isAd = true,
            category = SmsCategory.AD_SPAM,
            existingExtractedOtp = null,
            isSuspicious = false,
            scamWarningFa = null,
            alwaysShowOtpNotifications = true,
            notifyImportantSms = true,
            isVipActive = true,
            isDefaultApp = true,
            isDndQuiet = true
        )

        assertEquals("482910", decision.candidateOtp)
        assertFalse(decision.isScamOrPhishing)
        assertTrue(decision.hasSafeOtp)
        assertTrue(decision.forceShowOtpOverride)
        assertEquals("482910", decision.persistedExtractedOtp)
        assertEquals("482910", decision.notificationOtp)
        assertFalse(decision.shouldCancelAdNotification)
        assertTrue(decision.shouldPostNotification)
        assertFalse(decision.effectiveSilentDelivery)
        assertTrue(decision.shouldTriggerOtpPillOrAutoCopy)
    }

    @Test
    fun adClassifiedSignupAndWebOtpFormats_extractCorrectOtpCodes() {
        assertEquals(
            "5912",
            PersianTextNormalizer.extractOtpCode(
                PersianTextNormalizer.normalize("کد ثبت نام شما در سایت: 5912\nلغو11")
            )
        )
        assertEquals(
            "482910",
            PersianTextNormalizer.extractOtpCode(
                PersianTextNormalizer.normalize("کد ورود به حساب کاربری\n@digikala.com #482910")
            )
        )
        assertEquals(
            "839201",
            PersianTextNormalizer.extractOtpCode(
                PersianTextNormalizer.normalize("کد اعتبارسنجی: ۸۳۹۲۰۱\nلغو ۱۱")
            )
        )
    }

    @Test
    fun adClassifiedWebsiteOtp_whenSettingDisabled_suppressesNotificationAndPill() {
        val body = "کد تایید ثبت نام: 5912\nلغو۱۱"
        val decision = OtpNotificationPolicy.evaluate(
            sender = "9830005088",
            normalizedSender = "9830005088",
            body = body,
            isContact = false,
            isAd = true,
            category = SmsCategory.AD_SPAM,
            existingExtractedOtp = null,
            isSuspicious = false,
            scamWarningFa = null,
            alwaysShowOtpNotifications = false,
            notifyImportantSms = true,
            isVipActive = true,
            isDefaultApp = true,
            isDndQuiet = false
        )

        assertEquals("5912", decision.candidateOtp)
        assertFalse(decision.isScamOrPhishing)
        assertTrue(decision.hasSafeOtp)
        assertFalse(decision.forceShowOtpOverride)
        assertNull(decision.persistedExtractedOtp)
        assertNull(decision.notificationOtp)
        assertTrue(decision.shouldCancelAdNotification)
        assertFalse(decision.shouldPostNotification)
        assertFalse(decision.shouldTriggerOtpPillOrAutoCopy)
    }

    @Test
    fun phishingOrScamOtp_evenWhenSettingEnabled_neverShowsForcedNotificationOrPill() {
        val phishingBodies = listOf(
            "سامانه ثنا ابلاغیه جدید http://sana-adl.apk کد تایید: 482910",
            "کد تایید ورود: 482910 جهت تکمیل ثبت نام کلیک کنید https://b2n.ir/fakepay",
            "برای احراز هویت شماره کارت و cvv2 خود را وارد کنید کد تایید: 912345"
        )

        for (body in phishingBodies) {
            val decision = OtpNotificationPolicy.evaluate(
                sender = "09121234567",
                normalizedSender = "09121234567",
                body = body,
                isContact = false,
                isAd = true,
                category = SmsCategory.AD_SPAM,
                existingExtractedOtp = null,
                isSuspicious = false,
                scamWarningFa = null,
                alwaysShowOtpNotifications = true,
                notifyImportantSms = true,
                isVipActive = true,
                isDefaultApp = true,
                isDndQuiet = false
            )

            assertTrue("Expected scam/phishing for: $body", decision.isScamOrPhishing)
            assertFalse(decision.hasSafeOtp)
            assertFalse(decision.forceShowOtpOverride)
            assertNull(decision.persistedExtractedOtp)
            assertNull(decision.notificationOtp)
            assertTrue(decision.shouldCancelAdNotification)
            assertFalse(decision.shouldPostNotification)
            assertFalse(decision.shouldTriggerOtpPillOrAutoCopy)
        }
    }

    @Test
    fun cloudSuspiciousRuleMatch_blocksForcedOtpOverride() {
        val decision = OtpNotificationPolicy.evaluate(
            sender = "5000998877",
            normalizedSender = "5000998877",
            body = "کد تایید: 665544",
            isContact = false,
            isAd = true,
            category = SmsCategory.AD_SPAM,
            existingExtractedOtp = null,
            isSuspicious = false,
            scamWarningFa = null,
            alwaysShowOtpNotifications = true,
            notifyImportantSms = true,
            isVipActive = true,
            isDefaultApp = true,
            isDndQuiet = false,
            cloudSuspiciousSenders = setOf("5000998877")
        )

        assertTrue(decision.isScamOrPhishing)
        assertFalse(decision.forceShowOtpOverride)
        assertTrue(decision.shouldCancelAdNotification)
        assertFalse(decision.shouldPostNotification)
        assertFalse(decision.shouldTriggerOtpPillOrAutoCopy)
    }

    @Test
    fun promoDiscountAndTrackingCodes_areNeverExtractedAsOtp() {
        assertNull(
            PersianTextNormalizer.extractOtpCode(
                PersianTextNormalizer.normalize("کد تخفیف ویژه شما: 2540 فقط تا امشب! لغو11")
            )
        )
        assertNull(
            PersianTextNormalizer.extractOtpCode(
                PersianTextNormalizer.normalize("کد رهگیری مرسوله پستی شما: 778899")
            )
        )
    }
}
