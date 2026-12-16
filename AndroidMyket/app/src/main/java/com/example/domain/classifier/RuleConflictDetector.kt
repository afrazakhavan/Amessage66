package com.example.domain.classifier

import com.example.data.local.SenderRuleEntity
import com.example.data.model.RuleConflictItem
import com.example.data.model.RuleConflictSeverity
import com.example.data.model.SenderRuleType

/**
 * #49 Rule Conflict Detector:
 * Finds contradictions, redundant/shadowed rules, and dangerous keyword blocks
 * that could accidentally silence critical Bank/OTP/Bill messages.
 */
object RuleConflictDetector {

    private val protectedCriticalTerms = setOf(
        "کد تایید", "کد ورود", "رمز پویا", "رمز دوم", "بانک",
        "واریز", "برداشت", "مانده", "موجودی", "شاپرک",
        "شناسه قبض", "شناسه پرداخت", "قبض برق", "قبض آب", "قبض گاز",
        "ابلاغیه", "سامانه ثنا", "otp"
    )

    fun detectConflicts(rules: List<SenderRuleEntity>): List<RuleConflictItem> {
        val activeRules = rules.filter { it.isEnabled }
        if (activeRules.isEmpty()) return emptyList()
        val conflicts = mutableListOf<RuleConflictItem>()
        val seenIds = HashSet<String>()

        val whitelists = activeRules.filter { it.ruleType == SenderRuleType.WHITELIST }
        val blacklists = activeRules.filter { it.ruleType == SenderRuleType.BLACKLIST }
        val prefixes = activeRules.filter { it.ruleType == SenderRuleType.PREFIX_BLOCK }
        val keywords = activeRules.filter { it.ruleType == SenderRuleType.KEYWORD_BLOCK }

        // 1. Whitelist vs Blacklist exact/normalized contradiction
        for (w in whitelists) {
            val wNorm = canonicalSenderKey(w.value, w.normalizedValue)
            for (b in blacklists) {
                val bNorm = canonicalSenderKey(b.value, b.normalizedValue)
                val sameStoredNorm = w.normalizedValue.isNotBlank() &&
                    w.normalizedValue.equals(b.normalizedValue, ignoreCase = true)
                if (sameStoredNorm || (wNorm.isNotEmpty() && (wNorm == bNorm || w.value.equals(b.value, ignoreCase = true)))) {
                    val key = "wl_bl_${w.id}_${b.id}"
                    if (seenIds.add(key)) {
                        conflicts += RuleConflictItem(
                            id = key,
                            titleFa = "تضاد لیست سفید و لیست سیاه برای «${w.value}»",
                            descriptionFa = "این فرستنده همزمان در لیست سفید و لیست سیاه قرار دارد. در موتور سپر پیامک لیست سفید اولویت دارد، بنابراین قانون لیست سیاه بلااستفاده مانده است.",
                            severity = RuleConflictSeverity.HIGH,
                            primaryRuleId = b.id,
                            secondaryRuleId = w.id,
                            suggestedActionLabelFa = "حذف از لیست سیاه",
                            disableOrDeleteRuleId = b.id
                        )
                    }
                }
            }
        }

        // 2. Whitelist overlapping with Prefix Block
        for (w in whitelists) {
            val wNorm = PersianTextNormalizer.normalizeSender(w.value)
            for (p in prefixes) {
                if (AdvancedRuleEngine.matchesPrefixRule(w.value, wNorm, p.value)) {
                    val key = "wl_px_${w.id}_${p.id}"
                    if (seenIds.add(key)) {
                        conflicts += RuleConflictItem(
                            id = key,
                            titleFa = "همپوشانی لیست سفید با پیش‌شماره مسدود",
                            descriptionFa = "فرستنده مجاز «${w.value}» زیرمجموعه پیش‌شماره مسدود «${p.value}» است (لیست سفید استثنا باقی می‌ماند).",
                            severity = RuleConflictSeverity.MEDIUM,
                            primaryRuleId = w.id,
                            secondaryRuleId = p.id,
                            suggestedActionLabelFa = "حذف قانون پیش‌شماره",
                            disableOrDeleteRuleId = p.id
                        )
                    }
                }
            }
        }

        // 3. Dangerous Keyword Blocks colliding with Bank / OTP / Bill vocabulary
        for (kw in keywords) {
            val normKw = PersianTextNormalizer.normalize(kw.value).lowercase().trim()
            val hitsProtected = protectedCriticalTerms.any { critical ->
                val critNorm = PersianTextNormalizer.normalize(critical).lowercase()
                normKw == critNorm || (normKw.length >= 3 && critNorm.contains(normKw))
            }
            if (hitsProtected) {
                val key = "kw_crit_${kw.id}"
                if (seenIds.add(key)) {
                    conflicts += RuleConflictItem(
                        id = key,
                        titleFa = "کلمه کلیدی پرخطر: «${kw.value}»",
                        descriptionFa = "مسدودسازی کلمه «${kw.value}» می‌تواند پیامک‌های مهم بانکی، رمز پویا (OTP) یا قبوض حیاتی را اشتباهاً مسدود کند.",
                        severity = RuleConflictSeverity.HIGH,
                        primaryRuleId = kw.id,
                        suggestedActionLabelFa = "حذف کلمه پرخطر",
                        disableOrDeleteRuleId = kw.id
                    )
                }
            }
        }

        // 4. Blacklist sender already shadowed by a Prefix Block
        for (b in blacklists) {
            val bNorm = PersianTextNormalizer.normalizeSender(b.value)
            for (p in prefixes) {
                if (AdvancedRuleEngine.matchesPrefixRule(b.value, bNorm, p.value)) {
                    val key = "bl_px_${b.id}_${p.id}"
                    if (seenIds.add(key)) {
                        conflicts += RuleConflictItem(
                            id = key,
                            titleFa = "قانون تکراری / تحت پوشش پیش‌شماره",
                            descriptionFa = "شماره «${b.value}» از قبل توسط قانون پیش‌شماره «${p.value}» مسدود می‌شود.",
                            severity = RuleConflictSeverity.MEDIUM,
                            primaryRuleId = b.id,
                            secondaryRuleId = p.id,
                            suggestedActionLabelFa = "حذف مورد تکراری",
                            disableOrDeleteRuleId = b.id
                        )
                    }
                }
            }
        }

        // 5. Exact duplicate rules
        val seenKeys = HashMap<String, SenderRuleEntity>()
        for (rule in activeRules) {
            val dupKey = "${rule.ruleTypeName}:${rule.normalizedValue.lowercase()}"
            val first = seenKeys[dupKey]
            if (first == null) {
                seenKeys[dupKey] = rule
            } else {
                val key = "dup_${first.id}_${rule.id}"
                if (seenIds.add(key)) {
                    conflicts += RuleConflictItem(
                        id = key,
                        titleFa = "قانون تکراری (${rule.ruleType.titleFa})",
                        descriptionFa = "قانون «${rule.value}» بیش از یک‌بار ثبت شده است و قابل ادغام است.",
                        severity = RuleConflictSeverity.MEDIUM,
                        primaryRuleId = rule.id,
                        secondaryRuleId = first.id,
                        suggestedActionLabelFa = "حذف نسخه تکراری",
                        disableOrDeleteRuleId = rule.id
                    )
                }
            }
        }

        return conflicts.sortedBy { it.severity.ordinal }
    }

    private fun canonicalSenderKey(value: String, storedNormalized: String): String {
        val norm = PersianTextNormalizer.normalizeSender(value).ifBlank { storedNormalized.trim() }
        val digitsOnly = norm.filter { it.isDigit() }
        return if (digitsOnly.length >= 4 && digitsOnly.startsWith("0") && !digitsOnly.startsWith("09")) {
            digitsOnly.removePrefix("0")
        } else {
            norm
        }
    }
}
