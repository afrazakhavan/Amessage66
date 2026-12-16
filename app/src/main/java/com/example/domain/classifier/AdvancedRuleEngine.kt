package com.example.domain.classifier

import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

enum class CompoundSenderMode(val titleFa: String) {
    ANY("هر فرستنده‌ای"),
    STARTS_WITH("فرستنده شروع شود با"),
    CONTAINS("فرستنده شامل باشد"),
    EQUALS("فرستنده دقیقاً برابر باشد"),
    REGEX("الگوی Regex روی فرستنده");

    companion object {
        fun fromNameOrDefault(value: String?): CompoundSenderMode {
            return entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: STARTS_WITH
        }
    }
}

data class CompoundRuleSpec(
    val senderMode: CompoundSenderMode = CompoundSenderMode.STARTS_WITH,
    val senderPattern: String = "",
    val bodyInclude: String = "",
    val bodyExclude: String = "",
    val bodyRegex: String = "",
    val actionBlock: Boolean = true
) {
    val isMeaningful: Boolean
        get() = (senderMode != CompoundSenderMode.ANY && senderPattern.isNotBlank()) ||
            bodyInclude.isNotBlank() ||
            bodyExclude.isNotBlank() ||
            bodyRegex.isNotBlank()
}

object AdvancedRuleEngine {

    private const val COMPOUND_PREFIX = "CMP1:"
    private const val MAX_REGEX_LENGTH = 160

    // Guard against catastrophic backtracking (ReDoS): reject nested quantifiers like (a+)+, (.*)*, a++
    private val nestedQuantifierRegex = Regex("""\([^)]*[+*?][^)]*\)[+*?]|\{[0-9]+,\s*\}[+*?]|[+*?]{2,}""")
    private val backreferenceRegex = Regex("""\\[1-9]""")

    private const val MAX_CACHE_ENTRIES = 256
    private val validatedRegexCache = ConcurrentHashMap<String, Regex>(64)
    private val decodedSpecCache = ConcurrentHashMap<String, CompoundRuleSpec>(64)

