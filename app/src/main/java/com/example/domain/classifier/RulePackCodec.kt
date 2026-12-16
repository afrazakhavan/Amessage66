package com.example.domain.classifier

import com.example.data.local.SenderRuleEntity
import com.example.data.model.MoveThreadTarget
import com.example.data.model.SenderRuleType
import org.json.JSONArray
import org.json.JSONObject

data class RulePackPayload(
    val rules: List<SenderRuleEntity>,
    val tabOverrides: Map<String, MoveThreadTarget>
)

/**
 * #6 Rule Pack Export & Import Codec (separe_payamak_rulepack_v1).
 */
object RulePackCodec {

    const val FORMAT_V1 = "separe_payamak_rulepack_v1"
    private const val MAX_RULES = 2_000
    private const val MAX_OVERRIDES = 500
    private const val MAX_RAW_BYTES = 1_500_000

    fun encodeRulePackJson(
        rules: List<SenderRuleEntity>,
        tabOverrides: Map<String, MoveThreadTarget> = emptyMap(),
        packName: String = "بسته قوانین سپر پیامک"
    ): String {
        val rulesArr = JSONArray()
        for (rule in rules.take(MAX_RULES)) {
            rulesArr.put(
                JSONObject().apply {
                    put("value", rule.value)
                    put("normalizedValue", rule.normalizedValue)
                    put("ruleTypeName", rule.ruleTypeName)
                    put("createdAt", rule.createdAt)
                    put("isEnabled", rule.isEnabled)
                }
            )
        }
        val overridesObj = JSONObject().apply {
            tabOverrides.entries.take(MAX_OVERRIDES).forEach { (k, v) -> put(k, v.name) }
        }
        val root = JSONObject().apply {
            put("format", FORMAT_V1)
            put("name", packName)
            put("exportedAt", System.currentTimeMillis())
            put("rulesCount", rulesArr.length())
            put("rules", rulesArr)
            put("tabOverrides", overridesObj)
        }
        return root.toString(2)
    }

    fun decodeRulePackJson(rawText: String): Result<RulePackPayload> {
        if (rawText.length > MAX_RAW_BYTES) {
            return Result.failure(IllegalArgumentException("حجم فایل بسته قوانین بیش از حد مجاز است."))
        }
        return runCatching {
            val root = JSONObject(rawText)
            val fmt = root.optString("format")
            if (fmt != FORMAT_V1) {
                throw IllegalArgumentException("فرمت فایل با بسته قوانین سپر پیامک سازگار نیست.")
            }
            val rulesArr = root.optJSONArray("rules") ?: JSONArray()
            val boundedCount = rulesArr.length().coerceAtMost(MAX_RULES)
            val parsedRules = ArrayList<SenderRuleEntity>(boundedCount)
            for (i in 0 until boundedCount) {
                val obj = rulesArr.optJSONObject(i) ?: continue
                val value = obj.optString("value").trim().take(480)
                if (value.isBlank()) continue
                val rawType = obj.optString("ruleTypeName", SenderRuleType.BLACKLIST.name)
                val safeType = SenderRuleType.entries.firstOrNull { it.name == rawType }
                    ?: SenderRuleType.BLACKLIST
                val normValue = obj.optString("normalizedValue").trim().take(480).ifBlank {
                    when (safeType) {
                        SenderRuleType.WHITELIST, SenderRuleType.BLACKLIST ->
                            PersianTextNormalizer.normalizeSender(value)
                        SenderRuleType.KEYWORD_BLOCK ->
                            PersianTextNormalizer.deobfuscate(value).lowercase()
                        SenderRuleType.PREFIX_BLOCK ->
                            PersianTextNormalizer.normalizeDigits(value).trim()
                        SenderRuleType.REGEX_COMPOUND -> value
                    }
                }
                parsedRules += SenderRuleEntity(
                    value = value,
                    normalizedValue = normValue,
                    ruleTypeName = safeType.name,
                    createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                    isEnabled = obj.optBoolean("isEnabled", true)
                )
            }
            val overridesObj = root.optJSONObject("tabOverrides")
            val parsedOverrides = LinkedHashMap<String, MoveThreadTarget>()
            if (overridesObj != null) {
                val keys = overridesObj.keys()
                var count = 0
                while (keys.hasNext() && count < MAX_OVERRIDES) {
                    val key = keys.next().trim()
                    val target = MoveThreadTarget.fromNameOrNull(overridesObj.optString(key))
                    if (key.isNotEmpty() && target != null) {
                        parsedOverrides[key] = target
                        count++
                    }
                }
            }
            RulePackPayload(rules = parsedRules, tabOverrides = parsedOverrides)
        }
    }
}
