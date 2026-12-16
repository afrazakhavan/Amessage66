package com.example.data.remote

import com.example.data.model.SenderRuleType
import com.example.domain.classifier.PersianTextNormalizer
import com.example.domain.classifier.UserRuleInput
import com.example.security.SecurityLockHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class CommunityBlocklistSyncResult(
    val fetchedRules: List<UserRuleInput>,
    val sourceHost: String
)

/**
 * #7 Community Blocklist Sync Client:
 * Fetches verified spam sender & prefix lists over HTTPS with SSRF validation,
 * redirects disabled, and strict response size limits.
 */
class CommunityBlocklistClient {

    companion object {
        private const val MAX_RESPONSE_BYTES = 1_048_576L // 1 MB
        private const val MAX_ENTRIES = 2_000

        // مشترک بین نمونه‌ها — جلوگیری از ساخت استخر ارتباطات/ترد جدید در هر بارگیری
        private val sharedClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .followRedirects(false)
                .followSslRedirects(false)
                .build()
        }
    }

    private val client: OkHttpClient get() = sharedClient

    suspend fun fetchBlocklist(endpointUrl: String): Result<CommunityBlocklistSyncResult> = withContext(Dispatchers.IO) {
        val cleanUrlResult = SecurityLockHelper.validateHttpsEndpointUrl(endpointUrl)
        if (cleanUrlResult.isFailure) {
            return@withContext Result.failure(
                cleanUrlResult.exceptionOrNull() ?: IllegalArgumentException("نشانی لیست عمومی نامعتبر است.")
            )
        }
        val safeUrl = cleanUrlResult.getOrNull().orEmpty()
        if (safeUrl.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("لطفاً ابتدا نشانی HTTPS لیست مسدودسازی عمومی را وارد کنید."))
        }

        return@withContext try {
            val request = Request.Builder()
                .url(safeUrl)
                .header("Accept", "application/json, text/plain")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("خطای سرور لیست عمومی (کد ${response.code})")
                    )
                }
                val body = response.body ?: return@withContext Result.failure(
                    IllegalStateException("پاسخ سرور خالی است.")
                )
                val source = body.source()
                source.request(MAX_RESPONSE_BYTES + 1)
                if (source.buffer.size > MAX_RESPONSE_BYTES) {
                    return@withContext Result.failure(
                        IllegalStateException("حجم فایل لیست عمومی بیش از ۱ مگابایت است.")
                    )
                }
                val rawText = body.string()
                val parsed = parseBlocklistPayload(rawText)
                val host = java.net.URI(safeUrl).host.orEmpty()
                Result.success(CommunityBlocklistSyncResult(fetchedRules = parsed, sourceHost = host))
            }
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.localizedMessage ?: "خطا در دریافت لیست مسدودسازی عمومی."))
        }
    }

    internal fun parseBlocklistPayload(rawText: String): List<UserRuleInput> {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return emptyList()

        val result = ArrayList<UserRuleInput>()
        val seen = HashSet<String>()

        fun addRule(rawValue: String, ruleType: SenderRuleType) {
            if (result.size >= MAX_ENTRIES) return
            val clean = rawValue.trim().take(120)
            if (clean.isBlank() || clean.startsWith("#")) return
            val key = "${ruleType.name}:${clean.lowercase()}"
            if (seen.add(key)) {
                result += UserRuleInput(value = clean, type = ruleType)
            }
        }

        if (trimmed.startsWith("{")) {
            val obj = runCatching { JSONObject(trimmed) }.getOrNull()
            if (obj != null) {
                val senders = obj.optJSONArray("senders") ?: obj.optJSONArray("blacklist")
                if (senders != null) {
                    for (i in 0 until senders.length().coerceAtMost(MAX_ENTRIES)) {
                        val entry = senders.optString(i).trim()
                        if (entry.isNotBlank()) {
                            val type = if (entry.endsWith("*") || entry.equals("INTL_UNKNOWN", true)) {
                                SenderRuleType.PREFIX_BLOCK
                            } else {
                                SenderRuleType.BLACKLIST
                            }
                            addRule(entry, type)
                        }
                    }
                }
                val prefixes = obj.optJSONArray("prefixes")
                if (prefixes != null) {
                    for (i in 0 until prefixes.length().coerceAtMost(MAX_ENTRIES)) {
                        val entry = prefixes.optString(i).trim()
                        if (entry.isNotBlank()) {
                            addRule(entry, SenderRuleType.PREFIX_BLOCK)
                        }
                    }
                }
                val keywords = obj.optJSONArray("keywords")
                if (keywords != null) {
                    for (i in 0 until keywords.length().coerceAtMost(MAX_ENTRIES)) {
                        val entry = keywords.optString(i).trim()
                        if (entry.isNotBlank()) {
                            addRule(entry, SenderRuleType.KEYWORD_BLOCK)
                        }
                    }
                }
                return result
            }
        }

        if (trimmed.startsWith("[")) {
            val arr = runCatching { JSONArray(trimmed) }.getOrNull()
            if (arr != null) {
                for (i in 0 until arr.length().coerceAtMost(MAX_ENTRIES)) {
                    val item = arr.opt(i)
                    when (item) {
                        is String -> {
                            val entry = item.trim()
                            val type = if (entry.endsWith("*")) SenderRuleType.PREFIX_BLOCK else SenderRuleType.BLACKLIST
                            addRule(entry, type)
                        }
                        is JSONObject -> {
                            val valStr = item.optString("value").trim()
                            val typeStr = item.optString("type", "BLACKLIST").trim()
                            val type = SenderRuleType.entries.firstOrNull { it.name.equals(typeStr, true) }
                                ?: if (valStr.endsWith("*")) SenderRuleType.PREFIX_BLOCK else SenderRuleType.BLACKLIST
                            if (type != SenderRuleType.WHITELIST) {
                                addRule(valStr, type)
                            }
                        }
                    }
                }
                return result
            }
        }

        // Plain newline-delimited list
        for (line in trimmed.lineSequence()) {
            if (result.size >= MAX_ENTRIES) break
            val clean = PersianTextNormalizer.normalizeDigits(line).trim()
            if (clean.isBlank() || clean.startsWith("#") || clean.startsWith("//")) continue
            val type = if (clean.endsWith("*") || clean.equals("INTL_UNKNOWN", true) || clean == "!+98") {
                SenderRuleType.PREFIX_BLOCK
            } else {
                SenderRuleType.BLACKLIST
            }
            addRule(clean, type)
        }

        return result
    }
}
