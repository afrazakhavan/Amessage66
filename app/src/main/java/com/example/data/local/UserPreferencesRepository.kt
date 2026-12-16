package com.example.data.local

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.billing.EntitlementSecurity
import com.example.data.model.AppCornerStyle
import com.example.data.model.AppFontScale
import com.example.data.model.AppThemeSkin
import com.example.data.model.CardVisualStyle
import com.example.data.model.ChatBubbleStyle
import com.example.data.model.FilterStrictness
import com.example.data.model.MoveThreadTarget
import com.example.data.model.NoteTagColor
import com.example.data.model.OtpExpireAction
import com.example.data.model.QuickReplyCategory
import com.example.data.model.QuickReplyItem
import com.example.data.model.SenderPrivacyMode
import com.example.data.model.ThemeMode
import com.example.data.model.UiDensityMode
import com.example.data.model.UnreadNotifFilterMode
import com.example.domain.classifier.OnDeviceLearningEngine
import com.example.security.SecurityLockHelper
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "separe_payamak_prefs")

@Immutable
data class UserSettings(
    val geminiApiKey: String = "",
    val geminiModel: String = "gemini-2.5-flash",
    val aiAutoReviewEnabled: Boolean = true,
    val strictness: FilterStrictness = FilterStrictness.BALANCED,
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val notifyImportantSms: Boolean = true,
    val autoMarkAdsRead: Boolean = true,
    val deliveryReportEnabled: Boolean = true,
    val smsSignature: String = "",
    val lastSyncTimestamp: Long = 0L,
    // Security & Management settings
    val privacyScreenShield: Boolean = false,
    val appLockEnabled: Boolean = false,
    val biometricLockEnabled: Boolean = false,
    val pinSalt: String = "",
    val pinHash: String = "",
    val pinLength: Int = 0,
    val confirmBeforeSend: Boolean = false,
    val blockLinksFromUnknown: Boolean = false,
    val alwaysTrustContacts: Boolean = true,
    val adAutoDeleteDays: Int = 0,
    val adAutoDeleteEnabled: Boolean = false,
    val adAutoDeleteMinutes: Int = UserPreferencesRepository.DEFAULT_AD_AUTO_DELETE_MINUTES,
    val keepScreenOn: Boolean = true,
    val permissionsGuideShownAfterDefaultSms: Boolean = false,
    val dashboardUnreadTickerEnabled: Boolean = true,
    val unreadTickerIntervalSeconds: Int = UserPreferencesRepository.DEFAULT_UNREAD_TICKER_INTERVAL_SECONDS,
    val unreadNotifTickerEnabled: Boolean = false,
    val unreadNotifShowContent: Boolean = true,
    val unreadNotifOngoing: Boolean = true,
    val unreadNotifPauseInDnd: Boolean = true,
    val unreadNotifFilterMode: UnreadNotifFilterMode = UnreadNotifFilterMode.ALL,
    val preferredSimSlot: Int = 0, // -1 = Ask every time, 0 = System Default, 1 = SIM 1, 2 = SIM 2
    val defaultAppInitialSyncDone: Boolean = false,
    val spamReportServerUrl: String = "",
    val lastClassifierVersion: Int = 0,
    val selectedFontKey: String = "",
    val themeSkin: AppThemeSkin = AppThemeSkin.EMERALD,
    val fontScale: AppFontScale = AppFontScale.NORMAL,
    val cornerStyle: AppCornerStyle = AppCornerStyle.STANDARD,
    val uiDensity: UiDensityMode = UiDensityMode.COMFORTABLE,
    val cardVisualStyle: CardVisualStyle = CardVisualStyle.OUTLINED,
    val amoledDarkEnabled: Boolean = false,
    val chatBubbleStyle: ChatBubbleStyle = ChatBubbleStyle.MODERN,
    val defaultActiveBannerDismissed: Boolean = false,
    val senderTabOverrides: Map<String, MoveThreadTarget> = emptyMap(),
    val quickReplyItems: List<QuickReplyItem> = UserPreferencesRepository.DEFAULT_QUICK_REPLY_ITEMS,
    val quickReplies: List<String> = quickReplyItems.map { it.text },
    // Smart Do Not Disturb (VIP Only)
    val dndEnabled: Boolean = false,
    val dndStartHour: Int = 23,
    val dndStartMinute: Int = 0,
    val dndEndHour: Int = 7,
    val dndEndMinute: Int = 0,
    // Home Screen Shortcut pin state
    val homeShortcutPrompted: Boolean = false,
    // Enhancement #2: White-quarantine bulk shortcodes
    val whiteQuarantineBulkEnabled: Boolean = false,
    // Enhancement #3: Auto-expire OTPs
    val otpAutoExpireHours: Int = 0, // 0 = off, 24 = 24h, 168 = 7 days
    val otpExpireAction: OtpExpireAction = OtpExpireAction.ARCHIVE,
    // Enhancement #4: Auto-copy & Floating OTP Pill
    val autoCopyOtpOnReceive: Boolean = false,
    val floatingOtpOverlayEnabled: Boolean = true,
    val alwaysShowOtpNotifications: Boolean = true,
    // Enhancement #5: On-Device Learning Weights
    val learnedSenderScores: Map<String, Int> = emptyMap(),
    val learnedTokenScores: Map<String, Int> = emptyMap(),
    // Enhancement #7: Community Blocklist Sync
    val communityBlocklistUrl: String = "",
    val communityBlocklistLastSync: Long = 0L,
    // Enhancement #30: Driving / Meeting Auto-Responder
    val autoResponderEnabled: Boolean = false,
    val autoResponderMessage: String = UserPreferencesRepository.DEFAULT_AUTO_RESPONDER_MESSAGE,
    val autoResponderLastSentMap: Map<String, Long> = emptyMap(),
    // Enhancement #36: Per-Sender Notification Privacy
    val senderNotificationPrivacy: Map<String, SenderPrivacyMode> = emptyMap(),
    // Enhancement #45: Customizable Dashboard Quick Tiles
    val dashboardTileOrder: List<String> = UserPreferencesRepository.DEFAULT_DASHBOARD_TILES,
    val dashboardHiddenTiles: Set<String> = emptySet(),
    // Enhancement #50: Interactive 3-Step Onboarding Tour
    val onboardingCompleted: Boolean = false,
    // Backend Account, VIP Subscription & Remote Config
    val backendAuthToken: String = "",
    val accountUserId: Long = 0L,
    val accountEmail: String = "",
    val accountPhone: String = "",
    val accountFullName: String = "",
    val accountAvatarUrl: String = "",
    val guestCode: String = "",
    val guestUserId: Long = 0L,
    val guestFullName: String = "",
    val guestSim1: String = "",
    val guestSim2: String = "",
    val guestSimRegistered: Boolean = false,
    val accountAuthProvider: String = "guest",
    val accountUpgradedAt: String = "",
    val signedEntitlementJson: String = "",
    val lastEntitlementSyncWallMs: Long = 0L,
    val lastEntitlementSyncElapsedMs: Long = 0L,
    val cachedPlansJson: String = "",
    val pendingBazaarPurchaseJson: String = "",
    val welcomeTrialDays: Int = 7,
    val lastVipBlocklistVersion: Int = 0,
    val spamSyncIntervalHours: Int = 24,
    val spamBankAutoSyncEnabled: Boolean = true,
    val lastPeriodicSpamSyncAt: Long = 0L,
    val dismissedDialogIds: Set<Long> = emptySet(),
    val shownServerNotifIds: Set<Long> = emptySet(),
    val readServerNotifIds: Set<Long> = emptySet(),
    val syncedHostAdSenders: Set<String> = emptySet(),
    val accountAppMarket: String = "bazaar",
    val cloudSuspiciousSenders: Set<String> = emptySet(),
    val cloudSuspiciousPrefixes: Set<String> = emptySet(),
    val cloudSuspiciousKeywords: Set<String> = emptySet(),
    val cloudCategoryPrefixes: Map<String, String> = emptyMap(),
    val syncedHostSuspiciousSenders: Set<String> = emptySet()
) {
    val hasGeminiKey: Boolean
        get() = geminiApiKey.isNotBlank()

    val hasSpamReportServer: Boolean
        get() = spamReportServerUrl.isNotBlank()

    val hasCommunityBlocklistUrl: Boolean
        get() = communityBlocklistUrl.isNotBlank()

    val isAccountLoggedIn: Boolean
        get() = backendAuthToken.isNotBlank() && accountUserId > 0L
}

data class AdAutoDeleteOption(
    val minutes: Int,
    val labelFa: String
)

class UserPreferencesRepository(private val context: Context) {

    fun detectInstalledAppMarket(): String = com.example.billing.AppMarketHelper.detectAppMarket(context)

