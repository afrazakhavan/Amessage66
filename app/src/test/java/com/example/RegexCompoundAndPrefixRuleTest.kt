package com.example

import com.example.data.model.FilterStrictness
import com.example.data.model.SenderRuleType
import com.example.data.model.SmsCategory
import com.example.domain.classifier.AdvancedRuleEngine
import com.example.domain.classifier.CompoundRuleSpec
import com.example.domain.classifier.CompoundSenderMode
import com.example.domain.classifier.IranianSmsClassifier
import com.example.domain.classifier.PersianTextNormalizer
import com.example.domain.classifier.UrgencyAnalyzer
import com.example.domain.classifier.UserRuleInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RegexCompoundAndPrefixRuleTest {

    @Test
    fun `validateRegexPattern rejects ReDoS nested quantifiers backreferences and oversized patterns`() {
        assertTrue(AdvancedRuleEngine.validateRegexPattern("کد\\s*تخفیف").isSuccess)
        assertTrue(AdvancedRuleEngine.validateRegexPattern("(a+)+").isFailure)
        assertTrue(AdvancedRuleEngine.validateRegexPattern("(.*)*").isFailure)
        assertTrue(AdvancedRuleEngine.validateRegexPattern("(\\w+)\\1").isFailure)
        assertTrue(AdvancedRuleEngine.validateRegexPattern("a".repeat(161)).isFailure)
        assertTrue(AdvancedRuleEngine.validateRegexPattern("   ").isFailure)
    }

    @Test
    fun `matchesCompoundRule evaluates sender prefix with body include and exclude conditions`() {
        val spec = CompoundRuleSpec(
            senderMode = CompoundSenderMode.STARTS_WITH,
            senderPattern = "3000",
            bodyInclude = "",
            bodyExclude = "وام",
            actionBlock = true
        )

        val promoBody = PersianTextNormalizer.deobfuscate("فروش ویژه مبل با تخفیف استثنایی").lowercase()
        assertTrue(
            AdvancedRuleEngine.matchesCompoundRule(
                spec = spec,
                rawSender = "+9830004455",
                normalizedSender = "+9830004455",
                searchCorpus = promoBody
            )
        )

        val loanBody = PersianTextNormalizer.deobfuscate("اطلاعیه قسط وام بانکی شما").lowercase()
        assertFalse(
            AdvancedRuleEngine.matchesCompoundRule(
                spec = spec,
                rawSender = "+9830004455",
                normalizedSender = "+9830004455",
                searchCorpus = loanBody
            )
        )

        assertFalse(
            AdvancedRuleEngine.matchesCompoundRule(
                spec = spec,
                rawSender = "+9850004455",
                normalizedSender = "+9850004455",
                searchCorpus = promoBody
            )
        )
    }

    @Test
    fun `matchesPrefixRule handles international unknown country prefixes and shortcode wildcards`() {
        assertTrue(AdvancedRuleEngine.matchesPrefixRule("+971501234567", "+971501234567", "INTL_UNKNOWN"))
        assertTrue(AdvancedRuleEngine.matchesPrefixRule("00447911123456", "00447911123456", "!+98"))
        assertFalse(AdvancedRuleEngine.matchesPrefixRule("+989121234567", "09121234567", "INTL_UNKNOWN"))
        assertFalse(AdvancedRuleEngine.matchesPrefixRule("09121234567", "09121234567", "!+98"))

        assertTrue(AdvancedRuleEngine.matchesPrefixRule("+9830007788", "+9830007788", "3000*"))
        assertTrue(AdvancedRuleEngine.matchesPrefixRule("09128881234", "09128881234", "0912888*"))
        assertFalse(AdvancedRuleEngine.matchesPrefixRule("09127771234", "09127771234", "0912888*"))
    }

    @Test
    fun `classifier applies PREFIX_BLOCK rules accurately`() {
        val rules = listOf(UserRuleInput("+971*", SenderRuleType.PREFIX_BLOCK))
        val blocked = IranianSmsClassifier.classify(
            sender = "+971551234567",
            body = "سلام لطفا پیام را بررسی کنید",
            userRules = rules
        )
        assertTrue(blocked.isAd)
        assertEquals(SmsCategory.AD_SPAM, blocked.category)

        val safeIranian = IranianSmsClassifier.classify(
            sender = "09121234567",
            body = "سلام خوبی؟ فردا ساعت ۱۰ جلسه داریم",
            userRules = rules,
            isContact = true
        )
        assertFalse(safeIranian.isAd)
    }

    @Test
    fun `white quarantine blocks bulk shortcodes while protecting OTP bank and whitelist`() {
        val genericBulk = IranianSmsClassifier.classify(
            sender = "+983000778899",
            body = "اطلاعیه تغییر ساعت کاری شعبه مرکزی",
            strictness = FilterStrictness.BALANCED,
            whiteQuarantineBulkEnabled = true
        )
        assertTrue(genericBulk.isAd)
        assertEquals(SmsCategory.AD_SPAM, genericBulk.category)

        val genuineOtp = IranianSmsClassifier.classify(
            sender = "9830005006",
            body = "کد تایید ورود شما: 482910 محرمانه",
            strictness = FilterStrictness.BALANCED,
            whiteQuarantineBulkEnabled = true
        )
        assertFalse(genuineOtp.isAd)
        assertEquals(SmsCategory.OTP_SECURITY, genuineOtp.category)
        assertEquals("482910", genuineOtp.extractedOtp)

        val whitelisted = IranianSmsClassifier.classify(
            sender = "3000778899",
            body = "اطلاعیه تغییر ساعت کاری شعبه مرکزی",
            userRules = listOf(UserRuleInput("3000778899", SenderRuleType.WHITELIST)),
            whiteQuarantineBulkEnabled = true
        )
        assertFalse(whitelisted.isAd)
    }

    @Test
    fun `urgency analyzer detects medical judiciary deadline delivery and urgent contact messages`() {
        val med = UrgencyAnalyzer.detectUrgency(
            searchCorpus = "نوبت پزشک شما ساعت ۱۷ امروز ثبت شد",
            isAd = false,
            isContact = false,
            category = SmsCategory.SERVICE_BILL
        )
        assertTrue(med.isUrgent)

        val deadline = UrgencyAnalyzer.detectUrgency(
            searchCorpus = "اخطار قطع برق به دلیل عدم پرداخت قبض",
            isAd = false,
            isContact = false,
            category = SmsCategory.BILLS
        )
        assertTrue(deadline.isUrgent)

        val adIgnored = UrgencyAnalyzer.detectUrgency(
            searchCorpus = "تخفیف فوری و مهلت پرداخت تا امشب",
            isAd = true,
            isContact = false,
            category = SmsCategory.AD_SPAM
        )
        assertFalse(adIgnored.isUrgent)
    }
}
