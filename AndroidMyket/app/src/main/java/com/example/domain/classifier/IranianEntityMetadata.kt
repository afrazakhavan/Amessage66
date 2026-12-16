package com.example.domain.classifier

import com.example.security.SecurityLockHelper
import java.util.Calendar

/**
 * Pure-Kotlin Iranian SMS intelligence helpers:
 * - Bank name detection (Mellat, Melli, Tejarat, Sepah, Saderat, Saman, Blu, etc.)
 * - Utility bill type detection (Electricity, Water, Gas, Landline, Mobile, Traffic Fines)
 * - Scam / Phishing / Fraud detection (Fake Sana/Judiciary links, fake subsidy/justice shares, fake bank CVV2)
 * - Accurate Solar Hijri (Jalali) date & time formatter
 */
object IranianEntityMetadata {

    private val bankPatterns = listOf(
        Triple("بانک ملت", listOf("بانک ملت", "ملت کارت", "همراه بانک ملت"), listOf("MELLAT", "BANKMELLAT", "MELLATBANK", "9830005006", "30005006", "200030")),
        Triple("بانک ملی", listOf("بانک ملی", "بام ملی", "سداد ملی"), listOf("BMI", "BMIBANK", "MELLI", "BANKMELLI", "BAAM", "098000017")),
        Triple("بانک تجارت", listOf("بانک تجارت", "همراه تجارت"), listOf("TEJARAT", "TEJARATBANK", "BANKTEJARAT", "30007200")),
        Triple("بانک صادرات", listOf("بانک صادرات", "سپهر صادرات"), listOf("SADERAT", "BANKSADERAT", "SADERATBANK", "BSI")),
        Triple("بانک سپه", listOf("بانک سپه", "همراه سپه", "امید سپه"), listOf("SEPAH", "BANKSEPAH", "SEPAHBANK")),
        Triple("بانک سامان", listOf("بانک سامان", "موبایلت سامان"), listOf("SAMAN", "BANKSAMAN", "SAMANBANK")),
        Triple("بانک پاسارگاد", listOf("بانک پاسارگاد", "همراه بانک پاسارگاد", "کارت پاسارگاد"), listOf("PASARGAD", "BANKPASARGAD", "BPI")),
        Triple("بانک پارسیان", listOf("بانک پارسیان", "حساب پارسیان", "کارت پارسیان"), listOf("PARSIAN", "BANKPARSIAN", "PARSIANBANK")),
        Triple("بلوبانک", listOf("بلوبانک", "بلو بانک", "حساب بلو"), listOf("BLUBANK", "BLU")),
        Triple("بانک رسالت", listOf("بانک رسالت", "قرض الحسنه رسالت"), listOf("RESALAT", "BANKRESALAT")),
        Triple("بانک آینده", listOf("بانک آینده", "همراه بانک آینده"), listOf("AYANDEH", "BANKAYANDEH")),
        Triple("بانک شهر", listOf("بانک شهر", "اسمارت شهر"), listOf("SHAHR", "BANKSHAHR", "SHAHRBANK")),
        Triple("بانک مسکن", listOf("بانک مسکن"), listOf("MASKAN", "BANKMASKAN")),
        Triple("بانک رفاه", listOf("بانک رفاه", "رفاه کارگران"), listOf("REFAH", "BANKREFAH")),
        Triple("بانک کشاورزی", listOf("بانک کشاورزی"), listOf("KESHAVARZI", "BANKKESHAVARZI", "BKI")),
        Triple("بانک مهر ایران", listOf("مهر ایران", "قرض الحسنه مهر"), listOf("B.QMEHRIRAN", "BQMEHRIRAN", "QMEHRIRAN", "MEHRIRAN", "QMB")),
        Triple("بانک اقتصاد نوین", listOf("اقتصاد نوین"), listOf("ENBANK")),
        Triple("بانک دی", listOf("بانک دی"), listOf("DAYBANK", "BANKDAY")),
        Triple("بانک کارآفرین", listOf("بانک کارآفرین"), listOf("KARAFARIN", "KARAFARINBANK")),
        Triple("بانک سینا", listOf("بانک سینا"), listOf("SINABANK", "SINA")),
        Triple("پست بانک", listOf("پست بانک"), listOf("POSTBANK")),
        Triple("بانک گردشگری", listOf("بانک گردشگری"), listOf("GARDESHGARI", "GARDESHGARIBANK")),
        Triple("بانک توسعه تعاون", listOf("توسعه تعاون"), listOf("TOSEETAAVON", "TTBANK")),
        Triple("بانک خاورمیانه", listOf("بانک خاورمیانه"), listOf("KHAVARMIANEH")),
        Triple("بانک ایران زمین", listOf("ایران زمین"), listOf("IRANZAMIN")),
        Triple("بانک سرمایه", listOf("بانک سرمایه"), listOf("SARMAYEH")),
        Triple("بانک صنعت و معدن", listOf("صنعت و معدن"), listOf("SANATMADAN", "BIMBANK")),
        Triple("بانکینو", listOf("بانکینو"), listOf("BANKINO")),
        Triple("ویپاد (پاسارگاد)", listOf("ویپاد", "wepod"), listOf("WEPOD")),
        Triple("موسسه ملل", listOf("موسسه ملل", "بانک ملل"), listOf("MELAL", "MELALBANK"))
    )

    private val normalizedBankPatterns by lazy {
        bankPatterns.map { (bankFa, bodyKeywords, senderTokens) ->
            Triple(
                bankFa,
                bodyKeywords.map { PersianTextNormalizer.normalize(it).lowercase() },
                senderTokens
            )
        }
    }

