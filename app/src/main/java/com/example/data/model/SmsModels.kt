package com.example.data.model

import androidx.compose.runtime.Immutable
import com.example.data.local.SmsEntity

enum class SmsCategory(
    val titleFa: String,
    val shortLabelFa: String
) {
    AD_SPAM("تبلیغات و اسپم", "تبلیغاتی"),
    BANK_IMPORTANT("بانکی و تراکنش", "بانکی"),
    OTP_SECURITY("کد تایید و امنیتی", "کد تایید"),
    BILLS("قبوض و صورتحساب", "قبض"),
    SERVICE_BILL("خدماتی و دولتی", "خدماتی"),
    PERSONAL("شخصی و عادی", "شخصی");

    companion object {
        fun fromNameOrDefault(value: String?): SmsCategory {
            return entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: PERSONAL
        }
    }
}

enum class InboxFilterTab(val titleFa: String) {
    ALL("همه"),
    FAVORITES("علاقه‌مندی‌ها"),
    CONTACTS("مخاطب‌ها"),
    NON_CONTACTS("غیرمخاطب"),
    BANK_IMPORTANT("بانکی"),
    OTP_SECURITY("کد تایید"),
    BILLS("قبوض"),
    SERVICE_BILL("خدماتی"),
    SUSPICIOUS("مشکوک و هشدار")
}

enum class SmsSortOrder(val titleFa: String, val sortModeInt: Int) {
    NEWEST("جدیدترین", 0),
    OLDEST("قدیمی‌ترین", 1),
    THIS_WEEK("این هفته", 0),
    THIS_MONTH("این ماه", 0),
    UNREAD_FIRST("خوانده‌نشده‌ها", 2)
}

enum class InboxDateFilter(val titleFa: String) {
    ALL("همه زمان‌ها"),
    TODAY("امروز"),
    THIS_WEEK("این هفته"),
    THIS_MONTH("این ماه")
}

enum class QuickReplyCategory(val titleFa: String) {
    GREETING("احوال‌پرسی و روزمره"),
    BUSY_WORK("مشغولم / کاری"),
    DND_LATER("پاسخ بعداً"),
    ADDRESS_MEETING("آدرس و قرار"),
    BANK_FINANCE("مالی و بانکی"),
    THANKS_CONFIRM("تایید و تشکر"),
    GENERAL("عمومی");

    companion object {
        fun fromNameOrDefault(value: String?): QuickReplyCategory {
            return entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: GENERAL
        }
    }
}

@Immutable
data class QuickReplyItem(
    val id: String,
    val text: String,
    val category: QuickReplyCategory = QuickReplyCategory.GENERAL
)

enum class UrlSafetyStatus {
    SAFE_VERIFIED,
    SAFE_CONTACT,
    NEUTRAL,
    SUSPICIOUS_SHORTENER,
    HIGH_RISK_PHISHING
}

@Immutable
data class LinkSafetyInfo(
    val url: String,
    val host: String,
    val status: UrlSafetyStatus,
    val labelFa: String,
    val detailFa: String
)

enum class ThemeMode(val titleFa: String) {
    SYSTEM("هماهنگ با گوشی"),
    LIGHT("تم روشن"),
    DARK("تم تاریک");

    companion object {
        fun fromNameOrDefault(value: String?): ThemeMode {
            return entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: LIGHT
        }
    }
}

enum class AppThemeSkin(
    val titleFa: String,
    val subtitleFa: String
) {
    EMERALD("زمرد پارسی", "سبز اصیل و آرامش‌بخش"),
    SAPPHIRE("لاجوردی کلاسیک", "آبی اقیانوسی و رسمی"),
    VIOLET("بنفش مدرن", "ارغوانی شیک و متمایز"),
    AMBER_SAND("کهربایی گرم", "طلایی و خاکی ملایم"),
    CRIMSON_RUBY("یاقوتی پرانرژی", "زرشکی زنده و پرکنتراست"),
    MONOCHROME("مینیمال مونوکروم", "خاکستری ساده و حرفه‌ای"),
    OCEAN_TEAL("فیروزه‌ای اقیانوسی", "فیروزه‌ای آرام و درخشان"),
    FOREST_OLIVE("زیتونی جنگلی", "سبز خاکی و طبیعی"),
    SUNSET_ROSE("مرجانی غروب", "رز گرم و دلنشین"),
    MIDNIGHT_INDIGO("سرمه‌ای شب", "نیلی عمیق و چشم‌نواز"),
    DYNAMIC("رنگ پویای سیستم", "هماهنگ با والپیپر اندروید");

    companion object {
        fun fromNameOrDefault(value: String?): AppThemeSkin {
            return entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: EMERALD
        }
    }
}

