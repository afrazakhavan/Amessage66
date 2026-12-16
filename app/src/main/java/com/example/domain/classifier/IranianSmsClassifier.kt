package com.example.domain.classifier

import com.example.data.model.ClassificationSource
import com.example.data.model.FilterStrictness
import com.example.data.model.SenderRuleType
import com.example.data.model.SmsAnalysisResult
import com.example.data.model.SmsCategory
import com.example.security.SecurityLockHelper
import kotlin.math.max
import kotlin.math.min

data class UserRuleInput(
    val value: String,
    val type: SenderRuleType
)

/**
 * Layer 1 + Layer 2: 100% Free, High-Speed Offline Native Iranian SMS Intelligence Engine.
 * Powered by compiled Aho-Corasick multi-pattern automatons (O(text) single-pass across hundreds of rules/signals),
 * single-pass Persian/Arabic/Kurdish normalization, anti-obfuscation (separators, emojis, spacing, homoglyphs,
 * letter elongation), USSD/Finglish ad heuristics, behavioral multi-signal scoring, and strict protection for
 * Bank, OTP, Bills, Gov, Brokerage, Medical, Postal, and Contact messages.
 */
object IranianSmsClassifier {

    internal data class IndexedKeywordRule(
        val order: Int,
        val rawValue: String
    )

    private data class PromoSignal(
        val label: String,
        val weight: Int,
        val isScarcityCue: Boolean = false
    )

    private enum class ProtectKind {
        OTP,
        BILL,
        BANK,
        SERVICE_GOV,
        PERSONAL
    }

    private data class ProtectSignal(
        val label: String,
        val weight: Int,
        val kind: ProtectKind,
        val onlyIfBankCandidate: Boolean = false,
        val skipIfDiscountOrGiftCode: Boolean = false,
        val skipIfPromoBaitForClinic: Boolean = false
    )

    class CompiledClassifierContext internal constructor(
        internal val whitelistExact: Set<String>,
        internal val blacklistExact: Set<String>,
        internal val allowCompoundRules: List<Pair<String, CompoundRuleSpec>>,
        internal val blockCompoundRules: List<Pair<String, CompoundRuleSpec>>,
        internal val prefixRules: List<String>,
        private val keywordAutomaton: AhoCorasickMatcher<IndexedKeywordRule>
    ) {
        internal fun findFirstKeywordHit(searchCorpus: String): String? {
            if (keywordAutomaton.isEmpty()) return null
            var bestOrder = Int.MAX_VALUE
            var bestRaw: String? = null
            keywordAutomaton.findAllUnique(searchCorpus) { hit ->
                if (hit.order < bestOrder) {
                    bestOrder = hit.order
                    bestRaw = hit.rawValue
                }
            }
            return bestRaw
        }
    }

    private const val CONTEXT_CACHE_LIMIT = 4
    private val contextCache = LinkedHashMap<List<UserRuleInput>, CompiledClassifierContext>(CONTEXT_CACHE_LIMIT + 1, 0.75f, true)
    private val contextCacheLock = Any()

    private val cancel11Regex = Regex(
        "(?:لغو\\s*[=:\\-]?\\s*11|ارسال\\s*(?:عدد)?\\s*11|لغو\\s*پیامک|لغو\\s*عضویت|لغو\\s*ارسال|برای\\s*لغو\\s*ارسال|laghv\\s*[=:\\-]?\\s*11)"
    )
    private val discountPercentRegex = Regex("(?:\\d{1,2}\\s*%|تا\\s*\\d{1,2}\\s*درصد|\\d{1,2}\\s*درصد\\s*تخفیف)")
    private val urlOrShortlinkRegex = Regex(
        "(?:https?://|www\\.|\\b(?:b2n\\.ir|yun\\.ir|zil\\.ink|bit\\.ly|tinyurl\\.com|is\\.gd|cutt\\.ly|yek\\.link|t\\.ly|rb\\.gy|rebrand\\.ly|kutt\\.it|plink\\.ir)\\b|\\b[a-z0-9-]{2,}\\.(?:ir|com|net|org|shop|store|online)/\\S*)"
    )
    private val socialHandleRegex = Regex(
        "(?:@[a-z0-9_]{4,}|\\b(?:t\\.me|wa\\.me|rubika\\.ir|eitaa\\.com|instagram\\.com|ble\\.ir|soroush\\.app|gap\\.im)/[a-z0-9_.-]+)"
    )
    private val phoneInBodyRegex = Regex("(?:09\\d{9}|021[-\\s]?\\d{4,8}|0\\d{2,3}[-\\s]?\\d{7,8})")
    private val ussdCodeRegex = Regex("\\*[0-9]{2,5}(?:\\*[0-9]{1,6})*#")
    private val mobileSenderRegex = Regex("^09\\d{9}$")
    private val bulkGatewayPrefixRegex = Regex("^(?:0?98|0)?(?:1000|2000|3000|4000|5000|9000|999|998|98100|98200|98300|98500|021\\d{4,}|026\\d{4,})")
    private val shortCodeRegex = Regex("^\\d{4,7}$")
    private val alphanumericBrandRegex = Regex(".*[a-zA-Z]{2,}.*")

    private val promoPriceBaitRegex = Regex("""فقط\s+\d+(?:[,.\d]*)\s*(?:تومان|تومن|میلیون|هزار)""")
    private val promoUrgencyEmojiRegex = Regex("""[🔥🎁🎉🚨😱💰😍👇✅💥🛍💎✨⚡]""")
    private val maskedBankCardRegex = Regex("""(?:\d{4}\s*[*×\-]{2,8}\s*\d{4}|[*×]{4,}\d{4}|ir\d{22,24})""")
    private val spacedLettersObfuscationRegex = Regex("""(?:^|\s)[\u0600-\u06FF]\s+[\u0600-\u06FF]\s+[\u0600-\u06FF](?:\s|$|\d)""")

    private val signedAmountRegex = Regex("""[+-]\s*\d{1,3}(?:[,،.]\d{3})+""")
    private val amountOrAccountRegex = Regex("(?:ریال|تومان|حساب|شماره حساب|شماره کارت|شبا|بانک|تسهیلات|قسط|\\d{1,3}(?:[,،]\\d{3})+)")
    private val obfuscatedCharsRegex = Regex("[.*_\\-/•·~]{2,}")