    private val billPatterns = listOf(
        "قبض برق" to listOf("قبض برق", "نیروی برق", "توزیع برق", "توانیر", "برق مصرفی", "برق من", "tavanir", "bargheman", "کیلووات"),
        "قبض آب" to listOf("قبض آب", "قبض اب", "آب و فاضلاب", "اب و فاضلاب", "آبفا", "ابفا", "آب‌بها", "آب بها", "بهای آب", "اب بها", "بهای اب", "آب مصرفی", "اب مصرفی", "شرکت آب", "امور آب", "سازمان آب", "abfa", "nww.ir"),
        "قبض گاز" to listOf("قبض گاز", "شرکت گاز", "گازرسانی", "گاز مصرفی", "nigc", "مترمکعب"),
        "قبض تلفن ثابت" to listOf("قبض تلفن ثابت", "قبض تلفن", "صورتحساب تلفن", "مخابرات", "tci.ir"),
        "قبض موبایل" to listOf("قبض موبایل", "قبض همراه اول", "قبض ایرانسل", "قبض رایتل", "صورتحساب میان دوره", "صورتحساب پایان دوره", "صورتحساب میاندوره", "صورتحساب پایاندوره", "صورتحساب دوره"),
        "عوارض و جریمه خودرو" to listOf("عوارض آزادراهی", "جریمه رانندگی", "خلافی خودرو", "قبض جریمه", "آنی رو"),
        "قبض شهرداری و مالیات" to listOf("عوارض نوسازی", "قبض شهرداری", "عوارض کسب", "سازمان امور مالیاتی", "بدهی مالیاتی")
    )

    private val normalizedBillPatterns by lazy {
        billPatterns.map { (billFa, keywords) ->
            billFa to keywords.map { PersianTextNormalizer.normalize(it).lowercase() }
        }
    }

    private val utilitySenderMap = listOf(
        "قبض برق" to listOf("TAVANIR", "BARGHEMAN"),
        "قبض آب" to listOf("ABFA"),
        "قبض گاز" to listOf("NIGC"),
        "قبض تلفن ثابت" to listOf("TCI"),
        "عوارض و جریمه خودرو" to listOf("RAHOR"),
        "قبض شهرداری و مالیات" to listOf("TAX")
    )

    private val riskyTldRegex = Regex("""https?://[^\s]+\.(?:xyz|top|click|buzz|icu|tk|ml|ga|cf|apk)\b""", RegexOption.IGNORE_CASE)
    private val ipUrlRegex = Regex("""https?://\d{1,3}(?:\.\d{1,3}){3}""")
    private val apkFileRegex = Regex("""\.apk\b|نصب برنامه|اپلیکیشن.*لینک|دانلود مستقیم""", RegexOption.IGNORE_CASE)
    private val mobileSenderRegex = Regex("^09\\d{9}$")

    private val trustedBankOnlySenders = setOf(
        "MELLAT", "BANKMELLAT", "MELLATBANK",
        "BMI", "BMIBANK", "MELLI", "BANKMELLI", "BAAM", "BAMI",
        "TEJARAT", "TEJARATBANK", "BANKTEJARAT",
        "SADERAT", "BANKSADERAT", "SADERATBANK", "BSI",
        "SAMAN", "BANKSAMAN", "SAMANBANK", "SB24",
        "PASARGAD", "BANKPASARGAD", "BPI",
        "PARSIAN", "BANKPARSIAN", "PARSIANBANK", "PEC",
        "AYANDEH", "BANKAYANDEH", "BA24",
        "SEPAH", "BANKSEPAH", "SEPAHBANK", "OMIDBANK",
        "BLUBANK", "BLU", "SIB", "SIBBANK",
        "SHAHR", "BANKSHAHR", "SHAHRBANK",
        "REFAH", "BANKREFAH",
        "MASKAN", "BANKMASKAN",
        "KESHAVARZI", "BANKKESHAVARZI", "BKI",
        "RESALAT", "BANKRESALAT",
        "B.QMEHRIRAN", "BQMEHRIRAN", "QMEHRIRAN", "MEHRIRAN", "QMB",
        "ENBANK", "DAYBANK", "BANKDAY",
        "KARAFARIN", "KARAFARINBANK",
        "SINA", "SINABANK", "POSTBANK",
        "GARDESHGARI", "GARDESHGARIBANK",
        "TOSEETAAVON", "TTBANK", "KHAVARMIANEH", "MEBANK", "IRANZAMIN", "IZBANK",
        "SARMAYEH", "SANATMADAN", "BIMBANK", "BANKINO", "BAANK",
        "WEPOD", "MELAL", "MELALBANK", "SHAPARAK", "SADAD", "SADADPSP", "BEHPARDAKHT", "SEP"
    )

    private val trustedPersianBankSenders = setOf(
        "بانک ملت", "بانک ملی", "بانک صادرات", "بانک تجارت", "بانک سپه",
        "بانک سامان", "بانک پاسارگاد", "بانک پارسیان", "بلوبانک", "بانک آینده",
        "بانک شهر", "بانک مسکن", "بانک رفاه", "بانک کشاورزی", "بانک رسالت",
        "مهر ایران", "بانک مهر ایران", "اقتصاد نوین", "بانک اقتصاد نوین", "بانک دی",
        "بانک کارآفرین", "بانک سینا", "پست بانک", "بانک گردشگری",
        "بانک توسعه تعاون", "بانک خاورمیانه", "بانک ایران زمین", "بانک سرمایه",
        "بانک صنعت و معدن", "بانکینو", "ویپاد", "موسسه ملل", "شاپرک"
    )

    private val normalizedPersianBankSenders by lazy {
        trustedPersianBankSenders.map { PersianTextNormalizer.normalize(it) }
    }

    private val trustedBankShortcodes = setOf(
        "9830005006", "30005006",
        "9820005006", "20005006",
        "98200030", "200030",
        "9830007200", "30007200",
        "098000017", "98000017",
        "98300094", "300094",
        "98300096", "300096",
        "98300011", "300011",
        "98300022", "300022",
        "98200014", "200014",
        "98200022", "200022",
        "9830006020", "30006020",
        "9830001500", "30001500",
        "9830009000", "30009000"
    )

    private val trustedBankUtilityGovSenders = trustedBankOnlySenders + setOf(
        "POST", "IRANPOST", "TIPAX", "MAHEX", "CHAPAR",
        "ADLIRAN", "SANA", "NAJA", "EPOLICE", "RAHOR", "FATA", "POLICEFATA",
        "TAVANIR", "BARGHEMAN", "ABFA", "NIGC", "TCI", "TAX", "INTAMEDIA",
        "TAMINEJTEMAEI", "TAMIN", "SABTEAHVAL", "MYGOV", "MYGOVIR", "DOLAT",
        "SEJAM", "CSDIRAN", "MOFID", "EMOFID", "AGAH"
    )