enum class AppFontScale(
    val titleFa: String,
    val multiplier: Float
) {
    SMALL("کوچک", 0.90f),
    NORMAL("استاندارد", 1.00f),
    LARGE("درشت", 1.12f),
    EXTRA_LARGE("خیلی درشت", 1.24f);

    companion object {
        fun fromNameOrDefault(value: String?): AppFontScale {
            return entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: NORMAL
        }
    }
}

enum class AppCornerStyle(val titleFa: String) {
    SHARP("تیز و رسمی"),
    STANDARD("استاندارد"),
    ROUNDED("گرد و نرم");

    companion object {
        fun fromNameOrDefault(value: String?): AppCornerStyle {
            return entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: STANDARD
        }
    }
}

enum class UiDensityMode(
    val titleFa: String,
    val cardPaddingDp: Int,
    val listSpacingDp: Int
) {
    COMPACT("فشرده", 10, 8),
    COMFORTABLE("استاندارد", 14, 12),
    SPACIOUS("باز و راحت", 18, 16);

    companion object {
        fun fromNameOrDefault(value: String?): UiDensityMode {
            return entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: COMFORTABLE
        }
    }
}

enum class CardVisualStyle(val titleFa: String) {
    OUTLINED("حاشیه‌دار واضح"),
    ELEVATED("سایه‌دار برجسته"),
    FLAT_TONAL("تخت و ملایم");

    companion object {
        fun fromNameOrDefault(value: String?): CardVisualStyle {
            return entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: OUTLINED
        }
    }
}

enum class ChatBubbleStyle(
    val titleFa: String,
    val subtitleFa: String
) {
    MODERN("مدرن با دنباله", "حباب گفتگو با گوشه جهت‌دار"),
    SOFT_PILL("حباب نرم و گرد", "گوشه‌های کاملاً گرد و لطیف"),
    CLASSIC_FLAT("کلاسیک متقارن", "کادر منظم و کلاسیک"),
    MINIMAL_OUTLINE("حاشیه‌دار مینیمال", "پس‌زمینه شفاف با حاشیه ظریف");

    companion object {
        fun fromNameOrDefault(value: String?): ChatBubbleStyle {
            return entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: MODERN
        }
    }
}

enum class ClassificationSource(val labelFa: String) {
    USER_RULE("قانون شخصی شما"),
    OFFLINE_HEURISTIC("موتور هوشمند بومی"),
    GEMINI_AI("هوش مصنوعی Gemini"),
    CLOUD_RULE("قاعده مدیر (سرور)")
}

enum class FilterStrictness(
    val titleFa: String,
    val descriptionFa: String,
    val threshold: Int
) {
    GENTLE(
        titleFa = "ملایم",
        descriptionFa = "فقط تبلیغات کاملاً قطعی (لغو۱۱، سرشماره انبوه) مسدود می‌شوند.",
        threshold = 60
    ),
    BALANCED(
        titleFa = "متعادل (پیشنهادی)",
        descriptionFa = "بهترین تعادل برای شکار تبلیغات حتی از شماره‌های موبایل، بدون خطا روی بانک.",
        threshold = 42
    ),
    STRICT(
        titleFa = "سخت‌گیرانه (بدون استثنا)",
        descriptionFa = "هر پیامک مشکوک به تبلیغ یا معرفی کالا فوراً قرنطینه می‌شود.",
        threshold = 28
    );

    companion object {
        fun fromNameOrDefault(value: String?): FilterStrictness {
            return entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: BALANCED
        }
    }
}

enum class SenderRuleType(val titleFa: String) {
    WHITELIST("فرستنده معتبر (لیست سفید)"),
    BLACKLIST("فرستنده مسدود (لیست سیاه)"),
    KEYWORD_BLOCK("کلمه کلیدی مسدود"),
    PREFIX_BLOCK("مسدودسازی پیش‌شماره/کشور"),
    REGEX_COMPOUND("قانون ترکیبی / Regex")
}

enum class OtpExpireAction(val titleFa: String) {
    ARCHIVE("بایگانی خودکار"),
    TRASH("انتقال به زباله‌دان");