    private val highWeightPromoPhrases: List<Triple<String, Int, Boolean>> = listOf(
        Triple("کد تخفیف", 42, false),
        Triple("تخفیف ویژه", 38, false),
        Triple("فروش ویژه", 38, false),
        Triple("جشنواره", 32, false),
        Triple("شگفت انگیز", 32, false),
        Triple("قرعه کشی", 35, false),
        Triple("وام فوری", 42, false),
        Triple("بدون ضامن", 36, false),
        Triple("اقساطی", 28, false),
        Triple("خرید اقساط", 34, false),
        Triple("پرداخت اقساط", 32, false),
        Triple("حراجی", 32, false),
        Triple("پیشنهاد ویژه", 34, false),
        Triple("ارسال رایگان", 30, false),
        Triple("پیک رایگان", 28, false),
        Triple("تحویل درب منزل", 26, false),
        Triple("اشانتیون", 30, false),
        Triple("هدیه نقدی", 36, false),
        Triple("شارژ هدیه", 34, false),
        Triple("کسب درآمد", 38, false),
        Triple("درآمد میلیونی", 44, false),
        Triple("درآمد دلاری", 42, false),
        Triple("ربات معامله گر", 40, false),
        Triple("سیگنال رایگان", 38, false),
        Triple("ثبت نام رایگان", 34, false),
        Triple("فرصت محدود", 30, true),
        Triple("فقط امروز", 30, true),
        Triple("فقط تا پایان امشب", 34, true),
        Triple("ظرفیت باقی مانده", 30, true),
        Triple("فروش فوری", 34, false),
        Triple("پیش فروش", 32, false),
        Triple("اقساط خودرو", 36, false),
        Triple("تحویل فوری خودرو", 38, false),
        Triple("کلینیک زیبایی", 40, false),
        Triple("کاشت مو", 40, false),
        Triple("کاشت ابرو", 38, false),
        Triple("لیزر مو", 38, false),
        Triple("میکروبلیدینگ", 36, false),
        Triple("ایمپلنت اقساطی", 38, false),
        Triple("لمینت دندان", 36, false),
        Triple("لاغری تضمینی", 42, false),
        Triple("لاغری سریع", 36, false),
        Triple("بوتاکس", 34, false),
        Triple("مشاوره رایگان", 32, false),
        Triple("تور لحظه اخری", 36, false),
        Triple("ویزای تضمینی", 38, false),
        Triple("اخذ اقامت", 36, false),
        Triple("فیلترشکن", 40, false),
        Triple("کانفیگ پرسرعت", 38, false),
        Triple("سایت شرط بندی", 44, false),
        Triple("پیش بینی فوتبال", 42, false),
        Triple("کازینو انلاین", 44, false),
        Triple("بونوس رایگان", 36, false),
        Triple("سفارش انلاین", 30, false),
        Triple("ثبت سفارش انلاین", 32, false),
        Triple("خرید انلاین", 28, false),
        Triple("نقد و اقساط", 34, false),
        Triple("بدون پیش پرداخت", 34, false),
        Triple("دریافت وام", 34, false),
        Triple("وام با چک", 36, false),
        Triple("پکیج اموزشی", 36, false),
        Triple("وبینار رایگان", 34, false),
        Triple("کد هدیه", 34, false),
        Triple("بن تخفیف", 36, false),
        Triple("بلک فرایدی", 40, false),
        Triple("بلک خط", 38, false),
        Triple("سبد خرید", 28, false),
        Triple("قسط اسنپ", 32, false),
        Triple("پرداخت قسطی", 32, false),
        Triple("کد معرف", 30, false),
        Triple("بیمه بدنه", 30, false),
        Triple("بیمه ثالث", 30, false),
        Triple("سود ماهانه", 34, false),
        Triple("سود تضمینی", 32, false),
        Triple("طلای ابشده", 32, false),
        Triple("طلای بدون اجرت", 36, false),
        Triple("بدون اجرت", 32, false),
        Triple("اجرت صفر", 34, false),
        Triple("طلافروشی", 30, false),
        Triple("مبلمان", 26, false),
        Triple("قالیشویی", 28, false),
        Triple("سیم کارت رند", 36, false),
        Triple("طراحی سایت", 32, false),
        Triple("از دست ندهید", 28, true),
        Triple("ظرفیت محدود", 30, true),
        Triple("فقط تا", 24, true),
        Triple("سرویس کولر", 28, false),
        Triple("تعمیر پکیج", 28, false),
        Triple("لوله کشی", 28, false),
        Triple("نمایندگی مجاز", 26, false),
        Triple("مشاهده محصولات", 28, false),
        Triple("خرید مستقیم از کارخانه", 34, false),
        Triple("تولیدی پوشاک", 32, false),
        Triple("عمده و تک", 30, false),
        Triple("ارسال به سراسر", 26, false),
        Triple("ارسال به تمام نقاط", 28, false),
        Triple("لینک زیر", 22, false),
        Triple("چت دیوار", 24, false),
        Triple("ارز دیجیتال", 24, false),
        Triple("شعبه جدید", 24, false),
        Triple("تخفیفها", 26, false),
        Triple("تخفیف پلکانی", 34, false),
        Triple("بسته هدیه", 34, false),
        Triple("اینترنت هدیه", 34, false),
        Triple("مکالمه رایگان", 32, false),
        Triple("بسته تخفیفی", 32, false),
        Triple("طرح تشویقی", 30, false),
        Triple("جایزه بزرگ", 34, false),
        Triple("شارژ شگفت انگیز", 34, false),
        Triple("بسته پیشنهادی", 30, false),
        Triple("مکالمه نامحدود", 26, false),
        Triple("باشگاه فیروزه ای", 24, false),
        Triple("عدد 1 را ارسال", 36, false),
        Triple("عدد 11 را ارسال", 42, false),
        // Expanded high-precision Iranian spam domains (no overlap with bank/bill/gov/OTP)
        Triple("ایردراپ رایگان", 38, false),
        Triple("تتر رایگان", 38, false),
        Triple("پراپ تریدینگ", 36, false),
        Triple("حساب پراپ", 34, false),
        Triple("سبدگردانی", 32, false),
        Triple("اموزش فارکس", 36, false),
        Triple("بروکر فارکس", 36, false),
        Triple("اموزش ترید", 34, false),
        Triple("پکیج ترید", 36, false),
        Triple("امتیاز وام", 34, false),
        Triple("فروش امتیاز وام", 38, false),
        Triple("خرید امتیاز وام", 38, false),
        Triple("سفته الکترونیک بدون", 36, false),
        Triple("کانفیگ v2ray", 38, false),
        Triple("فروش vpn", 36, false),
        Triple("خرید vpn", 34, false),
        Triple("وقت سفارت", 30, false),
        Triple("لاتاری گرین کارت", 38, false),
        Triple("پیش فروش واحد", 34, false),
        Triple("پیش فروش اپارتمان", 34, false),
        Triple("خرید و فروش ملک", 32, false),
        Triple("برج باغ", 28, false),
        Triple("حواله خودرو", 32, false),
        Triple("لیزینگ خودرو", 34, false),
        Triple("کارشناسی خودرو", 26, false),
        Triple("موبایل اقساطی", 36, false),
        Triple("ایفون اقساطی", 38, false),
        Triple("لپ تاپ اقساطی", 36, false),
        Triple("کنسول بازی اقساطی", 36, false),
        Triple("لوازم خانگی اقساطی", 36, false),
        Triple("حراج اخر فصل", 36, false),
        Triple("حراج تابستانه", 34, false),
        Triple("حراج زمستانه", 34, false),
        Triple("تزریق ژل", 36, false),
        Triple("تزریق فیلر", 36, false),
        Triple("زاویه سازی صورت", 38, false),
        Triple("هایفوتراپی", 34, false),
        Triple("پیکرتراشی", 38, false),
        Triple("لاغری موضعی", 36, false),
        Triple("کاشت ناخن", 32, false),
        Triple("اکستنشن مژه", 32, false),
        Triple("پکیج کنکور", 34, false),
        Triple("تضمین قبولی", 36, false),
        Triple("باربری و اتوبار", 30, false),
        Triple("استخدام فوری", 30, true),
        Triple("تکرار نشدنی", 28, true),
        Triple("همین الان ثبت نام", 34, true),
        Triple("takhfif vizhe", 36, false),
        Triple("foroosh vizhe", 36, false),
        Triple("foroush vizhe", 36, false),
        Triple("vam fori", 38, false),
        Triple("kharid aghsati", 34, false),
        Triple("filter shekan", 38, false)
    )

    private val wholeWordPromoKeywords: List<Pair<String, Int>> = listOf(
        "تخفیف" to 24,
        "رایگان" to 18,
        "جایزه" to 22,
        "هدیه" to 18,
        "اقساط" to 20,
        "وام" to 16,
        "فوری" to 14,
        "حراج" to 30,
        "املاک" to 26,
        "بورس" to 16,
        "سیگنال" to 24,
        "ازکی" to 18,
        "مبل" to 18,
        "فرش" to 18,
        "طلا" to 14,
        "واتساپ" to 18,
        "تلگرام" to 18,
        "اینستاگرام" to 20,
        "روبیکا" to 18,
        "ایتا" to 16,
        "دایرکت" to 22,
        "افتتاحیه" to 24,
        "فروشگاه" to 18,
        "بازنشستگان" to 22,
        "لیزینگ" to 28,
        "ایردراپ" to 30,
        "پراپ" to 22,
        "بونوس" to 28,
        "کازینو" to 34,
        "شرطبندی" to 34,
        "v2ray" to 32,
        "vpn" to 22,
        "filtershekan" to 36,
        "takhfif" to 28,
        "rayegan" to 24,
        "foroosh" to 24,
        "foroush" to 24,
        "haraj" to 28,
        "casino" to 34,
        "bonus" to 28
    )

    private val phraseMediumPromoKeywords: List<Pair<String, Int>> = listOf(
        "بن خرید" to 26,
        "ثبت نام" to 16,
        "ثبت سفارش" to 24,
        "نصب کنید" to 20,
        "تماس بگیرید" to 22,
        "شماره تماس" to 20,
        "کلیک کنید" to 24,
        "تمدید اشتراک" to 22,
        "پاسخ دهید" to 18,
        "عضو شوید" to 20,
        "ارسال پیام" to 18,
        "خرید نقدی" to 20
    )

    private val bankProtectionKeywords: List<Triple<String, Int, Boolean>> = listOf(
        Triple("موجودی", 32, false),
        Triple("مانده", 30, false),
        Triple("برداشت", 34, false),
        Triple("واریز", 34, false),
        Triple("انتقال وجه", 36, false),
        Triple("کارت به کارت", 36, false),
        Triple("شماره حساب", 30, false),
        Triple("شماره کارت", 26, false),
        Triple("تراکنش", 30, false),
        Triple("رمز پویا", 55, false),
        Triple("رمز دوم", 50, false),
        Triple("چک صیاد", 38, false),
        Triple("چک برگشتی", 36, false),
        Triple("سررسید قسط", 38, false),
        Triple("مبلغ قسط", 36, false),
        Triple("کسر قسط", 36, false),
        Triple("پرداخت قسط", 34, false),
        Triple("اقساط معوق", 36, false),
        Triple("مانده تسهیلات", 38, false),
        Triple("سررسید چک", 36, false),
        Triple("شاپرک", 32, false),
        Triple("ساتنا", 34, false),
        Triple("پایا", 30, false),
        Triple("حساب:", 26, true),
        Triple("مبلغ:", 24, true),
        Triple("کد شهاب", 32, false),
        Triple("ثبت چک", 34, false),
        Triple("تایید چک", 34, false),
        Triple("سود سپرده", 30, false),
        Triple("قسط تسهیلات", 36, false),
        Triple("بانک ملت", 28, false),
        Triple("بانک ملی", 28, false),
        Triple("بانک صادرات", 28, false),
        Triple("بانک تجارت", 28, false),
        Triple("بانک سپه", 28, false),
        Triple("بانک سامان", 28, false),
        Triple("بانک پاسارگاد", 28, false),
        Triple("بانک پارسیان", 28, false),
        Triple("بانک اینده", 28, false),
        Triple("بلوبانک", 28, false),
        Triple("بلو بانک", 28, false),
        Triple("حساب بلو", 28, false),
        Triple("بانک مسکن", 28, false),
        Triple("بانک کشاورزی", 28, false),
        Triple("بانک رفاه", 28, false),
        Triple("بانک شهر", 28, false),
        Triple("بانک دی", 26, false),
        Triple("مهر ایران", 28, false),
        Triple("بانک رسالت", 28, false),
        Triple("ویپاد", 28, false),
        Triple("موسسه ملل", 28, false)
    )

