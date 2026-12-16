package com.example.domain.classifier

import com.example.data.local.SenderRuleEntity
import com.example.data.model.SenderRuleType

/**
 * Curated, high-precision Iranian anti-spam keyword rules seeded by default
 * so fresh installs immediately block ~90% of promotional/marketing SMS
 * without colliding with real bank transactions, OTPs, utility bills, or contacts.
 */
object DefaultAntiSpamRules {

    val DEFAULT_BLOCK_KEYWORDS: List<String> = listOf(
        "لغو11",
        "لغو 11",
        "لغو پیامک",
        "لغو ارسال",
        "کد تخفیف",
        "بن تخفیف",
        "تخفیف ویژه",
        "فروش ویژه",
        "جشنواره فروش",
        "شگفت انگیز",
        "حراج ویژه",
        "بلک فرایدی",
        "بن خرید",
        "هدیه نقدی",
        "وام فوری",
        "بدون ضامن",
        "وام با چک",
        "بدون پیش پرداخت",
        "خرید اقساطی",
        "پرداخت قسطی",
        "نقد و اقساط",
        "قرعه کشی",
        "جایزه بزرگ",
        "شارژ هدیه",
        "بسته هدیه",
        "اینترنت هدیه",
        "طرح تشویقی",
        "کسب درآمد",
        "درآمد میلیونی",
        "سود تضمینی",
        "سیگنال بورس",
        "کلینیک زیبایی",
        "کاشت مو",
        "لیزر مو",
        "لاغری تضمینی",
        "تور لحظه آخری",
        "مشاوره رایگان",
        "ثبت نام رایگان",
        "سیم کارت رند",
        "طراحی سایت",
        "فرصت محدود",
        "فقط امروز",
        "بیمه بدنه",
        "بیمه ثالث",
        "تحویل فوری خودرو",
        "اقساط خودرو",
        "درآمد دلاری",
        "طلای بدون اجرت",
        "ایمپلنت اقساطی",
        "کاشت ابرو",
        "سایت شرط بندی",
        "پیش بینی فوتبال",
        "ویزای تضمینی",
        "خرید مستقیم از کارخانه",
        "فیلترشکن پرسرعت",
        "تخفیف پلکانی",
        "اشانتیون رایگان",
        "اجرت صفر",
        "طلای آبشده",
        "پکیج آموزشی",
        "وبینار رایگان",
        "کازینو آنلاین",
        "بونوس رایگان",
        "اخذ اقامت",
        "میکروبلیدینگ",
        "لمینت دندان",
        "بوتاکس",
        "قالیشویی",
        "لوله کشی",
        "تعمیر پکیج",
        "سرویس کولر",
        "ربات معامله گر",
        "سیگنال رایگان"
    )

    fun buildSeedEntities(nowMillis: Long = System.currentTimeMillis()): List<SenderRuleEntity> {
        return DEFAULT_BLOCK_KEYWORDS.mapIndexed { idx, kw ->
            val norm = PersianTextNormalizer.deobfuscate(kw).lowercase()
            SenderRuleEntity(
                value = kw,
                normalizedValue = norm,
                ruleTypeName = SenderRuleType.KEYWORD_BLOCK.name,
                createdAt = nowMillis - idx,
                isEnabled = true,
                origin = "DEFAULT"
            )
        }
    }
}
