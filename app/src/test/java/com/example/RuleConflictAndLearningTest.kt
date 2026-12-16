package com.example

import com.example.data.local.SenderRuleEntity
import com.example.data.model.RuleConflictSeverity
import com.example.data.model.SenderRuleType
import com.example.data.model.SmsCategory
import com.example.domain.classifier.IranianSmsClassifier
import com.example.domain.classifier.OnDeviceLearningEngine
import com.example.domain.classifier.RuleConflictDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleConflictAndLearningTest {

    @Test
    fun `rule conflict detector flags whitelist blacklist contradiction dangerous keyword and duplicates`() {
        val rules = listOf(
            SenderRuleEntity(id = 1L, value = "+9830001234", normalizedValue = "+9830001234", ruleTypeName = SenderRuleType.WHITELIST.name),
            SenderRuleEntity(id = 2L, value = "30001234", normalizedValue = "+9830001234", ruleTypeName = SenderRuleType.BLACKLIST.name),
            SenderRuleEntity(id = 3L, value = "رمز پویا", normalizedValue = "رمز پویا", ruleTypeName = SenderRuleType.KEYWORD_BLOCK.name),
            SenderRuleEntity(id = 4L, value = "3000*", normalizedValue = "3000*", ruleTypeName = SenderRuleType.PREFIX_BLOCK.name),
            SenderRuleEntity(id = 5L, value = "3000*", normalizedValue = "3000*", ruleTypeName = SenderRuleType.PREFIX_BLOCK.name)
        )

        val conflicts = RuleConflictDetector.detectConflicts(rules)
        assertTrue(conflicts.any { it.severity == RuleConflictSeverity.HIGH && it.disableOrDeleteRuleId == 2L })
        assertTrue(conflicts.any { it.severity == RuleConflictSeverity.HIGH && it.disableOrDeleteRuleId == 3L })
        assertTrue(conflicts.any { it.disableOrDeleteRuleId == 5L })
    }

    @Test
    fun `disabled rules are excluded from conflict detection`() {
        val rules = listOf(
            SenderRuleEntity(
                id = 1L,
                value = "+9830001234",
                normalizedValue = "+9830001234",
                ruleTypeName = SenderRuleType.WHITELIST.name,
                isEnabled = true
            ),
            SenderRuleEntity(
                id = 2L,
                value = "30001234",
                normalizedValue = "+9830001234",
                ruleTypeName = SenderRuleType.BLACKLIST.name,
                isEnabled = false
            ),
            SenderRuleEntity(
                id = 3L,
                value = "رمز پویا",
                normalizedValue = "رمز پویا",
                ruleTypeName = SenderRuleType.KEYWORD_BLOCK.name,
                isEnabled = false
            ),
            SenderRuleEntity(
                id = 4L,
                value = "3000*",
                normalizedValue = "3000*",
                ruleTypeName = SenderRuleType.PREFIX_BLOCK.name,
                isEnabled = false,
                serverRuleId = 99L,
                origin = "SERVER"
            )
        )

        val conflicts = RuleConflictDetector.detectConflicts(rules)
        assertTrue(conflicts.isEmpty())
        assertEquals(99L, rules[3].serverRuleId)
        assertEquals("SERVER", rules[3].origin)
        assertFalse(rules[1].isEnabled)
    }

    @Test
    fun `on device learning adjusts sender and token weights within safe bounds and affects classifier`() {
        var senderWeights = emptyMap<String, Int>()
        var tokenWeights = emptyMap<String, Int>()

        repeat(4) {
            val next = OnDeviceLearningEngine.applyUserCorrection(
                currentSenderWeights = senderWeights,
                currentTokenWeights = tokenWeights,
                normalizedSender = "09129998877",
                body = "پیشنهاد خرید مبلمان استیل و سرویس خواب",
                markedAsAd = true
            )
            senderWeights = next.first
            tokenWeights = next.second
        }

        assertEquals(40, senderWeights["09129998877"])
        assertTrue((tokenWeights["مبلمان"] ?: 0) > 0)

        val (delta, trigger) = OnDeviceLearningEngine.scoreFromLearnedModel(
            normalizedSender = "09129998877",
            searchCorpus = "پیشنهاد خرید مبلمان جدید",
            senderWeights = senderWeights,
            tokenWeights = tokenWeights
        )
        assertTrue(delta >= 40)
        assertFalse(trigger.isNullOrBlank())

        val classifiedAsAd = IranianSmsClassifier.classify(
            sender = "09129998877",
            body = "سلام، مبلمان جدید رسید",
            learnedSenderScores = senderWeights,
            learnedTokenScores = tokenWeights
        )
        assertTrue(classifiedAsAd.isAd)
        assertEquals(SmsCategory.AD_SPAM, classifiedAsAd.category)
    }
}