    private val otpProtectionKeywords: List<Pair<String, Int>> = listOf(
        "کد تایید" to 60,
        "کد تاییدیه" to 58,
        "کد تایید هویت" to 60,
        "کد ورود" to 60,
        "کد ثبت نام" to 58,
        "کد عضویت" to 58,
        "کد اعتبارسنجی" to 58,
        "کد اعتبار سنجی" to 58,
        "کد فعالسازی" to 58,
        "کد فعال سازی" to 58,
        "کد احراز" to 58,
        "کد امنیتی" to 56,
        "کد دوعاملی" to 58,
        "کد دو مرحله" to 58,
        "کد بازیابی" to 58,
        "کد تغییر رمز" to 58,
        "کد موقت" to 56,
        "رمز ورود" to 56,
        "رمز موقت" to 56,
        "رمز یکبار مصرف" to 62,
        "رمز عبور موقت" to 55,
        "در اختیار دیگران قرار ندهید" to 55,
        "verification code" to 60,
        "confirmation code" to 58,
        "login code" to 58,
        "auth code" to 58,
        "verify code" to 58,
        "security code" to 58,
        "passcode" to 58
    )

    private val billsProtectionKeywords: List<Pair<String, Int>> = listOf(
        "شناسه قبض" to 58,
        "شناسه پرداخت" to 58,
        "قبض برق" to 50,
        "قبض اب" to 50,
        "قبض گاز" to 50,
        "قبض تلفن" to 50,
        "قبض موبایل" to 46,
        "قبض دوره" to 48,
        "صورتحساب میان دوره" to 46,
        "صورتحساب پایان دوره" to 46,
        "صورتحساب میاندوره" to 46,
        "صورتحساب پایاندوره" to 46,
        "بدهی قبض" to 46,
        "عوارض ازادراهی" to 44,
        "قبض جریمه" to 44,
        "شرکت توزیع نیروی برق" to 46,
        "شرکت گاز" to 44,
        "اب و فاضلاب" to 44,
        "ابفا" to 44,
        "اب بها" to 46,
        "بهای اب" to 46,
        "شماره اشتراک" to 40,
        "قرائت کنتور" to 42
    )

    private val serviceGovKeywords: List<Pair<String, Int>> = listOf(
        "سامانه ثنا" to 45,
        "ابلاغیه" to 42,
        "ابلاغ الکترونیک" to 44,
        "دفتر خدمات قضایی" to 42,
        "قوه قضاییه" to 45,
        "تامین اجتماعی" to 38,
        "پلیس فتا" to 44,
        "پلیس فضای تولید" to 44,
        "پلیس +10" to 40,
        "راهور" to 38,
        "دولت من" to 38,
        "پنجره ملی خدمات" to 40,
        "ثبت احوال" to 38,
        "کارت ملی هوشمند" to 38,
        "سوء پیشینه" to 38,
        "معاینه فنی" to 36,
        "نظام وظیفه" to 36,
        "سجام" to 38,
        "سمات" to 38,
        "کارگزاری مفید" to 38,
        "کارگزاری اگاه" to 38,
        "سود سهام عدالت" to 40,
        "سازمان سنجش" to 38,
        "نسخه الکترونیک" to 36,
        "پایان اعتبار بسته" to 38,
        "حجم بسته اینترنت" to 38,
        "80% حجم بسته" to 38,
        "100% حجم بسته" to 38,
        "بسته اینترنت شما" to 38,
        "تمدید بسته" to 36,
        "طلای دیجیتال" to 40,
        "طلای 18 عیار" to 40,
        "میلی گرم طلا" to 40,
        "سفارش شما تحویل" to 40,
        "سفارش شما ثبت" to 40,
        "سفارش شما ارسال" to 40,
        "سفارش شما بسته بندی" to 40,
        "تحویل داده شد" to 38,
        "تحویل مامور توزیع" to 40,
        "کد تحویل سفارش" to 40,
        "بلیط هواپیما صادر" to 38,
        "بلیط قطار صادر" to 38,
        "مرسوله پستی" to 42,
        "پست پیشتاز" to 42,
        "کد رهگیری" to 38,
        "کد تحویل" to 36,
        "کد پیگیری" to 36,
        "تیپاکس" to 36,
        "ماهکس" to 34,
        "چاپار" to 34,
        "نوبت ویزیت" to 38,
        "نوبت دهی" to 34,
        "نوبت پزشک" to 38,
        "نوبت شما" to 34,
        "نتیجه ازمایش" to 38,
        "جواب ازمایش" to 38,
        "راننده اسنپ" to 38,
        "سفیر اسنپ" to 38,
        "سفر اسنپ" to 36,
        "سفر تپسی" to 36
    )

    private val conversationalPersonalWords = listOf(
        "سلام", "خوبی", "چطوری", "کجایی", "ممنون", "مرسی",
        "لطفا", "فردا", "زنگ بزن", "بفرست", "باشه", "میام", "رسیدم", "چشم"
    )

    private val trustedBankSenderNames = setOf(
        "MELLAT", "BANKMELLAT", "MELLATBANK", "BMI", "BMIBANK", "TEJARAT", "TEJARATBANK", "BANKTEJARAT",
        "SADERAT", "BANKSADERAT", "SAMAN", "BANKSAMAN", "PASARGAD", "BANKPASARGAD",
        "PARSIAN", "BANKPARSIAN", "AYANDEH", "SEPAH", "BANKSEPAH", "BLUBANK", "SHAHR", "REFAH",
        "MASKAN", "KESHAVARZI", "RESALAT", "B.QMEHRIRAN", "BQMEHRIRAN", "QMEHRIRAN", "MEHRIRAN",
        "ENBANK", "DAYBANK", "KARAFARIN", "SINA", "POSTBANK", "GARDESHGARI", "WEPOD", "MELAL",
        "SANA", "NAJA", "FATA", "POLICEFATA", "POST", "IRANPOST", "TIPAX",
        "TAVANIR", "ABFA", "NIGC", "BARGHEMAN", "TCI", "RAHOR"
    )

    private val trustedUtilitySenderTokens = setOf(
        "TAVANIR", "BARGHEMAN", "ABFA", "NIGC", "TCI", "RAHOR", "TAX", "1521", "30005151"
    )

    private val promoAutomaton: AhoCorasickMatcher<PromoSignal> by lazy {
        val dedup = LinkedHashMap<Pair<String, Boolean>, AhoCorasickMatcher.PatternSpec<PromoSignal>>(256)
        fun register(rawPattern: String, label: String, weight: Int, wholeWord: Boolean, isScarcity: Boolean = false) {
            val norm = PersianTextNormalizer.deobfuscate(rawPattern).lowercase()
            if (norm.isBlank()) return
            val key = norm to wholeWord
            val prev = dedup[key]
            if (prev == null || weight > prev.payload.weight) {
                dedup[key] = AhoCorasickMatcher.PatternSpec(
                    pattern = norm,
                    payload = PromoSignal(label = label, weight = weight, isScarcityCue = isScarcity),
                    wholeWordOnly = wholeWord
                )
            }
        }
        for ((phrase, weight, scarcity) in highWeightPromoPhrases) {
            register(phrase, phrase, weight, wholeWord = false, isScarcity = scarcity)
        }
        for ((kw, weight) in wholeWordPromoKeywords) {
            register(kw, kw, weight, wholeWord = true)
        }
        for ((phrase, weight) in phraseMediumPromoKeywords) {
            register(phrase, phrase, weight, wholeWord = false)
        }
        AhoCorasickMatcher.build(dedup.values.toList())
    }

    private val protectAutomaton: AhoCorasickMatcher<ProtectSignal> by lazy {
        val specs = ArrayList<AhoCorasickMatcher.PatternSpec<ProtectSignal>>(180)
        val seenKeys = HashSet<String>(180)

        fun addSpec(
            rawPattern: String,
            label: String,
            weight: Int,
            kind: ProtectKind,
            wholeWord: Boolean = false,
            onlyIfBankCandidate: Boolean = false,
            skipIfDiscountOrGiftCode: Boolean = false,
            skipIfPromoBaitForClinic: Boolean = false
        ) {
            val norm = PersianTextNormalizer.deobfuscate(rawPattern).lowercase()
            if (norm.isBlank()) return
            val key = "$norm|$wholeWord|${kind.name}"
            if (!seenKeys.add(key)) return
            specs += AhoCorasickMatcher.PatternSpec(
                pattern = norm,
                payload = ProtectSignal(
                    label = label,
                    weight = weight,
                    kind = kind,
                    onlyIfBankCandidate = onlyIfBankCandidate,
                    skipIfDiscountOrGiftCode = skipIfDiscountOrGiftCode,
                    skipIfPromoBaitForClinic = skipIfPromoBaitForClinic
                ),
                wholeWordOnly = wholeWord
            )
        }

        for ((kw, weight) in otpProtectionKeywords) {
            addSpec(kw, kw, weight, ProtectKind.OTP, skipIfDiscountOrGiftCode = true)
        }
        addSpec("otp", "otp", 50, ProtectKind.OTP, wholeWord = true, skipIfDiscountOrGiftCode = true)

        for ((kw, weight) in billsProtectionKeywords) {
            addSpec(kw, kw, weight, ProtectKind.BILL)
        }
        for ((kw, weight, bankOnly) in bankProtectionKeywords) {
            addSpec(kw, kw, weight, ProtectKind.BANK, onlyIfBankCandidate = bankOnly)
        }
        addSpec("شبا", "شبا", 26, ProtectKind.BANK, wholeWord = true)

        for ((kw, weight) in serviceGovKeywords) {
            val isClinic = (kw == "نوبت دهی" || kw == "نوبت شما")
            addSpec(kw, kw, weight, ProtectKind.SERVICE_GOV, skipIfPromoBaitForClinic = isClinic)
        }

        for (word in conversationalPersonalWords) {
            val isPhrase = word.contains(' ')
            addSpec(word, word, 0, ProtectKind.PERSONAL, wholeWord = !isPhrase)
        }

        AhoCorasickMatcher.build(specs)
    }