    private val trustedOfficialPersianBankGovSenders = trustedPersianBankSenders + setOf(
        "قوه قضاییه", "سامانه ثنا", "پلیس راهور", "پلیس فتا", "اداره مالیات",
        "شرکت گاز", "توانیر", "آبفا", "پنجره ملی خدمات دولت", "تامین اجتماعی", "ثبت احوال"
    )

    private val normalizedPersianBankGovSenders by lazy {
        trustedOfficialPersianBankGovSenders.map { PersianTextNormalizer.normalize(it) }
    }

    private val trustedBankUtilityShortcodes = trustedBankShortcodes + setOf(
        "10008368", "9810008368", "9810001521", "10001521", "30001521",
        "30005151", "9830005151", "9820001055", "9830009090", "9820002020",
        "985000400", "9850004000", "9810000111", "10000111", "9990", "989990",
        "121", "122", "194"
    )

    private val knownNonBankOfficialSenders = setOf(
        "DIGIKALA", "DGKALA", "DIGICLUB", "DIGIPAY", "DIGISTYLE", "FIDIBO",
        "SNAPP", "SNAPPFOOD", "SNAPPPAY", "SNAPPBOX", "SNAPPMARKET", "SNAPPTRIP", "SNAPPDOCTOR",
        "TAPSI", "BASALAM", "TOROB", "DIVAR", "SHEYPOOR", "ALIBABA", "MRBILIT", "FLIGHTIO", "JABAMA", "OTAGHAK",
        "AZKI", "BIMITO", "BIMEMARKET", "BIMEBAZAR", "BIME", "BIMEIRAN",
        "OKALA", "KHANOMI", "BANIMODE", "TAGHCHE",
        "WALLGOLD", "MILLIGOLD", "GOLDIKA", "TALASEA", "ZARMIND",
        "NOBITEX", "WALLEX", "BITPIN", "RAMZINEX", "TETHERLAND", "ABAN", "OMPFINEX", "TABDEAL", "BIT24",
        "AP", "ASANPARDAKHT", "724", "IVA", "EWA", "EWANO",
        "IRANCELL", "MTNIRANCELL", "MTN", "MCI", "HAMRAH", "HAMRAHAVAL", "HAMRAH_AVAL", "HAMRAH-AVAL",
        "HAMRAHEAVAL", "HAMRAHEMAN", "IRMCI", "IR-MCI", "MYMCI",
        "RIGHTEL", "SHATEL", "SHATELMOBILE", "ASIATECH", "MOBINNET", "PARSONLINE", "HIWEB", "ZITEL", "SAMANTEL", "APTEL",
        "POST", "IRANPOST", "TIPAX", "MAHEX", "CHAPAR",
        "NAJA", "EPOLICE", "RAHOR", "FATA", "POLICEFATA", "ADLIRAN", "SANA",
        "TAVANIR", "BARGHEMAN", "ABFA", "NIGC", "TCI", "TAX", "INTAMEDIA",
        "TAMINEJTEMAEI", "TAMIN", "SABTEAHVAL", "MYGOV", "MYGOVIR", "DOLAT", "SEJAM", "CSDIRAN", "MOFID", "EMOFID", "AGAH"
    )

    private val knownNonBankOfficialPersianSenders = setOf(
        "دیجی کالا", "دیجی‌کالا", "دیجی پی", "دیجی‌پی",
        "اسنپ", "اسنپ پی", "اسنپ فود", "تپسی", "باسلام", "ترب", "دیوار", "شیپور", "علی بابا", "مستر بلیط", "اتاقک", "جاباما",
        "ازکی", "بیمیتو", "بیمه بازار", "بیمه ایران", "بیمه", "اوکالا", "آپ", "ایوا", "اوانو",
        "نوبیتکس", "والکس", "بیت پین", "رمزینکس", "تترلند", "تبدیل", "میلی", "طلاسی", "وال گلد", "گلدیکا",
        "همراه اول", "همراه من", "ایرانسل", "رایتل", "شاتل", "موبین نت", "آسیاتک", "های وب", "زیتل", "مخابرات",
        "پلیس فتا", "پلیس راهور", "پلیس +10", "پست", "تیپاکس", "ماهکس", "چاپار",
        "توانیر", "آبفا", "شرکت گاز", "سامانه ثنا", "قوه قضاییه", "اداره مالیات", "تامین اجتماعی", "سجام", "مفید", "آگاه"
    )

    private val normalizedNonBankOfficialPersianSenders by lazy {
        knownNonBankOfficialPersianSenders.map { PersianTextNormalizer.normalize(it) }
    }

    private val trustedOfficialSenders = trustedBankUtilityGovSenders + knownNonBankOfficialSenders

    private val trustedOfficialPersianSenders = trustedOfficialPersianBankGovSenders + knownNonBankOfficialPersianSenders

    private val normalizedTrustedOfficialPersianSenders by lazy {
        trustedOfficialPersianSenders.map { PersianTextNormalizer.normalize(it) }
    }

    private val trustedShortcodes = trustedBankUtilityShortcodes

    private val utilityHostPattern = Regex("^(?:[a-z0-9-]+\\.)?(?:abfa|tavanir|nigc)[a-z0-9-]*\\.ir$")

