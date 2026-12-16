package com.example.domain.classifier

import com.example.data.model.SmsCategory
import org.json.JSONObject
import kotlin.math.abs

/**
 * #5 On-Device Learning Engine & #10 Urgency / Work Intent Analyzer.
 * Learns sender and word weights strictly on-device when the user corrects classifications.
 */
object OnDeviceLearningEngine {

    private const val MAX_SENDER_ENTRIES = 300
    private const val MAX_TOKEN_ENTRIES = 300
    private const val WEIGHT_MIN = -40
    private const val WEIGHT_MAX = 40

    private val stopWords = setOf(
        "سلام", "ممنون", "مرسی", "لطفا", "برای", "شماره", "پیام", "ارسال", "دریافت",
        "ساعت", "تاریخ", "مبلغ", "تومان", "ریال", "باشه", "خیلی", "است", "هست",
        "این", "آن", "شما", "خود", "اگر", "شده", "شود", "کنید", "بفرستید", "گرامی",
        "مشترک", "مشتری", "محترم", "لینک", "جهت", "اطلاع"
    )

    private val tokenSplitRegex = Regex("""[^\p{L}a-zA-Z]+""")

    fun decodeWeights(rawJson: String?): Map<String, Int> {
        if (rawJson.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(rawJson)
            val map = LinkedHashMap<String, Int>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next().trim()
                val v = obj.optInt(k, 0).coerceIn(WEIGHT_MIN, WEIGHT_MAX)
                if (k.isNotEmpty() && v != 0) {
                    map[k] = v
                }
            }
            map
        }.getOrDefault(emptyMap())
    }

    fun encodeWeights(weights: Map<String, Int>, maxEntries: Int = MAX_TOKEN_ENTRIES): String {
        val pruned = weights.entries
            .filter { it.key.isNotBlank() && it.value != 0 }
            .sortedByDescending { abs(it.value) }
            .take(maxEntries)
        val obj = JSONObject()
        for ((k, v) in pruned) {
            obj.put(k, v.coerceIn(WEIGHT_MIN, WEIGHT_MAX))
        }
        return obj.toString()
    }

    fun extractLearningTokens(body: String): List<String> {
        val norm = PersianTextNormalizer.deobfuscate(body).lowercase()
        return tokenSplitRegex.split(norm)
            .asSequence()
            .map { it.trim() }
            .filter { it.length in 3..24 && it !in stopWords }
            .distinct()
            .take(8)
            .toList()
    }

    fun applyUserCorrection(
        currentSenderWeights: Map<String, Int>,
        currentTokenWeights: Map<String, Int>,
        normalizedSender: String,
        body: String,
        markedAsAd: Boolean
    ): Pair<Map<String, Int>, Map<String, Int>> {
        val nextSenders = currentSenderWeights.toMutableMap()
        val nextTokens = currentTokenWeights.toMutableMap()

        val senderDelta = if (markedAsAd) 14 else -14
        if (normalizedSender.isNotBlank()) {
            val updated = ((nextSenders[normalizedSender] ?: 0) + senderDelta).coerceIn(WEIGHT_MIN, WEIGHT_MAX)
            if (updated == 0) nextSenders.remove(normalizedSender) else nextSenders[normalizedSender] = updated
        }

        val tokenDelta = if (markedAsAd) 6 else -6
        for (token in extractLearningTokens(body)) {
            val updated = ((nextTokens[token] ?: 0) + tokenDelta).coerceIn(WEIGHT_MIN, WEIGHT_MAX)
            if (updated == 0) nextTokens.remove(token) else nextTokens[token] = updated
        }

        val prunedSenders = nextSenders.entries
            .sortedByDescending { abs(it.value) }
            .take(MAX_SENDER_ENTRIES)
            .associate { it.key to it.value }
        val prunedTokens = nextTokens.entries
            .sortedByDescending { abs(it.value) }
            .take(MAX_TOKEN_ENTRIES)
            .associate { it.key to it.value }

        return prunedSenders to prunedTokens
    }

    fun scoreFromLearnedModel(
        normalizedSender: String,
        searchCorpus: String,
        senderWeights: Map<String, Int>,
        tokenWeights: Map<String, Int>,
        tokenSet: Set<String> = emptySet()
    ): Pair<Int, String?> {
        if (senderWeights.isEmpty() && tokenWeights.isEmpty()) return 0 to null
        var delta = 0
        val senderBias = senderWeights[normalizedSender] ?: 0
        delta += senderBias

        var tokenHits = 0
        var tokenScore = 0
        if (tokenWeights.isNotEmpty()) {
            if (tokenSet.isNotEmpty()) {
                for (token in tokenSet) {
                    val weight = tokenWeights[token] ?: continue
                    if (token.length >= 3) {
                        tokenScore += weight
                        tokenHits++
                        if (tokenHits >= 5) break
                    }
                }
            } else {
                for ((token, weight) in tokenWeights) {
                    if (token.length >= 3 && PersianTextNormalizer.containsWholeWord(searchCorpus, token)) {
                        tokenScore += weight
                        tokenHits++
                        if (tokenHits >= 5) break
                    }
                }
            }
        }
        delta += tokenScore.coerceIn(-24, 24)
        val clamped = delta.coerceIn(-45, 45)
        val trigger = when {
            clamped >= 10 -> "یادگیری هوشمند روی دستگاه (+$clamped)"
            clamped <= -10 -> "اعتماد یادگرفته‌شده از رفتار شما ($clamped)"
            else -> null
        }
        return clamped to trigger
    }
}

