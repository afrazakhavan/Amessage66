package com.example.billing

import androidx.compose.runtime.Immutable
import com.squareup.moshi.JsonClass

@Immutable
@JsonClass(generateAdapter = true)
data class SubscriptionPlanDto(
    val code: String,
    val titleFa: String,
    val subtitleFa: String,
    val durationDays: Int,
    val bazaarSku: String,
    val basePriceToman: Long,
    val discountPercent: Int,
    val finalPriceToman: Long,
    val badgeText: String?,
    val features: List<String>,
    val isFeatured: Boolean
)

@Immutable
@JsonClass(generateAdapter = true)
data class SignedEntitlementDto(
    val userId: Long,
    val deviceHash: String,
    val tier: String, // FREE | TRIAL | VIP
    val isVip: Boolean,
    val planCode: String,
    val source: String, // none | trial | bazaar | admin_grant | promo
    val autoRenewing: Boolean,
    val expiresAtMs: Long,
    val remainingDays: Int,
    val serverTimeMs: Long,
    val offlineGraceHours: Int,
    val signature: String,
    // v1.9.19: تفکیک اعتبار برای نمایش («۳۰ روز اشتراک + ۱۰ روز هدیه»).
    // فیلدهای غیرامضاشده‌اند — وضعیت VIP فقط از ۱۱ فیلد امضاشده محاسبه می‌شود.
    val giftDays: Int = 0,
    val paidDays: Int = 0
)

@Immutable
data class RemoteDialogDto(
    val id: Long,
    val title: String,
    val body: String,
    val dialogType: String, // info | warning | update
    val isMandatory: Boolean,
    val dismissible: Boolean,
    val ctaText: String?,
    val ctaUrl: String?,
    val promoCode: String? = null
)

@Immutable
data class AccountUserDto(
    val id: Long,
    val email: String?,
    val phone: String?,
    val fullName: String?,
    val avatarUrl: String? = null,
    val authProvider: String = "phone",
    val isGuest: Boolean = false,
    val guestCode: String? = null,
    val upgradedAt: String? = null,
    val sim1Phone: String? = null,
    val sim2Phone: String? = null,
    val appMarket: String = "bazaar"
)

@Immutable
data class ConnectedDeviceDto(
    val id: Long,
    val deviceName: String,
    val appVersion: String,
    val lastSeenAt: String,
    val isCurrent: Boolean,
    val appMarket: String = "bazaar"
)

@Immutable
data class SubscriptionHistoryDto(
    val id: Long,
    val planCode: String,
    val source: String,
    val status: String,
    val autoRenewing: Boolean,
    val startsAt: String,
    val expiresAt: String
)

@Immutable
data class AppNotificationDto(
    val id: Long,
    val title: String,
    val body: String,
    val notifType: String, // info | offer | alert | update | vip_gift
    val deliveryChannel: String = "both", // push | in_app | both
    val showPush: Boolean = deliveryChannel != "in_app",
    val showDashboard: Boolean = deliveryChannel != "push",
    val showInApp: Boolean = deliveryChannel != "push",
    val priority: String = "high", // high | normal
    val soundEnabled: Boolean = true,
    val bannerStyle: String = "card", // card | highlight | minimal
    val dismissible: Boolean = true,
    val actionText: String? = null,
    val actionUrl: String? = null,
    val promoCode: String? = null,
    val createdAt: String = "",
    val isRead: Boolean = false
)

@Immutable
@JsonClass(generateAdapter = true)
data class PendingBazaarPurchaseDto(
    val planCode: String,
    val bazaarSku: String,
    val purchaseToken: String,
    val orderId: String,
    val developerPayload: String,
    val createdAtMs: Long
)

@Immutable
data class BackendBootstrapDto(
    val serverTimeMs: Long,
    val authState: String = "none", // ok | none | banned | revoked | expired
    val authError: String? = null,
    val welcomeTrialDays: Int,
    val supportEmail: String,
    val blocklistVersion: Int,
    val blocklistHasUpdate: Boolean,
    val spamSyncIntervalHours: Int = 24,
    val plans: List<SubscriptionPlanDto>,
    val remoteDialog: RemoteDialogDto?,
    val entitlement: SignedEntitlementDto?,
    val notifications: List<AppNotificationDto> = emptyList(),
    val user: AccountUserDto? = null
)

