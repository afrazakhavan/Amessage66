package com.example

import com.example.data.model.SmsCategory
import com.example.domain.classifier.IranianSmsClassifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * قواعد دسته‌بندی پیش‌شماره‌ها (تعریف مدیر از پنل):
 * پیش‌شماره باید دسته‌بندی پیامک را به‌صورت قطعی تعیین کند و بر تشخیص محلی اولویت داشته باشد؛
 * با تغییر قواعد در پنل، سینک جدید همه پیام‌ها را با دسته درست دوباره دسته‌بندی می‌کند.
 */
class CloudSenderCategoryRuleTest {

    private fun classifyWithCloud(
        sender: String,
        cloudPrefixes: Map<String, String>
    ) = IranianSmsClassifier.classify(
        sender = sender,
        body = "متن پیامک آزمایشی برای دسته‌بندی پیش‌شماره",
        cloudCategoryPrefixes = cloudPrefixes
    )

    @Test
    fun `cloud prefix forces bank category`() {
        val res = classifyWithCloud(
            sender = "98761",
            cloudPrefixes = mapOf("9876" to SmsCategory.BANK_IMPORTANT.name)
        )
        assertEquals(SmsCategory.BANK_IMPORTANT, res.category)
        assertEquals(false, res.isAd)
    }

    @Test
    fun `cloud prefix forces bills category overriding local heuristic`() {
        // بدون قاعده ابری، این فرستنده عددی ممکن است بانکی یا خدماتی تشخیص داده شود
        val res = classifyWithCloud(
            sender = "98561",
            cloudPrefixes = mapOf("9856" to SmsCategory.BILLS.name)
        )
        assertEquals(SmsCategory.BILLS, res.category)
    }

    @Test
    fun `longest prefix wins when overlapping rules exist`() {
        val res = classifyWithCloud(
            sender = "987654",
            cloudPrefixes = mapOf(
                "98" to SmsCategory.SERVICE_BILL.name,
                "9876" to SmsCategory.BANK_IMPORTANT.name
            )
        )
        assertEquals(SmsCategory.BANK_IMPORTANT, res.category)
    }

    @Test
    fun `sender with leading plus matches normalized digits`() {
        val res = classifyWithCloud(
            sender = "+98761234",
            cloudPrefixes = mapOf("9876" to SmsCategory.SERVICE_BILL.name)
        )
        assertEquals(SmsCategory.SERVICE_BILL, res.category)
    }

    @Test
    fun `no cloud rules means normal classification continues`() {
        val withRules = classifyWithCloud("98761", mapOf("9876" to SmsCategory.BILLS.name))
        val withoutRules = classifyWithCloud("98761", emptyMap())
        assertNotEquals(withoutRules.category, withRules.category)
    }

    @Test
    fun `explicit mobile rule in 09 format matches all Iranian phone variants`() {
        val rules = mapOf("09383001576" to SmsCategory.BILLS.name)
        val senders = listOf(
            "09383001576",
            "+989383001576",
            "00989383001576",
            "989383001576",
            "9383001576",
            "۰۹۳۸۳۰۰۱۵۷۶",
            "+۹۸۹۳۸۳۰۰۱۵۷۶",
            "+98 938 300 1576",
            "+98938300157600",
            "938300157600"
        )
        for (sender in senders) {
            val res = classifyWithCloud(sender, rules)
            assertEquals("Expected BILLS for sender=$sender", SmsCategory.BILLS, res.category)
            assertEquals(false, res.isAd)
        }
    }

    @Test
    fun `explicit mobile rule entered without leading zero or with +98 also matches 09 format`() {
        val plus98Rules = mapOf("+989383001576" to SmsCategory.BILLS.name)
        val noZeroRules = mapOf("9383001576" to SmsCategory.BILLS.name)

        assertEquals(SmsCategory.BILLS, classifyWithCloud("09383001576", plus98Rules).category)
        assertEquals(SmsCategory.BILLS, classifyWithCloud("9383001576", plus98Rules).category)
        assertEquals(SmsCategory.BILLS, classifyWithCloud("09383001576", noZeroRules).category)
        assertEquals(SmsCategory.BILLS, classifyWithCloud("+989383001576", noZeroRules).category)
    }

    @Test
    fun `named brand sender ENBank forces bank category`() {
        val res = classifyWithCloud(
            sender = "ENBank",
            cloudPrefixes = mapOf("ENBank" to SmsCategory.BANK_IMPORTANT.name)
        )
        assertEquals(SmsCategory.BANK_IMPORTANT, res.category)
    }

