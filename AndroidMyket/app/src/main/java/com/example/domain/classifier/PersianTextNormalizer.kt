package com.example.domain.classifier

import java.util.concurrent.ConcurrentHashMap

data class PrecomputedSmsText(
    val normalizedSender: String,
    val normalized: String,
    val zwnjCollapsed: String,
    val deobfuscated: String,
    val searchCorpus: String,
    val tokenSet: Set<String>,
    val hasElongationObfuscation: Boolean = false
)

/**
 * High-speed single-pass normalizer for Persian/Arabic text, digits, whole-word matching,
 * anti-obfuscation ("ت.خ.ف.ی.ف", "ل غ و ۱۱", "ت🔥خ🔥ف🔥ی🔥ف", "تخفیففف"), homoglyphs, and OTP extraction.
 */
object PersianTextNormalizer {

    // Matches obfuscated dots/stars/underscores/dashes sandwiched between Persian/Arabic/Latin letters
    private val obfuscatedSeparatorRegex = Regex("(?<=[\\u0600-\\u06FFa-zA-Z0-9])[.*_\\-/\\\\•·~|،]+(?=[\\u0600-\\u06FF])")
    // Matches emojis/pictographs/dingbats sandwiched directly inside Persian words (e.g. "ت🔥خ🔥ف🔥ی🔥ف")
    private val interleavedEmojiRegex = Regex(
        "(?<=[\\u0600-\\u06FF])(?:[\\uFE0E\\uFE0F\\u200D\\u2600-\\u27BF]|\\p{So})+(?=[\\u0600-\\u06FF])"
    )
    // Matches single-letter spacing like "ت خ ف ی ف" or "ل غ و 11"
    private val spacedLettersRegex = Regex("(?:(?<=^)|(?<=\\s))([\\u0600-\\u06FF])\\s+(?=[\\u0600-\\u06FF](?:\\s|\$|\\d))")
    private val multiSpaceRegex = Regex("\\s+")
    private val digitCandidateRegex = Regex("\\b(\\d{4,8})\\b")
    private val webOtpTagRegex = Regex("""@[a-z0-9.-]+\.[a-z]{2,}\s+#(\d{4,8})\b""", RegexOption.IGNORE_CASE)
    private val otpExplicitLabeledRegex = Regex("(?:کد\\s*(?:تایید(?:یه)?(?:\\s*هویت)?|ورود|ثبت\\s*نام|عضویت|اعتبار\\s*سنجی|فعال\\s*سازی|فعالسازی|احراز(?:\\s*هویت)?|امنیتی|یکبار\\s*مصرف|دوعاملی|دو\\s*مرحله|بازیابی|تغییر\\s*رمز|موقت)|رمز\\s*(?:پویا|دوم|ورود|موقت|حساب|یکبار\\s*مصرف|عبور\\s*موقت)|verification\\s*code|confirmation\\s*code|security\\s*code|login\\s*code|auth\\s*code|verify\\s*code|passcode|otp|code|pin)\\s*(?:شما|موقت)?\\s*[:\\-\\n\\r]*\\s*(\\d{4,8})\\b", RegexOption.IGNORE_CASE)
    private val yearExclusionSet = setOf("1402", "1403", "1404", "1405", "1406", "1407", "2024", "2025", "2026", "2027")
    private val otpContextKeywords = listOf(
        "کد تایید", "کد تاییدیه", "کد تایید هویت",
        "کد ورود", "کد ثبت نام", "کد عضویت", "کد اعتبارسنجی", "کد اعتبار سنجی",
        "کد فعالسازی", "کد فعال سازی",
        "کد احراز", "کد امنیتی", "کد دو مرحله", "کد دوعاملی",
        "کد بازیابی", "کد تغییر رمز", "کد موقت",
        "رمز یکبار", "رمز پویا", "رمز دوم", "رمز ورود", "رمز موقت",
        "کد یکبار", "رمز عبور موقت",
        "verification", "confirmation code", "login code", "auth code", "verify code", "security code", "otp", "passcode"
    )

    private const val MAX_CACHE_ENTRIES = 512
    private val cachedNormalizedKeywords = ConcurrentHashMap<String, String>(128)

    private fun isInvisibleFormatChar(ch: Char): Boolean {
        return ch in '\u200B'..'\u200F' ||
            ch in '\u202A'..'\u202E' ||
            ch in '\u2066'..'\u2069' ||
            ch == '\u00AD' ||
            ch == '\uFEFF' ||
            ch == '\uFE0E' ||
            ch == '\uFE0F'
    }

