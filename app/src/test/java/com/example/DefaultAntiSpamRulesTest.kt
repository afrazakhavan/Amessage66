package com.example

import com.example.data.model.FilterStrictness
import com.example.data.model.SenderRuleType
import com.example.data.model.SmsCategory
import com.example.domain.classifier.DefaultAntiSpamRules
import com.example.domain.classifier.IranianSmsClassifier
import com.example.domain.classifier.UserRuleInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultAntiSpamRulesTest {

    @Test
    fun `seeds curated default keyword rules that block 90 percent plus ads with zero legitimate false positives`() {
        val entities = DefaultAntiSpamRules.buildSeedEntities()
        assertTrue("Expected >= 40 default anti-spam rules", entities.size >= 40)

        val rules = entities.map { UserRuleInput(value = it.value, type = SenderRuleType.KEYWORD_BLOCK) }

        val promoCorpus = listOf(
            "30005050" to "وام فوری بدون ضامن تا سقف ۵۰۰ میلیون تومان فقط امروز",
            "50001234" to "فروش ویژه مبلمان و فرش اقساطی بدون پیش پرداخت",
            "09128889900" to "کلینیک زیبایی و لیزر مو با تخفیف ویژه ۵۰ درصدی",
            "9810004455" to "جشنواره فروش تابستانه و کد تخفیف برای اولین سفارش",
            "30009911" to "قرعه کشی جایزه بزرگ ۵۰ میلیونی برای اعضای باشگاه مشتریان",
            "50004411" to "بسته هدیه و شارژ هدیه اینترنت پرسرعت فقط تا امشب",
            "09351110022" to "تور لحظه آخری کیش و مشهد با پرداخت قسطی",
            "30007744" to "ثبت نام رایگان دوره کسب درآمد میلیونی و سیگنال بورس",
            "50008822" to "بیمه بدنه و بیمه ثالث خودرو با خرید اقساطی و بن تخفیف",
            "982191001" to "طراحی سایت فروشگاهی و مشاوره رایگان با فرصت محدود. لغو11",
            "30001199" to "حراج ویژه بلک فرایدی پوشاک! بن خرید ۲۰۰ هزار تومانی",
            "50003366" to "سیم کارت رند ۹۱۲ با وام با چک و نقد و اقساط"
        )

        val blockedCount = promoCorpus.count { (sender, body) ->
            IranianSmsClassifier.classify(
                sender = sender,
                body = body,
                strictness = FilterStrictness.BALANCED,
                userRules = rules
            ).isAd
        }
        assertTrue(
            "Expected >= 90% ad capture (got $blockedCount / ${promoCorpus.size})",
            blockedCount * 10 >= promoCorpus.size * 9
        )

        val legitBank = IranianSmsClassifier.classify(
            sender = "MELLAT",
            body = "بانک ملت\nواریز: 12,000,000 ریال به حساب 123***4\nمانده: 45,000,000 ریال",
            userRules = rules
        )
        assertFalse(legitBank.isAd)
        assertEquals(SmsCategory.BANK_IMPORTANT, legitBank.category)

        val legitBankInstallment = IranianSmsClassifier.classify(
            sender = "BMI",
            body = "بانک ملی ایران\nمشتری گرامی قسط تسهیلات شما مبلغ 4,500,000 ریال فردا سررسید می شود.",
            userRules = rules
        )
        assertFalse(legitBankInstallment.isAd)
        assertEquals(SmsCategory.BANK_IMPORTANT, legitBankInstallment.category)

        val legitOtp = IranianSmsClassifier.classify(
            sender = "9830005006",
            body = "رمز پویا جهت تراکنش اینترنتی: 492817",
            userRules = rules
        )
        assertFalse(legitOtp.isAd)
        assertEquals(SmsCategory.OTP_SECURITY, legitOtp.category)

        val legitBill = IranianSmsClassifier.classify(
            sender = "TAVANIR",
            body = "قبض برق دوره جاری مبلغ 650,000 ریال صادر شد. شناسه قبض: 9876543210123 شناسه پرداخت: 6501234",
            userRules = rules
        )
        assertFalse(legitBill.isAd)
        assertEquals(SmsCategory.BILLS, legitBill.category)

        val legitContact = IranianSmsClassifier.classify(
            sender = "09123456789",
            body = "سلام عزیز، مبلغ اقساط و بیمه ماشین رو فردا با هم حساب کنیم",
            isContact = true,
            userRules = rules
        )
        assertFalse(legitContact.isAd)
        assertEquals(SmsCategory.PERSONAL, legitContact.category)
    }
}
