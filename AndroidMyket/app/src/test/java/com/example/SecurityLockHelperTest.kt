package com.example

import com.example.security.SecurityLockHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityLockHelperTest {

    @Test
    fun `salted pin hash uses PBKDF2 verifies correct pin rejects wrong pin and supports legacy sha256`() {
        val salt = SecurityLockHelper.generateSaltHex()
        val hash = SecurityLockHelper.hashPin("1379", salt)

        assertTrue(hash.startsWith("pbkdf2v1$"))
        assertTrue(SecurityLockHelper.verifyPin("1379", salt, hash))
        assertFalse(SecurityLockHelper.verifyPin("0000", salt, hash))
        assertFalse(SecurityLockHelper.verifyPin("1379", "", hash))
        assertFalse(SecurityLockHelper.verifyPin("1379", salt, ""))
        assertNotEquals(hash, SecurityLockHelper.hashPin("1379", SecurityLockHelper.generateSaltHex()))

        // Backward compatibility with legacy salted SHA-256 PIN digest
        val md = java.security.MessageDigest.getInstance("SHA-256")
        md.update(salt.toByteArray(Charsets.UTF_8))
        val legacyHash = md.digest("2468".toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
        assertTrue(SecurityLockHelper.verifyPin("2468", salt, legacyHash))
        assertFalse(SecurityLockHelper.verifyPin("9999", salt, legacyHash))
    }

    @Test
    fun `sanitizeExternalUrl rejects dangerous schemes userinfo spoofing and normalizes domains`() {
        assertNull(SecurityLockHelper.sanitizeExternalUrl("javascript:alert(1)"))
        assertNull(SecurityLockHelper.sanitizeExternalUrl("intent://scan/#Intent;end"))
        assertNull(SecurityLockHelper.sanitizeExternalUrl("file:///etc/passwd"))
        assertNull(SecurityLockHelper.sanitizeExternalUrl("data:text/html,<script>"))
        assertNull(SecurityLockHelper.sanitizeExternalUrl("content://sms/inbox"))
        assertNull(SecurityLockHelper.sanitizeExternalUrl("tel:+989120000000"))
        assertNull(SecurityLockHelper.sanitizeExternalUrl("sms:3000"))
        assertNull(SecurityLockHelper.sanitizeExternalUrl("https://bank.ir@evil.com/login"))

        assertEquals("https://shaparak.ir/pay", SecurityLockHelper.sanitizeExternalUrl("shaparak.ir/pay"))
        assertEquals("https://bmi.ir", SecurityLockHelper.sanitizeExternalUrl("https://bmi.ir"))
    }

    @Test
    fun `validateHttpsEndpointUrl blocks cleartext HTTP and SSRF internal targets`() {
        assertTrue(SecurityLockHelper.validateHttpsEndpointUrl("").isSuccess)
        assertTrue(SecurityLockHelper.validateHttpsEndpointUrl("https://api.example.ir/spam").isSuccess)

        assertTrue(SecurityLockHelper.validateHttpsEndpointUrl("http://api.example.ir/spam").isFailure)
        assertTrue(SecurityLockHelper.validateHttpsEndpointUrl("https://localhost/spam").isFailure)
        assertTrue(SecurityLockHelper.validateHttpsEndpointUrl("https://127.0.0.1/spam").isFailure)
        assertTrue(SecurityLockHelper.validateHttpsEndpointUrl("https://169.254.169.254/latest").isFailure)
        assertTrue(SecurityLockHelper.validateHttpsEndpointUrl("https://192.168.1.10/spam").isFailure)
        assertTrue(SecurityLockHelper.validateHttpsEndpointUrl("https://10.0.0.5/spam").isFailure)
        assertTrue(SecurityLockHelper.validateHttpsEndpointUrl("https://[::1]/spam").isFailure)
        assertTrue(SecurityLockHelper.validateHttpsEndpointUrl("https://user:pass@api.example.ir/spam").isFailure)
    }

    @Test
    fun `sanitizeGeminiModelName prevents path injection`() {
        assertEquals("gemini-2.5-flash", SecurityLockHelper.sanitizeGeminiModelName("gemini-2.5-flash"))
        assertEquals("gemini-2.5-pro", SecurityLockHelper.sanitizeGeminiModelName(" gemini-2.5-pro "))
        assertEquals("gemini-2.5-flash", SecurityLockHelper.sanitizeGeminiModelName("gemini/../../v1beta/evil?x=1"))
        assertEquals("gemini-2.5-flash", SecurityLockHelper.sanitizeGeminiModelName(""))
    }

    @Test
    fun `extractSmartEntities detects links phones and numeric codes accurately`() {
        val sample = "کد تایید شما: 482910\nپشتیبانی: ۰۹۱۲۳۴۵۶۷۸۹\nمشاهده قبض: my.gov.ir/bill"
        val entities = SecurityLockHelper.extractSmartEntities(sample)

        assertTrue(entities.links.contains("https://my.gov.ir/bill"))
        assertTrue(entities.phones.contains("۰۹۱۲۳۴۵۶۷۸۹"))
        assertTrue(entities.phoneTokens.any { it.displayText == "۰۹۱۲۳۴۵۶۷۸۹" && it.dialNumber == "09123456789" })
        assertTrue(entities.numbers.contains("482910"))
    }

    @Test
    fun `extractSmartEntities detects alphanumeric promo codes, formatted amounts, and excludes URLs and dates`() {
        val sample = """
            تاریخ: 1405/09/06 ساعت 12:30
            کد درگاه اسنپ پی: PAYCTSC5
            مبلغ:۱,۴۲۰,۰۰۰ ریال
            فقط ۱۰۰ کد
            B2n.ir/qb1059
            شماره پیگیری:98765432.
            لغو11
        """.trimIndent()
        val entities = SecurityLockHelper.extractSmartEntities(sample)

        assertTrue(entities.numbers.contains("PAYCTSC5"))
        assertTrue(entities.numbers.contains("۱,۴۲۰,۰۰۰"))
        assertTrue(entities.numbers.contains("۱۰۰"))
        assertTrue(entities.numbers.contains("98765432"))
        assertTrue(entities.numbers.contains("11"))
        // Should NOT falsely extract year/time/URL path digits
        assertFalse(entities.numbers.contains("1405"))
        assertFalse(entities.numbers.contains("1059"))
        assertFalse(entities.numbers.contains("12"))
        assertFalse(entities.numbers.contains("30"))
        assertTrue(entities.links.contains("https://B2n.ir/qb1059"))
    }

    @Test
    fun `extractSmartEntities preserves exact comma formatting and English vs Persian script on display and copy`() {
        val englishSample = "مبلغ قابل پرداخت: 481,800 ریال - کد تخفیف snapp20 و کد 123456"
        val englishEntities = SecurityLockHelper.extractSmartEntities(englishSample)
        val enAmount = englishEntities.numberTokens.firstOrNull { it.copyValue == "481,800" }
        assertEquals("481,800", enAmount?.displayText)
        assertEquals("481,800", enAmount?.copyValue)
        assertTrue(englishEntities.numbers.contains("snapp20"))
        assertTrue(englishEntities.numbers.contains("123456"))

        val persianSample = "مبلغ: ۴۸۱٬۸۰۰ ریال - کد تایید: ۷۶۵۴۳۲"
        val persianEntities = SecurityLockHelper.extractSmartEntities(persianSample)
        val faAmount = persianEntities.numberTokens.firstOrNull { it.copyValue == "۴۸۱٬۸۰۰" }
        assertEquals("۴۸۱٬۸۰۰", faAmount?.displayText)
        assertEquals("۴۸۱٬۸۰۰", faAmount?.copyValue)
        assertTrue(persianEntities.numbers.contains("۷۶۵۴۳۲"))
    }

    @Test
    fun `resolveOtpInOriginalScript matches English or Persian digits from original body`() {
        assertEquals(
            "482910",
            SecurityLockHelper.resolveOtpInOriginalScript("Your code is 482910", "482910")
        )
        assertEquals(
            "۴۸۲۹۱۰",
            SecurityLockHelper.resolveOtpInOriginalScript("کد تایید شما: ۴۸۲۹۱۰", "482910")
        )
    }

    @Test
    fun `sanitizeSmsRecipient normalizes persian digits and strips unsafe characters`() {
        assertEquals("+989123456789", SecurityLockHelper.sanitizeSmsRecipient("+۹۸ ۹۱۲-۳۴۵۶۷۸۹;drop"))
        assertEquals("*141*1#", SecurityLockHelper.sanitizeSmsRecipient("*۱۴۱*۱#"))
    }

    @Test
    fun `analyzeUrlSafety classifies verified contact shortener and phishing links accurately`() {
        val phishing = SecurityLockHelper.analyzeUrlSafety("http://mellat-gift-vip.top/login", isContact = false)
        assertEquals(com.example.data.model.UrlSafetyStatus.HIGH_RISK_PHISHING, phishing.status)

        val shortener = SecurityLockHelper.analyzeUrlSafety("https://b2n.ir/offer1", isContact = false)
        assertEquals(com.example.data.model.UrlSafetyStatus.SUSPICIOUS_SHORTENER, shortener.status)

        val verified = SecurityLockHelper.analyzeUrlSafety("https://my.gov.ir/service", isContact = false)
        assertEquals(com.example.data.model.UrlSafetyStatus.SAFE_VERIFIED, verified.status)

        val contactLink = SecurityLockHelper.analyzeUrlSafety("https://example-shop.com/item", isContact = true)
        assertEquals(com.example.data.model.UrlSafetyStatus.SAFE_CONTACT, contactLink.status)
    }

    @Test
    fun `homograph attack detection flags Cyrillic lookalike and punycode spoofed domains while allowing genuine Iranian banks`() {
        // Cyrillic 'а' (U+0430) and 'е' (U+0435) lookalikes spoofing bank/government domains
        val cyrillicSana = "https://\u0430dliran.ir/login"
        val sanaSafety = SecurityLockHelper.analyzeUrlSafety(cyrillicSana, isContact = false)
        assertEquals(com.example.data.model.UrlSafetyStatus.HIGH_RISK_PHISHING, sanaSafety.status)

        val bodyWarning = SecurityLockHelper.detectRawHomographInBody("ابلاغیه فوری: https://m\u0435llat-bank.ir/pay")
        assertTrue(!bodyWarning.isNullOrBlank())

        val punycodeSpoof = SecurityLockHelper.analyzeUrlSafety("https://xn--mllat-fta.top/verify", isContact = false)
        assertEquals(com.example.data.model.UrlSafetyStatus.HIGH_RISK_PHISHING, punycodeSpoof.status)

        val genuineMellat = SecurityLockHelper.analyzeUrlSafety("https://bankmellat.ir", isContact = false)
        assertEquals(com.example.data.model.UrlSafetyStatus.SAFE_VERIFIED, genuineMellat.status)
    }

    @Test
    fun `validateHttpsEndpointUrl rejects additional internal IPv4 and IPv6 ranges`() {
        assertTrue(SecurityLockHelper.validateHttpsEndpointUrl("https://0.0.0.0/rules").isFailure)
        assertTrue(SecurityLockHelper.validateHttpsEndpointUrl("https://172.16.0.10/rules").isFailure)
        assertTrue(SecurityLockHelper.validateHttpsEndpointUrl("https://100.64.0.1/rules").isFailure)
        assertTrue(SecurityLockHelper.validateHttpsEndpointUrl("https://[fc00::1]/rules").isFailure)
    }

    @Test
    fun `persian ZWNJ inside message body does not trigger false homograph warning while bidi RLO still triggers`() {
        val normalPersianWithZwnj = "مشترک گرامی همراه‌اول، قبض میان‌دوره شما در my.mci.ir آماده است."
        assertNull(SecurityLockHelper.detectRawHomographInBody(normalPersianWithZwnj))
        assertNull(SecurityLockHelper.detectHomographAttack("https://my.mci.ir/pay"))

        val dangerousBidiSpoof = "مشاهده فاکتور در https://my.mci.ir/\u202Egpj.exe"
        assertTrue(!SecurityLockHelper.detectRawHomographInBody(dangerousBidiSpoof).isNullOrBlank())
    }
}