    private fun isDiacriticOrTatweel(ch: Char): Boolean {
        return ch == '\u0640' || ch in '\u064B'..'\u065F' || ch == '\u0670' || ch in '\u06D6'..'\u06ED'
    }

    private fun mapNormalizedChar(ch: Char): Char = when (ch) {
        in '۰'..'۹' -> ('0'.code + (ch.code - '۰'.code)).toChar()
        in '٠'..'٩' -> ('0'.code + (ch.code - '٠'.code)).toChar()
        'ي', 'ى', 'ئ', 'ی', 'ێ', 'ې', 'ے' -> 'ی'
        'ك', 'ک', 'ڪ' -> 'ک'
        'ة', 'ۀ', 'ە', 'ھ' -> 'ه'
        'أ', 'إ', 'آ' -> 'ا'
        'ؤ', 'ۆ', 'ۇ' -> 'و'
        '٪' -> '%'
        else -> ch
    }

    private fun mapMixedScriptHomoglyph(ch: Char): Char = when (ch) {
        '\u0430' -> 'a' // Cyrillic а
        '\u0435' -> 'e' // Cyrillic е
        '\u043E' -> 'o' // Cyrillic о
        '\u0440' -> 'p' // Cyrillic р
        '\u0441' -> 'c' // Cyrillic с
        '\u0445' -> 'x' // Cyrillic х
        '\u0456' -> 'i' // Cyrillic і
        '\u0443' -> 'y' // Cyrillic у
        '\u043A' -> 'k' // Cyrillic к
        '\u043C' -> 'm' // Cyrillic м
        '\u0442' -> 't' // Cyrillic т
        '\u0410' -> 'A'
        '\u0415' -> 'E'
        '\u041E' -> 'O'
        '\u0420' -> 'P'
        '\u0421' -> 'C'
        '\u0425' -> 'X'
        '\u0406' -> 'I'
        '\u041A' -> 'K'
        '\u041C' -> 'M'
        '\u0422' -> 'T'
        else -> ch
    }

    fun normalizeDigits(input: String): String {
        if (input.isEmpty()) return input
        var needsChange = false
        for (i in 0 until input.length) {
            val ch = input[i]
            when (ch) {
                in '۰'..'۹', in '٠'..'٩',
                'ي', 'ى', 'ئ', 'ێ', 'ې', 'ے',
                'ك', 'ڪ',
                'ة', 'ۀ', 'ە', 'ھ',
                'أ', 'إ', 'آ',
                'ؤ', 'ۆ', 'ۇ',
                '٪' -> {
                    needsChange = true
                    break
                }
            }
        }
        if (!needsChange) return input
        val sb = StringBuilder(input.length)
        for (i in 0 until input.length) {
            sb.append(mapNormalizedChar(input[i]))
        }
        return sb.toString()
    }

    /**
     * Single-pass normalization: maps digits/Arabic chars, strips diacritics/tatweel,
     * either collapses ZWNJ or converts invisible chars to space, and collapses whitespace.
     */
    private fun singlePassNormalize(input: String, zwnjAsSpace: Boolean, normalizeHomoglyphs: Boolean = false): String {
        if (input.isEmpty()) return ""
        val sb = StringBuilder(input.length)
        var pendingSpace = false
        var hasContent = false
        for (i in 0 until input.length) {
            val raw = input[i]
            if (isDiacriticOrTatweel(raw)) continue
            if (isInvisibleFormatChar(raw)) {
                if (zwnjAsSpace && hasContent) {
                    pendingSpace = true
                }
                continue
            }
            if (raw.isWhitespace()) {
                if (hasContent) pendingSpace = true
                continue
            }
            if (pendingSpace) {
                sb.append(' ')
                pendingSpace = false
            }
            val mapped = mapNormalizedChar(raw)
            sb.append(if (normalizeHomoglyphs) mapMixedScriptHomoglyph(mapped) else mapped)
            hasContent = true
        }
        return sb.toString()
    }

    fun normalize(input: String): String = singlePassNormalize(input, zwnjAsSpace = true)

    /**
     * Strips ZWNJ without inserting a space so compound forms like "تخفیف‌های" -> "تخفیفهای"
     * and "می‌شود" -> "میشود" are matched alongside space-split forms.
     */
    fun normalizeZwnjCollapsed(input: String): String = singlePassNormalize(input, zwnjAsSpace = false)