    fun compileContext(userRules: List<UserRuleInput>): CompiledClassifierContext {
        if (userRules.isEmpty()) {
            return EMPTY_CONTEXT
        }
        synchronized(contextCacheLock) {
            contextCache[userRules]?.let { return it }
        }

        val whitelistExact = HashSet<String>()
        val blacklistExact = HashSet<String>()
        val allowCompoundRules = ArrayList<Pair<String, CompoundRuleSpec>>()
        val blockCompoundRules = ArrayList<Pair<String, CompoundRuleSpec>>()
        val prefixRules = ArrayList<String>()
        val seenPrefixes = HashSet<String>()
        val keywordSpecs = ArrayList<AhoCorasickMatcher.PatternSpec<IndexedKeywordRule>>()

        userRules.forEachIndexed { idx, rule ->
            when (rule.type) {
                SenderRuleType.WHITELIST -> {
                    val trimmedLower = rule.value.trim().lowercase()
                    val ruleNorm = PersianTextNormalizer.normalizeSender(rule.value).lowercase()
                    if (trimmedLower.isNotEmpty()) whitelistExact.add(trimmedLower)
                    if (ruleNorm.isNotEmpty()) whitelistExact.add(ruleNorm)
                }
                SenderRuleType.BLACKLIST -> {
                    val trimmedLower = rule.value.trim().lowercase()
                    val ruleNorm = PersianTextNormalizer.normalizeSender(rule.value).lowercase()
                    if (trimmedLower.isNotEmpty()) blacklistExact.add(trimmedLower)
                    if (ruleNorm.isNotEmpty()) blacklistExact.add(ruleNorm)
                }
                SenderRuleType.PREFIX_BLOCK -> {
                    if (rule.value.isNotBlank() && seenPrefixes.add(rule.value)) {
                        prefixRules.add(rule.value)
                    }
                }
                SenderRuleType.REGEX_COMPOUND -> {
                    val spec = AdvancedRuleEngine.decodeCompoundRule(rule.value)
                    if (spec != null) {
                        if (!spec.actionBlock) {
                            allowCompoundRules.add(rule.value to spec)
                        } else {
                            blockCompoundRules.add(rule.value to spec)
                        }
                    }
                }
                SenderRuleType.KEYWORD_BLOCK -> {
                    val kwNorm = PersianTextNormalizer.cachedRuleTermLower(rule.value)
                    if (kwNorm.isNotBlank()) {
                        keywordSpecs.add(
                            AhoCorasickMatcher.PatternSpec(
                                pattern = kwNorm,
                                payload = IndexedKeywordRule(order = idx, rawValue = rule.value),
                                wholeWordOnly = false
                            )
                        )
                    }
                }
            }
        }

        val compiled = CompiledClassifierContext(
            whitelistExact = whitelistExact,
            blacklistExact = blacklistExact,
            allowCompoundRules = allowCompoundRules,
            blockCompoundRules = blockCompoundRules,
            prefixRules = prefixRules,
            keywordAutomaton = AhoCorasickMatcher.build(keywordSpecs)
        )
        synchronized(contextCacheLock) {
            contextCache[userRules.toList()] = compiled
        }
        return compiled
    }

    private val EMPTY_CONTEXT = CompiledClassifierContext(
        whitelistExact = emptySet(),
        blacklistExact = emptySet(),
        allowCompoundRules = emptyList(),
        blockCompoundRules = emptyList(),
        prefixRules = emptyList(),
        keywordAutomaton = AhoCorasickMatcher.empty()
    )

    fun classify(
        sender: String,
        body: String,
        strictness: FilterStrictness = FilterStrictness.BALANCED,
        userRules: List<UserRuleInput> = emptyList(),
        isContact: Boolean = false,
        whiteQuarantineBulkEnabled: Boolean = false,
        learnedSenderScores: Map<String, Int> = emptyMap(),
        learnedTokenScores: Map<String, Int> = emptyMap(),
        cloudCategoryPrefixes: Map<String, String> = emptyMap()
    ): SmsAnalysisResult {
        val context = if (userRules.isEmpty()) EMPTY_CONTEXT else compileContext(userRules)
        return classifyWithContext(
            context = context,
            sender = sender,
            body = body,
            strictness = strictness,
            isContact = isContact,
            whiteQuarantineBulkEnabled = whiteQuarantineBulkEnabled,
            learnedSenderScores = learnedSenderScores,
            learnedTokenScores = learnedTokenScores,
            cloudCategoryPrefixes = cloudCategoryPrefixes
        )
    }