    private val officialVerifiedDomains = listOf(
        "gov.ir", "my.gov.ir", "sso.my.gov.ir", "tax.gov.ir", "sabteahval.ir", "iran.gov.ir", "dolat.ir",
        "adliran.ir", "epolice.ir", "tamin.ir", "tavanir.org.ir", "abfa.ir", "nww.ir", "ghabz.ir",
        "bargheman.com", "nigc.ir", "tci.ir", "post.ir", "tipaxco.com", "mahex.com", "chaparnet.com", "iran.ir",
        "shaparak.ir", "bmi.ir", "my.bmi.ir", "baam.ir", "bankmellat.ir", "mellat.ir", "tejaratbank.ir",
        "bsi.ir", "banksepah.ir", "sepahbank.ir", "sb24.ir", "sb24.com", "bpi.ir",
        "parsian-bank.ir", "pec.ir", "sep.ir", "sadadpsp.ir", "behpardakht.com",
        "blubank.com", "blubank.ir", "blu.bank", "wepod.ir", "pod.ir", "bankino.ir", "sibbank.ir",
        "qmb.ir", "rqb.ir", "shahr-bank.ir", "refah-bank.ir", "bank-maskan.ir", "bki.ir",
        "enbank.ir", "sinabank.ir", "day24.ir", "bankday.ir", "karafarinbank.ir",
        "ba24.ir", "postbank.ir", "tourismbank.ir", "gardeshgari.ir", "melalbank.ir",
        "sarmayebank.ir", "bim.ir", "ttbank.ir", "izbank.ir", "middleeastbank.ir", "khavarmianeh.ir",
        "sejam.ir", "csdiran.ir", "emofid.com", "agah.com",
        "724.ir", "asanpardakht.ir", "asanpardakht.net", "ewano.app", "ewano.ir",
        "digikala.com", "dgkl.ir", "digistyle.com", "mydigipay.com", "digipay.ir", "fidibo.com",
        "snapp.ir", "snapp.taxi", "snappfood.ir", "snapppay.ir", "snapp.link", "snappmarket.com", "snapp.market", "snapptrip.com", "snappdoctor.ir",
        "tapsi.ir", "basalam.com", "torob.com", "divar.ir", "sheypoor.com", "alibaba.ir", "mrbilit.com", "flightio.com", "jabama.com", "otaghak.com",
        "okala.com", "banimode.com", "khanoumi.com", "taghche.com",
        "azki.com", "bimebazar.com", "iraninsurance.ir", "bimehiran.ir",
        "nobitex.ir", "wallex.ir", "bitpin.ir", "ramzinex.com", "tetherland.com",
        "milligold.ir", "wallgold.ir", "talasea.ir", "goldika.ir",
        "irancell.ir", "my.irancell.ir", "lenz.ir", "mci.ir", "my.mci.ir", "hamrah.ir", "hamrah-aval.ir", "hamraheman.ir",
        "rightel.ir", "my.rightel.ir", "shatel.ir", "my.shatel.ir", "asiatech.ir", "mobinnet.net", "hiweb.ir",
        "cafebazaar.ir", "myket.ir", "play.google.com"
    )

    private val calendarThreadLocal: ThreadLocal<Calendar> = ThreadLocal.withInitial { Calendar.getInstance() }

    private val officialVerifiedDomainsSet: Set<String> = officialVerifiedDomains.toHashSet()

    private fun extractHost(url: String): String {
        return url.lowercase()
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore("/")
            .substringBefore("?")
            .substringBefore(":")
            .removePrefix("www.")
    }

    private fun isDomainMatch(host: String, domain: String): Boolean {
        return host == domain || host.endsWith(".$domain")
    }

    fun isOfficialDomain(url: String): Boolean {
        val host = extractHost(url)
        if (host.isBlank()) return false
        if (host in officialVerifiedDomainsSet) return true
        // Walk parent subdomains (e.g., sub.my.mci.ir -> my.mci.ir -> mci.ir) in O(labels)
        var dotIdx = host.indexOf('.')
        while (dotIdx >= 0 && dotIdx + 1 < host.length) {
            val suffix = host.substring(dotIdx + 1)
            if (suffix in officialVerifiedDomainsSet) return true
            dotIdx = host.indexOf('.', dotIdx + 1)
        }
        return utilityHostPattern.matches(host)
    }

    private fun isOfficialAppStoreDomain(url: String): Boolean {
        val host = extractHost(url)
        return isDomainMatch(host, "cafebazaar.ir") ||
            isDomainMatch(host, "myket.ir") ||
            isDomainMatch(host, "play.google.com")
    }

    private fun isOfficialGovDomain(url: String): Boolean {
        val host = extractHost(url)
        return isDomainMatch(host, "gov.ir") ||
            isDomainMatch(host, "adliran.ir") ||
            isDomainMatch(host, "epolice.ir") ||
            isDomainMatch(host, "tamin.ir")
    }

    private fun isAsciiAlphaNum(ch: Char): Boolean {
        return (ch in 'A'..'Z') || (ch in '0'..'9')
    }

    private fun matchesTokenWithBoundaries(upperSender: String, upperToken: String): Boolean {
        var idx = upperSender.indexOf(upperToken)
        while (idx >= 0) {
            val leftOk = idx == 0 || !isAsciiAlphaNum(upperSender[idx - 1])
            val end = idx + upperToken.length
            val rightOk = end == upperSender.length || !isAsciiAlphaNum(upperSender[end])
            if (leftOk && rightOk) return true
            idx = upperSender.indexOf(upperToken, idx + 1)
        }
        return false
    }

    fun matchesSenderToken(rawSender: String, token: String): Boolean {
        val upperSender = rawSender.trim().uppercase()
        if (upperSender.isBlank() || token.isBlank()) return false
        val upperToken = token.uppercase()
        if (upperToken.all { it.isDigit() }) {
            val senderDigits = PersianTextNormalizer.normalizeSender(upperSender).filter { it.isDigit() }
            return senderDigits == upperToken || (upperToken.length >= 6 && senderDigits.endsWith(upperToken))
        }
        val compactSender = buildString(upperSender.length) {
            for (ch in upperSender) {
                if (ch != ' ' && ch != '-' && ch != '_' && ch != '.') append(ch)
            }
        }
        val compactToken = buildString(upperToken.length) {
            for (ch in upperToken) {
                if (ch != ' ' && ch != '-' && ch != '_' && ch != '.') append(ch)
            }
        }
        if (compactSender == compactToken) return true
        return matchesTokenWithBoundaries(upperSender, upperToken)
    }

    private val iranianMobileNumberRegex = Regex("^09[0-79]\\d{8}$")
    private val intlPlusMobileRegex = Regex("^\\+[1-9]\\d{9,14}$")
    private val intlZeroZeroMobileRegex = Regex("^00[1-9]\\d{9,14}$")

    fun isPersonalMobileSender(sender: String): Boolean {
        val norm = PersianTextNormalizer.normalizeSender(sender)
        return mobileSenderRegex.matches(norm)
    }

    fun isRealMobilePhoneNumber(sender: String): Boolean {
        val raw = sender.trim()
        if (raw.isEmpty() || raw == "نامشخص") return false
        val norm = PersianTextNormalizer.normalizeSender(raw)
        if (iranianMobileNumberRegex.matches(norm)) return true
        if (!norm.startsWith("+98") && intlPlusMobileRegex.matches(norm)) return true
        if (!norm.startsWith("0098") && intlZeroZeroMobileRegex.matches(norm)) return true
        return false
    }