@Immutable
data class AccountSessionUiState(
    val isBackendConfigured: Boolean = false,
    // Account section state (completely decoupled from VIP subscription)
    val isLoggedIn: Boolean = false,
    val isGuestUser: Boolean = true,
    val guestUserId: Long = 0L,
    val guestSim1: String = "",
    val guestSim2: String = "",
    val guestCode: String = "",
    val user: AccountUserDto? = null,
    val devices: List<ConnectedDeviceDto> = emptyList(),
    val appMarket: String = "bazaar",
    val isAccountBusy: Boolean = false,
    val accountBlockedMessage: String? = null,
    val accountStatusMessage: String? = null,
    val accountErrorMessage: String? = null,
    // Subscription & VIP section state (bound to device_hash & Bazaar receipt, independent of login)
    val entitlement: SignedEntitlementDto? = null,
    val isVipActive: Boolean = false,
    /** روزهای باقی‌مانده محاسبه‌شده از تاریخ انقضای امضاشده — هر روز کاهش می‌یابد. */
    val vipRemainingDays: Int = 0,
    /** بخش هدیه‌شدهٔ اعتبار (هدیه مدیر/کد هدیه) برای نمایش «X روز اشتراک + Y روز هدیه». */
    val vipGiftDays: Int = 0,
    /** بخش خریداری‌شدهٔ اعتبار. */
    val vipPaidDays: Int = 0,
    val isOfflineGraceActive: Boolean = false,
    val clockTamperDetected: Boolean = false,
    val entitlementStatusReason: String? = null,
    val welcomeTrialDays: Int = 7,
    val spamSyncIntervalHours: Int = 24,
    val plans: List<SubscriptionPlanDto> = DEFAULT_SUBSCRIPTION_PLANS,
    val history: List<SubscriptionHistoryDto> = emptyList(),
    val isBazaarInstalled: Boolean = false,
    val hasPendingBazaarVerification: Boolean = false,
    val isSubscriptionBusy: Boolean = false,
    val subscriptionStatusMessage: String? = null,
    val subscriptionErrorMessage: String? = null,
    // پیام‌های «کد هدیه/تخفیف» — عمداً از پیام‌های اشتراک جدا شده‌اند تا خطای
    // بازیابی خرید (مثل مسدودبودن رسید) هنگام بازکردن دیالوگ کد هدیه نمایش داده نشود.
    val promoStatusMessage: String? = null,
    val promoErrorMessage: String? = null,
    // Global remote notices & announcements
    val activeRemoteDialog: RemoteDialogDto? = null,
    val serverNotifications: List<AppNotificationDto> = emptyList(),
    val unreadNotificationCount: Int = 0
)

val DEFAULT_SUBSCRIPTION_PLANS: List<SubscriptionPlanDto> = listOf(
    SubscriptionPlanDto(
        code = "sub_1m",
        titleFa = "اشتراک ۱ ماهه ویژه",
        subtitleFa = "مناسب تست کامل سپر ابری",
        durationDays = 30,
        bazaarSku = "separe_vip_1m",
        basePriceToman = 49000L,
        discountPercent = 0,
        finalPriceToman = 49000L,
        badgeText = null,
        features = listOf(
            "همگام‌سازی خودکار بانک شماره مزاحمان",
            "به‌روزرسانی لحظه‌ای قواعد ضدکلاهبرداری",
            "بروزرسانی مستمر الگوهای پیامک جعلی"
        ),
        isFeatured = false
    ),
    SubscriptionPlanDto(
        code = "sub_3m",
        titleFa = "اشتراک ۳ ماهه ویژه",
        subtitleFa = "انتخاب محبوب کاربران",
        durationDays = 90,
        bazaarSku = "separe_vip_3m",
        basePriceToman = 147000L,
        discountPercent = 20,
        finalPriceToman = 118000L,
        badgeText = "۲۰٪ تخفیف",
        features = listOf(
            "تمام امکانات سپر ابری و ضدکلاهبرداری",
            "همگام‌سازی روزانه بانک اسپم، تبلیغات و کلاهبرداری",
            "بدون نیاز به ورود یا حساب کاربری"
        ),
        isFeatured = false
    ),
    SubscriptionPlanDto(
        code = "sub_6m",
        titleFa = "اشتراک ۶ ماهه ویژه",
        subtitleFa = "صرفه‌جویی اقتصادی نیم‌ساله",
        durationDays = 180,
        bazaarSku = "separe_vip_6m",
        basePriceToman = 294000L,
        discountPercent = 30,
        finalPriceToman = 205000L,
        badgeText = "۳۰٪ تخفیف",
        features = listOf(
            "حفاظت کامل ۶ ماهه بدون وقفه",
            "بانک ابری اسپم، تبلیغات و سرشماره‌های کلاهبرداری",
            "بازیابی خودکار با کافه‌بازار"
        ),
        isFeatured = false
    ),
    SubscriptionPlanDto(
        code = "sub_1y",
        titleFa = "اشتراک ۱ ساله طلایی",
        subtitleFa = "به‌صرفه‌ترین انتخاب سالانه",
        durationDays = 365,
        bazaarSku = "separe_vip_1y",
        basePriceToman = 588000L,
        discountPercent = 40,
        finalPriceToman = 349000L,
        badgeText = "۴۰٪ تخفیف ویژه",
        features = listOf(
            "یک سال کامل آرامش در برابر مزاحمان و فیشینگ",
            "دسترسی کامل به کل دیتابیس ابری و قواعد نوین",
            "پشتیبانی ویژه و همگام‌سازی خودکار"
        ),
        isFeatured = true
    )
)