    companion object {
        fun fromNameOrDefault(value: String?): OtpExpireAction {
            return entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: ARCHIVE
        }
    }
}

enum class NoteTagColor(
    val key: String,
    val titleFa: String
) {
    IMPORTANT("important", "مهم"),
    WORK("work", "کاری"),
    FOLLOW_UP("follow_up", "پیگیری شود"),
    FINANCIAL("financial", "مالی"),
    PERSONAL("personal", "شخصی");

    companion object {
        fun fromKeyOrNull(value: String?): NoteTagColor? {
            if (value.isNullOrBlank()) return null
            return entries.firstOrNull {
                it.key.equals(value.trim(), ignoreCase = true) || it.name.equals(value.trim(), ignoreCase = true)
            }
        }
    }
}

enum class SenderPrivacyMode(
    val titleFa: String,
    val subtitleFa: String
) {
    DEFAULT("پیش‌فرض برنامه", "مطابق تنظیم قفل برنامه و اعلان‌های عمومی"),
    HIDE_CONTENT("مخفی‌سازی متن در اعلان", "حتی وقتی برنامه باز است، متن پیام این فرستنده در اعلان پنهان شود"),
    FULL_CONTENT("نمایش کامل در اعلان", "نمایش کامل متن پیام در اعلان (تا زمانی که برنامه قفل نباشد)");

    companion object {
        fun fromNameOrDefault(value: String?): SenderPrivacyMode {
            return entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: DEFAULT
        }
    }
}

enum class RuleConflictSeverity {
    HIGH,
    MEDIUM
}

@Immutable
data class RuleConflictItem(
    val id: String,
    val titleFa: String,
    val descriptionFa: String,
    val severity: RuleConflictSeverity,
    val primaryRuleId: Long,
    val secondaryRuleId: Long? = null,
    val suggestedActionLabelFa: String,
    val disableOrDeleteRuleId: Long? = null
)

@Immutable
data class BackupSelectionOptions(
    val includeMessages: Boolean = true,
    val includeRules: Boolean = true,
    val includeFavorites: Boolean = true,
    val includeSimPrefs: Boolean = true,
    val includeSettings: Boolean = true,
    val includeQuickReplies: Boolean = true
) {
    val hasAnySelected: Boolean
        get() = includeMessages || includeRules || includeFavorites || includeSimPrefs || includeSettings || includeQuickReplies
}

@Immutable
data class SmsAnalysisResult(
    val isAd: Boolean,
    val category: SmsCategory,
    val confidence: Int,
    val adScore: Int,
    val protectionScore: Int,
    val triggers: List<String>,
    val normalizedBody: String,
    val deobfuscatedBody: String,
    val extractedOtp: String?,
    val source: ClassificationSource,
    val reasonFa: String,
    val needsAiReview: Boolean,
    val bankNameFa: String? = null,
    val billTypeFa: String? = null,
    val isSuspicious: Boolean = false,
    val scamWarningFa: String? = null,
    val isUrgent: Boolean = false,
    val urgencyReasonFa: String? = null,
    val forcedIsContact: Boolean? = null
)

@Immutable
data class SmsThreadSummary(
    val normalizedSender: String,
    val displayTitle: String,
    val senderAddress: String,
    val isContact: Boolean,
    val latestBody: String,
    val latestTimestamp: Long,
    val messageCount: Int,
    val unreadCount: Int,
    val category: SmsCategory,
    val extractedOtp: String?,
    val isLatestOutgoing: Boolean,
    val isPinned: Boolean,
    val isFavorite: Boolean = false,
    val hasNotes: Boolean = false,
    val hasScamWarning: Boolean = false,
    val bankNameFa: String? = null,
    val billTypeFa: String? = null,
    val chatPinnedCount: Int = 0,
    val hasMms: Boolean = false,
    val isUrgent: Boolean = false,
    val urgencyReasonFa: String? = null,
    val latestNoteTagColor: NoteTagColor? = null,
    val primarySimSlot: Int = 0,
    val primaryCarrierNameFa: String? = null,
    val isArchived: Boolean = false,
    val allMessageIds: List<String>
)

enum class SpamReportSyncStatus(val titleFa: String) {
    AWAITING_CONFIRM("در انتظار تایید شما"),
    PENDING("در صف ارسال به سرور"),
    SYNCED("ثبت‌شده در سرور"),
    FAILED("خطا در ارسال (در صف تلاش مجدد)");