    fun isOfficialBankSender(sender: String): Boolean {
        val trimmed = sender.trim()
        if (trimmed.isBlank()) return false
        if (trustedBankOnlySenders.any { matchesSenderToken(trimmed, it) }) return true
        val normFa = PersianTextNormalizer.normalize(trimmed)
        if (normalizedPersianBankSenders.any { normFa.contains(it) }) return true
        val normDigits = PersianTextNormalizer.normalizeSender(trimmed).filter { it.isDigit() }
        return normDigits.isNotEmpty() && trustedBankShortcodes.any { normDigits == it || normDigits.endsWith(it) }
    }

    fun isKnownNonBankOfficialSender(sender: String): Boolean {
        val trimmed = sender.trim()
        if (trimmed.isBlank()) return false
        if (isOfficialBankSender(trimmed)) return false
        if (knownNonBankOfficialSenders.any { matchesSenderToken(trimmed, it) }) return true
        val normFa = PersianTextNormalizer.normalize(trimmed)
        return normalizedNonBankOfficialPersianSenders.any { normFa.contains(it) }
    }

    fun isTrustedOfficialSender(sender: String): Boolean {
        val trimmed = sender.trim()
        if (trimmed.isBlank()) return false
        if (trustedOfficialSenders.any { matchesSenderToken(trimmed, it) }) return true
        val normFa = PersianTextNormalizer.normalize(trimmed)
        if (normalizedTrustedOfficialPersianSenders.any { normFa.contains(it) }) return true
        val normDigits = PersianTextNormalizer.normalizeSender(trimmed).filter { it.isDigit() }
        return normDigits.isNotEmpty() && trustedShortcodes.any { normDigits == it || normDigits.endsWith(it) }
    }

    fun isTrustedBankOrGovSender(sender: String): Boolean {
        val trimmed = sender.trim()
        if (trimmed.isBlank()) return false
        if (trustedBankUtilityGovSenders.any { matchesSenderToken(trimmed, it) }) return true
        val normFa = PersianTextNormalizer.normalize(trimmed)
        if (normalizedPersianBankGovSenders.any { normFa.contains(it) }) return true
        val normDigits = PersianTextNormalizer.normalizeSender(trimmed).filter { it.isDigit() }
        return normDigits.isNotEmpty() && trustedBankUtilityShortcodes.any { normDigits == it || normDigits.endsWith(it) }
    }

    fun hasNonBankOfficialBodyContext(corpus: String): Boolean {
        return corpus.contains("پلیس فتا") ||
            corpus.contains("پلیس فضای تولید") ||
            corpus.contains("طلای دیجیتال") ||
            corpus.contains("طلای 18 عیار") ||
            corpus.contains("طلای ۱۸ عیار") ||
            corpus.contains("میلی گرم طلا") ||
            corpus.contains("میلی‌گرم طلا") ||
            corpus.contains("دیجی کالا") ||
            corpus.contains("دیجی‌کالا") ||
            corpus.contains("دیجی پی") ||
            corpus.contains("دیجی‌پی") ||
            corpus.contains("همراه اول") ||
            corpus.contains("ایرانسل") ||
            corpus.contains("رایتل") ||
            corpus.contains("اسنپ") ||
            corpus.contains("تپسی") ||
            corpus.contains("صرافی") ||
            corpus.contains("نوبیتکس") ||
            corpus.contains("والکس") ||
            corpus.contains("بیت پین") ||
            corpus.contains("رمزینکس") ||
            corpus.contains("تتر") ||
            corpus.contains("کیف پول") ||
            corpus.contains("بازپرداخت وجه") ||
            corpus.contains("سفارش شما") ||
            corpus.contains("کد رهگیری") ||
            corpus.contains("مرسوله") ||
            corpus.contains("فروشگاه") ||
            corpus.contains("باشگاه مشتریان")
    }

    private fun detectAnyBankMentionFaFromCorpus(sender: String, corpus: String): String? {
        for ((bankFa, bodyKeywords, senderTokens) in normalizedBankPatterns) {
            if (senderTokens.any { matchesSenderToken(sender, it) }) {
                return bankFa
            }
            if (bodyKeywords.any { corpus.contains(it) }) {
                return bankFa
            }
        }
        return null
    }

    private fun detectAnyBankMentionFa(sender: String, body: String): String? {
        val normBody = PersianTextNormalizer.normalize(body).lowercase()
        val zwnjCollapsed = PersianTextNormalizer.normalizeZwnjCollapsed(body).lowercase()
        val deobfBody = PersianTextNormalizer.deobfuscate(body).lowercase()
        val corpus = "$normBody\n$zwnjCollapsed\n$deobfBody"
        return detectAnyBankMentionFaFromCorpus(sender, corpus)
    }

    fun detectBankNameFa(sender: String, body: String, isContact: Boolean = false): String? {
        val pre = PersianTextNormalizer.buildPrecomputedText(sender, body)
        return detectBankNameFaPrecomputed(sender, pre.searchCorpus, isContact)
    }

    internal fun detectBankNameFaPrecomputed(
        sender: String,
        searchCorpus: String,
        isContact: Boolean = false
    ): String? {
        if (isContact || isPersonalMobileSender(sender) || isKnownNonBankOfficialSender(sender)) {
            return null
        }
        val officialBank = isOfficialBankSender(sender)
        if (!officialBank) {
            if (hasNonBankOfficialBodyContext(searchCorpus) ||
                searchCorpus.contains("لغو11") ||
                searchCorpus.contains("لغو 11") ||
                searchCorpus.contains("کد تخفیف") ||
                searchCorpus.contains("جشنواره")
            ) {
                return null
            }
        }
        return detectAnyBankMentionFaFromCorpus(sender, searchCorpus)
    }

    fun detectBillTypeFa(sender: String, body: String): String? {
        val pre = PersianTextNormalizer.buildPrecomputedText(sender, body)
        return detectBillTypeFaPrecomputed(sender, pre.searchCorpus)
    }