    @Test
    fun `broad short operator prefix does not hijack personal mobile number`() {
        // پیش‌شماره‌های کوتاه و عمومی مثل 09 یا 98 نباید شماره موبایل شخصی عادی را تغییر دسته دهند
        assertNotEquals(
            SmsCategory.BANK_IMPORTANT,
            classifyWithCloud("09123456789", mapOf("09" to SmsCategory.BANK_IMPORTANT.name)).category
        )
        assertNotEquals(
            SmsCategory.BANK_IMPORTANT,
            classifyWithCloud("09123456789", mapOf("98" to SmsCategory.BANK_IMPORTANT.name)).category
        )
    }

    @Test
    fun `saved contact phone number with +98 overrides out of Contacts into target category`() {
        val res = IranianSmsClassifier.classify(
            sender = "+989383001576",
            body = "قبض دوره جدید شما صادر شد",
            isContact = true,
            cloudCategoryPrefixes = mapOf("09383001576" to SmsCategory.BILLS.name)
        )
        assertEquals(SmsCategory.BILLS, res.category)
        assertEquals(false, res.isAd)
        assertEquals(false, res.forcedIsContact)
    }

    @Test
    fun `panel supports NON_CONTACTS, CONTACTS, SUSPICIOUS, and AD_SPAM rules`() {
        val nonContactRes = IranianSmsClassifier.classify(
            sender = "+989383001576",
            body = "سلام",
            isContact = true,
            cloudCategoryPrefixes = mapOf("+989383001576" to "NON_CONTACTS")
        )
        assertEquals(SmsCategory.PERSONAL, nonContactRes.category)
        assertEquals(false, nonContactRes.forcedIsContact)
        assertEquals(false, nonContactRes.isAd)

        val contactRes = IranianSmsClassifier.classify(
            sender = "ENBank",
            body = "اطلاع رسانی",
            isContact = false,
            cloudCategoryPrefixes = mapOf("ENBank" to "CONTACTS")
        )
        assertEquals(SmsCategory.PERSONAL, contactRes.category)
        assertEquals(true, contactRes.forcedIsContact)
        assertEquals(false, contactRes.isAd)

        val suspRes = IranianSmsClassifier.classify(
            sender = "+989383001576",
            body = "سلام",
            isContact = true,
            cloudCategoryPrefixes = mapOf("09383001576" to "SUSPICIOUS")
        )
        assertEquals(true, suspRes.isSuspicious)
        assertEquals(false, suspRes.forcedIsContact)
        assertEquals(false, suspRes.isAd)

        val adRes = IranianSmsClassifier.classify(
            sender = "+989383001576",
            body = "سلام",
            isContact = true,
            cloudCategoryPrefixes = mapOf("09383001576" to "AD_SPAM")
        )
        assertEquals(SmsCategory.AD_SPAM, adRes.category)
        assertEquals(true, adRes.isAd)
        assertEquals(false, adRes.forcedIsContact)
    }

    @Test
    fun `098 mobile and gateway 98 variants match symmetrically`() {
        val mobileRule = mapOf("0989383001576" to SmsCategory.BANK_IMPORTANT.name)
        assertEquals(SmsCategory.BANK_IMPORTANT, classifyWithCloud("09383001576", mobileRule).category)
        assertEquals(SmsCategory.BANK_IMPORTANT, classifyWithCloud("+989383001576", mobileRule).category)

        val gatewayRule = mapOf("9830001234" to SmsCategory.BANK_IMPORTANT.name)
        val gatewaySenders = listOf(
            "30001234",
            "030001234",
            "9830001234",
            "09830001234",
            "+9830001234",
            "009830001234"
        )
        for (sender in gatewaySenders) {
            assertEquals(
                "Expected BANK_IMPORTANT for gateway sender=$sender",
                SmsCategory.BANK_IMPORTANT,
                classifyWithCloud(sender, gatewayRule).category
            )
        }

        val bareGatewayRule = mapOf("30001234" to SmsCategory.BANK_IMPORTANT.name)
        assertEquals(SmsCategory.BANK_IMPORTANT, classifyWithCloud("+9830001234", bareGatewayRule).category)
        assertEquals(SmsCategory.BANK_IMPORTANT, classifyWithCloud("09830001234", bareGatewayRule).category)
    }
}