    companion object {
        const val QUICK_REPLIES_CATALOG_VERSION = 2
        const val DEFAULT_UNREAD_TICKER_INTERVAL_SECONDS = 5
        val UNREAD_TICKER_INTERVAL_OPTIONS = listOf(3, 5, 8, 10, 15, 30)

        const val DEFAULT_AD_AUTO_DELETE_MINUTES = 7 * 24 * 60
        val AD_AUTO_DELETE_OPTIONS = listOf(
            AdAutoDeleteOption(1, "۱ دقیقه"),
            AdAutoDeleteOption(60, "۱ ساعت"),
            AdAutoDeleteOption(24 * 60, "۲۴ ساعت"),
            AdAutoDeleteOption(3 * 24 * 60, "۳ روز"),
            AdAutoDeleteOption(7 * 24 * 60, "۷ روز"),
            AdAutoDeleteOption(17 * 24 * 60, "۱۷ روز"),
            AdAutoDeleteOption(30 * 24 * 60, "۱ ماه"),
            AdAutoDeleteOption(60 * 24 * 60, "۲ ماه"),
            AdAutoDeleteOption(90 * 24 * 60, "۳ ماه"),
            AdAutoDeleteOption(180 * 24 * 60, "۶ ماه")
        )

        private fun toPersianDigitsInternal(input: String): String {
            val fa = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')
            return buildString(input.length) {
                for (ch in input) {
                    if (ch in '0'..'9') append(fa[ch - '0']) else append(ch)
                }
            }
        }

        fun formatAdAutoDeleteDurationFa(minutes: Int): String {
            if (minutes <= 0) return "خاموش"
            AD_AUTO_DELETE_OPTIONS.firstOrNull { it.minutes == minutes }?.let { return it.labelFa }
            val monthMinutes = 30 * 24 * 60
            val dayMinutes = 24 * 60
            return when {
                minutes % monthMinutes == 0 -> "${toPersianDigitsInternal((minutes / monthMinutes).toString())} ماه"
                minutes % dayMinutes == 0 -> "${toPersianDigitsInternal((minutes / dayMinutes).toString())} روز"
                minutes % 60 == 0 -> "${toPersianDigitsInternal((minutes / 60).toString())} ساعت"
                else -> "${toPersianDigitsInternal(minutes.toString())} دقیقه"
            }
        }

        const val DEFAULT_AUTO_RESPONDER_MESSAGE =
            "سلام، در حال رانندگی یا جلسه هستم؛ پس از اتمام پیام یا تماس شما را پاسخ می‌دهم."

        const val TILE_BANK = "bank"
        const val TILE_OTP = "otp"
        const val TILE_BILLS = "bills"
        const val TILE_SERVICE = "service"
        const val TILE_CONTACTS = "contacts"
        const val TILE_NON_CONTACTS = "non_contacts"
        const val TILE_SUSPICIOUS = "suspicious"
        const val TILE_URGENT = "urgent"
        const val TILE_ARCHIVE = "archive"
        const val TILE_BLOCKED = "blocked"

        val DEFAULT_DASHBOARD_TILES = listOf(
            TILE_BANK,
            TILE_OTP,
            TILE_BILLS,
            TILE_SERVICE,
            TILE_CONTACTS,
            TILE_NON_CONTACTS,
            TILE_SUSPICIOUS,
            TILE_URGENT,
            TILE_ARCHIVE,
            TILE_BLOCKED
        )

        val DEFAULT_QUICK_REPLY_ITEMS = listOf(
            // سلام و احوال‌پرسی روزمره
            QuickReplyItem("qr_1", "سلام وقت بخیر، پیام شما را دیدم", QuickReplyCategory.GREETING),
            QuickReplyItem("qr_13", "سلام و عرض ادب، خوب هستید؟ در خدمتم", QuickReplyCategory.GREETING),
            QuickReplyItem("qr_14", "سلام، صبح بخیر؛ روز پرانرژی و خوبی داشته باشید", QuickReplyCategory.GREETING),
            QuickReplyItem("qr_15", "شب بخیر، فردا صبح با شما هماهنگ می‌کنم", QuickReplyCategory.GREETING),
            QuickReplyItem("qr_11", "خواهش می‌کنم، در خدمتم", QuickReplyCategory.GREETING),
            QuickReplyItem("qr_16", "سلامت باشید، ان‌شاءالله به‌زودی می‌بینمتان", QuickReplyCategory.GREETING),

            // مزاحم نشو / پاسخ بعداً
            QuickReplyItem("qr_6", "الان امکان پاسخگویی ندارم، شب پیام می‌دهم", QuickReplyCategory.DND_LATER),
            QuickReplyItem("qr_17", "در حال استراحت هستم، لطفاً فقط در صورت فوریت پیام بدهید", QuickReplyCategory.DND_LATER),
            QuickReplyItem("qr_18", "الان مزاحم نشوید لطفاً، بعداً خودم تماس می‌گیرم", QuickReplyCategory.DND_LATER),
            QuickReplyItem("qr_19", "پیام شما رسید، سر فرصت با شما هماهنگ می‌کنم", QuickReplyCategory.DND_LATER),
            QuickReplyItem("qr_20", "لطفاً فعلاً تماس نگیرید، فقط پیامک ارسال کنید", QuickReplyCategory.DND_LATER),

            // کار دارم / مشغولم
            QuickReplyItem("qr_21", "الان در جلسه هستم، بعداً تماس می‌گیرم", QuickReplyCategory.BUSY_WORK),
            QuickReplyItem("qr_7", "پشت فرمان هستم، به محض توقف تماس می‌گیرم", QuickReplyCategory.BUSY_WORK),
            QuickReplyItem("qr_22", "سر کار هستم و دستم بند است، تا یک ساعت دیگر خبر می‌دهم", QuickReplyCategory.BUSY_WORK),
            QuickReplyItem("qr_23", "الان مشغول کار فوری هستم، کمی دیگر پیام می‌دهم", QuickReplyCategory.BUSY_WORK),
            QuickReplyItem("qr_24", "در حال انجام کار اداری هستم، امکان مکالمه ندارم", QuickReplyCategory.BUSY_WORK),
            QuickReplyItem("qr_25", "کلاس هستم، پس از اتمام کلاس تماس می‌گیرم", QuickReplyCategory.BUSY_WORK),

            // آدرس و قرار و پیک
            QuickReplyItem("qr_2", "در راهم، تا دقایقی دیگر می‌رسم", QuickReplyCategory.ADDRESS_MEETING),
            QuickReplyItem("qr_8", "لطفاً لوکیشن یا آدرس دقیق را بفرستید", QuickReplyCategory.ADDRESS_MEETING),
            QuickReplyItem("qr_26", "به محل رسیدم، کجا تشریف دارید؟", QuickReplyCategory.ADDRESS_MEETING),
            QuickReplyItem("qr_27", "ساعت و روز دقیق قرار را برایم ارسال کنید", QuickReplyCategory.ADDRESS_MEETING),
            QuickReplyItem("qr_28", "ترافیک است، حدود ۲۰ دقیقه دیگر می‌رسم", QuickReplyCategory.ADDRESS_MEETING),
            QuickReplyItem("qr_29", "ممنون، بسته یا مرسوله را تحویل گرفتم", QuickReplyCategory.ADDRESS_MEETING),

            // مالی و بانکی
            QuickReplyItem("qr_5", "لطفاً شماره کارت، حساب یا شبا بفرستید", QuickReplyCategory.BANK_FINANCE),
            QuickReplyItem("qr_9", "مبلغ واریز شد، لطفاً بررسی بفرمایید", QuickReplyCategory.BANK_FINANCE),
            QuickReplyItem("qr_30", "لطفاً رسید یا شناسه پیگیری واریز را ارسال کنید", QuickReplyCategory.BANK_FINANCE),
            QuickReplyItem("qr_31", "تسویه حساب انجام شد، سپاس از همکاری شما", QuickReplyCategory.BANK_FINANCE),
            QuickReplyItem("qr_32", "لطفاً مبلغ دقیق و مهلت پرداخت را بفرستید", QuickReplyCategory.BANK_FINANCE),

            // تایید و تشکر
            QuickReplyItem("qr_4", "تأیید شد، ممنون از شما", QuickReplyCategory.THANKS_CONFIRM),
            QuickReplyItem("qr_10", "دست‌تان درد نکند، بسیار سپاسگزارم", QuickReplyCategory.THANKS_CONFIRM),
            QuickReplyItem("qr_33", "عالی، کاملاً موافقم و انجام می‌شود", QuickReplyCategory.THANKS_CONFIRM),
            QuickReplyItem("qr_34", "بله، دریافت شد؛ خیلی ممنون", QuickReplyCategory.THANKS_CONFIRM),

            // عمومی و روزمره
            QuickReplyItem("qr_12", "باشه، هماهنگ می‌کنیم", QuickReplyCategory.GENERAL),
            QuickReplyItem("qr_35", "لطفاً جزئیات بیشتر را برایم پیامک کنید", QuickReplyCategory.GENERAL),
            QuickReplyItem("qr_36", "الان نمی‌توانم صحبت کنم، لطفاً پیام بدهید", QuickReplyCategory.GENERAL),
            QuickReplyItem("qr_37", "ممنون، بررسی می‌کنم و اطلاع می‌دهم", QuickReplyCategory.GENERAL)
        )

        val DEFAULT_QUICK_REPLIES: List<String> = DEFAULT_QUICK_REPLY_ITEMS.map { it.text }

        fun decodeQuickReplyItems(rawJson: String?): List<QuickReplyItem> {
            if (rawJson == null) return DEFAULT_QUICK_REPLY_ITEMS
            return runCatching {
                val arr = JSONArray(rawJson)
                val limit = arr.length().coerceAtMost(100)
                buildList {
                    for (i in 0 until limit) {
                        val obj = arr.optJSONObject(i)
                        if (obj != null) {
                            val text = obj.optString("text").trim().take(400)
                            if (text.isNotEmpty()) {
                                val id = obj.optString("id").takeIf { it.isNotBlank() }?.take(64) ?: "qr_${i}_${text.hashCode()}"
                                val cat = QuickReplyCategory.fromNameOrDefault(obj.optString("category"))
                                add(QuickReplyItem(id = id, text = text, category = cat))
                            }
                        } else {
                            val text = arr.optString(i).trim().take(400)
                            if (text.isNotEmpty()) {
                                add(QuickReplyItem(id = "qr_${i}_${text.hashCode()}", text = text, category = QuickReplyCategory.GENERAL))
                            }
                        }
                    }
                }
            }.getOrDefault(DEFAULT_QUICK_REPLY_ITEMS)
        }

        fun encodeQuickReplyItems(items: List<QuickReplyItem>): String {
            val arr = JSONArray()
            items.forEachIndexed { idx, item ->
                val text = item.text.trim()
                if (text.isNotEmpty()) {
                    arr.put(
                        JSONObject().apply {
                            put("id", item.id.ifBlank { "qr_${idx}_${text.hashCode()}" })
                            put("text", text)
                            put("category", item.category.name)
                        }
                    )
                }
            }
            return arr.toString()
        }
    }

    private object Keys {
        val GEMINI_API_KEY = stringPreferencesKey("gemini_api_key")
        val GEMINI_MODEL = stringPreferencesKey("gemini_model")
        val AI_AUTO_REVIEW = booleanPreferencesKey("ai_auto_review")
        val STRICTNESS = stringPreferencesKey("filter_strictness")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val NOTIFY_IMPORTANT = booleanPreferencesKey("notify_important_sms")
        val AUTO_MARK_ADS_READ = booleanPreferencesKey("auto_mark_ads_read")
        val DELIVERY_REPORT = booleanPreferencesKey("delivery_report_enabled")
        val SMS_SIGNATURE = stringPreferencesKey("sms_signature")
        val LAST_SYNC = longPreferencesKey("last_sync_timestamp")

        val PRIVACY_SCREEN_SHIELD = booleanPreferencesKey("privacy_screen_shield")
        val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        val BIOMETRIC_LOCK_ENABLED = booleanPreferencesKey("biometric_lock_enabled")
        val PIN_SALT = stringPreferencesKey("pin_salt")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val PIN_LENGTH = intPreferencesKey("pin_length")
        val CONFIRM_BEFORE_SEND = booleanPreferencesKey("confirm_before_send")
        val BLOCK_LINKS_UNKNOWN = booleanPreferencesKey("block_links_unknown")
        val ALWAYS_TRUST_CONTACTS = booleanPreferencesKey("always_trust_contacts")
        val AD_AUTO_DELETE_DAYS = intPreferencesKey("ad_auto_delete_days")
        val AD_AUTO_DELETE_ENABLED = booleanPreferencesKey("ad_auto_delete_enabled")
        val AD_AUTO_DELETE_MINUTES = intPreferencesKey("ad_auto_delete_minutes")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val PERMISSIONS_GUIDE_SHOWN_AFTER_DEFAULT_SMS = booleanPreferencesKey("permissions_guide_shown_after_default_sms")
        val DASHBOARD_UNREAD_TICKER_ENABLED = booleanPreferencesKey("dashboard_unread_ticker_enabled")
        val UNREAD_TICKER_INTERVAL_SECONDS = intPreferencesKey("unread_ticker_interval_seconds")
        val UNREAD_NOTIF_TICKER_ENABLED = booleanPreferencesKey("unread_notif_ticker_enabled")
        val UNREAD_NOTIF_SHOW_CONTENT = booleanPreferencesKey("unread_notif_show_content")
        val UNREAD_NOTIF_ONGOING = booleanPreferencesKey("unread_notif_ongoing")
        val UNREAD_NOTIF_PAUSE_IN_DND = booleanPreferencesKey("unread_notif_pause_in_dnd")
        val UNREAD_NOTIF_FILTER_MODE = stringPreferencesKey("unread_notif_filter_mode")
        val PREFERRED_SIM_SLOT = intPreferencesKey("preferred_sim_slot")
        val DEFAULT_APP_INITIAL_SYNC_DONE = booleanPreferencesKey("default_app_initial_sync_done")
        val SPAM_REPORT_SERVER_URL = stringPreferencesKey("spam_report_server_url")
        val LAST_CLASSIFIER_VERSION = intPreferencesKey("last_classifier_version")
        val SELECTED_FONT_KEY = stringPreferencesKey("selected_font_key")
        val THEME_SKIN = stringPreferencesKey("theme_skin")
        val FONT_SCALE = stringPreferencesKey("font_scale")
        val CORNER_STYLE = stringPreferencesKey("corner_style")
        val UI_DENSITY = stringPreferencesKey("ui_density")
        val CARD_VISUAL_STYLE = stringPreferencesKey("card_visual_style")
        val AMOLED_DARK_ENABLED = booleanPreferencesKey("amoled_dark_enabled")
        val CHAT_BUBBLE_STYLE = stringPreferencesKey("chat_bubble_style")
        val DEFAULT_ACTIVE_BANNER_DISMISSED = booleanPreferencesKey("default_active_banner_dismissed")
        val SENDER_TAB_OVERRIDES = stringPreferencesKey("sender_tab_overrides_json")
        val QUICK_REPLIES_JSON = stringPreferencesKey("quick_replies_json")
        val QUICK_REPLIES_CATALOG_VERSION = intPreferencesKey("quick_replies_catalog_version")

        val DND_ENABLED = booleanPreferencesKey("dnd_enabled")
        val DND_START_HOUR = intPreferencesKey("dnd_start_hour")
        val DND_START_MINUTE = intPreferencesKey("dnd_start_minute")
        val DND_END_HOUR = intPreferencesKey("dnd_end_hour")
        val DND_END_MINUTE = intPreferencesKey("dnd_end_minute")
        val HOME_SHORTCUT_PROMPTED = booleanPreferencesKey("home_shortcut_prompted")
        val DEFAULT_ANTI_SPAM_RULES_SEEDED = booleanPreferencesKey("default_anti_spam_rules_seeded")