    internal fun detectBillTypeFaPrecomputed(sender: String, searchCorpus: String): String? {
        val corpus = searchCorpus
        val senderUpper = sender.trim().uppercase()

        val hasHardBillIds = corpus.contains("شناسه قبض") || corpus.contains("شناسه پرداخت")
        val hasPromoBait = corpus.contains("لغو11") ||
            corpus.contains("لغو 11") ||
            corpus.contains("کد تخفیف") ||
            corpus.contains("بن تخفیف") ||
            corpus.contains("فروش ویژه") ||
            corpus.contains("جشنواره") ||
            corpus.contains("قرعه کشی") ||
            corpus.contains("وام فوری") ||
            corpus.contains("خرید اقساط") ||
            corpus.contains("پرداخت اقساط") ||
            corpus.contains("نقد و اقساط") ||
            PersianTextNormalizer.containsWholeWord(corpus, "تخفیف") ||
            corpus.contains("هدیه نقدی") ||
            corpus.contains("نصب اپلیکیشن") ||
            corpus.contains("نصب برنامه") ||
            corpus.contains("تعمیر پکیج") ||
            corpus.contains("سرویس کولر") ||
            corpus.contains("لوله کشی") ||
            corpus.contains("نشت یابی") ||
            corpus.contains("نمایندگی مجاز") ||
            corpus.contains("فقط امروز") ||
            corpus.contains("از دست ندهید")

        // Never label commercial/promotional ads as bills unless explicit official bill IDs exist without cancel11
        if ((hasPromoBait && !hasHardBillIds) || corpus.contains("لغو11") || corpus.contains("لغو 11")) {
            return null
        }

        val hasBillStructure = hasHardBillIds ||
            PersianTextNormalizer.containsWholeWord(corpus, "قبض") ||
            corpus.contains("صورتحساب") ||
            corpus.contains("بدهی") ||
            corpus.contains("مبلغ") ||
            corpus.contains("ریال") ||
            PersianTextNormalizer.containsWholeWord(corpus, "تومان") ||
            corpus.contains("مهلت پرداخت") ||
            corpus.contains("شماره اشتراک") ||
            corpus.contains("کد اشتراک") ||
            corpus.contains("شناسه اشتراک") ||
            corpus.contains("قرائت کنتور") ||
            corpus.contains("دوره") ||
            corpus.contains("پلاک")

        if (!hasBillStructure) {
            return null
        }

        for ((billFa, tokens) in utilitySenderMap) {
            if (tokens.any { matchesSenderToken(senderUpper, it) }) {
                return billFa
            }
        }

        for ((billFa, keywords) in normalizedBillPatterns) {
            if (keywords.any { corpus.contains(it) }) {
                return billFa
            }
        }
        if (hasHardBillIds) {
            return "قبض خدماتی"
        }
        return null
    }

    fun detectScamWarningFa(sender: String, body: String, isContact: Boolean): String? {
        if (isContact) return null
        val pre = PersianTextNormalizer.buildPrecomputedText(sender, body)
        val links = SecurityLockHelper.extractLinksOnly(body)
        return detectScamWarningFaPrecomputed(
            sender = sender,
            body = body,
            isContact = false,
            searchCorpus = pre.searchCorpus,
            links = links,
            normalizedSender = pre.normalizedSender
        )
    }