    fun deobfuscate(input: String): String {
        if (input.isEmpty()) return ""
        val base = singlePassNormalize(input, zwnjAsSpace = false, normalizeHomoglyphs = true)
        val noEmoji = if (base.any { it in '\u2600'..'\u27BF' || Character.isHighSurrogate(it) }) {
            base.replace(interleavedEmojiRegex, "")
        } else {
            base
        }
        val noSep = noEmoji.replace(obfuscatedSeparatorRegex, "")
        val collapsed = noSep.replace(spacedLettersRegex, "$1")
        return if (collapsed.contains("  ")) {
            collapsed.replace(multiSpaceRegex, " ").trim()
        } else {
            collapsed.trim()
        }
    }

    /**
     * Collapses 3+ consecutive identical letters (e.g. "تخفیففف" -> "تخفیف", "رایگاااان" -> "رایگان",
     * "فوووری" -> "فوری") while keeping legitimate 2-letter words like "تایید" and "ممنون" untouched.
     * Returns null when no 3+ letter repetition exists to avoid unnecessary allocations.
     */
    fun collapseElongations(input: String): String? {
        if (input.length < 3) return null
        var hasElongation = false
        var runCount = 1
        for (i in 1 until input.length) {
            val ch = input[i]
            if (ch == input[i - 1] && ch.isLetter()) {
                runCount++
                if (runCount >= 3) {
                    hasElongation = true
                    break
                }
            } else {
                runCount = 1
            }
        }
        if (!hasElongation) return null

        val sb = StringBuilder(input.length)
        var i = 0
        while (i < input.length) {
            val ch = input[i]
            var j = i + 1
            if (ch.isLetter()) {
                while (j < input.length && input[j] == ch) {
                    j++
                }
            }
            val run = j - i
            if (run >= 3) {
                sb.append(ch)
            } else {
                for (k in 0 until run) {
                    sb.append(ch)
                }
            }
            i = j
        }
        return sb.toString()
    }

    /**
     * Memoized de-obfuscated lowercase key lookup for user rules to avoid repeated regex allocation
     * across thousands of messages during bulk classification/sync.
     */
    fun cachedRuleTermLower(rawTerm: String): String {
        if (rawTerm.isBlank()) return ""
        cachedNormalizedKeywords[rawTerm]?.let { return it }
        val computed = deobfuscate(rawTerm).lowercase()
        if (cachedNormalizedKeywords.size < MAX_CACHE_ENTRIES) {
            cachedNormalizedKeywords[rawTerm] = computed
        }
        return computed
    }

    fun buildPrecomputedText(sender: String, body: String): PrecomputedSmsText {
        val normalizedSender = normalizeSender(sender)
        val normalized = normalize(body)
        val zwnjCollapsed = normalizeZwnjCollapsed(body)
        val deobfuscated = deobfuscate(body)

        val normLower = normalized.lowercase()
        val zwnjLower = zwnjCollapsed.lowercase()
        val deobfLower = deobfuscated.lowercase()
        val elongLower = collapseElongations(deobfLower)

        // Only append distinct variants to keep searchCorpus compact and fast
        val searchCorpus = buildString(
            normLower.length + zwnjLower.length + deobfLower.length + (elongLower?.length ?: 0) + 6
        ) {
            append(normLower)
            if (zwnjLower != normLower) {
                append('\n').append(zwnjLower)
            }
            if (deobfLower != normLower && deobfLower != zwnjLower) {
                append('\n').append(deobfLower)
            }
            if (elongLower != null && elongLower != deobfLower && elongLower != normLower) {
                append('\n').append(elongLower)
            }
        }
        val tokenSet = tokenizeWords(searchCorpus)
        return PrecomputedSmsText(
            normalizedSender = normalizedSender,
            normalized = normalized,
            zwnjCollapsed = zwnjCollapsed,
            deobfuscated = deobfuscated,
            searchCorpus = searchCorpus,
            tokenSet = tokenSet,
            hasElongationObfuscation = elongLower != null
        )
    }

    fun tokenizeWords(corpus: String): Set<String> {
        if (corpus.isEmpty()) return emptySet()
        val set = HashSet<String>(32)
        var start = -1
        for (i in 0 until corpus.length) {
            val ch = corpus[i]
            if (isWordChar(ch)) {
                if (start < 0) start = i
            } else if (start >= 0) {
                set.add(corpus.substring(start, i))
                start = -1
            }
        }
        if (start >= 0) {
            set.add(corpus.substring(start))
        }
        return set
    }

    internal fun isWordChar(ch: Char): Boolean {
        return ch.isLetterOrDigit() || ch == '\u200C'
    }