        val WHITE_QUARANTINE_BULK = booleanPreferencesKey("white_quarantine_bulk")
        val OTP_AUTO_EXPIRE_HOURS = intPreferencesKey("otp_auto_expire_hours")
        val OTP_EXPIRE_ACTION = stringPreferencesKey("otp_expire_action")
        val AUTO_COPY_OTP = booleanPreferencesKey("auto_copy_otp")
        val FLOATING_OTP_OVERLAY = booleanPreferencesKey("floating_otp_overlay")
        val ALWAYS_SHOW_OTP_NOTIFICATIONS = booleanPreferencesKey("always_show_otp_notifications")
        val LEARNED_SENDER_SCORES = stringPreferencesKey("learned_sender_scores_json")
        val LEARNED_TOKEN_SCORES = stringPreferencesKey("learned_token_scores_json")
        val COMMUNITY_BLOCKLIST_URL = stringPreferencesKey("community_blocklist_url")
        val COMMUNITY_BLOCKLIST_LAST_SYNC = longPreferencesKey("community_blocklist_last_sync")
        val AUTO_RESPONDER_ENABLED = booleanPreferencesKey("auto_responder_enabled")
        val AUTO_RESPONDER_MESSAGE = stringPreferencesKey("auto_responder_message")
        val AUTO_RESPONDER_LAST_SENT = stringPreferencesKey("auto_responder_last_sent_json")
        val SENDER_NOTIFICATION_PRIVACY = stringPreferencesKey("sender_notification_privacy_json")
        val DASHBOARD_TILE_ORDER = stringPreferencesKey("dashboard_tile_order")
        val DASHBOARD_HIDDEN_TILES = stringPreferencesKey("dashboard_hidden_tiles")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val BACKEND_AUTH_TOKEN = stringPreferencesKey("backend_auth_token")
        val ACCOUNT_USER_ID = longPreferencesKey("account_user_id")
        val ACCOUNT_EMAIL = stringPreferencesKey("account_email")
        val ACCOUNT_PHONE = stringPreferencesKey("account_phone")
        val ACCOUNT_FULL_NAME = stringPreferencesKey("account_full_name")
        val ACCOUNT_AVATAR_URL = stringPreferencesKey("account_avatar_url")
        val GUEST_CODE = stringPreferencesKey("guest_user_code")
        val GUEST_USER_ID = longPreferencesKey("guest_user_id")
        val GUEST_FULL_NAME = stringPreferencesKey("guest_full_name")
        val GUEST_SIM1 = stringPreferencesKey("guest_sim1_phone")
        val GUEST_SIM2 = stringPreferencesKey("guest_sim2_phone")
        val GUEST_SIM_REGISTERED = booleanPreferencesKey("guest_sim_registered")
        val ACCOUNT_AUTH_PROVIDER = stringPreferencesKey("account_auth_provider")
        val ACCOUNT_UPGRADED_AT = stringPreferencesKey("account_upgraded_at")
        val SIGNED_ENTITLEMENT_JSON = stringPreferencesKey("signed_entitlement_json")
        val LAST_ENTITLEMENT_SYNC_WALL_MS = longPreferencesKey("last_entitlement_sync_wall_ms")
        val LAST_ENTITLEMENT_SYNC_ELAPSED_MS = longPreferencesKey("last_entitlement_sync_elapsed_ms")
        val CACHED_PLANS_JSON = stringPreferencesKey("cached_plans_json")
        val PENDING_BAZAAR_PURCHASE_JSON = stringPreferencesKey("pending_bazaar_purchase_json")
        val WELCOME_TRIAL_DAYS = intPreferencesKey("welcome_trial_days")
        val LAST_VIP_BLOCKLIST_VERSION = intPreferencesKey("last_vip_blocklist_version")
        val SPAM_SYNC_INTERVAL_HOURS = intPreferencesKey("spam_sync_interval_hours")
        val SPAM_BANK_AUTO_SYNC_ENABLED = booleanPreferencesKey("spam_bank_auto_sync_enabled")
        val LAST_PERIODIC_SPAM_SYNC_AT = longPreferencesKey("last_periodic_spam_sync_at")
        val DISMISSED_DIALOG_IDS = stringPreferencesKey("dismissed_dialog_ids")
        val SHOWN_SERVER_NOTIF_IDS = stringPreferencesKey("shown_server_notif_ids")
        val READ_SERVER_NOTIF_IDS = stringPreferencesKey("read_server_notif_ids")
        val SYNCED_HOST_AD_SENDERS = stringPreferencesKey("synced_host_ad_senders_json")
        val ACCOUNT_APP_MARKET = stringPreferencesKey("account_app_market")
        val CLOUD_SUSPICIOUS_SENDERS = stringPreferencesKey("cloud_suspicious_senders_json")
        val CLOUD_SUSPICIOUS_PREFIXES = stringPreferencesKey("cloud_suspicious_prefixes_json")
        val CLOUD_SUSPICIOUS_KEYWORDS = stringPreferencesKey("cloud_suspicious_keywords_json")
        val CLOUD_CATEGORY_PREFIXES = stringPreferencesKey("cloud_category_prefixes_json")
        val SYNCED_HOST_SUSPICIOUS_SENDERS = stringPreferencesKey("synced_host_suspicious_senders_json")
    }

    private class RawStringParseCache<T>(private val parser: (String?) -> T) {
        private val lock = Any()
        @Volatile private var initialized = false
        @Volatile private var lastRaw: String? = null
        @Volatile private var lastValue: T? = null

        fun getOrParse(raw: String?): T {
            if (initialized && lastRaw == raw) {
                @Suppress("UNCHECKED_CAST")
                return lastValue as T
            }
            return synchronized(lock) {
                if (initialized && lastRaw == raw) {
                    @Suppress("UNCHECKED_CAST")
                    lastValue as T
                } else {
                    val parsed = parser(raw)
                    lastRaw = raw
                    lastValue = parsed
                    initialized = true
                    parsed
                }
            }
        }
    }

    private fun decodeCommaLongSet(raw: String?): Set<Long> {
        if (raw.isNullOrBlank()) return emptySet()
        return raw.split(',')
            .mapNotNull { it.trim().toLongOrNull() }
            .toSet()
    }

    private val quickRepliesCache = RawStringParseCache { raw ->
        val items = decodeQuickReplyItems(raw)
        items to items.map { it.text }
    }
    private val senderTabOverridesCache = RawStringParseCache(::decodeSenderTabOverrides)
    private val learnedSenderScoresCache = RawStringParseCache(OnDeviceLearningEngine::decodeWeights)
    private val learnedTokenScoresCache = RawStringParseCache(OnDeviceLearningEngine::decodeWeights)
    private val autoResponderLastSentCache = RawStringParseCache(::decodeLongMap)
    private val senderPrivacyCache = RawStringParseCache(::decodeSenderPrivacyMap)
    private val dashboardTileOrderCache = RawStringParseCache(::decodeDashboardTileOrder)
    private val dashboardHiddenTilesCache = RawStringParseCache(::decodeStringSet)
    private val dismissedDialogIdsCache = RawStringParseCache(::decodeCommaLongSet)
    private val shownServerNotifIdsCache = RawStringParseCache(::decodeCommaLongSet)
    private val readServerNotifIdsCache = RawStringParseCache(::decodeCommaLongSet)
    private val syncedHostAdSendersCache = RawStringParseCache(::decodeStringSetFromJson)
    private val cloudSuspiciousSendersCache = RawStringParseCache(::decodeStringSetFromJson)
    private val cloudSuspiciousPrefixesCache = RawStringParseCache(::decodeStringSetFromJson)
    private val cloudSuspiciousKeywordsCache = RawStringParseCache(::decodeStringSetFromJson)
    private val cloudCategoryPrefixesCache = RawStringParseCache(::decodeCategoryPrefixesFromJson)
    private val syncedHostSuspiciousSendersCache = RawStringParseCache(::decodeStringSetFromJson)

    @Volatile
    private var cachedGuestCodeSync: String? = null