    internal fun detectScamWarningFaPrecomputed(
        sender: String,
        body: String,
        isContact: Boolean,
        searchCorpus: String,
        links: List<String>,
        normalizedSender: String = PersianTextNormalizer.normalizeSender(sender)
    ): String? {
        if (isContact) return null

        val isMobileSender = mobileSenderRegex.matches(normalizedSender)
        val isForeignIntlSender = (!normalizedSender.startsWith("+98") && intlPlusMobileRegex.matches(normalizedSender)) ||
            (!normalizedSender.startsWith("0098") && intlZeroZeroMobileRegex.matches(normalizedSender))
        val corpus = searchCorpus
        val isApkLink = corpus.contains(".apk")
        val trustedSender = isTrustedOfficialSender(sender)
        val nonOfficialLinks = links.filter { !isOfficialDomain(it) }

        // Trusted official gateways (e.g., HAMRAHAVAL, IRANCELL, banks, gov portals) are exempt from false-positive phishing flags
        // unless an explicit .apk malware link or an actual homograph spoof on a non-official domain is present.
        if (trustedSender && !isApkLink) {
            val nonOfficialSpoof = nonOfficialLinks.firstNotNullOfOrNull { SecurityLockHelper.detectHomographAttack(it) }
            if (nonOfficialSpoof == null) {
                return null
            }
            return "هشدار کلاهبرداری (Homograph): $nonOfficialSpoof"
        }

        val rawHomographWarning = SecurityLockHelper.detectRawHomographInBody(body)
        if (rawHomographWarning != null) {
            return "هشدار کلاهبرداری (Homograph): $rawHomographWarning"
        }
        val linkHomographWarning = links.firstNotNullOfOrNull { SecurityLockHelper.detectHomographAttack(it) }
        if (linkHomographWarning != null) {
            return "هشدار کلاهبرداری (Homograph): $linkHomographWarning"
        }

        val hasAnyLink = links.isNotEmpty() || corpus.contains("http://") || corpus.contains("https://") || corpus.contains("www.")
        val hasNonOfficialLink = nonOfficialLinks.isNotEmpty() || (hasAnyLink && links.isEmpty())
        val hasHighRiskTldOrIp = riskyTldRegex.containsMatchIn(corpus) || ipUrlRegex.containsMatchIn(corpus)

        val asksCardSecrets = corpus.contains("cvv2") ||
            (corpus.contains("تاریخ انقضا") && corpus.contains("کارت")) ||
            ((corpus.contains("رمز دوم") || corpus.contains("رمز پویا") || corpus.contains("رمز کارت")) && (hasNonOfficialLink || isForeignIntlSender)) ||
            ((corpus.contains("مسدود") || corpus.contains("رفع مسدودی") || corpus.contains("بروزرسانی اطلاعات") || corpus.contains("تکمیل اطلاعات")) &&
                (corpus.contains("حساب") || corpus.contains("کارت")) && (hasNonOfficialLink || isMobileSender || isForeignIntlSender))

        // If every URL belongs to a verified Iranian bank/gov/store domain and no card-secret harvesting occurs, it is legitimate
        if (links.isNotEmpty() && nonOfficialLinks.isEmpty() && !asksCardSecrets && !isApkLink && !isForeignIntlSender) {
            return null
        }

        // Standard bank transaction or order status SMS with no non-official links and no secret requests are never phishing
        val looksLikeLegitimateBankOrOrder = (corpus.contains("واریز") || corpus.contains("برداشت") ||
            corpus.contains("مانده") || corpus.contains("موجودی") || corpus.contains("سفارش شما")) &&
            !hasNonOfficialLink && !asksCardSecrets && !isApkLink && !isForeignIntlSender
        if (looksLikeLegitimateBankOrOrder) {
            return null
        }

        // 1. Fake Judiciary / Sana / Police / Subsidy / Gov SMS with non-official link or from personal/foreign number
        val claimsJudiciaryOrGov = corpus.contains("ابلاغیه") ||
            corpus.contains("سامانه ثنا") ||
            corpus.contains("قوه قضاییه") ||
            corpus.contains("احضاریه") ||
            corpus.contains("سهام عدالت") ||
            corpus.contains("کالابرگ") ||
            corpus.contains("یارانه معیشتی") ||
            corpus.contains("بسته معیشتی") ||
            corpus.contains("وام ودیعه مسکن")

        val hasOfficialGovDomain = links.isNotEmpty() && links.all { isOfficialGovDomain(it) }

        if (claimsJudiciaryOrGov && ((hasNonOfficialLink && !hasOfficialGovDomain) || isMobileSender || isForeignIntlSender)) {
            return "هشدار کلاهبرداری: ابلاغیه یا پیام دولتی جعلی با شماره شخصی یا لینک نامعتبر!"
        }

        // 2. Fake Bank / Marketplace Verification / Phishing asking for CVV2, PIN, or unblock link
        val mentionsBank = detectAnyBankMentionFaFromCorpus(sender, corpus) != null
        val hasPhishingActionBait = corpus.contains("مسدود") ||
            corpus.contains("احراز هویت") ||
            corpus.contains("رفع مسدودی") ||
            corpus.contains("تکمیل اطلاعات") ||
            corpus.contains("بروزرسانی حساب") ||
            corpus.contains("فعال سازی مجدد") ||
            corpus.contains("تایید آگهی") ||
            corpus.contains("تایید اکهی") ||
            corpus.contains("پرداخت امن")

        if (asksCardSecrets || ((mentionsBank || corpus.contains("دیوار")) && (hasHighRiskTldOrIp || (hasNonOfficialLink && hasPhishingActionBait) || (isForeignIntlSender && hasPhishingActionBait)))) {
            return "هشدار فیشینگ بانکی: احتمال سرقت اطلاعات کارت یا لینک جعلی درگاه پرداخت!"
        }

        // 3. APK Malware / Spyware SMS (exclude official Bazaar / Myket / Play Store links)
        val hasOfficialStoreOnly = links.isNotEmpty() && links.all { isOfficialAppStoreDomain(it) }
        if (apkFileRegex.containsMatchIn(corpus) && (isApkLink || hasNonOfficialLink || isMobileSender || isForeignIntlSender) && !hasOfficialStoreOnly) {
            return "هشدار بدافزار: دعوت به نصب فایل یا لینک مشکوک (خطر هک گوشی)!"
        }

        // 4. Advance-Fee Lottery / Prize Scam (specifically requests money/fee/card info or uses high-risk domain / foreign sender)
        val claimsPrize = corpus.contains("برنده شدید") || corpus.contains("برنده جایزه") ||
            corpus.contains("برنده قرعه کشی")
        val requestsFeeOrSecrets = corpus.contains("کارمزد") ||
            corpus.contains("پرداخت هزینه") ||
            corpus.contains("هزینه ارسال") ||
            corpus.contains("شماره کارت") ||
            corpus.contains("احراز هویت")
        if (claimsPrize && (requestsFeeOrSecrets || hasHighRiskTldOrIp || isForeignIntlSender)) {
            return "هشدار کلاهبرداری: پیام جعلی برنده شدن و درخواست وجه یا کلیک روی لینک مشکوک!"
        }

        // 5. High-risk TLD (.xyz, .top, .tk, .apk, etc.) or raw IP URL from unknown sender
        if (hasHighRiskTldOrIp) {
            return "مورد مشکوک: حاوی لینک یا دامنه پرخطر از فرستنده ناشناس"
        }

        // 6. Unknown sender sending shortened phishing link without obvious bulk laghv11 retail promo marker
        val hasShortenedLink = links.any { SecurityLockHelper.isSuspiciousShortenedUrl(it) }
        val isPlainPromoAd = corpus.contains("لغو11") || corpus.contains("لغو 11") ||
            corpus.contains("تخفیف") || corpus.contains("جشنواره")
        if (hasShortenedLink && !isPlainPromoAd) {
            return "هشدار فیشینگ احتمالی: لینک کوتاه‌شده مشکوک از فرستنده ناشناس!"
        }

        return null
    }

    fun persianDayOfWeekFa(dayOfWeek: Int): String = when (dayOfWeek) {
        Calendar.SATURDAY -> "شنبه"
        Calendar.SUNDAY -> "یکشنبه"
        Calendar.MONDAY -> "دوشنبه"
        Calendar.TUESDAY -> "سه‌شنبه"
        Calendar.WEDNESDAY -> "چهارشنبه"
        Calendar.THURSDAY -> "پنج‌شنبه"
        Calendar.FRIDAY -> "جمعه"
        else -> ""
    }

    /**
     * Converts Gregorian epoch millis into Persian Solar Hijri (Jalali) YYYY/MM/DD • HH:mm • DayOfWeek.
     */
    fun formatJalaliDateTimeFa(timestamp: Long): String {
        val cal = calendarThreadLocal.get()!!.apply { timeInMillis = timestamp }
        val gy = cal.get(Calendar.YEAR)
        val gm = cal.get(Calendar.MONTH) + 1
        val gd = cal.get(Calendar.DAY_OF_MONTH)
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        val dayName = persianDayOfWeekFa(cal.get(Calendar.DAY_OF_WEEK))

        val (jy, jm, jd) = gregorianToJalali(gy, gm, gd)
        val raw = String.format("%04d/%02d/%02d • %02d:%02d", jy, jm, jd, hour, minute)
        val formatted = toPersianDigitsLocal(raw)
        return if (dayName.isNotEmpty()) "$formatted • $dayName" else formatted
    }