data class UrgencyResult(
    val isUrgent: Boolean,
    val reasonFa: String?
)

/**
 * #10 Work / Urgent Intent & Priority Analyzer.
 */
object UrgencyAnalyzer {

    private val medicalSignals = listOf(
        "نوبت پزشک", "نوبت ویزیت", "نوبت دکتر", "نوبت کلینیک",
        "نتیجه آزمایش", "جواب آزمایش", "ساعت پذیرش", "ویزیت شما"
    )
    private val deadlineSignals = listOf(
        "مهلت پرداخت", "آخرین مهلت", "سررسید قسط", "سررسید چک",
        "چک صیاد", "چک برگشتی", "اخطار قطع", "قطع برق", "قطع گاز", "قطع آب"
    )
    private val deliverySignals = listOf(
        "پیک رسید", "پیک در محل", "مامور پست", "مرسوله شما امروز",
        "تحویل امروز", "کد تحویل", "پست پیشتاز", "سفارش شما ارسال شد", "آماده تحویل"
    )
    private val judiciarySignals = listOf(
        "سامانه ثنا", "ابلاغیه", "قوه قضاییه", "اخطاریه", "جلسه رسیدگی"
    )
    private val personalUrgentSignals = listOf(
        "فوری", "اورژانسی", "سریع تماس", "حتما زنگ بزن", "منتظر شما", "جلسه فوری",
        "الان زنگ بزن", "خیلی واجب", "فورا"
    )

    fun detectUrgency(
        searchCorpus: String,
        isAd: Boolean,
        isContact: Boolean,
        category: SmsCategory
    ): UrgencyResult {
        if (isAd) return UrgencyResult(false, null)

        if (judiciarySignals.any { searchCorpus.contains(it) }) {
            return UrgencyResult(true, "ابلاغیه یا مهلت رسمی")
        }
        if (medicalSignals.any { searchCorpus.contains(it) }) {
            return UrgencyResult(true, "نوبت پزشکی / آزمایش")
        }
        if (deadlineSignals.any { searchCorpus.contains(it) }) {
            return UrgencyResult(true, "مهلت پرداخت / سررسید")
        }
        if (deliverySignals.any { searchCorpus.contains(it) }) {
            return UrgencyResult(true, "تحویل مرسوله / پیک")
        }
        if ((isContact || category == SmsCategory.PERSONAL) &&
            personalUrgentSignals.any { searchCorpus.contains(it) }
        ) {
            return UrgencyResult(true, "پیام فوری کاری/شخصی")
        }
        return UrgencyResult(false, null)
    }
}