    companion object {
        fun fromNameOrDefault(value: String?): SpamReportSyncStatus {
            return entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: PENDING
        }
    }
}

enum class ScheduledSmsStatus(val titleFa: String) {
    PENDING("در انتظار ارسال"),
    SENT("ارسال شده"),
    FAILED("ناموفق"),
    CANCELLED("لغو شده");

    companion object {
        fun fromNameOrDefault(value: String?): ScheduledSmsStatus {
            return entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: PENDING
        }
    }
}

enum class MoveThreadTarget(
    val titleFa: String,
    val subtitleFa: String
) {
    CONTACTS("مخاطب‌ها", "نمایش سرشماره در تب مخاطب‌ها و بخش شخصی"),
    NON_CONTACTS("غیرمخاطب", "انتقال به غیرمخاطب و حذف از لیست مخاطب‌ها"),
    BANK_IMPORTANT("بانکی و تراکنش", "انتقال به تب بانکی"),
    OTP_SECURITY("کد تایید و امنیتی", "انتقال به تب کد تایید"),
    BILLS("قبوض و صورتحساب", "انتقال به تب قبوض"),
    SERVICE_BILL("خدماتی و دولتی", "انتقال به تب خدماتی"),
    SUSPICIOUS("مشکوک و هشدار", "انتقال به تب مشکوک و هشدار کلاهبرداری"),
    AD_SPAM("تبلیغات و اسپم", "انتقال سرشماره به تب تبلیغات و مسدودسازی");

    companion object {
        fun fromNameOrNull(value: String?): MoveThreadTarget? {
            if (value.isNullOrBlank()) return null
            return entries.firstOrNull { it.name.equals(value, ignoreCase = true) }
        }
    }
}

enum class SearchScope(val titleFa: String) {
    ALL_SECTIONS("همه بخش‌ها"),
    INBOX_CLEAN("صندوق پیام‌ها"),
    BLOCKED_ADS("تبلیغات مسدودشده"),
    ARCHIVED("بایگانی گفتگوها"),
    TRASH("سطل زباله")
}

enum class SearchField(val titleFa: String) {
    ALL_FIELDS("همه بخش‌های پیام"),
    SENDER_ONLY("نام یا سرشماره"),
    BODY_ONLY("متن پیامک"),
    NOTE_ONLY("یادداشت شخصی")
}

@Immutable
data class AdvancedSearchFilter(
    val query: String = "",
    val scope: SearchScope = SearchScope.ALL_SECTIONS,
    val field: SearchField = SearchField.ALL_FIELDS,
    val category: SmsCategory? = null,
    val dateFilter: InboxDateFilter = InboxDateFilter.ALL,
    val onlyUnread: Boolean = false,
    val onlyUrgent: Boolean = false,
    val onlyWithNotes: Boolean = false
) {
    val hasActiveCriteria: Boolean
        get() = query.isNotBlank() ||
            scope != SearchScope.ALL_SECTIONS ||
            this.field != SearchField.ALL_FIELDS ||
            category != null ||
            dateFilter != InboxDateFilter.ALL ||
            onlyUnread ||
            onlyUrgent ||
            onlyWithNotes
}

@Immutable
data class AdvancedSearchThreadGroup(
    val normalizedSender: String,
    val displayTitle: String,
    val senderAddress: String,
    val latestTimestamp: Long,
    val latestBody: String,
    val latestMessageId: String,
    val category: SmsCategory,
    val matchCount: Int,
    val hasArchivedMatches: Boolean,
    val hasAdMatches: Boolean,
    val hasDeletedMatches: Boolean,
    val primarySimSlot: Int = 0,
    val primaryCarrierNameFa: String? = null,
    val matchedMessages: List<SmsEntity> = emptyList()
)

enum class UnreadNotifFilterMode(
    val titleFa: String,
    val subtitleFa: String
) {
    ALL("همه پیام‌های صندوق", "تمام پیام‌های خوانده‌نشده بخش پیام‌ها نمایش داده شوند"),
    IMPORTANT_ONLY("مخاطبین، بانکی و کد تایید", "فقط پیام‌های خوانده‌نشده مخاطبین، تراکنش‌های بانکی و OTP"),
    PERSONAL_CONTACTS("فقط مخاطبین و شخصی", "فقط پیام‌های خوانده‌نشده مخاطبین و گفتگوهای شخصی");

    companion object {
        fun fromNameOrDefault(value: String?): UnreadNotifFilterMode {
            return entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: ALL
        }
    }
}