    fun formatJalaliDateOnlyFa(timestamp: Long): String {
        val cal = calendarThreadLocal.get()!!.apply { timeInMillis = timestamp }
        val (jy, jm, jd) = gregorianToJalali(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
        val dayName = persianDayOfWeekFa(cal.get(Calendar.DAY_OF_WEEK))
        val formatted = toPersianDigitsLocal(String.format("%04d/%02d/%02d", jy, jm, jd))
        return if (dayName.isNotEmpty()) "$formatted • $dayName" else formatted
    }

    /**
     * Keeps phone numbers (especially +98...) strictly LTR inside RTL layouts so '+' never flips to the right.
     */
    fun formatSenderForRtl(sender: String): String {
        val trimmed = sender.trim()
        if (trimmed.isEmpty()) return trimmed
        val hasArabicLetters = trimmed.any {
            it in '\u0600'..'\u06FF' && it !in '\u06F0'..'\u06F9' && it !in '\u0660'..'\u0669'
        }
        val looksLikePhoneOrLatinCode = trimmed.startsWith("+") ||
            (trimmed.any { it.isDigit() } && !hasArabicLetters)
        return if (looksLikePhoneOrLatinCode) "\u2066$trimmed\u2069" else trimmed
    }

    fun gregorianToJalali(gy: Int, gm: Int, gd: Int): Triple<Int, Int, Int> {
        val gdm = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)
        val gy2 = if (gm > 2) gy + 1 else gy
        var days = 355666 + (365 * gy) + ((gy2 + 3) / 4) - ((gy2 + 99) / 100) + ((gy2 + 399) / 400) + gd + gdm[gm - 1]
        var jy = -1595 + (33 * (days / 12053))
        days %= 12053
        jy += 4 * (days / 1461)
        days %= 1461
        if (days > 365) {
            jy += (days - 1) / 365
            days = (days - 1) % 365
        }
        val (jm, jd) = if (days < 186) {
            (1 + (days / 31)) to (1 + (days % 31))
        } else {
            (7 + ((days - 186) / 30)) to (1 + ((days - 186) % 30))
        }
        return Triple(jy, jm, jd)
    }

    fun isJalaliLeapYear(jy: Int): Boolean {
        val breaks = intArrayOf(
            -61, 9, 38, 199, 426, 686, 756, 818, 1111, 1181, 1210,
            1635, 2060, 2097, 2192, 2262, 2324, 2394, 2456, 3178
        )
        var bl = breaks[0]
        var jp = breaks[0]
        var jump = 0
        for (i in 1 until breaks.size) {
            val jm = breaks[i]
            jump = jm - jp
            if (jy < jm) break
            jp = jm
            bl = jm
        }
        var n = jy - jp
        if (jump - n < 6) {
            n = n - jump + ((jump + 4) / 33) * 33
        }
        var leap = (((n + 1) % 33) - 1) % 4
        if (leap == -1) leap = 4
        return leap == 0
    }

    fun jalaliMonthLength(jy: Int, jm: Int): Int = when {
        jm in 1..6 -> 31
        jm in 7..11 -> 30
        jm == 12 -> if (isJalaliLeapYear(jy)) 30 else 29
        else -> 30
    }

    fun persianMonthNameFa(jm: Int): String = when (jm) {
        1 -> "فروردین"
        2 -> "اردیبهشت"
        3 -> "خرداد"
        4 -> "تیر"
        5 -> "مرداد"
        6 -> "شهریور"
        7 -> "مهر"
        8 -> "آبان"
        9 -> "آذر"
        10 -> "دی"
        11 -> "بهمن"
        12 -> "اسفند"
        else -> ""
    }

    /**
     * Converts Solar Hijri (Jalali) year, month (1..12), day (1..31) to Gregorian Triple(gy, gm, gd).
     */
    fun jalaliToGregorian(jy: Int, jm: Int, jd: Int): Triple<Int, Int, Int> {
        val jyAdj = jy + 1595
        var days = -355668 + (365 * jyAdj) + ((jyAdj / 33) * 8) + (((jyAdj % 33) + 3) / 4) + jd +
            if (jm < 7) (jm - 1) * 31 else ((jm - 7) * 30) + 186
        var gy = 400 * (days / 146097)
        days %= 146097
        if (days > 36524) {
            gy += 100 * (--days / 36524)
            days %= 36524
            if (days >= 365) days++
        }
        gy += 4 * (days / 1461)
        days %= 1461
        if (days > 365) {
            gy += (days - 1) / 365
            days = (days - 1) % 365
        }
        var gd = days + 1
        val salA = intArrayOf(
            0, 31,
            if ((gy % 4 == 0 && gy % 100 != 0) || (gy % 400 == 0)) 29 else 28,
            31, 30, 31, 30, 31, 31, 30, 31, 30, 31
        )
        var gm = 1
        while (gm <= 12 && gd > salA[gm]) {
            gd -= salA[gm]
            gm++
        }
        return Triple(gy, gm, gd)
    }

    fun formatCountdownFa(targetMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
        val diff = targetMillis - nowMillis
        if (diff <= 0L) return "هم‌اکنون"
        val totalMinutes = ((diff + 59_999L) / 60_000L).toInt()
        val days = totalMinutes / (24 * 60)
        val hours = (totalMinutes % (24 * 60)) / 60
        val mins = totalMinutes % 60
        val parts = mutableListOf<String>()
        if (days > 0) parts += "${toPersianDigitsLocal(days.toString())} روز"
        if (hours > 0) parts += "${toPersianDigitsLocal(hours.toString())} ساعت"
        if (mins > 0 && days == 0) parts += "${toPersianDigitsLocal(mins.toString())} دقیقه"
        if (parts.isEmpty()) return "کمتر از ۱ دقیقه دیگر"
        return "${parts.joinToString(" و ")} دیگر"
    }

    private fun toPersianDigitsLocal(input: String): String {
        val p = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')
        return buildString(input.length) {
            for (ch in input) {
                if (ch in '0'..'9') append(p[ch - '0']) else append(ch)
            }
        }
    }
}
