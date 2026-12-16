package com.example

import com.example.billing.AccountSessionUiState
import com.example.billing.AppMarketHelper
import com.example.billing.AppNotificationDto
import com.example.billing.BackendBootstrapDto
import com.example.billing.EntitlementSecurity
import com.example.billing.PendingBazaarPurchaseDto
import com.example.billing.SubscriptionPlanDto
import com.example.billing.cloudSpamBankSyncProgressForStage
import com.example.data.remote.BackendApiException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackendModelsAndExceptionTest {

    @Test
    fun backendApiExceptionPreservesHttpAndErrorCode() {
        val ex = BackendApiException(
            httpCode = 403,
            errorCode = "ACCOUNT_BANNED",
            message = "حساب کاربری شما مسدود شده است."
        )
        assertEquals(403, ex.httpCode)
        assertEquals("ACCOUNT_BANNED", ex.errorCode)
        assertEquals("حساب کاربری شما مسدود شده است.", ex.message)
    }

    @Test
    fun bootstrapAndUiStateDefaultsSupportNotificationsAndDecoupledAccountSubscription() {
        val notif = AppNotificationDto(
            id = 15L,
            title = "تخفیف ویژه ۵۰٪",
            body = "فقط تا پایان هفته روی پلن ۳ ماهه تخفیف اختصاصی دارید.",
            notifType = "offer",
            actionText = "مشاهده",
            actionUrl = "https://cafebazaar.ir",
            createdAt = "2026-11-29 10:00:00",
            isRead = false
        )
        val bootstrap = BackendBootstrapDto(
            serverTimeMs = 1_750_000_000_000L,
            authState = "banned",
            authError = "تخلف از قوانین",
            welcomeTrialDays = 7,
            supportEmail = "support@example.com",
            blocklistVersion = 3,
            blocklistHasUpdate = true,
            plans = emptyList(),
            remoteDialog = null,
            entitlement = null,
            notifications = listOf(notif)
        )
        assertEquals("banned", bootstrap.authState)
        assertEquals("تخلف از قوانین", bootstrap.authError)
        assertEquals(1, bootstrap.notifications.size)
        assertFalse(bootstrap.notifications.first().isRead)

        val defaultUi = AccountSessionUiState()
        assertEquals(0, defaultUi.unreadNotificationCount)
        assertTrue(defaultUi.serverNotifications.isEmpty())
        assertNull(defaultUi.accountBlockedMessage)
        assertNull(defaultUi.accountErrorMessage)
        assertNull(defaultUi.subscriptionErrorMessage)
        assertFalse(defaultUi.isAccountBusy)
        assertFalse(defaultUi.isSubscriptionBusy)
        assertFalse(defaultUi.hasPendingBazaarVerification)
    }

    @Test
    fun appMarketHelperDetectsBazaarMyketAndDirectCleanly() {
        assertEquals(AppMarketHelper.MARKET_MYKET, AppMarketHelper.fromInstallerPackage("ir.mservices.market"))
        assertEquals(AppMarketHelper.MARKET_BAZAAR, AppMarketHelper.fromInstallerPackage("com.farsitel.bazaar"))
        assertNull(AppMarketHelper.fromInstallerPackage("com.android.vending"))
        assertEquals(AppMarketHelper.MARKET_MYKET, AppMarketHelper.normalizeMarket("MYKET"))
        assertEquals(AppMarketHelper.MARKET_DIRECT, AppMarketHelper.normalizeMarket("direct"))
        assertEquals(AppMarketHelper.MARKET_BAZAAR, AppMarketHelper.normalizeMarket("unknown"))
        assertEquals("مایکت", AppMarketHelper.marketLabelFa("myket"))
        assertEquals("کافه‌بازار", AppMarketHelper.marketLabelFa("bazaar"))
    }

    @Test
    fun pendingBazaarPurchaseRoundTripsThroughMoshiCache() {
        val pending = PendingBazaarPurchaseDto(
            planCode = "sub_3m",
            bazaarSku = "separe_vip_3m",
            purchaseToken = "tok_bazaar_xyz_99",
            orderId = "ord_12345",
            developerPayload = "d=devhash&p=sub_3m",
            createdAtMs = 1_750_000_123_000L
        )
        val json = EntitlementSecurity.encodePendingPurchase(pending)
        val decoded = EntitlementSecurity.decodePendingPurchase(json)
        assertEquals(pending, decoded)
    }

    @Test
    fun personalizedPlansRoundTripThroughMoshiCache() {
        val discountedPlan = SubscriptionPlanDto(
            code = "sub_3m",
            titleFa = "اشتراک ۳ ماهه ویژه",
            subtitleFa = "تخفیف اختصاصی کاربر",
            durationDays = 90,
            bazaarSku = "separe_vip_3m",
            basePriceToman = 147_000L,
            discountPercent = 50,
            finalPriceToman = 73_500L,
            badgeText = "۵۰٪ تخفیف اختصاصی",
            features = listOf("همگام‌سازی خودکار"),
            isFeatured = true
        )
        val encoded = EntitlementSecurity.encodePlans(listOf(discountedPlan))
        val decoded = EntitlementSecurity.decodePlans(encoded)
        assertEquals(1, decoded.size)
        assertEquals(50, decoded.first().discountPercent)
        assertEquals(73_500L, decoded.first().finalPriceToman)
        assertEquals("۵۰٪ تخفیف اختصاصی", decoded.first().badgeText)
    }

    @Test
    fun phoneAuthResultPreservesWelcomeTrialMarketAndSignedEntitlement() {
        val trial = com.example.data.remote.WelcomeTrialResult(
            granted = true,
            days = 7,
            reason = null,
            isFirstOnDevice = true
        )
        val entitlement = com.example.billing.SignedEntitlementDto(
            userId = 7L,
            deviceHash = "dev_hash_1",
            tier = "TRIAL",
            isVip = true,
            planCode = "welcome_trial",
            source = "trial",
            autoRenewing = false,
            expiresAtMs = 1_750_604_800_000L,
            remainingDays = 7,
            serverTimeMs = 1_750_000_000_000L,
            offlineGraceHours = 72,
            signature = "sig_abc"
        )
        val user = com.example.billing.AccountUserDto(
            id = 7L,
            email = null,
            phone = "09123456789",
            fullName = "علی رضایی",
            authProvider = "phone",
            isGuest = false,
            appMarket = "myket"
        )
        val login = com.example.data.remote.PhoneAuthResult(
            token = "tok_123",
            user = user,
            devices = emptyList(),
            trial = trial,
            entitlement = entitlement,
            isFirstOnDevice = true,
            deviceAccountsCount = 1
        )
        assertTrue(login.trial?.granted == true)
        assertEquals(7, login.trial?.days)
        assertTrue(login.trial?.isFirstOnDevice == true)
        assertTrue(login.isFirstOnDevice)
        assertEquals(1, login.deviceAccountsCount)
        assertTrue(login.entitlement?.isVip == true)
        assertEquals("trial", login.entitlement?.source)
        assertEquals("tok_123", login.token)
        assertEquals("phone", login.user.authProvider)
        assertEquals("myket", login.user.appMarket)

        val secondPhoneTrial = com.example.data.remote.WelcomeTrialResult(
            granted = false,
            days = 0,
            reason = "device_already_claimed",
            isFirstOnDevice = false
        )
        val secondLogin = com.example.data.remote.PhoneAuthResult(
            token = "tok_456",
            user = user.copy(id = 8L, phone = "09351112233"),
            devices = emptyList(),
            trial = secondPhoneTrial,
            entitlement = null,
            isFirstOnDevice = false,
            deviceAccountsCount = 2
        )
        assertFalse(secondLogin.trial?.granted == true)
        assertEquals("device_already_claimed", secondLogin.trial?.reason)
        assertFalse(secondLogin.isFirstOnDevice)
        assertEquals(2, secondLogin.deviceAccountsCount)
    }

    @Test
    fun defaultSubscriptionPlansFeatureOneYearGoldPlanByDefault() {
        val plans = com.example.billing.DEFAULT_SUBSCRIPTION_PLANS
        val featured = plans.filter { it.isFeatured }
        assertEquals(1, featured.size)
        assertEquals("sub_1y", featured.first().code)
        assertTrue(featured.first().titleFa.contains("طلایی"))
        assertFalse(plans.first { it.code == "sub_3m" }.isFeatured)
    }

    @Test
    fun promoRedeemResultSupportsDiscountPercentWithoutEntitlementAndNotificationsCarryPromoCode() {
        val notif = AppNotificationDto(
            id = 42L,
            title = "کد تخفیف ۵۰٪ ویژه",
            body = "برای استفاده از تخفیف روی دکمه زیر بزنید.",
            notifType = "offer",
            actionText = "رفتن به اشتراک",
            actionUrl = "app://subscription",
            promoCode = "OFF50NOW"
        )
        val dialog = com.example.billing.RemoteDialogDto(
            id = 9L,
            title = "جشنواره VIP",
            body = "کد هدیه را کپی کنید.",
            dialogType = "info",
            isMandatory = false,
            dismissible = true,
            ctaText = "فعال‌سازی",
            ctaUrl = "app://vip",
            promoCode = "GIFT30"
        )
        val discountPlan = SubscriptionPlanDto(
            code = "sub_1y",
            titleFa = "اشتراک ۱ ساله طلایی",
            subtitleFa = "تخفیف اختصاصی",
            durationDays = 365,
            bazaarSku = "separe_vip_1y",
            basePriceToman = 588_000L,
            discountPercent = 50,
            finalPriceToman = 294_000L,
            badgeText = "۵۰٪ تخفیف",
            features = emptyList(),
            isFeatured = true
        )
        val promoRes = com.example.data.remote.PromoRedeemResult(
            codeType = "discount_percent",
            bonusDays = 0,
            discountPercent = 50,
            discountPlanCode = "sub_1y",
            message = "کد تخفیف ۵۰٪ اعمال شد.",
            plans = listOf(discountPlan),
            entitlement = null
        )

        assertEquals("OFF50NOW", notif.promoCode)
        assertEquals("GIFT30", dialog.promoCode)
        assertEquals("discount_percent", promoRes.codeType)
        assertEquals(50, promoRes.discountPercent)
        assertNull(promoRes.entitlement)
        assertEquals(1, promoRes.plans.size)
        assertEquals(294_000L, promoRes.plans.first().finalPriceToman)
    }

    @Test
    fun remoteActionLinkResolverOpensGiftRedeemDialogWithPrefilledCode() {
        // دیالوگ ثبت کد هدیه: کد از پارامتر ?code= خوانده و پیش‌پرشده باز می‌شود
        val resolved = com.example.ui.RemoteActionLinkResolver.resolve("app://gift?code=SPTEST123")
        assertEquals(
            com.example.ui.RemoteActionTarget.OpenGiftRedeem(code = "SPTEST123"),
            resolved
        )
        // بدون کد هم دیالوگ خالی باز شود
        assertEquals(
            com.example.ui.RemoteActionTarget.OpenGiftRedeem(code = null),
            com.example.ui.RemoteActionLinkResolver.resolve("app://gift")
        )
        // کد هدیه پیام ریموت روی لینک بدون پارامتر تزریق می‌شود
        val injected = com.example.ui.RemoteActionLinkResolver.withPromoCode("app://gift", "SPTEST123")
        assertEquals("app://gift?code=SPTEST123", injected)
    }

    @Test
    fun remoteActionLinkResolverMapsAllAppDestinationsAndInjectsPromoCode() {
        val subWithCode = com.example.ui.RemoteActionLinkResolver.withPromoCode("app://subscription", "VIP50")
        assertEquals("app://subscription?code=VIP50", subWithCode)

        val resolvedSub = com.example.ui.RemoteActionLinkResolver.resolve(subWithCode)
        assertEquals(
            com.example.ui.RemoteActionTarget.OpenSecondary(
                route = com.example.ui.AppRoutes.SUBSCRIPTION,
                promoCode = "VIP50"
            ),
            resolvedSub
        )

        // Should preserve existing non-subscription links without injecting code
        assertEquals(
            "app://inbox",
            com.example.ui.RemoteActionLinkResolver.withPromoCode("app://inbox", "VIP50")
        )
        assertEquals(
            com.example.ui.RemoteActionTarget.OpenTab(com.example.ui.AppRoutes.INBOX),
            com.example.ui.RemoteActionLinkResolver.resolve("app://inbox")
        )
        assertEquals(
            com.example.ui.RemoteActionTarget.OpenTab(com.example.ui.AppRoutes.BLOCKED),
            com.example.ui.RemoteActionLinkResolver.resolve("app://blocked")
        )
        assertEquals(
            com.example.ui.RemoteActionTarget.OpenSecondary(com.example.ui.AppRoutes.BACKUP_RESTORE),
            com.example.ui.RemoteActionLinkResolver.resolve("app://backup")
        )
        assertEquals(
            com.example.ui.RemoteActionTarget.OpenSecondary(com.example.ui.AppRoutes.PERSONAL_RULES),
            com.example.ui.RemoteActionLinkResolver.resolve("app://rules")
        )
        assertEquals(
            com.example.ui.RemoteActionTarget.OpenSecondary(com.example.ui.AppRoutes.ABOUT),
            com.example.ui.RemoteActionLinkResolver.resolve("app://about")
        )
        assertEquals(
            com.example.ui.RemoteActionTarget.OpenSecondary(com.example.ui.AppRoutes.PRIVACY_POLICY),
            com.example.ui.RemoteActionLinkResolver.resolve("app://privacy")
        )
        assertEquals(
            com.example.ui.RemoteActionTarget.OpenNotificationsSheet,
            com.example.ui.RemoteActionLinkResolver.resolve("app://notifications")
        )
        assertEquals(
            com.example.ui.RemoteActionTarget.ExternalUrl("https://cafebazaar.ir/app"),
            com.example.ui.RemoteActionLinkResolver.resolve("https://cafebazaar.ir/app")
        )
        assertEquals(
            com.example.ui.RemoteActionTarget.ExternalUrl("myket://details?id=com.example"),
            com.example.ui.RemoteActionLinkResolver.resolve("myket://details?id=com.example")
        )
        assertEquals(
            com.example.ui.RemoteActionTarget.None,
            com.example.ui.RemoteActionLinkResolver.resolve("http://insecure.example.com")
        )
    }

    @Test
    fun guestUserAndFullUpgradeSessionModelsPreserveImmutableGuestCode() {
        val guestUser = com.example.billing.AccountUserDto(
            id = 101L,
            email = null,
            phone = "09123456789",
            fullName = "کاربر مهمان",
            authProvider = "guest",
            isGuest = true,
            guestCode = "GST-AB23-CD45-EF67",
            upgradedAt = null
        )
        assertTrue(guestUser.isGuest)
        assertEquals("guest", guestUser.authProvider)
        assertEquals("GST-AB23-CD45-EF67", guestUser.guestCode)

        val upgradedUser = guestUser.copy(
            email = "user@gmail.com",
            fullName = "کاربر کامل",
            authProvider = "google",
            isGuest = false,
            upgradedAt = "2026-12-02 10:00:00"
        )
        assertFalse(upgradedUser.isGuest)
        assertEquals("google", upgradedUser.authProvider)
        assertEquals("GST-AB23-CD45-EF67", upgradedUser.guestCode)
    }

    @Test
    fun adSenderBatchItemAndSpamReportPreserveSampleBodyWhenProvided() {
        val item = com.example.data.remote.AdSenderBatchItem(
            sender = "+989120001122",
            normalizedSender = "09120001122",
            originalCategory = "AD_SPAM",
            reportReasonFa = "گزارش از بخش پیام‌ها",
            sampleBody = "تخفیف ویژه خرید از فروشگاه امروز فقط تا شب"
        )
        assertEquals("+989120001122", item.sender)
        assertEquals("09120001122", item.normalizedSender)
        assertEquals("ad_spam", item.reportKind)
        assertEquals("تخفیف ویژه خرید از فروشگاه امروز فقط تا شب", item.sampleBody)

        val suspiciousItem = com.example.data.remote.AdSenderBatchItem(
            sender = "09359998877",
            normalizedSender = "09359998877",
            originalCategory = "SUSPICIOUS",
            reportReasonFa = "گزارش سرشماره مشکوک و هشدار",
            reportKind = "suspicious_fraud"
        )
        assertEquals("suspicious_fraud", suspiciousItem.reportKind)
        assertEquals("", suspiciousItem.sampleBody)

        val report = com.example.data.local.SpamReportEntity(
            messageId = "msg_1",
            sender = item.sender,
            normalizedSender = item.normalizedSender,
            sampleBody = item.sampleBody,
            originalCategory = item.originalCategory,
            reportReasonFa = item.reportReasonFa
        )
        assertEquals("تخفیف ویژه خرید از فروشگاه امروز فقط تا شب", report.sampleBody)
    }

    @Test
    fun appNotificationDtoPreservesChannelPrioritySoundBannerStyleAndDismissible() {
        val inApp = AppNotificationDto(
            id = 101L,
            title = "اعلان داخل برنامه",
            body = "متن بنر ویژه",
            notifType = "offer",
            deliveryChannel = "in_app",
            priority = "normal",
            soundEnabled = false,
            bannerStyle = "highlight",
            dismissible = false,
            actionText = "مشاهده",
            actionUrl = "app://subscription",
            promoCode = "SPRING50",
            createdAt = "2026-12-02 12:00:00",
            isRead = false
        )
        val both = AppNotificationDto(
            id = 102L,
            title = "نوتیفیکیشن ترکیبی",
            body = "نمایش همزمان",
            notifType = "info",
            deliveryChannel = "both",
            priority = "high",
            soundEnabled = true,
            bannerStyle = "minimal",
            dismissible = true,
            isRead = true
        )
        val defaultPush = AppNotificationDto(
            id = 103L,
            title = "پیش‌فرض",
            body = "تست مقادیر پیش‌فرض",
            notifType = "info"
        )

        assertEquals("in_app", inApp.deliveryChannel)
        assertEquals("normal", inApp.priority)
        assertFalse(inApp.soundEnabled)
        assertEquals("highlight", inApp.bannerStyle)
        assertFalse(inApp.dismissible)
        assertFalse(inApp.isRead)
        assertEquals("SPRING50", inApp.promoCode)

        assertEquals("both", both.deliveryChannel)
        assertEquals("high", both.priority)
        assertTrue(both.soundEnabled)
        assertEquals("minimal", both.bannerStyle)
        assertTrue(both.dismissible)
        assertTrue(both.isRead)

        assertEquals("both", defaultPush.deliveryChannel)
        assertEquals("high", defaultPush.priority)
        assertTrue(defaultPush.soundEnabled)
        assertEquals("card", defaultPush.bannerStyle)
        assertTrue(defaultPush.dismissible)
    }

    @Test
    fun promoErrorCodesPreserveDistinctBackendMessages() {
        val expired = BackendApiException(410, "PROMO_EXPIRED", "مهلت استفاده از این کد هدیه به پایان رسیده و منقضی شده است.")
        val exhausted = BackendApiException(409, "PROMO_EXHAUSTED", "سقف تعداد استفاده از این کد هدیه به پایان رسیده است.")
        val inactive = BackendApiException(410, "PROMO_INACTIVE", "این کد هدیه غیرفعال شده است.")
        val notFound = BackendApiException(404, "PROMO_NOT_FOUND", "کد هدیه یا تخفیف واردشده نامعتبر است یا وجود ندارد.")

        assertEquals("PROMO_EXPIRED", expired.errorCode)
        assertEquals("PROMO_EXHAUSTED", exhausted.errorCode)
        assertEquals("PROMO_INACTIVE", inactive.errorCode)
        assertEquals("PROMO_NOT_FOUND", notFound.errorCode)
    }

    @Test
    fun spamBankSchedulerUsesADailyIntervalRegardlessOfLegacyServerValue() {
        assertTrue(com.example.sms.SpamBankSyncScheduler.isDueForSync(lastSyncAtMs = 0L, intervalHours = 24, nowMs = 1_000_000L))

        val baseTime = 1_750_000_000_000L
        assertFalse(
            com.example.sms.SpamBankSyncScheduler.isDueForSync(
                lastSyncAtMs = baseTime,
                intervalHours = 6,
                nowMs = baseTime + 23L * 3_600_000L
            )
        )
        assertTrue(
            com.example.sms.SpamBankSyncScheduler.isDueForSync(
                lastSyncAtMs = baseTime,
                intervalHours = 6,
                nowMs = baseTime + 24L * 3_600_000L
            )
        )
        assertFalse(
            com.example.sms.SpamBankSyncScheduler.isDueForSync(
                lastSyncAtMs = baseTime,
                intervalHours = 720,
                nowMs = baseTime + 24L * 3_600_000L - 1L
            )
        )
        assertTrue(
            com.example.sms.SpamBankSyncScheduler.isDueForSync(
                lastSyncAtMs = baseTime,
                intervalHours = 720,
                nowMs = baseTime + 24L * 3_600_000L
            )
        )
        assertTrue(
            com.example.sms.SpamBankSyncScheduler.isDueForSync(
                lastSyncAtMs = baseTime + 60_000L,
                intervalHours = 24,
                nowMs = baseTime
            )
        )
    }

    @Test
    fun cloudSpamSyncProgressTracksVisibleStagesAndUploadBatch() {
        val download = cloudSpamBankSyncProgressForStage("در حال دریافت تازه‌ترین بانک از سرور…")
        val review = cloudSpamBankSyncProgressForStage("در حال بررسی گزارش‌های تبلیغاتی و پیامک‌های مشکوک…")
        val batch = cloudSpamBankSyncProgressForStage("در حال همگام‌سازی سرشماره‌ها (2/4)…")
        val finalize = cloudSpamBankSyncProgressForStage("در حال نهایی‌سازی و ذخیره زمان همگام‌سازی روزانه…")
        val complete = cloudSpamBankSyncProgressForStage("به‌روزرسانی بانک اسپم، تبلیغات و کلاهبرداری کامل شد.")

        assertEquals(0.12f, download, 0.001f)
        assertEquals(0.48f, review, 0.001f)
        assertEquals(0.81f, batch, 0.001f)
        assertEquals(0.96f, finalize, 0.001f)
        assertEquals(1f, complete, 0.001f)
        assertTrue(download < review)
        assertTrue(review < batch)
        assertTrue(batch < finalize)
    }

    @Test
    fun accountUserAndBlocklistModelsCarryDualSimAndSyncInterval() {
        val user = com.example.billing.AccountUserDto(
            id = 55L,
            email = null,
            phone = "09123456789",
            sim1Phone = "09123456789",
            sim2Phone = "09351112233",
            fullName = "سارا احمدی",
            authProvider = "guest",
            isGuest = true,
            guestCode = "GST-2345-6789-ABCD"
        )
        assertEquals("09123456789", user.sim1Phone)
        assertEquals("09351112233", user.sim2Phone)

        val blocklistResult = com.example.data.remote.VipBlocklistFetchResult(
            version = 12,
            upToDate = false,
            rules = emptyList(),
            syncIntervalHours = 12,
            suspiciousSenders = setOf("09120001111"),
            suspiciousPrefixes = setOf("50004"),
            suspiciousKeywords = setOf("بسته اینترنت هدیه")
        )
        assertEquals(12, blocklistResult.syncIntervalHours)
        assertEquals(setOf("09120001111"), blocklistResult.suspiciousSenders)
        assertEquals(setOf("50004"), blocklistResult.suspiciousPrefixes)
        assertEquals(setOf("بسته اینترنت هدیه"), blocklistResult.suspiciousKeywords)
        assertEquals(24, AccountSessionUiState().spamSyncIntervalHours)
    }

    @Test
    fun bazaar403AuthFailureIsNonTerminalAndHidesInternalDetails() {
        val legacy403 = BackendApiException(
            httpCode = 422,
            errorCode = "BAZAAR_INVALID_PURCHASE",
            message = "رسید خرید از سوی کافه‌بازار معتبر شناخته نشد (کد 403)."
        )
        assertTrue(com.example.billing.AccountSubscriptionCoordinator.isBazaarAuthOrConfigFailure(legacy403))
        val formattedLegacy = com.example.billing.AccountSubscriptionCoordinator.formatBazaarVerifyErrorMessage(legacy403)
        assertFalse(formattedLegacy.contains("403"))
        assertFalse(formattedLegacy.contains("پیشخان"))
        assertFalse(formattedLegacy.contains("پنل"))
        assertTrue(formattedLegacy.contains("تلاش مجدد تایید"))

        val modern403 = BackendApiException(
            httpCode = 422,
            errorCode = "BAZAAR_FORBIDDEN",
            message = "دسترسی سرور به سرویس تایید خرید کافه‌بازار رد شد (کد 403)."
        )
        assertTrue(com.example.billing.AccountSubscriptionCoordinator.isBazaarAuthOrConfigFailure(modern403))

        val genuineInvalid = BackendApiException(
            httpCode = 422,
            errorCode = "BAZAAR_INVALID_PURCHASE",
            message = "این خرید توسط کاربر یا کافه‌بازار لغو/بازپرداخت شده است."
        )
        assertFalse(com.example.billing.AccountSubscriptionCoordinator.isBazaarAuthOrConfigFailure(genuineInvalid))

        val ownedByOther = BackendApiException(
            httpCode = 409,
            errorCode = "OWNED_BY_OTHER_ACCOUNT",
            message = "این خرید متعلق به حساب کاربری دیگری است و روی این حساب اعمال نمی‌شود."
        )
        assertFalse(com.example.billing.AccountSubscriptionCoordinator.isBazaarAuthOrConfigFailure(ownedByOther))
        assertEquals(
            "این خرید متعلق به حساب کاربری دیگری است و روی این حساب اعمال نمی‌شود.",
            com.example.billing.AccountSubscriptionCoordinator.formatBazaarVerifyErrorMessage(ownedByOther)
        )
    }

    @Test
    fun appNotificationDtoDerivesAndPreservesDisplayTargetFlags() {
        val pushOnlyDefault = AppNotificationDto(
            id = 1L,
            title = "فقط پوش",
            body = "اعلان سیستمی",
            notifType = "info",
            deliveryChannel = "push"
        )
        assertTrue(pushOnlyDefault.showPush)
        assertFalse(pushOnlyDefault.showDashboard)
        assertFalse(pushOnlyDefault.showInApp)

        val dashboardOnly = AppNotificationDto(
            id = 2L,
            title = "فقط داشبورد",
            body = "بنر صفحه اصلی",
            notifType = "offer",
            deliveryChannel = "in_app",
            showPush = false,
            showDashboard = true,
            showInApp = false
        )
        assertFalse(dashboardOnly.showPush)
        assertTrue(dashboardOnly.showDashboard)
        assertFalse(dashboardOnly.showInApp)

        val inAppSheetOnly = AppNotificationDto(
            id = 3L,
            title = "فقط اعلانات داخل برنامه",
            body = "فهرست اعلان‌ها",
            notifType = "info",
            deliveryChannel = "in_app",
            showPush = false,
            showDashboard = false,
            showInApp = true
        )
        assertFalse(inAppSheetOnly.showPush)
        assertFalse(inAppSheetOnly.showDashboard)
        assertTrue(inAppSheetOnly.showInApp)

        val allThree = AppNotificationDto(
            id = 4L,
            title = "هر سه حالت",
            body = "پوش و داشبورد و بخش اعلانات",
            notifType = "update"
        )
        assertTrue(allThree.showPush)
        assertTrue(allThree.showDashboard)
        assertTrue(allThree.showInApp)
    }

    @Test
    fun vipBlocklistMetaAndTwoWaySyncResultSupportIncrementalUpdates() {
        val meta = com.example.data.remote.ServerSpamRuleMeta(
            id = 404L,
            value = "5000123",
            type = com.example.data.model.SenderRuleType.BLACKLIST,
            reportKind = "ad_spam"
        )
        val result = com.example.data.remote.VipBlocklistFetchResult(
            version = 42,
            upToDate = false,
            rules = listOf(com.example.domain.classifier.UserRuleInput(meta.value, meta.type)),
            ruleMetas = listOf(meta),
            truncated = false
        )
        assertEquals(404L, result.ruleMetas.first().id)
        assertEquals("5000123", result.ruleMetas.first().value)
        assertFalse(result.truncated)

        val syncSummary = com.example.data.repository.TwoWaySpamSyncResult(
            downloadedNewCount = 3,
            uploadedNewCount = 1,
            skippedDuplicateCount = 2,
            syncIntervalHours = 24,
            serverTotalRules = 100,
            updatedFromServerCount = 2
        )
        assertEquals(3, syncSummary.downloadedNewCount)
        assertEquals(2, syncSummary.updatedFromServerCount)
    }
}