    /**
     * Exact whole-token search across any line/word boundaries.
     * Prevents false positives like "مبل" matching "مبلغ", "طلا" matching "اطلاع", "وام" matching "دوام".
     */
    fun containsWholeWord(corpus: String, term: String): Boolean {
        if (term.isEmpty() || corpus.length < term.length) return false
        var startIdx = 0
        while (true) {
            val found = corpus.indexOf(term, startIdx)
            if (found < 0) return false
            val end = found + term.length
            val leftOk = found == 0 || !isWordChar(corpus[found - 1])
            val rightOk = end == corpus.length || !isWordChar(corpus[end])
            if (leftOk && rightOk) return true
            startIdx = found + 1
        }
    }

    fun containsWholeTermFast(corpus: String, tokenSet: Set<String>, term: String): Boolean {
        if (term.isEmpty()) return false
        if (tokenSet.isNotEmpty() && !term.contains(' ') && !term.contains('\u200C')) {
            return term in tokenSet
        }
        return containsWholeWord(corpus, term)
    }

    fun normalizeSender(sender: String): String {
        val normDigits = normalizeDigits(sender)
        val trimmed = buildString(normDigits.length) {
            for (ch in normDigits) {
                if (!isInvisibleFormatChar(ch) && ch != ' ' && ch != '-') append(ch)
            }
        }
        return when {
            trimmed.startsWith("+98") -> "0" + trimmed.removePrefix("+98")
            trimmed.startsWith("0098") -> "0" + trimmed.removePrefix("0098")
            trimmed.startsWith("98") && trimmed.length >= 10 -> "0" + trimmed.removePrefix("98")
            trimmed.length == 10 && trimmed.startsWith("9") && !trimmed.startsWith("98") && trimmed.all { it.isDigit() } ->
                "0$trimmed"
            else -> trimmed
        }
    }

    /**
     * Extracts 4 to 8 digit OTP/verification codes only if verification context exists
     * and it is not a discount, postal code, parcel tracking code, date segment, or currency amount.
     */
    fun extractOtpCode(normalizedBody: String): String? {
        val lower = normalizedBody.lowercase()
        val webOtpMatch = webOtpTagRegex.find(normalizedBody)?.groupValues?.getOrNull(1)
        val hasOtpContext = otpContextKeywords.any { lower.contains(it) } ||
            containsWholeWord(lower, "otp") ||
            webOtpMatch != null

        val isPromoOrDiscount = lower.contains("کد تخفیف") ||
            lower.contains("بن تخفیف") ||
            lower.contains("کد هدیه") ||
            lower.contains("کد معرف") ||
            lower.contains("کد قرعه کشی")

        val hasHardBankingOtp = lower.contains("رمز پویا") ||
            lower.contains("محرمانه") ||
            lower.contains("در اختیار دیگران قرار ندهید") ||
            lower.contains("رمز یکبار مصرف")

        val hasPromoBait = containsWholeWord(lower, "تخفیف") ||
            lower.contains("جشنواره") ||
            lower.contains("قرعه کشی") ||
            lower.contains("فروش ویژه")

        val isPostalOrTrackingOnly = (lower.contains("کد پستی") ||
            lower.contains("کد رهگیری") ||
            lower.contains("کد پیگیری") ||
            lower.contains("کد تحویل") ||
            lower.contains("شناسه قبض")) &&
            !hasHardBankingOtp &&
            !lower.contains("کد تایید") &&
            !lower.contains("کد ورود")

        if (!hasOtpContext || isPromoOrDiscount || isPostalOrTrackingOnly || (hasPromoBait && !hasHardBankingOtp)) {
            return null
        }

        // First try an explicit "label: 123456" match
        val explicitMatch = otpExplicitLabeledRegex.find(normalizedBody)?.groupValues?.getOrNull(1)
        if (explicitMatch != null && explicitMatch !in yearExclusionSet) {
            return explicitMatch
        }

        if (webOtpMatch != null && webOtpMatch !in yearExclusionSet) {
            return webOtpMatch
        }

        // Fallback: evaluate digit candidates, skipping date parts, currency amounts, and masked card/year values
        val candidates = digitCandidateRegex.findAll(normalizedBody)
        for (match in candidates) {
            val digits = match.groupValues[1]
            if (digits in yearExclusionSet) continue
            val start = match.range.first
            val end = match.range.last + 1
            val beforeChar = if (start > 0) normalizedBody[start - 1] else ' '
            val afterChar = if (end < normalizedBody.length) normalizedBody[end] else ' '
            if (beforeChar == '/' || afterChar == '/' || beforeChar == '*' || afterChar == '*') continue
            val tailWindow = lower.substring(end, (end + 14).coerceAtMost(lower.length)).trimStart()
            if (tailWindow.startsWith("ریال") || tailWindow.startsWith("تومان") || tailWindow.startsWith("تومن")) continue
            return digits
        }
        return null
    }
}
