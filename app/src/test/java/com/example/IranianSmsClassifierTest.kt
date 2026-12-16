package com.example

import com.example.data.model.FilterStrictness
import com.example.data.model.SenderRuleType
import com.example.data.model.SmsCategory
import com.example.domain.classifier.IranianSmsClassifier
import com.example.domain.classifier.PersianTextNormalizer
import com.example.domain.classifier.UserRuleInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IranianSmsClassifierTest {

    @Test
    fun `detects bulk laghv11 promotional sms`() {
        val result = IranianSmsClassifier.classify(
            sender = "+983000778899",
            body = "جشنواره فروش ویژه تابستانه! کد تخفیف ۲۵٪ برای اولین خرید. لغو۱۱"
        )
        assertTrue(result.isAd)
        assertEquals(SmsCategory.AD_SPAM, result.category)
        assertNull(result.extractedOtp)
    }

    @Test
    fun `detects disguised mobile number spam with obfuscated dots`() {
        val result = IranianSmsClassifier.classify(
            sender = "09123456789",
            body = "سلام دوست عزیز، فقط امروز ت.خ.ف.ی.ف ۴۰ درصدی کلینیک زیبایی و لیزر! رزرو فوری: b2n.ir/clinic99"
        )
        assertTrue(result.isAd)
        assertEquals(SmsCategory.AD_SPAM, result.category)
        assertTrue(result.deobfuscatedBody.contains("تخفیف"))
    }

    @Test
    fun `protects real Iranian bank deposit alert`() {
        val result = IranianSmsClassifier.classify(
            sender = "MELLAT",
            body = "بانک ملت\nحساب: 4412***98\nواریز: 12,500,000 ریال\nمانده: 48,200,000 ریال"
        )
        assertFalse(result.isAd)
        assertEquals(SmsCategory.BANK_IMPORTANT, result.category)
    }

    @Test
    fun `protects dynamic password OTP even from 3000 gateway and extracts code`() {
        val result = IranianSmsClassifier.classify(
            sender = "9830005006",
            body = "مشتری گرامی رمز پویا جهت خرید اینترنتی مبلغ ۴۵۰,۰۰۰ ریال: ۸۳۹۲۱۴\nمحرمانه"
        )
        assertFalse(result.isAd)
        assertEquals(SmsCategory.OTP_SECURITY, result.category)
        assertEquals("839214", result.extractedOtp)
    }

    @Test
    fun `user whitelist overrides ad detection`() {
        val rules = listOf(UserRuleInput(value = "+9830009911", type = SenderRuleType.WHITELIST))
        val result = IranianSmsClassifier.classify(
            sender = "030009911",
            body = "اطلاعیه تخفیف باشگاه مشتریان شما. لغو۱۱",
            strictness = FilterStrictness.STRICT,
            userRules = rules
        )
        assertFalse(result.isAd)
    }

    @Test
    fun `protects Iranian utility bill SMS in BILLS category`() {
        val result = IranianSmsClassifier.classify(
            sender = "TAVANIR",
            body = "مشترک گرامی قبض برق دوره جاری به مبلغ ۶۴۰,۰۰۰ ریال صادر شد. شناسه قبض: 9182736451234 شناسه پرداخت: 64001234"
        )
        assertFalse(result.isAd)
        assertEquals(SmsCategory.BILLS, result.category)
        assertEquals("قبض برق", result.billTypeFa)

        val gasBill = IranianSmsClassifier.classify(
            sender = "NIGC",
            body = "مشترک گرامی صورتحساب شرکت گاز دوره آبان به مبلغ ۲۲۰,۰۰۰ ریال صادر شد. شناسه قبض: 1234567890123"
        )
        assertFalse(gasBill.isAd)
        assertEquals(SmsCategory.BILLS, gasBill.category)
        assertEquals("قبض گاز", gasBill.billTypeFa)

        val waterBill = IranianSmsClassifier.classify(
            sender = "ABFA",
            body = "قبض آب دوره جاری صادر گردید. مبلغ: ۳۱۰,۰۰۰ ریال شناسه پرداخت: 88776655"
        )
        assertFalse(waterBill.isAd)
        assertEquals(SmsCategory.BILLS, waterBill.category)
        assertEquals("قبض آب", waterBill.billTypeFa)
    }

    @Test
    fun `blocks disguised promo SMS claiming bills or bank gifts from leaking into BILLS or BANK`() {
        val fakeInstallmentBill = IranianSmsClassifier.classify(
            sender = "+983000456789",
            body = "مهلت پرداخت اقساط با تخفیف ویژه! همین امروز خرید اقساطی بدون پیش پرداخت انجام دهید. لغو۱۱"
        )
        assertTrue(fakeInstallmentBill.isAd)
        assertEquals(SmsCategory.AD_SPAM, fakeInstallmentBill.category)
        assertNull(fakeInstallmentBill.billTypeFa)

        val fakeFinePromo = IranianSmsClassifier.classify(
            sender = "9850001234",
            body = "استعلام خلافی خودرو و جریمه رانندگی با ۵۰ درصد تخفیف و جایزه نقدی! نصب کنید: b2n.ir/fine"
        )
        assertTrue(fakeFinePromo.isAd)
        assertEquals(SmsCategory.AD_SPAM, fakeFinePromo.category)
        assertNull(fakeFinePromo.billTypeFa)

        val bankPromoBait = IranianSmsClassifier.classify(
            sender = "9830009988",
            body = "واریز هدیه نقدی و دریافت وام فوری بدون ضامن! فقط تا امشب ثبت نام رایگان کنید. لغو11"
        )
        assertTrue(bankPromoBait.isAd)
        assertEquals(SmsCategory.AD_SPAM, bankPromoBait.category)
        assertNull(bankPromoBait.extractedOtp)
    }

    @Test
    fun `classifies postal tracking into SERVICE_BILL without misrouting to OTP_SECURITY`() {
        val result = IranianSmsClassifier.classify(
            sender = "POST",
            body = "مرسوله پستی شما با کد رهگیری پستی 9876543210123 تحویل مامور توزیع شد."
        )
        assertFalse(result.isAd)
        assertEquals(SmsCategory.SERVICE_BILL, result.category)
        assertNull(result.extractedOtp)
    }

    @Test
    fun `normalizes digits and Arabic characters`() {
        val normalized = PersianTextNormalizer.normalize("كدملي: ۱۲۳۴ و يارانه")
        assertEquals("کدملی: 1234 و یارانه", normalized)
    }

    @Test
    fun `classifies commercial brand discount and installment promos as AD_SPAM without false scam warning`() {
        val digikalaPromo = IranianSmsClassifier.classify(
            sender = "DIGIKALA",
            body = "جشنواره بلک فرایدی دیجی‌کالا! سبد خرید خود را با کد تخفیف تکمیل کنید و پرداخت قسطی بدون پیش‌پرداخت داشته باشید."
        )
        assertTrue(digikalaPromo.isAd)
        assertEquals(SmsCategory.AD_SPAM, digikalaPromo.category)
        assertFalse(digikalaPromo.isSuspicious)

        val snappPayPromo = IranianSmsClassifier.classify(
            sender = "SNAPP",
            body = "۱ میلیون تخفیف روی سبد ۴ تومن بلک خط! فقط ۱۰۰ کد درگاه اسنپ پی PAYCTSC5 با ۴ قسط اسنپ پی"
        )
        assertTrue(snappPayPromo.isAd)
        assertEquals(SmsCategory.AD_SPAM, snappPayPromo.category)
        assertFalse(snappPayPromo.isSuspicious)
    }

    @Test
    fun `protects terse Iranian bank SMS with signed amount and balance`() {
        val result = IranianSmsClassifier.classify(
            sender = "9820001122",
            body = "بانک سپه\n+5,000,000\nمانده: 18,450,000 ریال"
        )
        assertFalse(result.isAd)
        assertEquals(SmsCategory.BANK_IMPORTANT, result.category)
    }

    @Test
    fun `flags ambiguous non-contact commercial message for AI batch review`() {
        val ambiguous = IranianSmsClassifier.classify(
            sender = "09121112233",
            body = "ظرفیت محدود برای این هفته فعال شد؛ برای هماهنگی پیام بدهید."
        )
        assertTrue(ambiguous.needsAiReview)
    }

    @Test
    fun `whole word matching prevents substring false positives like مبلغ اطلاعات دوام کفش`() {
        assertFalse(PersianTextNormalizer.containsWholeWord("مبلغ 200,000 ریال", "مبل"))
        assertFalse(PersianTextNormalizer.containsWholeWord("اطلاعیه مهم بانکی", "طلا"))
        assertFalse(PersianTextNormalizer.containsWholeWord("تداوم همکاری شما", "وام"))
        assertFalse(PersianTextNormalizer.containsWholeWord("کفش اسپرت چرم", "فرش"))

        val notice = IranianSmsClassifier.classify(
            sender = "09125551122",
            body = "سلام اطلاعیه مهم: مبلغ حساب و تداوم عضویت شما برای فردا تایید شد. ممنون"
        )
        assertFalse(notice.isAd)
        assertEquals(SmsCategory.PERSONAL, notice.category)
        assertTrue(notice.triggers.none { it == "مبل" || it == "طلا" || it == "وام" })
    }

    @Test
    fun `protects real bank loan installment reminder without falling into ad spam`() {
        val result = IranianSmsClassifier.classify(
            sender = "9830005006",
            body = "بانک ملت\nمشتری گرامی سررسید قسط تسهیلات شما فرا رسیده است. مبلغ قسط: 4,200,000 ریال"
        )
        assertFalse(result.isAd)
        assertEquals(SmsCategory.BANK_IMPORTANT, result.category)
    }

    @Test
    fun `classifies courier tipax tracking as SERVICE_BILL and blocks AC repair promo from BILLS`() {
        val courier = IranianSmsClassifier.classify(
            sender = "TIPAX",
            body = "مرسوله شما از تیپاکس ارسال شد. کد رهگیری: 5512345"
        )
        assertFalse(courier.isAd)
        assertEquals(SmsCategory.SERVICE_BILL, courier.category)

        val repairPromo = IranianSmsClassifier.classify(
            sender = "+9850002211",
            body = "سرویس کولر و تعمیر پکیج و لوله‌کشی با تخفیف فوری! همین امروز تماس بگیرید"
        )
        assertTrue(repairPromo.isAd)
        assertEquals(SmsCategory.AD_SPAM, repairPromo.category)
        assertNull(repairPromo.billTypeFa)
    }

    @Test
    fun `reported spam sender rule immediately blocks even benign future sms`() {
        val rules = listOf(UserRuleInput(value = "09120001122", type = SenderRuleType.BLACKLIST))
        val result = IranianSmsClassifier.classify(
            sender = "+989120001122",
            body = "سلام وقت بخیر",
            userRules = rules
        )
        assertTrue(result.isAd)
        assertEquals(SmsCategory.AD_SPAM, result.category)
    }

    @Test
    fun `phonebook contact never routes to SERVICE_BILL even when mentioning delivery or tracking`() {
        val deliveryFromContact = IranianSmsClassifier.classify(
            sender = "09123456789",
            body = "سلام سفارش شما تحویل پیک شد و کد پیگیری 12345 است",
            isContact = true
        )
        assertFalse(deliveryFromContact.isAd)
        assertEquals(SmsCategory.PERSONAL, deliveryFromContact.category)

        val appointmentFromContact = IranianSmsClassifier.classify(
            sender = "+989351112233",
            body = "نوبت دکتر فردا ساعت ۱۰ یادت نره",
            isContact = true
        )
        assertFalse(appointmentFromContact.isAd)
        assertEquals(SmsCategory.PERSONAL, appointmentFromContact.category)

        val bankMentionFromContact = IranianSmsClassifier.classify(
            sender = "+989123456789",
            body = "سلام بانک ملت برات پول زدم حساب رو چک کن",
            isContact = true
        )
        assertFalse(bankMentionFromContact.isAd)
        assertEquals(SmsCategory.PERSONAL, bankMentionFromContact.category)
        assertNull(bankMentionFromContact.bankNameFa)

        val bankMentionFromMobile = IranianSmsClassifier.classify(
            sender = "09123456789",
            body = "سلام بانک ملت برات پول زدم شماره کارت بده",
            isContact = false
        )
        assertFalse(bankMentionFromMobile.isAd)
        assertEquals(SmsCategory.PERSONAL, bankMentionFromMobile.category)
        assertNull(bankMentionFromMobile.bankNameFa)
    }

    @Test
    fun `classifies official bank sender IDs accurately as BANK_IMPORTANT`() {
        val enBank = IranianSmsClassifier.classify(
            sender = "ENBank",
            body = "واریز سود: 1-6966297-800-1202\nمبلغ: 5,906 ریال"
        )
        assertFalse(enBank.isAd)
        assertEquals(SmsCategory.BANK_IMPORTANT, enBank.category)
        assertEquals("بانک اقتصاد نوین", enBank.bankNameFa)

        val tejarat = IranianSmsClassifier.classify(
            sender = "TejaratBank",
            body = "برداشت مبلغ 2,500,000 ریال از حساب شما. مانده: 14,000,000 ریال"
        )
        assertFalse(tejarat.isAd)
        assertEquals(SmsCategory.BANK_IMPORTANT, tejarat.category)
        assertEquals("بانک تجارت", tejarat.bankNameFa)

        val mellat = IranianSmsClassifier.classify(
            sender = "Bank Mellat",
            body = "واریز: 8,000,000 ریال به حساب 1234***90 مانده: 25,000,000 ریال"
        )
        assertFalse(mellat.isAd)
        assertEquals(SmsCategory.BANK_IMPORTANT, mellat.category)
        assertEquals("بانک ملت", mellat.bankNameFa)

        val mehrIran = IranianSmsClassifier.classify(
            sender = "B.QMEHRIRAN",
            body = "بانک قرض الحسنه مهر ایران\nواریز مبلغ: 1,000,000 ریال مانده: 9,000,000 ریال"
        )
        assertFalse(mehrIran.isAd)
        assertEquals(SmsCategory.BANK_IMPORTANT, mehrIran.category)
        assertEquals("بانک مهر ایران", mehrIran.bankNameFa)
    }

    @Test
    fun `keeps Digikala gold receipts FATA police and telecom promos out of BANK_IMPORTANT`() {
        val digikalaGold = IranianSmsClassifier.classify(
            sender = "DIGIKALA",
            body = "افلاطون عزیز، فروش 9 میلی گرم طلای دیجیتال شما به مبلغ 3,500,000 ریال با موفقیت ثبت شد."
        )
        assertFalse(digikalaGold.isAd)
        assertEquals(SmsCategory.SERVICE_BILL, digikalaGold.category)
        assertNull(digikalaGold.bankNameFa)

        val gatewayGold = IranianSmsClassifier.classify(
            sender = "+9830005759",
            body = "فروش 8 میلی گرم طلای 18 عیار با کد رهگیری 874797824738821 در تاریخ 1405/09/06 ثبت شد."
        )
        assertFalse(gatewayGold.isAd)
        assertEquals(SmsCategory.SERVICE_BILL, gatewayGold.category)
        assertNull(gatewayGold.bankNameFa)

        val policeFata = IranianSmsClassifier.classify(
            sender = "FATA",
            body = "هشدار پلیس فتا: برای حفظ امنیت حساب بانکی خود روی لینک‌های ناشناس کلیک نکنید و مبلغ و رمز پویا را در اختیار دیگران نگذارید."
        )
        assertFalse(policeFata.isAd)
        assertEquals(SmsCategory.SERVICE_BILL, policeFata.category)
        assertNull(policeFata.bankNameFa)

        val hamrahPromo = IranianSmsClassifier.classify(
            sender = "HamrahAval",
            body = "همراه اول: با خرید بسته اینترنت هدیه از شانس قرعه‌کشی و امتیاز رایگان بهره‌مند شوید! لغو11"
        )
        assertTrue(hamrahPromo.isAd)
        assertEquals(SmsCategory.AD_SPAM, hamrahPromo.category)

        val irancellPromo = IranianSmsClassifier.classify(
            sender = "Irancell",
            body = "ایرانسل: طرح تشویقی بسته هدیه ۵۰ درصد تخفیف فقط امروز برای شما فعال شد!"
        )
        assertTrue(irancellPromo.isAd)
        assertEquals(SmsCategory.AD_SPAM, irancellPromo.category)

        val irancellBill = IranianSmsClassifier.classify(
            sender = "Irancell",
            body = "مشترک گرامی ایرانسل، صورتحساب میان دوره شما به مبلغ 450,000 ریال صادر شد. شناسه قبض: 1234567890"
        )
        assertFalse(irancellBill.isAd)
        assertEquals(SmsCategory.BILLS, irancellBill.category)
        assertEquals("قبض موبایل", irancellBill.billTypeFa)
    }

    @Test
    fun `never classifies genuine water bill SMS with provincial abfa URL as AD_SPAM`() {
        val waterBill = IranianSmsClassifier.classify(
            sender = "+9850004001",
            body = "مشترک گرامی شرکت آب و فاضلاب، قبض آب‌بها دوره جاری مبلغ ۳۸۰,۰۰۰ ریال مهلت پرداخت 1405/09/20. مشاهده قبض: https://abfa-tehran.ir/bill"
        )
        assertFalse(waterBill.isAd)
        assertEquals(SmsCategory.BILLS, waterBill.category)
        assertEquals("قبض آب", waterBill.billTypeFa)
        assertFalse(waterBill.isSuspicious)
    }

    @Test
    fun `evaluates whitelist blacklist and keyword rules simultaneously with proper priority`() {
        val combinedRules = listOf(
            UserRuleInput(value = "09121112233", type = SenderRuleType.WHITELIST),
            UserRuleInput(value = "09124445566", type = SenderRuleType.BLACKLIST),
            UserRuleInput(value = "وام فوری", type = SenderRuleType.KEYWORD_BLOCK)
        )

        // Whitelisted sender stays protected even if message contains a blocked keyword
        val whitelisted = IranianSmsClassifier.classify(
            sender = "+989121112233",
            body = "سلام لطفا شرایط وام فوری را فردا بفرست",
            userRules = combinedRules
        )
        assertFalse(whitelisted.isAd)

        // Blacklisted sender is blocked even on ordinary text
        val blacklisted = IranianSmsClassifier.classify(
            sender = "09124445566",
            body = "سلام وقت بخیر",
            userRules = combinedRules
        )
        assertTrue(blacklisted.isAd)
        assertEquals(SmsCategory.AD_SPAM, blacklisted.category)

        // Unknown sender matching blocked keyword is quarantined automatically
        val keywordHit = IranianSmsClassifier.classify(
            sender = "09359998877",
            body = "اعطای و.ا.م ف.و.ر.ی بدون ضامن تا امشب",
            userRules = combinedRules
        )
        assertTrue(keywordHit.isAd)
        assertEquals(SmsCategory.AD_SPAM, keywordHit.category)
    }

    @Test
    fun `keeps crypto exchanges stores wallet refunds and bulk gateways out of BANK_IMPORTANT`() {
        val cryptoExchange = IranianSmsClassifier.classify(
            sender = "NOBITEX",
            body = "نوبیتکس: واریز مبلغ 15,000,000 ریال به کیف پول حساب شما با موفقیت انجام شد. مانده: 32,000,000 ریال"
        )
        assertFalse(cryptoExchange.isAd)
        assertEquals(SmsCategory.SERVICE_BILL, cryptoExchange.category)
        assertNull(cryptoExchange.bankNameFa)

        val gatewayRefund = IranianSmsClassifier.classify(
            sender = "+9830007766",
            body = "فروشگاه آنلاین دیجی‌استایل: مبلغ 4,500,000 ریال بابت مرجوعی سفارش به حساب شما واریز شد."
        )
        assertFalse(gatewayRefund.isAd)
        assertEquals(SmsCategory.SERVICE_BILL, gatewayRefund.category)
        assertNull(gatewayRefund.bankNameFa)

        val bluBank = IranianSmsClassifier.classify(
            sender = "BLUBANK",
            body = "بلوبانک\nواریز به حساب: 2,500,000 ریال\nموجودی: 19,200,000 ریال"
        )
        assertFalse(bluBank.isAd)
        assertEquals(SmsCategory.BANK_IMPORTANT, bluBank.category)
        assertEquals("بلوبانک", bluBank.bankNameFa)

        val baamMelli = IranianSmsClassifier.classify(
            sender = "BAAM",
            body = "بانک ملی ایران (بام)\nبرداشت مبلغ 1,200,000 ریال از حساب 112233\nمانده: 8,400,000 ریال"
        )
        assertFalse(baamMelli.isAd)
        assertEquals(SmsCategory.BANK_IMPORTANT, baamMelli.category)
        assertEquals("بانک ملی", baamMelli.bankNameFa)
    }

    @Test
    fun `detects emoji-interleaved and spaced-letter obfuscated ads and social-handle promos`() {
        val emojiObfuscated = IranianSmsClassifier.classify(
            sender = "+9830004455",
            body = "فروش ویژه بهاره! ت🔥خ🔥ف🔥ی🔥ف ۵۰ درصدی پوشاک، سفارش فقط از پیج @shop_vip_ir"
        )
        assertTrue(emojiObfuscated.isAd)
        assertEquals(SmsCategory.AD_SPAM, emojiObfuscated.category)
        assertTrue(emojiObfuscated.deobfuscatedBody.contains("تخفیف"))

        val spacedLettersAd = IranianSmsClassifier.classify(
            sender = "09128887766",
            body = "تحویل فوری خودرو با اقساط بلندمدت و طلای بدون اجرت. برای عدم دریافت ل غ و ۱ ۱"
        )
        assertTrue(spacedLettersAd.isAd)
        assertEquals(SmsCategory.AD_SPAM, spacedLettersAd.category)

        val cryptoAndVpnAd = IranianSmsClassifier.classify(
            sender = "+9850001122",
            body = "سیگنال ارز دیجیتال و درآمد دلاری روزانه + اشتراک فیلترشکن v2ray پرسرعت در کانال t.me/vip_signal_fx"
        )
        assertTrue(cryptoAndVpnAd.isAd)
        assertEquals(SmsCategory.AD_SPAM, cryptoAndVpnAd.category)

        val dentalClinicAd = IranianSmsClassifier.classify(
            sender = "09357778899",
            body = "کلینیک دندانپزشکی لبخند: ایمپلنت اقساطی و کامپوزیت با مشاوره رایگان! رزرو در instagram.com/smile_clinic"
        )
        assertTrue(dentalClinicAd.isAd)
        assertEquals(SmsCategory.AD_SPAM, dentalClinicAd.category)
    }

    @Test
    fun `protects ride-hailing trip confirmations clinic appointments and postal numbers from false ad or OTP classification`() {
        val snappRide = IranianSmsClassifier.classify(
            sender = "SNAPP",
            body = "درخواست سفر اسنپ شما تایید شد. سفیر اسنپ: علی محمدی، پلاک 12ب345، کد پیگیری 778899"
        )
        assertFalse(snappRide.isAd)
        assertEquals(SmsCategory.SERVICE_BILL, snappRide.category)

        val clinicAppointment = IranianSmsClassifier.classify(
            sender = "9850004141",
            body = "نوبت پزشک شما در درمانگاه مهر برای فردا ساعت 16:30 ثبت شد. لطفا 15 دقیقه قبل حضور یابید."
        )
        assertFalse(clinicAppointment.isAd)
        assertEquals(SmsCategory.SERVICE_BILL, clinicAppointment.category)

        val postalCodeSms = IranianSmsClassifier.classify(
            sender = "POST",
            body = "مشترک گرامی مرسوله با کد پستی 1456789123 به واحد توزیع تحویل داده شد."
        )
        assertFalse(postalCodeSms.isAd)
        assertEquals(SmsCategory.SERVICE_BILL, postalCodeSms.category)
        assertNull(postalCodeSms.extractedOtp)
    }

    @Test
    fun `detects elongated Persian spam obfuscation while keeping double-letter personal words safe`() {
        val elongatedAd = IranianSmsClassifier.classify(
            sender = "+9830008811",
            body = "تخفیفففف ویژه و ارسال رایگاااان فقط امروز در جشنواره بهاره! b2n.ir/sale"
        )
        assertTrue(elongatedAd.isAd)
        assertEquals(SmsCategory.AD_SPAM, elongatedAd.category)
        assertTrue(elongatedAd.triggers.contains("کشیده‌نویسی تبلیغاتی ضدفیلتر"))

        val legitimateDoubleLetter = IranianSmsClassifier.classify(
            sender = "09123334455",
            body = "سلام دوست عزیز، پیام شما تایید شد. ممنون از لطف شما"
        )
        assertFalse(legitimateDoubleLetter.isAd)
        assertEquals(SmsCategory.PERSONAL, legitimateDoubleLetter.category)
    }

    @Test
    fun `detects Finglish ads and USSD promotional bait as AD_SPAM`() {
        val finglishAd = IranianSmsClassifier.classify(
            sender = "+9850009911",
            body = "Salam! Takhfif vizhe va foroosh vizhe 50% kharid aghsati emrooz dar b2n.ir/f1"
        )
        assertTrue(finglishAd.isAd)
        assertEquals(SmsCategory.AD_SPAM, finglishAd.category)

        val ussdPromo = IranianSmsClassifier.classify(
            sender = "9830007722",
            body = "مشترک گرامی جهت دریافت بسته هدیه و شرکت در قرعه کشی همین الان *100*64# را شماره‌گیری کنید."
        )
        assertTrue(ussdPromo.isAd)
        assertEquals(SmsCategory.AD_SPAM, ussdPromo.category)
    }

    @Test
    fun `extracts labeled OTP correctly without confusing unformatted currency amounts`() {
        val result = IranianSmsClassifier.classify(
            sender = "MELLAT",
            body = "مبلغ 50000 ریال برای خرید اینترنتی. رمز پویا: 839214\nدر اختیار دیگران قرار ندهید"
        )
        assertFalse(result.isAd)
        assertEquals(SmsCategory.OTP_SECURITY, result.category)
        assertEquals("839214", result.extractedOtp)
    }

    @Test
    fun `compiled classifier context matches classify across all user rule types and protects brokerage messages`() {
        val rules = listOf(
            UserRuleInput(value = "09121112233", type = SenderRuleType.WHITELIST),
            UserRuleInput(value = "09124445566", type = SenderRuleType.BLACKLIST),
            UserRuleInput(value = "+44*", type = SenderRuleType.PREFIX_BLOCK),
            UserRuleInput(value = "وام فوری", type = SenderRuleType.KEYWORD_BLOCK)
        )
        val context = IranianSmsClassifier.compileContext(rules)

        val samples = listOf(
            "+989121112233" to "سلام لطفا وام فوری را فردا بفرست",
            "09124445566" to "سلام وقت بخیر",
            "+447911123456" to "Hello from London",
            "09359998877" to "ثبت نام و.ا.م ف.و.ر.ی بدون ضامن",
            "SEJAM" to "اطلاعیه سجام: احراز هویت غیرحضوری شما در کارگزاری مفید تایید شد."
        )
        for ((sender, body) in samples) {
            val direct = IranianSmsClassifier.classify(sender = sender, body = body, userRules = rules)
            val pooled = IranianSmsClassifier.classifyWithContext(context = context, sender = sender, body = body)
            assertEquals(direct.isAd, pooled.isAd)
            assertEquals(direct.category, pooled.category)
            assertEquals(direct.source, pooled.source)
        }

        val brokerageResult = IranianSmsClassifier.classifyWithContext(
            context = context,
            sender = "SEJAM",
            body = "سود سهام عدالت و تغییر کارگزار ناظر شما در کارگزاری مفید ثبت شد."
        )
        assertFalse(brokerageResult.isAd)
        assertEquals(SmsCategory.SERVICE_BILL, brokerageResult.category)
    }
}