    val settingsFlow: Flow<UserSettings> = context.dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            val (qrItems, qrTexts) = quickRepliesCache.getOrParse(prefs[Keys.QUICK_REPLIES_JSON])
            UserSettings(
                geminiApiKey = prefs[Keys.GEMINI_API_KEY] ?: "",
                geminiModel = prefs[Keys.GEMINI_MODEL] ?: "gemini-2.5-flash",
                aiAutoReviewEnabled = prefs[Keys.AI_AUTO_REVIEW] ?: true,
                strictness = FilterStrictness.fromNameOrDefault(prefs[Keys.STRICTNESS]),
                themeMode = ThemeMode.fromNameOrDefault(prefs[Keys.THEME_MODE]),
                notifyImportantSms = prefs[Keys.NOTIFY_IMPORTANT] ?: true,
                autoMarkAdsRead = prefs[Keys.AUTO_MARK_ADS_READ] ?: true,
                deliveryReportEnabled = prefs[Keys.DELIVERY_REPORT] ?: true,
                smsSignature = prefs[Keys.SMS_SIGNATURE] ?: "",
                lastSyncTimestamp = prefs[Keys.LAST_SYNC] ?: 0L,
                privacyScreenShield = prefs[Keys.PRIVACY_SCREEN_SHIELD] ?: false,
                appLockEnabled = prefs[Keys.APP_LOCK_ENABLED] ?: false,
                biometricLockEnabled = prefs[Keys.BIOMETRIC_LOCK_ENABLED] ?: false,
                pinSalt = prefs[Keys.PIN_SALT] ?: "",
                pinHash = prefs[Keys.PIN_HASH] ?: "",
                pinLength = (prefs[Keys.PIN_LENGTH] ?: 0).coerceIn(0, 8),
                confirmBeforeSend = prefs[Keys.CONFIRM_BEFORE_SEND] ?: false,
                blockLinksFromUnknown = prefs[Keys.BLOCK_LINKS_UNKNOWN] ?: false,
                alwaysTrustContacts = prefs[Keys.ALWAYS_TRUST_CONTACTS] ?: true,
                adAutoDeleteDays = prefs[Keys.AD_AUTO_DELETE_DAYS] ?: 0,
                adAutoDeleteEnabled = prefs[Keys.AD_AUTO_DELETE_ENABLED]
                    ?: ((prefs[Keys.AD_AUTO_DELETE_DAYS] ?: 0) > 0),
                adAutoDeleteMinutes = (prefs[Keys.AD_AUTO_DELETE_MINUTES]
                    ?: ((prefs[Keys.AD_AUTO_DELETE_DAYS] ?: 0).takeIf { it > 0 }?.let { it * 24 * 60 })
                    ?: DEFAULT_AD_AUTO_DELETE_MINUTES).coerceAtLeast(1),
                keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: true,
                permissionsGuideShownAfterDefaultSms = prefs[Keys.PERMISSIONS_GUIDE_SHOWN_AFTER_DEFAULT_SMS] ?: false,
                dashboardUnreadTickerEnabled = prefs[Keys.DASHBOARD_UNREAD_TICKER_ENABLED] ?: true,
                unreadTickerIntervalSeconds = (prefs[Keys.UNREAD_TICKER_INTERVAL_SECONDS]
                    ?: DEFAULT_UNREAD_TICKER_INTERVAL_SECONDS).coerceIn(2, 60),
                unreadNotifTickerEnabled = prefs[Keys.UNREAD_NOTIF_TICKER_ENABLED] ?: false,
                unreadNotifShowContent = prefs[Keys.UNREAD_NOTIF_SHOW_CONTENT] ?: true,
                unreadNotifOngoing = prefs[Keys.UNREAD_NOTIF_ONGOING] ?: true,
                unreadNotifPauseInDnd = prefs[Keys.UNREAD_NOTIF_PAUSE_IN_DND] ?: true,
                unreadNotifFilterMode = UnreadNotifFilterMode.fromNameOrDefault(prefs[Keys.UNREAD_NOTIF_FILTER_MODE]),
                preferredSimSlot = (prefs[Keys.PREFERRED_SIM_SLOT] ?: 0)
                    .coerceIn(com.example.sms.SimCardHelper.SIM_SLOT_ASK_EVERY_TIME, 2),
                defaultAppInitialSyncDone = prefs[Keys.DEFAULT_APP_INITIAL_SYNC_DONE] ?: false,
                spamReportServerUrl = prefs[Keys.SPAM_REPORT_SERVER_URL] ?: "",
                lastClassifierVersion = prefs[Keys.LAST_CLASSIFIER_VERSION] ?: 0,
                selectedFontKey = prefs[Keys.SELECTED_FONT_KEY] ?: "",
                themeSkin = AppThemeSkin.fromNameOrDefault(prefs[Keys.THEME_SKIN]),
                fontScale = AppFontScale.fromNameOrDefault(prefs[Keys.FONT_SCALE]),
                cornerStyle = AppCornerStyle.fromNameOrDefault(prefs[Keys.CORNER_STYLE]),
                uiDensity = UiDensityMode.fromNameOrDefault(prefs[Keys.UI_DENSITY]),
                cardVisualStyle = CardVisualStyle.fromNameOrDefault(prefs[Keys.CARD_VISUAL_STYLE]),
                amoledDarkEnabled = prefs[Keys.AMOLED_DARK_ENABLED] ?: false,
                chatBubbleStyle = ChatBubbleStyle.fromNameOrDefault(prefs[Keys.CHAT_BUBBLE_STYLE]),
                defaultActiveBannerDismissed = prefs[Keys.DEFAULT_ACTIVE_BANNER_DISMISSED] ?: false,
                senderTabOverrides = senderTabOverridesCache.getOrParse(prefs[Keys.SENDER_TAB_OVERRIDES]),
                quickReplyItems = qrItems,
                quickReplies = qrTexts,
                dndEnabled = prefs[Keys.DND_ENABLED] ?: false,
                dndStartHour = (prefs[Keys.DND_START_HOUR] ?: 23).coerceIn(0, 23),
                dndStartMinute = (prefs[Keys.DND_START_MINUTE] ?: 0).coerceIn(0, 59),
                dndEndHour = (prefs[Keys.DND_END_HOUR] ?: 7).coerceIn(0, 23),
                dndEndMinute = (prefs[Keys.DND_END_MINUTE] ?: 0).coerceIn(0, 59),
                homeShortcutPrompted = prefs[Keys.HOME_SHORTCUT_PROMPTED] ?: false,
                whiteQuarantineBulkEnabled = prefs[Keys.WHITE_QUARANTINE_BULK] ?: false,
                otpAutoExpireHours = (prefs[Keys.OTP_AUTO_EXPIRE_HOURS] ?: 0).coerceIn(0, 720),
                otpExpireAction = OtpExpireAction.fromNameOrDefault(prefs[Keys.OTP_EXPIRE_ACTION]),
                autoCopyOtpOnReceive = prefs[Keys.AUTO_COPY_OTP] ?: false,
                floatingOtpOverlayEnabled = prefs[Keys.FLOATING_OTP_OVERLAY] ?: true,
                alwaysShowOtpNotifications = prefs[Keys.ALWAYS_SHOW_OTP_NOTIFICATIONS] ?: true,
                learnedSenderScores = learnedSenderScoresCache.getOrParse(prefs[Keys.LEARNED_SENDER_SCORES]),
                learnedTokenScores = learnedTokenScoresCache.getOrParse(prefs[Keys.LEARNED_TOKEN_SCORES]),
                communityBlocklistUrl = prefs[Keys.COMMUNITY_BLOCKLIST_URL] ?: "",
                communityBlocklistLastSync = prefs[Keys.COMMUNITY_BLOCKLIST_LAST_SYNC] ?: 0L,
                autoResponderEnabled = prefs[Keys.AUTO_RESPONDER_ENABLED] ?: false,
                autoResponderMessage = prefs[Keys.AUTO_RESPONDER_MESSAGE]?.takeIf { it.isNotBlank() }
                    ?: DEFAULT_AUTO_RESPONDER_MESSAGE,
                autoResponderLastSentMap = autoResponderLastSentCache.getOrParse(prefs[Keys.AUTO_RESPONDER_LAST_SENT]),
                senderNotificationPrivacy = senderPrivacyCache.getOrParse(prefs[Keys.SENDER_NOTIFICATION_PRIVACY]),
                dashboardTileOrder = dashboardTileOrderCache.getOrParse(prefs[Keys.DASHBOARD_TILE_ORDER]),
                dashboardHiddenTiles = dashboardHiddenTilesCache.getOrParse(prefs[Keys.DASHBOARD_HIDDEN_TILES]),
                onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
                backendAuthToken = prefs[Keys.BACKEND_AUTH_TOKEN] ?: "",
                accountUserId = prefs[Keys.ACCOUNT_USER_ID] ?: 0L,
                accountEmail = prefs[Keys.ACCOUNT_EMAIL] ?: "",
                accountPhone = prefs[Keys.ACCOUNT_PHONE] ?: "",
                accountFullName = prefs[Keys.ACCOUNT_FULL_NAME] ?: "",
                accountAvatarUrl = prefs[Keys.ACCOUNT_AVATAR_URL] ?: "",
                guestCode = (prefs[Keys.GUEST_CODE] ?: getGuestCodeSync()).trim(),
                guestUserId = prefs[Keys.GUEST_USER_ID] ?: 0L,
                guestFullName = prefs[Keys.GUEST_FULL_NAME] ?: "",
                guestSim1 = prefs[Keys.GUEST_SIM1] ?: "",
                guestSim2 = prefs[Keys.GUEST_SIM2] ?: "",
                guestSimRegistered = prefs[Keys.GUEST_SIM_REGISTERED] ?: false,
                accountAuthProvider = prefs[Keys.ACCOUNT_AUTH_PROVIDER]
                    ?: if ((prefs[Keys.BACKEND_AUTH_TOKEN] ?: "").isNotBlank() && (prefs[Keys.ACCOUNT_USER_ID] ?: 0L) > 0L) "phone" else "guest",
                accountUpgradedAt = prefs[Keys.ACCOUNT_UPGRADED_AT] ?: "",
                signedEntitlementJson = prefs[Keys.SIGNED_ENTITLEMENT_JSON] ?: "",
                lastEntitlementSyncWallMs = prefs[Keys.LAST_ENTITLEMENT_SYNC_WALL_MS] ?: 0L,
                lastEntitlementSyncElapsedMs = prefs[Keys.LAST_ENTITLEMENT_SYNC_ELAPSED_MS] ?: 0L,
                cachedPlansJson = prefs[Keys.CACHED_PLANS_JSON] ?: "",
                pendingBazaarPurchaseJson = prefs[Keys.PENDING_BAZAAR_PURCHASE_JSON] ?: "",
                welcomeTrialDays = (prefs[Keys.WELCOME_TRIAL_DAYS] ?: 7).coerceIn(0, 90),
                lastVipBlocklistVersion = prefs[Keys.LAST_VIP_BLOCKLIST_VERSION] ?: 0,
                spamSyncIntervalHours = (prefs[Keys.SPAM_SYNC_INTERVAL_HOURS] ?: 24).coerceIn(1, 720),
                spamBankAutoSyncEnabled = prefs[Keys.SPAM_BANK_AUTO_SYNC_ENABLED] ?: true,
                lastPeriodicSpamSyncAt = prefs[Keys.LAST_PERIODIC_SPAM_SYNC_AT] ?: 0L,
                dismissedDialogIds = dismissedDialogIdsCache.getOrParse(prefs[Keys.DISMISSED_DIALOG_IDS]),
                shownServerNotifIds = shownServerNotifIdsCache.getOrParse(prefs[Keys.SHOWN_SERVER_NOTIF_IDS]),
                readServerNotifIds = readServerNotifIdsCache.getOrParse(prefs[Keys.READ_SERVER_NOTIF_IDS]),
                syncedHostAdSenders = syncedHostAdSendersCache.getOrParse(prefs[Keys.SYNCED_HOST_AD_SENDERS]),
                accountAppMarket = prefs[Keys.ACCOUNT_APP_MARKET]?.takeIf { it.isNotBlank() } ?: "bazaar",
                cloudSuspiciousSenders = cloudSuspiciousSendersCache.getOrParse(prefs[Keys.CLOUD_SUSPICIOUS_SENDERS]),
                cloudSuspiciousPrefixes = cloudSuspiciousPrefixesCache.getOrParse(prefs[Keys.CLOUD_SUSPICIOUS_PREFIXES]),
                cloudSuspiciousKeywords = cloudSuspiciousKeywordsCache.getOrParse(prefs[Keys.CLOUD_SUSPICIOUS_KEYWORDS]),
                cloudCategoryPrefixes = cloudCategoryPrefixesCache.getOrParse(prefs[Keys.CLOUD_CATEGORY_PREFIXES]),
                syncedHostSuspiciousSenders = syncedHostSuspiciousSendersCache.getOrParse(prefs[Keys.SYNCED_HOST_SUSPICIOUS_SENDERS])
            ).also { resolved ->
                syncStartupPrefsSnapshot(
                    onboardingCompleted = resolved.onboardingCompleted,
                    appLockEnabled = resolved.appLockEnabled,
                    pinLength = resolved.pinLength,
                    biometricLockEnabled = resolved.biometricLockEnabled,
                    themeMode = resolved.themeMode
                )
            }
        }

    private fun decodeSenderTabOverrides(rawJson: String?): Map<String, MoveThreadTarget> {
        if (rawJson.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(rawJson)
            val result = LinkedHashMap<String, MoveThreadTarget>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val target = MoveThreadTarget.fromNameOrNull(obj.optString(k))
                if (k.isNotBlank() && target != null) {
                    result[k] = target
                }
            }
            result
        }.getOrDefault(emptyMap())
    }

    private fun decodeSenderPrivacyMap(rawJson: String?): Map<String, SenderPrivacyMode> {
        if (rawJson.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(rawJson)
            val result = LinkedHashMap<String, SenderPrivacyMode>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val mode = SenderPrivacyMode.fromNameOrDefault(obj.optString(k))
                if (k.isNotBlank() && mode != SenderPrivacyMode.DEFAULT) {
                    result[k] = mode
                }
            }
            result
        }.getOrDefault(emptyMap())
    }

    private fun decodeLongMap(rawJson: String?): Map<String, Long> {
        if (rawJson.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(rawJson)
            val result = LinkedHashMap<String, Long>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val ts = obj.optLong(k, 0L)
                if (k.isNotBlank() && ts > 0L) result[k] = ts
            }
            result
        }.getOrDefault(emptyMap())
    }

    private fun decodeDashboardTileOrder(raw: String?): List<String> {
        val parsed = if (raw.isNullOrBlank()) emptyList() else {
            raw.split(',').map { it.trim() }.filter { it in DEFAULT_DASHBOARD_TILES }.distinct()
        }
        val missing = DEFAULT_DASHBOARD_TILES.filter { it !in parsed }
        return parsed + missing
    }

    private fun decodeStringSet(raw: String?): Set<String> {
        if (raw.isNullOrBlank()) return emptySet()
        return raw.split(',').map { it.trim() }.filter { it in DEFAULT_DASHBOARD_TILES }.toSet()
    }

    suspend fun saveGeminiConfig(apiKey: String, model: String) {
        val safeModel = SecurityLockHelper.sanitizeGeminiModelName(model)
        context.dataStore.edit { prefs ->
            prefs[Keys.GEMINI_API_KEY] = apiKey.trim()
            prefs[Keys.GEMINI_MODEL] = safeModel
        }
    }

    suspend fun clearGeminiKey() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.GEMINI_API_KEY)
        }
    }

    suspend fun setAiAutoReview(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[Keys.AI_AUTO_REVIEW] = enabled }
    }

    suspend fun setStrictness(strictness: FilterStrictness) {
        context.dataStore.edit { prefs -> prefs[Keys.STRICTNESS] = strictness.name }
    }

    suspend fun setThemeMode(themeMode: ThemeMode) {
        syncPrefs.edit().putString("theme_mode_sync", themeMode.name).apply()
        context.dataStore.edit { prefs -> prefs[Keys.THEME_MODE] = themeMode.name }
    }

    suspend fun setNotifyImportantSms(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[Keys.NOTIFY_IMPORTANT] = enabled }
    }

    suspend fun setAutoMarkAdsRead(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[Keys.AUTO_MARK_ADS_READ] = enabled }
    }

    suspend fun setDeliveryReportEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[Keys.DELIVERY_REPORT] = enabled }
    }

    suspend fun setSmsSignature(signature: String) {
        context.dataStore.edit { prefs -> prefs[Keys.SMS_SIGNATURE] = signature.trim() }
    }

    suspend fun updateLastSyncTimestamp(timestamp: Long) {
        context.dataStore.edit { prefs -> prefs[Keys.LAST_SYNC] = timestamp }
    }

    suspend fun setPrivacyScreenShield(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[Keys.PRIVACY_SCREEN_SHIELD] = enabled }
    }

    suspend fun enableAppLockWithPin(pin: String) {
        val cleanPin = pin.trim().take(8)
        val (salt, hash) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val s = SecurityLockHelper.generateSaltHex()
            val h = SecurityLockHelper.hashPin(cleanPin, s)
            s to h
        }
        syncPrefs.edit()
            .putBoolean("security_sync_ready", true)
            .putBoolean("app_lock_enabled_sync", true)
            .putInt("pin_length_sync", cleanPin.length)
            .apply()
        context.dataStore.edit { prefs ->
            prefs[Keys.PIN_SALT] = salt
            prefs[Keys.PIN_HASH] = hash
            prefs[Keys.PIN_LENGTH] = cleanPin.length
            prefs[Keys.APP_LOCK_ENABLED] = true
        }
    }

    suspend fun disableAppLock() {
        syncPrefs.edit()
            .putBoolean("security_sync_ready", true)
            .putBoolean("app_lock_enabled_sync", false)
            .putBoolean("biometric_lock_enabled_sync", false)
            .putInt("pin_length_sync", 0)
            .apply()
        context.dataStore.edit { prefs ->
            prefs[Keys.APP_LOCK_ENABLED] = false
            prefs[Keys.BIOMETRIC_LOCK_ENABLED] = false
            prefs.remove(Keys.PIN_SALT)
            prefs.remove(Keys.PIN_HASH)
            prefs.remove(Keys.PIN_LENGTH)
        }
    }

    suspend fun setBiometricLockEnabled(enabled: Boolean) {
        syncPrefs.edit().putBoolean("biometric_lock_enabled_sync", enabled).apply()
        context.dataStore.edit { prefs -> prefs[Keys.BIOMETRIC_LOCK_ENABLED] = enabled }
    }

    suspend fun saveResolvedPinLength(pinLength: Int) {
        val safeLen = pinLength.coerceIn(4, 8)
        syncPrefs.edit().putInt("pin_length_sync", safeLen).apply()
        context.dataStore.edit { prefs -> prefs[Keys.PIN_LENGTH] = safeLen }
    }

    suspend fun setConfirmBeforeSend(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[Keys.CONFIRM_BEFORE_SEND] = enabled }
    }

    suspend fun setBlockLinksFromUnknown(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[Keys.BLOCK_LINKS_UNKNOWN] = enabled }
    }

    suspend fun setAlwaysTrustContacts(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[Keys.ALWAYS_TRUST_CONTACTS] = enabled }
    }

    suspend fun setAdAutoDeleteDays(days: Int) {
        val safeDays = days.coerceIn(0, 365)
        context.dataStore.edit { prefs ->
            prefs[Keys.AD_AUTO_DELETE_DAYS] = safeDays
            prefs[Keys.AD_AUTO_DELETE_ENABLED] = safeDays > 0
            if (safeDays > 0) {
                prefs[Keys.AD_AUTO_DELETE_MINUTES] = safeDays * 24 * 60
            }
        }
    }

    suspend fun setAdAutoDeleteConfig(enabled: Boolean, minutes: Int) {
        val safeMinutes = minutes.coerceIn(1, 365 * 24 * 60)
        context.dataStore.edit { prefs ->
            prefs[Keys.AD_AUTO_DELETE_ENABLED] = enabled
            prefs[Keys.AD_AUTO_DELETE_MINUTES] = safeMinutes
            prefs[Keys.AD_AUTO_DELETE_DAYS] = if (enabled) (safeMinutes / (24 * 60)).coerceAtLeast(0) else 0
        }
    }

    suspend fun setKeepScreenOn(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[Keys.KEEP_SCREEN_ON] = enabled }
    }

    suspend fun setPermissionsGuideShownAfterDefaultSms(shown: Boolean) {
        context.dataStore.edit { prefs -> prefs[Keys.PERMISSIONS_GUIDE_SHOWN_AFTER_DEFAULT_SMS] = shown }
    }

    suspend fun setDashboardUnreadTickerEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[Keys.DASHBOARD_UNREAD_TICKER_ENABLED] = enabled }
    }

    suspend fun setUnreadTickerIntervalSeconds(seconds: Int) {
        context.dataStore.edit { prefs -> prefs[Keys.UNREAD_TICKER_INTERVAL_SECONDS] = seconds.coerceIn(2, 60) }
    }

    suspend fun setUnreadNotifTickerEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[Keys.UNREAD_NOTIF_TICKER_ENABLED] = enabled }
    }

    suspend fun setUnreadNotifShowContent(showContent: Boolean) {
        context.dataStore.edit { prefs -> prefs[Keys.UNREAD_NOTIF_SHOW_CONTENT] = showContent }
    }

    suspend fun setUnreadNotifOngoing(ongoing: Boolean) {
        context.dataStore.edit { prefs -> prefs[Keys.UNREAD_NOTIF_ONGOING] = ongoing }
    }

    suspend fun setUnreadNotifPauseInDnd(pause: Boolean) {
        context.dataStore.edit { prefs -> prefs[Keys.UNREAD_NOTIF_PAUSE_IN_DND] = pause }
    }

    suspend fun setUnreadNotifFilterMode(mode: com.example.data.model.UnreadNotifFilterMode) {
        context.dataStore.edit { prefs -> prefs[Keys.UNREAD_NOTIF_FILTER_MODE] = mode.name }
    }

    suspend fun setPreferredSimSlot(slot: Int) {
        context.dataStore.edit { prefs ->
            prefs[Keys.PREFERRED_SIM_SLOT] = slot.coerceIn(com.example.sms.SimCardHelper.SIM_SLOT_ASK_EVERY_TIME, 2)
        }
    }

    suspend fun setDefaultAppInitialSyncDone(done: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.DEFAULT_APP_INITIAL_SYNC_DONE] = done
        }
    }

    suspend fun setDefaultActiveBannerDismissed(dismissed: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.DEFAULT_ACTIVE_BANNER_DISMISSED] = dismissed
        }
    }

    suspend fun setSpamReportServerUrl(url: String) {
        val validated = SecurityLockHelper.validateHttpsEndpointUrl(url).getOrElse { "" }
        context.dataStore.edit { prefs ->
            prefs[Keys.SPAM_REPORT_SERVER_URL] = validated
        }
    }

    suspend fun isDefaultAntiSpamRulesSeeded(): Boolean {
        return context.dataStore.data
            .catch { exception ->
                if (exception is IOException) emit(emptyPreferences()) else throw exception
            }
            .map { prefs -> prefs[Keys.DEFAULT_ANTI_SPAM_RULES_SEEDED] ?: false }
            .first()
    }

    suspend fun setDefaultAntiSpamRulesSeeded(seeded: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.DEFAULT_ANTI_SPAM_RULES_SEEDED] = seeded
        }
    }

    suspend fun setLastClassifierVersion(version: Int) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_CLASSIFIER_VERSION] = version
        }
    }

    suspend fun setSelectedFontKey(fontKey: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SELECTED_FONT_KEY] = fontKey
        }
    }

    suspend fun setThemeSkin(skin: AppThemeSkin) {
        context.dataStore.edit { prefs -> prefs[Keys.THEME_SKIN] = skin.name }
    }

    suspend fun setFontScale(scale: AppFontScale) {
        context.dataStore.edit { prefs -> prefs[Keys.FONT_SCALE] = scale.name }
    }

    suspend fun setCornerStyle(style: AppCornerStyle) {
        context.dataStore.edit { prefs -> prefs[Keys.CORNER_STYLE] = style.name }
    }

    suspend fun setUiDensity(density: UiDensityMode) {
        context.dataStore.edit { prefs -> prefs[Keys.UI_DENSITY] = density.name }
    }

    suspend fun setCardVisualStyle(style: CardVisualStyle) {
        context.dataStore.edit { prefs -> prefs[Keys.CARD_VISUAL_STYLE] = style.name }
    }

    suspend fun setAmoledDarkEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[Keys.AMOLED_DARK_ENABLED] = enabled }
    }

    suspend fun setChatBubbleStyle(style: ChatBubbleStyle) {
        context.dataStore.edit { prefs -> prefs[Keys.CHAT_BUBBLE_STYLE] = style.name }
    }

    suspend fun applyAppearancePreset(
        skin: AppThemeSkin,
        themeMode: ThemeMode,
        amoledDarkEnabled: Boolean,
        cornerStyle: AppCornerStyle,
        cardVisualStyle: CardVisualStyle,
        chatBubbleStyle: ChatBubbleStyle,
        fontScale: AppFontScale,
        uiDensity: UiDensityMode
    ) {
        syncPrefs.edit().putString("theme_mode_sync", themeMode.name).apply()
        context.dataStore.edit { prefs ->
            prefs[Keys.THEME_SKIN] = skin.name
            prefs[Keys.THEME_MODE] = themeMode.name
            prefs[Keys.AMOLED_DARK_ENABLED] = amoledDarkEnabled
            prefs[Keys.CORNER_STYLE] = cornerStyle.name
            prefs[Keys.CARD_VISUAL_STYLE] = cardVisualStyle.name
            prefs[Keys.CHAT_BUBBLE_STYLE] = chatBubbleStyle.name
            prefs[Keys.FONT_SCALE] = fontScale.name
            prefs[Keys.UI_DENSITY] = uiDensity.name
        }
    }

    suspend fun setDndEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[Keys.DND_ENABLED] = enabled }
    }

    suspend fun setDndQuietHours(startHour: Int, startMinute: Int, endHour: Int, endMinute: Int) {
        context.dataStore.edit { prefs ->
            prefs[Keys.DND_START_HOUR] = startHour.coerceIn(0, 23)
            prefs[Keys.DND_START_MINUTE] = startMinute.coerceIn(0, 59)
            prefs[Keys.DND_END_HOUR] = endHour.coerceIn(0, 23)
            prefs[Keys.DND_END_MINUTE] = endMinute.coerceIn(0, 59)
        }
    }

    suspend fun setHomeShortcutPrompted(prompted: Boolean) {
        context.dataStore.edit { prefs -> prefs[Keys.HOME_SHORTCUT_PROMPTED] = prompted }
    }

    suspend fun setSenderTabOverride(keys: List<String>, target: MoveThreadTarget?) {
        val cleanKeys = keys.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (cleanKeys.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = decodeSenderTabOverrides(prefs[Keys.SENDER_TAB_OVERRIDES]).toMutableMap()
            for (k in cleanKeys) {
                if (target == null) current.remove(k) else current[k] = target
            }
            val obj = JSONObject()
            for ((k, v) in current) {
                obj.put(k, v.name)
            }
            prefs[Keys.SENDER_TAB_OVERRIDES] = obj.toString()
        }
    }

    suspend fun removeSenderTabOverrides(keys: Collection<String>) {
        val cleanKeys = keys.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        if (cleanKeys.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = decodeSenderTabOverrides(prefs[Keys.SENDER_TAB_OVERRIDES]).toMutableMap()
            var removedAny = false
            for (k in cleanKeys) {
                if (current.remove(k) != null) {
                    removedAny = true
                }
            }
            if (removedAny) {
                val obj = JSONObject()
                for ((k, v) in current) {
                    obj.put(k, v.name)
                }
                prefs[Keys.SENDER_TAB_OVERRIDES] = obj.toString()
            }
        }
    }

    suspend fun saveQuickReplies(items: List<String>) {
        val currentByText = settingsFlow.first().quickReplyItems.associateBy { it.text }
        val mapped = items.mapIndexedNotNull { idx, raw ->
            val text = raw.trim()
            if (text.isEmpty()) null else currentByText[text] ?: QuickReplyItem("qr_${idx}_${text.hashCode()}", text, QuickReplyCategory.GENERAL)
        }
        saveQuickReplyItems(mapped)
    }

    suspend fun saveQuickReplyItems(items: List<QuickReplyItem>) {
        val cleaned = items.mapNotNull { item ->
            val t = item.text.trim()
            if (t.isEmpty()) null else item.copy(text = t)
        }
        val encoded = encodeQuickReplyItems(cleaned)
        context.dataStore.edit { prefs ->
            prefs[Keys.QUICK_REPLIES_JSON] = encoded
            prefs[Keys.QUICK_REPLIES_CATALOG_VERSION] = QUICK_REPLIES_CATALOG_VERSION
        }
    }

    suspend fun migrateDefaultQuickRepliesIfNeeded() {
        val preCheckVer = context.dataStore.data.first()[Keys.QUICK_REPLIES_CATALOG_VERSION] ?: 0
        if (preCheckVer >= QUICK_REPLIES_CATALOG_VERSION) return
        context.dataStore.edit { prefs ->
            val currentVer = prefs[Keys.QUICK_REPLIES_CATALOG_VERSION] ?: 0
            if (currentVer >= QUICK_REPLIES_CATALOG_VERSION) return@edit
            val existingRaw = prefs[Keys.QUICK_REPLIES_JSON]
            if (existingRaw == null) {
                prefs[Keys.QUICK_REPLIES_CATALOG_VERSION] = QUICK_REPLIES_CATALOG_VERSION
                return@edit
            }
            val existing = decodeQuickReplyItems(existingRaw)
            val existingIds = existing.map { it.id }.toSet()
            val existingTexts = existing.map { it.text.trim() }.toSet()
            val additions = DEFAULT_QUICK_REPLY_ITEMS.filter { def ->
                def.id !in existingIds && def.text.trim() !in existingTexts
            }
            if (additions.isNotEmpty()) {
                prefs[Keys.QUICK_REPLIES_JSON] = encodeQuickReplyItems(existing + additions)
            }
            prefs[Keys.QUICK_REPLIES_CATALOG_VERSION] = QUICK_REPLIES_CATALOG_VERSION
        }
    }

    suspend fun resetQuickRepliesToDefaults() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.QUICK_REPLIES_JSON)
            prefs[Keys.QUICK_REPLIES_CATALOG_VERSION] = QUICK_REPLIES_CATALOG_VERSION
        }
    }

    suspend fun resetAppearanceDefaults() {
        syncPrefs.edit().putString("theme_mode_sync", ThemeMode.LIGHT.name).apply()
        context.dataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = ThemeMode.LIGHT.name
            prefs[Keys.THEME_SKIN] = AppThemeSkin.EMERALD.name
            prefs[Keys.SELECTED_FONT_KEY] = ""
            prefs[Keys.FONT_SCALE] = AppFontScale.NORMAL.name
            prefs[Keys.CORNER_STYLE] = AppCornerStyle.STANDARD.name
            prefs[Keys.UI_DENSITY] = UiDensityMode.COMFORTABLE.name
            prefs[Keys.CARD_VISUAL_STYLE] = CardVisualStyle.OUTLINED.name
            prefs[Keys.AMOLED_DARK_ENABLED] = false
            prefs[Keys.CHAT_BUBBLE_STYLE] = ChatBubbleStyle.MODERN.name
        }
    }

    suspend fun exportSettingsToJson(): JSONObject {
        val s = settingsFlow.first()
        val overridesJson = JSONObject().apply {
            s.senderTabOverrides.forEach { (k, v) -> put(k, v.name) }
        }
        val privacyJson = JSONObject().apply {
            s.senderNotificationPrivacy.forEach { (k, v) -> put(k, v.name) }
        }
        val quickRepliesJson = JSONArray(encodeQuickReplyItems(s.quickReplyItems))
        return JSONObject().apply {
            put("geminiModel", s.geminiModel)
            put("aiAutoReviewEnabled", s.aiAutoReviewEnabled)
            put("strictness", s.strictness.name)
            put("themeMode", s.themeMode.name)
            put("notifyImportantSms", s.notifyImportantSms)
            put("autoMarkAdsRead", s.autoMarkAdsRead)
            put("deliveryReportEnabled", s.deliveryReportEnabled)
            put("smsSignature", s.smsSignature)
            put("privacyScreenShield", s.privacyScreenShield)
            put("biometricLockEnabled", s.biometricLockEnabled)
            put("confirmBeforeSend", s.confirmBeforeSend)
            put("blockLinksFromUnknown", s.blockLinksFromUnknown)
            put("alwaysTrustContacts", s.alwaysTrustContacts)
            put("adAutoDeleteDays", s.adAutoDeleteDays)
            put("adAutoDeleteEnabled", s.adAutoDeleteEnabled)
            put("adAutoDeleteMinutes", s.adAutoDeleteMinutes)
            put("keepScreenOn", s.keepScreenOn)
            put("dashboardUnreadTickerEnabled", s.dashboardUnreadTickerEnabled)
            put("unreadTickerIntervalSeconds", s.unreadTickerIntervalSeconds)
            put("unreadNotifTickerEnabled", s.unreadNotifTickerEnabled)
            put("unreadNotifShowContent", s.unreadNotifShowContent)
            put("unreadNotifOngoing", s.unreadNotifOngoing)
            put("unreadNotifPauseInDnd", s.unreadNotifPauseInDnd)
            put("unreadNotifFilterMode", s.unreadNotifFilterMode.name)
            put("preferredSimSlot", s.preferredSimSlot)
            put("spamReportServerUrl", s.spamReportServerUrl)
            put("selectedFontKey", s.selectedFontKey)
            put("themeSkin", s.themeSkin.name)
            put("fontScale", s.fontScale.name)
            put("cornerStyle", s.cornerStyle.name)
            put("uiDensity", s.uiDensity.name)
            put("cardVisualStyle", s.cardVisualStyle.name)
            put("amoledDarkEnabled", s.amoledDarkEnabled)
            put("chatBubbleStyle", s.chatBubbleStyle.name)
            put("dndEnabled", s.dndEnabled)
            put("dndStartHour", s.dndStartHour)
            put("dndStartMinute", s.dndStartMinute)
            put("dndEndHour", s.dndEndHour)
            put("dndEndMinute", s.dndEndMinute)
            put("whiteQuarantineBulkEnabled", s.whiteQuarantineBulkEnabled)
            put("otpAutoExpireHours", s.otpAutoExpireHours)
            put("otpExpireAction", s.otpExpireAction.name)
            put("autoCopyOtpOnReceive", s.autoCopyOtpOnReceive)
            put("floatingOtpOverlayEnabled", s.floatingOtpOverlayEnabled)
            put("alwaysShowOtpNotifications", s.alwaysShowOtpNotifications)
            put("communityBlocklistUrl", s.communityBlocklistUrl)
            put("autoResponderEnabled", s.autoResponderEnabled)
            put("autoResponderMessage", s.autoResponderMessage)
            put("senderNotificationPrivacy", privacyJson)
            put("dashboardTileOrder", s.dashboardTileOrder.joinToString(","))
            put("dashboardHiddenTiles", s.dashboardHiddenTiles.joinToString(","))
            put("senderTabOverrides", overridesJson)
            put("quickReplyItems", quickRepliesJson)
        }
    }

    suspend fun importSettingsFromJson(obj: JSONObject?, quickReplyCountFallback: JSONArray? = null) {
        if (obj == null && quickReplyCountFallback == null) return
        context.dataStore.edit { prefs ->
            if (obj != null) {
                obj.optString("geminiModel").takeIf { SecurityLockHelper.isValidGeminiModelName(it) }?.let {
                    prefs[Keys.GEMINI_MODEL] = it.trim()
                }
                if (obj.has("aiAutoReviewEnabled")) prefs[Keys.AI_AUTO_REVIEW] = obj.optBoolean("aiAutoReviewEnabled", true)
                if (obj.has("strictness")) prefs[Keys.STRICTNESS] = FilterStrictness.fromNameOrDefault(obj.optString("strictness")).name
                if (obj.has("themeMode")) prefs[Keys.THEME_MODE] = ThemeMode.fromNameOrDefault(obj.optString("themeMode")).name
                if (obj.has("notifyImportantSms")) prefs[Keys.NOTIFY_IMPORTANT] = obj.optBoolean("notifyImportantSms", true)
                if (obj.has("autoMarkAdsRead")) prefs[Keys.AUTO_MARK_ADS_READ] = obj.optBoolean("autoMarkAdsRead", true)
                if (obj.has("deliveryReportEnabled")) prefs[Keys.DELIVERY_REPORT] = obj.optBoolean("deliveryReportEnabled", true)
                if (obj.has("smsSignature")) prefs[Keys.SMS_SIGNATURE] = obj.optString("smsSignature").take(200)
                if (obj.has("privacyScreenShield")) prefs[Keys.PRIVACY_SCREEN_SHIELD] = obj.optBoolean("privacyScreenShield", false)
                if (obj.has("biometricLockEnabled") && (prefs[Keys.APP_LOCK_ENABLED] == true)) {
                    prefs[Keys.BIOMETRIC_LOCK_ENABLED] = obj.optBoolean("biometricLockEnabled", false)
                }
                if (obj.has("confirmBeforeSend")) prefs[Keys.CONFIRM_BEFORE_SEND] = obj.optBoolean("confirmBeforeSend", false)
                if (obj.has("blockLinksFromUnknown")) prefs[Keys.BLOCK_LINKS_UNKNOWN] = obj.optBoolean("blockLinksFromUnknown", false)
                if (obj.has("alwaysTrustContacts")) prefs[Keys.ALWAYS_TRUST_CONTACTS] = obj.optBoolean("alwaysTrustContacts", true)
                if (obj.has("adAutoDeleteDays")) prefs[Keys.AD_AUTO_DELETE_DAYS] = obj.optInt("adAutoDeleteDays", 0).coerceIn(0, 365)
                if (obj.has("adAutoDeleteEnabled")) prefs[Keys.AD_AUTO_DELETE_ENABLED] = obj.optBoolean("adAutoDeleteEnabled", false)
                if (obj.has("adAutoDeleteMinutes")) {
                    prefs[Keys.AD_AUTO_DELETE_MINUTES] = obj.optInt("adAutoDeleteMinutes", DEFAULT_AD_AUTO_DELETE_MINUTES).coerceIn(1, 365 * 24 * 60)
                }
                if (obj.has("keepScreenOn")) prefs[Keys.KEEP_SCREEN_ON] = obj.optBoolean("keepScreenOn", true)
                if (obj.has("dashboardUnreadTickerEnabled")) prefs[Keys.DASHBOARD_UNREAD_TICKER_ENABLED] = obj.optBoolean("dashboardUnreadTickerEnabled", true)
                if (obj.has("unreadTickerIntervalSeconds")) {
                    prefs[Keys.UNREAD_TICKER_INTERVAL_SECONDS] = obj.optInt("unreadTickerIntervalSeconds", DEFAULT_UNREAD_TICKER_INTERVAL_SECONDS).coerceIn(2, 60)
                }
                if (obj.has("unreadNotifTickerEnabled")) prefs[Keys.UNREAD_NOTIF_TICKER_ENABLED] = obj.optBoolean("unreadNotifTickerEnabled", false)
                if (obj.has("unreadNotifShowContent")) prefs[Keys.UNREAD_NOTIF_SHOW_CONTENT] = obj.optBoolean("unreadNotifShowContent", true)
                if (obj.has("unreadNotifOngoing")) prefs[Keys.UNREAD_NOTIF_ONGOING] = obj.optBoolean("unreadNotifOngoing", true)
                if (obj.has("unreadNotifPauseInDnd")) prefs[Keys.UNREAD_NOTIF_PAUSE_IN_DND] = obj.optBoolean("unreadNotifPauseInDnd", true)
                if (obj.has("unreadNotifFilterMode")) {
                    prefs[Keys.UNREAD_NOTIF_FILTER_MODE] = com.example.data.model.UnreadNotifFilterMode.fromNameOrDefault(obj.optString("unreadNotifFilterMode")).name
                }
                if (obj.has("preferredSimSlot")) {
                    prefs[Keys.PREFERRED_SIM_SLOT] = obj.optInt("preferredSimSlot", 0)
                        .coerceIn(com.example.sms.SimCardHelper.SIM_SLOT_ASK_EVERY_TIME, 2)
                }
                if (obj.has("spamReportServerUrl")) {
                    val safeServer = SecurityLockHelper.validateHttpsEndpointUrl(obj.optString("spamReportServerUrl"))
                        .getOrElse { "" }
                    prefs[Keys.SPAM_REPORT_SERVER_URL] = safeServer
                }
                if (obj.has("selectedFontKey")) prefs[Keys.SELECTED_FONT_KEY] = obj.optString("selectedFontKey").take(64)
                if (obj.has("themeSkin")) prefs[Keys.THEME_SKIN] = AppThemeSkin.fromNameOrDefault(obj.optString("themeSkin")).name
                if (obj.has("fontScale")) prefs[Keys.FONT_SCALE] = AppFontScale.fromNameOrDefault(obj.optString("fontScale")).name
                if (obj.has("cornerStyle")) prefs[Keys.CORNER_STYLE] = AppCornerStyle.fromNameOrDefault(obj.optString("cornerStyle")).name
                if (obj.has("uiDensity")) prefs[Keys.UI_DENSITY] = UiDensityMode.fromNameOrDefault(obj.optString("uiDensity")).name
                if (obj.has("cardVisualStyle")) prefs[Keys.CARD_VISUAL_STYLE] = CardVisualStyle.fromNameOrDefault(obj.optString("cardVisualStyle")).name
                if (obj.has("amoledDarkEnabled")) prefs[Keys.AMOLED_DARK_ENABLED] = obj.optBoolean("amoledDarkEnabled", false)
                if (obj.has("chatBubbleStyle")) prefs[Keys.CHAT_BUBBLE_STYLE] = ChatBubbleStyle.fromNameOrDefault(obj.optString("chatBubbleStyle")).name
                if (obj.has("dndEnabled")) prefs[Keys.DND_ENABLED] = obj.optBoolean("dndEnabled", false)
                if (obj.has("dndStartHour")) prefs[Keys.DND_START_HOUR] = obj.optInt("dndStartHour", 23).coerceIn(0, 23)
                if (obj.has("dndStartMinute")) prefs[Keys.DND_START_MINUTE] = obj.optInt("dndStartMinute", 0).coerceIn(0, 59)
                if (obj.has("dndEndHour")) prefs[Keys.DND_END_HOUR] = obj.optInt("dndEndHour", 7).coerceIn(0, 23)
                if (obj.has("dndEndMinute")) prefs[Keys.DND_END_MINUTE] = obj.optInt("dndEndMinute", 0).coerceIn(0, 59)
                if (obj.has("whiteQuarantineBulkEnabled")) prefs[Keys.WHITE_QUARANTINE_BULK] = obj.optBoolean("whiteQuarantineBulkEnabled", false)
                if (obj.has("otpAutoExpireHours")) prefs[Keys.OTP_AUTO_EXPIRE_HOURS] = obj.optInt("otpAutoExpireHours", 0).coerceIn(0, 720)
                if (obj.has("otpExpireAction")) prefs[Keys.OTP_EXPIRE_ACTION] = OtpExpireAction.fromNameOrDefault(obj.optString("otpExpireAction")).name
                if (obj.has("autoCopyOtpOnReceive")) prefs[Keys.AUTO_COPY_OTP] = obj.optBoolean("autoCopyOtpOnReceive", false)
                if (obj.has("floatingOtpOverlayEnabled")) prefs[Keys.FLOATING_OTP_OVERLAY] = obj.optBoolean("floatingOtpOverlayEnabled", true)
                if (obj.has("alwaysShowOtpNotifications")) prefs[Keys.ALWAYS_SHOW_OTP_NOTIFICATIONS] = obj.optBoolean("alwaysShowOtpNotifications", true)
                if (obj.has("communityBlocklistUrl")) {
                    val safeUrl = SecurityLockHelper.validateHttpsEndpointUrl(obj.optString("communityBlocklistUrl")).getOrElse { "" }
                    prefs[Keys.COMMUNITY_BLOCKLIST_URL] = safeUrl
                }
                if (obj.has("autoResponderEnabled")) prefs[Keys.AUTO_RESPONDER_ENABLED] = obj.optBoolean("autoResponderEnabled", false)
                if (obj.has("autoResponderMessage")) {
                    val msg = obj.optString("autoResponderMessage").trim().take(320)
                    if (msg.isNotBlank()) prefs[Keys.AUTO_RESPONDER_MESSAGE] = msg
                }
                obj.optJSONObject("senderNotificationPrivacy")?.let { pObj ->
                    val validated = decodeSenderPrivacyMap(pObj.toString())
                    val out = JSONObject()
                    validated.entries.take(500).forEach { (k, v) -> out.put(k, v.name) }
                    prefs[Keys.SENDER_NOTIFICATION_PRIVACY] = out.toString()
                }
                if (obj.has("dashboardTileOrder")) {
                    prefs[Keys.DASHBOARD_TILE_ORDER] = decodeDashboardTileOrder(obj.optString("dashboardTileOrder")).joinToString(",")
                }
                if (obj.has("dashboardHiddenTiles")) {
                    prefs[Keys.DASHBOARD_HIDDEN_TILES] = decodeStringSet(obj.optString("dashboardHiddenTiles")).joinToString(",")
                }
                obj.optJSONObject("senderTabOverrides")?.let { ov ->
                    val validated = decodeSenderTabOverrides(ov.toString())
                    val out = JSONObject()
                    validated.entries.take(500).forEach { (k, v) -> out.put(k, v.name) }
                    prefs[Keys.SENDER_TAB_OVERRIDES] = out.toString()
                }
                val qrArr = obj.optJSONArray("quickReplyItems") ?: quickReplyCountFallback
                if (qrArr != null) {
                    val decoded = decodeQuickReplyItems(qrArr.toString())
                    prefs[Keys.QUICK_REPLIES_JSON] = encodeQuickReplyItems(decoded)
                }
            } else if (quickReplyCountFallback != null) {
                val decoded = decodeQuickReplyItems(quickReplyCountFallback.toString())
                prefs[Keys.QUICK_REPLIES_JSON] = encodeQuickReplyItems(decoded)
            }
        }
    }

    suspend fun setWhiteQuarantineBulkEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[Keys.WHITE_QUARANTINE_BULK] = enabled }
    }

    suspend fun setOtpAutoExpireConfig(hours: Int, action: OtpExpireAction) {
        context.dataStore.edit { prefs ->
            prefs[Keys.OTP_AUTO_EXPIRE_HOURS] = hours.coerceIn(0, 720)
            prefs[Keys.OTP_EXPIRE_ACTION] = action.name
        }
    }

    suspend fun setAutoCopyOtpOnReceive(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[Keys.AUTO_COPY_OTP] = enabled }
    }

    suspend fun setFloatingOtpOverlayEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[Keys.FLOATING_OTP_OVERLAY] = enabled }
    }

    suspend fun setAlwaysShowOtpNotifications(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[Keys.ALWAYS_SHOW_OTP_NOTIFICATIONS] = enabled }
    }

    suspend fun recordOnDeviceLearningCorrection(
        normalizedSender: String,
        body: String,
        markedAsAd: Boolean
    ) {
        context.dataStore.edit { prefs ->
            val currSenders = OnDeviceLearningEngine.decodeWeights(prefs[Keys.LEARNED_SENDER_SCORES])
            val currTokens = OnDeviceLearningEngine.decodeWeights(prefs[Keys.LEARNED_TOKEN_SCORES])
            val (nextSenders, nextTokens) = OnDeviceLearningEngine.applyUserCorrection(
                currentSenderWeights = currSenders,
                currentTokenWeights = currTokens,
                normalizedSender = normalizedSender,
                body = body,
                markedAsAd = markedAsAd
            )
            prefs[Keys.LEARNED_SENDER_SCORES] = OnDeviceLearningEngine.encodeWeights(nextSenders)
            prefs[Keys.LEARNED_TOKEN_SCORES] = OnDeviceLearningEngine.encodeWeights(nextTokens)
        }
    }

    suspend fun resetOnDeviceLearning() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.LEARNED_SENDER_SCORES)
            prefs.remove(Keys.LEARNED_TOKEN_SCORES)
        }
    }

    suspend fun setCommunityBlocklistUrl(url: String) {
        val validated = SecurityLockHelper.validateHttpsEndpointUrl(url).getOrElse { "" }
        context.dataStore.edit { prefs -> prefs[Keys.COMMUNITY_BLOCKLIST_URL] = validated }
    }

    suspend fun updateCommunityBlocklistLastSync(timestamp: Long) {
        context.dataStore.edit { prefs -> prefs[Keys.COMMUNITY_BLOCKLIST_LAST_SYNC] = timestamp }
    }

    suspend fun setAutoResponderConfig(enabled: Boolean, message: String) {
        val cleanMsg = message.trim().take(320).ifBlank { DEFAULT_AUTO_RESPONDER_MESSAGE }
        context.dataStore.edit { prefs ->
            prefs[Keys.AUTO_RESPONDER_ENABLED] = enabled
            prefs[Keys.AUTO_RESPONDER_MESSAGE] = cleanMsg
        }
    }

    suspend fun recordAutoResponderSent(normalizedSender: String, timestamp: Long) {
        if (normalizedSender.isBlank()) return
        context.dataStore.edit { prefs ->
            val current = decodeLongMap(prefs[Keys.AUTO_RESPONDER_LAST_SENT]).toMutableMap()
            val cutoff = timestamp - (48L * 60L * 60L * 1000L)
            current.entries.removeAll { it.value < cutoff }
            current[normalizedSender] = timestamp
            val obj = JSONObject()
            current.entries.take(200).forEach { (k, v) -> obj.put(k, v) }
            prefs[Keys.AUTO_RESPONDER_LAST_SENT] = obj.toString()
        }
    }

    suspend fun setSenderNotificationPrivacy(normalizedSender: String, mode: SenderPrivacyMode) {
        val key = normalizedSender.trim()
        if (key.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = decodeSenderPrivacyMap(prefs[Keys.SENDER_NOTIFICATION_PRIVACY]).toMutableMap()
            if (mode == SenderPrivacyMode.DEFAULT) current.remove(key) else current[key] = mode
            val obj = JSONObject()
            current.entries.take(500).forEach { (k, v) -> obj.put(k, v.name) }
            prefs[Keys.SENDER_NOTIFICATION_PRIVACY] = obj.toString()
        }
    }

    suspend fun mergeSenderTabOverrides(additions: Map<String, MoveThreadTarget>) {
        if (additions.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = decodeSenderTabOverrides(prefs[Keys.SENDER_TAB_OVERRIDES]).toMutableMap()
            additions.forEach { (k, v) ->
                if (k.isNotBlank()) current[k.trim()] = v
            }
            val obj = JSONObject()
            current.entries.take(500).forEach { (k, v) -> obj.put(k, v.name) }
            prefs[Keys.SENDER_TAB_OVERRIDES] = obj.toString()
        }
    }

    suspend fun saveDashboardCustomization(tileOrder: List<String>, hiddenTiles: Set<String>) {
        val ordered = tileOrder.filter { it in DEFAULT_DASHBOARD_TILES }.distinct() +
            DEFAULT_DASHBOARD_TILES.filter { it !in tileOrder }
        val hiddenClean = hiddenTiles.filter { it in DEFAULT_DASHBOARD_TILES }.toSet()
        context.dataStore.edit { prefs ->
            prefs[Keys.DASHBOARD_TILE_ORDER] = ordered.joinToString(",")
            prefs[Keys.DASHBOARD_HIDDEN_TILES] = hiddenClean.joinToString(",")
        }
    }

    suspend fun resetDashboardCustomization() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.DASHBOARD_TILE_ORDER)
            prefs.remove(Keys.DASHBOARD_HIDDEN_TILES)
        }
    }

    private val syncPrefs by lazy {
        context.getSharedPreferences("separe_sync_prefs", Context.MODE_PRIVATE)
    }

    private fun syncStartupPrefsSnapshot(
        onboardingCompleted: Boolean,
        appLockEnabled: Boolean,
        pinLength: Int,
        biometricLockEnabled: Boolean,
        themeMode: ThemeMode
    ) {
        val currentReady = syncPrefs.getBoolean("security_sync_ready", false)
        val currentLock = syncPrefs.getBoolean("app_lock_enabled_sync", false)
        val currentLen = syncPrefs.getInt("pin_length_sync", 0)
        val currentBio = syncPrefs.getBoolean("biometric_lock_enabled_sync", false)
        val currentTheme = syncPrefs.getString("theme_mode_sync", null)
        val currentOnboarding = syncPrefs.getBoolean("onboarding_completed_sync", false)
        if (currentReady &&
            currentLock == appLockEnabled &&
            currentLen == pinLength &&
            currentBio == biometricLockEnabled &&
            currentTheme == themeMode.name &&
            currentOnboarding == onboardingCompleted
        ) {
            return
        }
        syncPrefs.edit()
            .putBoolean("security_sync_ready", true)
            .putBoolean("app_lock_enabled_sync", appLockEnabled)
            .putInt("pin_length_sync", pinLength.coerceIn(0, 8))
            .putBoolean("biometric_lock_enabled_sync", biometricLockEnabled)
            .putString("theme_mode_sync", themeMode.name)
            .putBoolean("onboarding_completed_sync", onboardingCompleted)
            .apply()
    }

    fun hasSyncSecuritySnapshot(): Boolean =
        syncPrefs.getBoolean("security_sync_ready", false)

    fun getInitialUserSettingsSync(): UserSettings = UserSettings(
        onboardingCompleted = isOnboardingCompletedSync(),
        appLockEnabled = syncPrefs.getBoolean("app_lock_enabled_sync", false),
        pinLength = syncPrefs.getInt("pin_length_sync", 0).coerceIn(0, 8),
        biometricLockEnabled = syncPrefs.getBoolean("biometric_lock_enabled_sync", false),
        themeMode = ThemeMode.fromNameOrDefault(syncPrefs.getString("theme_mode_sync", ThemeMode.LIGHT.name))
    )

    fun isOnboardingCompletedSync(): Boolean =
        syncPrefs.getBoolean("onboarding_completed_sync", false)

    fun setOnboardingCompletedSync(completed: Boolean) {
        syncPrefs.edit().putBoolean("onboarding_completed_sync", completed).apply()
    }

    fun getLastDeviceInboxFingerprintSync(): String =
        syncPrefs.getString("last_device_inbox_fingerprint", "").orEmpty()

    fun setLastDeviceInboxFingerprintSync(fingerprint: String) {
        syncPrefs.edit().putString("last_device_inbox_fingerprint", fingerprint).apply()
    }

    fun getLastDeviceInboxContentFingerprintSync(): String =
        syncPrefs.getString("last_device_inbox_content_fp", "").orEmpty()

    fun setLastDeviceInboxFingerprintsSync(fullFingerprint: String, contentFingerprint: String) {
        syncPrefs.edit()
            .putString("last_device_inbox_fingerprint", fullFingerprint)
            .putString("last_device_inbox_content_fp", contentFingerprint)
            .apply()
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        setOnboardingCompletedSync(completed)
        context.dataStore.edit { prefs -> prefs[Keys.ONBOARDING_COMPLETED] = completed }
    }

    fun getGuestCodeSync(): String {
        cachedGuestCodeSync?.let { return it }
        return syncPrefs.getString("guest_code_sync", "").orEmpty().trim().also {
            cachedGuestCodeSync = it
        }
    }

    suspend fun saveImmutableGuestCode(
        code: String,
        userId: Long = 0L,
        allowCanonicalServerSync: Boolean = false
    ): String {
        val clean = code.trim().uppercase()
        if (clean.isBlank()) return getGuestCodeSync()
        var resolved = clean
        context.dataStore.edit { prefs ->
            val existing = (prefs[Keys.GUEST_CODE] ?: getGuestCodeSync()).trim().uppercase()
            resolved = if (existing.isNotBlank() && !allowCanonicalServerSync) existing else clean
            prefs[Keys.GUEST_CODE] = resolved
            if (userId > 0L) {
                prefs[Keys.GUEST_USER_ID] = userId
            }
            if ((prefs[Keys.ACCOUNT_AUTH_PROVIDER] ?: "").isBlank()) {
                prefs[Keys.ACCOUNT_AUTH_PROVIDER] = "guest"
            }
        }
        cachedGuestCodeSync = resolved
        syncPrefs.edit().putString("guest_code_sync", resolved).apply()
        return resolved
    }

    suspend fun saveGuestIdentity(
        guestCode: String,
        fullName: String,
        sim1Phone: String?,
        sim2Phone: String?,
        userId: Long = 0L,
        allowCanonicalServerSync: Boolean = true
    ): String {
        val cleanCode = guestCode.trim().uppercase()
        val cleanName = fullName.trim()
        val cleanSim1 = sim1Phone?.trim().orEmpty()
        val cleanSim2 = sim2Phone?.trim().orEmpty()
        var resolved = cleanCode.ifBlank { getGuestCodeSync() }
        context.dataStore.edit { prefs ->
            if (cleanCode.isNotBlank()) {
                val existing = (prefs[Keys.GUEST_CODE] ?: getGuestCodeSync()).trim().uppercase()
                resolved = if (existing.isNotBlank() && !allowCanonicalServerSync) existing else cleanCode
                prefs[Keys.GUEST_CODE] = resolved
            }
            if (cleanName.isNotBlank()) {
                prefs[Keys.GUEST_FULL_NAME] = cleanName
            }
            if (cleanSim1.isNotBlank()) {
                prefs[Keys.GUEST_SIM1] = cleanSim1
            }
            if (cleanSim2.isNotBlank()) {
                prefs[Keys.GUEST_SIM2] = cleanSim2
            }
            if (userId > 0L) {
                prefs[Keys.GUEST_USER_ID] = userId
            }
            if ((prefs[Keys.ACCOUNT_AUTH_PROVIDER] ?: "").isBlank()) {
                prefs[Keys.ACCOUNT_AUTH_PROVIDER] = "guest"
            }
        }
        if (resolved.isNotBlank()) {
            cachedGuestCodeSync = resolved
            syncPrefs.edit().putString("guest_code_sync", resolved).apply()
        }
        return resolved
    }

    suspend fun markGuestRegistered(
        userId: Long,
        sim1Phone: String?,
        sim2Phone: String?
    ) {
        val cleanSim1 = sim1Phone?.trim().orEmpty()
        val cleanSim2 = sim2Phone?.trim().orEmpty()
        context.dataStore.edit { prefs ->
            if (userId > 0L) {
                prefs[Keys.GUEST_USER_ID] = userId
            }
            if (cleanSim1.isNotBlank()) {
                prefs[Keys.GUEST_SIM1] = cleanSim1
            }
            if (cleanSim2.isNotBlank()) {
                prefs[Keys.GUEST_SIM2] = cleanSim2
            }
            prefs[Keys.GUEST_SIM_REGISTERED] = true
            if ((prefs[Keys.ACCOUNT_AUTH_PROVIDER] ?: "").isBlank()) {
                prefs[Keys.ACCOUNT_AUTH_PROVIDER] = "guest"
            }
        }
    }

    suspend fun setSpamSyncIntervalHours(hours: Int) {
        val clamped = hours.coerceIn(1, 720)
        context.dataStore.edit { prefs ->
            prefs[Keys.SPAM_SYNC_INTERVAL_HOURS] = clamped
        }
    }

    suspend fun setSpamBankAutoSyncEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[Keys.SPAM_BANK_AUTO_SYNC_ENABLED] = enabled }
    }

    suspend fun markPeriodicSpamSyncCompleted(atMs: Long = System.currentTimeMillis()) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_PERIODIC_SPAM_SYNC_AT] = atMs
        }
    }

    suspend fun saveAccountSession(
        authToken: String,
        userId: Long,
        email: String?,
        phone: String?,
        fullName: String?,
        avatarUrl: String? = null,
        authProvider: String = "phone",
        guestCode: String? = null,
        upgradedAt: String? = null,
        appMarket: String = "bazaar"
    ) {
        val cleanGuest = guestCode?.trim()?.uppercase().orEmpty()
        context.dataStore.edit { prefs ->
            prefs[Keys.BACKEND_AUTH_TOKEN] = authToken
            prefs[Keys.ACCOUNT_USER_ID] = userId
            prefs[Keys.ACCOUNT_EMAIL] = email.orEmpty()
            prefs[Keys.ACCOUNT_PHONE] = phone.orEmpty()
            prefs[Keys.ACCOUNT_FULL_NAME] = fullName.orEmpty()
            prefs[Keys.ACCOUNT_AVATAR_URL] = avatarUrl.orEmpty()
            prefs[Keys.ACCOUNT_AUTH_PROVIDER] = authProvider.ifBlank { "phone" }
            if (appMarket.isNotBlank()) {
                prefs[Keys.ACCOUNT_APP_MARKET] = appMarket.trim().lowercase()
            }
            if (!upgradedAt.isNullOrBlank()) {
                prefs[Keys.ACCOUNT_UPGRADED_AT] = upgradedAt
            }
            if (cleanGuest.isNotBlank()) {
                prefs[Keys.GUEST_CODE] = cleanGuest
                cachedGuestCodeSync = cleanGuest
                syncPrefs.edit().putString("guest_code_sync", cleanGuest).apply()
            }
        }
    }

    suspend fun updateAccountProfile(
        email: String?,
        phone: String?,
        fullName: String?
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.ACCOUNT_EMAIL] = email.orEmpty()
            prefs[Keys.ACCOUNT_PHONE] = phone.orEmpty()
            prefs[Keys.ACCOUNT_FULL_NAME] = fullName.orEmpty()
        }
    }

    suspend fun updateEntitlementCache(
        signedEntitlementJson: String,
        syncWallMs: Long,
        syncElapsedMs: Long
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SIGNED_ENTITLEMENT_JSON] = signedEntitlementJson
            prefs[Keys.LAST_ENTITLEMENT_SYNC_WALL_MS] = syncWallMs
            prefs[Keys.LAST_ENTITLEMENT_SYNC_ELAPSED_MS] = syncElapsedMs
        }
    }

    /**
     * هدیه ورود (اشتراک Trial) فقط تا زمانی معتبر است که کاربر به حسابش وارد باشد.
     * با خروج از حساب، کش محلی entitlement هدیه پاک می‌شود تا اشتراک فوراً غیرفعال شود؛
     * اشتراک‌های خریداری‌شده دستگاه‌محور دست‌نخورده می‌مانند.
     */
    suspend fun clearEntitlementCache() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.SIGNED_ENTITLEMENT_JSON)
            prefs.remove(Keys.LAST_ENTITLEMENT_SYNC_WALL_MS)
            prefs.remove(Keys.LAST_ENTITLEMENT_SYNC_ELAPSED_MS)
        }
    }

    suspend fun updateBootstrapCache(
        plansJson: String,
        welcomeTrialDays: Int,
        spamSyncIntervalHours: Int? = null
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.CACHED_PLANS_JSON] = plansJson
            prefs[Keys.WELCOME_TRIAL_DAYS] = welcomeTrialDays.coerceIn(0, 90)
            if (spamSyncIntervalHours != null) {
                prefs[Keys.SPAM_SYNC_INTERVAL_HOURS] = spamSyncIntervalHours.coerceIn(1, 720)
            }
        }
    }

    suspend fun applyBootstrapSyncResult(
        plansJson: String,
        welcomeTrialDays: Int,
        spamSyncIntervalHours: Int? = null,
        guestUserId: Long? = null,
        guestSim1: String? = null,
        guestSim2: String? = null,
        markGuestRegistered: Boolean = false,
        signedEntitlementJson: String? = null,
        syncWallMs: Long? = null,
        syncElapsedMs: Long? = null
    ) {
        val cleanSim1 = guestSim1?.trim().orEmpty()
        val cleanSim2 = guestSim2?.trim().orEmpty()
        context.dataStore.edit { prefs ->
            prefs[Keys.CACHED_PLANS_JSON] = plansJson
            prefs[Keys.WELCOME_TRIAL_DAYS] = welcomeTrialDays.coerceIn(0, 90)
            if (spamSyncIntervalHours != null) {
                prefs[Keys.SPAM_SYNC_INTERVAL_HOURS] = spamSyncIntervalHours.coerceIn(1, 720)
            }
            if (markGuestRegistered) {
                if (guestUserId != null && guestUserId > 0L) {
                    prefs[Keys.GUEST_USER_ID] = guestUserId
                }
                if (cleanSim1.isNotBlank()) {
                    prefs[Keys.GUEST_SIM1] = cleanSim1
                }
                if (cleanSim2.isNotBlank()) {
                    prefs[Keys.GUEST_SIM2] = cleanSim2
                }
                prefs[Keys.GUEST_SIM_REGISTERED] = true
                if ((prefs[Keys.ACCOUNT_AUTH_PROVIDER] ?: "").isBlank()) {
                    prefs[Keys.ACCOUNT_AUTH_PROVIDER] = "guest"
                }
            }
            if (signedEntitlementJson != null && syncWallMs != null && syncElapsedMs != null) {
                prefs[Keys.SIGNED_ENTITLEMENT_JSON] = signedEntitlementJson
                prefs[Keys.LAST_ENTITLEMENT_SYNC_WALL_MS] = syncWallMs
                prefs[Keys.LAST_ENTITLEMENT_SYNC_ELAPSED_MS] = syncElapsedMs
            }
        }
    }

    suspend fun applyPeriodicSpamBankMetaBatch(
        vipBlocklistVersion: Int? = null,
        spamSyncIntervalHours: Int? = null,
        communityBlocklistLastSyncMs: Long? = null,
        cloudSuspiciousSenders: Collection<String>? = null,
        cloudSuspiciousPrefixes: Collection<String>? = null,
        cloudSuspiciousKeywords: Collection<String>? = null,
        cloudCategoryPrefixes: Map<String, String>? = null,
        removeTabOverrideKeys: Collection<String>? = null
    ) {
        val cleanOverrideKeys = removeTabOverrideKeys
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.toSet()
            .orEmpty()
        context.dataStore.edit { prefs ->
            if (vipBlocklistVersion != null) {
                prefs[Keys.LAST_VIP_BLOCKLIST_VERSION] = vipBlocklistVersion
            }
            if (spamSyncIntervalHours != null) {
                prefs[Keys.SPAM_SYNC_INTERVAL_HOURS] = spamSyncIntervalHours.coerceIn(1, 720)
            }
            if (communityBlocklistLastSyncMs != null) {
                prefs[Keys.COMMUNITY_BLOCKLIST_LAST_SYNC] = communityBlocklistLastSyncMs
            }
            if (cloudSuspiciousSenders != null) {
                prefs[Keys.CLOUD_SUSPICIOUS_SENDERS] = encodeStringSetToJson(cloudSuspiciousSenders)
            }
            if (cloudSuspiciousPrefixes != null) {
                prefs[Keys.CLOUD_SUSPICIOUS_PREFIXES] = encodeStringSetToJson(cloudSuspiciousPrefixes)
            }
            if (cloudSuspiciousKeywords != null) {
                prefs[Keys.CLOUD_SUSPICIOUS_KEYWORDS] = encodeStringSetToJson(cloudSuspiciousKeywords)
            }
            if (cloudCategoryPrefixes != null) {
                prefs[Keys.CLOUD_CATEGORY_PREFIXES] = encodeCategoryPrefixesToJson(cloudCategoryPrefixes)
            }
            if (cleanOverrideKeys.isNotEmpty()) {
                val current = decodeSenderTabOverrides(prefs[Keys.SENDER_TAB_OVERRIDES]).toMutableMap()
                var removedAny = false
                for (k in cleanOverrideKeys) {
                    if (current.remove(k) != null) removedAny = true
                }
                if (removedAny) {
                    val obj = JSONObject()
                    for ((k, v) in current) {
                        obj.put(k, v.name)
                    }
                    prefs[Keys.SENDER_TAB_OVERRIDES] = obj.toString()
                }
            }
        }
    }

    suspend fun savePendingBazaarPurchaseJson(json: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.PENDING_BAZAAR_PURCHASE_JSON] = json
        }
    }

    suspend fun clearPendingBazaarPurchase() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.PENDING_BAZAAR_PURCHASE_JSON)
        }
    }

    suspend fun updateLastVipBlocklistVersion(version: Int) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_VIP_BLOCKLIST_VERSION] = version
        }
    }

    suspend fun markDialogDismissed(dialogId: Long) {
        if (dialogId <= 0L) return
        context.dataStore.edit { prefs ->
            val current = (prefs[Keys.DISMISSED_DIALOG_IDS] ?: "")
                .split(',')
                .mapNotNull { it.trim().toLongOrNull() }
                .toMutableSet()
            current += dialogId
            prefs[Keys.DISMISSED_DIALOG_IDS] = current.take(100).joinToString(",")
        }
    }

    suspend fun markServerNotificationsShown(ids: Collection<Long>) {
        val validIds = ids.filter { it > 0L }
        if (validIds.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = (prefs[Keys.SHOWN_SERVER_NOTIF_IDS] ?: "")
                .split(',')
                .mapNotNull { it.trim().toLongOrNull() }
                .toMutableList()
            validIds.forEach { if (it !in current) current.add(it) }
            prefs[Keys.SHOWN_SERVER_NOTIF_IDS] = current.takeLast(200).joinToString(",")
        }
    }

    suspend fun markServerNotificationsRead(ids: Collection<Long>) {
        val validIds = ids.filter { it > 0L }
        if (validIds.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = (prefs[Keys.READ_SERVER_NOTIF_IDS] ?: "")
                .split(',')
                .mapNotNull { it.trim().toLongOrNull() }
                .toMutableList()
            validIds.forEach { if (it !in current) current.add(it) }
            prefs[Keys.READ_SERVER_NOTIF_IDS] = current.takeLast(200).joinToString(",")
        }
    }

    suspend fun clearAccountSession() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.BACKEND_AUTH_TOKEN)
            prefs.remove(Keys.ACCOUNT_USER_ID)
            prefs.remove(Keys.ACCOUNT_EMAIL)
            prefs.remove(Keys.ACCOUNT_PHONE)
            prefs.remove(Keys.ACCOUNT_FULL_NAME)
            prefs.remove(Keys.ACCOUNT_AVATAR_URL)
            // Keep GUEST_CODE & GUEST_USER_ID intact permanently across logouts
            prefs[Keys.ACCOUNT_AUTH_PROVIDER] = "guest"
        }
    }

    suspend fun addSyncedHostAdSenders(normalizedSenders: Collection<String>) {
        val clean = normalizedSenders.map { it.trim() }.filter { it.isNotBlank() }
        if (clean.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = decodeStringSetFromJson(prefs[Keys.SYNCED_HOST_AD_SENDERS]).toMutableList()
            val seen = current.toHashSet()
            clean.forEach { item ->
                if (seen.add(item)) {
                    current.add(item)
                }
            }
            val arr = org.json.JSONArray()
            current.takeLast(2000).forEach { arr.put(it) }
            prefs[Keys.SYNCED_HOST_AD_SENDERS] = arr.toString()
        }
    }

    suspend fun addSyncedHostSuspiciousSenders(normalizedSenders: Collection<String>) {
        val clean = normalizedSenders.map { it.trim() }.filter { it.isNotBlank() }
        if (clean.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = decodeStringSetFromJson(prefs[Keys.SYNCED_HOST_SUSPICIOUS_SENDERS]).toMutableList()
            val seen = current.toHashSet()
            clean.forEach { item ->
                if (seen.add(item)) {
                    current.add(item)
                }
            }
            val arr = org.json.JSONArray()
            current.takeLast(2000).forEach { arr.put(it) }
            prefs[Keys.SYNCED_HOST_SUSPICIOUS_SENDERS] = arr.toString()
        }
    }

    suspend fun saveCloudSuspiciousRules(
        senders: Collection<String>,
        prefixes: Collection<String>,
        keywords: Collection<String>
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.CLOUD_SUSPICIOUS_SENDERS] = encodeStringSetToJson(senders)
            prefs[Keys.CLOUD_SUSPICIOUS_PREFIXES] = encodeStringSetToJson(prefixes)
            prefs[Keys.CLOUD_SUSPICIOUS_KEYWORDS] = encodeStringSetToJson(keywords)
        }
    }

    suspend fun saveCloudCategoryPrefixes(prefixes: Map<String, String>) {
        context.dataStore.edit { prefs ->
            prefs[Keys.CLOUD_CATEGORY_PREFIXES] = encodeCategoryPrefixesToJson(prefixes)
        }
    }

    private fun encodeCategoryPrefixesToJson(items: Map<String, String>): String {
        val obj = org.json.JSONObject()
        items.entries.asSequence()
            .map { it.key.trim() to it.value.trim().uppercase() }
            .filter { (k, v) -> k.isNotEmpty() && v.isNotEmpty() }
            .take(3000)
            .forEach { (k, v) -> obj.put(k, v) }
        return obj.toString()
    }

    private fun decodeCategoryPrefixesFromJson(rawJson: String?): Map<String, String> {
        if (rawJson.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = org.json.JSONObject(rawJson)
            buildMap {
                for (key in obj.keys()) {
                    val v = obj.optString(key, "").trim().uppercase()
                    if (key.isNotBlank() && v.isNotBlank()) put(key, v)
                }
            }
        }.getOrDefault(emptyMap())
    }

    private fun encodeStringSetToJson(items: Collection<String>): String {
        val arr = org.json.JSONArray()
        items.asSequence().map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(3000).forEach {
            arr.put(it)
        }
        return arr.toString()
    }

    fun getApplicationContext(): Context = context.applicationContext

    fun isStoredEntitlementVipActive(settings: UserSettings): Boolean =
        EntitlementSecurity.isStoredEntitlementVipActive(context.applicationContext, settings)

    fun computeDeviceHash(): String = EntitlementSecurity.computeDeviceHash(context)

    private fun decodeStringSetFromJson(rawJson: String?): Set<String> {
        if (rawJson.isNullOrBlank()) return emptySet()
        return runCatching {
            val arr = org.json.JSONArray(rawJson)
            buildSet {
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i).trim()
                    if (v.isNotEmpty()) add(v)
                }
            }
        }.getOrDefault(emptySet())
    }
}