    fun classifyWithContext(
        context: CompiledClassifierContext,
        sender: String,
        body: String,
        strictness: FilterStrictness = FilterStrictness.BALANCED,
        isContact: Boolean = false,
        whiteQuarantineBulkEnabled: Boolean = false,
        learnedSenderScores: Map<String, Int> = emptyMap(),
        learnedTokenScores: Map<String, Int> = emptyMap(),
        cloudCategoryPrefixes: Map<String, String> = emptyMap()
    ): SmsAnalysisResult {
        val pre = PersianTextNormalizer.buildPrecomputedText(sender, body)
        val normalizedSender = pre.normalizedSender
        val normalized = pre.normalized
        val deobfuscated = pre.deobfuscated
        val searchCorpus = pre.searchCorpus
        val tokenSet = pre.tokenSet
        val extractedLinks = SecurityLockHelper.extractLinksOnly(body)

        val extractedOtp = PersianTextNormalizer.extractOtpCode(normalized)
        val detectedBank = IranianEntityMetadata.detectBankNameFaPrecomputed(sender, searchCorpus, isContact)
        val detectedBill = IranianEntityMetadata.detectBillTypeFaPrecomputed(sender, searchCorpus)
        val detectedScam = IranianEntityMetadata.detectScamWarningFaPrecomputed(
            sender = sender,
            body = body,
            isContact = isContact,
            searchCorpus = searchCorpus,
            links = extractedLinks,
            normalizedSender = normalizedSender
        )
        val isMobileSender = mobileSenderRegex.matches(normalizedSender)
        // قاعده دسته‌بندی پیش‌شماره و شماره از پنل (تعریف مدیر) — اولویت بالاتر از تشخیص محلی؛
        // با هر سینک جدید دوباره روی همه پیام‌ها اعمال می‌شود تا دسته‌بندی اشتباه قبلی اصلاح شود.
        // پیش‌شماره‌های کوتاه و عمومی (مثل 98 یا 09) روی شماره‌های موبایل شخصی اعمال نمی‌شوند،
        // اما شماره‌ها/پیش‌شماره‌های اختصاصی موبایل (مانند 09383001576 / +989383001576 / 9383001576) قطعی اعمال می‌شوند.
        matchCloudRuleTarget(sender, normalizedSender, cloudCategoryPrefixes)?.let { cloudMatch ->
            return buildCloudCategoryResult(
                cloudMatch = cloudMatch,
                normalized = normalized,
                deobfuscated = deobfuscated,
                extractedOtp = extractedOtp,
                detectedBank = detectedBank,
                detectedBill = detectedBill,
                detectedScam = detectedScam,
                isContact = isContact,
                searchCorpus = searchCorpus
            )
        }
        val isOfficialBank = IranianEntityMetadata.isOfficialBankSender(sender)
        val isNonBankOfficial = IranianEntityMetadata.isKnownNonBankOfficialSender(sender)
        val hasNonBankBodyContext = !isOfficialBank && (
            IranianEntityMetadata.hasNonBankOfficialBodyContext(searchCorpus) ||
                searchCorpus.contains("لغو11") ||
                searchCorpus.contains("لغو 11") ||
                searchCorpus.contains("کد تخفیف") ||
                searchCorpus.contains("جشنواره") ||
                searchCorpus.contains("بیمه")
            )
        val canBeBankImportant = isOfficialBank || (!isNonBankOfficial && !isContact && !isMobileSender && !hasNonBankBodyContext && detectedBank != null)

        // Layer 1: O(1) & Aho-Corasick User Rules (strict priority: WHITELIST -> allow compound -> BLACKLIST -> PREFIX -> block compound -> KEYWORD)
        val senderLower = sender.trim().lowercase()
        val normSenderLower = normalizedSender.lowercase()

        if ((senderLower.isNotEmpty() && senderLower in context.whitelistExact) ||
            (normSenderLower.isNotEmpty() && normSenderLower in context.whitelistExact)
        ) {
            return buildWhitelistedResult(
                normalized = normalized,
                deobfuscated = deobfuscated,
                searchCorpus = searchCorpus,
                extractedOtp = extractedOtp,
                detectedBank = detectedBank,
                detectedBill = detectedBill,
                detectedScam = detectedScam,
                isContact = isContact,
                canBeBankImportant = canBeBankImportant,
                isOfficialBank = isOfficialBank,
                isNonBankOfficial = isNonBankOfficial,
                triggerLabel = "فرستنده در لیست سفید شما",
                reasonFa = "این فرستنده در لیست سفید شخصی شما قرار دارد.",
                confidence = 100
            )
        }

        for ((rawValue, spec) in context.allowCompoundRules) {
            if (AdvancedRuleEngine.matchesCompoundRule(spec, sender, normalizedSender, searchCorpus)) {
                return buildWhitelistedResult(
                    normalized = normalized,
                    deobfuscated = deobfuscated,
                    searchCorpus = searchCorpus,
                    extractedOtp = extractedOtp,
                    detectedBank = detectedBank,
                    detectedBill = detectedBill,
                    detectedScam = detectedScam,
                    isContact = isContact,
                    canBeBankImportant = canBeBankImportant,
                    isOfficialBank = isOfficialBank,
                    isNonBankOfficial = isNonBankOfficial,
                    triggerLabel = "استثنای قانون ترکیبی شما",
                    reasonFa = AdvancedRuleEngine.formatCompoundRuleSummaryFa(rawValue),
                    confidence = 99
                )
            }
        }

        if ((senderLower.isNotEmpty() && senderLower in context.blacklistExact) ||
            (normSenderLower.isNotEmpty() && normSenderLower in context.blacklistExact)
        ) {
            return buildBlockedUserRuleResult(
                normalized = normalized,
                deobfuscated = deobfuscated,
                detectedScam = detectedScam,
                confidence = 100,
                triggerLabel = "فرستنده در لیست سیاه / بانک گزارش‌های اسپم",
                reasonFa = "این شماره یا سرشماره در لیست مسدودی و گزارش‌های تبلیغاتی شما ثبت شده است."
            )
        }

        for (prefixRule in context.prefixRules) {
            if (AdvancedRuleEngine.matchesPrefixRule(sender, normalizedSender, prefixRule)) {
                return buildBlockedUserRuleResult(
                    normalized = normalized,
                    deobfuscated = deobfuscated,
                    detectedScam = detectedScam,
                    confidence = 99,
                    triggerLabel = AdvancedRuleEngine.formatPrefixRuleLabelFa(prefixRule),
                    reasonFa = "مطابق قانون پیش‌شماره/کشور «$prefixRule» مسدود شد."
                )
            }
        }

        for ((rawValue, spec) in context.blockCompoundRules) {
            if (AdvancedRuleEngine.matchesCompoundRule(spec, sender, normalizedSender, searchCorpus)) {
                return buildBlockedUserRuleResult(
                    normalized = normalized,
                    deobfuscated = deobfuscated,
                    detectedScam = detectedScam,
                    confidence = 99,
                    triggerLabel = "قانون ترکیبی / Regex",
                    reasonFa = AdvancedRuleEngine.formatCompoundRuleSummaryFa(rawValue)
                )
            }
        }

        context.findFirstKeywordHit(searchCorpus)?.let { matchedKeyword ->
            return buildBlockedUserRuleResult(
                normalized = normalized,
                deobfuscated = deobfuscated,
                detectedScam = detectedScam,
                confidence = 99,
                triggerLabel = "کلمه کلیدی مسدود: $matchedKeyword",
                reasonFa = "حاوی کلمه کلیدی «$matchedKeyword» از قوانین مسدودسازی شماست."
            )
        }

        // Layer 2: Native Iranian Multi-Automaton Scoring Engine
        var adScore = 0
        var protectionScore = 0
        val adTriggers = mutableListOf<String>()
        val protectTriggers = mutableListOf<String>()

        val isBulkGateway = !isMobileSender && (bulkGatewayPrefixRegex.containsMatchIn(normalizedSender) || shortCodeRegex.matches(normalizedSender))
        val isAlphaBrand = alphanumericBrandRegex.matches(sender)
        val isTrustedBankOrGovSender = IranianEntityMetadata.isTrustedBankOrGovSender(sender) ||
            trustedBankSenderNames.any { IranianEntityMetadata.matchesSenderToken(sender, it) }
        val isUtilitySender = trustedUtilitySenderTokens.any {
            IranianEntityMetadata.matchesSenderToken(sender, it)
        }

        if (isTrustedBankOrGovSender) {
            protectionScore += 36
            protectTriggers += "سرشماره رسمی شناخته‌شده"
        } else if (isBulkGateway) {
            adScore += 24
            adTriggers += "سرشماره انبوه/خدماتی ($sender)"
        } else if (isAlphaBrand) {
            adScore += 16
            adTriggers += "فرستنده تبلیغاتی/برند ($sender)"
        }

        val normalizedCollapsed = normalized.replace(" ", "")
        val deobfCollapsed = deobfuscated.replace(" ", "")
        val hasSeparatorObfuscation = (normalizedCollapsed.length - deobfCollapsed.length >= 2) &&
            obfuscatedCharsRegex.containsMatchIn(body)
        val hasSpacedLettersObfuscation = !isContact && spacedLettersObfuscationRegex.containsMatchIn(normalized)
        if (hasSeparatorObfuscation || hasSpacedLettersObfuscation) {
            adScore += 42
            adTriggers += "ترفند نقطه‌گذاری/فاصله‌گذاری ضدفیلتر"
        }

        val hasCancel11 = cancel11Regex.containsMatchIn(searchCorpus)
        if (hasCancel11) {
            adScore += 82
            adTriggers += "عبارت لغو۱۱ / لغو پیامک"
        }

        val isGoldTransactionReceipt = (
            searchCorpus.contains("طلای دیجیتال") ||
                searchCorpus.contains("میلی گرم طلا") ||
                searchCorpus.contains("طلای 18 عیار")
            ) && (searchCorpus.contains("فروش") || searchCorpus.contains("خرید") || searchCorpus.contains("کد رهگیری"))

        var promoHitCount = 0
        var scarcityCueCount = 0
        promoAutomaton.findAllUnique(searchCorpus) { hit ->
            if (hit.label == "طلا" && isGoldTransactionReceipt) return@findAllUnique
            adScore += hit.weight
            adTriggers += hit.label
            promoHitCount++
            if (hit.isScarcityCue) scarcityCueCount++
        }

        var structuralCueCount = 0
        if (isBulkGateway || isAlphaBrand) structuralCueCount++
        if (promoHitCount >= 1) structuralCueCount++
        if (scarcityCueCount >= 1) structuralCueCount++

        val hasDiscountPercent = discountPercentRegex.containsMatchIn(searchCorpus)
        if (hasDiscountPercent) {
            adScore += 28
            adTriggers += "درصد تخفیف"
            promoHitCount++
            structuralCueCount++
        }
        val hasPriceBait = promoPriceBaitRegex.containsMatchIn(searchCorpus)
        if (hasPriceBait) {
            adScore += 30
            adTriggers += "قیمت تبلیغاتی"
            promoHitCount++
            structuralCueCount++
        }
        val promoEmojiCount = promoUrgencyEmojiRegex.findAll(body).count()
        if (promoEmojiCount >= 2 && !isContact) {
            adScore += 18
            adTriggers += "ایموجی تبلیغاتی"
            structuralCueCount++
        }

        val hasOnlyOfficialLinks = extractedLinks.isNotEmpty() && extractedLinks.all { IranianEntityMetadata.isOfficialDomain(it) }
        val hasSuspiciousOrPromoLink = urlOrShortlinkRegex.containsMatchIn(searchCorpus) && !hasOnlyOfficialLinks
        if (hasSuspiciousOrPromoLink) {
            adScore += 22
            adTriggers += "لینک/لینک کوتاه"
            structuralCueCount++
        }

        val hasSocialHandle = !isContact && !isTrustedBankOrGovSender && socialHandleRegex.containsMatchIn(searchCorpus)
        if (hasSocialHandle && (isBulkGateway || isAlphaBrand || promoHitCount >= 1 || !isMobileSender || body.length >= 60)) {
            adScore += 22
            adTriggers += "آیدی/کانال شبکه اجتماعی"
            structuralCueCount++
        }

        val hasPhoneInBody = phoneInBodyRegex.containsMatchIn(normalized)
        if (hasPhoneInBody && (adScore >= 14 || isBulkGateway)) {
            adScore += 18
            adTriggers += "شماره تماس تبلیغاتی"
            structuralCueCount++
        }

        val hasPromoBait = hasCancel11 || promoHitCount >= 1
        val hasUssdPromo = !isContact &&
            !isOfficialBank &&
            ussdCodeRegex.containsMatchIn(normalized) &&
            (hasPromoBait || searchCorpus.contains("جایزه") || searchCorpus.contains("بسته") || searchCorpus.contains("طرح") || searchCorpus.contains("عضویت"))
        if (hasUssdPromo) {
            adScore += 26
            adTriggers += "کد دستوری تبلیغاتی (USSD)"
            promoHitCount++
            structuralCueCount++
        }

        val hasStrongPromoSignal = hasCancel11 ||
            (promoHitCount >= 1 && !isTrustedBankOrGovSender) ||
            (adScore >= 28 && !isTrustedBankOrGovSender)

        val hasDiscountOrGiftCode = searchCorpus.contains("کد تخفیف") || searchCorpus.contains("کد هدیه")
        var billKeywordCount = 0
        var personalGreetingHits = 0
        var hasOtpTrigger = false
        var hasBankTrigger = false
        var hasServiceTrigger = false

        protectAutomaton.findAllUnique(searchCorpus) { sig ->
            when (sig.kind) {
                ProtectKind.OTP -> {
                    if (sig.skipIfDiscountOrGiftCode && hasDiscountOrGiftCode) return@findAllUnique
                    protectionScore += sig.weight
                    protectTriggers += sig.label
                    hasOtpTrigger = true
                }
                ProtectKind.BILL -> {
                    protectionScore += sig.weight
                    protectTriggers += sig.label
                    billKeywordCount++
                }
                ProtectKind.BANK -> {
                    if (sig.onlyIfBankCandidate && !canBeBankImportant) return@findAllUnique
                    protectionScore += sig.weight
                    protectTriggers += sig.label
                    if (canBeBankImportant) hasBankTrigger = true
                }
                ProtectKind.SERVICE_GOV -> {
                    if (isContact) return@findAllUnique
                    if (sig.skipIfPromoBaitForClinic && hasPromoBait) return@findAllUnique
                    protectionScore += sig.weight
                    protectTriggers += sig.label
                    hasServiceTrigger = true
                }
                ProtectKind.PERSONAL -> {
                    personalGreetingHits++
                }
            }
        }

        if (maskedBankCardRegex.containsMatchIn(searchCorpus)) {
            protectionScore += 24
            protectTriggers += "شماره کارت/شبا بانکی"
        }

        if ((isMobileSender || isContact) && !hasCancel11 && promoHitCount == 0 && personalGreetingHits >= 1) {
            protectionScore += 24 + (personalGreetingHits * 6).coerceAtMost(18)
            protectTriggers += "مکالمه شخصی"
        }

        val hasHardBillIds = searchCorpus.contains("شناسه قبض") || searchCorpus.contains("شناسه پرداخت")
        val hasBillAmountOrPeriod = searchCorpus.contains("ریال") ||
            PersianTextNormalizer.containsWholeTermFast(searchCorpus, tokenSet, "تومان") ||
            searchCorpus.contains("مبلغ") ||
            searchCorpus.contains("بدهی") ||
            searchCorpus.contains("دوره") ||
            searchCorpus.contains("پلاک") ||
            searchCorpus.contains("مشترک")

        val isBillSignal = !hasCancel11 && (
            hasHardBillIds ||
                (detectedBill != null && !hasPromoBait && (hasHardBillIds || isUtilitySender || hasBillAmountOrPeriod || !hasStrongPromoSignal)) ||
                (billKeywordCount >= 2 && hasBillAmountOrPeriod && !hasStrongPromoSignal)
            )

        val hasAmountOrAccountContext = amountOrAccountRegex.containsMatchIn(searchCorpus)
        val hasSignedTxnAmount = signedAmountRegex.containsMatchIn(searchCorpus)
        val hasLegitInstallmentReminder = searchCorpus.contains("سررسید قسط") ||
            searchCorpus.contains("مبلغ قسط") ||
            searchCorpus.contains("کسر قسط") ||
            searchCorpus.contains("مانده تسهیلات") ||
            searchCorpus.contains("اقساط معوق")
        val hasTxnVerb = searchCorpus.contains("برداشت") ||
            searchCorpus.contains("واریز") ||
            searchCorpus.contains("مانده") ||
            searchCorpus.contains("موجودی") ||
            searchCorpus.contains("انتقال وجه") ||
            searchCorpus.contains("کارت به کارت") ||
            searchCorpus.contains("چک صیاد") ||
            searchCorpus.contains("چک برگشتی") ||
            searchCorpus.contains("ثبت چک") ||
            searchCorpus.contains("تایید چک") ||
            hasLegitInstallmentReminder ||
            searchCorpus.contains("سررسید چک") ||
            (hasSignedTxnAmount && (searchCorpus.contains("حساب") || searchCorpus.contains("کارت") || searchCorpus.contains("بانک") || detectedBank != null))

        val hasHardBankTxn = canBeBankImportant && (!hasStrongPromoSignal || hasLegitInstallmentReminder) && (
            (isOfficialBank && (hasTxnVerb || (detectedBank != null && hasAmountOrAccountContext))) ||
                (detectedBank != null && hasTxnVerb && hasAmountOrAccountContext)
            )

        val isAdvisoryWithoutOtp = extractedOtp == null &&
            (hasNonBankBodyContext || searchCorpus.contains("هشدار") || searchCorpus.contains("کلیک نکنید"))

        val hasHardOtp = (extractedOtp != null && !hasStrongPromoSignal) ||
            (!isAdvisoryWithoutOtp && (searchCorpus.contains("رمز پویا") || searchCorpus.contains("رمز یکبار مصرف")) && !hasCancel11 && !hasPromoBait)

        val hasHardOtpOrTxn = hasHardOtp || isBillSignal || hasHardBankTxn

        // Catch elongated Persian letters ("تخفیفففف", "رایگاااان") used to evade naive filters
        if (pre.hasElongationObfuscation &&
            !isContact &&
            !isTrustedBankOrGovSender &&
            !hasHardOtpOrTxn &&
            (promoHitCount >= 1 || isBulkGateway || isAlphaBrand || hasSuspiciousOrPromoLink || hasPhoneInBody)
        ) {
            adScore += 18
            adTriggers.add(minOf(1, adTriggers.size), "کشیده‌نویسی تبلیغاتی ضدفیلتر")
            structuralCueCount++
        }

        // Behavioral multi-signal synergy: when unknown non-contact sender combines multiple distinct commercial cues
        // without protective/personal/transactional signals, boost offline confidence decisively.
        if (!isContact &&
            !isTrustedBankOrGovSender &&
            !hasHardOtpOrTxn &&
            personalGreetingHits == 0 &&
            structuralCueCount >= 3 &&
            promoHitCount >= 1
        ) {
            adScore += 16
            adTriggers += "ترکیب چندگانه نشانه‌های تبلیغاتی"
        }

        val (learnedDelta, learnedTrigger) = OnDeviceLearningEngine.scoreFromLearnedModel(
            normalizedSender = normalizedSender,
            searchCorpus = searchCorpus,
            senderWeights = learnedSenderScores,
            tokenWeights = learnedTokenScores,
            tokenSet = tokenSet
        )
        if (learnedDelta > 0) {
            adScore += learnedDelta
            learnedTrigger?.let { adTriggers += it }
        } else if (learnedDelta < 0) {
            protectionScore += (-learnedDelta)
            learnedTrigger?.let { protectTriggers += it }
        }

        val netAdScore = when {
            hasHardOtpOrTxn && !hasCancel11 -> adScore - (protectionScore + 38)
            hasCancel11 -> adScore - (protectionScore / 3)
            else -> adScore - protectionScore
        }

        val isWhiteQuarantinedBulk = whiteQuarantineBulkEnabled &&
            isBulkGateway &&
            !isContact &&
            !isTrustedBankOrGovSender &&
            !isOfficialBank &&
            !isNonBankOfficial &&
            !hasHardOtpOrTxn
        if (isWhiteQuarantinedBulk) {
            adTriggers += "حالت قرنطینه سفید سرشماره‌های انبوه"
        }

        val threshold = strictness.threshold
        val isAd = when {
            hasHardOtpOrTxn && !hasCancel11 -> false
            hasCancel11 -> true
            isWhiteQuarantinedBulk -> true
            else -> netAdScore >= threshold
        }

        val category = when {
            isAd -> SmsCategory.AD_SPAM
            hasHardOtp || (extractedOtp != null) || (hasOtpTrigger && !isAdvisoryWithoutOtp) ->
                SmsCategory.OTP_SECURITY
            isBillSignal ->
                SmsCategory.BILLS
            canBeBankImportant && (hasHardBankTxn || (isOfficialBank && hasBankTrigger)) ->
                SmsCategory.BANK_IMPORTANT
            (hasServiceTrigger || isNonBankOfficial) && !isContact ->
                SmsCategory.SERVICE_BILL
            (isMobileSender || isContact) && netAdScore < threshold -> SmsCategory.PERSONAL
            protectionScore > 0 -> inferNonAdCategory(
                searchCorpus = searchCorpus,
                extractedOtp = extractedOtp,
                detectedBank = detectedBank,
                detectedBill = detectedBill,
                isContact = isContact,
                canBeBankImportant = canBeBankImportant,
                isOfficialBank = isOfficialBank,
                isNonBankOfficial = isNonBankOfficial
            )
            else -> SmsCategory.PERSONAL
        }

        val confidence = if (isAd) {
            min(99, max(62, 55 + (netAdScore - threshold) + if (hasCancel11) 25 else 0))
        } else {
            min(99, max(60, 65 + (protectionScore - adScore).coerceAtLeast(0)))
        }

        val nearThreshold = kotlin.math.abs(netAdScore - threshold) <= 22
        val borderlineMobileAd = isMobileSender && !hasHardOtpOrTxn && adScore in 14..threshold
        val unverifiedCategoryCandidate = !isContact &&
            !isTrustedBankOrGovSender &&
            !hasCancel11 &&
            !hasHardOtp &&
            (confidence < 88 ||
                (category == SmsCategory.BILLS && !hasHardBillIds) ||
                (category == SmsCategory.BANK_IMPORTANT && !hasHardBankTxn) ||
                (category == SmsCategory.SERVICE_BILL && hasPromoBait) ||
                ((isBulkGateway || isAlphaBrand) && category == SmsCategory.PERSONAL))
        val needsAiReview = (nearThreshold || borderlineMobileAd || unverifiedCategoryCandidate) && !hasCancel11 && !hasHardOtpOrTxn

        val distinctTriggers = (if (isAd) adTriggers else protectTriggers)
            .distinct()
            .take(5)

        val reasonFa = buildReasonFa(
            isAd = isAd,
            category = category,
            triggers = distinctTriggers,
            isMobileSender = isMobileSender,
            hasCancel11 = hasCancel11
        )
        val urgency = UrgencyAnalyzer.detectUrgency(
            searchCorpus = searchCorpus,
            isAd = isAd,
            isContact = isContact,
            category = category
        )

        return SmsAnalysisResult(
            isAd = isAd,
            category = category,
            confidence = confidence,
            adScore = max(0, netAdScore),
            protectionScore = protectionScore,
            triggers = distinctTriggers,
            normalizedBody = normalized,
            deobfuscatedBody = deobfuscated,
            extractedOtp = if (isAd) null else extractedOtp,
            source = ClassificationSource.OFFLINE_HEURISTIC,
            reasonFa = reasonFa,
            needsAiReview = needsAiReview,
            bankNameFa = if (category == SmsCategory.BANK_IMPORTANT || isOfficialBank) detectedBank else null,
            billTypeFa = if (isAd) null else detectedBill,
            isSuspicious = detectedScam != null,
            scamWarningFa = detectedScam,
            isUrgent = urgency.isUrgent,
            urgencyReasonFa = urgency.reasonFa
        )
    }

