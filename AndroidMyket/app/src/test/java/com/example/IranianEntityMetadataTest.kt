package com.example

import com.example.domain.classifier.IranianEntityMetadata
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class IranianEntityMetadataTest {

    @Test
    fun `detects major Iranian banks from sender and body`() {
        assertEquals(
            "بانک ملت",
            IranianEntityMetadata.detectBankNameFa("MELLAT", "واریز به حساب 1234")
        )
        assertEquals(
            "بانک تجارت",
            IranianEntityMetadata.detectBankNameFa("30007200", "همراه تجارت: برداشت مبلغ")
        )
        assertEquals(
            "بانک سپه",
            IranianEntityMetadata.detectBankNameFa("98300011", "بانک سپه - مانده حساب شما")
        )
        assertEquals(
            "بلوبانک",
            IranianEntityMetadata.detectBankNameFa("BLUBANK", "واریز پول به باکس بلوبانک")
        )
    }

    @Test
    fun `detects Iranian utility bill types accurately`() {
        assertEquals(
            "قبض برق",
            IranianEntityMetadata.detectBillTypeFa("TAVANIR", "قبض برق دوره جاری صادر شد")
        )
        assertEquals(
            "قبض آب",
            IranianEntityMetadata.detectBillTypeFa("ABFA", "مشترک گرامی قبض آب و فاضلاب شما صادر گردید")
        )
        assertEquals(
            "قبض گاز",
            IranianEntityMetadata.detectBillTypeFa("98300044", "صورتحساب شرکت گاز مصرفی دوره")
        )
    }

    @Test
    fun `detects phishing and scam SMS warnings while ignoring safe contacts`() {
        val fakeSana = IranianEntityMetadata.detectScamWarningFa(
            sender = "09121112233",
            body = "ابلاغیه جدید سامانه ثنا ثبت شد جهت مشاهده کلیک کنید https://sana-adl.xyz/view",
            isContact = false
        )
        assertNotNull(fakeSana)
        assertTrue(fakeSana!!.contains("هشدار"))

        val fakeBank = IranianEntityMetadata.detectScamWarningFa(
            sender = "09351112233",
            body = "بانک ملت: حساب شما مسدود شد برای رفع مسدودی رمز دوم و cvv2 را در b2n.ir/bank وارد کنید",
            isContact = false
        )
        assertNotNull(fakeBank)

        val apkMalware = IranianEntityMetadata.detectScamWarningFa(
            sender = "09198887766",
            body = "بسته سهام عدالت: دانلود مستقیم برنامه از لینک زیر app-update.apk",
            isContact = false
        )
        assertNotNull(apkMalware)

        val safeContact = IranianEntityMetadata.detectScamWarningFa(
            sender = "09123334455",
            body = "سلام، فیش یارانه رو فرستادم",
            isContact = true
        )
        assertNull(safeContact)
    }

    @Test
    fun `does not false-positive legitimate banks digikala or snapppay as phishing`() {
        val digikalaPromo = IranianEntityMetadata.detectScamWarningFa(
            sender = "+989982003228",
            body = "1میلیون تخفیف روی سبد ۴تومن بلک خط\nکد درگاه اسنپ پی: PAYCTSC5\nفقط ۱۰۰ کد\n۴ قسط اسنپ پی\nB2n.ir/qb1059\nلغو11",
            isContact = false
        )
        assertNull(digikalaPromo)

        val digikalaOrder = IranianEntityMetadata.detectScamWarningFa(
            sender = "DIGIKALA",
            body = "سفارش شما به کد 12345678 در حال ارسال است dgkl.ir/track",
            isContact = false
        )
        assertNull(digikalaOrder)

        val bankTransaction = IranianEntityMetadata.detectScamWarningFa(
            sender = "98300094",
            body = "بانک ملت\nواریز: 2,500,000 ریال\nمانده: 14,200,000 ریال\n1405/09/06",
            isContact = false
        )
        assertNull(bankTransaction)

        val bankOfficialLink = IranianEntityMetadata.detectScamWarningFa(
            sender = "BLUBANK",
            body = "کارت بلوبانک شما صادر شد. جزئیات در blubank.com",
            isContact = false
        )
        assertNull(bankOfficialLink)
    }

    @Test
    fun `converts Gregorian dates to accurate Solar Hijri Jalali dates with Persian day of week`() {
        // Nowruz 1403 (leap year 2024): March 20, 2024 == 1403/01/01 (Wednesday / چهارشنبه)
        assertEquals(Triple(1403, 1, 1), IranianEntityMetadata.gregorianToJalali(2024, 3, 20))
        // Nowruz 1404: March 21, 2025 == 1404/01/01 (Friday / جمعه)
        assertEquals(Triple(1404, 1, 1), IranianEntityMetadata.gregorianToJalali(2025, 3, 21))

        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Tehran")).apply {
            set(2025, Calendar.MARCH, 21, 14, 5, 0)
        }
        val formattedDateTime = IranianEntityMetadata.formatJalaliDateTimeFa(cal.timeInMillis)
        assertTrue(formattedDateTime.contains("۱۴۰۴/۰۱/۰۱"))
        assertTrue(formattedDateTime.contains("جمعه"))

        val formattedDateOnly = IranianEntityMetadata.formatJalaliDateOnlyFa(cal.timeInMillis)
        assertTrue(formattedDateOnly.contains("۱۴۰۴/۰۱/۰۱"))
        assertTrue(formattedDateOnly.contains("جمعه"))
    }

    @Test
    fun `matchesSenderToken enforces token boundaries and rejects unrelated substrings`() {
        assertTrue(IranianEntityMetadata.matchesSenderToken("BLUBANK", "BLUBANK"))
        assertTrue(IranianEntityMetadata.matchesSenderToken("TAVANIR", "TAVANIR"))
        assertTrue(IranianEntityMetadata.matchesSenderToken("+9830005006", "30005006"))
        assertTrue(!IranianEntityMetadata.matchesSenderToken("BLUETOOTH", "BLU"))
        assertTrue(!IranianEntityMetadata.matchesSenderToken("POSTER", "POST"))
        assertTrue(!IranianEntityMetadata.matchesSenderToken("BMIXSHOP", "BMI"))
    }

    @Test
    fun `detectBillTypeFa rejects promo messages mentioning fines or installments without bill IDs`() {
        assertNull(
            IranianEntityMetadata.detectBillTypeFa(
                sender = "30001234",
                body = "تخفیف خلافی خودرو و جریمه رانندگی فقط امروز با کد تخفیف! لغو11"
            )
        )
        assertEquals(
            "قبض گاز",
            IranianEntityMetadata.detectBillTypeFa(
                sender = "NIGC",
                body = "شرکت گاز: شناسه قبض 445566778899 شناسه پرداخت 123456 مبلغ 150,000 ریال"
            )
        )
    }

    @Test
    fun `detects official bank sender IDs and ignores bank mentions by contacts mobile numbers or Digikala`() {
        assertEquals(
            "بانک اقتصاد نوین",
            IranianEntityMetadata.detectBankNameFa("ENBank", "واریز سود: 5,906 ریال")
        )
        assertEquals(
            "بانک تجارت",
            IranianEntityMetadata.detectBankNameFa("TejaratBank", "برداشت مبلغ 1,200,000 ریال")
        )
        assertEquals(
            "بانک ملت",
            IranianEntityMetadata.detectBankNameFa("Bank Mellat", "واریز: 4,000,000 ریال")
        )
        assertEquals(
            "بانک مهر ایران",
            IranianEntityMetadata.detectBankNameFa("B.QMEHRIRAN", "برداشت مبلغ 500,000 ریال")
        )

        // Personal contact or 09xx mobile mentioning a bank stays null
        assertNull(
            IranianEntityMetadata.detectBankNameFa(
                sender = "+989123456789",
                body = "سلام داداش از بانک ملت برات پول زدم",
                isContact = true
            )
        )
        assertNull(
            IranianEntityMetadata.detectBankNameFa(
                sender = "09351112233",
                body = "بانک ملت برات پول زدم",
                isContact = false
            )
        )
        // Known non-bank commercial brand
        assertNull(
            IranianEntityMetadata.detectBankNameFa(
                sender = "DIGIKALA",
                body = "بازپرداخت وجه به کارت بانک ملت شما انجام شد",
                isContact = false
            )
        )
    }

    @Test
    fun `jalaliToGregorian round-trips accurately including leap year Esfand 30`() {
        // Leap year 1403 has 30 days in Esfand; 1404 is non-leap (29 days)
        assertEquals(30, IranianEntityMetadata.jalaliMonthLength(1403, 12))
        assertEquals(29, IranianEntityMetadata.jalaliMonthLength(1404, 12))

        val (gyLeap, gmLeap, gdLeap) = IranianEntityMetadata.jalaliToGregorian(1403, 12, 30)
        assertEquals(Triple(2025, 3, 20), Triple(gyLeap, gmLeap, gdLeap))
        assertEquals(Triple(1403, 12, 30), IranianEntityMetadata.gregorianToJalali(gyLeap, gmLeap, gdLeap))

        val (gyNowruz, gmNowruz, gdNowruz) = IranianEntityMetadata.jalaliToGregorian(1404, 1, 1)
        assertEquals(Triple(2025, 3, 21), Triple(gyNowruz, gmNowruz, gdNowruz))
        assertEquals(Triple(1404, 1, 1), IranianEntityMetadata.gregorianToJalali(gyNowruz, gmNowruz, gdNowruz))
    }

    @Test
    fun `official Iranian telecoms and banks like HAMRAHAVAL IRANCELL and BMI with ZWNJ never trigger false scam warnings`() {
        val hamrahAvalZwnj = IranianEntityMetadata.detectScamWarningFa(
            sender = "HAMRAHAVAL",
            body = "مشترک گرامی همراه\u200Cاول، بسته اینترنت شما به پایان رسید. جهت تمدید به https://my.mci.ir یا ewano.app مراجعه کنید.",
            isContact = false
        )
        assertNull(hamrahAvalZwnj)

        val irancellMsg = IranianEntityMetadata.detectScamWarningFa(
            sender = "IRANCELL",
            body = "مشترک ایرانسل، بسته اینترنت هفتگی برای شما فعال شد. مشاهده جزئیات در https://my.irancell.ir",
            isContact = false
        )
        assertNull(irancellMsg)

        val bmiMsg = IranianEntityMetadata.detectScamWarningFa(
            sender = "BMI",
            body = "بانک ملی ایران: کد ورود شما 482910 است.",
            isContact = false
        )
        assertNull(bmiMsg)
    }

    @Test
    fun `isRealMobilePhoneNumber accepts valid Iranian and international mobiles and rejects shortcodes gateways landlines and brands`() {
        // Valid Iranian mobile formats (including Persian digits and Shatel/MVNO 0998)
        assertTrue(IranianEntityMetadata.isRealMobilePhoneNumber("09123456789"))
        assertTrue(IranianEntityMetadata.isRealMobilePhoneNumber("+989123456789"))
        assertTrue(IranianEntityMetadata.isRealMobilePhoneNumber("00989123456789"))
        assertTrue(IranianEntityMetadata.isRealMobilePhoneNumber("989123456789"))
        assertTrue(IranianEntityMetadata.isRealMobilePhoneNumber("۰۹۳۵۱۱۱۲۲۳۳"))
        assertTrue(IranianEntityMetadata.isRealMobilePhoneNumber("+989982003228"))
        assertTrue(IranianEntityMetadata.isRealMobilePhoneNumber("09901234567"))

        // Valid international mobile numbers
        assertTrue(IranianEntityMetadata.isRealMobilePhoneNumber("+447911123456"))
        assertTrue(IranianEntityMetadata.isRealMobilePhoneNumber("+14155551234"))
        assertTrue(IranianEntityMetadata.isRealMobilePhoneNumber("00447911123456"))

        // Rejected: shortcodes, bulk gateways, landlines, USSD, brand names, unknown, invalid lengths
        assertTrue(!IranianEntityMetadata.isRealMobilePhoneNumber("30005006"))
        assertTrue(!IranianEntityMetadata.isRealMobilePhoneNumber("50004000"))
        assertTrue(!IranianEntityMetadata.isRealMobilePhoneNumber("+9830005006"))
        assertTrue(!IranianEntityMetadata.isRealMobilePhoneNumber("9850001234"))
        assertTrue(!IranianEntityMetadata.isRealMobilePhoneNumber("098000017"))
        assertTrue(!IranianEntityMetadata.isRealMobilePhoneNumber("09830005006"))
        assertTrue(!IranianEntityMetadata.isRealMobilePhoneNumber("02188888888"))
        assertTrue(!IranianEntityMetadata.isRealMobilePhoneNumber("9990"))
        assertTrue(!IranianEntityMetadata.isRealMobilePhoneNumber("121"))
        assertTrue(!IranianEntityMetadata.isRealMobilePhoneNumber("MELLAT"))
        assertTrue(!IranianEntityMetadata.isRealMobilePhoneNumber("DIGIKALA"))
        assertTrue(!IranianEntityMetadata.isRealMobilePhoneNumber("*140#"))
        assertTrue(!IranianEntityMetadata.isRealMobilePhoneNumber("نامشخص"))
        assertTrue(!IranianEntityMetadata.isRealMobilePhoneNumber("+1234"))
        assertTrue(!IranianEntityMetadata.isRealMobilePhoneNumber(""))
    }

    @Test
    fun `detects fake kalanbarg Divar phishing and suspicious foreign senders while allowing official subdomains`() {
        val fakeKalanbarg = IranianEntityMetadata.detectScamWarningFa(
            sender = "09191112233",
            body = "ثبت نام کالابرگ و بسته معیشتی جدید فعال شد جهت دریافت کلیک کنید https://kalabarg-help.xyz",
            isContact = false
        )
        assertNotNull(fakeKalanbarg)

        val fakeDivar = IranianEntityMetadata.detectScamWarningFa(
            sender = "09361234567",
            body = "پرداخت امن دیوار: برای تایید آگهی و احراز هویت وارد لینک شوید http://divar-pay-verify.top",
            isContact = false
        )
        assertNotNull(fakeDivar)

        val foreignBankImpersonation = IranianEntityMetadata.detectScamWarningFa(
            sender = "+447911123456",
            body = "حساب بانکی شما مسدود شد لطفا رمز پویا را ارسال کنید",
            isContact = false
        )
        assertNotNull(foreignBankImpersonation)

        assertTrue(IranianEntityMetadata.isOfficialDomain("https://ebanking.bankmellat.ir/login"))
        assertTrue(IranianEntityMetadata.isOfficialDomain("https://portal.my.gov.ir/auth"))
    }
}