    fun validateRegexPattern(pattern: String): Result<Regex> {
        val trimmed = pattern.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("الگوی Regex نمی‌تواند خالی باشد."))
        }
        if (trimmed.length > MAX_REGEX_LENGTH) {
            return Result.failure(IllegalArgumentException("طول الگوی Regex نباید بیشتر از ۱۶۰ کاراکتر باشد."))
        }
        if (nestedQuantifierRegex.containsMatchIn(trimmed) || backreferenceRegex.containsMatchIn(trimmed)) {
            return Result.failure(IllegalArgumentException("الگوی Regex دارای تکرار تودرتوی ناامن است و مجاز نیست."))
        }
        validatedRegexCache[trimmed]?.let { return Result.success(it) }
        return runCatching {
            val compiled = Regex(trimmed, setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE))
            if (validatedRegexCache.size < MAX_CACHE_ENTRIES) {
                validatedRegexCache[trimmed] = compiled
            }
            compiled
        }.recoverCatching { err ->
            throw IllegalArgumentException("ساختار Regex نامعتبر است: ${err.localizedMessage ?: "خطای نگارشی"}")
        }
    }

    fun safeRegexMatches(pattern: String, input: String): Boolean {
        val regex = validateRegexPattern(pattern).getOrNull() ?: return false
        val boundedInput = if (input.length > 2_000) input.substring(0, 2_000) else input
        return runCatching { regex.containsMatchIn(boundedInput) }.getOrDefault(false)
    }

    fun encodeCompoundRule(spec: CompoundRuleSpec): String {
        val obj = JSONObject().apply {
            put("sm", spec.senderMode.name)
            put("sp", spec.senderPattern.trim().take(160))
            put("bi", spec.bodyInclude.trim().take(160))
            put("be", spec.bodyExclude.trim().take(160))
            put("br", spec.bodyRegex.trim().take(160))
            put("blk", spec.actionBlock)
        }
        return COMPOUND_PREFIX + obj.toString()
    }

    fun decodeCompoundRule(rawValue: String): CompoundRuleSpec? {
        val trimmed = rawValue.trim()
        if (trimmed.isEmpty()) return null
        decodedSpecCache[trimmed]?.let { return it }
        val decoded = if (!trimmed.startsWith(COMPOUND_PREFIX)) {
            // Support direct JSON or plain regex shorthand
            if (trimmed.startsWith("{")) {
                runCatching {
                    val obj = JSONObject(trimmed)
                    CompoundRuleSpec(
                        senderMode = CompoundSenderMode.fromNameOrDefault(obj.optString("sm")),
                        senderPattern = obj.optString("sp"),
                        bodyInclude = obj.optString("bi"),
                        bodyExclude = obj.optString("be"),
                        bodyRegex = obj.optString("br"),
                        actionBlock = obj.optBoolean("blk", true)
                    )
                }.getOrNull()
            } else {
                // Treat raw REGEX_COMPOUND string as body regex if user typed directly
                CompoundRuleSpec(
                    senderMode = CompoundSenderMode.ANY,
                    bodyRegex = trimmed,
                    actionBlock = true
                )
            }
        } else {
            val jsonPart = trimmed.removePrefix(COMPOUND_PREFIX)
            runCatching {
                val obj = JSONObject(jsonPart)
                CompoundRuleSpec(
                    senderMode = CompoundSenderMode.fromNameOrDefault(obj.optString("sm")),
                    senderPattern = obj.optString("sp"),
                    bodyInclude = obj.optString("bi"),
                    bodyExclude = obj.optString("be"),
                    bodyRegex = obj.optString("br"),
                    actionBlock = obj.optBoolean("blk", true)
                )
            }.getOrNull()
        }
        if (decoded != null && decodedSpecCache.size < MAX_CACHE_ENTRIES) {
            decodedSpecCache[trimmed] = decoded
        }
        return decoded
    }

    fun formatCompoundRuleSummaryFa(rawValue: String): String {
        val spec = decodeCompoundRule(rawValue) ?: return rawValue
        val parts = mutableListOf<String>()
        if (spec.senderMode != CompoundSenderMode.ANY && spec.senderPattern.isNotBlank()) {
            when (spec.senderMode) {
                CompoundSenderMode.STARTS_WITH -> parts += "فرستنده با «${spec.senderPattern}» شروع شود"
                CompoundSenderMode.CONTAINS -> parts += "فرستنده شامل «${spec.senderPattern}» باشد"
                CompoundSenderMode.EQUALS -> parts += "فرستنده برابر «${spec.senderPattern}» باشد"
                CompoundSenderMode.REGEX -> parts += "Regex فرستنده: /${spec.senderPattern}/"
                CompoundSenderMode.ANY -> Unit
            }
        }
        if (spec.bodyInclude.isNotBlank()) {
            parts += "متن شامل «${spec.bodyInclude}» باشد"
        }
        if (spec.bodyExclude.isNotBlank()) {
            parts += "متن شامل «${spec.bodyExclude}» نباشد"
        }
        if (spec.bodyRegex.isNotBlank()) {
            parts += "Regex متن: /${spec.bodyRegex}/"
        }
        val condText = if (parts.isEmpty()) "قانون ترکیبی" else parts.joinToString(" و ")
        val actionText = if (spec.actionBlock) "مسدود شود" else "مجاز (سفید) شود"
        return "اگر $condText ← $actionText"
    }

    fun matchesCompoundRule(
        spec: CompoundRuleSpec,
        rawSender: String,
        normalizedSender: String,
        searchCorpus: String
    ): Boolean {
        if (!spec.isMeaningful) return false

        // Check sender condition
        val sp = spec.senderPattern.trim()
        val spNorm = PersianTextNormalizer.normalizeSender(sp)
        val senderMatches = when (spec.senderMode) {
            CompoundSenderMode.ANY -> true
            CompoundSenderMode.STARTS_WITH -> {
                if (sp.isEmpty()) true else {
                    val senderDigits = normalizedSender.filter { it.isDigit() }.removePrefix("98")
                    val patDigits = spNorm.filter { it.isDigit() }.removePrefix("98")
                    rawSender.startsWith(sp, ignoreCase = true) ||
                        normalizedSender.startsWith(spNorm, ignoreCase = true) ||
                        (patDigits.isNotEmpty() && senderDigits.startsWith(patDigits))
                }
            }
            CompoundSenderMode.CONTAINS -> {
                if (sp.isEmpty()) true else {
                    rawSender.contains(sp, ignoreCase = true) ||
                        normalizedSender.contains(spNorm, ignoreCase = true)
                }
            }
            CompoundSenderMode.EQUALS -> {
                if (sp.isEmpty()) true else {
                    rawSender.equals(sp, ignoreCase = true) || normalizedSender == spNorm
                }
            }
            CompoundSenderMode.REGEX -> {
                if (sp.isEmpty()) true else (safeRegexMatches(sp, rawSender) || safeRegexMatches(sp, normalizedSender))
            }
        }
        if (!senderMatches) return false

        // Check body include
        if (spec.bodyInclude.isNotBlank()) {
            val incNorm = PersianTextNormalizer.cachedRuleTermLower(spec.bodyInclude)
            if (incNorm.isNotBlank() && !searchCorpus.contains(incNorm)) return false
        }

        // Check body exclude ("شامل کلمه X نبود")
        if (spec.bodyExclude.isNotBlank()) {
            val excNorm = PersianTextNormalizer.cachedRuleTermLower(spec.bodyExclude)
            if (excNorm.isNotBlank() && searchCorpus.contains(excNorm)) return false
        }

        // Check body regex
        if (spec.bodyRegex.isNotBlank()) {
            if (!safeRegexMatches(spec.bodyRegex, searchCorpus)) return false
        }

        return true
    }

    /**
     * Evaluates Prefix & Country / Operator blocking rules (`PREFIX_BLOCK`).
     * Supports:
     * - `INTL_UNKNOWN` or `!+98`: all international numbers outside Iran (+98)
     * - Country prefixes like `+971*`, `+44*`, `001*`
     * - Wildcard prefixes like `0912888*`, `3000*`, `983000*`, `50004*`
     */
    fun matchesPrefixRule(
        rawSender: String,
        normalizedSender: String,
        ruleValue: String
    ): Boolean {
        val clean = PersianTextNormalizer.normalizeDigits(ruleValue).trim()
        if (clean.isBlank()) return false

        if (clean.equals("INTL_UNKNOWN", ignoreCase = true) || clean == "!+98") {
            val trimmedRaw = PersianTextNormalizer.normalizeDigits(rawSender).trim()
            val isIranPrefix = trimmedRaw.startsWith("+98") ||
                trimmedRaw.startsWith("0098") ||
                trimmedRaw.startsWith("09") ||
                trimmedRaw.startsWith("98") ||
                normalizedSender.startsWith("+98") ||
                normalizedSender.startsWith("0098") ||
                (normalizedSender.startsWith("0") && !normalizedSender.startsWith("00"))
            val hasExplicitIntl = (trimmedRaw.startsWith("+") && !trimmedRaw.startsWith("+98")) ||
                (trimmedRaw.startsWith("00") && !trimmedRaw.startsWith("0098"))
            return hasExplicitIntl && !isIranPrefix
        }

        val cleanPrefix = clean.removeSuffix("*").trim()
        if (cleanPrefix.isEmpty()) return false

        val trimmedRaw = PersianTextNormalizer.normalizeDigits(rawSender).trim()
        if (trimmedRaw.startsWith(cleanPrefix, ignoreCase = true)) return true
        if (normalizedSender.startsWith(cleanPrefix, ignoreCase = true)) return true

        val normPrefix = PersianTextNormalizer.normalizeSender(cleanPrefix)
        if (normPrefix.isNotEmpty() && normalizedSender.startsWith(normPrefix, ignoreCase = true)) {
            return true
        }

        // Handle shortcodes like 3000* matching +983000... / 983000...
        val prefixDigits = cleanPrefix.filter { it.isDigit() }
        if (prefixDigits.length >= 3) {
            val senderDigits = trimmedRaw.filter { it.isDigit() }
            val senderNo98 = if (senderDigits.startsWith("98") && senderDigits.length > 4) {
                senderDigits.removePrefix("98")
            } else if (senderDigits.startsWith("0098") && senderDigits.length > 6) {
                senderDigits.removePrefix("0098")
            } else {
                senderDigits
            }
            val prefixNo98 = prefixDigits.removePrefix("0098").removePrefix("98")
            if (senderDigits.startsWith(prefixDigits) ||
                (prefixNo98.length >= 3 && senderNo98.startsWith(prefixNo98))
            ) {
                return true
            }
        }
        return false
    }

    fun formatPrefixRuleLabelFa(value: String): String {
        val clean = value.trim()
        return when {
            clean.equals("INTL_UNKNOWN", ignoreCase = true) || clean == "!+98" ->
                "مسدودسازی همه شماره‌های بین‌المللی (غیر +98)"
            clean.startsWith("+") || clean.startsWith("00") ->
                "مسدودسازی پیش‌شماره کشور/خط: \u2066$clean\u2069"
            else ->
                "مسدودسازی سرشماره با شروع: \u2066${if (clean.endsWith("*")) clean else "$clean*"}\u2069"
        }
    }
}