    private data class ExpandedCloudToken(
        val variants: List<String>,
        val specificity: Int,
        val isMobileNumberLike: Boolean
    )

    private fun expandCloudTokenVariants(raw: String): ExpandedCloudToken {
        val stripped = PersianTextNormalizer.normalizeDigits(raw)
            .replace(Regex("[\\u200B-\\u200F\\u202A-\\u202E\\u2066-\\u2069\\u00AD\\uFEFF]"), "")
            .trim()
            .lowercase()
        val compact = stripped.replace(Regex("[\\s\\-_().]"), "")
        if (compact.isEmpty()) {
            return ExpandedCloudToken(emptyList(), 0, false)
        }

        val variants = linkedSetOf<String>()
        if (stripped.length >= 2) variants.add(stripped)
        if (compact.length >= 2) variants.add(compact)

        var specificity = compact.length
        var mobileLike = false
        val isNumericLike = compact.matches(Regex("^\\+?\\d+$"))

        if (isNumericLike) {
            val rawDigits = compact.removePrefix("+")
            if (rawDigits.length >= 2) variants.add(rawDigits)

            val tail: String? = when {
                compact.startsWith("+98") && compact.length > 3 -> compact.substring(3)
                rawDigits.startsWith("0098") && rawDigits.length > 4 -> rawDigits.substring(4)
                rawDigits.startsWith("098") && rawDigits.length >= 6 -> rawDigits.substring(3)
                rawDigits.startsWith("98") && rawDigits.length >= 6 -> rawDigits.substring(2)
                rawDigits.startsWith("09") && rawDigits.length >= 4 -> rawDigits.substring(1)
                rawDigits.startsWith("9") && !rawDigits.startsWith("98") && rawDigits.length >= 6 -> rawDigits
                rawDigits.startsWith("0") && !rawDigits.startsWith("00") && rawDigits.length >= 4 -> rawDigits.substring(1)
                else -> null
            }

            if (tail != null && tail.length >= 2) {
                variants.add(tail)
                variants.add("0$tail")
                variants.add("98$tail")
                variants.add("+98$tail")
                variants.add("0098$tail")
                variants.add("098$tail")
                specificity = tail.length
                mobileLike = tail.startsWith("9") && tail.length >= 10
            } else {
                specificity = rawDigits.length
                if (rawDigits.length >= 4 && !rawDigits.startsWith("0") && !rawDigits.startsWith("9")) {
                    variants.add("0$rawDigits")
                    variants.add("98$rawDigits")
                    variants.add("+98$rawDigits")
                    variants.add("0098$rawDigits")
                    variants.add("098$rawDigits")
                }
            }

            if (rawDigits.startsWith("98") && rawDigits.length > 4) {
                val without98 = rawDigits.substring(2)
                variants.add(without98)
                variants.add("0$without98")
                variants.add("+$rawDigits")
                variants.add("00$rawDigits")
                variants.add("0$rawDigits")
            }
        }

        val filtered = variants.filter { it.length >= 2 }
        return ExpandedCloudToken(
            variants = filtered,
            specificity = specificity,
            isMobileNumberLike = mobileLike
        )
    }

    data class CloudCategoryMatch(
        val ruleCategory: String,
        val category: SmsCategory,
        val isAd: Boolean = false,
        val isSuspicious: Boolean = false,
        val forcedIsContact: Boolean? = null
    )

    private fun parseCloudRuleTarget(rawCategory: String): CloudCategoryMatch? {
        return when (rawCategory.trim().uppercase()) {
            "BANK_IMPORTANT" -> CloudCategoryMatch(
                ruleCategory = "BANK_IMPORTANT",
                category = SmsCategory.BANK_IMPORTANT,
                forcedIsContact = false
            )
            "BILLS" -> CloudCategoryMatch(
                ruleCategory = "BILLS",
                category = SmsCategory.BILLS,
                forcedIsContact = false
            )
            "SERVICE_BILL" -> CloudCategoryMatch(
                ruleCategory = "SERVICE_BILL",
                category = SmsCategory.SERVICE_BILL,
                forcedIsContact = false
            )
            "OTP_SECURITY" -> CloudCategoryMatch(
                ruleCategory = "OTP_SECURITY",
                category = SmsCategory.OTP_SECURITY,
                forcedIsContact = false
            )
            "CONTACTS" -> CloudCategoryMatch(
                ruleCategory = "CONTACTS",
                category = SmsCategory.PERSONAL,
                forcedIsContact = true
            )
            "NON_CONTACTS" -> CloudCategoryMatch(
                ruleCategory = "NON_CONTACTS",
                category = SmsCategory.PERSONAL,
                forcedIsContact = false
            )
            "SUSPICIOUS" -> CloudCategoryMatch(
                ruleCategory = "SUSPICIOUS",
                category = SmsCategory.PERSONAL,
                isSuspicious = true,
                forcedIsContact = false
            )
            "AD_SPAM" -> CloudCategoryMatch(
                ruleCategory = "AD_SPAM",
                category = SmsCategory.AD_SPAM,
                isAd = true,
                forcedIsContact = false
            )
            "PERSONAL" -> CloudCategoryMatch(
                ruleCategory = "PERSONAL",
                category = SmsCategory.PERSONAL,
                forcedIsContact = null
            )
            else -> null
        }
    }

    fun matchCloudRuleTarget(
        sender: String,
        normalizedSender: String,
        cloudCategoryPrefixes: Map<String, String>
    ): CloudCategoryMatch? {
        if (cloudCategoryPrefixes.isEmpty()) return null
        val senderExpandedRaw = expandCloudTokenVariants(sender)
        val senderExpandedNorm = expandCloudTokenVariants(normalizedSender)
        val senderVariants = (senderExpandedRaw.variants + senderExpandedNorm.variants).distinct()
        if (senderVariants.isEmpty()) return null

        val isMobileLikeSender = senderExpandedRaw.isMobileNumberLike ||
            senderExpandedNorm.isMobileNumberLike ||
            mobileSenderRegex.matches(normalizedSender) ||
            senderVariants.any { it.matches(Regex("^09\\d{9}$")) }

        var bestCategory: String? = null
        var bestSpecificity = -1

        for ((prefix, categoryName) in cloudCategoryPrefixes) {
            val prefixExpanded = expandCloudTokenVariants(prefix)
            if (prefixExpanded.variants.isEmpty()) continue
            val isNumericPrefix = prefixExpanded.variants.all { it.removePrefix("+").all { ch -> ch.isDigit() } }
            // شماره‌های موبایل شخصی فقط با شماره/پیش‌شماره اختصاصی (حداقل ۶ رقم هسته، مثل 09383001576) تطبیق داده می‌شوند
            // و با پیش‌شماره‌های کوتاه/عمومی مثل «98» یا «09» تغییر دسته نمی‌دهند.
            if (isMobileLikeSender && isNumericPrefix && prefixExpanded.specificity < 6) {
                continue
            }

            val matched = senderVariants.any { sVar ->
                prefixExpanded.variants.any { pVar -> sVar.startsWith(pVar) }
            }
            if (matched && prefixExpanded.specificity > bestSpecificity) {
                bestSpecificity = prefixExpanded.specificity
                bestCategory = categoryName
            }
        }

        val chosen = bestCategory ?: return null
        return parseCloudRuleTarget(chosen)
    }

    fun matchCloudCategoryPrefix(
        sender: String,
        normalizedSender: String,
        cloudCategoryPrefixes: Map<String, String>
    ): SmsCategory? {
        return matchCloudRuleTarget(sender, normalizedSender, cloudCategoryPrefixes)?.category
    }

    private fun buildCloudCategoryResult(
        cloudMatch: CloudCategoryMatch,
        normalized: String,
        deobfuscated: String,
        extractedOtp: String?,
        detectedBank: String?,
        detectedBill: String?,
        detectedScam: String?,
        isContact: Boolean,
        searchCorpus: String
    ): SmsAnalysisResult {
        val forcedCategory = cloudMatch.category
        val effectiveIsAd = cloudMatch.isAd
        val effectiveIsContact = cloudMatch.forcedIsContact ?: isContact
        val effectiveIsSuspicious = cloudMatch.isSuspicious || (!effectiveIsAd && detectedScam != null)
        val effectiveScamWarning = when {
            cloudMatch.isSuspicious -> "طبق تعریف مدیر، این شماره/سرشماره در دسته مشکوک و هشدار قرار دارد."
            !effectiveIsAd -> detectedScam
            else -> null
        }
        val urgency = UrgencyAnalyzer.detectUrgency(
            searchCorpus,
            isAd = effectiveIsAd,
            isContact = effectiveIsContact,
            category = forcedCategory
        )
        return SmsAnalysisResult(
            isAd = effectiveIsAd,
            category = forcedCategory,
            confidence = 98,
            adScore = if (effectiveIsAd) 98 else 0,
            protectionScore = if (effectiveIsAd) 0 else 98,
            triggers = listOf("CLOUD_CATEGORY_PREFIX"),
            normalizedBody = normalized,
            deobfuscatedBody = deobfuscated,
            extractedOtp = if (effectiveIsAd) null else extractedOtp,
            source = ClassificationSource.CLOUD_RULE,
            reasonFa = when (cloudMatch.ruleCategory) {
                "BANK_IMPORTANT" -> "طبق تعریف مدیر، این سرشماره/شماره در بخش بانکی دسته‌بندی شد."
                "BILLS" -> "طبق تعریف مدیر، این سرشماره/شماره در بخش قبوض و صورتحساب دسته‌بندی شد."
                "SERVICE_BILL" -> "طبق تعریف مدیر، این سرشماره/شماره در بخش خدماتی/دولتی دسته‌بندی شد."
                "OTP_SECURITY" -> "طبق تعریف مدیر، این سرشماره/شماره در بخش کد تایید و امنیتی دسته‌بندی شد."
                "CONTACTS" -> "طبق تعریف مدیر، این سرشماره/شماره در بخش مخاطب‌ها دسته‌بندی شد."
                "NON_CONTACTS" -> "طبق تعریف مدیر، این سرشماره/شماره در بخش غیرمخاطب دسته‌بندی شد."
                "SUSPICIOUS" -> "طبق تعریف مدیر، این سرشماره/شماره در بخش مشکوک و هشدار دسته‌بندی شد."
                "AD_SPAM" -> "طبق تعریف مدیر، این سرشماره/شماره در بخش تبلیغات و اسپم مسدود شد."
                else -> "طبق تعریف مدیر، این سرشماره/شماره در بخش شخصی دسته‌بندی شد."
            },
            needsAiReview = false,
            bankNameFa = if (!effectiveIsAd && forcedCategory == SmsCategory.BANK_IMPORTANT) detectedBank else null,
            billTypeFa = if (!effectiveIsAd && forcedCategory == SmsCategory.BILLS) detectedBill else null,
            isSuspicious = effectiveIsSuspicious,
            scamWarningFa = effectiveScamWarning,
            isUrgent = if (effectiveIsAd) false else urgency.isUrgent,
            urgencyReasonFa = if (effectiveIsAd) null else urgency.reasonFa,
            forcedIsContact = cloudMatch.forcedIsContact
        )
    }

    private fun buildWhitelistedResult(
        normalized: String,
        deobfuscated: String,
        searchCorpus: String,
        extractedOtp: String?,
        detectedBank: String?,
        detectedBill: String?,
        detectedScam: String?,
        isContact: Boolean,
        canBeBankImportant: Boolean,
        isOfficialBank: Boolean,
        isNonBankOfficial: Boolean,
        triggerLabel: String,
        reasonFa: String,
        confidence: Int
    ): SmsAnalysisResult {
        val safeCategory = inferNonAdCategory(
            searchCorpus = searchCorpus,
            extractedOtp = extractedOtp,
            detectedBank = detectedBank,
            detectedBill = detectedBill,
            isContact = isContact,
            canBeBankImportant = canBeBankImportant,
            isOfficialBank = isOfficialBank,
            isNonBankOfficial = isNonBankOfficial
        )
        val urgency = UrgencyAnalyzer.detectUrgency(searchCorpus, isAd = false, isContact = isContact, category = safeCategory)
        return SmsAnalysisResult(
            isAd = false,
            category = safeCategory,
            confidence = confidence,
            adScore = 0,
            protectionScore = confidence,
            triggers = listOf(triggerLabel),
            normalizedBody = normalized,
            deobfuscatedBody = deobfuscated,
            extractedOtp = extractedOtp,
            source = ClassificationSource.USER_RULE,
            reasonFa = reasonFa,
            needsAiReview = false,
            bankNameFa = if (safeCategory == SmsCategory.BANK_IMPORTANT || isOfficialBank) detectedBank else null,
            billTypeFa = detectedBill,
            isSuspicious = detectedScam != null,
            scamWarningFa = detectedScam,
            isUrgent = urgency.isUrgent,
            urgencyReasonFa = urgency.reasonFa
        )
    }

    private fun buildBlockedUserRuleResult(
        normalized: String,
        deobfuscated: String,
        detectedScam: String?,
        confidence: Int,
        triggerLabel: String,
        reasonFa: String
    ): SmsAnalysisResult {
        return SmsAnalysisResult(
            isAd = true,
            category = SmsCategory.AD_SPAM,
            confidence = confidence,
            adScore = confidence,
            protectionScore = 0,
            triggers = listOf(triggerLabel),
            normalizedBody = normalized,
            deobfuscatedBody = deobfuscated,
            extractedOtp = null,
            source = ClassificationSource.USER_RULE,
            reasonFa = reasonFa,
            needsAiReview = false,
            bankNameFa = null,
            billTypeFa = null,
            isSuspicious = detectedScam != null,
            scamWarningFa = detectedScam
        )
    }

    private fun inferNonAdCategory(
        searchCorpus: String,
        extractedOtp: String?,
        detectedBank: String? = null,
        detectedBill: String? = null,
        isContact: Boolean = false,
        canBeBankImportant: Boolean = true,
        isOfficialBank: Boolean = false,
        isNonBankOfficial: Boolean = false
    ): SmsCategory {
        return when {
            extractedOtp != null || searchCorpus.contains("رمز پویا") || searchCorpus.contains("کد تایید") ->
                SmsCategory.OTP_SECURITY
            detectedBill != null || searchCorpus.contains("شناسه قبض") || searchCorpus.contains("قبض برق") || searchCorpus.contains("قبض گاز") || searchCorpus.contains("قبض اب") ->
                SmsCategory.BILLS
            canBeBankImportant && (isOfficialBank || (detectedBank != null && (
                searchCorpus.contains("واریز") || searchCorpus.contains("برداشت") || searchCorpus.contains("مانده") ||
                    searchCorpus.contains("موجودی") || searchCorpus.contains("سررسید قسط") || searchCorpus.contains("انتقال وجه")
                ))) ->
                SmsCategory.BANK_IMPORTANT
            !isContact && (isNonBankOfficial || searchCorpus.contains("ثنا") || searchCorpus.contains("پلیس") || searchCorpus.contains("مرسوله") ||
                searchCorpus.contains("سفارش") || searchCorpus.contains("رهگیری") || searchCorpus.contains("تامین اجتماعی") ||
                searchCorpus.contains("تیپاکس") || searchCorpus.contains("چاپار") || searchCorpus.contains("طلای دیجیتال") || searchCorpus.contains("میلی گرم طلا") ||
                searchCorpus.contains("سجام") || searchCorpus.contains("کارگزاری")) ->
                SmsCategory.SERVICE_BILL
            else -> SmsCategory.PERSONAL
        }
    }

    private fun buildReasonFa(
        isAd: Boolean,
        category: SmsCategory,
        triggers: List<String>,
        isMobileSender: Boolean,
        hasCancel11: Boolean
    ): String {
        return when {
            isAd && hasCancel11 ->
                "تبلیغ قطعی به دلیل وجود الگوی انبوه «لغو۱۱»."
            isAd && isMobileSender ->
                "تبلیغ پنهان‌شده با شماره موبایل شخصی! نشانه‌ها: ${triggers.joinToString("، ")}"
            isAd && triggers.isNotEmpty() ->
                "پیامک تبلیغاتی/انبوه شناسایی شد (${triggers.joinToString("، ")})."
            isAd ->
                "الگوی متن و فرستنده نشان‌دهنده پیامک تبلیغاتی است."
            category == SmsCategory.OTP_SECURITY ->
                "کد تایید / رمز امنیتی حیاتی است و محافظت شد."
            category == SmsCategory.BILLS ->
                "قبض و صورتحساب مهم است و در بخش قبوض دسته‌بندی شد."
            category == SmsCategory.BANK_IMPORTANT ->
                "پیامک مهم بانکی/تراکنش است و با سپر محافظ نگه داشته شد."
            category == SmsCategory.SERVICE_BILL ->
                "اطلاع‌رسانی مهم خدماتی/دولتی است."
            else ->
                "پیامک عادی/شخصی بدون نشانه تبلیغاتی."
        }
    }

    fun matchesCloudSuspiciousRules(
        sender: String,
        normalizedSender: String,
        body: String,
        isContact: Boolean,
        cloudSuspiciousSenders: Set<String>,
        cloudSuspiciousPrefixes: Set<String>,
        cloudSuspiciousKeywords: Set<String>
    ): String? {
        if (isContact) return null
        if (cloudSuspiciousSenders.isEmpty() && cloudSuspiciousPrefixes.isEmpty() && cloudSuspiciousKeywords.isEmpty()) {
            return null
        }

        val senderLower = sender.trim().lowercase()
        val normSender = PersianTextNormalizer.normalizeSender(sender).ifBlank { normalizedSender }.trim().lowercase()
        val normDigits = normSender.filter { it.isDigit() }
        val senderKeys = linkedSetOf<String>().apply {
            if (senderLower.isNotEmpty()) add(senderLower)
            if (normSender.isNotEmpty()) add(normSender)
            if (normDigits.length >= 10) {
                val tail10 = normDigits.takeLast(10)
                add(tail10)
                add("0$tail10")
                add("98$tail10")
                add("+98$tail10")
            }
        }

        if (cloudSuspiciousSenders.isNotEmpty()) {
            for (cloudEntry in cloudSuspiciousSenders) {
                val clean = cloudEntry.trim().lowercase()
                if (clean.isEmpty()) continue
                val cloudNorm = PersianTextNormalizer.normalizeSender(clean).lowercase()
                val cloudDigits = cloudNorm.filter { it.isDigit() }
                if (clean in senderKeys || (cloudNorm.isNotEmpty() && cloudNorm in senderKeys)) {
                    return "هشدار امنیتی: این سرشماره در بانک پیامک‌های مشکوک و کلاهبرداری سرور ثبت شده است."
                }
                if (cloudDigits.length >= 10 && normDigits.length >= 10 && cloudDigits.takeLast(10) == normDigits.takeLast(10)) {
                    return "هشدار امنیتی: این شماره در بانک پیامک‌های مشکوک و کلاهبرداری سرور ثبت شده است."
                }
            }
        }

        if (cloudSuspiciousPrefixes.isNotEmpty()) {
            for (prefix in cloudSuspiciousPrefixes) {
                val cleanPrefix = prefix.trim()
                if (cleanPrefix.isNotEmpty() && AdvancedRuleEngine.matchesPrefixRule(sender, normSender, cleanPrefix)) {
                    return "هشدار امنیتی: پیش‌شماره این پیامک در فهرست مشکوک و کلاهبرداری سرور قرار دارد."
                }
            }
        }

        if (cloudSuspiciousKeywords.isNotEmpty() && body.isNotBlank()) {
            val corpus = PersianTextNormalizer.deobfuscate(PersianTextNormalizer.normalize(body)).lowercase()
            for (kw in cloudSuspiciousKeywords) {
                val kwNorm = PersianTextNormalizer.cachedRuleTermLower(kw)
                if (kwNorm.length >= 2 && corpus.contains(kwNorm)) {
                    return "هشدار امنیتی: این پیامک شامل الگوی مشکوک «${kw.trim()}» از بانک کلاهبرداری است."
                }
            }
        }

        return null
    }
}
